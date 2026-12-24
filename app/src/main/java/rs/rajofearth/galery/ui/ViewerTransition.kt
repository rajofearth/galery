package rs.rajofearth.galery.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import rs.rajofearth.galery.data.MediaItem
import rs.rajofearth.galery.ui.design.GalleryMotion
import rs.rajofearth.galery.ui.theme.GalleryTheme
import kotlin.math.roundToInt

internal fun computeFittedRect(container: Size, aspectRatio: Float): Rect {
    if (container.width <= 0f || container.height <= 0f) return Rect.Zero
    val ratio = if (aspectRatio.isFinite() && aspectRatio > 0f) aspectRatio else 1f
    val containerAspect = container.width / container.height
    val fittedWidth: Float
    val fittedHeight: Float
    if (ratio >= containerAspect) {
        fittedWidth = container.width
        fittedHeight = container.width / ratio
    } else {
        fittedHeight = container.height
        fittedWidth = container.height * ratio
    }
    val left = (container.width - fittedWidth) / 2f
    val top = (container.height - fittedHeight) / 2f
    return Rect(left, top, left + fittedWidth, top + fittedHeight)
}

internal data class CropToFitFrame(
    val clipRect: Rect,
    val imageScale: Float,
    val imageOffset: Offset,
)

internal fun interpolateCropToFit(
    source: Rect,
    target: Rect,
    aspectRatio: Float,
    fraction: Float,
): CropToFitFrame {
    val t = fraction.coerceIn(0f, 1f)
    val ratio = if (aspectRatio.isFinite() && aspectRatio > 0f) aspectRatio else 1f
    val clipRect = lerp(source, target, t)

    val sourceImageRect = computeCroppedRect(source, ratio)
    val targetFittedLocal = computeFittedRect(target.size, ratio)
    val targetImageRect = targetFittedLocal.translate(target.topLeft)
    val imageRect = lerp(sourceImageRect, targetImageRect, t)

    val clipFitted = computeFittedRect(clipRect.size, ratio)
    val imageScale = if (clipFitted.width > 0f) {
        (imageRect.width / clipFitted.width).coerceAtLeast(1f)
    } else {
        1f
    }
    val imageOffset = imageRect.center - clipRect.center
    return CropToFitFrame(
        clipRect = clipRect,
        imageScale = imageScale,
        imageOffset = imageOffset,
    )
}

private fun computeCroppedRect(bounds: Rect, aspectRatio: Float): Rect {
    if (bounds.width <= 0f || bounds.height <= 0f) return bounds
    val boundsAspect = bounds.width / bounds.height
    val croppedWidth: Float
    val croppedHeight: Float
    if (aspectRatio >= boundsAspect) {
        croppedHeight = bounds.height
        croppedWidth = bounds.height * aspectRatio
    } else {
        croppedWidth = bounds.width
        croppedHeight = bounds.width / aspectRatio
    }
    val center = bounds.center
    return Rect(
        left = center.x - croppedWidth / 2f,
        top = center.y - croppedHeight / 2f,
        right = center.x + croppedWidth / 2f,
        bottom = center.y + croppedHeight / 2f,
    )
}

internal sealed interface ViewerTransitionPhase {
    data class Opening(
        val item: MediaItem,
        val sourceRect: Rect,
        val thumbnail: MemoryCache.Key?,
    ) : ViewerTransitionPhase

    data object Open : ViewerTransitionPhase

    data class Closing(
        val item: MediaItem,
        val fromRect: Rect,
        val targetRect: Rect?,
        val thumbnail: MemoryCache.Key?,
        val initialVelocity: Float = 0f,
    ) : ViewerTransitionPhase
}

