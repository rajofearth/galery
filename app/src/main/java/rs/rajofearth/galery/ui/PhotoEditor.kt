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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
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
import rs.rajofearth.galery.ui.design.GalleryBadge
import rs.rajofearth.galery.ui.design.GalleryConfirmSheet
import rs.rajofearth.galery.ui.design.GalleryIconButton
import rs.rajofearth.galery.ui.design.GalleryIcons
import rs.rajofearth.galery.ui.design.GalleryMotion
import rs.rajofearth.galery.ui.design.GalleryPillAction
import rs.rajofearth.galery.ui.design.GallerySegment
import rs.rajofearth.galery.ui.design.GallerySizes
import rs.rajofearth.galery.ui.design.GallerySlider
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.theme.GalleryIcon
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography
import rs.rajofearth.galery.ui.theme.tabular

private const val MAX_HISTORY_ENTRIES = 32

private enum class EditorAdjustment { CropHint, FreeAspect, Straighten, SaveError }

private val photoEditSaver = listSaver<PhotoEdit, Any>(
    save = { listOf(it.ratio.name, it.freeAspect ?: 0f, it.turns, it.flipped, it.angle, it.zoom, it.panX, it.panY) },
    restore = {
        PhotoEdit(
            CropRatio.valueOf(it[0] as String),
            (it[1] as Float).takeIf { n -> n > 0f },
            it[2] as Int,
            it[3] as Boolean,
            it[4] as Float,
            it[5] as Float,
            it[6] as Float,
            it[7] as Float,
        )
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
    var undoStack by remember(uri) { mutableStateOf<List<PhotoEdit>>(emptyList()) }
    var redoStack by remember(uri) { mutableStateOf<List<PhotoEdit>>(emptyList()) }
    var continuousStart by remember(uri) { mutableStateOf<PhotoEdit?>(null) }
    var comparing by remember(uri) { mutableStateOf(false) }
    var discard by rememberSaveable(uri) { mutableStateOf(false) }
    var straighten by rememberSaveable(uri) { mutableStateOf(false) }
    var pickingDocument by rememberSaveable(uri) { mutableStateOf(false) }
    var legacyFormat by rememberSaveable(uri) { mutableStateOf(PhotoCopyFormat.Jpeg) }
    var attempt by remember { mutableIntStateOf(0) }
    var preview by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(uri) { mutableStateOf(false) }
    val saving = session.status == PhotoSaveModel.Status.Saving
    val busy = saving || pickingDocument || session.status == PhotoSaveModel.Status.Saved
    val hasChanges = edit != PhotoEdit()
    val showingOriginal = comparing && !busy && hasChanges

    fun pushUndo(previous: PhotoEdit) {
        undoStack = (undoStack + previous).takeLast(MAX_HISTORY_ENTRIES)
        redoStack = emptyList()
    }

    fun finishContinuousEdit() {
        val start = continuousStart ?: return
        continuousStart = null
        if (start != edit) pushUndo(start)
    }

    fun commitEdit(next: PhotoEdit) {
        finishContinuousEdit()
        session.clearResult()
        if (next != edit) {
            pushUndo(edit)
            edit = next
        }
    }

    fun beginContinuousEdit() {
        if (continuousStart == null) continuousStart = edit
    }

    fun updateContinuousEdit(next: PhotoEdit) {
        if (continuousStart == null) continuousStart = edit
        session.clearResult()
        edit = next
    }

    fun undo() {
        finishContinuousEdit()
        val previous = undoStack.lastOrNull() ?: return
        redoStack = (redoStack + edit).takeLast(MAX_HISTORY_ENTRIES)
        undoStack = undoStack.dropLast(1)
        edit = previous
        session.clearResult()
    }

    fun redo() {
        finishContinuousEdit()
        val next = redoStack.lastOrNull() ?: return
        undoStack = (undoStack + edit).takeLast(MAX_HISTORY_ENTRIES)
        redoStack = redoStack.dropLast(1)
        edit = next
        session.clearResult()
    }

    LaunchedEffect(uri, attempt) {
        loadFailed = false
        try {
            preview = loadEditablePhoto(context, uri, 1280)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadFailed = true
        } catch (_: OutOfMemoryError) {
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
        finishContinuousEdit()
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
            if (!hasChanges) {
                session.clearResult()
                onClose()
            } else {
                discard = true
            }
        }
    }

    BackHandler(onBack = ::close)
    val colors = GalleryTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            }
            .safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier
                .widthIn(max = GallerySizes.editorMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GalleryIconButton(
                icon = GalleryIcons.Close,
                label = stringResource(R.string.photo_edit_close),
                onClick = ::close,
                glass = true,
                enabled = !busy,
            )
            GalleryText(
                text = stringResource(R.string.photo_edit),
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = GalleryTypography.titleLarge,
                maxLines = 1,
            )
            GalleryPillAction(
                label = stringResource(if (saving) R.string.photo_edit_saving else R.string.photo_edit_save),
                primary = true,
                enabled = preview != null && hasChanges && !busy,
                onClick = ::save,
            )
        }

        val bitmap = preview
        if (bitmap == null) {
            Column(
                Modifier
                    .weight(1f)
                    .padding(GallerySpacing.lg),
                verticalArrangement = Arrangement.spacedBy(GallerySpacing.sm, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GalleryText(
                    text = stringResource(if (loadFailed) R.string.photo_edit_load_failed else R.string.photo_edit_loading),
                    color = colors.onSurfaceVariant,
                )
                if (loadFailed) {
                    GalleryPillAction(stringResource(R.string.media_access_retry)) { attempt++ }
                }
            }
        } else {
            Box(
                Modifier
                    .weight(1f)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
            ) {
                PhotoCropPreview(
                    bitmap = bitmap,
                    edit = if (showingOriginal) PhotoEdit() else edit,
                    showingOriginal = showingOriginal,
                    enabled = !busy && !showingOriginal,
                    onEditStart = ::beginContinuousEdit,
                    onEdit = ::updateContinuousEdit,
                    onEditEnd = ::finishContinuousEdit,
                    modifier = Modifier.fillMaxSize(),
                )
                if (showingOriginal) {
                    GalleryBadge(
                        text = stringResource(R.string.photo_edit_original_badge),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = GallerySpacing.md),
                    )
                }
            }
            Column(
                Modifier
                    .widthIn(max = GallerySizes.editorMaxWidth)
                    .fillMaxWidth()
                    .padding(bottom = GallerySpacing.sm),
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(GallerySizes.touchTarget)
                        .padding(horizontal = GallerySpacing.lg),
                    transitionSpec = { fadeIn(GalleryMotion.effects()) togetherWith fadeOut(GalleryMotion.effects()) },
                    label = "Crop adjustments",
                ) { tool ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        when (tool) {
                            EditorAdjustment.FreeAspect -> {
                                val aspect = (edit.freeAspect ?: edit.crop(bitmap.width, bitmap.height).let {
                                    it.width / it.height
                                }).coerceIn(0.25f, 4f)
                                EditorSliderRow(
                                    label = stringResource(R.string.photo_edit_free_ratio),
                                    display = "%.2f:1".format(aspect),
                                    value = log2(aspect),
                                    valueRange = -2f..2f,
                                    enabled = !busy && adjustment == tool,
                                    onValueChange = {
                                        updateContinuousEdit(edit.copy(freeAspect = 2.0.pow(it.toDouble()).toFloat()))
                                    },
                                    onValueChangeFinished = ::finishContinuousEdit,
                                )
                            }
                            EditorAdjustment.Straighten -> EditorSliderRow(
                                label = stringResource(R.string.photo_edit_straighten),
                                display = stringResource(R.string.photo_edit_angle, edit.angle.roundToInt()),
                                value = edit.angle,
                                valueRange = -45f..45f,
                                centerDetent = 0f,
                                enabled = !busy && adjustment == tool,
                                onValueChange = {
                                    updateContinuousEdit(edit.copy(angle = it.roundToInt().toFloat()))
                                },
                                onValueChangeFinished = ::finishContinuousEdit,
                            )
                            EditorAdjustment.SaveError -> GalleryText(
                                text = stringResource(R.string.photo_edit_save_failed),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                color = colors.error,
                                style = GalleryTypography.labelLarge,
                            )
                            EditorAdjustment.CropHint -> GalleryText(
                                text = stringResource(R.string.photo_edit_gesture_hint),
                                color = colors.onSurfaceVariant,
                                style = GalleryTypography.labelLarge,
                            )
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .selectableGroup()
                        .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm, Alignment.CenterHorizontally),
                ) {
                    CropRatio.entries.forEach { ratio ->
                        GallerySegment(
                            label = cropRatioLabel(ratio),
                            selected = ratio == edit.ratio,
                            onClick = {
                                session.clearResult()
                                commitEdit(edit.copy(ratio = ratio))
                                if (ratio == CropRatio.Free) straighten = false
                            },
                            horizontalPadding = GallerySpacing.sm,
                            enabled = !busy,
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GallerySpacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GalleryIconButton(
                        icon = GalleryIcons.RotateRight,
                        label = stringResource(R.string.photo_edit_rotate),
                        onClick = { commitEdit(edit.rotated()) },
                        glass = true,
                        enabled = !busy,
                    )
                    GalleryIconButton(
                        icon = GalleryIcons.Flip,
                        label = stringResource(R.string.photo_edit_flip),
                        onClick = { commitEdit(edit.copy(flipped = !edit.flipped, panX = -edit.panX)) },
                        modifier = Modifier.semantics { selected = edit.flipped },
                        glass = true,
                        tint = if (edit.flipped) colors.primary else colors.onSurface,
                        enabled = !busy,
                    )
                    GalleryIconButton(
                        icon = GalleryIcons.Straighten,
                        label = stringResource(R.string.photo_edit_straighten),
                        onClick = {
                            session.clearResult()
                            straighten = !straighten
                        },
                        modifier = Modifier.semantics { selected = straighten },
                        glass = true,
                        tint = if (straighten) colors.primary else colors.onSurface,
                        enabled = !busy,
                    )
                    CompareHoldButton(
                        enabled = !busy && hasChanges,
                        active = showingOriginal,
                        onComparingChange = { comparing = it },
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GalleryIconButton(
                            icon = GalleryIcons.Undo,
                            label = stringResource(R.string.photo_edit_undo),
                            onClick = ::undo,
                            glass = true,
                            enabled = !busy && undoStack.isNotEmpty(),
                        )
                        GalleryIconButton(
                            icon = GalleryIcons.Redo,
                            label = stringResource(R.string.photo_edit_redo),
                            onClick = ::redo,
                            glass = true,
                            enabled = !busy && redoStack.isNotEmpty(),
                        )
                    }
                    GalleryPillAction(
                        label = stringResource(R.string.photo_edit_reset),
                        enabled = !busy && hasChanges,
                    ) {
                        commitEdit(PhotoEdit())
                    }
                }
            }
        }
    }

    if (discard) {
        GalleryConfirmSheet(
            title = stringResource(R.string.photo_edit_discard_title),
            confirmLabel = stringResource(R.string.photo_edit_discard),
            cancelLabel = stringResource(R.string.photo_edit_keep),
            destructive = true,
            onDismiss = { discard = false },
            onConfirm = {
                session.clearResult()
                onClose()
            },
        )
    }
}

