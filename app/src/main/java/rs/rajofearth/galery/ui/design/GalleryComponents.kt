package rs.rajofearth.galery.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import rs.rajofearth.galery.ui.GallerySheet
import rs.rajofearth.galery.ui.GlassFrame
import rs.rajofearth.galery.ui.galleryPill
import rs.rajofearth.galery.ui.theme.GalleryIcon
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography
import rs.rajofearth.galery.ui.theme.tabular
import kotlin.math.abs

@Composable
internal fun Modifier.galleryFocusRing(
    interaction: InteractionSource,
    shape: Shape = GalleryShapes.pill,
): Modifier {
    val focused by interaction.collectIsFocusedAsState()
    return if (focused) border(2.dp, GalleryTheme.colors.primary, shape) else this
}

@Composable
internal fun Modifier.galleryPressMotion(interaction: InteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.97f else 1f,
        GalleryMotion.spatial(),
        label = "Control press",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
internal fun GalleryIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = GallerySizes.touchTarget,
    visualSize: Dp? = null,
    glass: Boolean = false,
    tint: Color = GalleryTheme.colors.onSurface,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val resolvedTint = if (enabled) tint else tint.copy(alpha = tint.alpha * 0.38f)
    if (visualSize != null) {
        Box(
            modifier
                .sizeIn(minWidth = GallerySizes.touchTarget, minHeight = GallerySizes.touchTarget)
                .clip(GalleryShapes.pill)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(visualSize)
                    .then(if (glass) Modifier.galleryPill() else Modifier.clip(GalleryShapes.pill))
                    .galleryFocusRing(interaction, GalleryShapes.pill),
                contentAlignment = Alignment.Center,
            ) {
                GalleryIcon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.galleryPressMotion(interaction),
                    size = GallerySizes.icon,
                    tint = resolvedTint,
                )
            }
        }
    } else {
        val targetSize = if (size > GallerySizes.touchTarget) size else GallerySizes.touchTarget
        Box(
            modifier
                .sizeIn(minWidth = targetSize, minHeight = targetSize)
                .then(if (glass) Modifier.galleryPill() else Modifier.clip(GalleryShapes.pill))
                .galleryFocusRing(interaction, GalleryShapes.pill)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            GalleryIcon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.galleryPressMotion(interaction),
                size = GallerySizes.icon,
                tint = resolvedTint,
            )
        }
    }
}

internal enum class GalleryActionStyle {
    Standard,
    Primary,
    Destructive,
}

