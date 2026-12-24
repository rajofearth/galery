package rs.rajofearth.galery.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import rs.rajofearth.galery.ui.design.GalleryActionStyle
import rs.rajofearth.galery.ui.design.GalleryMotion
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySizes
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.theme.GalleryTheme

internal object GalleryDesign {
    val inset = GallerySpacing.lg
    val gap = GallerySpacing.sm
    val separation = GallerySpacing.md
    val icon = GallerySizes.icon
    val button = GallerySizes.visualButton
    val target = GallerySizes.touchTarget
    val dock = GallerySizes.dock
    val cover = GalleryShapes.cover
    val tileCover = GalleryShapes.tileCover
    val panel = GalleryShapes.panel
    val sheet = GalleryShapes.sheet
    const val viewerTintOpacity = 0.72f

    fun <T> spatial(): SpringSpec<T> = GalleryMotion.spatial()
    fun <T> effects(): SpringSpec<T> = GalleryMotion.effects()
}

internal val LocalGalleryGlass = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
internal fun Modifier.galleryPill(
    shape: Shape = CircleShape,
    backdrop: GlassBackdrop? = LocalGalleryGlass.current,
): Modifier {
    val colors = GalleryTheme.colors
    val tint = colors.surfaceContainer
    return if (backdrop == null) {
        clip(shape)
            .background(tint)
            .border(1.dp, colors.glassBorder, shape)
    } else {
        glassBackdrop(backdrop, shape, tint)
    }
}

@Composable
internal fun Modifier.galleryEntrance(destination: Any): Modifier {
    val progress = remember(destination) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, GalleryMotion.spatial()) }
    return graphicsLayer {
        val amount = progress.value.coerceIn(0f, 1f)
        alpha = 0.94f + amount * 0.06f
        translationY = (1f - amount) * GallerySpacing.xs.toPx()
    }
}

@Composable
internal fun GalleryIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = GallerySizes.touchTarget,
    tint: Color = GalleryTheme.colors.onSurface,
    enabled: Boolean = true,
) {
    rs.rajofearth.galery.ui.design.GalleryIconButton(
        icon = icon,
        label = label,
        onClick = onClick,
        modifier = modifier,
        size = size,
        tint = tint,
        enabled = enabled,
    )
}

@Composable
internal fun GalleryPillAction(
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    rs.rajofearth.galery.ui.design.GalleryPillAction(
        label = label,
        modifier = modifier,
        style = if (primary) GalleryActionStyle.Primary else GalleryActionStyle.Standard,
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
internal fun GallerySegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = GallerySpacing.lg,
    showIndicator: Boolean = true,
    enabled: Boolean = true,
) {
    rs.rajofearth.galery.ui.design.GallerySegment(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        horizontalPadding = horizontalPadding,
        showIndicator = showIndicator,
        enabled = enabled,
    )
}

@Composable
internal fun GalleryTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    horizontalPadding: Dp = GallerySpacing.lg,
    modifier: Modifier = Modifier,
    shape: Shape = GalleryShapes.pill,
) {
    rs.rajofearth.galery.ui.design.GalleryTabs(
        labels = labels,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        horizontalPadding = horizontalPadding,
        modifier = modifier,
        shape = shape,
    )
}
