package rs.rajofearth.galery.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import coil3.memory.MemoryCache
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import rs.rajofearth.galery.R
import rs.rajofearth.galery.applyGalleryBackground
import rs.rajofearth.galery.data.GaleryPreferences
import rs.rajofearth.galery.data.GalleryAppearance
import rs.rajofearth.galery.data.MediaItem
import rs.rajofearth.galery.data.MediaLayout
import rs.rajofearth.galery.data.MediaSort
import rs.rajofearth.galery.data.MediaSortField
import rs.rajofearth.galery.data.MediaStoreMediaRepository
import rs.rajofearth.galery.data.filteredBy
import rs.rajofearth.galery.data.sortedBy
import rs.rajofearth.galery.data.toAlbums
import rs.rajofearth.galery.explore.ExploreSettingsContent
import rs.rajofearth.galery.explore.ExploreTabContent
import rs.rajofearth.galery.explore.rememberExploreController
import rs.rajofearth.galery.ui.design.GalleryMotion
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.LocalGalleryPalette

@Composable
internal fun GaleryApp(prefs: GaleryPreferences) {
    var appearance by remember(prefs) { mutableStateOf(prefs.appearance) }
    val palette = if (appearance.usesLightPalette(isSystemInDarkTheme())) GalleryTheme.light else GalleryTheme.dark
    CompositionLocalProvider(LocalGalleryPalette provides palette) {
        GaleryContent(prefs, appearance) {
            prefs.appearance = it
            appearance = it
        }
    }
}

@Composable
internal fun GallerySystemBars(light: Boolean) {
    val window = LocalActivity.current?.window ?: return
    SideEffect {
        window.applyGalleryBackground(light)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}

@Composable
private fun GaleryContent(
    prefs: GaleryPreferences,
    appearance: GalleryAppearance,
    onAppearance: (GalleryAppearance) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalView.current.findViewTreeLifecycleOwner()?.lifecycle
    var foreground by remember(lifecycle) {
        mutableStateOf(lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true)
    }
    val updates = rememberGalleryUpdates(foreground)
    val permissionHistory = remember(context) {
        context.getSharedPreferences("media-access", Context.MODE_PRIVATE)
    }
    var accessGranted by remember(context) { mutableStateOf(mediaAccessGranted(context)) }
    var partialAccess by remember(context) { mutableStateOf(hasPartialMediaAccess(context)) }
    var askedBefore by remember(permissionHistory) {
        mutableStateOf(permissionHistory.getBoolean("asked", false))
    }
    var refresh by remember { mutableIntStateOf(0) }
    val requestAccess = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        accessGranted = mediaAccessGranted(context)
        partialAccess = hasPartialMediaAccess(context)
        refresh++
    }
    fun askForAccess() {
        if (!askedBefore) {
            permissionHistory.edit { putBoolean("asked", true) }
            askedBefore = true
        }
        requestAccess.launch(mediaPermissions())
    }

    DisposableEffect(lifecycle, context) {
        var hasResumed = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                foreground = true
                val currentAccess = mediaAccessGranted(context)
                if (hasResumed || currentAccess != accessGranted) refresh++
                accessGranted = currentAccess
                partialAccess = hasPartialMediaAccess(context)
                hasResumed = true
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                foreground = false
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    val accessState = MediaAccessDecision.forResult(accessGranted, askedBefore)
    if (!accessGranted) GallerySystemBars(GalleryTheme.colors.light)
    LaunchedEffect(accessState) {
        if (accessState == MediaAccessState.RequestFirstTime) askForAccess()
    }

    MediaAccessGate(
        state = accessState,
        onRequestAccess = ::askForAccess,
        onOpenSettings = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        },
        partialAccess = partialAccess,
    ) {
        GaleryLibrary(prefs, appearance, onAppearance, refresh, updates, foreground, onRefresh = { refresh++ })
    }
}

private const val TRASH_ROUTE = "<trash>"

private data class ViewerSession(
    val items: List<MediaItem>,
    val initialIndex: Int,
    val thumbnail: MemoryCache.Key?,
) {
    val initialItem: MediaItem get() = items[initialIndex]
}