@Composable
private fun CompareHoldButton(
    enabled: Boolean,
    active: Boolean,
    onComparingChange: (Boolean) -> Unit,
) {
    val colors = GalleryTheme.colors
    val label = stringResource(R.string.photo_edit_compare)
    val update by rememberUpdatedState(onComparingChange)
    val tint = when {
        !enabled -> colors.onSurface.copy(alpha = 0.38f)
        active -> colors.primary
        else -> colors.onSurface
    }
    Box(
        Modifier
            .size(GallerySizes.touchTarget)
            .galleryPill()
            .semantics {
                contentDescription = label
                role = Role.Button
                selected = active
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        update(true)
                        try {
                            tryAwaitRelease()
                        } finally {
                            update(false)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        GalleryIcon(
            imageVector = GalleryIcons.Compare,
            contentDescription = null,
            size = GallerySizes.icon,
            tint = tint,
        )
    }
}

@Composable
private fun EditorSliderRow(
    label: String,
    display: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    centerDetent: Float? = null,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GalleryText(label, style = GalleryTypography.labelLarge)
        GallerySlider(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            valueRange = valueRange,
            enabled = enabled,
            contentDescription = label,
            centerDetent = centerDetent,
            onValueChangeFinished = onValueChangeFinished,
        )
        GalleryText(
            text = display,
            modifier = Modifier.widthIn(min = 48.dp),
            style = GalleryTypography.labelLarge.tabular(),
        )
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
    showingOriginal: Boolean,
    enabled: Boolean,
    onEditStart: () -> Unit,
    onEdit: (PhotoEdit) -> Unit,
    onEditEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(edit)
    val start by rememberUpdatedState(onEditStart)
    val update by rememberUpdatedState(onEdit)
    val end by rememberUpdatedState(onEditEnd)
    val grid = Color.White.copy(alpha = 0.45f)
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val edge = with(LocalDensity.current) { GallerySpacing.lg.toPx() }
    Canvas(
        modifier.pointerInput(bitmap, enabled, edge) {
            if (!enabled) return@pointerInput
            val hitRadius = 28.dp.toPx()
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val initialEdit = current
                val initialCrop = initialEdit.crop(bitmap.width, bitmap.height)
                val canvasSize = Size(size.width.toFloat(), size.height.toFloat())
                val initialFrame = cropFrame(canvasSize, initialCrop.width / initialCrop.height, edge)

                var dragH = 0
                var dragV = 0
                if (initialEdit.ratio == CropRatio.Free) {
                    val pos = down.position
                    val inVertSpan = pos.y in (initialFrame.top - hitRadius)..(initialFrame.bottom + hitRadius)
                    val inHorizSpan = pos.x in (initialFrame.left - hitRadius)..(initialFrame.right + hitRadius)
                    if (inVertSpan) {
                        val dLeft = abs(pos.x - initialFrame.left)
                        val dRight = abs(pos.x - initialFrame.right)
                        if (dLeft <= hitRadius && dLeft <= dRight) dragH = -1
                        else if (dRight <= hitRadius) dragH = 1
                    }
                    if (inHorizSpan) {
                        val dTop = abs(pos.y - initialFrame.top)
                        val dBottom = abs(pos.y - initialFrame.bottom)
                        if (dTop <= hitRadius && dTop <= dBottom) dragV = -1
                        else if (dBottom <= hitRadius) dragV = 1
                    }
                }

                if (dragH != 0 || dragV != 0) {
                    var frameW = initialFrame.width
                    var frameH = initialFrame.height
                    val maxW = (canvasSize.width - 2f * edge).coerceAtLeast(48f)
                    val maxH = (canvasSize.height - 2f * edge).coerceAtLeast(48f)
                    val minDim = 48f
                    var started = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed } || event.changes.count { it.pressed } > 1) break
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val delta = change.position - change.previousPosition
                            if (delta != Offset.Zero) {
                                if (!started) {
                                    started = true
                                    start()
                                }
                                frameW = (frameW + dragH * delta.x * 2f).coerceIn(minDim, maxW)
                                frameH = (frameH + dragV * delta.y * 2f).coerceIn(minDim, maxH)
                                val nextAspect = (frameW / frameH).coerceIn(0.25f, 4f)
                                update(current.copy(freeAspect = nextAspect))
                                change.consume()
                            }
                        }
                    } finally {
                        if (started) end()
                    }
                } else {
                    var zoomAcc = 1f
                    var panAcc = Offset.Zero
                    var pastTouchSlop = false
                    var started = false
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val canceled = event.changes.any { it.isConsumed }
                            if (!canceled) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (!pastTouchSlop) {
                                    zoomAcc *= zoomChange
                                    panAcc += panChange
                                    val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                    val zoomMotion = abs(1 - zoomAcc) * centroidSize
                                    val panMotion = panAcc.getDistance()
                                    if (zoomMotion > touchSlop || panMotion > touchSlop) {
                                        pastTouchSlop = true
                                    }
                                }
                                if (pastTouchSlop) {
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    if (zoomChange != 1f || panChange != Offset.Zero) {
                                        if (!started) {
                                            started = true
                                            start()
                                        }
                                        val draft = current
                                        val crop = draft.crop(bitmap.width, bitmap.height)
                                        val frame = cropFrame(canvasSize, crop.width / crop.height, edge)
                                        val focus = centroid - frame.center
                                        update(
                                            draft.move(
                                                bitmap.width,
                                                bitmap.height,
                                                frame.width,
                                                panChange.x,
                                                panChange.y,
                                                zoomChange,
                                                focus.x,
                                                focus.y,
                                            ),
                                        )
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (!canceled && event.changes.any { it.pressed })
                    } finally {
                        if (started) end()
                    }
                }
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
        if (!showingOriginal) {
            for (step in 1..2) {
                val x = frame.left + frame.width * step / 3
                val y = frame.top + frame.height * step / 3
                drawLine(grid, Offset(x, frame.top), Offset(x, frame.bottom), 1.dp.toPx())
                drawLine(grid, Offset(frame.left, y), Offset(frame.right, y), 1.dp.toPx())
            }
            if (edit.ratio == CropRatio.Free) {
                val handleStroke = 3.dp.toPx()
                val arm = min(16.dp.toPx(), min(frame.width, frame.height) / 4f)
                val edgeTick = min(14.dp.toPx(), min(frame.width, frame.height) / 5f)
                // Four corner brackets
                drawLine(Color.White, frame.topLeft, Offset(frame.left + arm, frame.top), handleStroke, StrokeCap.Round)
                drawLine(Color.White, frame.topLeft, Offset(frame.left, frame.top + arm), handleStroke, StrokeCap.Round)
                drawLine(Color.White, frame.topRight, Offset(frame.right - arm, frame.top), handleStroke, StrokeCap.Round)
                drawLine(Color.White, frame.topRight, Offset(frame.right, frame.top + arm), handleStroke, StrokeCap.Round)
                drawLine(Color.White, frame.bottomLeft, Offset(frame.left + arm, frame.bottom), handleStroke, StrokeCap.Round)
                drawLine(Color.White, frame.bottomLeft, Offset(frame.left, frame.bottom - arm), handleStroke, StrokeCap.Round)
                drawLine(Color.White, frame.bottomRight, Offset(frame.right - arm, frame.bottom), handleStroke, StrokeCap.Round)
                drawLine(Color.White, frame.bottomRight, Offset(frame.right, frame.bottom - arm), handleStroke, StrokeCap.Round)
                // Four edge midpoint handles
                val midX = frame.center.x
                val midY = frame.center.y
                drawLine(Color.White, Offset(midX - edgeTick / 2f, frame.top), Offset(midX + edgeTick / 2f, frame.top), handleStroke, StrokeCap.Round)
                drawLine(Color.White, Offset(midX - edgeTick / 2f, frame.bottom), Offset(midX + edgeTick / 2f, frame.bottom), handleStroke, StrokeCap.Round)
                drawLine(Color.White, Offset(frame.left, midY - edgeTick / 2f), Offset(frame.left, midY + edgeTick / 2f), handleStroke, StrokeCap.Round)
                drawLine(Color.White, Offset(frame.right, midY - edgeTick / 2f), Offset(frame.right, midY + edgeTick / 2f), handleStroke, StrokeCap.Round)
            }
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
