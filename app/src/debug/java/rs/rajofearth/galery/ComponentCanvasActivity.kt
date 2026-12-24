package rs.rajofearth.galery

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import rs.rajofearth.galery.ui.design.GalleryActionStyle
import rs.rajofearth.galery.ui.design.GalleryBadge
import rs.rajofearth.galery.ui.design.GalleryCard
import rs.rajofearth.galery.ui.design.GalleryDivider
import rs.rajofearth.galery.ui.design.GalleryIconButton
import rs.rajofearth.galery.ui.design.GalleryIcons
import rs.rajofearth.galery.ui.design.GalleryListRow
import rs.rajofearth.galery.ui.design.GalleryLoadingIndicator
import rs.rajofearth.galery.ui.design.GalleryPillAction
import rs.rajofearth.galery.ui.design.GalleryProgressBar
import rs.rajofearth.galery.ui.design.GalleryRadioRow
import rs.rajofearth.galery.ui.design.GallerySegment
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySizes
import rs.rajofearth.galery.ui.design.GallerySlider
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.design.GallerySwitch
import rs.rajofearth.galery.ui.design.GalleryTabs
import rs.rajofearth.galery.ui.design.GalleryTextButton
import rs.rajofearth.galery.ui.design.GalleryTextField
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
                Modifier.fillMaxWidth().padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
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
                        Modifier.width(480.dp).onSizeChanged { board = it }
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0f)
                                translationX = camera.offset.x
                                translationY = camera.offset.y
                                scaleX = camera.scale
                                scaleY = camera.scale
                            }
                            .padding(GallerySpacing.xl),
                        verticalArrangement = Arrangement.spacedBy(GallerySpacing.lg),
                    ) {
                        CanvasExamples { status = it }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GalleryText(status, Modifier.weight(1f), style = GalleryTypography.bodySmall, maxLines = 1)
                GalleryPillAction("Fit all", onClick = fit)
                GalleryPillAction("Reset view") { camera = CanvasCamera() }
            }
        }
    }
}

