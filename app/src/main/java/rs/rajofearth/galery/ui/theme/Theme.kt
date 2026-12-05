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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
) {
    val surface get() = background
}

internal object GalleryTheme {
    val dark = GalleryPalette(
        primary = Color(0xFFB7DAFF),
        onPrimary = Color(0xFF102436),
        background = Color.Black,
        surfaceContainerLow = Color(0xFF131517),
        surfaceContainer = Color(0xFF1C1C1E),
        surfaceContainerHigh = Color(0xFF222528),
        surfaceContainerHighest = Color(0xFF2A2D30),
        onSurface = Color(0xFFF6F7F8),
        onSurfaceVariant = Color(0xFFA9AFB5),
        outlineVariant = Color(0xFF34383C),
        error = Color(0xFFFFB4AB),
        light = false,
    )

    val light = GalleryPalette(
        primary = Color(0xFF245887),
        onPrimary = Color.White,
        background = Color(0xFFF8FAFC),
        surfaceContainerLow = Color(0xFFF1F4F7),
        surfaceContainer = Color(0xFFE8EDF2),
        surfaceContainerHigh = Color(0xFFDFE6EE),
        surfaceContainerHighest = Color(0xFFD6E0EA),
        onSurface = Color(0xFF141B23),
        onSurfaceVariant = Color(0xFF344252),
        outlineVariant = Color(0xFFCCD5DF),
        error = Color(0xFF9E322D),
        light = true,
    )

    val colors: GalleryPalette
        @Composable get() = LocalGalleryPalette.current
}

internal val LocalGalleryPalette = staticCompositionLocalOf { GalleryTheme.dark }

internal object GalleryTypography {
    val headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
    val headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp)
    val titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp)
    val titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    val titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp)
    val bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.25.sp)
    val bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp)
    val labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
}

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
    BasicText(
        text = text,
        modifier = modifier,
        style = style.merge(color = color, textAlign = textAlign),
        maxLines = maxLines,
        overflow = overflow,
    )
}

@Composable
internal fun GalleryIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = GalleryTheme.colors.onSurface,
) {
    Image(
        painter = rememberVectorPainter(imageVector),
        contentDescription = contentDescription,
        modifier = modifier.size(24.dp),
        colorFilter = ColorFilter.tint(tint),
    )
}
