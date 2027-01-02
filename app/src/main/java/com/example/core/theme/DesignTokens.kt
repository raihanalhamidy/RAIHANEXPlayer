package com.example.core.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Centralized spacing tokens for RAIHANEX Player.
 * Adjust values here to tune rhythm and density across every screen at once.
 */
object RaihanexSpacing {
    val none: Dp = 0.dp
    val hairline: Dp = 1.dp
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
    val xxxl: Dp = 32.dp

    // Semantic layout tokens
    val screenHorizontal: Dp = 16.dp
    val screenVertical: Dp = 12.dp
    val topBarStart: Dp = 16.dp
    val topBarEnd: Dp = 4.dp
    val rowHorizontal: Dp = 16.dp
    val rowVertical: Dp = 12.dp
    val sectionGap: Dp = 20.dp
    val playerHorizontal: Dp = 20.dp
    val playerVertical: Dp = 12.dp
    val playerCenterGap: Dp = 32.dp
    val drawerHorizontal: Dp = 16.dp
    val drawerVertical: Dp = 16.dp
    val dialogHorizontal: Dp = 20.dp
    val dialogVertical: Dp = 16.dp
}

/**
 * Centralized sizing tokens for icons, touch targets, media rows, and layout caps.
 */
object RaihanexSizes {
    /** Minimum accessible interactive target size per Material guidelines. */
    val minTouchTarget: Dp = 48.dp

    val hairline: Dp = 1.dp
    val activeIndicatorWidth: Dp = 3.dp
    val activeIndicatorHeight: Dp = 20.dp
    val topBarHeight: Dp = 60.dp
    val drawerWidth: Dp = 280.dp
    val drawerItemHeight: Dp = 48.dp
    val trackSheetWidth: Dp = 320.dp

    val localMaxWidth: Dp = 760.dp
    val streamMaxWidth: Dp = 840.dp
    val settingsMaxWidth: Dp = 680.dp
    val dialogMaxWidth: Dp = 500.dp
    val playerErrorMaxWidth: Dp = 480.dp

    val iconXs: Dp = 16.dp
    val iconSm: Dp = 18.dp
    val iconMd: Dp = 22.dp
    val iconLg: Dp = 24.dp
    val iconXl: Dp = 36.dp

    val videoThumbnailWidth: Dp = 112.dp
    val channelLogoSize: Dp = 42.dp
    val folderIconBox: Dp = 40.dp
    val emptyIconBox: Dp = 48.dp
    val liveDotSize: Dp = 7.dp
    val colorSwatchSize: Dp = 22.dp
    val colorSwatchInnerPadding: Dp = 4.dp
    val subColorDotSize: Dp = 16.dp
    val subPreviewHeight: Dp = 68.dp

    val progressStroke: Dp = 2.5.dp
    val playerLoadingStroke: Dp = 3.dp
    val playerLoadingSpinner: Dp = 40.dp
    val playerPlayButton: Dp = 64.dp
    val playerPlayIcon: Dp = 36.dp
    val playerSeekButton: Dp = 62.dp
    val playerSeekIcon: Dp = 24.dp
    val seekbarCanvasHeight: Dp = 20.dp
    val seekbarTrackHeight: Dp = 3.dp
    val seekbarThumbIdleRadius: Dp = 6.dp
    val seekbarThumbDragRadius: Dp = 8.dp
    val seekbarThumbInnerInset: Dp = 2.dp
    val seekbarThumbMinInnerRadius: Dp = 3.dp
    val seekbarDragHaloExpand: Dp = 5.dp
    val seekbarVerticalThumbWidthIdle: Dp = 3.dp
    val seekbarVerticalThumbWidthDrag: Dp = 4.dp
    val seekbarVerticalThumbHeightIdle: Dp = 16.dp
    val seekbarVerticalThumbHeightDrag: Dp = 20.dp
    val seekbarThumbCornerRadius: Dp = 2.dp
    val seekbarDragHaloWidth: Dp = 10.dp
    val seekbarDragHaloHeight: Dp = 26.dp

    val playerFeedbackCircle: Dp = 72.dp
    val playerFeedbackIcon: Dp = 38.dp
    val playerSeekIconLarge: Dp = 40.dp
    val playerSeekArcStroke: Dp = 2.4.dp
    val playerSeekArcInset: Dp = 5.dp
    val playerSeekArrowWing: Dp = 4.5.dp
    val playerSeekShadowOffset: Dp = 1.dp
    val playerSeekLabelTopOffset: Dp = 2.dp
    val playerPillVisualHeight: Dp = 34.dp
    val playerPillHorizontalPadding: Dp = 12.dp
    val playerLockButtonVisualSize: Dp = 44.dp
    val playerMenuWidth: Dp = 190.dp

