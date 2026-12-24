package rs.rajofearth.galery.explore

import android.os.Build
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import kotlinx.coroutines.delay
import rs.rajofearth.galery.R
import rs.rajofearth.galery.data.MediaItem
import rs.rajofearth.galery.ui.design.GalleryActionStyle
import rs.rajofearth.galery.ui.design.GalleryBadge
import rs.rajofearth.galery.ui.design.GalleryCard
import rs.rajofearth.galery.ui.design.GalleryConfirmSheet
import rs.rajofearth.galery.ui.design.GalleryDivider
import rs.rajofearth.galery.ui.design.GalleryIcons
import rs.rajofearth.galery.ui.design.GalleryListRow
import rs.rajofearth.galery.ui.design.GalleryLoadingIndicator
import rs.rajofearth.galery.ui.design.GalleryPillAction
import rs.rajofearth.galery.ui.design.GalleryProgressBar
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySizes
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.design.GallerySwitch
import rs.rajofearth.galery.ui.design.GalleryTextButton
import rs.rajofearth.galery.ui.design.GalleryTextField
import rs.rajofearth.galery.ui.galleryImageReady
import rs.rajofearth.galery.ui.rememberMediaImageModel
import rs.rajofearth.galery.ui.theme.GalleryIcon
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography
import rs.rajofearth.galery.ui.theme.tabular

