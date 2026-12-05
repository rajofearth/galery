package rs.rajofearth.galery.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import rs.rajofearth.galery.R
import rs.rajofearth.galery.data.CropRatio
import rs.rajofearth.galery.data.PhotoCopyFormat
import rs.rajofearth.galery.data.PhotoEdit
import rs.rajofearth.galery.data.drawEditedPhoto
import rs.rajofearth.galery.data.loadEditablePhoto
import rs.rajofearth.galery.data.photoCopyName
import rs.rajofearth.galery.data.savePhotoCopy
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography

private enum class EditorAdjustment { CropHint, FreeAspect, Straighten, SaveError }

private val photoEditSaver = listSaver<PhotoEdit, Any>(
    save = { listOf(it.ratio.name, it.freeAspect ?: 0f, it.turns, it.flipped, it.angle, it.zoom, it.panX, it.panY) },
    restore = {
        PhotoEdit(CropRatio.valueOf(it[0] as String), (it[1] as Float).takeIf { n -> n > 0f },
            it[2] as Int, it[3] as Boolean, it[4] as Float, it[5] as Float, it[6] as Float, it[7] as Float)
    },
)

internal class PhotoSaveModel : ViewModel() {
    enum class Status { Idle, Saving, Saved, Failed }

    var status by mutableStateOf(Status.Idle)
        private set

    fun clearResult() {
        if (status != Status.Saving) status = Status.Idle
    }

    fun save(context: Context, uri: Uri, name: String, edit: PhotoEdit, format: PhotoCopyFormat, document: Uri?) {
        if (status == Status.Saving) return
        status = Status.Saving
        viewModelScope.launch {
            status = try {
                savePhotoCopy(context, uri, name, edit, format, document)
                Status.Saved
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("GaleryEdit", "Could not save photo copy", error)
                Status.Failed
            } catch (error: OutOfMemoryError) {
                Log.w("GaleryEdit", "Insufficient memory to save photo copy", error)
                Status.Failed
            }
        }
    }
}

