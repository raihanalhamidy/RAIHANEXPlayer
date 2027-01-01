package com.example.feature.stream

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

private val Context.playlistDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "raihanex_playlists",
)

class PlaylistHttpException(val statusCode: Int) : Exception("HTTP $statusCode")

class PlaylistRepository(private val context: Context) {

    private val cacheDir: File by lazy {
        File(context.filesDir, "playlist_cache").apply { mkdirs() }
    }

    val playlistsFlow: Flow<List<PlaylistSource>> = context.playlistDataStore.data.map { prefs ->
        decodePlaylists(prefs[KEY_PLAYLISTS_JSON].orEmpty())
    }

    val selectedPlaylistIdFlow: Flow<String?> = context.playlistDataStore.data.map { prefs ->
        prefs[KEY_SELECTED_PLAYLIST_ID]?.takeIf { it.isNotBlank() }
    }

    suspend fun savePlaylists(playlists: List<PlaylistSource>, selectedId: String?) {
        context.playlistDataStore.edit { prefs ->
            prefs[KEY_PLAYLISTS_JSON] = encodePlaylists(playlists)
            if (selectedId.isNullOrBlank()) {
                prefs.remove(KEY_SELECTED_PLAYLIST_ID)
            } else {
                prefs[KEY_SELECTED_PLAYLIST_ID] = selectedId
            }
        }
    }

    suspend fun setSelectedPlaylistId(selectedId: String?) {
        context.playlistDataStore.edit { prefs ->
            if (selectedId.isNullOrBlank()) {
                prefs.remove(KEY_SELECTED_PLAYLIST_ID)
            } else {
                prefs[KEY_SELECTED_PLAYLIST_ID] = selectedId
            }
        }
    }

    /**
     * Fetches a remote M3U/M3U8 playlist over HTTP/HTTPS with explicit timeouts,
     * redirect support (up to 5 hops), and a strict 10 MB read limit.
     */
    suspend fun fetchRemotePlaylist(
        urlString: String,
        playlistId: String,
        defaultGroup: String,
    ): List<StreamChannel> = withContext(Dispatchers.IO) {
        val rawText = downloadBoundedText(urlString)
        val channels = M3uParser.parse(
            content = rawText,
            playlistId = playlistId,
            defaultGroup = defaultGroup,
        )
        writeChannelsCache(playlistId, channels)
        channels
    }

    /**
     * Reads a local M3U/M3U8 playlist via SAF ContentResolver with a strict 10 MB read limit.
     */
    suspend fun loadSafPlaylist(
        uri: Uri,
        playlistId: String,
        defaultGroup: String,
    ): List<StreamChannel> = withContext(Dispatchers.IO) {
        val rawText = context.contentResolver.openInputStream(uri)?.use { stream ->
            M3uParser.readStreamBounded(stream, M3uParser.MAX_PLAYLIST_BYTES)
        } ?: throw IOException("Cannot open SAF input stream")

        val channels = M3uParser.parse(
            content = rawText,
            playlistId = playlistId,
            defaultGroup = defaultGroup,
        )
        writeChannelsCache(playlistId, channels)
        channels
    }

