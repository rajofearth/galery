package rs.rajofearth.galery

import android.os.Bundle
import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import rs.rajofearth.galery.ui.GalleryIconButton
import rs.rajofearth.galery.ui.GalleryPillAction
import rs.rajofearth.galery.ui.GallerySegment
import rs.rajofearth.galery.ui.GalleryTabs
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography
import rs.rajofearth.galery.ui.theme.LocalGalleryPalette
import kotlin.math.exp

class ComponentCanvasActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("galery-component-canvas", MODE_PRIVATE)
        setContent { ComponentCanvas(preferences) }
    }
}

private data class CanvasCamera(val offset: Offset = Offset.Zero, val scale: Float = 1f) {
    fun transform(anchor: Offset, pan: Offset, zoom: Float): CanvasCamera {
        val nextScale = (scale * zoom).coerceIn(0.25f, 4f)
        return bounded(anchor + (offset - anchor) * (nextScale / scale) + pan, nextScale)
    }

    companion object {
        private const val LIMIT = 10000f

        fun bounded(offset: Offset, scale: Float): CanvasCamera {
            if (!offset.x.isFinite() || !offset.y.isFinite() || !scale.isFinite()) return CanvasCamera()
            return CanvasCamera(
                Offset(offset.x.coerceIn(-LIMIT, LIMIT), offset.y.coerceIn(-LIMIT, LIMIT)),
                scale.coerceIn(0.25f, 4f),
            )
        }

        fun fit(view: IntSize, content: IntSize): CanvasCamera {
            if (view.width == 0 || view.height == 0 || content.width == 0 || content.height == 0) {
                return CanvasCamera()
            }
            val scale = minOf(view.width.toFloat() / content.width, view.height.toFloat() / content.height, 1f)
                .coerceAtLeast(0.25f)
            val offset = Offset((view.width - content.width * scale) / 2f, (view.height - content.height * scale) / 2f)
            return bounded(offset, scale)
        }
    }
}

private const val CameraVersion = 1

private fun loadCamera(preferences: SharedPreferences): CanvasCamera? = try {
    if (preferences.getInt("version", 0) == CameraVersion) {
        val offset = Offset(preferences.getFloat("x", 0f), preferences.getFloat("y", 0f))
        CanvasCamera.bounded(offset, preferences.getFloat("scale", 1f))
    } else {
        null
    }
} catch (_: ClassCastException) {
    null
}

@Composable
private fun ComponentCanvas(preferences: SharedPreferences) {
    var light by remember { mutableStateOf(false) }
    val savedCamera = remember(preferences) { loadCamera(preferences) }
    var camera by remember { mutableStateOf(savedCamera ?: CanvasCamera()) }
    var initialFit by remember { mutableStateOf(savedCamera == null) }
    var status by remember { mutableStateOf("") }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var board by remember { mutableStateOf(IntSize.Zero) }
    val fit = { camera = CanvasCamera.fit(viewport, board) }

    LaunchedEffect(viewport, board) {
        if (initialFit && viewport != IntSize.Zero && board != IntSize.Zero) {
            fit()
            initialFit = false
        }
    }
    LaunchedEffect(preferences) {
        snapshotFlow { camera.takeUnless { initialFit } }.collect { next ->
            if (next != null) {
                preferences.edit().putInt("version", CameraVersion)
                    .putFloat("x", next.offset.x).putFloat("y", next.offset.y)
                    .putFloat("scale", next.scale).apply()
            }
        }
    }

    CompositionLocalProvider(LocalGalleryPalette provides if (light) GalleryTheme.light else GalleryTheme.dark) {
        val colors = GalleryTheme.colors
        Column(Modifier.fillMaxSize().background(colors.background)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GalleryText("Component canvas", Modifier.weight(1f), style = GalleryTypography.titleMedium)
                GalleryPillAction(if (light) "Dark theme" else "Light theme") { light = !light }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged { viewport = it }) {
                Box(
                    Modifier.fillMaxSize()
                        .semantics { contentDescription = "Canvas camera" }
                        .onKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) {
                                false
                            } else {
                                val pan = when (event.key) {
                                    Key.DirectionLeft -> Offset(48f, 0f)
                                    Key.DirectionRight -> Offset(-48f, 0f)
                                    Key.DirectionUp -> Offset(0f, 48f)
                                    Key.DirectionDown -> Offset(0f, -48f)
                                    else -> Offset.Zero
                                }
                                val center = Offset(viewport.width / 2f, viewport.height / 2f)
                                when {
                                    pan != Offset.Zero -> camera = camera.transform(center, pan, 1f)
                                    event.key == Key.Equals -> camera = camera.transform(center, Offset.Zero, 1.15f)
                                    event.key == Key.Minus -> camera = camera.transform(center, Offset.Zero, 1f / 1.15f)
                                    event.key == Key.F -> fit()
                                    event.key == Key.Zero -> camera = CanvasCamera()
                                    else -> return@onKeyEvent false
                                }
                                true
                            }
                        }
                        .focusable()
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                camera = camera.transform(centroid, pan, zoom)
                            }
                        }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type != PointerEventType.Scroll) continue
                                    val change = event.changes.first()
                                    val scroll = change.scrollDelta
                                    camera = if (event.keyboardModifiers.isCtrlPressed) {
                                        camera.transform(change.position, Offset.Zero, exp(-scroll.y * 0.12f))
                                    } else {
                                        camera.transform(change.position, scroll * -24f, 1f)
                                    }
                                    change.consume()
                                }
                            }
                        },
                )
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)) {
                    Column(
                        Modifier.width(440.dp).onSizeChanged { board = it }
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0f)
                                translationX = camera.offset.x
                                translationY = camera.offset.y
                                scaleX = camera.scale
                                scaleY = camera.scale
                            }
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        CanvasExamples { status = it }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                GalleryText(status, Modifier.weight(1f), style = GalleryTypography.bodySmall)
                GalleryPillAction("Fit all", onClick = fit)
                GalleryPillAction("Reset view") { camera = CanvasCamera() }
            }
        }
    }
}

