package eu.kanade.domain.feedback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore
import java.util.UUID

/** A persisted account-specific outbox. Neutral records are tombstones, not deletions. */
class FeedbackRepository(
    private val preferences: PreferenceStore,
    private val scheduleSync: () -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    private val onFeedbackToggled: ((target: FeedbackTarget, previous: Reaction, updated: Reaction) -> Unit)? = null,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val deviceId: String = preferences.getString("feedback_device_id").let { pref ->
        pref.get().ifBlank { UUID.randomUUID().toString().also(pref::set) }
    }
    private val mutableState = MutableStateFlow(FeedbackState(document = read("guest")))
    val state: StateFlow<FeedbackState> = mutableState.asStateFlow()
    private fun read(account: String) = preferences.getString("feedback_v1_$account").get().let {
        if (it.isBlank()) FeedbackDocument() else runCatching { json.decodeFromString<FeedbackDocument>(it) }.getOrElse { _ ->
            // Keep the original bytes for recovery rather than silently destroying a damaged outbox.
            preferences.getString("feedback_recovery_$account").set(it)
            FeedbackDocument()
        }
    }
    private fun persist(account: String, doc: FeedbackDocument) {
        preferences.getString("feedback_v1_$account").set(json.encodeToString(doc))
        if (state.value.account == account) mutableState.value = FeedbackState(account,doc)
    }
    @Synchronized fun selectAccount(account: String?) {
        val key = account ?: "guest"
        if (key == state.value.account) return
        mutableState.value = FeedbackState(key, read(key))
        if (key != "guest") scheduleSync()
    }
    @Synchronized fun toggle(target: FeedbackTarget, selected: Reaction, expectedAccount: String = state.value.account) {
        require(target.isValid()) { "Feedback requires a verified or fully scoped content identity" }
        if (state.value.account != expectedAccount) return
        val doc = state.value.document
        val version = maxOf(doc.clock,now()) + 1
        val previous = doc.records[target.key]?.reaction ?: Reaction.NEUTRAL
        val reaction = previous.toggle(selected)
        val record = FeedbackRecord(target.key,target,reaction,version,deviceId,pending = true)
        persist(expectedAccount, doc.copy(clock = version, records = doc.records + (target.key to record)))
        onFeedbackToggled?.invoke(target, previous, reaction)
        if (expectedAccount != "guest" && !target.isManga) scheduleSync()
    }
    @Synchronized fun saveSnapshot(account: String, snapshot: TasteSnapshot) {
        if (state.value.account != account) return
        val doc = state.value.document
        if (doc.snapshot?.copy(version = 0) == snapshot.copy(version = 0)) return
        val version = maxOf(doc.clock,now()) + 1
        persist(account,doc.copy(clock = version,snapshot = snapshot.copy(version = version),snapshotPending = true))
        if (account != "guest") scheduleSync()
    }
    @Synchronized fun applySync(account: String, sent: List<FeedbackRecord>, sentSnapshot: TasteSnapshot?, response: FeedbackSyncResponse) {
        // Account changes never import an in-flight response into another user's state or storage.
        if (account != state.value.account) return
        val doc = state.value.document
        val records = doc.records.toMutableMap()
        var clock = maxOf(doc.clock,response.records.maxOfOrNull { it.version } ?: 0,
            response.models.values.maxOfOrNull { it.version } ?: 0)
        val transmitted = sent.associateBy { it.targetKey }
        response.records.forEach { remote ->
            require(remote.target.isValid() && remote.targetKey == remote.target.key && remote.version >= 0)
            val local = records[remote.targetKey]
            val prior = transmitted[remote.targetKey]
            when {
                local == null -> records[remote.targetKey] = remote.copy(pending = false)
                local.pending && prior != null && local.version != prior.version -> {
                    if (remote.version >= local.version) records[remote.targetKey] = local.copy(version = ++clock)
                }
                local.pending && prior == null -> Unit
                remote.newerThan(local) || remote.version == local.version && remote.deviceId == local.deviceId ->
                    records[remote.targetKey] = remote.copy(pending = false)
            }
        }
        val models = doc.remoteModels.toMutableMap()
        response.models.forEach { (id, snapshot) -> if (snapshot.version >= (models[id]?.version ?: -1)) models[id] = snapshot }
        var snapshot = doc.snapshot
        var snapshotPending = doc.snapshotPending
        val serverModel = models[deviceId]
        if (serverModel != null && snapshot != null) {
            if (snapshotPending && (sentSnapshot == null || snapshot.version != sentSnapshot.version)) {
                if (serverModel.version >= snapshot.version) snapshot = snapshot.copy(version = ++clock)
            } else if (serverModel.version >= snapshot.version) {
                snapshot = serverModel
                snapshotPending = false
            }
        }
        persist(account,doc.copy(clock = clock,records = records,remoteModels = models,
            snapshot = snapshot,snapshotPending = snapshotPending))
    }
    @Synchronized fun markSyncError(account: String, error: String? = null) {
        if (state.value.account == account) mutableState.value = state.value.copy(syncError = true, lastError = error)
    }
}
