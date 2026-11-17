package mihon.data.extension.anime.repository

import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.supervisorScope
import logcat.LogPriority
import mihon.data.extension.anime.service.AnimeExtensionStoreService
import mihon.domain.extension.anime.model.AnimeExtensionStore
import mihon.domain.extension.anime.repository.AnimeExtensionStoreRepository
import tachiyomi.core.common.util.system.logcat
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler

class AnimeExtensionStoreRepositoryImpl(
    private val service: AnimeExtensionStoreService,
    private val handler: AnimeDatabaseHandler,
) : AnimeExtensionStoreRepository {
    override suspend fun insert(indexUrl: String): Result<Unit> {
        return service.fetch(indexUrl).mapCatching { upsert(it) }
    }

    override suspend fun insertFromPreference(indexUrl: String, name: String) {
        handler.await {
            extension_storeQueries.upsert(
                indexUrl = indexUrl,
                name = name,
                badgeLabel = name,
                signingKey = "NO_SIGNING_KEY",
                contactWebsite = indexUrl,
                contactDiscord = null,
                isLegacy = false,
                extensionListUrl = null,
            )
        }
    }

    override suspend fun refreshAll() {
        val stores = handler.awaitList { extension_storeQueries.getAll() }
        val refreshResults = stores.map { store ->
            service.fetch(store.index_url)
                .mapCatching { upsert(it) }
                .onFailure {
                    logcat(LogPriority.ERROR, it) {
                        "Failed to refresh extension store '${store.name} (${store.index_url})'"
                    }
                }
        }
        if (refreshResults.isNotEmpty() && refreshResults.all { it.isFailure }) {
            throw refreshResults.firstNotNullOf { it.exceptionOrNull() }
        }
    }

    private suspend fun upsert(store: AnimeExtensionStore) {
        handler.await {
            extension_storeQueries.upsert(
                indexUrl = store.indexUrl,
                name = store.name,
                badgeLabel = store.badgeLabel,
                signingKey = store.signingKey,
                contactWebsite = store.contact.website,
                contactDiscord = store.contact.discord,
                isLegacy = store.isLegacy,
                extensionListUrl = store.extensionListUrl,
            )
        }
    }

    override suspend fun fetchExtensions(): List<AnimeExtension.Available> {
        val stores = handler.awaitList { extension_storeQueries.getAll(::extensionStoreMapper) }
        if (stores.isEmpty()) return emptyList()

        val results = supervisorScope {
            stores.map { store ->
                async {
                    service.getExtensions(store).onFailure {
                        logcat(LogPriority.ERROR, it) {
                            "Failed to fetch extensions for store '${store.name} (${store.indexUrl})'"
                        }
                    }
                }
            }
                .awaitAll()
        }
        if (results.all { it.isFailure }) {
            throw results.firstNotNullOf { it.exceptionOrNull() }
        }
        return results.flatMap { it.getOrDefault(emptyList()) }
    }

    override suspend fun getAll(): List<AnimeExtensionStore> {
        return handler.awaitList { extension_storeQueries.getAll(::extensionStoreMapper) }
    }

    override fun getAllAsFlow(): Flow<List<AnimeExtensionStore>> {
        return handler.subscribeToList { extension_storeQueries.getAll(::extensionStoreMapper) }
    }

    override fun getCountAsFlow(): Flow<Long> {
        return handler.subscribeToOne { extension_storeQueries.getCount() }
    }

    override suspend fun remove(indexUrl: String) {
        return handler.await { extension_storeQueries.delete(indexUrl) }
    }

    private fun extensionStoreMapper(
        indexUrl: String,
        name: String,
        badgeLabel: String,
        signingKey: String,
        contactWebsite: String,
        contactDiscord: String?,
        isLegacy: Boolean,
        extensionListUrl: String?,
    ): AnimeExtensionStore = AnimeExtensionStore(
        indexUrl = indexUrl,
        name = name,
        badgeLabel = badgeLabel,
        signingKey = signingKey,
        contact = AnimeExtensionStore.Contact(
            website = contactWebsite,
            discord = contactDiscord,
        ),
        isLegacy = isLegacy,
        extensionListUrl = extensionListUrl,
    )
}
