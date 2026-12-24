package rs.rajofearth.galery.ui

import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import rs.rajofearth.galery.ui.theme.GalleryTheme
import kotlin.math.roundToInt

private const val SAMPLE_EDGE_PX = 96
private const val SAMPLE_INTERVAL_MS = 96L
private const val CAPTURE_RETRY_DELAY_MS = 500L

internal class GlassBackdrop(internal val source: GraphicsLayer, val enabled: Boolean) {
    internal var sourceOrigin = Offset.Unspecified
    internal val updates = Channel<Unit>(Channel.CONFLATED)

    fun invalidate() {
        updates.trySend(Unit)
    }

    internal var frame by mutableStateOf<GlassFrame?>(null)
    internal val scrollObserver = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (consumed != Offset.Zero) invalidate()
            return Offset.Zero
        }
    }
}

internal data class GlassFrame(val bitmap: ImageBitmap, val origin: Offset, val size: IntSize)

@Composable
internal fun rememberGlassBackdrop(enabled: Boolean = true): GlassBackdrop {
    val source = rememberGraphicsLayer()
    val sample = rememberGraphicsLayer()
    val colors = GalleryTheme.colors
    val background = colors.background
    val backdrop = remember(source, enabled, background) { GlassBackdrop(source, enabled) }
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var started by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(backdrop, sample, enabled, started, density, direction) {
        if (!enabled || !started) return@LaunchedEffect
        backdrop.invalidate()
        for (update in backdrop.updates) {
            withFrameNanos {}
            val size = source.size
            val origin = backdrop.sourceOrigin
            if (size.width > 0 && size.height > 0 && origin != Offset.Unspecified) {
                val scale = minOf(1f, SAMPLE_EDGE_PX.toFloat() / maxOf(size.width, size.height))
                val small = IntSize(
                    (size.width * scale).roundToInt().coerceAtLeast(1),
                    (size.height * scale).roundToInt().coerceAtLeast(1),
                )
                sample.record(density, direction, small) {
                    drawRect(background)
                    scale(small.width.toFloat() / size.width, small.height.toFloat() / size.height, Offset.Zero) {
                        drawLayer(source)
                    }
                }
                val blurred = try {
                    val capture = sample.toImageBitmap().asAndroidBitmap()
                    withContext(Dispatchers.Default) {
                        var pixels: Bitmap? = null
                        try {
                            pixels = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                capture.config == Bitmap.Config.HARDWARE
                            ) {
                                capture.copy(Bitmap.Config.ARGB_8888, false)
                            } else {
                                capture
                            }
                            pixels?.let { GaussianBlur.blur(it, 3).asImageBitmap() }
                        } finally {
                            if (pixels != null && pixels !== capture) pixels.recycle()
                            capture.recycle()
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: RuntimeException) {
                    Log.w("GaleryGlass", "Could not capture backdrop", error)
                    backdrop.frame = null
                    delay(CAPTURE_RETRY_DELAY_MS)
                    continue
                }
                backdrop.frame = blurred?.let { GlassFrame(it, origin, size) }
            }
            delay(SAMPLE_INTERVAL_MS)
        }
    }
    return backdrop
}

internal fun Modifier.glassBackdropSource(backdrop: GlassBackdrop): Modifier =
    nestedScroll(backdrop.scrollObserver)
        .graphicsLayer()
        .onGloballyPositioned {
            val nextOrigin = it.positionOnScreen()
            if (backdrop.sourceOrigin != nextOrigin) {
                backdrop.sourceOrigin = nextOrigin
                backdrop.invalidate()
            }
        }
        .drawWithContent {
            backdrop.source.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.source)
            backdrop.invalidate()
        }

@Composable
internal fun Modifier.glassBackdrop(
    backdrop: GlassBackdrop,
    shape: Shape,
    tint: Color,
): Modifier {
    return sampledGlass(shape, tint) { backdrop.frame }
}

@Composable
internal fun Modifier.sampledGlass(shape: Shape, tint: Color, frameAtDraw: () -> GlassFrame?): Modifier {
    val colors = GalleryTheme.colors
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    return clip(shape)
        .onGloballyPositioned { origin = it.positionOnScreen() }
        .drawWithContent {
            val frame = frameAtDraw()
            val hasFrame = frame != null && frame.origin != Offset.Unspecified && origin != Offset.Unspecified
            if (hasFrame) {
                val offset = frame.origin - origin
                drawImage(
                    image = frame.bitmap,
                    dstOffset = IntOffset(offset.x.roundToInt(), offset.y.roundToInt()),
                    dstSize = frame.size,
                    filterQuality = FilterQuality.Low,
                    alpha = 1f,
                )
            }
            val resolvedTint = when {
                !hasFrame && tint.alpha == 1f -> tint
                tint.alpha == 1f -> tint.copy(alpha = colors.glassTintAlpha)
                else -> tint
            }
            drawRect(resolvedTint)
            drawContent()
        }
        .border(1.dp, colors.glassBorder, shape)
}
