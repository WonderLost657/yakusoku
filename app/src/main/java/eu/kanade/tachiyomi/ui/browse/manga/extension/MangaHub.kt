package eu.kanade.tachiyomi.ui.browse.manga.extension

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.domain.source.manga.interactor.ToggleMangaSource
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicSurface
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.ListRowsLoadingSkeleton
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.extension.manga.api.INVALID_MANGA_REPO_URL_MESSAGE
import eu.kanade.tachiyomi.extension.manga.api.MangaExtensionApi
import eu.kanade.tachiyomi.extension.manga.api.normalizeSigningKeyFingerprint
import eu.kanade.tachiyomi.extension.manga.api.repoBase
import eu.kanade.tachiyomi.extension.manga.api.resolveMangaExtensionRepo
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaLoadFailure
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionLoader
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubBar
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubEmpty
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubInstall
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubLanguages
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubPackageActions
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubRow
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubSearch
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubSections
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubTrust
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubUntrustedBanner
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubUntrustedRow
import eu.kanade.tachiyomi.ui.browse.anime.extension.formatExtensionDisplayName
import eu.kanade.tachiyomi.ui.browse.anime.extension.openAppSettings
import eu.kanade.tachiyomi.ui.browse.extension.recommender.ExtensionStoreScanner
import eu.kanade.tachiyomi.ui.browse.extension.recommender.RecommendationActionState
import eu.kanade.tachiyomi.ui.browse.extension.recommender.RecommendedExtension
import eu.kanade.tachiyomi.ui.browse.extension.recommender.StoreRecommendationsCard
import eu.kanade.tachiyomi.ui.browse.extension.recommender.SuggestBestChip
import eu.kanade.tachiyomi.ui.browse.extension.recommender.formatRecommendationSummary
import eu.kanade.tachiyomi.ui.browse.extension.recommender.toCandidate
import eu.kanade.tachiyomi.ui.entries.AdaptiveSourceRanker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import mihon.domain.extensionrepo.manga.repository.MangaExtensionRepoRepository
import mihon.domain.extensionrepo.model.ExtensionRepo
import mihon.domain.extensionrepo.service.ExtensionRepoService
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

