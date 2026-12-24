package rs.rajofearth.galery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import rs.rajofearth.galery.R
import rs.rajofearth.galery.data.MediaAlbum
import rs.rajofearth.galery.data.MediaItem
import rs.rajofearth.galery.data.MediaLayout
import rs.rajofearth.galery.data.MediaSort
import rs.rajofearth.galery.data.MediaSortField
import rs.rajofearth.galery.ui.design.GalleryDivider
import rs.rajofearth.galery.ui.design.GalleryIconButton
import rs.rajofearth.galery.ui.design.GalleryIcons
import rs.rajofearth.galery.ui.design.GalleryLoadingIndicator
import rs.rajofearth.galery.ui.design.GalleryMenuRow
import rs.rajofearth.galery.ui.design.GalleryMotion
import rs.rajofearth.galery.ui.design.GalleryPillAction
import rs.rajofearth.galery.ui.design.GalleryPopup
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySizes
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.design.GalleryTabs
import rs.rajofearth.galery.ui.design.GalleryTextButton
import rs.rajofearth.galery.ui.design.GalleryTextField
import rs.rajofearth.galery.ui.design.galleryFocusRing
import rs.rajofearth.galery.ui.theme.GalleryIcon
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography
import rs.rajofearth.galery.ui.theme.tabular

internal enum class PhotoFilter(val label: Int) {
    All(R.string.all_media),
    Photos(R.string.photos_title),
    Videos(R.string.filter_videos),
}

internal enum class GaleryTab(val title: Int, val icon: ImageVector, val empty: Int) {
    AllMedia(R.string.all_media, GalleryIcons.PhotoLibrary, R.string.all_media_no_items),
    Albums(R.string.albums, GalleryIcons.PhotoAlbum, R.string.albums_empty),
    Explore(R.string.explore_title, GalleryIcons.Explore, R.string.explore_empty),
    Favorites(R.string.favorites, GalleryIcons.FavoriteBorder, R.string.favorites_empty),
}