@Composable
internal fun GalleryPillAction(
    label: String,
    modifier: Modifier = Modifier,
    style: GalleryActionStyle = GalleryActionStyle.Standard,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = GalleryTheme.colors
    val resolvedStyle = if (primary && style == GalleryActionStyle.Standard) {
        GalleryActionStyle.Primary
    } else {
        style
    }
    val fill = when {
        !enabled -> Modifier.clip(GalleryShapes.pill).background(colors.disabledContainer)
        resolvedStyle == GalleryActionStyle.Primary -> Modifier.clip(GalleryShapes.pill).background(colors.primary)
        resolvedStyle == GalleryActionStyle.Destructive -> Modifier.clip(GalleryShapes.pill).background(colors.destructiveContainer)
        else -> Modifier.galleryPill()
    }
    val textColor = when {
        !enabled -> colors.onDisabled
        resolvedStyle == GalleryActionStyle.Primary -> colors.onPrimary
        resolvedStyle == GalleryActionStyle.Destructive -> colors.onDestructiveContainer
        else -> colors.onSurface
    }
    Box(
        modifier
            .then(fill)
            .galleryFocusRing(interaction, GalleryShapes.pill)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = GallerySizes.touchTarget)
            .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        GalleryText(
            text = label,
            modifier = Modifier.galleryPressMotion(interaction),
            color = textColor,
            style = GalleryTypography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun GalleryTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = GalleryTheme.colors.primary,
    destructive: Boolean = false,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = GalleryTheme.colors
    val textColor = when {
        !enabled -> colors.onDisabled
        destructive -> colors.destructive
        else -> color
    }
    Box(
        modifier
            .clip(GalleryShapes.pill)
            .galleryFocusRing(interaction, GalleryShapes.pill)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = GallerySizes.touchTarget)
            .padding(horizontal = GallerySpacing.md, vertical = GallerySpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        GalleryText(
            text = label,
            modifier = Modifier.galleryPressMotion(interaction),
            color = textColor,
            style = GalleryTypography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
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
    val colors = GalleryTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val fill by animateColorAsState(
        when {
            selected && showIndicator && enabled -> colors.surfaceContainerHighest
            selected && showIndicator -> colors.disabledContainer
            else -> Color.Transparent
        },
        GalleryMotion.effects(),
        label = "Segment selection",
    )
    val textColor by animateColorAsState(
        when {
            !enabled -> colors.onDisabled
            selected -> colors.onSurface
            else -> colors.onSurfaceVariant
        },
        GalleryMotion.effects(),
        label = "Segment label",
    )
    Box(
        modifier
            .clip(GalleryShapes.pill)
            .background(fill)
            .galleryFocusRing(interaction, GalleryShapes.pill)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Tab,
                onClick = onClick,
            )
            .heightIn(min = GallerySizes.touchTarget)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        GalleryText(
            text = label,
            modifier = Modifier.galleryPressMotion(interaction),
            color = textColor,
            style = GalleryTypography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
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
    if (labels.isEmpty()) return
    val colors = GalleryTheme.colors
    val indicatorColor = colors.surfaceContainerHighest
    val indicator by animateFloatAsState(
        selectedIndex.coerceIn(0, labels.lastIndex).toFloat(),
        GalleryMotion.effects(),
        label = "Tab indicator",
    )
    Row(
        modifier
            .galleryPill(shape = shape)
            .selectableGroup()
            .width(IntrinsicSize.Max)
            .padding(GallerySpacing.xs)
            .drawBehind {
                val segmentWidth = size.width / labels.size
                val slot = if (layoutDirection == LayoutDirection.Ltr) indicator else labels.lastIndex - indicator
                drawRoundRect(
                    color = indicatorColor,
                    topLeft = Offset(segmentWidth * slot, 0f),
                    size = Size(segmentWidth, size.height),
                    cornerRadius = CornerRadius(size.height / 2f),
                )
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            GallerySegment(
                label = label,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f),
                horizontalPadding = horizontalPadding,
                showIndicator = false,
            )
        }
    }
}

@Composable
internal fun GallerySwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = GalleryTheme.colors
    val trackColor by animateColorAsState(
        when {
            !enabled -> colors.disabledContainer
            checked -> colors.primary
            else -> colors.surfaceContainerHighest
        },
        GalleryMotion.effects(),
        label = "Switch track",
    )
    val thumbColor by animateColorAsState(
        when {
            !enabled -> colors.onDisabled
            checked -> colors.onPrimary
            else -> colors.onSurfaceVariant
        },
        GalleryMotion.effects(),
        label = "Switch thumb",
    )
    val thumbOffset by animateDpAsState(
        if (checked) 24.dp else 4.dp,
        GalleryMotion.effects(),
        label = "Switch position",
    )
    val interaction = remember { MutableInteractionSource() }
    val showBorder = !checked && enabled

    val switchTrack = @Composable { trackModifier: Modifier ->
        Box(
            trackModifier
                .size(width = 48.dp, height = 28.dp)
                .clip(GalleryShapes.pill)
                .then(if (showBorder) Modifier.border(1.dp, colors.outlineVariant, GalleryShapes.pill) else Modifier)
                .drawBehind {
                    drawRect(trackColor)
                    val thumbDiameter = 20.dp.toPx()
                    val offsetPx = thumbOffset.toPx()
                    val left = if (layoutDirection == LayoutDirection.Ltr) offsetPx else size.width - offsetPx - thumbDiameter
                    drawCircle(
                        color = thumbColor,
                        radius = thumbDiameter / 2f,
                        center = Offset(left + thumbDiameter / 2f, size.height / 2f),
                    )
                },
        )
    }

    if (onCheckedChange != null) {
        Box(
            modifier
                .sizeIn(minWidth = GallerySizes.touchTarget, minHeight = GallerySizes.touchTarget)
                .clip(GalleryShapes.pill)
                .toggleable(
                    value = checked,
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                ),
            contentAlignment = Alignment.Center,
        ) {
            switchTrack(Modifier.galleryFocusRing(interaction, GalleryShapes.pill))
        }
    } else {
        switchTrack(modifier)
    }
}

@Composable
internal fun GalleryRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val colors = GalleryTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .galleryFocusRing(interaction, GalleryShapes.cover)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = GallerySizes.touchTarget)
            .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GalleryIcon(
            imageVector = if (selected) GalleryIcons.RadioChecked else GalleryIcons.RadioUnchecked,
            contentDescription = null,
            size = GallerySizes.icon,
            tint = when {
                !enabled -> colors.onDisabled
                selected -> colors.primary
                else -> colors.onSurfaceVariant
            },
        )
        Column(Modifier.weight(1f)) {
            GalleryText(
                text = label,
                color = if (enabled) colors.onSurface else colors.onDisabled,
                style = GalleryTypography.titleMedium,
            )
            if (subtitle != null) {
                GalleryText(
                    text = subtitle,
                    color = if (enabled) colors.onSurfaceVariant else colors.onDisabled,
                    style = GalleryTypography.bodyMedium,
                )
            }
        }
    }
}