@Composable
internal fun MangaHub(navigateUp: () -> Unit, mediaTabs: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    val manager = remember { Injekt.get<MangaExtensionManager>() }
    val repos = remember { Injekt.get<MangaExtensionRepoRepository>() }
    val repositories by remember { repos.subscribeAll() }.collectAsState(emptyList())
    val preferences = remember { Injekt.get<SourcePreferences>() }
    val disabled by remember { preferences.disabledMangaSources().changes() }.collectAsState(emptySet())
    val installed by manager.installedExtensionsFlow.collectAsState()
    val available by manager.availableExtensionsFlow.collectAsState()
    val unknown by manager.untrustedExtensionsFlow.collectAsState()
    val blocked by manager.blockedDiagnostics.collectAsState()
    val diagnostics by manager.repoDiagnostics.collectAsState()
    var searching by rememberSaveable { mutableStateOf(false) }
    var installing by remember { mutableStateOf<String?>(null) }
    val versions by manager.versions.collectAsState()
    val ready by manager.isInitialized.collectAsState()
    val scanError by manager.scanError.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var section by rememberSaveable { mutableIntStateOf(0) }
    var language by rememberSaveable { mutableStateOf("") }
    var showAddRepoDialog by remember { mutableStateOf(false) }
    var isAddingRepo by remember { mutableStateOf(false) }
    var addRepoError by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<ExtensionRepo?>(null) }
    var review by remember { mutableStateOf<ExtensionRepo?>(null) }
    var trust by remember { mutableStateOf<MangaExtension.Untrusted?>(null) }
    var problemDetail by remember { mutableStateOf<Pair<String, MangaLoadFailure>?>(null) }
    var managingInstalled by remember { mutableStateOf<MangaExtension.Installed?>(null) }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    val api = remember { MangaExtensionApi() }
    var isScanningRecommendations by remember { mutableStateOf(false) }
    var scannedStoreName by remember { mutableStateOf<String?>(null) }
    var recommendedExtensions by remember { mutableStateOf<List<RecommendedExtension>>(emptyList()) }
    var recommendationSummary by remember { mutableStateOf<String?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    val storeScanner = remember {
        runCatching {
            ExtensionStoreScanner.create(
                context = Injekt.get<Application>(),
                networkHelper = Injekt.get<NetworkHelper>(),
            )
        }.getOrNull()
    }

    DisposableEffect(Unit) {
        onDispose {
            scanJob?.cancel()
            scanJob = null
        }
    }

    fun cancelRecommendationScan() {
        scanJob?.cancel()
        scanJob = null
        isScanningRecommendations = false
    }

    fun dismissRecommendations() {
        cancelRecommendationScan()
        scannedStoreName = null
        recommendedExtensions = emptyList()
        recommendationSummary = null
    }

    fun scanMangaRecommendations(targetRepoUrl: String? = null, storeLabel: String? = null) {
        val scanner = storeScanner ?: return
        cancelRecommendationScan()
        scanJob = scope.launch {
            isScanningRecommendations = true
            scannedStoreName = storeLabel
            recommendedExtensions = emptyList()
            recommendationSummary = null
            try {
                val currentAvailable = manager.availableExtensionsFlow.value
                val targetAvailable = if (targetRepoUrl != null) {
                    currentAvailable.filter { it.repoUrl == targetRepoUrl }
                } else {
                    currentAvailable
                }
                val installedPkgs = manager.versions.value.keys
                val enabledLanguages = runCatching { preferences.mangaLanguages().get() }
                    .getOrDefault(emptySet())
                val showNsfw = runCatching { preferences.showNsfwSource().get() }
                    .getOrDefault(true)
                val manualStats = runCatching { preferences.getMangaSourceSelectionStats() }
                    .getOrDefault(emptyMap())
                val usageStats = AdaptiveSourceRanker.mergeUsageStats(emptyList(), manualStats)

                val results = scanner.scan(
                    candidates = targetAvailable.map { it.toCandidate() },
                    installedPkgNames = installedPkgs,
                    enabledLanguages = enabledLanguages,
                    showNsfwSource = showNsfw,
                    supportsLibVersion = MangaExtensionLoader::supportsLibraryVersion,
                    latestSupportedLibVersion = MangaExtensionLoader.LIB_VERSION_MAX,
                    usageStats = usageStats,
                )
                isScanningRecommendations = false
                recommendedExtensions = results
                recommendationSummary = formatRecommendationSummary(results)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                isScanningRecommendations = false
                recommendationSummary = "Could not scan extensions right now."
            }
        }
    }

    fun perform(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        errorMessage = null
        successMessage = null
        scope.launch {
            try {
                action()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                errorMessage = formatAddRepoError(
                    e,
                    fallback = "Could not complete action. Check repository, package version and signing certificate.",
                )
            } finally {
                busy = false
            }
        }
    }

    suspend fun saveAndApproveRepo(repo: ExtensionRepo) {
        require(repoBase("${repo.baseUrl}/index.min.json") == repo.baseUrl) {
            INVALID_MANGA_REPO_URL_MESSAGE
        }
        val normalizedFingerprint = normalizeSigningKeyFingerprint(repo.signingKeyFingerprint)
            ?: throw IllegalArgumentException("Repository signing key fingerprint is invalid.")
        val normalizedRepo = repo.copy(signingKeyFingerprint = normalizedFingerprint)
        val existingByFingerprint = repos.getRepoBySigningKeyFingerprint(normalizedRepo.signingKeyFingerprint)
        if (existingByFingerprint != null && existingByFingerprint.baseUrl != normalizedRepo.baseUrl) {
            throw IllegalStateException(
                "A repository with the same signing key fingerprint already exists (${existingByFingerprint.name}).",
            )
        }
        val previous = repos.getRepo(normalizedRepo.baseUrl)
        if (previous == null) {
            repos.insertRepo(
                normalizedRepo.baseUrl,
                normalizedRepo.name,
                normalizedRepo.shortName,
                normalizedRepo.website,
                normalizedRepo.signingKeyFingerprint,
            )
        } else if (previous != normalizedRepo) {
            if (!previous.signingKeyFingerprint.equals(normalizedRepo.signingKeyFingerprint, ignoreCase = true)) {
                manager.approveRepo(previous, false)
            }
            // Delete + insert avoids the WHERE base_url = base_url tautology in extension_repos.sq upsert.
            repos.deleteRepo(previous.baseUrl)
            repos.insertRepo(
                normalizedRepo.baseUrl,
                normalizedRepo.name,
                normalizedRepo.shortName,
                normalizedRepo.website,
                normalizedRepo.signingKeyFingerprint,
            )
        }
        manager.approveRepo(normalizedRepo, true)
    }

    suspend fun refresh() {
        val failures = manager.findAvailableExtensions()
        if (failures > 0) errorMessage = "Could not load $failures repositories. Refresh to retry."
    }

    fun addRepo(rawUrl: String) {
        if (isAddingRepo) return
        if (repoBase(rawUrl) == null) {
            addRepoError = INVALID_MANGA_REPO_URL_MESSAGE
            return
        }
        isAddingRepo = true
        addRepoError = null
        errorMessage = null
        successMessage = null
        scope.launch {
            try {
                val repo = resolveMangaExtensionRepo(
                    rawUrl = rawUrl,
                    fetchRepoDetails = { base -> Injekt.get<ExtensionRepoService>().fetchRepoDetails(base) },
                    verifyIndexReachable = { base -> api.verifyIndexReachable(base) },
                    fetchDirectIndexV2Store = { base -> api.fetchDirectIndexV2Store(base) },
                )
                saveAndApproveRepo(repo)
                showAddRepoDialog = false
                addRepoError = null
                refresh()
                section = 1
                language = ""
                successMessage = "Repository added successfully."
                scanMangaRecommendations(targetRepoUrl = repo.baseUrl, storeLabel = repo.name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                addRepoError = formatAddRepoError(e)
            } finally {
                isAddingRepo = false
            }
        }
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
    val filteredInstalled = installed.filter {
        (language.isEmpty() || language in it.languages()) &&
            (it.name.contains(query, true) || it.pkgName.contains(query, true))
    }.sortedBy { formatExtensionDisplayName(it.name, it.pkgName).lowercase() }
    val filteredUntrusted = unknown.filter {
        language.isEmpty() && (it.name.contains(query, true) || it.pkgName.contains(query, true))
    }.sortedBy { formatExtensionDisplayName(it.name, it.pkgName).lowercase() }
    val availableByPkg = remember(available) { available.associateBy { it.pkgName } }
    val filteredAvailable = available.filterNot { it.pkgName in versions }.filter {
        (language.isEmpty() || language in it.languages()) &&
            (it.name.contains(query, true) || it.pkgName.contains(query, true))
    }.sortedBy { formatExtensionDisplayName(it.name, it.pkgName).lowercase() }
    val filteredUpdates = updates.filter {
        (language.isEmpty() || language in it.languages()) &&
            (it.name.contains(query, true) || it.pkgName.contains(query, true))
    }.sortedBy { formatExtensionDisplayName(it.name, it.pkgName).lowercase() }
    val problems = blocked.filterKeys { pkg ->
        language.isEmpty() && (pkg.contains(query, true) || formatExtensionDisplayName(pkg).contains(query, true))
    }

    fun install(ext: MangaExtension.Available) = perform {
        installing = ext.pkgName
        try {
            if (!context.packageManager.canRequestPackageInstalls()) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
                errorMessage = "Return here and tap again after allowing Android installation."
            } else {
                context.startActivity(manager.installer(ext))
            }
        } finally {
            installing = null
        }
    }

    fun uninstall(pkg: String) = perform {
        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
    }

    Scaffold(
        containerColor = colors.canvas,
        topBar = {
            HubBar(navigateUp, searching, {
                searching = !searching
                if (!searching) query = ""
            }, {
                addRepoError = null
                showAddRepoDialog = true
            }, {
                perform {
                    manager.refresh()
                    refresh()
                }
            })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            mediaTabs()
            HubSections(section, updates.size) {
                section = it
                language = ""
            }
            HubSearch(searching || section == 1, query) { query = it }
            if (section != 3) HubLanguages(languages, language) { language = it }
            val isCurrentTabEmpty = when (section) {
                0 -> installed.isEmpty() && unknown.isEmpty() && problems.isEmpty()
                1 -> available.isEmpty()
                2 -> updates.isEmpty()
                3 -> repositories.isEmpty()
                else -> false
            }
            if ((busy || !ready) && !isCurrentTabEmpty) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = colors.accent,
                    trackColor = colors.divider,
                )
            }
            if (scanError) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
                    color = colors.surface,
                    shape = shapes.card,
                    border = BorderStroke(1.dp, CinematicTokens.Error.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = CinematicTokens.Error)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Package discovery failed. Refresh to retry.",
                            style = CinematicTokens.BodySmallStyle.copy(color = colors.textPrimary),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
                    color = colors.surface,
                    shape = shapes.card,
                    border = BorderStroke(1.dp, CinematicTokens.Error.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = CinematicTokens.Error)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = errorMessage.orEmpty(),
                            style = CinematicTokens.BodySmallStyle.copy(color = colors.textPrimary),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { errorMessage = null },
                            modifier = Modifier.sizeIn(
                                minWidth = CinematicTokens.ControlTouchTarget,
                                minHeight = CinematicTokens.ControlTouchTarget,
                            ),
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = colors.textSecondary,
                            )
                        }
                    }
                }
            }
            if (!successMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
                    color = colors.surface,
                    shape = shapes.card,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = colors.accent)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = successMessage.orEmpty(),
                            style = CinematicTokens.BodySmallStyle.copy(color = colors.textPrimary),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { successMessage = null },
                            modifier = Modifier.sizeIn(
                                minWidth = CinematicTokens.ControlTouchTarget,
                                minHeight = CinematicTokens.ControlTouchTarget,
                            ),
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = colors.textSecondary,
                            )
                        }
                    }
                }
            }

            if ((busy || !ready) && isCurrentTabEmpty && section != 3) {
                ListRowsLoadingSkeleton(
                    contentPadding = PaddingValues(
                        horizontal = CinematicTokens.OuterMarginPhone,
                        vertical = 14.dp,
                    ),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = CinematicTokens.OuterMarginPhone,
                        vertical = 14.dp,
                    ),
                    verticalArrangement = if (section == 3) Arrangement.spacedBy(12.dp) else Arrangement.Top,
                ) {
                    when (section) {
                        3 -> {
                            item(key = "configured_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Configured Repositories (${repositories.size})",
                                        style = CinematicTokens.TitleMediumStyle.copy(
                                            color = colors.textPrimary,
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                    CinematicPrimaryButton(
                                        text = "Add Repo",
                                        icon = Icons.Default.Add,
                                        onClick = {
                                            addRepoError = null
                                            showAddRepoDialog = true
                                        },
                                        modifier = Modifier.heightIn(min = CinematicTokens.ControlTouchTarget),
                                    )
                                }
                            }
                            if (repositories.isEmpty()) {
                                item(key = "repos_empty_state") {
                                    CinematicSurface(
                                        modifier = Modifier.fillMaxWidth(),
                                        backgroundColor = colors.surface,
                                        shape = shapes.card,
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Text(
                                                text = "No extension repositories configured.",
                                                style = CinematicTokens.BodyMediumStyle.copy(
                                                    color = colors.textPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text =
                                                "Add a Mihon/Tachiyomi-compatible extension repository URL (HTTPS) " +
                                                    "to discover and install community manga extensions.",
                                                style = CinematicTokens.BodySmallStyle.copy(
                                                    color = colors.textSecondary,
                                                ),
                                            )
                                            Spacer(Modifier.height(12.dp))
                                            CinematicSecondaryButton(
                                                text = "Add Repo",
                                                modifier = Modifier.heightIn(min = CinematicTokens.ControlTouchTarget),
                                                onClick = {
                                                    addRepoError = null
                                                    showAddRepoDialog = true
                                                },
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(
                                    items = repositories.filter {
                                        it.name.contains(query, true) || it.baseUrl.contains(query, true)
                                    },
                                    key = { it.baseUrl },
                                ) { repo ->
                                    CinematicSurface(
                                        modifier = Modifier.fillMaxWidth(),
                                        backgroundColor = colors.surface,
                                        shape = shapes.card,
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = repo.name,
                                                    style = CinematicTokens.BodyMediumStyle.copy(
                                                        color = colors.textPrimary,
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                )
                                                if (!manager.approved(repo)) {
                                                    Text(
                                                        text = "Repository not approved",
                                                        style = CinematicTokens.BodySmallStyle.copy(
                                                            color = colors.accent,
                                                        ),
                                                    )
                                                }
                                                diagnostics[repo.baseUrl]?.let {
                                                    Text(
                                                        text =
                                                        "${it.format} · ${it.acceptedCount} accepted · " +
                                                            "${it.unsupportedApiCount} unsupported API · " +
                                                            "${it.contentRestrictedCount} restricted",
                                                        style = CinematicTokens.BodySmallStyle.copy(
                                                            color = colors.textSecondary,
                                                        ),
                                                    )
                                                }
                                                Text(
                                                    text = repo.baseUrl,
                                                    style = CinematicTokens.BodySmallStyle.copy(
                                                        color = colors.textSecondary,
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (!manager.approved(repo)) {
                                                    Box(
                                                        modifier = Modifier
                                                            .heightIn(min = CinematicTokens.ControlTouchTarget)
                                                            .clickable { review = repo }
                                                            .padding(end = 12.dp),
                                                        contentAlignment = Alignment.CenterStart,
                                                    ) {
                                                        Text(
                                                            text = "Approve repository",
                                                            style = CinematicTokens.BodyMediumStyle.copy(
                                                                color = colors.accent,
                                                                fontWeight = FontWeight.SemiBold,
                                                            ),
                                                        )
                                                    }
                                                }
                                            }
                                            IconButton(
                                                onClick = { removing = repo },
                                                modifier = Modifier.sizeIn(
                                                    minWidth = CinematicTokens.ControlTouchTarget,
                                                    minHeight = CinematicTokens.ControlTouchTarget,
                                                ),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Delete,
                                                    contentDescription = "Remove repository",
                                                    tint = CinematicTokens.Error,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        0 -> {
                            if (filteredUntrusted.isNotEmpty()) {
                                item(key = "manga_untrusted_review_banner") {
                                    HubUntrustedBanner(
                                        count = filteredUntrusted.size,
                                        onReview = { filteredUntrusted.firstOrNull()?.let { trust = it } },
                                    )
                                }
                            }

                            if (ready &&
                                !busy &&
                                filteredInstalled.isEmpty() &&
                                filteredUntrusted.isEmpty() &&
                                problems.isEmpty()
                            ) {
                                item {
                                    HubEmpty(0, query.isNotBlank() || language.isNotEmpty()) {
                                        section = 1
                                        language = ""
                                    }
                                }
                            } else {
                                items(filteredInstalled, key = { "installed_${it.pkgName}" }) { ext ->
                                    val update = updates.find { it.pkgName == ext.pkgName }
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        HubRow(
                                            name = formatExtensionDisplayName(ext.name, ext.pkgName),
                                            subtitle = "v${ext.versionName}, ${ext.lang.uppercase()}, Trusted",
                                            onClick = { managingInstalled = ext },
                                        ) {
                                            if (update != null) {
                                                Surface(
                                                    onClick = { install(update) },
                                                    enabled = !busy,
                                                    color = colors.accent,
                                                    shape = shapes.small,
                                                    shadowElevation = 0.dp,
                                                    modifier = Modifier.heightIn(min = 36.dp),
                                                ) {
                                                    Text(
                                                        text = "Update ${update.versionName}",
                                                        style = CinematicTokens.LabelTagStyle.copy(
                                                            color = colors.onAccent,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontFeatureSettings = "tnum",
                                                        ),
                                                        modifier = Modifier.padding(
                                                            horizontal = 10.dp,
                                                            vertical = 6.dp,
                                                        ),
                                                    )
                                                }
                                                Spacer(Modifier.width(6.dp))
                                            }
                                            Switch(
                                                checked = true,
                                                onCheckedChange = { manager.enable(ext.pkgName, false) },
                                                colors = cinematicSwitchColors(),
                                            )
                                            HubPackageActions(
                                                settings = { openAppSettings(context, ext.pkgName) },
                                                uninstall = { uninstall(ext.pkgName) },
                                            )
                                        }
                                        if (ext.sources.size > 1) {
                                            ext.sources.forEach { source ->
                                                val enabled = source.id.toString() !in disabled
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = CinematicTokens.ControlTouchTarget)
                                                        .padding(start = 12.dp, bottom = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = source.name,
                                                            style = CinematicTokens.BodyMediumStyle.copy(
                                                                color = colors.textPrimary,
                                                            ),
                                                        )
                                                        Text(
                                                            text = "${source.lang.uppercase()} • ${source.id}",
                                                            style = CinematicTokens.LabelTagStyle.copy(
                                                                color = colors.textSecondary,
                                                                fontFeatureSettings = "tnum",
                                                            ),
                                                        )
                                                    }
                                                    Switch(
                                                        checked = enabled,
                                                        onCheckedChange = { enable ->
                                                            scope.launch {
                                                                Injekt.get<ToggleMangaSource>()
                                                                    .await(source.id, enable)
                                                            }
                                                        },
                                                        colors = cinematicSwitchColors(),
                                                    )
                                                }
                                            }
                                        }
                                        HorizontalDivider(color = colors.divider)
                                    }
                                }

                                items(filteredUntrusted, key = { "untrusted_${it.pkgName}" }) { ext ->
                                    HubUntrustedRow(
                                        name = formatExtensionDisplayName(ext.name, ext.pkgName),
                                        versionName = ext.versionName,
                                        onTrust = { trust = ext },
                                        onUninstall = { uninstall(ext.pkgName) },
                                    )
                                }

                                items(problems.keys.sorted(), key = { "blocked_$it" }) { pkg ->
                                    val failure = problems.getValue(pkg)
                                    val displayName = formatExtensionDisplayName(pkg)
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        HubRow(
                                            name = displayName,
                                            subtitle = failure.categoryLabel,
                                            warning = true,
                                            singleLineSubtitle = true,
                                            onClick = { problemDetail = pkg to failure },
                                        ) {
                                            if (failure is MangaLoadFailure.ExtensionDisabled && !failure.bySystem) {
                                                Box(
                                                    modifier = Modifier
                                                        .heightIn(min = CinematicTokens.ControlTouchTarget)
                                                        .clickable { manager.enable(pkg, true) }
                                                        .padding(horizontal = 8.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = "Enable",
                                                        style = CinematicTokens.BodyMediumStyle.copy(
                                                            color = colors.accent,
                                                            fontWeight = FontWeight.SemiBold,
                                                        ),
                                                    )
                                                }
                                            }
                                            HubPackageActions(
                                                settings = { openAppSettings(context, pkg) },
                                                uninstall = { uninstall(pkg) },
                                            )
                                        }
                                        HorizontalDivider(color = colors.divider)
                                    }
                                }
                            }
                        }
                        1 -> {
                            if (available.isNotEmpty()) {
                                item(key = "manga_suggest_best_row") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 10.dp),
                                        horizontalArrangement = Arrangement.Start,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        SuggestBestChip(
                                            hasRecommendations = recommendedExtensions.isNotEmpty(),
                                            isScanning = isScanningRecommendations,
                                            onClick = { scanMangaRecommendations() },
                                        )
                                    }
                                }
                            }
                            if (isScanningRecommendations ||
                                recommendedExtensions.isNotEmpty() ||
                                !recommendationSummary.isNullOrBlank()
                            ) {
                                item(key = "manga_store_recommendations_card") {
                                    StoreRecommendationsCard(
                                        title = scannedStoreName?.let { "Recommended from $it" }
                                            ?: "Recommended extensions",
                                        scanningMessage = "Scanning store for top content, quality & stability…",
                                        isScanning = isScanningRecommendations,
                                        summary = recommendationSummary,
                                        recommendations = recommendedExtensions,
                                        actionStateFor = { pkgName ->
                                            val ext = availableByPkg[pkgName]
                                            when {
                                                pkgName in versions -> RecommendationActionState.Installed
                                                ext != null &&
                                                    !MangaExtensionLoader.supportsLibraryVersion(
                                                        ext.libVersion,
                                                    ) ->
                                                    RecommendationActionState.Incompatible
                                                installing == pkgName -> RecommendationActionState.Installing()
                                                else -> RecommendationActionState.Idle
                                            }
                                        },
                                        onInstall = { rec ->
                                            availableByPkg[rec.candidate.pkgName]?.let(::install)
                                        },
                                        onCancel = ::cancelRecommendationScan,
                                        onDismiss = ::dismissRecommendations,
                                        onRescan = { scanMangaRecommendations() },
                                        installEnabled = !busy,
                                    )
                                }
                            }
                            if (ready && !busy && filteredAvailable.isEmpty()) {
                                item {
                                    HubEmpty(1, query.isNotBlank() || language.isNotEmpty()) {
                                        section = 3
                                        language = ""
                                    }
                                }
                            } else {
                                items(filteredAvailable, key = { "available_${it.pkgName}" }) { ext ->
                                    val repo = repositories.find { it.baseUrl == ext.repoUrl }
                                    val subtitle = buildString {
                                        append("v${ext.versionName}, ${ext.lang.uppercase()}")
                                        repo?.name?.takeIf { it.isNotBlank() }?.let { append(" • $it") }
                                    }
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        HubRow(
                                            name = formatExtensionDisplayName(ext.name, ext.pkgName),
                                            subtitle = subtitle,
                                        ) {
                                            HubInstall("Install", installing == ext.pkgName, !busy) { install(ext) }
                                        }
                                        HorizontalDivider(color = colors.divider)
                                    }
                                }
                            }
                        }
                        else -> {
                            item(key = "updates_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Pending Updates (${filteredUpdates.size})",
                                        style = CinematicTokens.TitleMediumStyle.copy(
                                            color = colors.textPrimary,
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                }
                            }
                            if (ready && !busy && filteredUpdates.isEmpty()) {
                                item {
                                    HubEmpty(2, query.isNotBlank() || language.isNotEmpty()) {}
                                }
                            } else {
                                items(filteredUpdates, key = { "update_${it.pkgName}" }) { ext ->
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        HubRow(
                                            name = formatExtensionDisplayName(ext.name, ext.pkgName),
                                            subtitle = "v${ext.versionName} • New update available",
                                        ) {
                                            HubInstall("Update", installing == ext.pkgName, !busy) { install(ext) }
                                        }
                                        HorizontalDivider(color = colors.divider)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    problemDetail?.let { (pkg, failure) ->
        KineticDialog(
            onDismissRequest = { problemDetail = null },
            title = formatExtensionDisplayName(pkg),
            message = "${failure.userMessage}\n\nPackage: $pkg",
            confirmText = "Revoke trust",
            isDestructive = true,
            onConfirm = {
                problemDetail = null
                manager.revoke(pkg)
            },
            dismissText = "Close",
        )
    }
    managingInstalled?.let { ext ->
        KineticDialog(
            onDismissRequest = { managingInstalled = null },
            title = formatExtensionDisplayName(ext.name, ext.pkgName),
            message = "v${ext.versionName} (${ext.lang.uppercase()})\nPackage: ${ext.pkgName}",
            confirmText = "Revoke trust",
            isDestructive = true,
            onConfirm = {
                managingInstalled = null
                manager.revoke(ext.pkgName)
            },
            dismissText = "Close",
        )
    }
    removing?.let { repo ->
        KineticDialog(
            onDismissRequest = { removing = null },
            title = "Remove repository?",
            message = "Remove ${repo.name}? Installed extensions will remain until uninstalled.",
            confirmText = "Remove",
            isDestructive = true,
            onConfirm = {
                removing = null
                dismissRecommendations()
                perform {
                    manager.approveRepo(repo, false)
                    repos.deleteRepo(repo.baseUrl)
                    refresh()
                }
            },
        )
    }
    if (showAddRepoDialog) {
        AddMangaRepositoryDialog(
            isAdding = isAddingRepo,
            externalError = addRepoError,
            onClearError = { addRepoError = null },
            onDismiss = {
                if (!isAddingRepo) {
                    showAddRepoDialog = false
                    addRepoError = null
                }
            },
            onConfirm = { url -> addRepo(url) },
        )
    }

    review?.let { repo ->
        KineticDialog(
            onDismissRequest = { review = null },
            title = "Approve repository?",
            message =
            "${repo.name}\n${repo.baseUrl}\nSHA-256\n${repo.signingKeyFingerprint}\nVerify this key " +
                "independently. Only add authorized catalogues. Each installed build requires separate trust.",
            confirmText = "Approve",
            onConfirm = {
                review = null
                perform {
                    saveAndApproveRepo(repo)
                    refresh()
                    section = 1
                    language = ""
                    successMessage = "Repository added successfully."
                    scanMangaRecommendations(targetRepoUrl = repo.baseUrl, storeLabel = repo.name)
                }
            },
        )
    }
    trust?.let { ext ->
        HubTrust(
            name = formatExtensionDisplayName(ext.name, ext.pkgName),
            pkg = ext.pkgName,
            version = ext.versionName,
            signature = ext.signatureHash,
            dismiss = { trust = null },
        ) {
            manager.trust(ext)
            trust = null
        }
    }
}

private fun MangaExtension.languages(): List<String> = when (this) {
    is MangaExtension.Installed -> sources.map { it.lang }
    is MangaExtension.Available -> sources.map { it.lang }.ifEmpty { listOf(lang) }
    is MangaExtension.Untrusted -> emptyList()
}

@Composable
private fun AddMangaRepositoryDialog(
    isAdding: Boolean,
    externalError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val colors = CinematicTheme.colors
    var url by rememberSaveable { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val displayError = localError ?: externalError

    KineticDialog(
        onDismissRequest = onDismiss,
        title = "Add Extension Repository",
        icon = Icons.Default.Add,
        confirmText = if (isAdding) "Adding..." else "Add",
        confirmEnabled = !isAdding,
        onConfirm = {
            if (isAdding) return@KineticDialog
            val trimmed = url.trim()
            if (repoBase(trimmed) != null) {
                localError = null
                onConfirm(trimmed)
            } else {
                localError = INVALID_MANGA_REPO_URL_MESSAGE
            }
        },
        dismissText = "Cancel",
        onDismiss = onDismiss,
        content = {
            Column {
                Text(
                    text = "Enter the repository index URL (must start with https://).",
                    style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        localError = null
                        onClearError()
                    },
                    label = { Text("Repository Index URL") },
                    placeholder = { Text("https://.../index.min.json or index.pb") },
                    isError = displayError != null,
                    enabled = !isAdding,
                    singleLine = true,
                    colors = cinematicOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isAdding) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = colors.accent,
                        trackColor = colors.divider,
                    )
                }
                if (!displayError.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = displayError,
                        color = CinematicTokens.Error,
                        style = CinematicTokens.BodySmallStyle,
                    )
                }
            }
        },
    )
}

private fun formatAddRepoError(
    error: Throwable,
    fallback: String = "Could not add repository. Check the URL and your connection.",
): String = when (error) {
    is UnknownHostException -> "Could not reach repository host. Check the URL and your connection."
    is SocketTimeoutException -> "Connection timed out while loading repository."
    is SSLException -> "Secure HTTPS connection failed for this repository."
    is HttpException -> "Repository returned HTTP ${error.code}. Check that the URL hosts index.min.json or index.pb."
    else -> error.message?.trim()?.takeIf { it.isNotBlank() } ?: fallback
}
