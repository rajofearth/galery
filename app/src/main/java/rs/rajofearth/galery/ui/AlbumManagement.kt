package rs.rajofearth.galery.ui

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rs.rajofearth.galery.R
import rs.rajofearth.galery.data.AlbumFolder
import rs.rajofearth.galery.data.AlbumMoveResult
import rs.rajofearth.galery.data.MediaAlbum
import rs.rajofearth.galery.data.MediaItem
import rs.rajofearth.galery.data.albumName
import rs.rajofearth.galery.data.canRename
import rs.rajofearth.galery.data.folder
import rs.rajofearth.galery.data.moveAlbumMedia
import rs.rajofearth.galery.ui.design.GalleryIcons
import rs.rajofearth.galery.ui.design.GalleryListRow
import rs.rajofearth.galery.ui.design.GalleryPillAction
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.design.GalleryTextField
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography

internal class AlbumManagement(
    val isBusy: Boolean,
    val manage: ((MediaAlbum) -> Unit)?,
    val move: ((List<MediaItem>) -> Unit)?,
)

internal class AlbumMoveModel : ViewModel() {
    var operation by mutableStateOf<AlbumMove?>(null)
        private set
    var pendingWriteUris by mutableStateOf<List<Uri>?>(null)
        private set
    var writeRequestLaunched by mutableStateOf(false)
    var writeApproval: CompletableDeferred<Boolean>? = null
        private set
    var completedOutcome by mutableStateOf<AlbumMoveOutcome?>(null)
        private set