@Composable
internal fun GalleryListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingTint: Color = GalleryTheme.colors.onSurface,
    trailing: (@Composable () -> Unit)? = null,
    showChevron: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = GalleryTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val titleColor = when {
        !enabled -> colors.onDisabled
        destructive -> colors.destructive
        else -> colors.onSurface
    }
    val iconColor = when {
        !enabled -> colors.onDisabled
        destructive -> colors.destructive
        else -> leadingTint
    }
    Row(
        modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .galleryFocusRing(interaction, GalleryShapes.cover)
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            enabled = enabled,
                            role = Role.Button,
                            onClick = onClick,
                        )
                } else {
                    Modifier
                },
            )
            .heightIn(min = GallerySizes.dock)
            .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            GalleryIcon(
                imageVector = leadingIcon,
                contentDescription = null,
                size = GallerySizes.icon,
                tint = iconColor,
            )
        }
        Column(Modifier.weight(1f)) {
            GalleryText(
                text = title,
                color = titleColor,
                style = GalleryTypography.titleMedium,
            )
            if (subtitle != null) {
                GalleryText(
                    text = subtitle,
                    color = if (enabled) colors.onSurfaceVariant else colors.onDisabled,
                    style = GalleryTypography.bodyMedium,
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else if (showChevron) {
            GalleryIcon(
                imageVector = GalleryIcons.ChevronRight,
                contentDescription = null,
                size = GallerySizes.icon,
                tint = if (enabled) colors.onSurfaceVariant else colors.onDisabled,
            )
        }
    }
}

@Composable
internal fun GalleryCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = GalleryTheme.colors
    Column(
        modifier
            .clip(GalleryShapes.panel)
            .background(colors.surfaceContainer)
            .then(if (colors.light) Modifier.border(1.dp, colors.glassBorder, GalleryShapes.panel) else Modifier),
        content = content,
    )
}

@Composable
internal fun GalleryDivider(
    modifier: Modifier = Modifier,
    horizontalInset: Dp = 0.dp,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .height(1.dp)
            .background(GalleryTheme.colors.outlineVariant),
    )
}

@Composable
internal fun GalleryProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(clamped, GalleryMotion.effects(), label = "Progress bar")
    val colors = GalleryTheme.colors
    Box(
        modifier
            .fillMaxWidth()
            .height(GallerySpacing.xs)
            .clip(GalleryShapes.pill)
            .background(colors.surfaceContainerHighest)
            .drawBehind {
                val width = size.width * animated.coerceIn(0f, 1f)
                val left = if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - width
                if (width > 0f) {
                    drawRoundRect(
                        color = colors.primary,
                        topLeft = Offset(left, 0f),
                        size = Size(width, size.height),
                        cornerRadius = CornerRadius(minOf(width, size.height) / 2f),
                    )
                }
            }
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) },
    )
}

