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
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.extension.InstallStep
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.anime.util.AnimeExtensionLoader
import logcat.LogPriority
import mihon.domain.extension.anime.model.AnimeExtensionStore
import tachiyomi.core.common.util.system.logcat
import tachiyomi.presentation.core.components.material.Scaffold

class ExtensionHubScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val screenModel = rememberScreenModel { ExtensionHubScreenModel() }
        val state by screenModel.state.collectAsState()

        var showAddRepoDialog by remember { mutableStateOf(false) }
        var repoToDelete by remember { mutableStateOf<AnimeExtensionStore?>(null) }
        var extensionToTrust by remember { mutableStateOf<AnimeExtension.Untrusted?>(null) }

        Scaffold(
            topBar = {
                AppBar(
                    title = "Extension Hub",
                    navigateUp = { navigator.pop() },
                    actions = {
                        IconButton(onClick = screenModel::refresh) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh",
                            )
                        }
                    },
                )
            },
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            ) {
                // Four standard tabs: 0: Installed, 1: Discover, 2: Repositories, 3: Updates
                val tabTitles = listOf("Installed", "Discover", "Repositories", "Updates")
                val updatesCount = state.installedExtensions.count { it.hasUpdate }
                val installedCount = state.installedExtensions.size + state.untrustedExtensions.size

                ScrollableTabRow(
                    selectedTabIndex = state.selectedTab,
                    edgePadding = 16.dp,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    tabTitles.forEachIndexed { index, title ->
                        Tab(
                            selected = state.selectedTab == index,
                            onClick = { screenModel.selectTab(index) },
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = title)
                                    when (index) {
                                        0 -> if (installedCount > 0) {
                                            Spacer(Modifier.width(6.dp))
                                            Badge { Text(installedCount.toString()) }
                                        }
                                        1 -> if (state.availableExtensions.isNotEmpty()) {
                                            Spacer(Modifier.width(6.dp))
                                            Badge { Text(state.availableExtensions.size.toString()) }
                                        }
                                        2 -> if (state.repositories.isNotEmpty()) {
                                            Spacer(Modifier.width(6.dp))
                                            Badge { Text(state.repositories.size.toString()) }
                                        }
                                        3 -> if (updatesCount > 0) {
                                            Spacer(Modifier.width(6.dp))
                                            Badge(containerColor = MaterialTheme.colorScheme.error) {
                                                Text(updatesCount.toString())
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    }
                }

                // Error Banner
                if (state.errorMessage != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = state.errorMessage ?: "",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = screenModel::dismissMessages) {
                                Text("✕", color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }

                // Success Banner
                if (state.successMessage != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = state.successMessage ?: "",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = screenModel::dismissMessages) {
                                Text("✕", color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                }

                if (state.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }

                // Tab Content
                when (state.selectedTab) {
                    0 -> InstalledTabContent(
                        installed = state.installedExtensions,
                        untrusted = state.untrustedExtensions,
                        disabledSources = state.disabledSources,
                        onToggleExtension = screenModel::toggleExtension,
                        onToggleSource = screenModel::toggleSource,
                        onTrust = { extensionToTrust = it },
                        onUninstall = screenModel::uninstallExtension,
                        onOpenAppSettings = { pkgName -> openAppSettings(context, pkgName) },
                        onNavigateToDiscover = { screenModel.selectTab(1) },
                    )
                    1 -> DiscoverTabContent(
                        available = state.availableExtensions,
                        installed = state.installedExtensions.map { it.pkgName }.toSet(),
                        installSteps = state.installSteps,
                        onInstall = screenModel::installExtension,
                        onNavigateToRepositories = { screenModel.selectTab(2) },
                    )
                    2 -> RepositoriesTabContent(
                        repositories = state.repositories,
                        onAddClick = { showAddRepoDialog = true },
                        onDeleteClick = { repoToDelete = it },
                        onAddSuggested = screenModel::addRepository,
                    )
                    3 -> UpdatesTabContent(
                        installed = state.installedExtensions.filter { it.hasUpdate },
                        onUpdate = screenModel::updateExtension,
                    )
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
            AlertDialog(
                onDismissRequest = { repoToDelete = null },
                title = { Text("Remove Repository") },
                text = { Text("Are you sure you want to remove \"${repo.name}\"? Installed extensions will remain until uninstalled.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            screenModel.removeRepository(repo.indexUrl)
                            repoToDelete = null
                        },
                    ) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { repoToDelete = null }) {
                        Text("Cancel")
                    }
                },
            )
        }

        extensionToTrust?.let { extension ->
            AlertDialog(
                onDismissRequest = { extensionToTrust = null },
                title = { Text("Trust this extension?") },
                text = {
                    Text(
                        "${extension.name} (${extension.pkgName}, v${extension.versionName}) is signed by " +
                            "${extension.signatureHash}. Trusting it allows its code to run and access the " +
                            "extension source features. Only continue if you trust this publisher.",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            screenModel.trustExtension(extension)
                            extensionToTrust = null
                        },
                    ) {
                        Text("Trust and enable")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { extensionToTrust = null }) {
                        Text("Cancel")
                    }
                },
            )
        }
    }

    @Composable
    private fun InstalledTabContent(
        installed: List<AnimeExtension.Installed>,
        untrusted: List<AnimeExtension.Untrusted>,
        disabledSources: Set<String>,
        onToggleExtension: (AnimeExtension.Installed, Boolean) -> Unit,
        onToggleSource: (Long, Boolean) -> Unit,
        onTrust: (AnimeExtension.Untrusted) -> Unit,
        onUninstall: (AnimeExtension) -> Unit,
        onOpenAppSettings: (String) -> Unit,
        onNavigateToDiscover: () -> Unit,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (untrusted.isNotEmpty()) {
                item {
                    Text(
                        text = "Untrusted Extensions (${untrusted.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                items(untrusted, key = { "untrusted_${it.pkgName}" }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "${item.pkgName} • v${item.versionName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row {
                                    Button(
                                        onClick = { onTrust(item) },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Trust")
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = { onUninstall(item) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text("Uninstall")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Installed Extensions (${installed.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (installed.isEmpty() && untrusted.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "No extensions installed.",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Install community extensions from the Discover or Repositories tab to add anime streaming sources.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(onClick = onNavigateToDiscover) {
                                Text("Browse Discover Tab")
                            }
                        }
                    }
                }
            } else {
                items(installed, key = { "installed_${it.pkgName}" }) { ext ->
                    val isCompatible = AnimeExtensionLoader.supportsLibraryVersion(ext.libVersion)
                    val isExtensionEnabled = ext.sources.isNotEmpty() && ext.sources.any { it.id.toString() !in disabledSources }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        ),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = ext.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    MaterialTheme.colorScheme.secondaryContainer,
                                                    RoundedCornerShape(4.dp),
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = ext.lang.uppercase(),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            )
                                        }
                                        if (!isCompatible) {
                                            Spacer(Modifier.width(6.dp))
                                            Badge(containerColor = MaterialTheme.colorScheme.error) {
                                                Text("Incompatible API")
                                            }
                                        } else if (ext.isObsolete) {
                                            Spacer(Modifier.width(6.dp))
                                            Badge(containerColor = MaterialTheme.colorScheme.errorContainer) {
                                                Text("Obsolete")
                                            }
                                        } else if (ext.hasUpdate) {
                                            Spacer(Modifier.width(6.dp))
                                            Badge(containerColor = MaterialTheme.colorScheme.tertiary) {
                                                Text("Update")
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "v${ext.versionName} (${ext.versionCode}) • Lib ${ext.libVersion}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    )
                                    Text(
                                        text = ext.pkgName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = isExtensionEnabled,
                                        onCheckedChange = { enable -> onToggleExtension(ext, enable) },
                                        enabled = isCompatible,
                                    )
                                    IconButton(onClick = { onOpenAppSettings(ext.pkgName) }) {
                                        Icon(
                                            Icons.Default.Info,
                                            contentDescription = "App Details",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onUninstall(ext) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Uninstall",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }

                            if (ext.sources.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f))
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Sources (${ext.sources.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(4.dp))

                                ext.sources.forEach { source ->
                                    val isSourceEnabled = source.id.toString() !in disabledSources
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = source.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Text(
                                                text = "Lang: ${source.lang.uppercase()} • ID: ${source.id}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            )
                                        }
                                        Switch(
                                            checked = isSourceEnabled,
                                            onCheckedChange = { enable -> onToggleSource(source.id, enable) },
                                        )
                                    }
                                }
                            }
                        }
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
        onInstall: (AnimeExtension.Available) -> Unit,
        onNavigateToRepositories: () -> Unit,
    ) {
        var searchQuery by remember { mutableStateOf("") }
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
            item {
                Text(
                    text = "Discover Extensions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search available extensions...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (filteredAvailable.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = if (available.isEmpty()) {
                                    "No available extensions found."
                                } else {
                                    "No extensions matching \"$searchQuery\"."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Add or refresh third-party extension repositories in the Repositories tab to discover community providers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (available.isEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                OutlinedButton(onClick = onNavigateToRepositories) {
                                    Text("Manage Repositories")
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredAvailable, key = { "discover_${it.pkgName}" }) { extension ->
                    val installStep = installSteps[extension.pkgName]
                    val isCompatible = AnimeExtensionLoader.supportsLibraryVersion(extension.libVersion)

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        ),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(extension.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Publisher: ${extension.store.name} • ${extension.lang.uppercase()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                when {
                                    extension.pkgName in installed -> Text(
                                        "Installed",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    !isCompatible -> Text(
                                        "Incompatible",
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    installStep != null && !installStep.isCompleted() -> Text(installStep.name)
                                    else -> Button(onClick = { onInstall(extension) }) { Text("Install") }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "v${extension.versionName} • API Lib ${extension.libVersion}" +
                                    if (isCompatible) " (supported)" else " (unsupported)",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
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
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Button(
                        onClick = onAddClick,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Repo")
                    }
                }
            }

            if (repositories.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "No extension repositories configured.",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Add an Aniyomi-compatible extension repository URL (HTTPS) to discover and install community anime extensions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = {
                                    onAddSuggested("https://raw.githubusercontent.com/aniyomiorg/aniyomi-extensions/repo/index.min.json")
                                },
                            ) {
                                Text("Add Official Aniyomi Repo")
                            }
                        }
                    }
                }
            } else {
                items(repositories, key = { "repo_${it.indexUrl}" }) { store ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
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
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (store.badgeLabel.isNotBlank()) {
                                        Spacer(Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                                    RoundedCornerShape(4.dp),
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = store.badgeLabel,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = store.indexUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onDeleteClick(store) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Remove",
                                    tint = MaterialTheme.colorScheme.error,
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
        onUpdate: (AnimeExtension.Installed) -> Unit,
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
                        text = "Pending Updates (${installed.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (installed.isNotEmpty()) {
                        Button(onClick = { installed.forEach(onUpdate) }) {
                            Text("Update All")
                        }
                    }
                }
            }

            if (installed.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "All extensions are up to date",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "You are running the latest versions of your installed providers.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else {
                items(installed, key = { "update_${it.pkgName}" }) { ext ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ext.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Current: v${ext.versionName} • New update available",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Button(
                                onClick = { onUpdate(ext) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Update")
                            }
                        }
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

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Add Extension Repository") },
            text = {
                Column {
                    Text(
                        text = "Enter the repository index URL (must start with https://).",
                        style = MaterialTheme.typography.bodySmall,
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
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isError) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "URL must start with https://",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = url.trim()
                        if (trimmed.startsWith("https://", ignoreCase = true)) {
                            onConfirm(trimmed)
                        } else {
                            isError = true
                        }
                    },
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            },
        )
    }

    private fun openAppSettings(context: Context, pkgName: String) {
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", pkgName, null),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to open app settings for $pkgName" }
        }
    }
}