@Composable
internal fun GaleryScreen(
    tab: GaleryTab,
    onTabSelected: (GaleryTab) -> Unit,
    onOpenSettings: () -> Unit,
    album: MediaAlbum?,
    onAlbumSelected: (MediaAlbum) -> Unit,
    onManageAlbum: ((MediaAlbum) -> Unit)?,
    onExitAlbum: () -> Unit,
    albums: List<MediaAlbum>,
    albumScroll: LazyGridState,
    pinnedAlbumKeys: Set<String> = emptySet(),
    favoriteCover: MediaItem?,
    favoriteCount: Int,
    trashOpen: Boolean,
    trashCount: Int?,
    onOpenTrash: (() -> Unit)?,
    onRestore: () -> Unit,
    exploreEnabled: Boolean = false,
    exploreGroupTitle: String? = null,
    onExitExploreGroup: () -> Unit = {},
    exploreContent: (@Composable (Modifier, PaddingValues) -> Unit)? = null,
    timelineItems: List<MediaItem>,
    onTimelineOpenChange: (Boolean) -> Unit = {},
    photoFilter: PhotoFilter,
    onPhotoFilter: (PhotoFilter) -> Unit,
    searchFilter: PhotoFilter,
    onSearchFilter: (PhotoFilter) -> Unit,
    onTimelineJump: (MediaItem) -> Unit,
    searching: Boolean,
    focusSearch: Boolean,
    onSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    searchResultCount: Int = 0,
    recentSearches: List<String> = emptyList(),
    onRecordSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    layout: MediaLayout,
    onToggleLayout: () -> Unit,
    sort: MediaSort,
    onSort: (MediaSort) -> Unit,
    selectionCount: Int,
    selectionBusy: Boolean,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onShare: () -> Unit,
    onMove: (() -> Unit)?,
    removeFavorites: Boolean,
    onFavoriteSelection: () -> Unit,
    onTrash: () -> Unit,
    onDetails: () -> Unit,
    hasMedia: Boolean,
    backdrop: GlassBackdrop,
    loadFailed: Boolean,
    onRetry: () -> Unit,
    hasItems: Boolean,
    mediaTiles: @Composable (Modifier, PaddingValues) -> Unit,
) {
    var timelineOpen by rememberSaveable(tab) { mutableStateOf(false) }
    LaunchedEffect(timelineOpen) { onTimelineOpenChange(timelineOpen) }
    DisposableEffect(Unit) { onDispose { onTimelineOpenChange(false) } }
    BackHandler(enabled = timelineOpen) { timelineOpen = false }

    val showAlbums = tab == GaleryTab.Albums && album == null && !trashOpen && !searching
    val showExploreRoot = tab == GaleryTab.Explore && exploreGroupTitle == null && !searching
    val colors = GalleryTheme.colors
    val background = colors.background
    val calendarTransition = updateTransition(timelineOpen, label = "Calendar navigation")
    val title = when {
        exploreGroupTitle != null -> exploreGroupTitle
        trashOpen -> stringResource(R.string.trash_album)
        album != null -> album.displayName()
        tab == GaleryTab.AllMedia -> stringResource(R.string.photos_title)
        else -> stringResource(tab.title)
    }

    CompositionLocalProvider(LocalGalleryGlass provides backdrop) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 720.dp
            Row(Modifier.fillMaxSize()) {
                if (wide) {
                    GalleryRail(tab, exploreEnabled, onTabSelected)
                }
                GalleryScaffold(
                    modifier = Modifier.weight(1f),
                    topBar = {
                        when {
                            selectionCount > 0 -> SelectionBar(selectionCount, onClearSelection, onSelectAll)
                            searching -> SearchBar(
                                query = query,
                                onQueryChange = onQueryChange,
                                resultCount = searchResultCount,
                                recentSearches = recentSearches,
                                onRecordSearch = onRecordSearch,
                                onClearRecentSearches = onClearRecentSearches,
                                filter = searchFilter,
                                onFilter = onSearchFilter,
                                onClose = onCloseSearch,
                                focusOnEntry = focusSearch,
                            )
                            else -> Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(background, background.copy(alpha = 0.62f), Color.Transparent),
                                        ),
                                    )
                                    .statusBarsPadding()
                                    .padding(horizontal = GallerySpacing.md, vertical = GallerySpacing.xs),
                                horizontalArrangement = Arrangement.spacedBy(GallerySpacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (album != null || trashOpen || tab == GaleryTab.Favorites || exploreGroupTitle != null) {
                                    TopBarTool(GalleryIcons.ArrowBack, R.string.go_back) {
                                        when {
                                            exploreGroupTitle != null -> onExitExploreGroup()
                                            tab == GaleryTab.Favorites -> onTabSelected(GaleryTab.Albums)
                                            else -> onExitAlbum()
                                        }
                                    }
                                }
                                GalleryText(
                                    text = title,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = GallerySpacing.xs)
                                        .semantics { heading() },
                                    style = GalleryTypography.headlineMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (tab != GaleryTab.Favorites && !timelineOpen && !showExploreRoot) {
                                    TopBarTool(GalleryIcons.Search, R.string.search, onClick = onSearch)
                                }
                                if (showAlbums || showExploreRoot) {
                                    TopBarTool(GalleryIcons.Settings, R.string.settings, onClick = onOpenSettings)
                                }
                                if (!showAlbums && !showExploreRoot && !timelineOpen) {
                                    LayoutTool(layout, onToggleLayout)
                                    SortMenu(sort, onSort)
                                }
                            }
                        }
                    },
                    bottomBar = {
                        if (selectionCount > 0) {
                            SelectionDock(
                                busy = selectionBusy,
                                onShare = onShare,
                                removeFavorites = removeFavorites,
                                onFavorite = onFavoriteSelection,
                                onTrash = onTrash,
                                onDetails = onDetails,
                                onRestore = if (trashOpen) onRestore else null,
                                onMove = onMove,
                            )
                        } else if (!wide && !searching) {
                            calendarTransition.AnimatedVisibility(
                                visible = { !it },
                                enter = fadeIn(GalleryMotion.effects()),
                                exit = fadeOut(GalleryMotion.effects()),
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.verticalGradient(listOf(Color.Transparent, background.copy(alpha = 0.75f))),
                                        )
                                        .navigationBarsPadding()
                                        .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
                                    horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (tab == GaleryTab.AllMedia) {
                                        GalleryIconButton(
                                            icon = GalleryIcons.DateRange,
                                            label = stringResource(R.string.timeline_browse),
                                            onClick = { timelineOpen = true },
                                            size = GallerySizes.dock,
                                            glass = true,
                                        )
                                    }
                                    LibraryDock(tab, exploreEnabled, onTabSelected)
                                    if (tab == GaleryTab.AllMedia) {
                                        PhotoFilterMenu(photoFilter, onPhotoFilter)
                                    }
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    calendarTransition.AnimatedContent(
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val enter = fadeIn(GalleryMotion.effects()) +
                                slideInVertically(GalleryMotion.spatial()) { it / 40 }
                            enter togetherWith fadeOut(GalleryMotion.effects())
                        },
                    ) { showTimeline ->
                        val capture = backdrop.enabled && !calendarTransition.isRunning && showTimeline == timelineOpen
                        val gallery = Modifier
                            .fillMaxSize()
                            .then(if (capture) Modifier.glassBackdropSource(backdrop) else Modifier)
                            .then(
                                if (album != null || trashOpen || searching || tab == GaleryTab.Favorites || exploreGroupTitle != null) {
                                    Modifier.galleryEntrance(listOf(album?.key, trashOpen, searching, exploreGroupTitle))
                                } else {
                                    Modifier
                                },
                            )
                        val body = gallery.padding(innerPadding)
                        when {
                            showTimeline -> TimelineBrowser(
                                items = timelineItems,
                                contentPadding = innerPadding,
                                onJumpToDay = {
                                    timelineOpen = false
                                    onTimelineJump(it)
                                },
                                onClose = { timelineOpen = false },
                            )
                            loadFailed && !hasMedia -> Box(body, contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(GallerySpacing.md),
                                ) {
                                    GalleryText(stringResource(R.string.media_load_error))
                                    GalleryPillAction(
                                        label = stringResource(R.string.media_access_retry),
                                        primary = true,
                                        onClick = onRetry,
                                    )
                                }
                            }
                            !hasMedia -> Box(body, contentAlignment = Alignment.Center) { GalleryLoadingIndicator() }
                            showExploreRoot && exploreContent != null -> exploreContent(gallery, innerPadding)
                            showAlbums -> AlbumGrid(
                                albums = albums,
                                pinnedAlbumKeys = pinnedAlbumKeys,
                                favoriteCover = favoriteCover,
                                favoriteCount = favoriteCount,
                                trashCount = trashCount,
                                onOpen = onAlbumSelected,
                                onManage = onManageAlbum,
                                onOpenTrash = onOpenTrash,
                                modifier = gallery,
                                contentPadding = innerPadding,
                                wide = wide,
                                state = albumScroll,
                                onOpenFavorites = { onTabSelected(GaleryTab.Favorites) },
                            )
                            !showAlbums && hasItems -> mediaTiles(gallery, innerPadding)
                            else -> {
                                val emptyIcon = when {
                                    query.isNotBlank() -> GalleryIcons.Search
                                    trashOpen -> GalleryIcons.DeleteOutline
                                    else -> tab.icon
                                }
                                val emptyLabel = when {
                                    query.isNotBlank() -> R.string.no_search_results
                                    trashOpen -> R.string.trash_empty
                                    tab == GaleryTab.AllMedia && photoFilter == PhotoFilter.Photos -> R.string.photos_empty
                                    tab == GaleryTab.AllMedia && photoFilter == PhotoFilter.Videos -> R.string.videos_empty
                                    else -> tab.empty
                                }
                                EmptyLibrary(emptyIcon, emptyLabel, body)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumGrid(
    albums: List<MediaAlbum>,
    pinnedAlbumKeys: Set<String>,
    favoriteCover: MediaItem?,
    favoriteCount: Int,
    trashCount: Int?,
    onOpen: (MediaAlbum) -> Unit,
    onManage: ((MediaAlbum) -> Unit)?,
    onOpenTrash: (() -> Unit)?,
    modifier: Modifier,
    contentPadding: PaddingValues,
    wide: Boolean,
    state: LazyGridState,
    onOpenFavorites: () -> Unit,
) {
    val (shortcuts, folders) = remember(albums, pinnedAlbumKeys) {
        val pinned = albums.filter { it.key in pinnedAlbumKeys }
        val defaults = albums.filter {
            it.key !in pinnedAlbumKeys && (it.name.equals("Camera", true) || it.name.equals("Screenshots", true))
        }
        val quick = (pinned + defaults).distinctBy { it.key }
        val quickKeys = quick.mapTo(HashSet(quick.size)) { it.key }
        quick to albums.filter { it.key !in quickKeys }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (wide) 6 else 3),
        state = state,
        contentPadding = contentPadding,
        modifier = modifier.padding(horizontal = GallerySpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        verticalArrangement = Arrangement.spacedBy(GallerySpacing.md),
    ) {
        if (shortcuts.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                AlbumSectionTitle(R.string.album_shortcuts)
            }
            items(shortcuts, key = { it.key }) { album ->
                AlbumCover(album, pinned = album.key in pinnedAlbumKeys, onOpen = onOpen, onManage = onManage)
            }
        }
        if (folders.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                AlbumSectionTitle(R.string.album_folders)
            }
            items(folders, key = { it.key }) { album ->
                AlbumCover(album, pinned = false, onOpen = onOpen, onManage = onManage)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            AlbumSectionTitle(R.string.album_collections)
        }
        item(key = "favorites") {
            AlbumCover(
                name = stringResource(R.string.favorites),
                cover = favoriteCover,
                count = favoriteCount,
                fallback = GalleryIcons.FavoriteBorder,
                onOpen = onOpenFavorites,
            )
        }
        if (onOpenTrash != null) {
            item(key = "trash") {
                AlbumCover(
                    name = stringResource(R.string.trash_album),
                    cover = null,
                    count = trashCount,
                    fallback = GalleryIcons.DeleteOutline,
                    onOpen = onOpenTrash,
                )
            }
        }
    }
}

@Composable
private fun GalleryRail(
    tab: GaleryTab,
    exploreEnabled: Boolean,
    onTabSelected: (GaleryTab) -> Unit,
) {
    val colors = GalleryTheme.colors
    val destinations = remember(exploreEnabled) {
        if (exploreEnabled) {
            listOf(GaleryTab.AllMedia, GaleryTab.Albums, GaleryTab.Explore)
        } else {
            listOf(GaleryTab.AllMedia, GaleryTab.Albums)
        }
    }
    Column(
        Modifier
            .width(GallerySizes.railWidth)
            .background(colors.surfaceContainer)
            .safeDrawingPadding()
            .selectableGroup()
            .padding(GallerySpacing.sm),
        verticalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        destinations.forEach { destination ->
            val selected = tab == destination || (destination == GaleryTab.Albums && tab == GaleryTab.Favorites)
            val interaction = remember { MutableInteractionSource() }
            val contentColor = if (selected) colors.onSurface else colors.onSurfaceVariant
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(GalleryShapes.cover)
                    .background(if (selected) colors.surfaceContainerHighest else Color.Transparent)
                    .galleryFocusRing(interaction, GalleryShapes.cover)
                    .selectable(
                        selected = selected,
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Tab,
                    ) { onTabSelected(destination) }
                    .padding(vertical = GallerySpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(GallerySpacing.xs),
            ) {
                GalleryIcon(destination.icon, contentDescription = null, tint = contentColor)
                GalleryText(
                    text = stringResource(if (destination == GaleryTab.AllMedia) R.string.photos_title else destination.title),
                    color = contentColor,
                    style = GalleryTypography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AlbumSectionTitle(label: Int) {
    GalleryText(
        text = stringResource(label),
        style = GalleryTypography.titleMedium,
        modifier = Modifier
            .padding(horizontal = GallerySpacing.sm, vertical = GallerySpacing.xs)
            .semantics { heading() },
    )
}

@Composable
private fun AlbumCover(
    album: MediaAlbum,
    pinned: Boolean,
    onOpen: (MediaAlbum) -> Unit,
    onManage: ((MediaAlbum) -> Unit)?,
) {
    AlbumCover(
        name = album.displayName(),
        cover = album.items.firstOrNull(),
        count = album.items.size,
        pinned = pinned,
        onLongClick = onManage?.let { { it(album) } },
        onOpen = { onOpen(album) },
    )
}

@Composable
private fun AlbumCover(
    name: String,
    cover: MediaItem?,
    count: Int?,
    fallback: ImageVector = GalleryIcons.PhotoAlbum,
    pinned: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onOpen: () -> Unit,
) {
    val colors = GalleryTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(GalleryShapes.cover)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.album_actions),
                onLongClick = onLongClick,
                onClick = onOpen,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(GalleryShapes.cover)
                .background(colors.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                AsyncImage(
                    rememberMediaImageModel(cover, thumbnail = true),
                    onSuccess = galleryImageReady(),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                GalleryIcon(fallback, null, Modifier.size(32.dp), tint = colors.onSurfaceVariant)
            }
            if (pinned) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(GallerySpacing.xs)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.mediaScrim),
                    contentAlignment = Alignment.Center,
                ) {
                    GalleryIcon(
                        imageVector = GalleryIcons.Pin,
                        contentDescription = null,
                        size = 13.dp,
                        tint = colors.onMedia,
                    )
                }
            }
        }
        Column(
            Modifier.padding(vertical = GallerySpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GalleryText(
                text = name,
                style = GalleryTypography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null) {
                GalleryText(
                    text = pluralStringResource(R.plurals.album_item_count, count, count),
                    style = GalleryTypography.bodySmall.tabular(),
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MediaAlbum.displayName(): String =
    name.ifBlank { stringResource(R.string.device_storage) }

@Composable
private fun EmptyLibrary(icon: ImageVector, label: Int, modifier: Modifier) {
    Column(
        modifier = modifier.padding(GallerySpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GallerySpacing.md, Alignment.CenterVertically),
    ) {
        GalleryIcon(
            imageVector = icon,
            contentDescription = null,
            size = 40.dp,
            tint = GalleryTheme.colors.onSurfaceVariant,
        )
        GalleryText(stringResource(label), style = GalleryTypography.bodyLarge)
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    resultCount: Int,
    recentSearches: List<String>,
    onRecordSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    filter: PhotoFilter,
    onFilter: (PhotoFilter) -> Unit,
    onClose: () -> Unit,
    focusOnEntry: Boolean,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = GalleryTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
        verticalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GalleryTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f),
                placeholder = stringResource(R.string.search_photos_hint),
                leadingIcon = GalleryIcons.Search,
                imeAction = ImeAction.Search,
                onAction = {
                    if (query.isNotBlank()) onRecordSearch(query)
                    keyboard?.hide()
                },
                focusRequester = focus,
                clearLabel = stringResource(R.string.clear_search),
            )
            GalleryIconButton(
                icon = GalleryIcons.Close,
                label = stringResource(android.R.string.cancel),
                onClick = {
                    keyboard?.hide()
                    onClose()
                },
                size = GallerySizes.touchTarget,
                glass = true,
            )
        }
        GalleryTabs(
            labels = PhotoFilter.entries.map { stringResource(it.label) },
            selectedIndex = filter.ordinal,
            onSelect = { onFilter(PhotoFilter.entries[it]) },
            horizontalPadding = GallerySpacing.xs,
            modifier = Modifier.fillMaxWidth(),
        )
        if (query.isNotBlank()) {
            GalleryText(
                text = pluralStringResource(R.plurals.search_result_count, resultCount, resultCount),
                modifier = Modifier.padding(horizontal = GallerySpacing.xs),
                color = colors.onSurfaceVariant,
                style = GalleryTypography.bodySmall.tabular(),
            )
        } else if (recentSearches.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(GallerySpacing.xs)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = GallerySpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GalleryText(
                        text = stringResource(R.string.search_recent),
                        color = colors.onSurfaceVariant,
                        style = GalleryTypography.labelLarge,
                    )
                    GalleryTextButton(
                        label = stringResource(R.string.search_clear_recent),
                        onClick = onClearRecentSearches,
                        color = colors.onSurfaceVariant,
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(recentSearches, key = { it }) { term ->
                        val interaction = remember { MutableInteractionSource() }
                        Box(
                            Modifier
                                .heightIn(min = GallerySizes.touchTarget)
                                .galleryPill(GalleryShapes.pill)
                                .galleryFocusRing(interaction, GalleryShapes.pill)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) {
                                    onQueryChange(term)
                                    onRecordSearch(term)
                                    keyboard?.hide()
                                }
                                .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
                            contentAlignment = Alignment.Center,
                        ) {
                            GalleryText(
                                text = term,
                                style = GalleryTypography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(focus) {
        if (focusOnEntry) focus.requestFocus()
    }
}

@Composable
private fun SortMenu(sort: MediaSort, onSort: (MediaSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TopBarTool(GalleryIcons.Sort, R.string.sort_media) { expanded = true }
        GalleryPopup(expanded, onClose = { expanded = false }, preferBelow = true) {
            MediaSortField.entries.forEach { field ->
                val label = when (field) {
                    MediaSortField.Date -> R.string.sort_date
                    MediaSortField.Name -> R.string.sort_name
                    MediaSortField.Size -> R.string.sort_size
                }
                GalleryMenuRow(stringResource(label), selected = sort.field == field) {
                    onSort(sort.copy(field = field))
                    expanded = false
                }
            }
            GalleryDivider()
            listOf(true, false).forEach { descending ->
                GalleryMenuRow(
                    stringResource(if (descending) R.string.sort_descending else R.string.sort_ascending),
                    selected = sort.descending == descending,
                ) {
                    onSort(sort.copy(descending = descending))
                    expanded = false
                }
            }
        }
    }
}

@Composable
private fun SelectionBar(count: Int, onClear: () -> Unit, onSelectAll: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm)
            .galleryPill()
            .padding(horizontal = GallerySpacing.xs, vertical = GallerySpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolIcon(GalleryIcons.Close, R.string.clear_selection, onClear)
        GalleryText(
            text = pluralStringResource(R.plurals.selection_count, count, count),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = GalleryTypography.titleLarge.tabular(),
        )
        ToolIcon(GalleryIcons.SelectAll, R.string.select_all, onSelectAll)
    }
}

@Composable
private fun SelectionDock(
    busy: Boolean,
    onShare: () -> Unit,
    removeFavorites: Boolean,
    onFavorite: () -> Unit,
    onTrash: () -> Unit,
    onDetails: () -> Unit,
    onRestore: (() -> Unit)?,
    onMove: (() -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(GallerySpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.galleryPill().padding(horizontal = GallerySpacing.sm)) {
            if (onRestore != null) {
                ToolIcon(GalleryIcons.Restore, R.string.restore_media, onRestore)
            } else {
                ToolIcon(GalleryIcons.Share, R.string.share_selection, onShare)
                if (!busy && onMove != null) ToolIcon(GalleryIcons.AlbumMove, R.string.album_move, onMove)
                ToolIcon(
                    if (removeFavorites) GalleryIcons.Favorite else GalleryIcons.FavoriteBorder,
                    if (removeFavorites) R.string.viewer_remove_favorite else R.string.viewer_add_favorite,
                    onFavorite,
                )
            }
            ToolIcon(GalleryIcons.Info, R.string.selection_details, onDetails)
        }
        if (onRestore == null) {
            Box {
                GalleryIconButton(
                    icon = GalleryIcons.MoreVert,
                    label = stringResource(R.string.more_actions),
                    onClick = { menu = true },
                    visualSize = GallerySizes.visualButton,
                    glass = true,
                )
                GalleryPopup(menu, onClose = { menu = false }) {
                    GalleryMenuRow(
                        label = stringResource(R.string.trash_selection),
                        icon = GalleryIcons.DeleteOutline,
                        enabled = !busy,
                        destructive = true,
                    ) {
                        menu = false
                        onTrash()
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolIcon(icon: ImageVector, label: Int, onClick: () -> Unit) {
    GalleryIconButton(icon, stringResource(label), onClick)
}

@Composable
private fun TopBarTool(icon: ImageVector, label: Int, onClick: () -> Unit) {
    GalleryIconButton(
        icon = icon,
        label = stringResource(label),
        onClick = onClick,
        visualSize = GallerySizes.visualButton,
        glass = true,
    )
}

@Composable
private fun LibraryDock(
    tab: GaleryTab,
    exploreEnabled: Boolean,
    onTabSelected: (GaleryTab) -> Unit,
) {
    val labels = if (exploreEnabled) {
        listOf(
            stringResource(R.string.photos_title),
            stringResource(GaleryTab.Albums.title),
            stringResource(GaleryTab.Explore.title),
        )
    } else {
        listOf(
            stringResource(R.string.photos_title),
            stringResource(GaleryTab.Albums.title),
        )
    }
    val selectedIndex = when (tab) {
        GaleryTab.AllMedia -> 0
        GaleryTab.Albums, GaleryTab.Favorites -> 1
        GaleryTab.Explore -> if (exploreEnabled) 2 else 0
    }
    GalleryTabs(
        labels = labels,
        selectedIndex = selectedIndex,
        onSelect = { index ->
            val destination = when (index) {
                0 -> GaleryTab.AllMedia
                1 -> GaleryTab.Albums
                else -> GaleryTab.Explore
            }
            onTabSelected(destination)
        },
        horizontalPadding = if (exploreEnabled) GallerySpacing.sm else GallerySpacing.lg,
        shape = CircleShape,
    )
}

@Composable
private fun LayoutTool(layout: MediaLayout, onClick: () -> Unit) {
    if (layout == MediaLayout.Mosaic) {
        TopBarTool(GalleryIcons.GridView, R.string.show_grid, onClick = onClick)
    } else {
        TopBarTool(GalleryIcons.ViewMosaic, R.string.show_mosaic, onClick = onClick)
    }
}

@Composable
private fun PhotoFilterMenu(selected: PhotoFilter, onSelect: (PhotoFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        val filterLabel = stringResource(selected.label)
        val colors = GalleryTheme.colors
        GalleryIconButton(
            icon = GalleryIcons.FilterList,
            label = stringResource(R.string.filter_media),
            onClick = { open = true },
            modifier = Modifier.semantics { stateDescription = filterLabel },
            size = GallerySizes.dock,
            glass = true,
            tint = if (selected == PhotoFilter.All) colors.onSurface else colors.primary,
        )
        GalleryPopup(open, onClose = { open = false }) {
            PhotoFilter.entries.forEach { filter ->
                GalleryMenuRow(
                    label = stringResource(filter.label),
                    selected = selected == filter,
                ) {
                    onSelect(filter)
                    open = false
                }
            }
        }
    }
}
