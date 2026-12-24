package rs.rajofearth.galery.ui

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rs.rajofearth.galery.R
import rs.rajofearth.galery.data.MediaItem
import rs.rajofearth.galery.ui.design.GalleryConfirmSheet
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.LocalGalleryPalette

private const val ACTIONS_TAG = "MediaSelectionActions"
private const val MAX_SHARE_ITEMS = 100
private const val MAX_TRASH_REQUEST_SIZE = 2_000

private enum class DirectTrashResult { Updated, NeedsPermission, Skipped }

internal class MediaTrashModel : ViewModel() {
    var trashUris by mutableStateOf<List<String>>(emptyList())
    var trashedCount by mutableIntStateOf(0)
    var directChanges by mutableIntStateOf(0)
    var restoring by mutableStateOf(false)
    var requestInFlight by mutableStateOf(false)

    fun start(uris: List<String>, restore: Boolean) {
        if (trashUris.isNotEmpty() || uris.isEmpty()) return
        restoring = restore
        trashedCount = 0
        directChanges = 0
        requestInFlight = false
        trashUris = uris
    }

    fun finish(): Boolean {
        val changed = directChanges > 0 || trashedCount > 0
        trashUris = emptyList()
        trashedCount = 0
        directChanges = 0
        requestInFlight = false
        return changed
    }
}

internal class MediaSelectionActions(
    val isBusy: Boolean,
    val canTrash: Boolean,
    val share: (List<MediaItem>) -> Unit,
    val trash: (List<MediaItem>) -> Unit,
    val restore: (List<MediaItem>) -> Unit,
    val details: (List<MediaItem>, Set<String>) -> Unit,
)

@Composable
internal fun rememberMediaSelectionActions(
    frameAtDraw: () -> GlassFrame?,
    onMediaChanged: () -> Unit,
    useDarkSheet: Boolean = false,
): MediaSelectionActions {
    val context = LocalContext.current
    val activity = LocalActivity.current as ComponentActivity
    val trashModel = remember(activity) { ViewModelProvider(activity)[MediaTrashModel::class.java] }
    val mediaChanged by rememberUpdatedState(onMediaChanged)
    val canTrash = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    var details by remember { mutableStateOf<MediaDetails?>(null) }
    var awaitingConfirmation by remember { mutableStateOf<List<MediaItem>>(emptyList()) }

    fun finishTrash() {
        if (trashModel.finish()) mediaChanged()
    }

    val trashLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            trashModel.trashedCount = (trashModel.trashedCount + MAX_TRASH_REQUEST_SIZE)
                .coerceAtMost(trashModel.trashUris.size)
            if (trashModel.trashedCount == trashModel.trashUris.size) {
                finishTrash()
            } else {
                trashModel.requestInFlight = false
            }
        } else {
            if (result.data?.hasExtra(
                    ActivityResultContracts.StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION,
                ) == true
            ) {
                Toast.makeText(context, R.string.media_trash_failed, Toast.LENGTH_LONG).show()
            } else if (trashModel.trashedCount > 0 || trashModel.directChanges > 0) {
                Toast.makeText(context, R.string.media_trash_partial, Toast.LENGTH_LONG).show()
            }
            finishTrash()
        }
    }

    LaunchedEffect(trashModel.trashUris, trashModel.trashedCount, trashModel.requestInFlight) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
            trashModel.requestInFlight ||
            trashModel.trashUris.isEmpty()
        ) {
            return@LaunchedEffect
        }
        val end = (trashModel.trashedCount + MAX_TRASH_REQUEST_SIZE).coerceAtMost(trashModel.trashUris.size)
        val uris = trashModel.trashUris.subList(trashModel.trashedCount, end).map(Uri::parse)
        try {
            val trash = !trashModel.restoring
            val (updatedCount, pending) = withContext(Dispatchers.IO) {
                var updated = 0
                val needsPermission = ArrayList<Uri>()
                for (uri in uris) {
                    when (trashDirectly(context, uri, trash)) {
                        DirectTrashResult.Updated -> updated++
                        DirectTrashResult.NeedsPermission -> needsPermission.add(uri)
                        DirectTrashResult.Skipped -> Unit
                    }
                }
                updated to needsPermission
            }
            trashModel.directChanges += updatedCount
            if (pending.isEmpty()) {
                trashModel.trashedCount = end
                if (trashModel.trashedCount == trashModel.trashUris.size) finishTrash()
                return@LaunchedEffect
            }
            val request = withContext(Dispatchers.IO) { createTrashRequest(context, pending, trash) }
            trashModel.requestInFlight = true
            trashLauncher.launch(request)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: RuntimeException) {
            Log.w(ACTIONS_TAG, "Could not request system trash", exception)
            Toast.makeText(context, R.string.media_trash_failed, Toast.LENGTH_LONG).show()
            finishTrash()
        }
    }

    val sheetPalette = if (useDarkSheet) GalleryTheme.dark else GalleryTheme.colors
    CompositionLocalProvider(LocalGalleryPalette provides sheetPalette) {
        details?.let { selection ->
            MediaDetailsDialog(selection.items, selection.favoriteKeys, frameAtDraw) { details = null }
        }
        if (awaitingConfirmation.isNotEmpty()) {
            val count = awaitingConfirmation.size
            GalleryConfirmSheet(
                title = pluralStringResource(R.plurals.media_trash_confirm, count, count),
                body = stringResource(R.string.media_trash_restorable),
                confirmLabel = stringResource(R.string.trash_selection),
                cancelLabel = stringResource(R.string.media_trash_cancel),
                destructive = true,
                frameAtDraw = frameAtDraw,
                onDismiss = { awaitingConfirmation = emptyList() },
                onConfirm = {
                    val targets = awaitingConfirmation
                    if (targets.isEmpty()) return@GalleryConfirmSheet
                    awaitingConfirmation = emptyList()
                    trashModel.start(targets.map { it.contentUri.toString() }, restore = false)
                },
            )
        }
    }

    return MediaSelectionActions(
        isBusy = trashModel.trashUris.isNotEmpty(),
        canTrash = canTrash,
        share = { items -> if (items.isNotEmpty()) shareMedia(context, items) },
        trash = { items ->
            if (!canTrash) {
                Toast.makeText(context, R.string.media_trash_unavailable, Toast.LENGTH_LONG).show()
            } else if (items.isNotEmpty() && trashModel.trashUris.isEmpty()) {
                awaitingConfirmation = items
            }
        },
        restore = { items ->
            if (canTrash && items.isNotEmpty() && trashModel.trashUris.isEmpty()) {
                trashModel.start(items.map { it.contentUri.toString() }, restore = true)
            }
        },
        details = { items, favoriteKeys ->
            if (items.isNotEmpty()) details = MediaDetails(items.toList(), favoriteKeys)
        },
    )
}

