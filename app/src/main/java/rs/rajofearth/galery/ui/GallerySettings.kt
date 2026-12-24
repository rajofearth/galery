package rs.rajofearth.galery.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import rs.rajofearth.galery.R
import rs.rajofearth.galery.data.GALERY_SOURCE_URL
import rs.rajofearth.galery.data.GalleryAppearance
import rs.rajofearth.galery.ui.design.GalleryCard
import rs.rajofearth.galery.ui.design.GalleryDivider
import rs.rajofearth.galery.ui.design.GalleryIconButton
import rs.rajofearth.galery.ui.design.GalleryIcons
import rs.rajofearth.galery.ui.design.GalleryListRow
import rs.rajofearth.galery.ui.design.GalleryPillAction
import rs.rajofearth.galery.ui.design.GalleryRadioRow
import rs.rajofearth.galery.ui.design.GalleryShapes
import rs.rajofearth.galery.ui.design.GallerySizes
import rs.rajofearth.galery.ui.design.GallerySpacing
import rs.rajofearth.galery.ui.design.GallerySwitch
import rs.rajofearth.galery.ui.theme.GalleryText
import rs.rajofearth.galery.ui.theme.GalleryTheme
import rs.rajofearth.galery.ui.theme.GalleryTypography

private enum class SettingsPage(val nameRes: Int) {
    Settings(R.string.settings),
    Explore(R.string.explore_title),
    About(R.string.about),
    Privacy(R.string.privacy_policy),
    Terms(R.string.terms_of_use),
}