@Composable
internal fun GallerySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
    contentDescription: String? = null,
    centerDetent: Float? = null,
    onMedia: Boolean = false,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = GalleryTheme.colors
    val haptics = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val update by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onValueChangeFinished)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
    val detentWindow = span * GalleryMotion.detentThreshold
    var widthPx by remember { mutableFloatStateOf(1f) }
    var rawDrag by remember { mutableFloatStateOf(value) }
    var snappedToDetent by remember { mutableStateOf(false) }

    fun applyDetent(candidate: Float, notifyHaptic: Boolean): Float {
        val clamped = candidate.coerceIn(valueRange)
        if (centerDetent != null && abs(clamped - centerDetent) <= detentWindow) {
            if (notifyHaptic && !snappedToDetent) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            snappedToDetent = true
            return centerDetent
        }
        snappedToDetent = false
        return clamped
    }

    val inactiveColor = when {
        onMedia -> colors.onMedia.copy(alpha = 0.30f)
        !enabled -> colors.disabledContainer
        else -> colors.surfaceContainerHighest
    }
    val activeColor = when {
        onMedia -> colors.onMedia
        !enabled -> colors.onDisabled
        else -> colors.primary
    }
    val thumbColor = when {
        onMedia -> colors.onMedia
        !enabled -> colors.onDisabled
        else -> colors.primary
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(GallerySizes.touchTarget)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .semantics {
                if (contentDescription != null) this.contentDescription = contentDescription
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(valueRange), valueRange)
                if (enabled) {
                    setProgress { target ->
                        update(target.coerceIn(valueRange))
                        finish?.invoke()
                        true
                    }
                }
            }
            .pointerInput(valueRange, enabled, isRtl, centerDetent) {
                if (!enabled) return@pointerInput
                if (centerDetent != null) {
                    detectTapGestures(
                        onDoubleTap = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            update(centerDetent.coerceIn(valueRange))
                            finish?.invoke()
                        },
                        onTap = { tap ->
                            val usableWidth = size.width.toFloat().coerceAtLeast(1f)
                            val rawFraction = (tap.x / usableWidth).coerceIn(0f, 1f)
                            val fraction = if (isRtl) 1f - rawFraction else rawFraction
                            val next = applyDetent(valueRange.start + span * fraction, notifyHaptic = true)
                            update(next)
                            finish?.invoke()
                        },
                    )
                } else {
                    detectTapGestures { tap ->
                        val usableWidth = size.width.toFloat().coerceAtLeast(1f)
                        val rawFraction = (tap.x / usableWidth).coerceIn(0f, 1f)
                        val fraction = if (isRtl) 1f - rawFraction else rawFraction
                        update((valueRange.start + span * fraction).coerceIn(valueRange))
                        finish?.invoke()
                    }
                }
            }
            .draggable(
                state = rememberDraggableState { delta ->
                    val signed = if (isRtl) -delta else delta
                    rawDrag = (rawDrag + signed * span / widthPx.coerceAtLeast(1f)).coerceIn(valueRange)
                    update(applyDetent(rawDrag, notifyHaptic = true))
                },
                orientation = Orientation.Horizontal,
                enabled = enabled,
                onDragStarted = {
                    rawDrag = value.coerceIn(valueRange)
                    snappedToDetent = centerDetent != null && abs(rawDrag - centerDetent) <= detentWindow
                },
                onDragStopped = { finish?.invoke() },
            ),
    ) {
        val thumbRadius = if (onMedia) 4.dp.toPx() else 6.dp.toPx()
        val trackHeight = if (onMedia) 4.dp.toPx() else 4.dp.toPx()
        val edge = thumbRadius
        val trackLength = (size.width - edge * 2f).coerceAtLeast(1f)
        val top = center.y - trackHeight / 2f
        val corner = CornerRadius(trackHeight / 2f)

        drawRoundRect(
            color = inactiveColor,
            topLeft = Offset(edge, top),
            size = Size(trackLength, trackHeight),
            cornerRadius = corner,
        )

        val valueFraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
        val valueX = if (layoutDirection == LayoutDirection.Rtl) {
            size.width - edge - trackLength * valueFraction
        } else {
            edge + trackLength * valueFraction
        }

        if (centerDetent != null) {
            val detentFraction = ((centerDetent - valueRange.start) / span).coerceIn(0f, 1f)
            val detentX = if (layoutDirection == LayoutDirection.Rtl) {
                size.width - edge - trackLength * detentFraction
            } else {
                edge + trackLength * detentFraction
            }
            val startX = minOf(detentX, valueX)
            val fillWidth = abs(valueX - detentX)
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(startX, top),
                    size = Size(fillWidth, trackHeight),
                    cornerRadius = corner,
                )
            }
            drawCircle(
                color = colors.onSurfaceVariant,
                radius = 2.dp.toPx(),
                center = Offset(detentX, center.y),
            )
        } else {
            val fillWidth = trackLength * valueFraction
            if (fillWidth > 0f) {
                val fillLeft = if (layoutDirection == LayoutDirection.Rtl) valueX else edge
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(fillLeft, top),
                    size = Size(fillWidth, trackHeight),
                    cornerRadius = corner,
                )
            }
        }

        if (enabled || !onMedia) {
            drawCircle(
                color = thumbColor,
                radius = thumbRadius,
                center = Offset(valueX, center.y),
            )
        }
    }
}

