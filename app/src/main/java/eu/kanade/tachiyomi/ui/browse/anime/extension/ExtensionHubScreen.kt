/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.browse.anime.extension

import android.content.Context
import androidx.compose.runtime.saveable.rememberSaveable
import eu.kanade.tachiyomi.ui.browse.manga.extension.MangaHub
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import eu.kanade.presentation.theme.CinematicFilterChip
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.theme.CinematicCircularProgressIndicator
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicSurface
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.extension.InstallStep
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.anime.util.AnimeExtensionLoader
import logcat.LogPriority
import mihon.domain.extension.anime.model.AnimeExtensionStore
import tachiyomi.core.common.util.system.logcat
import tachiyomi.presentation.core.components.material.Scaffold

class ExtensionHubScreen(private val startManga: Boolean = false) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        var manga by rememberSaveable { mutableStateOf(startManga) }
        val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        holder.SaveableStateProvider(manga) {
            if (manga) MangaHub({ navigator.pop() }) { MediaTabs(true) { manga = it } }
            else AnimeHub { manga = it }
        }
    }

    @Composable
    private fun AnimeHub(selectMedia: (Boolean) -> Unit) {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val screenModel = rememberScreenModel { ExtensionHubScreenModel() }
        val state by screenModel.state.collectAsState()

        var showAddRepoDialog by remember { mutableStateOf(false) }
        var showSearchBar by rememberSaveable { mutableStateOf(false) }
        var searchQuery by rememberSaveable { mutableStateOf("") }
        var language by rememberSaveable { mutableStateOf("") }
        val installed = state.installedExtensions
        val available = state.availableExtensions
        val languages = when (state.selectedTab) {
            1 -> available.map { it.lang }
            2 -> installed.filter { it.hasUpdate }.map { it.lang }
            else -> installed.map { it.lang }
        }.distinct().sorted()
        var repoToDelete by remember { mutableStateOf<AnimeExtensionStore?>(null) }
        var extensionToTrust by remember { mutableStateOf<AnimeExtension.Untrusted?>(null) }

        Scaffold(
            containerColor = CinematicTokens.Canvas,
            topBar = {
                HubBar({ navigator.pop() }, showSearchBar, {
                    showSearchBar = !showSearchBar
                    if (!showSearchBar) searchQuery = ""
                }, { showAddRepoDialog = true }, screenModel::refresh)
            },
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CinematicTokens.Canvas)
                    .padding(paddingValues),
            ) {
                MediaTabs(false, selectMedia)
                val updatesCount = state.installedExtensions.count { it.hasUpdate }
                HubSections(state.selectedTab, updatesCount) { language = ""; screenModel.selectTab(it) }
                HubSearch(showSearchBar || state.selectedTab == 1, searchQuery) { searchQuery = it }

                if (state.selectedTab != 3) HubLanguages(languages, language) { language = it }

                // Error Banner
                if (state.errorMessage != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        color = CinematicTokens.Surface,
                        shape = CinematicTokens.ShapeCard,
                        border = BorderStroke(1.dp, CinematicTokens.Error.copy(alpha = 0.5f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = CinematicTokens.Error)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = state.errorMessage ?: "",
                                style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextPrimary),
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = screenModel::dismissMessages) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = CinematicTokens.TextSecondary)
                            }
                        }
                    }
                }

                // Success Banner
                if (state.successMessage != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        color = CinematicTokens.Surface,
                        shape = CinematicTokens.ShapeCard,
                        border = BorderStroke(1.dp, CinematicTokens.AccentGold.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = CinematicTokens.AccentGold)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = state.successMessage ?: "",
                                style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextPrimary),
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = screenModel::dismissMessages) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = CinematicTokens.TextSecondary)
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (state.selectedTab) {
                        0 -> InstalledTabContent(
                            installed = installed.filter { language.isEmpty() || it.lang == language },
                            untrusted = state.untrustedExtensions.filter { language.isEmpty() || it.lang == language },
                            disabledSources = state.disabledSources,
                            searchQuery = searchQuery,
                            onToggleExtension = screenModel::toggleExtension,
                            onToggleSource = screenModel::toggleSource,
                            onTrust = { extensionToTrust = it },
                            onUpdate = screenModel::updateExtension,
                            onUninstall = screenModel::uninstallExtension,
                            onOpenAppSettings = { pkgName -> openAppSettings(context, pkgName) },
                            onNavigateToDiscover = { screenModel.selectTab(1) },
                        )
                        1 -> DiscoverTabContent(
                            available = available.filter { language.isEmpty() || it.lang == language },
                            installed = state.installedExtensions.map { it.pkgName }.toSet(),
                            installSteps = state.installSteps,
                            searchQuery = searchQuery,
                            onInstall = screenModel::installExtension,
                            onNavigateToRepositories = { screenModel.selectTab(3) },
                        )
                        2 -> UpdatesTabContent(
                            installed = installed.filter { it.hasUpdate && (language.isEmpty() || it.lang == language) },
                            searchQuery = searchQuery,
                            onUpdate = screenModel::updateExtension,
                        )
                        3 -> RepositoriesTabContent(
                            repositories = state.repositories,
                            onAddClick = { showAddRepoDialog = true },
                            onDeleteClick = { repoToDelete = it },
                            onAddSuggested = screenModel::addRepository,
                        )
                    }
                }

                if (state.isLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CinematicTokens.Canvas)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CinematicCircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = CinematicTokens.AccentGold,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Checking repository updates...",
                            style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                        )
                    }
                }
            }
        }

        if (showAddRepoDialog) {
            AddRepositoryDialog(
                onDismiss = { showAddRepoDialog = false },
                onConfirm = { url ->
                    showAddRepoDialog = false
                    screenModel.addRepository(url)
                },
            )
        }

        repoToDelete?.let { repo ->
            KineticDialog(
                onDismissRequest = { repoToDelete = null },
                title = "Remove Repository",
                icon = Icons.Outlined.DeleteOutline,
                message = "Are you sure you want to remove \"${repo.name}\"? Installed extensions will remain until uninstalled.",
                confirmText = "Remove",
                onConfirm = {
                    screenModel.removeRepository(repo.indexUrl)
                    repoToDelete = null
                },
                dismissText = "Cancel",
                isDestructive = true,
            )
        }

        extensionToTrust?.let { extension ->
            HubTrust(extension.name, extension.pkgName, extension.versionName, extension.signatureHash, { extensionToTrust = null }) {
                screenModel.trustExtension(extension)
                extensionToTrust = null
            }
        }
    }

    @Composable
    private fun InstalledTabContent(
        installed: List<AnimeExtension.Installed>,
        untrusted: List<AnimeExtension.Untrusted>,
        disabledSources: Set<String>,
        searchQuery: String,
        onToggleExtension: (AnimeExtension.Installed, Boolean) -> Unit,
        onToggleSource: (Long, Boolean) -> Unit,
        onTrust: (AnimeExtension.Untrusted) -> Unit,
        onUpdate: (AnimeExtension.Installed) -> Unit,
        onUninstall: (AnimeExtension) -> Unit,
        onOpenAppSettings: (String) -> Unit,
        onNavigateToDiscover: () -> Unit,
    ) {
        val filteredInstalled = remember(installed, searchQuery) {
            if (searchQuery.isBlank()) installed
            else installed.filter {
                it.name.contains(searchQuery, ignoreCase = true) ||
                    it.pkgName.contains(searchQuery, ignoreCase = true) ||
                    it.lang.contains(searchQuery, ignoreCase = true)
            }
        }
        val filteredUntrusted = remember(untrusted, searchQuery) {
            if (searchQuery.isBlank()) untrusted
            else untrusted.filter {
                it.name.contains(searchQuery, ignoreCase = true) ||
                    it.pkgName.contains(searchQuery, ignoreCase = true)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            if (filteredUntrusted.isNotEmpty()) {
                item(key = "untrusted_review_banner") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        color = CinematicTokens.Surface,
                        shape = CinematicTokens.ShapeCard,
                        border = BorderStroke(1.dp, CinematicTokens.AccentGold.copy(alpha = 0.45f)),
                        shadowElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GppMaybe,
                                contentDescription = null,
                                tint = CinematicTokens.AccentGold,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = if (filteredUntrusted.size == 1) {
                                    "1 untrusted extension requires signature review"
                                } else {
                                    "${filteredUntrusted.size} untrusted extensions require signature review"
                                },
                                style = CinematicTokens.BodySmallStyle.copy(
                                    color = CinematicTokens.TextPrimary,
                                    fontFeatureSettings = "tnum",
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Review",
                                style = CinematicTokens.BodyMediumStyle.copy(
                                    color = CinematicTokens.AccentGold,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                modifier = Modifier
                                    .clickable { filteredUntrusted.firstOrNull()?.let(onTrust) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            if (filteredInstalled.isEmpty() && filteredUntrusted.isEmpty()) {
                item { HubEmpty(0, searchQuery.isNotBlank(), onNavigateToDiscover) }
            } else {
                items(filteredInstalled, key = { "installed_${it.pkgName}" }) { ext ->
                    val isCompatible = AnimeExtensionLoader.supportsLibraryVersion(ext.libVersion)
                    val isExtensionEnabled = ext.sources.isNotEmpty() && ext.sources.any { it.id.toString() !in disabledSources }
                    val statusSuffix = when {
                        !isCompatible -> "Incompatible API"
                        ext.isObsolete -> "Obsolete"
                        else -> "Trusted"
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        HubRow(ext.name, "v${ext.versionName}, ${ext.lang.uppercase()}, $statusSuffix", !isCompatible || ext.isObsolete) {

                            if (ext.hasUpdate) {
                                Surface(
                                    onClick = { onUpdate(ext) },
                                    color = CinematicTokens.AccentGold,
                                    shape = RoundedCornerShape(8.dp),
                                    shadowElevation = 0.dp,
                                ) {
                                    Text(
                                        text = "Update ${ext.versionName}",
                                        style = CinematicTokens.LabelTagStyle.copy(
                                            color = CinematicTokens.OnAccent,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                            }

                            Switch(
                                checked = isExtensionEnabled,
                                onCheckedChange = { enable -> onToggleExtension(ext, enable) },
                                enabled = isCompatible,
                                colors = cinematicSwitchColors(),
                            )
                            HubPackageActions({ onOpenAppSettings(ext.pkgName) }, { onUninstall(ext) })
                        }

                        if (ext.sources.size > 1) {
                            ext.sources.forEach { source ->
                                val isSourceEnabled = source.id.toString() !in disabledSources
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = source.name,
                                            style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextPrimary),
                                        )
                                        Text(
                                            text = "${source.lang.uppercase()} • ${source.id}",
                                            style = CinematicTokens.LabelTagStyle.copy(
                                                color = CinematicTokens.TextSecondary,
                                                fontFeatureSettings = "tnum",
                                            ),
                                        )
                                    }
                                    Switch(
                                        checked = isSourceEnabled,
                                        onCheckedChange = { enable -> onToggleSource(source.id, enable) },
                                        colors = cinematicSwitchColors(),
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = CinematicTokens.Divider)
                    }
                }

                items(filteredUntrusted, key = { "untrusted_${it.pkgName}" }) { item ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = CinematicTokens.AnimeTitleSmallStyle.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = CinematicTokens.TextPrimary,
                                    ),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "v${item.versionName}, Untrusted signature",
                                    style = CinematicTokens.BodySmallStyle.copy(
                                        color = CinematicTokens.AccentGold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                            Text(
                                text = "Trust",
                                style = CinematicTokens.BodyMediumStyle.copy(
                                    color = CinematicTokens.AccentGold,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                modifier = Modifier
                                    .clickable { onTrust(item) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                            Text(
                                text = "Uninstall",
                                style = CinematicTokens.BodyMediumStyle.copy(
                                    color = CinematicTokens.TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier
                                    .clickable { onUninstall(item) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        HorizontalDivider(color = CinematicTokens.Divider)
                    }
                }
            }
        }
    }

    @Composable
    private fun DiscoverTabContent(
        available: List<AnimeExtension.Available>,
        installed: Set<String>,
        installSteps: Map<String, InstallStep>,
        searchQuery: String,
        onInstall: (AnimeExtension.Available) -> Unit,
        onNavigateToRepositories: () -> Unit,
    ) {
        val filteredAvailable = remember(available, searchQuery) {
            if (searchQuery.isBlank()) {
                available
            } else {
                available.filter {
                    it.name.contains(searchQuery, ignoreCase = true) ||
                        it.pkgName.contains(searchQuery, ignoreCase = true) ||
                        it.lang.contains(searchQuery, ignoreCase = true)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {


            if (filteredAvailable.isEmpty()) {
                item { HubEmpty(1, searchQuery.isNotBlank(), onNavigateToRepositories) }
            } else {
                items(filteredAvailable, key = { "discover_${it.pkgName}" }) { extension ->
                    val installStep = installSteps[extension.pkgName]
                    val isCompatible = AnimeExtensionLoader.supportsLibraryVersion(extension.libVersion)

                    Column(modifier = Modifier.fillMaxWidth()) {
                        HubRow(extension.name, "v${extension.versionName}, ${extension.lang.uppercase()} • ${extension.store.name}") {
                            when {
                                extension.pkgName in installed -> Text(
                                    "Installed",
                                    style = CinematicTokens.LabelMediumStyle.copy(color = CinematicTokens.AccentGold),
                                )
                                !isCompatible -> Text(
                                    "Incompatible",
                                    color = CinematicTokens.Error,
                                    style = CinematicTokens.LabelMediumStyle,
                                )
                                installStep != null && !installStep.isCompleted() -> Text(
                                    installStep.name,
                                    style = CinematicTokens.LabelMediumStyle.copy(color = CinematicTokens.AccentGold),
                                )
                                else -> HubInstall("Install", false, true) { onInstall(extension) }
                            }
                        }
                        HorizontalDivider(color = CinematicTokens.Divider)
                    }
                }
            }
        }
    }

    @Composable
    private fun RepositoriesTabContent(
        repositories: List<AnimeExtensionStore>,
        onAddClick: () -> Unit,
        onDeleteClick: (AnimeExtensionStore) -> Unit,
        onAddSuggested: (String) -> Unit,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Configured Repositories (${repositories.size})",
                        style = CinematicTokens.TitleMediumStyle.copy(
                            color = CinematicTokens.TextPrimary,
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.Bold,
                    )
                    CinematicPrimaryButton(
                        text = "Add Repo",
                        icon = Icons.Default.Add,
                        onClick = onAddClick,
                    )
                }
            }

            if (repositories.isEmpty()) {
                item {
                    CinematicSurface(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = CinematicTokens.Surface,
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "No extension repositories configured.",
                                style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextPrimary),
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Add an Aniyomi-compatible extension repository URL (HTTPS) to discover and install community anime extensions.",
                                style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                            )
                            Spacer(Modifier.height(12.dp))
                            CinematicSecondaryButton(
                                text = "Add Official Aniyomi Repo",
                                onClick = {
                                    onAddSuggested("https://raw.githubusercontent.com/aniyomiorg/aniyomi-extensions/repo/index.min.json")
                                },
                            )
                        }
                    }
                }
            } else {
                items(repositories, key = { "repo_${it.indexUrl}" }) { store ->
                    CinematicSurface(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = CinematicTokens.Surface,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = store.name,
                                        style = CinematicTokens.BodyMediumStyle.copy(
                                            color = CinematicTokens.TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                    if (store.badgeLabel.isNotBlank()) {
                                        Spacer(Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    CinematicTokens.AccentGold.copy(alpha = 0.16f),
                                                    RoundedCornerShape(4.dp),
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = store.badgeLabel,
                                                fontSize = 11.sp,
                                                color = CinematicTokens.AccentGold,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = store.indexUrl,
                                    style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onDeleteClick(store) }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove",
                                    tint = CinematicTokens.Error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun UpdatesTabContent(
        installed: List<AnimeExtension.Installed>,
        searchQuery: String,
        onUpdate: (AnimeExtension.Installed) -> Unit,
    ) {
        val filteredUpdates = remember(installed, searchQuery) {
            if (searchQuery.isBlank()) installed
            else installed.filter {
                it.name.contains(searchQuery, ignoreCase = true) ||
                    it.pkgName.contains(searchQuery, ignoreCase = true)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pending Updates (${filteredUpdates.size})",
                        style = CinematicTokens.TitleMediumStyle.copy(
                            color = CinematicTokens.TextPrimary,
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.Bold,
                    )
                    if (filteredUpdates.isNotEmpty()) {
                        CinematicPrimaryButton(
                            text = "Update All",
                            onClick = { filteredUpdates.forEach(onUpdate) },
                        )
                    }
                }
            }

            if (filteredUpdates.isEmpty()) {
                item { HubEmpty(2, searchQuery.isNotBlank(), {}) }
            } else {
                items(filteredUpdates, key = { "update_${it.pkgName}" }) { ext ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HubRow(ext.name, "v${ext.versionName} • New update available") {
                            HubInstall("Update", false, true) { onUpdate(ext) }
                        }
                        HorizontalDivider(color = CinematicTokens.Divider)
                    }
                }
            }
        }
    }

    @Composable
    private fun AddRepositoryDialog(
        onDismiss: () -> Unit,
        onConfirm: (String) -> Unit,
    ) {
        var url by remember { mutableStateOf("") }
        var isError by remember { mutableStateOf(false) }

        KineticDialog(
            onDismissRequest = onDismiss,
            title = "Add Extension Repository",
            icon = Icons.Default.Add,
            confirmText = "Add",
            onConfirm = {
                val trimmed = url.trim()
                if (trimmed.startsWith("https://", ignoreCase = true)) {
                    onConfirm(trimmed)
                } else {
                    isError = true
                }
            },
            dismissText = "Cancel",
            content = {
                Column {
                    Text(
                        text = "Enter the repository index URL (must start with https://).",
                        style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            isError = false
                        },
                        label = { Text("Repository Index URL") },
                        placeholder = { Text("https://...") },
                        isError = isError,
                        singleLine = true,
                        colors = cinematicOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isError) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "URL must start with https://",
                            color = CinematicTokens.Error,
                            style = CinematicTokens.BodySmallStyle,
                        )
                    }
                }
            },
        )
    }


}

@Composable
private fun MediaTabs(manga: Boolean, select: (Boolean) -> Unit) {
    androidx.compose.material3.TabRow(
        selectedTabIndex = if (manga) 1 else 0,
        containerColor = CinematicTokens.Canvas,
        contentColor = CinematicTokens.AccentGold,
    ) {
        Tab(selected = !manga, onClick = { select(false) }, text = { Text("Anime") })
        Tab(selected = manga, onClick = { select(true) }, text = { Text("Manga") })
    }
}

@Composable
internal fun HubBar(navigateUp: () -> Unit, searching: Boolean, search: () -> Unit, add: () -> Unit, refresh: () -> Unit) {
    AppBar(
        title = "Extension Hub",
        navigateUp = navigateUp,
        actions = {
            IconButton(onClick = search) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search extensions",
                    tint = if (searching) CinematicTokens.AccentGold else CinematicTokens.TextPrimary,
                )
            }
            IconButton(onClick = add) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add repository",
                    tint = CinematicTokens.TextPrimary,
                )
            }
            IconButton(onClick = refresh) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh",
                    tint = CinematicTokens.TextPrimary,
                )
            }
        },
    )
}

@Composable
internal fun HubSections(selectedTab: Int, updatesCount: Int, select: (Int) -> Unit) {
    val tabTitles = listOf(
        "Installed",
        "Available",
        if (updatesCount > 0) "Updates ($updatesCount)" else "Updates",
        "Repositories",
    )

    ScrollableTabRow(
        selectedTabIndex = selectedTab,
        edgePadding = 16.dp,
        containerColor = CinematicTokens.Canvas,
        contentColor = CinematicTokens.AccentGold,
        divider = { HorizontalDivider(color = CinematicTokens.Divider) },
        indicator = { tabPositions ->
            if (selectedTab in tabPositions.indices) {
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    height = 2.dp,
                    color = CinematicTokens.AccentGold,
                )
            }
        },
    ) {
        tabTitles.forEachIndexed { index, title ->
            val selected = selectedTab == index
            Tab(
                selected = selected,
                onClick = { select(index) },
                text = {
                    Text(
                        text = title,
                        style = CinematicTokens.BodyMediumStyle.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (selected) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
                    )
                },
            )
        }
    }
}

@Composable
internal fun HubSearch(showSearchBar: Boolean, searchQuery: String, change: (String) -> Unit) {
    AnimatedVisibility(visible = showSearchBar) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = change,
            placeholder = { Text("Search extensions") },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = CinematicTokens.TextSecondary,
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { change("") }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Clear search",
                            tint = CinematicTokens.TextSecondary,
                        )
                    }
                }
            },
            singleLine = true,
            colors = cinematicOutlinedTextFieldColors(),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