@Composable
fun ExploreSettingsContent(
    controller: ExploreController,
    mediaCount: Int,
    onRequestLocationPermission: () -> Unit,
    onOpenExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by controller.uiState.collectAsState()
    var confirmCleanup by remember { mutableStateOf(false) }

    LaunchedEffect(controller) {
        controller.refreshLocationPermission()
        controller.refreshStorage()
    }

    val downloadEstimate = remember(context, controller) {
        Formatter.formatShortFileSize(context, controller.estimateDownloadBytes())
    }
    val indexEstimate = remember(context, controller, mediaCount) {
        Formatter.formatShortFileSize(context, controller.estimateIndexBytes(mediaCount))
    }
    val usedStorageLabel = remember(context, state.storageBytes) {
        if (state.storageBytes > 0L) Formatter.formatShortFileSize(context, state.storageBytes) else null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(GallerySpacing.lg),
    ) {
        GalleryCard(Modifier.fillMaxWidth()) {
            val isSettingUp = state.setupPhase is ExploreSetupPhase.Downloading ||
                state.setupPhase is ExploreSetupPhase.Verifying
            GalleryListRow(
                title = stringResource(if (state.enabled) R.string.explore_disable else R.string.explore_enable),
                subtitle = stringResource(R.string.explore_settings_summary),
                leadingIcon = GalleryIcons.Explore,
                leadingTint = GalleryTheme.colors.primary,
                trailing = {
                    GallerySwitch(
                        checked = state.enabled || isSettingUp,
                        enabled = !isSettingUp,
                        onCheckedChange = { checked ->
                            if (checked) controller.enableAndSetup() else controller.disable()
                        },
                    )
                },
            )
            GalleryDivider(horizontalInset = GallerySpacing.lg)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(GallerySpacing.lg),
                verticalArrangement = Arrangement.spacedBy(GallerySpacing.md),
            ) {
                GalleryText(
                    text = stringResource(R.string.explore_storage_estimate, downloadEstimate, indexEstimate),
                    color = GalleryTheme.colors.onSurfaceVariant,
                    style = GalleryTypography.bodyMedium.tabular(),
                )
                if (usedStorageLabel != null) {
                    GalleryText(
                        text = usedStorageLabel,
                        color = GalleryTheme.colors.onSurfaceVariant,
                        style = GalleryTypography.bodySmall.tabular(),
                    )
                }

                when (val phase = state.setupPhase) {
                    ExploreSetupPhase.Off -> {
                        GalleryPillAction(
                            label = stringResource(R.string.explore_setup_start),
                            style = GalleryActionStyle.Primary,
                            onClick = { controller.enableAndSetup() },
                        )
                    }
                    is ExploreSetupPhase.Downloading -> {
                        val progress = if (phase.total > 0L) {
                            (phase.bytes.toFloat() / phase.total.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GalleryText(
                                text = stringResource(R.string.explore_setup_downloading),
                                style = GalleryTypography.titleSmall,
                            )
                            GalleryText(
                                text = "${Formatter.formatShortFileSize(context, phase.bytes)} / ${Formatter.formatShortFileSize(context, phase.total)}",
                                color = GalleryTheme.colors.onSurfaceVariant,
                                style = GalleryTypography.bodySmall.tabular(),
                            )
                        }
                        GalleryProgressBar(progress = progress)
                        GalleryTextButton(
                            label = stringResource(R.string.explore_setup_cancel),
                            onClick = controller::cancelSetup,
                        )
                    }
                    ExploreSetupPhase.Verifying -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GalleryLoadingIndicator(Modifier.size(GallerySizes.icon))
                            GalleryText(
                                text = stringResource(R.string.explore_setup_verifying),
                                style = GalleryTypography.titleSmall,
                            )
                        }
                    }
                    is ExploreSetupPhase.Failed -> {
                        GalleryText(
                            text = stringResource(R.string.explore_setup_failed),
                            color = GalleryTheme.colors.error,
                            style = GalleryTypography.titleSmall,
                        )
                        GalleryPillAction(
                            label = stringResource(R.string.explore_setup_retry),
                            style = GalleryActionStyle.Primary,
                            onClick = { controller.enableAndSetup() },
                        )
                    }
                    ExploreSetupPhase.Active -> {
                        val total = maxOf(state.totalCount, mediaCount, state.indexedCount)
                        if (state.indexing) {
                            GalleryText(
                                text = stringResource(R.string.explore_indexing, state.indexedCount, total),
                                style = GalleryTypography.titleSmall.tabular(),
                            )
                            val fraction = if (total > 0) state.indexedCount.toFloat() / total.toFloat() else 0f
                            GalleryProgressBar(progress = fraction)
                        } else {
                            GalleryText(
                                text = stringResource(R.string.explore_indexed_summary, state.indexedCount, total),
                                color = GalleryTheme.colors.onSurfaceVariant,
                                style = GalleryTypography.bodyMedium.tabular(),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
                        ) {
                            GalleryPillAction(
                                label = stringResource(R.string.explore_title),
                                style = GalleryActionStyle.Primary,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenExplore,
                            )
                            GalleryPillAction(
                                label = stringResource(R.string.explore_reindex),
                                modifier = Modifier.weight(1f),
                                enabled = !state.indexing,
                                onClick = controller::rescanNow,
                            )
                        }
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !state.hasLocationPermission) {
            GalleryCard(Modifier.fillMaxWidth()) {
                GalleryListRow(
                    title = stringResource(R.string.explore_places),
                    subtitle = stringResource(R.string.explore_location_permission),
                    leadingIcon = GalleryIcons.Place,
                    leadingTint = GalleryTheme.colors.primary,
                    showChevron = true,
                    onClick = onRequestLocationPermission,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(GallerySpacing.sm)) {
            GalleryText(
                text = stringResource(R.string.explore_examples_title),
                modifier = Modifier
                    .padding(horizontal = GallerySpacing.sm)
                    .semantics { heading() },
                style = GalleryTypography.titleMedium,
            )
            GalleryCard(Modifier.fillMaxWidth()) {
                ExploreFeatureRow(
                    icon = GalleryIcons.Face,
                    title = stringResource(R.string.explore_people),
                    subtitle = stringResource(R.string.explore_people_example),
                )
                GalleryDivider(horizontalInset = GallerySpacing.lg)
                ExploreFeatureRow(
                    icon = GalleryIcons.Place,
                    title = stringResource(R.string.explore_places),
                    subtitle = stringResource(R.string.explore_places_example),
                )
                GalleryDivider(horizontalInset = GallerySpacing.lg)
                ExploreFeatureRow(
                    icon = GalleryIcons.Category,
                    title = stringResource(R.string.explore_categories),
                    subtitle = stringResource(R.string.explore_categories_example),
                )
                GalleryDivider(horizontalInset = GallerySpacing.lg)
                ExploreFeatureRow(
                    icon = GalleryIcons.TextSearch,
                    title = stringResource(R.string.explore_text),
                    subtitle = stringResource(R.string.explore_text_example),
                )
            }
        }

        GalleryCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(GallerySpacing.lg),
                verticalArrangement = Arrangement.spacedBy(GallerySpacing.xs),
            ) {
                GalleryText(
                    text = stringResource(R.string.explore_privacy_title),
                    modifier = Modifier.semantics { heading() },
                    style = GalleryTypography.titleMedium,
                )
                GalleryText(
                    text = stringResource(R.string.explore_privacy_body),
                    color = GalleryTheme.colors.onSurfaceVariant,
                    style = GalleryTypography.bodyMedium,
                )
            }
        }

        if (state.enabled || state.storageBytes > 0L || state.indexedCount > 0) {
            GalleryCard(Modifier.fillMaxWidth()) {
                GalleryListRow(
                    title = stringResource(R.string.explore_cleanup),
                    subtitle = usedStorageLabel,
                    leadingIcon = GalleryIcons.DeleteSweep,
                    destructive = true,
                    onClick = { confirmCleanup = true },
                )
            }
        }
    }

    if (confirmCleanup) {
        GalleryConfirmSheet(
            title = stringResource(R.string.explore_cleanup_confirm),
            body = stringResource(R.string.explore_cleanup_body),
            confirmLabel = stringResource(R.string.explore_cleanup),
            cancelLabel = stringResource(R.string.explore_setup_cancel),
            destructive = true,
            onConfirm = {
                confirmCleanup = false
                controller.cleanupAll()
                Toast.makeText(context, R.string.explore_cleanup_done, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { confirmCleanup = false },
        )
    }
}

@Composable
private fun ExploreFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    GalleryListRow(
        title = title,
        subtitle = subtitle,
        leadingIcon = icon,
        leadingTint = GalleryTheme.colors.primary,
    )
}

@Composable
fun ExploreTabContent(
    controller: ExploreController,
    items: List<MediaItem>,
    contentPadding: PaddingValues,
    onOpenGroup: (String, List<MediaItem>) -> Unit,
    onOpenItem: (MediaItem, MemoryCache.Key?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by controller.uiState.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    val itemsByKey = remember(items) { items.associateBy { it.key } }

    LaunchedEffect(query, items, state.indexedCount) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            searchResults = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(120L)
        searchResults = controller.searchOffline(trimmed, items)
        searching = false
    }

    val peopleResolved = remember(state.peopleClusters, itemsByKey) {
        state.peopleClusters.mapNotNull { group ->
            val groupItems = group.mediaKeys.mapNotNull { itemsByKey[it] }
            if (groupItems.isEmpty()) null else group.clusterId to groupItems
        }
    }
    val placesResolved = remember(state.placeGroups, itemsByKey) {
        state.placeGroups.mapNotNull { group ->
            val groupItems = group.mediaKeys.mapNotNull { itemsByKey[it] }
            if (groupItems.isEmpty()) null else group to groupItems
        }
    }
    val categoriesResolved = remember(state.categoryGroups, itemsByKey) {
        state.categoryGroups.mapNotNull { group ->
            val groupItems = group.mediaKeys.mapNotNull { itemsByKey[it] }
            if (groupItems.isEmpty()) null else group.category to groupItems
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(GallerySpacing.lg),
    ) {
        item(key = "explore-search") {
            GalleryTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GallerySpacing.lg),
                placeholder = stringResource(R.string.explore_search_hint),
                leadingIcon = GalleryIcons.Search,
                imeAction = ImeAction.Search,
                clearLabel = stringResource(R.string.clear_search),
            )
        }

        if (state.indexing) {
            item(key = "explore-indexing-strip") {
                val total = maxOf(state.totalCount, items.size, state.indexedCount)
                val fraction = if (total > 0) state.indexedCount.toFloat() / total.toFloat() else 0f
                GalleryCard(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GallerySpacing.lg),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.md),
                        verticalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
                    ) {
                        GalleryText(
                            text = stringResource(R.string.explore_indexing, state.indexedCount, total),
                            style = GalleryTypography.titleSmall.tabular(),
                        )
                        GalleryProgressBar(progress = fraction)
                    }
                }
            }
        }

        if (query.isNotBlank()) {
            item(key = "explore-search-count") {
                GalleryText(
                    text = if (searchResults.isEmpty() && !searching) {
                        stringResource(R.string.no_search_results)
                    } else {
                        pluralStringResource(R.plurals.search_result_count, searchResults.size, searchResults.size)
                    },
                    modifier = Modifier.padding(horizontal = GallerySpacing.lg),
                    color = GalleryTheme.colors.onSurfaceVariant,
                    style = GalleryTypography.bodyMedium.tabular(),
                )
            }
            val rows = searchResults.chunked(3)
            items(
                items = rows,
                key = { row -> "search-row-${row.first().key}" },
            ) { rowItems ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GallerySpacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(GallerySpacing.tileGap),
                ) {
                    for (item in rowItems) {
                        ExploreSearchTile(
                            item = item,
                            onOpenItem = onOpenItem,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                        )
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            val hasAnyContent = peopleResolved.isNotEmpty() ||
                placesResolved.isNotEmpty() ||
                categoriesResolved.isNotEmpty()

            if (!hasAnyContent && !state.indexing) {
                item(key = "explore-empty") {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = GallerySpacing.xxl, horizontal = GallerySpacing.lg),
                        contentAlignment = Alignment.Center,
                    ) {
                        GalleryText(
                            text = stringResource(R.string.explore_empty),
                            color = GalleryTheme.colors.onSurfaceVariant,
                            style = GalleryTypography.bodyLarge,
                        )
                    }
                }
            }

            if (peopleResolved.isNotEmpty()) {
                item(key = "explore-people-header") {
                    ExploreSectionHeader(stringResource(R.string.explore_people))
                }
                item(key = "explore-people-carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = GallerySpacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
                    ) {
                        items(
                            items = peopleResolved,
                            key = { (clusterId, _) -> "person-$clusterId" },
                        ) { (clusterId, groupItems) ->
                            val label = stringResource(R.string.explore_person_group, clusterId)
                            PersonClusterAvatar(
                                cover = groupItems.first(),
                                label = label,
                                count = groupItems.size,
                                onClick = { onOpenGroup(label, groupItems) },
                            )
                        }
                    }
                }
            }

            if (placesResolved.isNotEmpty()) {
                item(key = "explore-places-header") {
                    ExploreSectionHeader(stringResource(R.string.explore_places))
                }
                item(key = "explore-places-carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = GallerySpacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
                    ) {
                        items(
                            items = placesResolved,
                            key = { (group, _) -> "place-${group.cellKey}" },
                        ) { (group, groupItems) ->
                            PlaceGroupCard(
                                cover = groupItems.first(),
                                label = group.label,
                                count = groupItems.size,
                                onClick = { onOpenGroup(group.label, groupItems) },
                            )
                        }
                    }
                }
            }

            if (categoriesResolved.isNotEmpty()) {
                item(key = "explore-categories-header") {
                    ExploreSectionHeader(stringResource(R.string.explore_all_categories))
                }
                val categoryRows = categoriesResolved.chunked(2)
                items(
                    items = categoryRows,
                    key = { row -> "cat-row-${row.first().first.id}" },
                ) { row ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = GallerySpacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
                    ) {
                        for ((category, groupItems) in row) {
                            CategoryGroupCard(
                                category = category,
                                cover = groupItems.first(),
                                count = groupItems.size,
                                onClick = { onOpenGroup(category.label, groupItems) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreSectionHeader(title: String) {
    GalleryText(
        text = title,
        modifier = Modifier
            .padding(horizontal = GallerySpacing.lg)
            .semantics { heading() },
        style = GalleryTypography.titleMedium,
    )
}

@Composable
private fun PersonClusterAvatar(
    cover: MediaItem,
    label: String,
    count: Int,
    onClick: () -> Unit,
) {
    val onImageReady = galleryImageReady()
    Column(
        modifier = Modifier
            .width(84.dp)
            .clip(GalleryShapes.cover)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = GallerySpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GallerySpacing.xs),
    ) {
        AsyncImage(
            model = rememberMediaImageModel(cover, thumbnail = true),
            contentDescription = label,
            contentScale = ContentScale.Crop,
            onSuccess = { onImageReady?.invoke(it) },
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(GalleryTheme.colors.surfaceContainerHigh),
        )
        GalleryText(
            text = label,
            style = GalleryTypography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        GalleryText(
            text = pluralStringResource(R.plurals.album_item_count, count, count),
            color = GalleryTheme.colors.onSurfaceVariant,
            style = GalleryTypography.bodySmall.tabular(),
            maxLines = 1,
        )
    }
}

@Composable
private fun PlaceGroupCard(
    cover: MediaItem,
    label: String,
    count: Int,
    onClick: () -> Unit,
) {
    val onImageReady = galleryImageReady()
    GalleryCard(
        modifier = Modifier
            .width(172.dp)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        AsyncImage(
            model = rememberMediaImageModel(cover, thumbnail = true),
            contentDescription = label,
            contentScale = ContentScale.Crop,
            onSuccess = { onImageReady?.invoke(it) },
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .background(GalleryTheme.colors.surfaceContainerHigh),
        )
        Column(
            Modifier.padding(GallerySpacing.md),
            verticalArrangement = Arrangement.spacedBy(GallerySpacing.xs),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(GallerySpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GalleryIcon(
                    imageVector = GalleryIcons.Place,
                    contentDescription = null,
                    size = GallerySizes.iconSmall,
                    tint = GalleryTheme.colors.primary,
                )
                GalleryText(
                    text = label,
                    style = GalleryTypography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GalleryText(
                text = pluralStringResource(R.plurals.album_item_count, count, count),
                color = GalleryTheme.colors.onSurfaceVariant,
                style = GalleryTypography.bodySmall.tabular(),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CategoryGroupCard(
    category: ExploreCategory,
    cover: MediaItem,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onImageReady = galleryImageReady()
    val icon = when (category) {
        ExploreCategory.Portraits -> GalleryIcons.Face
        ExploreCategory.Videos -> GalleryIcons.Videocam
        ExploreCategory.Documents -> GalleryIcons.TextSearch
        else -> GalleryIcons.Category
    }
    GalleryCard(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(92.dp)
                .background(GalleryTheme.colors.surfaceContainerHigh),
        ) {
            AsyncImage(
                model = rememberMediaImageModel(cover, thumbnail = true),
                contentDescription = category.label,
                contentScale = ContentScale.Crop,
                onSuccess = { onImageReady?.invoke(it) },
                modifier = Modifier.fillMaxSize(),
            )
            GalleryBadge(
                text = count.toString(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(GallerySpacing.sm),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = GallerySpacing.md, vertical = GallerySpacing.md),
            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GalleryIcon(
                imageVector = icon,
                contentDescription = null,
                size = GallerySizes.iconSmall,
                tint = GalleryTheme.colors.primary,
            )
            GalleryText(
                text = category.label,
                style = GalleryTypography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ExploreSearchTile(
    item: MediaItem,
    onOpenItem: (MediaItem, MemoryCache.Key?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onImageReady = galleryImageReady()
    var cacheKey by remember(item.key) { mutableStateOf<MemoryCache.Key?>(null) }
    Box(
        modifier = modifier
            .clip(GalleryShapes.thumb)
            .clickable(role = Role.Button) { onOpenItem(item, cacheKey) },
    ) {
        AsyncImage(
            model = rememberMediaImageModel(item, thumbnail = true),
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            onSuccess = {
                cacheKey = it.result.memoryCacheKey
                onImageReady?.invoke(it)
            },
            modifier = Modifier
                .fillMaxSize()
                .background(GalleryTheme.colors.surfaceContainerHigh),
        )
        if (item.isVideo) {
            GalleryBadge(
                text = item.durationLabel,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(GallerySpacing.xs),
            )
        }
    }
}