    fun startMove(context: Context, items: List<MediaItem>, destination: AlbumFolder, rename: Boolean) {
        if (operation != null || items.isEmpty()) return
        val move = AlbumMove(items, destination, rename)
        operation = move
        val appContext = context.applicationContext
        viewModelScope.launch {
            val result = try {
                moveAlbumMedia(appContext.contentResolver, move.items, move.destination) { uris ->
                    val approval = CompletableDeferred<Boolean>()
                    writeApproval = approval
                    writeRequestLaunched = false
                    pendingWriteUris = uris
                    try {
                        approval.await()
                    } finally {
                        pendingWriteUris = null
                        writeRequestLaunched = false
                        writeApproval = null
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                AlbumMoveResult(moved = 0, cancelled = false)
            } finally {
                operation = null
            }
            completedOutcome = AlbumMoveOutcome(move, result)
        }
    }

    fun resolveWriteApproval(granted: Boolean) {
        writeApproval?.complete(granted)
    }

    fun consumeOutcome() {
        completedOutcome = null
    }
}

internal data class AlbumMove(val items: List<MediaItem>, val destination: AlbumFolder, val rename: Boolean)

internal data class AlbumMoveOutcome(val move: AlbumMove, val result: AlbumMoveResult)

@Composable
internal fun rememberAlbumManagement(
    albums: () -> List<MediaAlbum>,
    frameAtDraw: () -> GlassFrame?,
    onTrash: (List<MediaItem>) -> Unit,
    onMediaChanged: () -> Unit,
    pinnedAlbumKeys: Set<String> = emptySet(),
    onTogglePin: ((String) -> Unit)? = null,
): AlbumManagement {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return AlbumManagement(false, null, null)
    val context = LocalContext.current
    val activity = LocalActivity.current as ComponentActivity
    val model = remember(activity) { ViewModelProvider(activity)[AlbumMoveModel::class.java] }
    val resources = LocalResources.current
    val refresh by rememberUpdatedState(onMediaChanged)
    var sheet by remember { mutableStateOf<AlbumSheet?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        model.resolveWriteApproval(it.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(model.pendingWriteUris, model.writeRequestLaunched) {
        val uris = model.pendingWriteUris
        if (uris == null || model.writeRequestLaunched) return@LaunchedEffect
        model.writeRequestLaunched = true
        try {
            val request = withContext(Dispatchers.IO) { albumWriteRequest(context, uris) }
            launcher.launch(request)
        } catch (cancelled: CancellationException) {
            model.writeRequestLaunched = false
            throw cancelled
        } catch (_: RuntimeException) {
            Toast.makeText(context, R.string.album_move_permission_failed, Toast.LENGTH_LONG).show()
            model.resolveWriteApproval(false)
        }
    }

    LaunchedEffect(model.completedOutcome) {
        val outcome = model.completedOutcome ?: return@LaunchedEffect
        model.consumeOutcome()
        if (outcome.result.moved > 0) refresh()
        val text = when {
            outcome.result.cancelled && outcome.result.moved == 0 -> null
            outcome.result.moved == 0 -> resources.getString(R.string.album_move_failed)
            outcome.result.moved < outcome.move.items.size -> resources.getString(
                R.string.album_move_partial,
                outcome.result.moved,
                outcome.move.items.size,
            )
            outcome.move.rename -> resources.getString(R.string.album_renamed, outcome.move.destination.name)
            else -> resources.getQuantityString(
                R.plurals.album_move_done,
                outcome.result.moved,
                outcome.result.moved,
                outcome.move.destination.name,
            )
        }
        if (text != null) Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }

    fun startMove(items: List<MediaItem>, destination: AlbumFolder, rename: Boolean = false) {
        val changed = items.filter { it.albumKey != destination.key }
        sheet = null
        if (changed.isNotEmpty()) model.startMove(context, changed, destination, rename)
    }

    sheet?.let { active ->
        GallerySheet({ sheet = null }, frameAtDraw) {
            when (active) {
                is AlbumSheet.Actions -> {
                    val folder = active.album.folder
                    AlbumActionList(
                        album = active.album,
                        pinned = active.album.key in pinnedAlbumKeys,
                        onTogglePin = onTogglePin?.let { toggle ->
                            {
                                sheet = null
                                toggle(active.album.key)
                            }
                        },
                        onRename = if (folder.canRename && folder.accepts(active.album.items)) {
                            { sheet = AlbumSheet.Name(active.album.items, folder) }
                        } else {
                            null
                        },
                        onTrash = {
                            sheet = null
                            onTrash(active.album.items)
                        },
                    )
                }
                is AlbumSheet.MoveTo -> AlbumMovePicker(
                    items = active.items,
                    albums = albums(),
                    onCreate = { sheet = AlbumSheet.Name(active.items, original = null) },
                    onPick = { startMove(active.items, it) },
                )
                is AlbumSheet.Name -> {
                    val parent = active.original?.path?.substringBeforeLast('/') ?: "Pictures"
                    val existing = remember(active) { albums().map { it.folder }.toSet() }
                    AlbumNameForm(
                        original = active.original,
                        folderForName = { AlbumFolder(active.items.first().volumeName, "$parent/$it") },
                        exists = { candidate ->
                            existing.any {
                                it.volume == candidate.volume && it.path.equals(candidate.path, ignoreCase = true)
                            }
                        },
                        onCancel = {
                            sheet = if (active.original == null) AlbumSheet.MoveTo(active.items) else null
                        },
                        onSave = { startMove(active.items, it, rename = active.original != null) },
                    )
                }
            }
        }
    }

    return AlbumManagement(
        isBusy = model.operation != null,
        manage = { if (model.operation == null) sheet = AlbumSheet.Actions(it) },
        move = { items ->
            if (model.operation == null && items.isNotEmpty()) {
                if (items.any { it.volumeName != items.first().volumeName }) {
                    Toast.makeText(context, R.string.album_move_same_storage, Toast.LENGTH_LONG).show()
                } else {
                    sheet = AlbumSheet.MoveTo(items)
                }
            }
        },
    )
}

private sealed interface AlbumSheet {
    data class Actions(val album: MediaAlbum) : AlbumSheet
    data class MoveTo(val items: List<MediaItem>) : AlbumSheet
    data class Name(val items: List<MediaItem>, val original: AlbumFolder?) : AlbumSheet
}

@RequiresApi(Build.VERSION_CODES.R)
private fun albumWriteRequest(context: Context, uris: List<Uri>): IntentSenderRequest =
    IntentSenderRequest.Builder(MediaStore.createWriteRequest(context.contentResolver, uris).intentSender).build()

@Composable
private fun AlbumActionList(
    album: MediaAlbum,
    pinned: Boolean,
    onTogglePin: (() -> Unit)?,
    onRename: (() -> Unit)?,
    onTrash: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = GallerySpacing.lg)) {
        GalleryText(
            text = album.name.ifBlank { stringResource(R.string.device_storage) },
            modifier = Modifier
                .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.xs)
                .semantics { heading() },
            style = GalleryTypography.titleLarge,
        )
        if (onTogglePin != null) {
            GalleryListRow(
                title = stringResource(if (pinned) R.string.album_unpin else R.string.album_pin),
                leadingIcon = if (pinned) GalleryIcons.Pin else GalleryIcons.PinOutlined,
                onClick = onTogglePin,
            )
        }
        if (onRename != null) {
            GalleryListRow(
                title = stringResource(R.string.album_rename),
                leadingIcon = GalleryIcons.Edit,
                onClick = onRename,
            )
        }
        GalleryListRow(
            title = stringResource(R.string.album_delete),
            leadingIcon = GalleryIcons.DeleteOutline,
            destructive = true,
            onClick = onTrash,
        )
    }
}

@Composable
private fun AlbumMovePicker(
    items: List<MediaItem>,
    albums: List<MediaAlbum>,
    onCreate: () -> Unit,
    onPick: (AlbumFolder) -> Unit,
) {
    val options = remember(albums, items) {
        val current = items.mapTo(HashSet()) { it.albumKey }
        albums.filter { album ->
            (current.size > 1 || album.key !in current) && album.folder.accepts(items)
        }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = GallerySpacing.lg)) {
        Column(
            Modifier.padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.xs),
            verticalArrangement = Arrangement.spacedBy(GallerySpacing.xs),
        ) {
            GalleryText(
                text = stringResource(R.string.album_move_title),
                modifier = Modifier.semantics { heading() },
                style = GalleryTypography.titleLarge,
            )
            GalleryText(
                text = pluralStringResource(R.plurals.album_move_prompt, items.size, items.size),
                color = GalleryTheme.colors.onSurfaceVariant,
                style = GalleryTypography.bodyMedium,
            )
        }
        GalleryListRow(
            title = stringResource(R.string.album_create),
            leadingIcon = GalleryIcons.CreateNewAlbum,
            onClick = onCreate,
        )
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(options, key = { it.key }) { album ->
                GalleryListRow(
                    title = album.name,
                    subtitle = album.folder.path,
                    onClick = { onPick(album.folder) },
                )
            }
        }
    }
}