internal fun HubRow(name: String, subtitle: String, warning: Boolean = false, actions: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = CinematicTokens.AnimeTitleSmallStyle.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CinematicTokens.TextPrimary,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle.copy(
                    color = if (warning) {
                        CinematicTokens.Error
                    } else {
                        CinematicTokens.TextSecondary
                    },
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(10.dp))
        actions()
    }
}

@Composable
internal fun HubPackageActions(settings: () -> Unit, uninstall: () -> Unit) {
    IconButton(onClick = settings) {
        Icon(
            Icons.Default.Settings,
            contentDescription = "App Details",
            tint = CinematicTokens.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
    IconButton(onClick = uninstall) {
        Icon(
            Icons.Outlined.DeleteOutline,
            contentDescription = "Uninstall",
            tint = CinematicTokens.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun HubTrust(name: String, pkg: String, version: String, signature: String, dismiss: () -> Unit, trust: () -> Unit) {
    KineticDialog(
        onDismissRequest = dismiss, title = "Trust this extension?", icon = Icons.Default.Security,
        message = "$name ($pkg, v$version)\nSHA-256\n$signature\nExtensions run inside Yakusoku and can access app data and the network. Verify the developer and permitted content before trusting.",
        confirmText = "Trust and enable", onConfirm = trust, dismissText = "Cancel",
    )
}

internal fun openAppSettings(context: Context, pkgName: String) {
    try {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", pkgName, null),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        context.logcat(LogPriority.ERROR, e) { "Failed to open app settings for $pkgName" }
    }
}

@Composable
internal fun HubLanguages(languages: List<String>, selected: String, select: (String) -> Unit) {
    if (languages.size < 2 && selected.isEmpty()) return
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(listOf("") + languages) { language ->
            CinematicFilterChip(selected == language, { select(language) }, language.ifBlank { "All languages" })
        }
    }
}

@Composable
internal fun HubInstall(label: String, busy: Boolean, enabled: Boolean, install: () -> Unit) {
    if (busy) CinematicCircularProgressIndicator(Modifier.size(20.dp))
    else CinematicPrimaryButton(
        text = label, onClick = install, enabled = enabled,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
internal fun HubEmpty(section: Int, filtered: Boolean, navigate: () -> Unit) {
    CinematicSurface(modifier = Modifier.fillMaxWidth(), backgroundColor = CinematicTokens.Surface) {
        Column(Modifier.padding(16.dp)) {
            Text(
                when {
                    filtered -> "No matching extensions"
                    section == 0 -> "No extensions installed"
                    section == 1 -> "No available extensions found"
                    else -> "No pending updates"
                },
                style = CinematicTokens.TitleMediumStyle,
            )
            if (!filtered && section < 2) {
                Spacer(Modifier.height(12.dp))
                CinematicSecondaryButton(
                    text = if (section == 0) "Browse available extensions" else "Manage repositories",
                    onClick = navigate,
                )
            }
        }
    }
}
