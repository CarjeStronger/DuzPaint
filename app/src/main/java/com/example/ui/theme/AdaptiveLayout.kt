package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

enum class ScreenLayoutClass {
    COMPACT_PHONE,
    STANDARD_PHONE,
    SHORT_LANDSCAPE,
    TABLET_MEDIUM,
    TABLET_EXPANDED
}

@Immutable
data class ScreenLayoutProfile(
    val widthDp: Dp,
    val heightDp: Dp,
    val layoutClass: ScreenLayoutClass
) {
    val isCompactPhone: Boolean get() = layoutClass == ScreenLayoutClass.COMPACT_PHONE
    val isShortLandscape: Boolean get() = layoutClass == ScreenLayoutClass.SHORT_LANDSCAPE
    val isTablet: Boolean
        get() = layoutClass == ScreenLayoutClass.TABLET_MEDIUM || layoutClass == ScreenLayoutClass.TABLET_EXPANDED
    val isCompactControls: Boolean
        get() = isCompactPhone || isShortLandscape
    val useSideToolRail: Boolean
        get() = isShortLandscape ||
            layoutClass == ScreenLayoutClass.TABLET_EXPANDED ||
            (layoutClass == ScreenLayoutClass.TABLET_MEDIUM && widthDp >= 720.dp)

    val galleryMinCardSize: Dp
        get() = when (layoutClass) {
            ScreenLayoutClass.COMPACT_PHONE -> 140.dp
            ScreenLayoutClass.STANDARD_PHONE -> 156.dp
            ScreenLayoutClass.SHORT_LANDSCAPE -> 152.dp
            ScreenLayoutClass.TABLET_MEDIUM -> 180.dp
            ScreenLayoutClass.TABLET_EXPANDED -> 208.dp
        }

    val galleryHorizontalPadding: Dp
        get() = when (layoutClass) {
            ScreenLayoutClass.COMPACT_PHONE -> 12.dp
            ScreenLayoutClass.STANDARD_PHONE,
            ScreenLayoutClass.SHORT_LANDSCAPE -> 16.dp
            ScreenLayoutClass.TABLET_MEDIUM -> 20.dp
            ScreenLayoutClass.TABLET_EXPANDED -> 24.dp
        }

    val toolsGridColumns: Int
        get() = if (widthDp >= 520.dp) 4 else 3

    val templateGridColumns: Int
        get() = if (widthDp >= 600.dp) 3 else 2

    val sheetHorizontalPadding: Dp
        get() = if (widthDp < 360.dp) 12.dp else 16.dp

    val sheetListMaxHeight: Dp
        get() = (heightDp.value * 0.44f).roundToInt().coerceIn(140, 420).dp

    val colorWheelSize: Dp
        get() = minOf(252f, minOf(widthDp.value, heightDp.value) * 0.48f)
            .roundToInt()
            .coerceIn(160, 252)
            .dp

    val studioSliderPanelMaxWidth: Dp
        get() = when {
            isShortLandscape -> 300.dp
            isTablet -> 352.dp
            else -> 324.dp
        }

    val sideToolRailReservedStartPadding: Dp
        get() = if (useSideToolRail) 64.dp else 0.dp
}

fun resolveScreenLayoutProfile(widthDp: Dp, heightDp: Dp): ScreenLayoutProfile {
    val layoutClass = when {
        heightDp < 520.dp && widthDp >= 480.dp -> ScreenLayoutClass.SHORT_LANDSCAPE
        widthDp >= 840.dp -> ScreenLayoutClass.TABLET_EXPANDED
        widthDp >= 600.dp -> ScreenLayoutClass.TABLET_MEDIUM
        widthDp < 380.dp || heightDp < 640.dp -> ScreenLayoutClass.COMPACT_PHONE
        else -> ScreenLayoutClass.STANDARD_PHONE
    }
    return ScreenLayoutProfile(
        widthDp = widthDp,
        heightDp = heightDp,
        layoutClass = layoutClass
    )
}