    suspend fun readCachedChannels(playlistId: String): List<StreamChannel>? =
        withContext(Dispatchers.IO) {
            val file = cacheFileFor(playlistId)
            if (!file.exists()) return@withContext null
            try {
                if (file.length() > M3uParser.MAX_PLAYLIST_BYTES * 2) return@withContext null
                val array = JSONArray(file.readText(Charsets.UTF_8))
                buildList(array.length()) {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val url = obj.optString("streamUrl", "")
                        if (!M3uParser.isValidHttpUrl(url)) continue
                        add(
                            StreamChannel(
                                id = obj.optString("id", "${playlistId}_$i"),
                                playlistId = playlistId,
                                name = obj.optString("name", "Channel"),
                                group = obj.optString("group", "Umum"),
                                logoUrl = obj.optString("logoUrl", "").takeIf { it.isNotBlank() },
                                streamUrl = url,
                            ),
                        )
                    }
                }
            } catch (_: Exception) {
                null
            }
        }

    suspend fun deleteCache(playlistId: String) = withContext(Dispatchers.IO) {
        try {
            cacheFileFor(playlistId).delete()
        } catch (_: Exception) {
            // Best-effort cleanup
        }
    }

    private fun writeChannelsCache(playlistId: String, channels: List<StreamChannel>) {
        try {
            val array = JSONArray()
            for (channel in channels) {
                val obj = JSONObject()
                    .put("id", channel.id)
                    .put("name", channel.name)
                    .put("group", channel.group)
                    .put("logoUrl", channel.logoUrl.orEmpty())
                    .put("streamUrl", channel.streamUrl)
                array.put(obj)
            }
            cacheFileFor(playlistId).writeText(array.toString(), Charsets.UTF_8)
        } catch (_: Exception) {
            // Cache write is best-effort and never fails playlist import
        }
    }

    private fun cacheFileFor(playlistId: String): File {
        val safeName = playlistId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(cacheDir, "$safeName.json")
    }

    private fun downloadBoundedText(initialUrl: String): String {
        var currentUrl = initialUrl.trim()
        var redirectsRemaining = MAX_REDIRECTS

        while (true) {
            currentUrl = M3uParser.normalizeStreamUrl(currentUrl)
                ?: throw IOException("Invalid HTTP/HTTPS URL")

            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/vnd.apple.mpegurl, audio/x-mpegurl, text/plain, */*")
            }

            try {
                val code = connection.responseCode
                if (code in REDIRECT_CODES) {
                    if (redirectsRemaining <= 0) {
                        throw IOException("Too many HTTP redirects")
                    }
                    val location = connection.getHeaderField("Location")?.trim()
                        ?: throw IOException("Redirect without Location header")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirectsRemaining -= 1
                    continue
                }

                if (code !in 200..299) {
                    throw PlaylistHttpException(code)
                }

                val declaredLength = connection.contentLengthLong
                if (declaredLength > M3uParser.MAX_PLAYLIST_BYTES) {
                    throw PlaylistTooLargeException()
                }

                return connection.inputStream.use { stream ->
                    M3uParser.readStreamBounded(stream, M3uParser.MAX_PLAYLIST_BYTES)
                }
            } catch (e: SocketTimeoutException) {
                throw e
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun encodePlaylists(playlists: List<PlaylistSource>): String {
        val array = JSONArray()
        for (source in playlists) {
            val obj = JSONObject()
                .put("id", source.id)
                .put("name", source.name)
                .put("location", source.location)
                .put("type", source.type.name)
                .put("channelCount", source.channelCount)
                .put("lastUpdatedEpochMs", source.lastUpdatedEpochMs)
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodePlaylists(json: String): List<PlaylistSource> {
        if (json.isBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name", "").takeIf { it.isNotBlank() } ?: continue
                    val location = obj.optString("location", "").takeIf { it.isNotBlank() } ?: continue
                    val typeName = obj.optString("type", PlaylistSourceType.REMOTE_URL.name)
                    val type = runCatching { PlaylistSourceType.valueOf(typeName) }
                        .getOrDefault(PlaylistSourceType.REMOTE_URL)

                    add(
                        PlaylistSource(
                            id = id,
                            name = name,
                            location = location,
                            type = type,
                            channelCount = obj.optInt("channelCount", 0).coerceAtLeast(0),
                            lastUpdatedEpochMs = obj.optLong("lastUpdatedEpochMs", 0L).coerceAtLeast(0L),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private val KEY_PLAYLISTS_JSON = stringPreferencesKey("playlists_json")
        private val KEY_SELECTED_PLAYLIST_ID = stringPreferencesKey("selected_playlist_id")
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val MAX_REDIRECTS = 5
        private const val USER_AGENT = "RAIHANEX-Player/1.0"
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