@Composable
private fun CanvasExamples(reportAction: (String) -> Unit) {
    var selectedSegment by remember { mutableIntStateOf(0) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var checkedSwitch by remember { mutableStateOf(true) }
    var uncheckedSwitch by remember { mutableStateOf(false) }
    var selectedRadio by remember { mutableIntStateOf(0) }
    var angle by remember { mutableFloatStateOf(0f) }
    var seek by remember { mutableFloatStateOf(0.42f) }
    var searchQuery by remember { mutableStateOf("Sunset") }
    var albumName by remember { mutableStateOf("") }

    CanvasGroup("Pill actions") {
        CanvasExample("Standard", Modifier.weight(1f)) {
            GalleryPillAction("Cancel") { reportAction("Standard action") }
        }
        CanvasExample("Primary", Modifier.weight(1f)) {
            GalleryPillAction("Save", style = GalleryActionStyle.Primary) { reportAction("Primary action") }
        }
        CanvasExample("Destructive", Modifier.weight(1f)) {
            GalleryPillAction("Delete", style = GalleryActionStyle.Destructive) { reportAction("Destructive action") }
        }
        CanvasExample("Disabled", Modifier.weight(1f)) {
            GalleryPillAction("Save", enabled = false) {}
        }
    }
    CanvasGroup("Text buttons") {
        CanvasExample("Standard", Modifier.weight(1f)) {
            GalleryTextButton("Reset", { reportAction("Text button") })
        }
        CanvasExample("Destructive", Modifier.weight(1f)) {
            GalleryTextButton("Empty trash", { reportAction("Destructive text button") }, destructive = true)
        }
        CanvasExample("Disabled", Modifier.weight(1f)) {
            GalleryTextButton("Reset", {}, enabled = false)
        }
    }
    CanvasGroup("Icon buttons") {
        CanvasExample("Standard", Modifier.weight(1f)) {
            GalleryIconButton(GalleryIcons.Close, "Close", { reportAction("Close") })
        }
        CanvasExample("Glass compact", Modifier.weight(1f)) {
            GalleryIconButton(
                GalleryIcons.Refresh,
                "Refresh",
                { reportAction("Refresh") },
                visualSize = GallerySizes.visualButton,
                glass = true,
            )
        }
        CanvasExample("Disabled", Modifier.weight(1f)) {
            GalleryIconButton(GalleryIcons.Close, "Close", {}, enabled = false)
        }
    }
    CanvasGroup("Segments") {
        CanvasExample("Selected", Modifier.weight(1f)) {
            GallerySegment("Photos", selectedSegment == 0, { selectedSegment = 0 })
        }
        CanvasExample("Unselected", Modifier.weight(1f)) {
            GallerySegment("Albums", selectedSegment == 1, { selectedSegment = 1 })
        }
        CanvasExample("Disabled", Modifier.weight(1f)) {
            GallerySegment("Videos", false, {}, enabled = false)
        }
    }
    CanvasGroup("Tabs") {
        CanvasExample("Library filter", Modifier.weight(1f)) {
            GalleryTabs(listOf("All", "Photos", "Videos"), selectedTab, { selectedTab = it })
        }
    }
    CanvasGroup("Switches") {
        CanvasExample("Checked", Modifier.weight(1f)) {
            GallerySwitch(checkedSwitch, { checkedSwitch = it })
        }
        CanvasExample("Unchecked", Modifier.weight(1f)) {
            GallerySwitch(uncheckedSwitch, { uncheckedSwitch = it })
        }
        CanvasExample("Disabled", Modifier.weight(1f)) {
            GallerySwitch(true, {}, enabled = false)
        }
    }
    CanvasColumnGroup("Radio rows") {
        GalleryCard {
            Column(Modifier.selectableGroup()) {
                GalleryRadioRow("Match device", selectedRadio == 0, { selectedRadio = 0 })
                GalleryDivider(horizontalInset = GallerySpacing.lg)
                GalleryRadioRow("Dark theme", selectedRadio == 1, { selectedRadio = 1 })
            }
        }
    }
    CanvasColumnGroup("Progress and loading") {
        GalleryProgressBar(0.64f)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GalleryLoadingIndicator()
            GalleryBadge("01:24", onMedia = true)
            GalleryBadge("142 items", onMedia = false)
        }
    }
    CanvasColumnGroup("Sliders") {
        GallerySlider(
            value = angle,
            onValueChange = { angle = it },
            valueRange = -45f..45f,
            centerDetent = 0f,
            contentDescription = "Straighten angle",
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clip(GalleryShapes.cover)
                .background(GalleryTheme.dark.background)
                .padding(horizontal = GallerySpacing.md),
        ) {
            GallerySlider(
                value = seek,
                onValueChange = { seek = it },
                onMedia = true,
                contentDescription = "Playback position",
            )
        }
    }
    CanvasColumnGroup("Text fields") {
        GalleryTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "Search photos",
            leadingIcon = GalleryIcons.Search,
            clearLabel = "Clear search",
        )
        GalleryTextField(
            value = albumName,
            onValueChange = { albumName = it },
            placeholder = "Album name",
            shape = GalleryShapes.cover,
            error = "Enter an album name",
        )
    }
    CanvasColumnGroup("Card and list rows") {
        GalleryCard {
            GalleryListRow(
                title = "Camera",
                subtitle = "1,248 items",
                leadingIcon = GalleryIcons.PhotoAlbum,
                showChevron = true,
                onClick = { reportAction("Opened Camera") },
            )
            GalleryDivider(horizontalInset = GallerySpacing.lg)
            GalleryListRow(
                title = "Delete album",
                leadingIcon = GalleryIcons.DeleteOutline,
                destructive = true,
                onClick = { reportAction("Delete album") },
            )
        }
    }
}

@Composable
private fun CanvasGroup(title: String, content: @Composable RowScope.() -> Unit) {
    val muted = GalleryTheme.colors.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(GallerySpacing.sm)) {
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
                .padding(GallerySpacing.md),
            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun CanvasColumnGroup(title: String, content: @Composable () -> Unit) {
    val muted = GalleryTheme.colors.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(GallerySpacing.sm)) {
        GalleryText(title, color = muted, style = GalleryTypography.labelLarge)
        Column(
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
                .padding(GallerySpacing.md),
            verticalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        ) {
            content()
        }
    }
}

@Composable
private fun CanvasExample(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(GallerySpacing.sm)) {
        content()
        GalleryText(label, color = GalleryTheme.colors.onSurfaceVariant, style = GalleryTypography.bodySmall)
    }
}
