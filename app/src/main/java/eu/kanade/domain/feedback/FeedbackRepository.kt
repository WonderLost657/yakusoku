package eu.kanade.domain.feedback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore
import java.util.UUID

/** Local-first feedback store scoped to the active device profile. */
class FeedbackRepository(
    private val preferences: PreferenceStore,
    private val scheduleSync: () -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    private val onFeedbackToggled: ((target: FeedbackTarget, previous: Reaction, updated: Reaction) -> Unit)? = null,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    val deviceId: String = preferences.getString("feedback_device_id").let { pref ->
        pref.get().ifBlank { UUID.randomUUID().toString().also(pref::set) }
    }
    private val mutableState =
        MutableStateFlow(FeedbackState(account = DEFAULT_ACCOUNT, document = read(DEFAULT_ACCOUNT)))
    val state: StateFlow<FeedbackState> = mutableState.asStateFlow()
    private fun read(account: String): FeedbackDocument {
        val raw = preferences.getString("feedback_v1_$account").get().ifBlank {
            if (account == DEFAULT_ACCOUNT) preferences.getString("feedback_v1_guest").get() else ""
        }
        return if (raw.isBlank()) {
            FeedbackDocument()
        } else {
            runCatching { json.decodeFromString<FeedbackDocument>(raw) }.getOrElse { _ ->
                // Keep the original bytes for recovery rather than silently destroying damaged data.
                preferences.getString("feedback_recovery_$account").set(raw)
                FeedbackDocument()
            }
        }
    }
    private fun persist(account: String, doc: FeedbackDocument) {
        preferences.getString("feedback_v1_$account").set(json.encodeToString(doc))
        if (state.value.account == account) mutableState.value = FeedbackState(account, doc)
    }

    @Synchronized fun selectAccount(account: String?) {
        val key = account ?: DEFAULT_ACCOUNT
        if (key == state.value.account) return
        mutableState.value = FeedbackState(key, read(key))
    }

    @Synchronized fun replaceDocument(document: FeedbackDocument, account: String = state.value.account) {
        persist(account, document)
    }

    @Synchronized fun toggle(
        target: FeedbackTarget,
        selected: Reaction,
        expectedAccount: String = state.value.account,
    ) {
        require(target.isValid()) { "Feedback requires a verified or fully scoped content identity" }
        if (state.value.account != expectedAccount) return
        val doc = state.value.document
        val version = maxOf(doc.clock, now()) + 1
        val previous = doc.records[target.key]?.reaction ?: Reaction.NEUTRAL
        val reaction = previous.toggle(selected)
        val record = FeedbackRecord(target.key, target, reaction, version, deviceId, pending = false)
        persist(expectedAccount, doc.copy(clock = version, records = doc.records + (target.key to record)))
        onFeedbackToggled?.invoke(target, previous, reaction)
    }

    @Synchronized fun saveSnapshot(account: String, snapshot: TasteSnapshot) {
        if (state.value.account != account) return
        val doc = state.value.document
        if (doc.snapshot?.copy(version = 0) == snapshot.copy(version = 0)) return
        val version = maxOf(doc.clock, now()) + 1
        persist(
            account,
            doc.copy(clock = version, snapshot = snapshot.copy(version = version), snapshotPending = false),
        )
    }
    companion object {
        const val DEFAULT_ACCOUNT = "local"
    }
}