    val buttonHeight: Dp = 48.dp
    val settingOptionMinHeight: Dp = 48.dp
    val subColorTileHeight: Dp = 56.dp
    val pillVerticalPadding: Dp = 5.dp
    val pillHorizontalPadding: Dp = 10.dp
    val badgeHorizontalPadding: Dp = 5.dp
    val badgeVerticalPadding: Dp = 2.dp
}

/**
 * Centralized corner radius tokens used by [RaihanexShapes] and custom containers.
 */
object RaihanexRadii {
    val xs: Dp = 4.dp
    val sm: Dp = 6.dp
    val md: Dp = 8.dp
    val lg: Dp = 12.dp
    val xl: Dp = 16.dp
    val xxl: Dp = 20.dp
    val sheet: Dp = 24.dp
    val extraLarge: Dp = 28.dp
    val pill: Dp = 999.dp
}

/**
 * Centralized alpha opacity values so translucent chrome stays balanced.
 */
object RaihanexAlpha {
    const val topBarSurface: Float = 0.96f
    const val overlayTrackActiveHalo: Float = 0.32f
    const val overlayScrimTop: Float = 0.62f
    const val overlayScrimMid: Float = 0.0f
    const val overlayScrimBottom: Float = 0.72f
    const val overlayButtonFill: Float = 0.28f
    const val overlayPlayFill: Float = 0.88f
    const val overlayPillFill: Float = 0.42f
    const val overlayPillBorder: Float = 0.24f
    const val overlayTextSecondary: Float = 0.76f
    const val overlayTrackBuffered: Float = 0.36f
    const val overlayTrackInactive: Float = 0.22f
    const val errorBorder: Float = 0.55f
    const val errorBackground: Float = 0.10f
    const val activeBorder: Float = 0.45f
    const val durationChip: Float = 0.78f
    const val sheetSurface: Float = 0.96f
    const val sheetScrim: Float = 0.56f
    const val errorOverlayBackground: Float = 0.94f
    const val warningBorder: Float = 0.75f
    const val overlayDoubleTapFill: Float = 0.24f
    const val overlaySeekBorder: Float = 0.48f
    const val overlayUnlockFill: Float = 0.58f
    const val overlayIconShadow: Float = 0.45f
}

/**
 * Contrast-guaranteed black/white overlay palette strictly for elements drawn
 * directly on top of video frames or subtitle preview canvases.
 */
object RaihanexOverlayColors {
    val transparent: Color = Color.Transparent
    val black: Color = Color.Black
    val white: Color = Color.White

    val scrimTop: Color = Color.Black.copy(alpha = RaihanexAlpha.overlayScrimTop)
    val scrimMid: Color = Color.Black.copy(alpha = RaihanexAlpha.overlayScrimMid)
    val scrimBottom: Color = Color.Black.copy(alpha = RaihanexAlpha.overlayScrimBottom)

    val textPrimary: Color = Color.White
    val textSecondary: Color = Color.White.copy(alpha = RaihanexAlpha.overlayTextSecondary)
    val iconPrimary: Color = Color.White
    val seekbarBuffered: Color = Color.White.copy(alpha = RaihanexAlpha.overlayTrackBuffered)
    val seekbarInactive: Color = Color.White.copy(alpha = RaihanexAlpha.overlayTrackInactive)
    val pillFill: Color = Color.Black.copy(alpha = RaihanexAlpha.overlayPillFill)
    val pillBorder: Color = Color.White.copy(alpha = RaihanexAlpha.overlayPillBorder)
    val seekButtonFill: Color = Color.Black.copy(alpha = RaihanexAlpha.overlayButtonFill)
    val seekButtonBorder: Color = Color.White.copy(alpha = RaihanexAlpha.overlaySeekBorder)
    val doubleTapFeedbackFill: Color = Color.Black.copy(alpha = RaihanexAlpha.overlayDoubleTapFill)
    val unlockButtonFill: Color = Color.Black.copy(alpha = RaihanexAlpha.overlayUnlockFill)
    val iconShadow: Color = Color.Black.copy(alpha = RaihanexAlpha.overlayIconShadow)
    val durationChipFill: Color = Color.Black.copy(alpha = RaihanexAlpha.durationChip)
}

/**
 * Shared aspect ratio constants for media thumbnails and video previews.
 */
object RaihanexAspectRatios {
    const val videoThumbnail: Float = 16f / 9f
}
