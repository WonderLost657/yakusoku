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

import android.app.Application
import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.domain.source.anime.interactor.ToggleAnimeSource
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.InstallStep
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.anime.util.AnimeExtensionLoader
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.ui.browse.extension.recommender.ExtensionStoreScanner
import eu.kanade.tachiyomi.ui.browse.extension.recommender.RecommendedExtension
import eu.kanade.tachiyomi.ui.browse.extension.recommender.formatRecommendationSummary
import eu.kanade.tachiyomi.ui.browse.extension.recommender.toCandidate
import eu.kanade.tachiyomi.ui.entries.AdaptiveSourceRanker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mihon.domain.extension.anime.interactor.AddAnimeExtensionStore
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import mihon.domain.extension.anime.interactor.RemoveAnimeExtensionStore
import mihon.domain.extension.anime.interactor.UpdateAnimeExtensionStores
import mihon.domain.extension.anime.model.AnimeExtensionStore
import tachiyomi.domain.ytie.repository.YtieEventRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Immutable
data class ExtensionHubState(
    val selectedTab: Int = 0,
    val isLoading: Boolean = false,
    val repositories: List<AnimeExtensionStore> = emptyList(),
    val installedExtensions: List<AnimeExtension.Installed> = emptyList(),
    val untrustedExtensions: List<AnimeExtension.Untrusted> = emptyList(),
    val availableExtensions: List<AnimeExtension.Available> = emptyList(),
    val disabledSources: Set<String> = emptySet(),
    val installSteps: Map<String, InstallStep> = emptyMap(),
    val isScanningRecommendations: Boolean = false,
    val scannedStoreName: String? = null,
    val recommendedExtensions: List<RecommendedExtension> = emptyList(),
    val recommendationSummary: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
)

