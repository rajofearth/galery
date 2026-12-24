package rs.rajofearth.galery.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
internal data class GalleryPalette(
    val primary: Color,
    val onPrimary: Color,
    val background: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outlineVariant: Color,
    val error: Color,
    val light: Boolean,
    val scrim: Color,
    val glassScrim: Color,
    val mediaScrim: Color,
    val onMedia: Color,
    val onMediaMuted: Color,
    val glassBorder: Color,
    val glassTintAlpha: Float,
    val disabledContainer: Color,
    val onDisabled: Color,
    val onDestructive: Color,
    val destructiveContainer: Color,
    val onDestructiveContainer: Color,
) {
    val surface: Color get() = background
    val destructive: Color get() = error
    val viewerGlassTint: Color get() = surfaceContainer.copy(alpha = 0.72f)
    val selectionRing: Color get() = primary
}

internal object GalleryTheme {
    private val darkOnSurface = Color(0xFFF6F7F8)
    private val lightOnSurface = Color(0xFF141B23)

    val dark = GalleryPalette(
        primary = Color(0xFFB7DAFF),
        onPrimary = Color(0xFF102436),
        background = Color.Black,
        surfaceContainerLow = Color(0xFF131517),
        surfaceContainer = Color(0xFF1C1C1E),
        surfaceContainerHigh = Color(0xFF222528),
        surfaceContainerHighest = Color(0xFF2A2D30),
        onSurface = darkOnSurface,
        onSurfaceVariant = Color(0xFFA9AFB5),
        outlineVariant = Color(0xFF34383C),
        error = Color(0xFFFFB4AB),
        light = false,
        scrim = Color.Black.copy(alpha = 0.64f),
        glassScrim = Color.Black.copy(alpha = 0.28f),
        mediaScrim = Color.Black.copy(alpha = 0.56f),
        onMedia = Color.White,
        onMediaMuted = Color.White.copy(alpha = 0.72f),
        glassBorder = darkOnSurface.copy(alpha = 0.08f),
        glassTintAlpha = 0.74f,
        disabledContainer = darkOnSurface.copy(alpha = 0.08f),
        onDisabled = darkOnSurface.copy(alpha = 0.38f),
        onDestructive = Color(0xFF4A0D09),
        destructiveContainer = Color(0xFF421816),
        onDestructiveContainer = Color(0xFFFFB4AB),
    )

    val light = GalleryPalette(
        primary = Color(0xFF245887),
        onPrimary = Color.White,
        background = Color(0xFFF8FAFC),
        surfaceContainerLow = Color(0xFFF1F4F7),
        surfaceContainer = Color(0xFFE8EDF2),
        surfaceContainerHigh = Color(0xFFDFE6EE),
        surfaceContainerHighest = Color(0xFFD6E0EA),
        onSurface = lightOnSurface,
        onSurfaceVariant = Color(0xFF344252),
        outlineVariant = Color(0xFFCCD5DF),
        error = Color(0xFF9E322D),
        light = true,
        scrim = lightOnSurface.copy(alpha = 0.48f),
        glassScrim = lightOnSurface.copy(alpha = 0.22f),
        mediaScrim = Color.Black.copy(alpha = 0.56f),
        onMedia = Color.White,
        onMediaMuted = Color.White.copy(alpha = 0.72f),
        glassBorder = lightOnSurface.copy(alpha = 0.10f),
        glassTintAlpha = 0.80f,
        disabledContainer = lightOnSurface.copy(alpha = 0.06f),
        onDisabled = lightOnSurface.copy(alpha = 0.38f),
        onDestructive = Color.White,
        destructiveContainer = Color(0xFFF9DDDB),
        onDestructiveContainer = Color(0xFF6B1B17),
    )

    val colors: GalleryPalette
        @Composable get() = LocalGalleryPalette.current
}

internal val LocalGalleryPalette = staticCompositionLocalOf { GalleryTheme.dark }

internal object GalleryTypography {
    val headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold)
    val headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp)
    val periodYear = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold)
    val periodMonth = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp)
    val titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    val titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp)
    val bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.25.sp)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp)
    val labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
}

internal fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
internal fun GalleryText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = GalleryTheme.colors.onSurface,
    style: TextStyle = GalleryTypography.bodyLarge,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val resolvedStyle = style.merge(color = color, textAlign = textAlign).let {
        if (isRtl) it.copy(letterSpacing = 0.sp) else it
    }
    val resolvedOverflow = if (maxLines == 1 && overflow == TextOverflow.Clip) {
        TextOverflow.Ellipsis
    } else {
        overflow
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = resolvedStyle,
        maxLines = maxLines,
        overflow = resolvedOverflow,
    )
}

@Composable
internal fun GalleryIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = GalleryTheme.colors.onSurface,
) {
    Image(
        painter = rememberVectorPainter(imageVector),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}