@Composable
private fun CanvasExamples(reportAction: (String) -> Unit) {
    var selectedSegment by remember { mutableStateOf(0) }
    var selectedTab by remember { mutableStateOf(0) }

    CanvasGroup("Pill action · emphasis") {
        CanvasExample("Standard", Modifier.weight(1f)) {
            GalleryPillAction("Continue") { reportAction("Standard action activated") }
        }
        CanvasExample("Primary", Modifier.weight(1f)) {
            GalleryPillAction("Continue", primary = true) { reportAction("Primary action activated") }
        }
    }
    CanvasGroup("Pill action · availability") {
        CanvasExample("Enabled", Modifier.weight(1f)) {
            GalleryPillAction("Continue") { reportAction("Action activated") }
        }
        CanvasExample("Disabled", Modifier.weight(1f)) {
            GalleryPillAction("Continue", enabled = false) {}
        }
    }
    CanvasGroup("Icon button · availability") {
        CanvasExample("Enabled", Modifier.weight(1f)) {
            GalleryIconButton(Icons.Filled.Close, "Close", { reportAction("Close activated") })
        }
        CanvasExample("Disabled", Modifier.weight(1f)) {
            GalleryIconButton(Icons.Filled.Close, "Close", {}, enabled = false)
        }
    }
    CanvasGroup("Icon button · size") {
        CanvasExample("Default target", Modifier.weight(1f)) {
            GalleryIconButton(Icons.Filled.Refresh, "Refresh", { reportAction("Refresh activated") })
        }
        CanvasExample("Compact target", Modifier.weight(1f)) {
            GalleryIconButton(Icons.Filled.Refresh, "Refresh", { reportAction("Refresh activated") }, size = 40.dp)
        }
    }
    CanvasGroup("Segment · selection") {
        repeat(2) { index ->
            CanvasExample(if (selectedSegment == index) "Selected" else "Unselected", Modifier.weight(1f)) {
                GallerySegment("Photos", selectedSegment == index, { selectedSegment = index })
            }
        }
    }
    CanvasGroup("Segment · availability") {
        CanvasExample("Enabled", Modifier.weight(1f)) {
            GallerySegment("Photos", false, { reportAction("Segment activated") })
        }
        CanvasExample("Disabled", Modifier.weight(1f)) {
            GallerySegment("Photos", false, {}, enabled = false)
        }
    }
    CanvasGroup("Tabs · active destination") {
        CanvasExample("Library filter", Modifier.weight(1f)) {
            GalleryTabs(listOf("All", "Photos", "Videos"), selectedTab, { selectedTab = it })
        }
    }
}

@Composable
private fun CanvasGroup(title: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val muted = GalleryTheme.colors.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GalleryText(title, color = muted, style = GalleryTypography.labelLarge)
        Row(
            Modifier.fillMaxWidth()
                .drawBehind {
                    val stroke = 1.dp.toPx()
                    drawRoundRect(
                        color = muted.copy(alpha = 0.25f),
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(12.dp.toPx()),
                        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))),
                    )
                }
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun CanvasExample(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content()
        GalleryText(label, color = GalleryTheme.colors.onSurfaceVariant, style = GalleryTypography.bodySmall)
    }
}