@Composable
internal fun PhotoEditor(uri: Uri, name: String, onClose: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val activity = LocalActivity.current as ComponentActivity
    val session = remember(activity) { ViewModelProvider(activity)[PhotoSaveModel::class.java] }
    var edit by rememberSaveable(uri, stateSaver = photoEditSaver) { mutableStateOf(PhotoEdit()) }
    var discard by rememberSaveable(uri) { mutableStateOf(false) }
    var straighten by rememberSaveable(uri) { mutableStateOf(false) }
    var pickingDocument by rememberSaveable(uri) { mutableStateOf(false) }
    var legacyFormat by rememberSaveable(uri) { mutableStateOf(PhotoCopyFormat.Jpeg) }
    var attempt by remember { mutableIntStateOf(0) }
    var preview by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uri) { mutableStateOf(false) }
    val saving = session.status == PhotoSaveModel.Status.Saving
    val busy = saving || pickingDocument || session.status == PhotoSaveModel.Status.Saved
    LaunchedEffect(uri, attempt) {
        loadFailed = false
        try {
            preview = loadEditablePhoto(context, uri, 1280)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadFailed = true
        }
    }
    LaunchedEffect(session.status) {
        if (session.status == PhotoSaveModel.Status.Saved) {
            session.clearResult()
            onSaved()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        pickingDocument = false
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { session.save(context, uri, name, edit, legacyFormat, it) }
        }
    }
    fun save() {
        val bitmap = preview ?: return
        val format = PhotoCopyFormat.forBitmap(bitmap)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            session.save(context, uri, name, edit, format, null)
        } else {
            legacyFormat = format
            pickingDocument = true
            try {
                picker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = format.mimeType
                    putExtra(Intent.EXTRA_TITLE, photoCopyName(name, format))
                })
            } catch (_: android.content.ActivityNotFoundException) {
                pickingDocument = false
                android.widget.Toast.makeText(context, R.string.photo_edit_save_failed, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    fun close() {
        if (!busy) {
            if (edit == PhotoEdit()) {
                session.clearResult()
                onClose()
            } else discard = true
        }
    }

    BackHandler(onBack = ::close)
    val colors = GalleryTheme.colors
    Column(
        Modifier.fillMaxSize().background(colors.background).pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent() }
        }.safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.widthIn(max = 620.dp).fillMaxWidth()
                .padding(horizontal = GalleryDesign.inset, vertical = GalleryDesign.gap),
            horizontalArrangement = Arrangement.spacedBy(GalleryDesign.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GalleryIconButton(
                Icons.Filled.Close, stringResource(R.string.photo_edit_close), ::close, Modifier.galleryPill(),
                enabled = !busy,
            )
            GalleryText(
                stringResource(R.string.photo_edit), Modifier.weight(1f),
                style = GalleryTypography.titleLarge, maxLines = 1,
            )
            GalleryPillAction(
                stringResource(if (saving) R.string.photo_edit_saving else R.string.photo_edit_save),
                primary = true, enabled = preview != null && edit != PhotoEdit() && !busy, onClick = ::save,
            )
        }

        val bitmap = preview
        if (bitmap == null) {
            Column(
                Modifier.weight(1f).padding(GalleryDesign.inset),
                verticalArrangement = Arrangement.spacedBy(GalleryDesign.gap, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GalleryText(
                    stringResource(if (loadFailed) R.string.photo_edit_load_failed else R.string.photo_edit_loading),
                    color = colors.onSurfaceVariant,
                )
                if (loadFailed) GalleryPillAction(stringResource(R.string.media_access_retry)) { attempt++ }
            }
        } else {
            PhotoCropPreview(
                bitmap, edit, enabled = !busy, onEdit = { edit = it },
                modifier = Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth(),
            )
            Column(
                Modifier.widthIn(max = 620.dp).fillMaxWidth()
                    .padding(bottom = GalleryDesign.gap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val adjustment = when {
                    session.status == PhotoSaveModel.Status.Failed -> EditorAdjustment.SaveError
                    straighten -> EditorAdjustment.Straighten
                    edit.ratio == CropRatio.Free -> EditorAdjustment.FreeAspect
                    else -> EditorAdjustment.CropHint
                }
                AnimatedContent(
                    targetState = adjustment,
                    modifier = Modifier.fillMaxWidth().height(GalleryDesign.target).padding(horizontal = GalleryDesign.inset),
                    transitionSpec = { fadeIn(GalleryDesign.effects()) togetherWith fadeOut(GalleryDesign.effects()) },
                    label = "Crop adjustments",
                ) { tool ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        when (tool) {
                            EditorAdjustment.FreeAspect -> {
                                val aspect = (edit.freeAspect ?: edit.crop(bitmap.width, bitmap.height).let {
                                    it.width / it.height
                                }).coerceIn(0.25f, 4f)
                                EditorSlider(
                                    stringResource(R.string.photo_edit_free_ratio), "%.2f:1".format(aspect),
                                    kotlin.math.log2(aspect), -2f..2f, !busy && adjustment == tool,
                                ) { edit = edit.copy(freeAspect = Math.pow(2.0, it.toDouble()).toFloat()) }
                            }
                            EditorAdjustment.Straighten -> EditorSlider(
                                stringResource(R.string.photo_edit_straighten),
                                stringResource(R.string.photo_edit_angle, edit.angle.roundToInt()),
                                edit.angle, -45f..45f, !busy && adjustment == tool,
                            ) { edit = edit.copy(angle = it.roundToInt().toFloat()) }
                            EditorAdjustment.SaveError -> GalleryText(
                                stringResource(R.string.photo_edit_save_failed),
                                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                color = colors.error, style = GalleryTypography.labelLarge,
                            )
                            EditorAdjustment.CropHint -> GalleryText(
                                stringResource(R.string.photo_edit_gesture_hint),
                                color = colors.onSurfaceVariant, style = GalleryTypography.labelLarge,
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup()
                        .padding(horizontal = GalleryDesign.inset, vertical = GalleryDesign.gap),
                    horizontalArrangement = Arrangement.spacedBy(GalleryDesign.gap, Alignment.CenterHorizontally),
                ) {
                    CropRatio.entries.forEach { ratio ->
                        GallerySegment(
                            cropRatioLabel(ratio), ratio == edit.ratio,
                            onClick = {
                                edit = edit.copy(ratio = ratio)
                                if (ratio == CropRatio.Free) straighten = false
                            },
                            horizontalPadding = 8.dp,
                            enabled = !busy,
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = GalleryDesign.inset),
                    horizontalArrangement = Arrangement.spacedBy(GalleryDesign.gap, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GalleryIconButton(Icons.Filled.RotateRight, stringResource(R.string.photo_edit_rotate), {
                        edit = edit.rotated()
                    }, Modifier.galleryPill(), enabled = !busy)
                    GalleryIconButton(Icons.Filled.Flip, stringResource(R.string.photo_edit_flip), {
                        edit = edit.copy(flipped = !edit.flipped, panX = -edit.panX)
                    }, Modifier.galleryPill().semantics { selected = edit.flipped },
                        tint = if (edit.flipped) colors.primary else colors.onSurface, enabled = !busy,
                    )
                    GalleryIconButton(Icons.Filled.Straighten, stringResource(R.string.photo_edit_straighten), {
                        straighten = !straighten
                    }, Modifier.galleryPill().semantics { selected = straighten },
                        tint = if (straighten) colors.primary else colors.onSurface, enabled = !busy,
                    )
                    GalleryPillAction(stringResource(R.string.photo_edit_reset), enabled = !busy && edit != PhotoEdit()) {
                        edit = PhotoEdit()
                        session.clearResult()
                    }
                }
            }
        }
    }

    if (discard) {
        GallerySheet(onDismissRequest = { discard = false }) {
            Column(
                Modifier.fillMaxWidth().padding(start = GalleryDesign.inset, end = GalleryDesign.inset, bottom = GalleryDesign.inset),
                verticalArrangement = Arrangement.spacedBy(GalleryDesign.separation),
            ) {
                GalleryText(stringResource(R.string.photo_edit_discard_title), style = GalleryTypography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(GalleryDesign.gap)) {
                    GalleryPillAction(stringResource(R.string.photo_edit_keep), Modifier.weight(1f)) { discard = false }
                    GalleryPillAction(stringResource(R.string.photo_edit_discard), Modifier.weight(1f), primary = true) {
                        session.clearResult()
                        onClose()
                    }
                }
            }
        }
    }
}

@Composable
private fun cropRatioLabel(ratio: CropRatio) = when (ratio) {
    CropRatio.Original -> stringResource(R.string.photo_edit_original)
    CropRatio.Free -> stringResource(R.string.photo_edit_free)
    CropRatio.Square -> "1:1"
    CropRatio.FourThree -> "4:3"
    CropRatio.ThreeTwo -> "3:2"
    CropRatio.Wide -> "16:9"
    CropRatio.Portrait -> "9:16"
}

@Composable
private fun PhotoCropPreview(
    bitmap: Bitmap,
    edit: PhotoEdit,
    enabled: Boolean,
    onEdit: (PhotoEdit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(edit)
    val update by rememberUpdatedState(onEdit)
    val grid = Color.White.copy(alpha = 0.45f)
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val edge = with(androidx.compose.ui.platform.LocalDensity.current) { GalleryDesign.inset.toPx() }
    Canvas(
        modifier.pointerInput(bitmap, enabled, edge) {
            if (enabled) detectTransformGestures { centroid, pan, zoom, _ ->
                val draft = current
                val crop = draft.crop(bitmap.width, bitmap.height)
                val frame = cropFrame(Size(size.width.toFloat(), size.height.toFloat()), crop.width / crop.height, edge)
                val focus = centroid - frame.center
                update(draft.move(bitmap.width, bitmap.height, frame.width, pan.x, pan.y, zoom, focus.x, focus.y))
            }
        },
    ) {
        val crop = edit.crop(bitmap.width, bitmap.height)
        val frame = cropFrame(size, crop.width / crop.height, edge)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val checkpoint = native.save()
            native.clipRect(0f, 0f, size.width, size.height)
            native.drawEditedPhoto(bitmap, edit, crop, RectF(frame.left, frame.top, frame.right, frame.bottom), paint)
            native.restoreToCount(checkpoint)
        }
        val shade = Color.Black.copy(alpha = 0.72f)
        drawRect(shade, size = Size(size.width, frame.top))
        drawRect(shade, Offset(0f, frame.bottom), Size(size.width, size.height - frame.bottom))
        drawRect(shade, Offset(0f, frame.top), Size(frame.left, frame.height))
        drawRect(shade, Offset(frame.right, frame.top), Size(size.width - frame.right, frame.height))
        drawRect(Color.White, frame.topLeft, frame.size, style = Stroke(1.5.dp.toPx()))
        for (step in 1..2) {
            val x = frame.left + frame.width * step / 3
            val y = frame.top + frame.height * step / 3
            drawLine(grid, Offset(x, frame.top), Offset(x, frame.bottom), 1.dp.toPx())
            drawLine(grid, Offset(frame.left, y), Offset(frame.right, y), 1.dp.toPx())
        }
    }
}

private fun cropFrame(size: Size, aspect: Float, edge: Float): Rect {
    val width = (size.width - 2 * edge).coerceAtLeast(1f)
    val height = (size.height - 2 * edge).coerceAtLeast(1f)
    val h = min(height, width / aspect)
    val w = h * aspect
    val left = (size.width - w) / 2f
    val top = (size.height - h) / 2f
    return Rect(left, top, left + w, top + h)
}

@Composable
private fun EditorSlider(label: String, display: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, onValue: (Float) -> Unit) {
    val colors = GalleryTheme.colors
    val update by rememberUpdatedState(onValue)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(GalleryDesign.separation),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GalleryText(label, style = GalleryTypography.labelLarge)
        var width by remember { mutableFloatStateOf(1f) }
        var dragValue by remember { mutableFloatStateOf(value) }
        val span = range.endInclusive - range.start
        Canvas(
            Modifier.weight(1f).height(GalleryDesign.target)
                .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                    if (enabled) setProgress { update(it.coerceIn(range)); true }
                }
                .pointerInput(range, enabled) {
                    if (enabled) detectTapGestures { tap ->
                        update((range.start + span * tap.x / size.width).coerceIn(range))
                    }
                }
                .draggable(
                    state = rememberDraggableState { delta ->
                        dragValue = (dragValue + delta * span / width).coerceIn(range)
                        update(dragValue)
                    },
                    orientation = Orientation.Horizontal,
                    enabled = enabled,
                    onDragStarted = { dragValue = value },
                ),
        ) {
            val x = ((value - range.start) / span).coerceIn(0f, 1f) * size.width
            drawLine(colors.surfaceContainerHighest, Offset(0f, center.y), Offset(size.width, center.y), 3.dp.toPx())
            drawLine(colors.primary, Offset(0f, center.y), Offset(x, center.y), 3.dp.toPx())
            drawCircle(colors.primary, 6.dp.toPx(), Offset(x, center.y))
        }
        GalleryText(display, Modifier.widthIn(min = 48.dp), style = GalleryTypography.labelLarge)
    }
}