@RequiresApi(Build.VERSION_CODES.R)
private fun trashDirectly(context: Context, uri: Uri, trash: Boolean): DirectTrashResult = try {
    val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, if (trash) 1 else 0) }
    if (context.contentResolver.update(uri, values, null, null) > 0) {
        DirectTrashResult.Updated
    } else {
        DirectTrashResult.Skipped
    }
} catch (_: SecurityException) {
    DirectTrashResult.NeedsPermission
} catch (_: RuntimeException) {
    DirectTrashResult.Skipped
}

@RequiresApi(Build.VERSION_CODES.R)
private fun createTrashRequest(context: Context, uris: List<Uri>, trash: Boolean): IntentSenderRequest {
    val pendingIntent = MediaStore.createTrashRequest(context.contentResolver, uris, trash)
    return IntentSenderRequest.Builder(pendingIntent.intentSender).build()
}

private fun shareMedia(context: Context, items: List<MediaItem>) {
    if (items.size > MAX_SHARE_ITEMS) {
        Toast.makeText(context, context.getString(R.string.media_share_limit, MAX_SHARE_ITEMS), Toast.LENGTH_LONG).show()
        return
    }
    val uris = ArrayList(items.map { it.contentUri })
    val mimeTypes = items.map {
        it.mimeType?.takeIf(String::isNotBlank) ?: if (it.isVideo) "video/*" else "image/*"
    }.toSet()
    val intentType = when {
        mimeTypes.size == 1 -> mimeTypes.first()
        items.all { it.isVideo } -> "video/*"
        items.none { it.isVideo } -> "image/*"
        else -> "*/*"
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }
    intent.type = intentType
    intent.clipData = ClipData(null, mimeTypes.toTypedArray(), ClipData.Item(uris.first())).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(intent, null))
    } catch (exception: RuntimeException) {
        Log.w(ACTIONS_TAG, "Could not open Android Sharesheet", exception)
        Toast.makeText(context, R.string.media_share_failed, Toast.LENGTH_LONG).show()
    }
}

private data class MediaDetails(val items: List<MediaItem>, val favoriteKeys: Set<String>)
