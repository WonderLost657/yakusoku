package eu.kanade.tachiyomi.data.accountsync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

internal const val ACCOUNT_SYNC_SCHEMA = 1
internal const val ACCOUNT_SYNC_PAGE_SIZE = 200

internal enum class SyncCategory(val wire: String, val privateOptIn: Boolean = false) {
    LIBRARY("library"),
    SETTINGS("settings"),
    PERSONALIZATION("personalization"),
    PROGRESS("progress"),
    HISTORY("history"),
    BEHAVIOUR("behaviour", true),
    TIMELINE("timeline", true),
    RAW_SEARCH("raw_search", true),
    EVALUATION("evaluation", true),
    DERIVED("derived", true),
}

internal enum class SyncEntity(val wire: String, val category: SyncCategory) {
    LIBRARY_ENTRY("library_entry", SyncCategory.LIBRARY),
    CATEGORY("category", SyncCategory.LIBRARY),
    MEMBERSHIP("membership", SyncCategory.LIBRARY),
    SETTING("setting", SyncCategory.SETTINGS),
    CORRECTION("correction", SyncCategory.PERSONALIZATION),
    FEEDBACK("feedback", SyncCategory.PERSONALIZATION),
    DISMISSAL("dismissal", SyncCategory.PERSONALIZATION),
    PROGRESS("episode_progress", SyncCategory.PROGRESS),
    HISTORY("history", SyncCategory.HISTORY),
    SESSION("playback_session", SyncCategory.HISTORY),
    EVENT("behaviour_event", SyncCategory.BEHAVIOUR),
    TIMELINE("playback_timeline", SyncCategory.TIMELINE),
    RAW_SEARCH("raw_search", SyncCategory.RAW_SEARCH),
    EVALUATION("evaluation", SyncCategory.EVALUATION),
    SNAPSHOT("taste_snapshot", SyncCategory.DERIVED),
    MODEL("model_artifact", SyncCategory.DERIVED),
}

@Serializable
internal data class SyncMutation(
    val operationId: String,
    val entity: String,
    val key: String,
    val scope: String,
    val generation: Long,
    val scopeGeneration: Long,
    val baseRevision: Long,
    val intent: String,
    val payload: JsonObject?,
)

@Serializable
internal data class SyncChange(
    val entity: String,
    val key: String,
    val scope: String = "",
    val generation: Long,
    val scopeGeneration: Long = 0,
    val revision: Long,
    val intent: String,
    val payload: JsonObject? = null,
)

@Serializable
internal data class AccountSyncPush(
    val schemaVersion: Int = ACCOUNT_SYNC_SCHEMA,
    val deviceId: String,
    val mutations: List<SyncMutation>,
)

@Serializable
internal data class SyncAcknowledgement(
    val operationId: String,
    val revision: Long,
    val status: String,
)

@Serializable
internal data class AccountSyncPushResult(
    val schemaVersion: Int,
    val acknowledgements: List<SyncAcknowledgement>,
)

@Serializable
internal data class AccountSyncPage(
    val schemaVersion: Int,
    val changes: List<SyncChange>,
    val nextRevision: Long,
    val hasMore: Boolean,
)

@Serializable
internal data class AccountSyncRemoteState(
    val schemaVersion: Int,
    val generations: Map<String, Long>,
)

@Serializable
internal data class AccountSyncErase(
    val schemaVersion: Int = ACCOUNT_SYNC_SCHEMA,
    val operationId: String,
    val category: String,
    val scope: String = "",
    val generation: Long,
    val scopeGeneration: Long,
)

internal data class SyncRecord(
    val entity: SyncEntity,
    val key: String,
    val scope: String = "",
    val payload: JsonObject? = null,
    val intent: String = "upsert",
)

internal class AccountSyncProtocolException(message: String) : IllegalStateException(message)
