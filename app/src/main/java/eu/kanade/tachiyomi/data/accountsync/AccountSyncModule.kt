package eu.kanade.tachiyomi.data.accountsync

import android.content.Context
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.data.behavioursense.BehaviourSenseWorker
import eu.kanade.tachiyomi.data.contentsense.ContentEnrichmentWorker
import eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import okhttp3.HttpUrl.Companion.toHttpUrl
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.ytie.YtieEventRepositoryImpl
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektRegistrar
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get

internal fun InjektRegistrar.registerAccountSync(context: Context) {
    addSingletonFactory { AccountSyncPreferences(get()) }
    addSingletonFactory { FirebaseAccountSyncPolicy(context, get(), get(), get(), get(), get()) }
    addSingletonFactory { SettingsSyncProjection(get(), get(), get(), get(), get(), get(), get()) }
    addSingletonFactory {
        val settings = get<SettingsSyncProjection>()
        val playback = YtieSessionSyncProjection(get<YtieEventRepositoryImpl>())
        val projection = AndroidAccountSyncProjection(LibrarySyncProjection(), settings, playback)
        val store = AccountSyncStore(get(), projection)
        val transport = AccountSyncHttpClient(
            get<NetworkHelper>().client,
            AuthPreferences.DEFAULT_PROD_HOST.toHttpUrl(),
        )
        AccountSyncCoordinator(transport, store, get<FirebaseAccountSyncPolicy>()) { categories ->
            get<TasteRankRecommendationCache>().invalidateAll()
            if (SyncCategory.HISTORY in categories || SyncCategory.TIMELINE in categories) {
                ContentEnrichmentWorker.enqueue(context)
                BehaviourSenseWorker.enqueue(context, delaySeconds = 0L, replace = true)
            }
        }
    }
}

@OptIn(FlowPreview::class)
internal fun observeAccountSyncMutations(context: Context, scope: CoroutineScope) {
    val database = Injekt.get<AnimeDatabaseHandler>()
    val settings = Injekt.get<SettingsSyncProjection>()
    merge(
        database.subscribeToOne { account_syncQueries.basicMutationSignal() }.map {},
        settings.changes(),
    ).debounce(15_000).onEach { AccountSyncWorker.enqueue(context) }.launchIn(scope)
}