@Composable
internal fun GalleryTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    leadingIcon: ImageVector? = null,
    error: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    shape: Shape = GalleryShapes.pill,
    imeAction: ImeAction = ImeAction.Done,
    onAction: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    clearLabel: String? = null,
) {
    val colors = GalleryTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val borderColor = when {
        error != null -> colors.error
        focused -> colors.primary
        else -> colors.outlineVariant
    }
    val textStyle = GalleryTypography.bodyLarge
        .merge(color = if (enabled) colors.onSurface else colors.onDisabled)
        .let { if (isRtl) it.copy(letterSpacing = 0.sp) else it }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(GallerySpacing.xs)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = GallerySizes.touchTarget)
                .clip(shape)
                .background(if (enabled) colors.surfaceContainer else colors.disabledContainer)
                .border(1.dp, borderColor, shape)
                .padding(start = GallerySpacing.lg, end = if (clearLabel != null && value.isNotEmpty() && enabled) GallerySpacing.xs else GallerySpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                GalleryIcon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    size = GallerySizes.icon,
                    tint = if (enabled) colors.onSurfaceVariant else colors.onDisabled,
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .padding(vertical = GallerySpacing.md),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    GalleryText(
                        text = placeholder,
                        color = if (enabled) colors.onSurfaceVariant else colors.onDisabled,
                        style = GalleryTypography.bodyLarge,
                        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
                    enabled = enabled,
                    singleLine = singleLine,
                    textStyle = textStyle,
                    cursorBrush = SolidColor(colors.primary),
                    interactionSource = interaction,
                    keyboardOptions = KeyboardOptions(imeAction = imeAction),
                    keyboardActions = KeyboardActions(
                        onDone = { onAction?.invoke() },
                        onSearch = { onAction?.invoke() },
                        onGo = { onAction?.invoke() },
                        onSend = { onAction?.invoke() },
                    ),
                )
            }
            if (clearLabel != null && value.isNotEmpty() && enabled) {
                GalleryIconButton(
                    icon = GalleryIcons.Backspace,
                    label = clearLabel,
                    onClick = { onValueChange("") },
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        if (error != null) {
            GalleryText(
                text = error,
                modifier = Modifier
                    .padding(horizontal = GallerySpacing.lg)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.error,
                style = GalleryTypography.bodySmall,
            )
        }
    }
}

@Composable
internal fun GalleryPopup(
    open: Boolean,
    onClose: () -> Unit,
    preferBelow: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = open
    if (visibility.isIdle && !open) return
    val margin = with(LocalDensity.current) { GallerySpacing.md.roundToPx() }
    val position = remember(margin, preferBelow) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val right = anchorBounds.right - popupContentSize.width
                val start = if (layoutDirection == LayoutDirection.Ltr) right else anchorBounds.left
                val above = anchorBounds.top - popupContentSize.height - margin
                val below = anchorBounds.bottom + margin
                val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
                val maxY = (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)
                val y = when {
                    preferBelow && below + popupContentSize.height <= windowSize.height - margin -> below
                    above >= margin -> above
                    else -> below
                }
                return IntOffset(start.coerceIn(margin, maxX), y.coerceIn(margin, maxY))
            }
        }
    }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onClose,
        properties = PopupProperties(focusable = open),
    ) {
        AnimatedVisibility(
            visibleState = visibility,
            enter = fadeIn(GalleryMotion.effects()) + scaleIn(GalleryMotion.spatial(), initialScale = 0.96f),
            exit = fadeOut(GalleryMotion.effects()) + scaleOut(GalleryMotion.spatial(), targetScale = 0.98f),
        ) {
            Column(
                Modifier
                    .widthIn(min = 164.dp, max = 240.dp)
                    .galleryPill(GalleryShapes.panel)
                    .padding(vertical = GallerySpacing.xs),
                content = content,
            )
        }
    }
}

