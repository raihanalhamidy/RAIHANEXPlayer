package com.example.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.core.theme.RaihanexAlpha
import com.example.core.theme.RaihanexTheme

/**
 * Compact inline error banner shared across Local Videos and Stream screens.
 */
@Composable
fun AppErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    testTag: String = "app_error_banner",
    dismissTestTag: String = "app_error_dismiss_button",
    retryTestTag: String = "app_error_retry_button",
) {
    val colors = RaihanexTheme.colors
    val spacing = RaihanexTheme.spacing
    val sizes = RaihanexTheme.sizes
    val radii = RaihanexTheme.radii

    Surface(
        shape = RoundedCornerShape(radii.lg),
        color = colors.error.copy(alpha = RaihanexAlpha.errorBackground),
        border = BorderStroke(
            width = sizes.hairline,
            color = colors.error.copy(alpha = RaihanexAlpha.errorBorder),
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = spacing.md,
                    end = if (onRetry != null || onDismiss != null) spacing.xs else spacing.md,
                    top = spacing.sm,
                    bottom = spacing.sm,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(sizes.iconMd),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (onRetry != null) {
                IconButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag(retryTestTag),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.action_retry),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(sizes.iconSm),
                    )
                }
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag(dismissTestTag),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.stream_action_dismiss_error),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(sizes.iconSm),
                    )
                }
            }
        }
    }
}