@Composable
internal fun ViewerTransitionOverlay(
    phase: ViewerTransitionPhase,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    initialScrimAlpha: Float = 1f,
) {
    if (phase is ViewerTransitionPhase.Open) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val finishCallback by rememberUpdatedState(onFinished)

    val item: MediaItem
    val thumbnail: MemoryCache.Key?
    when (phase) {
        is ViewerTransitionPhase.Opening -> {
            item = phase.item
            thumbnail = phase.thumbnail
        }
        is ViewerTransitionPhase.Closing -> {
            item = phase.item
            thumbnail = phase.thumbnail
        }
        ViewerTransitionPhase.Open -> return
    }

    val cachedBitmap = remember(context, thumbnail) {
        thumbnail?.let { key ->
            val cached = SingletonImageLoader.get(context).memoryCache?.get(key)?.image
            (cached as? BitmapImage)?.bitmap?.asImageBitmap()
        }
    }
    var decodedAspect by remember(item.key, cachedBitmap) {
        val initial = if (cachedBitmap != null && cachedBitmap.width > 0 && cachedBitmap.height > 0) {
            cachedBitmap.width.toFloat() / cachedBitmap.height.toFloat()
        } else {
            item.aspectRatio
        }
        mutableFloatStateOf(initial)
    }

    val proxyModel = remember(context, item.key, thumbnail) {
        ImageRequest.Builder(context)
            .data(item.contentUri)
            .placeholderMemoryCacheKey(thumbnail)
            .crossfade(false)
            .apply {
                if (item.isVideo) {
                    decoderFactory { result, options, _ -> VideoFrameDecoder(result.source, options) }
                }
            }
            .build()
    }

    val progress = remember(phase) {
        Animatable(if (phase is ViewerTransitionPhase.Opening) 0f else 1f)
    }

    LaunchedEffect(phase) {
        when (phase) {
            is ViewerTransitionPhase.Opening -> {
                progress.animateTo(1f, animationSpec = GalleryMotion.spatial())
                finishCallback()
            }
            is ViewerTransitionPhase.Closing -> {
                val velocity = if (phase.targetRect != null && phase.initialVelocity > 0f) {
                    val distance = (phase.fromRect.center - phase.targetRect.center)
                        .getDistance()
                        .coerceAtLeast(300f)
                    -(phase.initialVelocity / distance).coerceAtMost(8f)
                } else {
                    0f
                }
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = GalleryMotion.spatial(),
                    initialVelocity = velocity,
                )
                finishCallback()
            }
            ViewerTransitionPhase.Open -> Unit
        }
    }

    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val p = progress.value.coerceIn(0f, 1f)
    val scrimAlpha = when (phase) {
        is ViewerTransitionPhase.Opening -> p
        is ViewerTransitionPhase.Closing -> (p * initialScrimAlpha).coerceIn(0f, 1f)
        ViewerTransitionPhase.Open -> 0f
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.positionInRoot() }
            .background(GalleryTheme.dark.background.copy(alpha = scrimAlpha)),
    ) {
        val containerSize = Size(
            width = constraints.maxWidth.toFloat(),
            height = constraints.maxHeight.toFloat(),
        )
        val aspect = decodedAspect

        val fallbackClosing = phase is ViewerTransitionPhase.Closing && phase.targetRect == null
        val frame: CropToFitFrame
        val contentAlpha: Float
        val extraScale: Float

        when (phase) {
            is ViewerTransitionPhase.Opening -> {
                val localSource = phase.sourceRect.translate(-rootOrigin)
                val target = computeFittedRect(containerSize, aspect)
                frame = interpolateCropToFit(localSource, target, aspect, p)
                contentAlpha = 1f
                extraScale = 1f
            }
            is ViewerTransitionPhase.Closing -> {
                val localFrom = phase.fromRect.translate(-rootOrigin)
                val localTarget = phase.targetRect?.translate(-rootOrigin)
                if (localTarget != null) {
                    frame = interpolateCropToFit(localTarget, localFrom, aspect, p)
                    contentAlpha = 1f
                    extraScale = 1f
                } else {
                    frame = CropToFitFrame(
                        clipRect = localFrom,
                        imageScale = 1f,
                        imageOffset = Offset.Zero,
                    )
                    contentAlpha = p
                    extraScale = 0.92f + 0.08f * p
                }
            }
            ViewerTransitionPhase.Open -> return@BoxWithConstraints
        }

        val clipWidthDp = with(density) { frame.clipRect.width.coerceAtLeast(0f).toDp() }
        val clipHeightDp = with(density) { frame.clipRect.height.coerceAtLeast(0f).toDp() }

        Box(
            Modifier
                .offset {
                    IntOffset(
                        frame.clipRect.left.roundToInt(),
                        frame.clipRect.top.roundToInt(),
                    )
                }
                .size(width = clipWidthDp, height = clipHeightDp)
                .graphicsLayer {
                    alpha = contentAlpha
                    if (fallbackClosing) {
                        scaleX = extraScale
                        scaleY = extraScale
                    }
                }
                .clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            val imageModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = frame.imageScale
                    scaleY = frame.imageScale
                    translationX = frame.imageOffset.x
                    translationY = frame.imageOffset.y
                }
            if (cachedBitmap != null) {
                Image(
                    bitmap = cachedBitmap,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = imageModifier,
                )
            } else {
                AsyncImage(
                    model = proxyModel,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    onSuccess = { success ->
                        val intrinsic = success.painter.intrinsicSize
                        if (intrinsic.width > 0f && intrinsic.height > 0f &&
                            intrinsic.width.isFinite() && intrinsic.height.isFinite()
                        ) {
                            decodedAspect = intrinsic.width / intrinsic.height
                        }
                    },
                    modifier = imageModifier,
                )
            }
        }
    }
}