class ExtensionHubScreenModel(
    private val extensionManager: AnimeExtensionManager = Injekt.get(),
    private val getAnimeExtensionStores: GetAnimeExtensionStores = Injekt.get(),
    private val addAnimeExtensionStore: AddAnimeExtensionStore = Injekt.get(),
    private val removeAnimeExtensionStore: RemoveAnimeExtensionStore = Injekt.get(),
    private val updateAnimeExtensionStores: UpdateAnimeExtensionStores = Injekt.get(),
    private val sourcePreferences: SourcePreferences = Injekt.get(),
    private val toggleAnimeSource: ToggleAnimeSource = ToggleAnimeSource(sourcePreferences),
    private val storeScanner: ExtensionStoreScanner? = runCatching {
        ExtensionStoreScanner.create(
            context = Injekt.get<Application>(),
            networkHelper = Injekt.get<NetworkHelper>(),
        )
    }.getOrNull(),
    private val ytieEventRepository: YtieEventRepository? = runCatching {
        Injekt.get<YtieEventRepository>()
    }.getOrNull(),
    private val scanDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : StateScreenModel<ExtensionHubState>(ExtensionHubState()) {

    private var recommendationScanJob: Job? = null

    init {
        observeStores()
        observeExtensions()
        refresh()
    }

    private fun observeStores() {
        screenModelScope.launch {
            getAnimeExtensionStores.subscribe()
                .collectLatest { stores ->
                    mutableState.update { it.copy(repositories = stores) }
                }
        }
    }

    private fun observeExtensions() {
        screenModelScope.launch {
            extensionManager.installedExtensionsFlow
                .collectLatest { installed ->
                    mutableState.update { it.copy(installedExtensions = installed) }
                }
        }
        screenModelScope.launch {
            extensionManager.untrustedExtensionsFlow
                .collectLatest { untrusted ->
                    mutableState.update { it.copy(untrustedExtensions = untrusted) }
                }
        }
        screenModelScope.launch {
            extensionManager.availableExtensionsFlow
                .collectLatest { available ->
                    mutableState.update { it.copy(availableExtensions = available) }
                }
        }
        screenModelScope.launch {
            sourcePreferences.disabledAnimeSources().changes()
                .collectLatest { disabled ->
                    mutableState.update { it.copy(disabledSources = disabled) }
                }
        }
    }

    fun selectTab(index: Int) {
        mutableState.update { it.copy(selectedTab = index, errorMessage = null, successMessage = null) }
    }

    fun dismissMessages() {
        mutableState.update { it.copy(errorMessage = null, successMessage = null) }
    }

    fun refresh() {
        screenModelScope.launch {
            mutableState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                updateAnimeExtensionStores()
                extensionManager.findAvailableExtensions()
                mutableState.update { it.copy(isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(isLoading = false, errorMessage = e.message) }
            }
        }
    }

    fun toggleExtension(extension: AnimeExtension.Installed, enable: Boolean) {
        val sourceIds = extension.sources.map { it.id }
        toggleAnimeSource.await(sourceIds, enable)
    }

    fun toggleSource(sourceId: Long, enable: Boolean) {
        toggleAnimeSource.await(sourceId, enable)
    }

    fun addRepository(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            mutableState.update { it.copy(errorMessage = "Repository URL cannot be empty.") }
            return
        }
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            mutableState.update { it.copy(errorMessage = "Repository URL must use HTTPS.") }
            return
        }

        screenModelScope.launch {
            mutableState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val result = addAnimeExtensionStore(trimmed)
                result.getOrThrow()
                updateAnimeExtensionStores()
                extensionManager.findAvailableExtensions()
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        selectedTab = 1,
                        successMessage = "Repository added successfully.",
                    )
                }
                scanStoreRecommendations(storeUrl = trimmed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: "Failed to add repository.")
                }
            }
        }
    }

    fun scanStoreRecommendations(storeUrl: String) {
        val storeName = state.value.repositories
            .firstOrNull { it.indexUrl.equals(storeUrl, ignoreCase = true) }
            ?.name
            ?.takeIf { it.isNotBlank() }
        launchRecommendationScan(targetStoreUrl = storeUrl, storeLabel = storeName)
    }

    fun scanAllStoresForRecommendations() {
        launchRecommendationScan(targetStoreUrl = null, storeLabel = null)
    }

    fun cancelRecommendationScan() {
        recommendationScanJob?.cancel()
        recommendationScanJob = null
        mutableState.update { it.copy(isScanningRecommendations = false) }
    }

    fun dismissRecommendations() {
        recommendationScanJob?.cancel()
        recommendationScanJob = null
        mutableState.update {
            it.copy(
                isScanningRecommendations = false,
                scannedStoreName = null,
                recommendedExtensions = emptyList(),
                recommendationSummary = null,
            )
        }
    }

    private fun launchRecommendationScan(targetStoreUrl: String?, storeLabel: String?) {
        val scanner = storeScanner ?: return
        recommendationScanJob?.cancel()
        recommendationScanJob = screenModelScope.launch(scanDispatcher) {
            mutableState.update {
                it.copy(
                    isScanningRecommendations = true,
                    scannedStoreName = storeLabel,
                    recommendedExtensions = emptyList(),
                    recommendationSummary = null,
                )
            }
            try {
                val currentAvailable = extensionManager.availableExtensionsFlow.value
                    .ifEmpty { state.value.availableExtensions }
                val targetAvailable = if (targetStoreUrl != null) {
                    currentAvailable.filter {
                        it.store.indexUrl.equals(targetStoreUrl, ignoreCase = true)
                    }
                } else {
                    currentAvailable
                }
                val resolvedStoreName = storeLabel
                    ?: targetAvailable.firstOrNull()?.store?.name?.takeIf { targetStoreUrl != null && it.isNotBlank() }
                val currentInstalled = extensionManager.installedExtensionsFlow.value
                    .ifEmpty { state.value.installedExtensions }
                val installedPkgs = currentInstalled.map { it.pkgName }.toSet()
                val enabledLanguages = runCatching { sourcePreferences.enabledLanguages().get() }
                    .getOrDefault(emptySet())
                val showNsfw = runCatching { sourcePreferences.showNsfwSource().get() }
                    .getOrDefault(true)
                val sessionStats = try {
                    ytieEventRepository?.getSuccessfulSourceUsageStats().orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                val manualStats = runCatching { sourcePreferences.getAnimeSourceSelectionStats() }
                    .getOrDefault(emptyMap())
                val usageStats = AdaptiveSourceRanker.mergeUsageStats(sessionStats, manualStats)
                val qualityStats = try {
                    ytieEventRepository?.getSourceQualityStats().orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyMap()
                }

                val results = scanner.scan(
                    candidates = targetAvailable.map { it.toCandidate() },
                    installedPkgNames = installedPkgs,
                    enabledLanguages = enabledLanguages,
                    showNsfwSource = showNsfw,
                    supportsLibVersion = AnimeExtensionLoader::supportsLibraryVersion,
                    latestSupportedLibVersion = LATEST_ANIME_LIB_VERSION,
                    usageStats = usageStats,
                    sourceQualityStats = qualityStats,
                )
                mutableState.update {
                    it.copy(
                        isScanningRecommendations = false,
                        scannedStoreName = resolvedStoreName,
                        recommendedExtensions = results,
                        recommendationSummary = formatRecommendationSummary(results),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(
                        isScanningRecommendations = false,
                        recommendationSummary = "Could not scan extensions right now.",
                    )
                }
            }
        }
    }

    override fun onDispose() {
        recommendationScanJob?.cancel()
        recommendationScanJob = null
        super.onDispose()
    }

    fun removeRepository(indexUrl: String) {
        cancelRecommendationScan()
        screenModelScope.launch {
            mutableState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    scannedStoreName = null,
                    recommendedExtensions = emptyList(),
                    recommendationSummary = null,
                )
            }
            try {
                removeAnimeExtensionStore(indexUrl)
                updateAnimeExtensionStores()
                extensionManager.findAvailableExtensions()
                mutableState.update { it.copy(isLoading = false, successMessage = "Repository removed.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(isLoading = false, errorMessage = e.message) }
            }
        }
    }

    fun trustExtension(extension: AnimeExtension.Untrusted) {
        screenModelScope.launch {
            try {
                extensionManager.trust(extension)
                mutableState.update { it.copy(successMessage = "Extension trusted: ${extension.name}") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(errorMessage = "Failed to trust extension: ${e.message}") }
            }
        }
    }

    fun installExtension(extension: AnimeExtension.Available) {
        screenModelScope.launch {
            try {
                extensionManager.installExtension(extension).collectLatest { step ->
                    mutableState.update {
                        it.copy(
                            installSteps = it.installSteps + (extension.pkgName to step),
                            successMessage = if (step == InstallStep.Installed) {
                                "${extension.name} installed. Review its trust status before using its sources."
                            } else {
                                it.successMessage
                            },
                            errorMessage = if (step == InstallStep.Error) {
                                "Failed to install ${extension.name}."
                            } else {
                                it.errorMessage
                            },
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(errorMessage = "Failed to install ${extension.name}: ${e.message}") }
            }
        }
    }

    fun updateExtension(extension: AnimeExtension.Installed) {
        screenModelScope.launch {
            try {
                extensionManager.updateExtension(extension).collectLatest { step ->
                    mutableState.update {
                        it.copy(
                            installSteps = it.installSteps + (extension.pkgName to step),
                            successMessage = if (step == InstallStep.Installed) {
                                "${extension.name} updated."
                            } else {
                                it.successMessage
                            },
                            errorMessage = if (step == InstallStep.Error) {
                                "Failed to update ${extension.name}."
                            } else {
                                it.errorMessage
                            },
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(errorMessage = "Failed to update ${extension.name}: ${e.message}") }
            }
        }
    }

    fun uninstallExtension(extension: AnimeExtension) {
        screenModelScope.launch {
            try {
                extensionManager.uninstallExtension(extension)
                mutableState.update {
                    it.copy(successMessage = "Uninstall request started for ${extension.name}.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(errorMessage = "Failed to uninstall: ${e.message}") }
            }
        }
    }

    companion object {
        private const val LATEST_ANIME_LIB_VERSION = 17.0
    }
}
