package com.example.feature.stream

import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.StringReader
import java.net.URI
import java.util.UUID

class PlaylistTooLargeException : Exception("Playlist exceeds 10 MB limit")

class EmptyPlaylistException : Exception("Playlist contains no valid HTTP/HTTPS stream URLs")

/**
 * Memory-safe M3U/M3U8 parser enforcing a strict 10 MB input cap.
 * Parses standard #EXTINF attributes (group-title, tvg-logo, comma-separated display title)
 * as well as optional #EXTGRP fallback directives.
 */
object M3uParser {
    const val MAX_PLAYLIST_BYTES: Long = 10L * 1024L * 1024L
    private const val BUFFER_SIZE = 8 * 1024

    private val GROUP_TITLE_REGEX = Regex("""group-title\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val GROUP_TITLE_UNQUOTED_REGEX = Regex("""group-title\s*=\s*([^\s,]+)""", RegexOption.IGNORE_CASE)
    private val TVG_LOGO_REGEX = Regex("""tvg-logo\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val TVG_LOGO_UNQUOTED_REGEX = Regex("""tvg-logo\s*=\s*([^\s,]+)""", RegexOption.IGNORE_CASE)
    private val TVG_NAME_REGEX = Regex("""tvg-name\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)

    /**
     * Normalizes an IPTV stream URL by stripping optional VLC/Kodi pipe directives
     * (e.g. `|User-Agent=...`), encoding unencoded spaces safely, and validating
     * that the base URL uses `http` or `https` with a non-blank host.
     *
     * Returns `null` if the URL is invalid or uses a disallowed scheme.
     */
    fun normalizeStreamUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val basePart = trimmed.substringBefore('|').trim()
        if (basePart.isEmpty()) return null

        val encoded = basePart
            .replace(" ", "%20")
            .replace("\t", "%09")

        return try {
            val uri = URI(encoded)
            val scheme = uri.scheme?.lowercase()
            if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) {
                encoded
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Validates the base URL (http/https + non-blank host), encodes unencoded spaces
     * in the base URL, and preserves optional trailing `|Header=Value&...` directives
     * so the playback engine can apply them via libmpv properties safely.
     */
    fun normalizeStreamUrlPreservingPipe(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val normalizedBase = normalizeStreamUrl(trimmed) ?: return null
        val pipeIndex = trimmed.indexOf('|')
        return if (pipeIndex >= 0 && pipeIndex + 1 < trimmed.length) {
            val suffix = trimmed.substring(pipeIndex + 1).trim()
            if (suffix.isNotEmpty()) "$normalizedBase|$suffix" else normalizedBase
        } else {
            normalizedBase
        }
    }

    /**
     * Validates that [raw] can be normalized into a valid HTTP or HTTPS URL with a non-blank host.
     */
    fun isValidHttpUrl(raw: String): Boolean = normalizeStreamUrl(raw) != null

    /**
     * Derives a friendly fallback title from a stream URL path segment when none is supplied.
     */
    fun deriveTitleFromUrl(url: String, fallback: String): String {
        return try {
            val uri = URI(url.trim())
            val pathSegment = uri.path
                ?.substringAfterLast('/')
                ?.substringBeforeLast('.')
                ?.replace('_', ' ')
                ?.replace('-', ' ')
                ?.trim()
            if (!pathSegment.isNullOrBlank()) {
                pathSegment
            } else {
                uri.host?.takeIf { it.isNotBlank() } ?: fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }

    /**
     * Reads UTF-8 text from [inputStream] strictly capped at [maxBytes] (default 10 MB).
     * Throws [PlaylistTooLargeException] immediately if the stream exceeds [maxBytes].
     */
    fun readStreamBounded(
        inputStream: InputStream,
        maxBytes: Long = MAX_PLAYLIST_BYTES,
    ): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        var totalBytes = 0L

        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            totalBytes += read
            if (totalBytes > maxBytes) {
                throw PlaylistTooLargeException()
            }
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    /**
     * Parses an M3U/M3U8 playlist [content] string into a list of [StreamChannel] items.
     */
    fun parse(
        content: String,
        playlistId: String,
        defaultGroup: String = "Umum",
    ): List<StreamChannel> {
        val sanitized = content.removePrefix("\uFEFF")
        val channels = mutableListOf<StreamChannel>()

        var pendingName: String? = null
        var pendingGroup: String? = null
        var pendingLogo: String? = null
        var index = 0

        BufferedReader(StringReader(sanitized)).useLines { lines ->
            for (rawLine in lines) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue

                when {
                    line.startsWith("#EXTINF", ignoreCase = true) -> {
                        val extInfo = parseExtInfLine(line)
                        pendingName = extInfo.name
                        pendingGroup = extInfo.group
                        pendingLogo = extInfo.logoUrl
                    }

                    line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                        val grp = line.substringAfter(':').trim()
                        if (grp.isNotEmpty()) {
                            pendingGroup = grp
                        }
                    }

                    line.startsWith("#") -> {
                        // Ignore other directives (#EXTM3U, #EXTVLCOPT, #KODIPROP, comments)
                    }

                    else -> {
                        val normalizedUrl = normalizeStreamUrlPreservingPipe(line)
                        if (normalizedUrl != null) {
                            index += 1
                            val resolvedName = pendingName?.takeIf { it.isNotBlank() }
                                ?: deriveTitleFromUrl(normalizedUrl.substringBefore('|'), "Channel #$index")
                            val resolvedGroup = pendingGroup?.takeIf { it.isNotBlank() }
                                ?: defaultGroup
                            val resolvedLogo = pendingLogo?.let { normalizeStreamUrl(it) }

                            channels.add(
                                StreamChannel(
                                    id = "${playlistId}_${index}_${UUID.nameUUIDFromBytes(normalizedUrl.toByteArray())}",
                                    playlistId = playlistId,
                                    name = resolvedName,
                                    group = resolvedGroup,
                                    logoUrl = resolvedLogo,
                                    streamUrl = normalizedUrl,
                                ),
                            )
                        }
                        pendingName = null
                        pendingGroup = null
                        pendingLogo = null
                    }
                }
            }
        }

        if (channels.isEmpty()) {
            throw EmptyPlaylistException()
        }
        return channels
    }

    private data class ExtInfMetadata(
        val name: String?,
        val group: String?,
        val logoUrl: String?,
    )

    private fun parseExtInfLine(line: String): ExtInfMetadata {
        val commaIndex = findMetadataSeparatorComma(line)
        val headerPart = if (commaIndex >= 0) line.substring(0, commaIndex) else line
        val rawTitle = if (commaIndex >= 0 && commaIndex + 1 < line.length) {
            line.substring(commaIndex + 1).trim()
        } else {
            ""
        }

        val group = GROUP_TITLE_REGEX.find(headerPart)?.groupValues?.getOrNull(1)?.trim()
            ?: GROUP_TITLE_UNQUOTED_REGEX.find(headerPart)?.groupValues?.getOrNull(1)?.trim()

        val logo = TVG_LOGO_REGEX.find(headerPart)?.groupValues?.getOrNull(1)?.trim()
            ?: TVG_LOGO_UNQUOTED_REGEX.find(headerPart)?.groupValues?.getOrNull(1)?.trim()

        val tvgName = TVG_NAME_REGEX.find(headerPart)?.groupValues?.getOrNull(1)?.trim()
        val displayTitle = rawTitle.ifBlank { tvgName.orEmpty() }.takeIf { it.isNotBlank() }

        return ExtInfMetadata(
            name = displayTitle,
            group = group?.takeIf { it.isNotBlank() },
            logoUrl = logo?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * Finds the first comma outside double-quoted attributes in an #EXTINF line.
     */
    private fun findMetadataSeparatorComma(line: String): Int {
        var inQuotes = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }
}