@Composable
private fun GaleryLibrary(
    prefs: GaleryPreferences,
    appearance: GalleryAppearance,
    onAppearance: (GalleryAppearance) -> Unit,
    refresh: Int,
    updates: GalleryUpdates,
    foreground: Boolean,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val repository = remember(context) { MediaStoreMediaRepository(context.applicationContext) }
    val explore = rememberExploreController(prefs)
    val exploreState by explore.uiState.collectAsState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    var layout by remember(prefs) { mutableStateOf(prefs.layout) }
    var sort by remember(prefs) { mutableStateOf(prefs.sort) }
    var photoFilter by rememberSaveable { mutableStateOf(PhotoFilter.All) }
    var searchFilter by rememberSaveable { mutableStateOf(PhotoFilter.All) }
    var timelineJump by remember { mutableStateOf<String?>(null) }
    var timelineOpen by remember { mutableStateOf(false) }
    var favoriteKeys by remember(prefs) { mutableStateOf(prefs.favoriteKeys) }
    var pinnedAlbumKeys by remember(prefs) { mutableStateOf(prefs.pinnedAlbumKeys) }
    var recentSearches by remember(prefs) { mutableStateOf(prefs.recentSearches) }
    var media by remember { mutableStateOf<List<MediaItem>?>(null) }
    var trashItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var trashCount by remember { mutableStateOf<Int?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(GaleryTab.AllMedia) }
    var albumKey by rememberSaveable { mutableStateOf<String?>(null) }
    var exploreGroupTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var exploreGroupKeys by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf(emptySet<String>()) }

    var viewer by remember { mutableStateOf<ViewerSession?>(null) }
    var viewerItem by remember { mutableStateOf<MediaItem?>(null) }
    var viewerPhase by remember { mutableStateOf<ViewerTransitionPhase?>(null) }
    var viewerContainerSize by remember { mutableStateOf(Size.Zero) }
    var closingDragRect by remember { mutableStateOf<Rect?>(null) }
    var closingVelocity by remember { mutableFloatStateOf(0f) }
    var dragBackdropAlpha by remember { mutableFloatStateOf(1f) }
    var closeRequested by remember { mutableStateOf(false) }

    var editorSource by rememberSaveable { mutableStateOf<Uri?>(null) }
    var editorName by rememberSaveable { mutableStateOf("") }
    var editorOpened by remember { mutableStateOf(editorSource != null) }

    GallerySystemBars(GalleryTheme.colors.light && viewer == null && editorSource == null)
    val scrollStates = rememberSaveableStateHolder()
    val albumScroll = rememberLazyGridState()

    val requestMediaLocation = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        explore.refreshLocationPermission()
        if (granted && explore.isEnabled) explore.rescanNow()
    }

    DisposableEffect(explore) {
        onDispose { explore.close() }
    }

    LaunchedEffect(exploreState.enabled, media) {
        media?.let { explore.syncLibrary(it) }
    }

    LaunchedEffect(exploreState.enabled) {
        if (!exploreState.enabled && tab == GaleryTab.Explore) {
            tab = GaleryTab.AllMedia
            exploreGroupTitle = null
            exploreGroupKeys = emptyList()
        }
    }

    LaunchedEffect(repository, refresh) {
        loadFailed = false
        try {
            val items = repository.loadMedia()
            media = items
            val activeKeys = items.mapTo(HashSet(items.size)) { it.key }
            if (prefs.favoriteKeys.any { it !in activeKeys }) {
                val trashed = try {
                    if (trashItems.isNotEmpty() && trashCount == trashItems.size) {
                        trashItems
                    } else {
                        repository.loadMedia(trashed = true).also { loaded ->
                            trashItems = loaded
                            trashCount = loaded.size
                        }
                    }
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
                if (trashed != null) {
                    val mountedVolumes = withContext(Dispatchers.IO) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            MediaStore.getExternalVolumeNames(context)
                        } else {
                            setOf("external")
                        }
                    }
                    favoriteKeys = prefs.pruneFavorites(
                        items = items,
                        trashedKeys = trashed.mapTo(HashSet(trashed.size)) { it.key },
                        mountedVolumes = mountedVolumes,
                    )
                }
            }
        } catch (_: IOException) {
            loadFailed = true
        } catch (_: SecurityException) {
            loadFailed = true
        }
    }

    val trashOpen = tab == GaleryTab.Albums && albumKey == TRASH_ROUTE
    val showTrashCount = tab == GaleryTab.Albums && albumKey == null && !searching && !settingsOpen
    LaunchedEffect(repository, trashOpen, showTrashCount, refresh) {
        try {
            if (trashOpen) {
                trashItems = repository.loadMedia(trashed = true)
                trashCount = trashItems.size
            } else if (showTrashCount) {
                trashCount = repository.countTrashedMedia()
            }
        } catch (_: IOException) {
            if (trashOpen) trashItems = emptyList()
            trashCount = null
        } catch (_: SecurityException) {
            if (trashOpen) trashItems = emptyList()
            trashCount = null
        }
    }

    val sortedMedia = remember(media, sort) {
        val items = media.orEmpty()
        if (sort == MediaSort()) items else items.sortedBy(sort)
    }
    val albumIndex = remember(sortedMedia) { lazy { sortedMedia.toAlbums() } }
    val albums = if (tab == GaleryTab.Albums && !trashOpen) {
        albumIndex.value
    } else {
        emptyList()
    }
    val album = remember(albums, albumKey) { albums.firstOrNull { it.key == albumKey } }
    val exploreGroupItems = remember(sortedMedia, exploreGroupTitle, exploreGroupKeys) {
        if (exploreGroupTitle == null) {
            emptyList()
        } else {
            val keySet = exploreGroupKeys.toHashSet()
            sortedMedia.filter { it.key in keySet }
        }
    }

    LaunchedEffect(media, albumKey, trashOpen, album, tab) {
        if (media != null && tab == GaleryTab.Albums && albumKey != null && !trashOpen && album == null) {
            albumKey = null
        }
    }
    LaunchedEffect(media, exploreGroupTitle, exploreGroupItems) {
        if (media != null && exploreGroupTitle != null && exploreGroupItems.isEmpty()) {
            exploreGroupTitle = null
            exploreGroupKeys = emptyList()
        }
    }

    val unfiltered = remember(tab, sortedMedia, album, favoriteKeys, trashOpen, trashItems, sort, exploreGroupTitle, exploreGroupItems) {
        when (tab) {
            GaleryTab.AllMedia -> sortedMedia
            GaleryTab.Albums -> if (trashOpen) trashItems.sortedBy(sort) else album?.items ?: sortedMedia
            GaleryTab.Explore -> if (exploreGroupTitle != null) exploreGroupItems else sortedMedia
            GaleryTab.Favorites -> sortedMedia.filter { it.key in favoriteKeys }
        }
    }
    val filter = if (searching) searchFilter else if (tab == GaleryTab.AllMedia) photoFilter else PhotoFilter.All
    val photos = remember(sortedMedia, photoFilter) { sortedMedia.withPhotoFilter(photoFilter) }
    val photosRoot = tab == GaleryTab.AllMedia && !searching
    val filteredUnfiltered = remember(unfiltered, filter) { unfiltered.withPhotoFilter(filter) }
    val searchResults by produceState(initialValue = filteredUnfiltered, filteredUnfiltered, query, searching) {
        val trimmed = query.trim()
        if (!searching || trimmed.isEmpty()) {
            value = filteredUnfiltered
        } else {
            delay(80L)
            value = withContext(Dispatchers.Default) {
                filteredUnfiltered.filteredBy(trimmed)
            }
        }
    }
    val visibleItems = when {
        photosRoot -> photos
        searching -> searchResults
        else -> filteredUnfiltered
    }
    val dated = sort.field == MediaSortField.Date
    val photoContent = remember(photos, layout, dated) { lazy { MediaTileContent(photos, layout, dated) } }
    val favoriteCover = if (tab == GaleryTab.Albums) {
        remember(sortedMedia, favoriteKeys) {
            if (favoriteKeys.isEmpty()) null else sortedMedia.firstOrNull { it.key in favoriteKeys }
        }
    } else {
        null
    }
    val visibleKeys = remember(visibleItems) {
        lazy { visibleItems.mapTo(HashSet(visibleItems.size)) { it.key } }
    }
    val selectedVisibleKeys = remember(visibleKeys, selectedKeys) {
        if (selectedKeys.all { it in visibleKeys.value }) selectedKeys else selectedKeys.intersect(visibleKeys.value)
    }

    fun selectedMedia() = visibleItems.filter { it.key in selectedVisibleKeys }

    fun closeSearch() {
        query = ""
        searching = false
        searchFilter = PhotoFilter.All
    }

    val reporter = (LocalActivity.current as? ComponentActivity)?.fullyDrawnReporter
    var viewportReady by remember(reporter) { mutableStateOf(reporter?.isFullyDrawnReported != false) }
    DisposableEffect(reporter) {
        reporter?.addOnReportDrawnListener { viewportReady = true }
        onDispose {}
    }
    val backdrop = rememberGlassBackdrop(
        enabled = visibleItems.isNotEmpty() &&
            viewer == null &&
            editorSource == null &&
            !settingsOpen &&
            !timelineOpen &&
            (viewportReady || !photosRoot),
    )
    val viewerGlass = remember { mutableStateOf<(() -> GlassFrame?)?>(null) }
    GalleryUpdateHost(
        updates = updates,
        foreground = foreground,
        canOffer = viewer == null && viewerPhase == null && editorSource == null && selectedVisibleKeys.isEmpty() && !searching,
        frameAtDraw = if (settingsOpen) null else ({ backdrop.frame }),
    )
    val actions = rememberMediaSelectionActions(
        frameAtDraw = { if (viewer == null) backdrop.frame else viewerGlass.value?.invoke() },
        onMediaChanged = {
            selectedKeys = emptySet()
            if (viewer != null) closeRequested = true
            onRefresh()
        },
        useDarkSheet = viewer != null,
    )
    val albumActions = rememberAlbumManagement(
        albums = { albumIndex.value },
        frameAtDraw = { backdrop.frame },
        onTrash = actions.trash,
        onMediaChanged = {
            selectedKeys = emptySet()
            albumKey = null
            onRefresh()
        },
        pinnedAlbumKeys = pinnedAlbumKeys,
        onTogglePin = { pinnedAlbumKeys = prefs.togglePinnedAlbum(it) },
    )

    BackHandler(
        enabled = viewer == null && (
            selectedVisibleKeys.isNotEmpty() ||
                searching ||
                albumKey != null ||
                exploreGroupTitle != null ||
                tab == GaleryTab.Favorites
            ),
    ) {
        when {
            selectedVisibleKeys.isNotEmpty() -> selectedKeys = emptySet()
            searching -> closeSearch()
            exploreGroupTitle != null -> {
                exploreGroupTitle = null
                exploreGroupKeys = emptyList()
            }
            tab == GaleryTab.Favorites -> tab = GaleryTab.Albums
            else -> albumKey = null
        }
    }

    val routeKey = when (tab) {
        GaleryTab.Albums -> albumKey ?: "albums"
        GaleryTab.Explore -> exploreGroupTitle?.let { "explore:$it" } ?: "explore"
        else -> tab.name
    }
    val sectionKey = if (searching) "$routeKey:search" else routeKey
    var activeTiles by remember { mutableStateOf<MediaTilesState?>(null) }

    LaunchedEffect(closeRequested) {
        if (!closeRequested) return@LaunchedEffect
        val session = viewer
        val currentItem = viewerItem ?: session?.initialItem
        if (currentItem == null) {
            viewer = null
            viewerItem = null
            viewerPhase = null
            closeRequested = false
            closingDragRect = null
            closingVelocity = 0f
            dragBackdropAlpha = 1f
            return@LaunchedEffect
        }
        if (activeTiles?.reveal(currentItem.key) == true) {
            withFrameNanos {}
            withFrameNanos {}
        }
        val targetRect = activeTiles?.boundsInRoot(currentItem.key)
        val thumb = activeTiles?.thumbnailKey(currentItem.key)
            ?: session?.thumbnail?.takeIf { currentItem.key == session.initialItem.key }
        val fromRect = closingDragRect ?: computeFittedRect(viewerContainerSize, currentItem.aspectRatio)
        viewerPhase = ViewerTransitionPhase.Closing(
            item = currentItem,
            fromRect = fromRect,
            targetRect = targetRect,
            thumbnail = thumb,
            initialVelocity = closingVelocity,
        )
    }

    val exploreTotal = maxOf(exploreState.totalCount, media?.size ?: 0, exploreState.indexedCount)
    val exploreSummary = when {
        exploreState.indexing -> stringResource(R.string.explore_indexing, exploreState.indexedCount, exploreTotal)
        exploreState.enabled -> stringResource(R.string.explore_indexed_summary, exploreState.indexedCount, exploreTotal)
        else -> stringResource(R.string.explore_settings_summary)
    }

    if (settingsOpen) {
        GallerySettings(
            updates = updates,
            appearance = appearance,
            onAppearance = onAppearance,
            exploreSummary = exploreSummary,
            exploreContent = {
                ExploreSettingsContent(
                    controller = explore,
                    mediaCount = media?.size ?: 0,
                    onRequestLocationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            requestMediaLocation.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
                        }
                    },
                    onOpenExplore = {
                        settingsOpen = false
                        tab = GaleryTab.Explore
                        albumKey = null
                        exploreGroupTitle = null
                        exploreGroupKeys = emptyList()
                        selectedKeys = emptySet()
                        closeSearch()
                    },
                )
            },
            onClose = { settingsOpen = false },
        )
        return
    }

    val hiddenTileKey = when (val phase = viewerPhase) {
        is ViewerTransitionPhase.Opening -> phase.item.key
        is ViewerTransitionPhase.Closing -> phase.item.key
        else -> null
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { viewerContainerSize = Size(it.width.toFloat(), it.height.toFloat()) },
    ) {
        Box(Modifier.fillMaxSize().then(if (editorSource != null) Modifier.clearAndSetSemantics {} else Modifier)) {
            GaleryScreen(
                tab = tab,
                onManageAlbum = albumActions.manage?.takeUnless { actions.isBusy },
                onMove = if (trashOpen) null else albumActions.move?.let { move -> { move(selectedMedia()) } },
                onOpenSettings = { settingsOpen = true },
                onTabSelected = {
                    if (it != tab) {
                        tab = it
                        albumKey = null
                        exploreGroupTitle = null
                        exploreGroupKeys = emptyList()
                        selectedKeys = emptySet()
                        closeSearch()
                    } else if (it == GaleryTab.Albums && albumKey != null) {
                        albumKey = null
                        selectedKeys = emptySet()
                        closeSearch()
                    } else if (it == GaleryTab.Explore && exploreGroupTitle != null) {
                        exploreGroupTitle = null
                        exploreGroupKeys = emptyList()
                        selectedKeys = emptySet()
                        closeSearch()
                    }
                },
                album = album,
                onAlbumSelected = { albumKey = it.key },
                onExitAlbum = {
                    albumKey = null
                    closeSearch()
                },
                albums = albums,
                albumScroll = albumScroll,
                pinnedAlbumKeys = pinnedAlbumKeys,
                favoriteCover = favoriteCover,
                favoriteCount = favoriteKeys.size,
                trashOpen = trashOpen,
                trashCount = trashCount,
                onOpenTrash = if (actions.canTrash) ({ albumKey = TRASH_ROUTE; closeSearch() }) else null,
                onRestore = { actions.restore(selectedMedia()) },
                exploreEnabled = exploreState.enabled,
                exploreGroupTitle = exploreGroupTitle,
                onExitExploreGroup = {
                    exploreGroupTitle = null
                    exploreGroupKeys = emptyList()
                    closeSearch()
                },
                exploreContent = { modifier, contentPadding ->
                    ExploreTabContent(
                        controller = explore,
                        items = sortedMedia,
                        contentPadding = contentPadding,
                        onOpenGroup = { title, groupItems ->
                            exploreGroupTitle = title
                            exploreGroupKeys = groupItems.map { it.key }
                            selectedKeys = emptySet()
                        },
                        onOpenItem = { item, thumbnail ->
                            if (viewer == null && viewerPhase == null) {
                                val index = sortedMedia.indexOfFirst { it.key == item.key }
                                if (index >= 0) {
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                    closingDragRect = null
                                    closingVelocity = 0f
                                    dragBackdropAlpha = 1f
                                    viewer = ViewerSession(sortedMedia, index, thumbnail)
                                    viewerItem = item
                                    viewerPhase = ViewerTransitionPhase.Open
                                }
                            }
                        },
                        modifier = modifier,
                    )
                },
                timelineItems = visibleItems,
                onTimelineOpenChange = { timelineOpen = it },
                photoFilter = photoFilter,
                onPhotoFilter = { photoFilter = it },
                searchFilter = searchFilter,
                onSearchFilter = { searchFilter = it },
                onTimelineJump = { timelineJump = it.key },
                searching = searching,
                focusSearch = viewer == null && editorSource == null,
                onSearch = { searching = true },
                onCloseSearch = ::closeSearch,
                query = query,
                onQueryChange = { query = it },
                searchResultCount = visibleItems.size,
                recentSearches = recentSearches,
                onRecordSearch = { recentSearches = prefs.recordSearch(it) },
                onClearRecentSearches = { recentSearches = prefs.clearRecentSearches() },
                layout = layout,
                onToggleLayout = {
                    layout = if (layout == MediaLayout.Mosaic) MediaLayout.Grid else MediaLayout.Mosaic
                    prefs.layout = layout
                },
                sort = sort,
                onSort = {
                    sort = it
                    prefs.sort = it
                },
                selectionCount = selectedVisibleKeys.size,
                selectionBusy = actions.isBusy || albumActions.isBusy,
                onClearSelection = { selectedKeys = emptySet() },
                onSelectAll = { selectedKeys = visibleKeys.value },
                onShare = { actions.share(selectedMedia()) },
                removeFavorites = favoriteKeys.containsAll(selectedVisibleKeys),
                onFavoriteSelection = {
                    favoriteKeys = prefs.toggleFavorites(selectedVisibleKeys)
                    selectedKeys = emptySet()
                },
                onTrash = { actions.trash(selectedMedia()) },
                onDetails = { actions.details(selectedMedia(), favoriteKeys) },
                hasMedia = media != null,
                backdrop = backdrop,
                loadFailed = loadFailed,
                onRetry = onRefresh,
                hasItems = visibleItems.isNotEmpty(),
            ) { modifier, contentPadding ->
                scrollStates.SaveableStateProvider(sectionKey) {
                    val content = if (photosRoot) {
                        photoContent.value
                    } else {
                        remember(visibleItems, layout, dated) {
                            MediaTileContent(visibleItems, layout, dated)
                        }
                    }
                    val tiles = rememberMediaTilesState(content)
                    DisposableEffect(tiles) {
                        activeTiles = tiles
                        onDispose { if (activeTiles === tiles) activeTiles = null }
                    }
                    LaunchedEffect(timelineJump, tiles) {
                        val itemKey = timelineJump ?: return@LaunchedEffect
                        tiles.jumpToDate(itemKey)
                        timelineJump = null
                    }
                    LaunchedEffect(query, searchFilter) {
                        if (searching) tiles.resetScroll()
                    }
                    MediaTiles(
                        state = tiles,
                        selectedKeys = selectedVisibleKeys,
                        mediaKeys = { visibleItems.map { it.key } },
                        onRangeSelectionChange = { if (viewer == null) selectedKeys = it },
                        onOpen = { item, thumbnail ->
                            if (viewer == null && viewerPhase == null) {
                                val index = visibleItems.indexOfFirst { it.key == item.key }
                                if (index >= 0) {
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                    val sourceRect = activeTiles?.boundsInRoot(item.key)
                                    closingDragRect = null
                                    closingVelocity = 0f
                                    dragBackdropAlpha = 1f
                                    viewer = ViewerSession(visibleItems, index, thumbnail)
                                    viewerItem = item
                                    viewerPhase = if (sourceRect != null) {
                                        ViewerTransitionPhase.Opening(item, sourceRect, thumbnail)
                                    } else {
                                        ViewerTransitionPhase.Open
                                    }
                                }
                            }
                        },
                        onSelect = { item ->
                            if (viewer == null) {
                                selectedKeys = if (item.key in selectedKeys) {
                                    selectedKeys - item.key
                                } else {
                                    selectedKeys + item.key
                                }
                            }
                        },
                        modifier = modifier,
                        contentPadding = contentPadding,
                        reportStartup = photosRoot && !viewportReady,
                        hiddenKey = hiddenTileKey,
                        sortField = sort.field,
                    )
                }
            }

            val session = viewer
            if (session != null) {
                CompositionLocalProvider(LocalGalleryPalette provides GalleryTheme.dark) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = if (viewerPhase is ViewerTransitionPhase.Open) 1f else 0f },
                    ) {
                        MediaViewer(
                            items = session.items,
                            initialIndex = session.initialIndex,
                            initialThumbnail = session.thumbnail,
                            onDismiss = { closeRequested = true },
                            visible = viewerPhase is ViewerTransitionPhase.Open && editorSource == null,
                            entrySettled = viewerPhase is ViewerTransitionPhase.Open,
                            backEnabled = viewer != null && editorSource == null,
                            onDismissDrag = { rect, velocity ->
                                closingDragRect = rect
                                closingVelocity = velocity
                                closeRequested = true
                            },
                            onDragFraction = {
                                if (viewerPhase is ViewerTransitionPhase.Open && !closeRequested) {
                                    dragBackdropAlpha = (1f - it).coerceIn(0f, 1f)
                                }
                            },
                            onPageChanged = { viewerItem = it },
                            onGlassSource = { viewerGlass.value = it },
                            isFavorite = viewerItem?.key in favoriteKeys,
                            onToggleFavorite = if (trashOpen) null else ({
                                viewerItem?.let { favoriteKeys = prefs.toggleFavorite(it.key) }
                            }),
                            onShare = { actions.share(listOf(it)) },
                            onTrash = if (trashOpen || !actions.canTrash) null else ({ actions.trash(listOf(it)) }),
                            onRestore = if (trashOpen) ({ actions.restore(listOf(it)) }) else null,
                            onDetails = { actions.details(listOf(it), favoriteKeys) },
                            onEdit = if (trashOpen) null else ({ item ->
                                editorName = item.displayName
                                editorSource = item.contentUri
                                editorOpened = true
                            }),
                        )
                    }
                }
            }

            val activePhase = viewerPhase
            if (activePhase is ViewerTransitionPhase.Opening || activePhase is ViewerTransitionPhase.Closing) {
                CompositionLocalProvider(LocalGalleryPalette provides GalleryTheme.dark) {
                    ViewerTransitionOverlay(
                        phase = activePhase,
                        initialScrimAlpha = if (activePhase is ViewerTransitionPhase.Closing) dragBackdropAlpha else 1f,
                        onFinished = {
                            when (activePhase) {
                                is ViewerTransitionPhase.Opening -> {
                                    if (!closeRequested) {
                                        viewerPhase = ViewerTransitionPhase.Open
                                    }
                                }
                                is ViewerTransitionPhase.Closing -> {
                                    viewer = null
                                    viewerItem = null
                                    viewerPhase = null
                                    closeRequested = false
                                    closingDragRect = null
                                    closingVelocity = 0f
                                    dragBackdropAlpha = 1f
                                }
                                ViewerTransitionPhase.Open -> Unit
                            }
                        },
                    )
                }
            }
        }
        if (editorOpened) {
            AnimatedContent(
                targetState = editorSource,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { fadeIn(GalleryMotion.effects()) togetherWith fadeOut(GalleryMotion.effects()) },
                label = "Photo editor",
            ) { source ->
                if (source != null) {
                    CompositionLocalProvider(LocalGalleryPalette provides GalleryTheme.dark) {
                        PhotoEditor(
                            uri = source,
                            name = editorName,
                            onClose = { editorSource = null },
                            onSaved = {
                                editorSource = null
                                onRefresh()
                                Toast.makeText(context, R.string.photo_edit_saved, Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun List<MediaItem>.withPhotoFilter(filter: PhotoFilter): List<MediaItem> = when (filter) {
    PhotoFilter.All -> this
    PhotoFilter.Photos -> filterNot { it.isVideo }
    PhotoFilter.Videos -> filter { it.isVideo }
}

private fun fullMediaPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

private fun mediaPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        fullMediaPermissions() + Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    } else {
        fullMediaPermissions()
    }

private fun mediaAccessGranted(context: Context): Boolean =
    fullMediaPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

private fun hasPartialMediaAccess(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        !mediaAccessGranted(context) &&
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        ) == PackageManager.PERMISSION_GRANTED