@Composable
internal fun GalleryMenuRow(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = GalleryTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val color = when {
        !enabled -> colors.onDisabled
        destructive -> colors.destructive
        else -> colors.onSurface
    }
    val rowModifier = if (selected != null) {
        Modifier.selectable(
            selected = selected,
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            role = Role.RadioButton,
            onClick = onClick,
        )
    } else {
        Modifier.clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = GallerySizes.touchTarget)
            .galleryFocusRing(interaction, GalleryShapes.tileCover)
            .then(rowModifier)
            .padding(horizontal = GallerySpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            GalleryIcon(
                imageVector = icon,
                contentDescription = null,
                size = GallerySizes.icon,
                tint = color,
            )
        }
        GalleryText(
            text = label,
            modifier = Modifier.weight(1f),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected == true) {
            GalleryIcon(
                imageVector = GalleryIcons.Check,
                contentDescription = null,
                size = GallerySizes.iconSmall,
                tint = colors.primary,
            )
        }
    }
}

@Composable
internal fun GalleryConfirmSheet(
    title: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    body: String? = null,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    frameAtDraw: (() -> GlassFrame?)? = null,
) {
    GallerySheet(
        onDismissRequest = onDismiss,
        frameAtDraw = frameAtDraw,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = GallerySpacing.lg,
                    end = GallerySpacing.lg,
                    bottom = GallerySpacing.lg,
                ),
            verticalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        ) {
            GalleryText(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = GalleryTypography.titleLarge,
            )
            if (body != null) {
                GalleryText(
                    text = body,
                    color = GalleryTheme.colors.onSurfaceVariant,
                    style = GalleryTypography.bodyMedium,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
            ) {
                GalleryPillAction(
                    label = cancelLabel,
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss,
                )
                GalleryPillAction(
                    label = confirmLabel,
                    modifier = Modifier.weight(1f),
                    style = if (destructive) GalleryActionStyle.Destructive else GalleryActionStyle.Primary,
                    enabled = confirmEnabled,
                    onClick = onConfirm,
                )
            }
        }
    }
}

@Composable
internal fun GalleryLoadingIndicator(modifier: Modifier = Modifier) {
    val colors = GalleryTheme.colors
    val rotation by rememberInfiniteTransition(label = "Gallery loading").animateFloat(
        initialValue = -90f,
        targetValue = 270f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "Loading arc",
    )
    Canvas(
        modifier
            .size(GallerySizes.iconLarge)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
    ) {
        val width = 2.dp.toPx()
        val bounds = Size(size.width - width, size.height - width)
        val start = Offset(width / 2f, width / 2f)
        val stroke = Stroke(width, cap = StrokeCap.Round)
        drawArc(colors.outlineVariant, 0f, 360f, false, start, bounds, style = stroke)
        drawArc(colors.onSurface, rotation, 88f, false, start, bounds, style = stroke)
    }
}

@Composable
internal fun GalleryBadge(
    text: String,
    modifier: Modifier = Modifier,
    onMedia: Boolean = true,
) {
    val colors = GalleryTheme.colors
    val background = if (onMedia) colors.mediaScrim else colors.surfaceContainerHigh
    val contentColor = if (onMedia) colors.onMedia else colors.onSurfaceVariant
    Box(
        modifier
            .clip(GalleryShapes.badge)
            .background(background)
            .padding(horizontal = GallerySpacing.sm, vertical = GallerySpacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        GalleryText(
            text = text,
            color = contentColor,
            style = GalleryTypography.labelSmall.tabular(),
            maxLines = 1,
        )
    }
}