@Composable
internal fun GallerySettings(
    updates: GalleryUpdates,
    appearance: GalleryAppearance,
    onAppearance: (GalleryAppearance) -> Unit,
    exploreSummary: String? = null,
    exploreContent: (@Composable () -> Unit)? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pageState = rememberSaveableStateHolder()
    var page by rememberSaveable { mutableStateOf(SettingsPage.Settings) }
    val activePage = if (page == SettingsPage.Explore && exploreContent == null) SettingsPage.Settings else page
    fun goBack() {
        if (activePage == SettingsPage.Settings) onClose() else page = SettingsPage.Settings
    }

    BackHandler(onBack = ::goBack)
    Column(
        Modifier
            .fillMaxSize()
            .background(GalleryTheme.colors.background)
            .safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier
                .widthIn(max = GallerySizes.sheetMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
        ) {
            GalleryIconButton(
                icon = GalleryIcons.ArrowBack,
                label = stringResource(R.string.go_back),
                onClick = ::goBack,
                visualSize = GallerySizes.visualButton,
                glass = true,
            )
            GalleryText(
                text = stringResource(activePage.nameRes),
                modifier = Modifier.semantics { heading() },
                style = GalleryTypography.headlineMedium,
            )
        }
        pageState.SaveableStateProvider(activePage.name) {
            Column(
                Modifier
                    .widthIn(max = GallerySizes.sheetMaxWidth)
                    .fillMaxWidth()
                    .weight(1f)
                    .galleryEntrance(activePage)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = GallerySpacing.lg, vertical = GallerySpacing.lg),
                verticalArrangement = Arrangement.spacedBy(GallerySpacing.xl),
            ) {
                when (activePage) {
                    SettingsPage.Settings -> {
                        val release = updates.release
                        val status = when {
                            updates.checking -> stringResource(R.string.update_checking)
                            updates.failed && release == null -> stringResource(R.string.update_check_failed)
                            release != null -> stringResource(R.string.update_available, release.version)
                            updates.checked -> stringResource(R.string.update_up_to_date)
                            else -> stringResource(R.string.update_using_github)
                        }
                        AppIdentity(updates.version)
                        SettingsGroup(R.string.appearance) {
                            Column(Modifier.selectableGroup()) {
                                GalleryAppearance.entries.forEachIndexed { index, option ->
                                    if (index > 0) GalleryDivider(horizontalInset = GallerySpacing.lg)
                                    AppearanceRow(option, option == appearance) { onAppearance(option) }
                                }
                            }
                        }
                        if (exploreContent != null) {
                            SettingsGroup(R.string.explore_title) {
                                GalleryListRow(
                                    title = stringResource(R.string.explore_title),
                                    subtitle = exploreSummary ?: stringResource(R.string.explore_settings_summary),
                                    leadingIcon = GalleryIcons.Explore,
                                    showChevron = true,
                                    onClick = { page = SettingsPage.Explore },
                                )
                            }
                        }
                        SettingsGroup(R.string.update_section) {
                            val busy = updates.checking
                            UpdateAction(
                                status = status,
                                warning = !busy && updates.failed && release == null,
                                label = stringResource(if (release == null) R.string.update_check_now else R.string.update_view),
                                enabled = !busy,
                                onClick = {
                                    if (release == null) {
                                        scope.launch { updates.check() }
                                    } else {
                                        updates.openOffer()
                                    }
                                },
                            )
                            GalleryDivider(horizontalInset = GallerySpacing.lg)
                            AutomaticUpdateRow(updates.automatic, updates::toggleAutomatic)
                        }
                        SettingsGroup(R.string.settings_information) {
                            GalleryListRow(
                                title = stringResource(R.string.about),
                                showChevron = true,
                                onClick = { page = SettingsPage.About },
                            )
                            GalleryDivider(horizontalInset = GallerySpacing.lg)
                            GalleryListRow(
                                title = stringResource(R.string.privacy_policy),
                                showChevron = true,
                                onClick = { page = SettingsPage.Privacy },
                            )
                            GalleryDivider(horizontalInset = GallerySpacing.lg)
                            GalleryListRow(
                                title = stringResource(R.string.terms_of_use),
                                showChevron = true,
                                onClick = { page = SettingsPage.Terms },
                            )
                        }
                    }
                    SettingsPage.Explore -> {
                        exploreContent?.invoke()
                    }
                    SettingsPage.About -> {
                        AppIdentity(updates.version)
                        GalleryText(
                            text = stringResource(R.string.about_galery),
                            modifier = Modifier.padding(horizontal = GallerySpacing.sm),
                            color = GalleryTheme.colors.onSurfaceVariant,
                        )
                        SettingsGroup {
                            GalleryListRow(
                                title = stringResource(R.string.view_source),
                                showChevron = true,
                                onClick = {
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, GALERY_SOURCE_URL.toUri()))
                                    } catch (_: android.content.ActivityNotFoundException) {
                                        Toast.makeText(context, R.string.browser_unavailable, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    }
                    SettingsPage.Privacy -> {
                        PolicySection(R.string.privacy_media, R.string.privacy_media_body)
                        PolicySection(R.string.privacy_updates, R.string.privacy_updates_body)
                        PolicySection(R.string.privacy_backup, R.string.privacy_backup_body)
                    }
                    SettingsPage.Terms -> {
                        PolicySection(R.string.terms_media, R.string.terms_media_body)
                        PolicySection(R.string.update_section, R.string.terms_updates_body)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceRow(option: GalleryAppearance, selected: Boolean, onSelect: () -> Unit) {
    val label = when (option) {
        GalleryAppearance.System -> R.string.appearance_system
        GalleryAppearance.Light -> R.string.appearance_light
        GalleryAppearance.Dark -> R.string.appearance_dark
    }
    GalleryRadioRow(
        label = stringResource(label),
        selected = selected,
        onClick = onSelect,
    )
}

@Composable
private fun AppIdentity(version: String) {
    AppIdentityLabel(
        detail = stringResource(R.string.app_version, version),
        modifier = Modifier.padding(horizontal = GallerySpacing.sm),
    )
}

@Composable
internal fun AppIdentityLabel(detail: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(GallerySizes.dock)
                .clip(GalleryShapes.cover)
                .background(GalleryTheme.dark.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                null,
                Modifier.requiredSize(84.dp),
            )
        }
        Column {
            GalleryText(stringResource(R.string.app_name), style = GalleryTypography.titleLarge)
            GalleryText(
                text = detail,
                color = GalleryTheme.colors.onSurfaceVariant,
                style = GalleryTypography.bodyMedium,
            )
        }
    }
}

@Composable
private fun SettingsGroup(title: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(GallerySpacing.sm)) {
        if (title != null) {
            GalleryText(
                text = stringResource(title),
                modifier = Modifier
                    .padding(horizontal = GallerySpacing.sm)
                    .semantics { heading() },
                style = GalleryTypography.titleMedium,
            )
        }
        GalleryCard(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun UpdateAction(status: String, warning: Boolean, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.padding(GallerySpacing.lg),
        verticalArrangement = Arrangement.spacedBy(GallerySpacing.md),
    ) {
        GalleryText(
            text = status,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = if (warning) GalleryTheme.colors.error else GalleryTheme.colors.onSurface,
            style = GalleryTypography.titleMedium,
        )
        GalleryPillAction(label, primary = true, enabled = enabled, onClick = onClick)
    }
}

@Composable
private fun AutomaticUpdateRow(checked: Boolean, toggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = { toggle() })
            .heightIn(min = GallerySizes.dock)
            .padding(GallerySpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(GallerySpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            GalleryText(stringResource(R.string.update_automatic), style = GalleryTypography.titleMedium)
            GalleryText(
                text = stringResource(R.string.update_automatic_summary),
                color = GalleryTheme.colors.onSurfaceVariant,
                style = GalleryTypography.bodyMedium,
            )
        }
        GallerySwitch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun PolicySection(title: Int, body: Int) {
    Column(
        Modifier.padding(horizontal = GallerySpacing.sm),
        verticalArrangement = Arrangement.spacedBy(GallerySpacing.sm),
    ) {
        GalleryText(
            text = stringResource(title),
            modifier = Modifier.semantics { heading() },
            style = GalleryTypography.titleMedium,
        )
        GalleryText(stringResource(body), color = GalleryTheme.colors.onSurfaceVariant)
    }
}