@Composable
private fun AlbumNameForm(
    original: AlbumFolder?,
    folderForName: (String) -> AlbumFolder,
    exists: (AlbumFolder) -> Boolean,
    onCancel: () -> Unit,
    onSave: (AlbumFolder) -> Unit,
) {
    var input by remember(original) { mutableStateOf(original?.name.orEmpty()) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(original) { focusRequester.requestFocus() }
    val destination = albumName(input)?.let(folderForName)
    val nameTaken = destination != null && destination != original && exists(destination)
    val canSave = destination != null && destination != original && !nameTaken
    val errorText = when {
        nameTaken -> stringResource(R.string.album_name_used)
        input.isNotBlank() && destination == null -> stringResource(R.string.album_name_invalid)
        else -> null
    }
    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = GallerySpacing.lg)
            .padding(bottom = GallerySpacing.lg),
        verticalArrangement = Arrangement.spacedBy(GallerySpacing.md),
    ) {
        GalleryText(
            text = stringResource(if (original == null) R.string.album_create else R.string.album_rename),
            modifier = Modifier.semantics { heading() },
            style = GalleryTypography.titleLarge,
        )
        GalleryTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.album_name),
            error = errorText,
            shape = GalleryShapes.cover,
            imeAction = ImeAction.Done,
            onAction = { if (canSave && destination != null) onSave(destination) },
            focusRequester = focusRequester,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm, Alignment.End),
        ) {
            GalleryPillAction(stringResource(R.string.album_cancel), onClick = onCancel)
            GalleryPillAction(
                label = stringResource(if (original == null) R.string.album_create_move else R.string.album_rename),
                primary = true,
                enabled = canSave,
            ) {
                if (destination != null) onSave(destination)
            }
        }
    }
}
