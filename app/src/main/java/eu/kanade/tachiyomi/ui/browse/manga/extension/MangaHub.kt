package eu.kanade.tachiyomi.ui.browse.manga.extension

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.domain.source.manga.interactor.ToggleMangaSource
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.theme.*
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.extension.manga.api.repoBase
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import mihon.domain.extensionrepo.manga.repository.MangaExtensionRepoRepository
import mihon.domain.extensionrepo.model.ExtensionRepo
import mihon.domain.extensionrepo.service.ExtensionRepoService
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun MangaHub(navigateUp: () -> Unit, mediaTabs: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember { Injekt.get<MangaExtensionManager>() }
    val repos = remember { Injekt.get<MangaExtensionRepoRepository>() }
    val repositories by remember { repos.subscribeAll() }.collectAsState(emptyList())
    val preferences = remember { Injekt.get<SourcePreferences>() }
    val disabled by remember { preferences.disabledMangaSources().changes() }.collectAsState(emptySet())
    val installed by manager.installedExtensionsFlow.collectAsState()
    val available by manager.availableExtensionsFlow.collectAsState()
    val unknown by manager.untrustedExtensionsFlow.collectAsState()
    val blocked by manager.blocked.collectAsState()
    val versions by manager.versions.collectAsState()
    val ready by manager.isInitialized.collectAsState()
    val scanError by manager.scanError.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var section by rememberSaveable { mutableIntStateOf(0) }
    var language by rememberSaveable { mutableStateOf("") }
    var index by rememberSaveable { mutableStateOf("") }
    var review by remember { mutableStateOf<ExtensionRepo?>(null) }
    var trust by remember { mutableStateOf<MangaExtension.Untrusted?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun perform(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        scope.launch {
            try {
                action()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message = "Could not complete action. Check repository, package version and signing certificate."
            } finally {
                busy = false
            }
        }
    }

    suspend fun refresh() {
        val failures = manager.findAvailableExtensions()
        if (failures > 0) message = "Could not load $failures repositories. Refresh to retry."
    }

    LaunchedEffect(manager) {
        manager.start()
        perform { refresh() }
    }

    val updates = available.filter { it.versionCode > (versions[it.pkgName] ?: Long.MAX_VALUE) }
    val visible = when (section) {
        0 -> installed + unknown
        1 -> available.filterNot { it.pkgName in versions }
        else -> updates
    }
    val languages = visible.flatMap { it.languages() }.distinct().sorted()
    val filtered = visible.filter {
        (language.isEmpty() || language in it.languages()) &&
            (it.name.contains(query, true) || it.pkgName.contains(query, true))
    }.sortedBy { it.name.lowercase() }
    val problems = blocked.filterKeys { it.contains(query, true) }

    fun uninstall(pkg: String) = perform {
        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
    }

    Scaffold(
        containerColor = CinematicTokens.Canvas,
        topBar = { AppBar(title = "Extension Hub", navigateUp = navigateUp) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally) {
            mediaTabs()
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Installed", "Available", "Updates (${updates.size})", "Repositories").forEachIndexed { i, label ->
                    CinematicFilterChip(section == i, { section = i; language = ""; query = "" }, label)
                }
            }
            if (busy || !ready) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (scanError) Text("Package discovery failed. Refresh to retry.")
            if (message.isNotBlank()) Text(message, Modifier.padding(12.dp))
            LazyColumn(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    TextButton(enabled = !busy, onClick = { perform { manager.refresh(); refresh() } }) { Text("Refresh") }
                }
                if (section == 3) {
                    item {
                        OutlinedTextField(
                            index, { index = it }, Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text("HTTPS repository index.min.json") },
                            colors = cinematicOutlinedTextFieldColors(),
                        )
                        TextButton(enabled = !busy && repoBase(index) != null, onClick = {
                            perform {
                                val base = requireNotNull(repoBase(index))
                                val repo = requireNotNull(Injekt.get<ExtensionRepoService>().fetchRepoDetails(base))
                                require(repo.signingKeyFingerprint.matches(Regex("[a-fA-F0-9]{64}")))
                                review = repo
                            }
                        }) { Text("Review repository") }
                    }
                    items(repositories, key = { it.baseUrl }) { repo ->
                        Column {
                            Text(repo.name, style = MaterialTheme.typography.titleMedium)
                            Text(repo.baseUrl)
                            Text("SHA-256 · ${repo.signingKeyFingerprint}")
                            if (!manager.approved(repo)) {
                                TextButton(onClick = { review = repo }) { Text("Review repository") }
                            }
                            TextButton(onClick = {
                                perform {
                                    manager.approveRepo(repo, false)
                                    repos.deleteRepo(repo.baseUrl)
                                    refresh()
                                }
                            }) { Text("Remove repository") }
                        }
                    }
                } else {
                    item {
                        CinematicSearchField(query, { query = it }, "Search manga extensions")
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (listOf("") + languages).forEach { lang ->
                                CinematicFilterChip(language == lang, { language = lang }, lang.ifBlank { "All languages" })
                            }
                        }
                    }
                    if (section == 0) {
                        items(problems.keys.sorted(), key = { it }) { pkg ->
                            Column {
                                Text(pkg)
                                Text(problems.getValue(pkg))
                                if (problems[pkg] == "Disabled") {
                                    TextButton(onClick = { manager.enable(pkg, true) }) { Text("Enable") }
                                }
                                TextButton(onClick = { manager.revoke(pkg) }) { Text("Revoke trust") }
                                TextButton(onClick = { uninstall(pkg) }) { Text("Uninstall") }
                            }
                        }
                    }
                    if (ready && !busy && filtered.isEmpty() && (section != 0 || problems.isEmpty())) {
                        item {
                            CinematicEmptyState(
                                title = "No matching extensions",
                                subtitle = if (section == 1) "Add or approve an authorized index under Repositories." else null,
                            )
                        }
                    }
                    items(filtered, key = { it.pkgName }) { ext ->
                        Column {
                            Text(ext.name, style = MaterialTheme.typography.titleMedium, color = CinematicTokens.TextPrimary)
                            Text("${ext.pkgName} · ${ext.versionName}", color = CinematicTokens.TextSecondary)
                            when (ext) {
                                is MangaExtension.Installed -> {
                                    Text("Trusted · Enabled")
                                    ext.sources.forEach { source ->
                                        val enabled = source.id.toString() !in disabled
                                        CinematicSettingsRow(
                                            title = "${source.name} · ${source.lang}",
                                            summary = if (enabled) "Enabled" else "Disabled",
                                            onClick = { Injekt.get<ToggleMangaSource>().await(source.id, !enabled) },
                                            trailingContent = { Switch(enabled, null, colors = cinematicSwitchColors()) },
                                        )
                                    }
                                    TextButton(onClick = { manager.enable(ext.pkgName, false) }) { Text("Disable extension") }
                                    TextButton(onClick = { manager.revoke(ext.pkgName) }) { Text("Revoke trust") }
                                }
                                is MangaExtension.Untrusted -> {
                                    TextButton(onClick = { trust = ext }) { Text("Review untrusted package") }
                                }
                                is MangaExtension.Available -> {
                                    Text(ext.repoUrl)
                                    TextButton(enabled = !busy, onClick = {
                                        perform {
                                            if (!context.packageManager.canRequestPackageInstalls()) {
                                                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                                                message = "Return here and tap again after allowing Android installation."
                                            } else {
                                                context.startActivity(manager.installer(ext))
                                            }
                                        }
                                    }) { Text(if (section == 2) "Update" else "Install") }
                                }
                            }
                            if (ext !is MangaExtension.Available) {
                                TextButton(onClick = { uninstall(ext.pkgName) }) { Text("Uninstall") }
                            }
                            HorizontalDivider(color = CinematicTokens.Divider)
                        }
                    }
                }
            }
        }
    }

    review?.let { repo ->
        KineticDialog(
            onDismissRequest = { review = null },
            title = "Approve repository?",
            message = "${repo.name}\n${repo.baseUrl}\nSHA-256\n${repo.signingKeyFingerprint}\nVerify this key independently. Only add authorized catalogues. Each installed build requires separate trust.",
            confirmText = "Approve",
            onConfirm = {
                review = null
                perform {
                    require(repoBase("${repo.baseUrl}/index.min.json") == repo.baseUrl)
                    require(repo.signingKeyFingerprint.matches(Regex("[a-fA-F0-9]{64}")))
                    val previous = repos.getRepo(repo.baseUrl)
                    if (previous == null) {
                        repos.insertRepo(repo.baseUrl, repo.name, repo.shortName, repo.website, repo.signingKeyFingerprint)
                    } else {
                        require(previous == repo)
                    }
                    manager.approveRepo(repo, true)
                    index = ""
                    refresh()
                }
            },
        )
    }
    trust?.let { ext ->
        KineticDialog(
            onDismissRequest = { trust = null },
            title = "Trust executable code?",
            message = "${ext.pkgName} · ${ext.versionName}\nSHA-256\n${ext.signatureHash}\nExtensions run inside Yakusoku and can access app data and the network. Verify the developer and permitted content before trusting.",
            confirmText = "Trust this build",
            onConfirm = { manager.trust(ext); trust = null },
        )
    }
}

private fun MangaExtension.languages(): List<String> = when (this) {
    is MangaExtension.Installed -> sources.map { it.lang }
    is MangaExtension.Available -> sources.map { it.lang }.ifEmpty { listOf(lang) }
    is MangaExtension.Untrusted -> emptyList()
}
