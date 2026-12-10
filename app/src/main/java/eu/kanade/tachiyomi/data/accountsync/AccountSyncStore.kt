package eu.kanade.tachiyomi.data.accountsync

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.mi.data.AnimeDatabase
import java.security.MessageDigest
import java.util.UUID

internal class AccountSyncBatch {
    private val effects = linkedMapOf<Any, () -> Unit>()

    fun once(key: Any, effect: () -> Unit) {
        effects.putIfAbsent(key, effect)
    }

    fun finish() = effects.values.forEach { it() }
}

internal interface AccountSyncProjection {
    /** Stage observed changes in bounded pages. Called with the owner database transaction open. */
    fun capture(db: AnimeDatabase, category: SyncCategory, stage: (SyncRecord) -> Unit)

    /** Return false if an earlier dependency must be restored before applying this record. */
    fun apply(db: AnimeDatabase, category: SyncCategory, change: SyncChange): Boolean

    fun apply(db: AnimeDatabase, category: SyncCategory, change: SyncChange, batch: AccountSyncBatch): Boolean =
        apply(db, category, change)

    /** Erasure applies in the same transaction as its marker and cursor. */
    fun erase(db: AnimeDatabase, category: SyncCategory, scope: String)

    fun erase(db: AnimeDatabase, category: SyncCategory, scope: String, batch: AccountSyncBatch) =
        erase(db, category, scope)
}

internal class AccountSyncStore(
    private val database: AnimeDatabaseHandler,
    private val projection: AccountSyncProjection,
) {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    suspend fun pendingCount(): Long = database.awaitOne { account_syncQueries.queuedCount() }

    suspend fun cursor(category: SyncCategory): Long =
        database.awaitOneOrNull { account_syncQueries.cursor(category.wire) }?.revision ?: 0

    suspend fun initialComplete(category: SyncCategory): Boolean =
        database.awaitOneOrNull { account_syncQueries.cursor(category.wire) }?.initial_complete == 1L

    suspend fun capture(category: SyncCategory, allowed: () -> Boolean) {
        database.await(inTransaction = true) {
            if (!allowed()) return@await
            val queue = account_syncQueries
            if (queue.cursor(category.wire).executeAsOneOrNull()?.initial_complete != 1L) return@await
            projection.capture(this, category) stage@{ record ->
                check(record.entity.category == category)
                val entity = record.entity.wire
                val fingerprint = fingerprint(record.payload)
                val baseline = queue.baseline(entity, record.key).executeAsOneOrNull()
                if (baseline?.fingerprint == fingerprint) return@stage
                if (queue.queuedByEntity(entity, record.key).executeAsOneOrNull() != null) return@stage
                val remote = queue.record(entity, record.key).executeAsOneOrNull()
                // A change which still cannot be projected must resolve before this local key is editable.
                if (remote?.projected == 0L) return@stage
                val generation = queue.generation(category.wire, "").executeAsOneOrNull()
                val scopeGeneration = record.scope.takeIf { it.isNotEmpty() }
                    ?.let { queue.generation(category.wire, it).executeAsOneOrNull() }
                val mutation = SyncMutation(
                    operationId = UUID.randomUUID().toString(),
                    entity = entity,
                    key = record.key,
                    scope = record.scope,
                    generation = generation?.generation ?: 0,
                    scopeGeneration = scopeGeneration?.generation ?: 0,
                    baseRevision = maxOf(remote?.revision ?: 0, generation?.revision ?: 0, scopeGeneration?.revision ?: 0),
                    intent = record.intent,
                    payload = record.payload,
                )
                queue.append(mutation.operationId, category.wire, entity, record.key, record.scope, json.encodeToString(mutation))
                queue.saveBaseline(category.wire, entity, record.key, record.scope, fingerprint)
            }
        }
    }

    suspend fun batch(category: SyncCategory): List<SyncMutation> = database.await {
        // Reserve room for the outer envelope and the device identifier.
        var bytesRemaining = AccountSyncHttpClient.MAX_PUSH_BYTES - 256
        account_syncQueries.queued(category.wire, ACCOUNT_SYNC_PAGE_SIZE.toLong()).executeAsList().takeWhile {
            bytesRemaining -= it.mutation_json.encodeToByteArray().size + 1
            bytesRemaining >= 0
        }.map { json.decodeFromString<SyncMutation>(it.mutation_json) }.also {
            if (it.isEmpty() && bytesRemaining < 0) throw AccountSyncProtocolException("A local record exceeds the upload limit")
        }
    }

    suspend fun acknowledge(sent: List<SyncMutation>, response: AccountSyncPushResult, allowed: () -> Boolean): Int {
        requireSchema(response.schemaVersion)
        val acks = response.acknowledgements.associateBy { it.operationId }
        if (acks.size != response.acknowledgements.size || acks.keys != sent.map { it.operationId }.toSet()) {
            throw AccountSyncProtocolException("Upload acknowledgement did not match the batch")
        }
        if (acks.values.any { it.status !in ACK_STATUSES || it.revision < 0 }) {
            throw AccountSyncProtocolException("Upload acknowledgement was invalid")
        }
        return database.await(inTransaction = true) {
            if (!allowed()) return@await 0
            val queue = account_syncQueries
            for (mutation in sent) {
                val ack = acks.getValue(mutation.operationId)
                if (ack.status == "applied" || ack.status == "duplicate") {
                    val known = queue.record(mutation.entity, mutation.key).executeAsOneOrNull()
                    if ((known?.revision ?: 0L) < ack.revision) {
                        val entity = SyncEntity.entries.single { it.wire == mutation.entity }
                        val change = SyncChange(
                            mutation.entity, mutation.key, mutation.scope, mutation.generation,
                            mutation.scopeGeneration, ack.revision, mutation.intent, mutation.payload,
                        )
                        queue.saveRecord(
                            entity.category.wire, mutation.entity, mutation.key, mutation.scope,
                            ack.revision, json.encodeToString(change), 1,
                        )
                    }
                }
                queue.acknowledge(ack.operationId)
            }
            acks.values.count { it.status == "conflict" || it.status == "stale_generation" }
        }
    }

    suspend fun applyPage(category: SyncCategory, after: Long, page: AccountSyncPage, allowed: () -> Boolean): Int {
        requireSchema(page.schemaVersion)
        validatePage(category, after, page)
        return database.await(inTransaction = true) {
            if (!allowed()) return@await 0
            val queue = account_syncQueries
            val previous = queue.cursor(category.wire).executeAsOneOrNull()
            if ((previous?.revision ?: 0L) != after) return@await 0
            val batch = AccountSyncBatch()
            for (change in page.changes) {
                if (change.intent == "erase") {
                    projection.erase(this, category, change.scope, batch)
                    queue.eraseOutbox(category.wire, change.scope)
                    queue.eraseBaselines(category.wire, change.scope)
                    queue.eraseRecords(category.wire, change.scope)
                    val generation = if (change.scope.isEmpty()) change.generation else change.scopeGeneration
                    queue.saveGeneration(category.wire, change.scope, generation, change.revision)
                } else {
                    val known = queue.recordRevision(change.entity, change.key).executeAsOneOrNull()
                    if (known != null && known >= change.revision) continue
                    val outcome = project(category, change, batch)
                    queue.saveRecord(
                        category.wire, change.entity, change.key, change.scope, change.revision,
                        json.encodeToString(change), if (outcome) 1 else 0,
                    )
                }
            }
            batch.finish()
            queue.saveCursor(category.wire, page.nextRevision, if (!page.hasMore || previous?.initial_complete == 1L) 1 else 0)
            page.changes.size
        }
    }

    suspend fun retryProjection(category: SyncCategory, allowed: () -> Boolean) {
        var after = 0L
        while (allowed()) {
            val next = database.await(inTransaction = true) {
                if (!allowed()) return@await null
                val queue = account_syncQueries
                val pending = queue.pendingProjection(category.wire, after, ACCOUNT_SYNC_PAGE_SIZE.toLong()).executeAsList()
                val batch = AccountSyncBatch()
                for (row in pending) {
                    val change = json.decodeFromString<SyncChange>(row.change_json)
                    if (project(category, change, batch)) queue.markProjected(row.entity, row.entity_key, row.revision)
                }
                batch.finish()
                pending.lastOrNull()?.revision
            } ?: break
            after = next
        }
    }

    suspend fun requestErase(categories: Set<SyncCategory>) = database.await(inTransaction = true) {
        for (category in categories) account_syncQueries.requestErase(category.wire, UUID.randomUUID().toString())
    }

    suspend fun pendingErases(): Long = database.awaitOne { account_syncQueries.pendingErases() }

    suspend fun failedErases(): Long = database.awaitOne { account_syncQueries.failedErases() }

    suspend fun nextErase(loadState: suspend () -> AccountSyncRemoteState): AccountSyncErase? {
        val pending = database.awaitOneOrNull { account_syncQueries.nextErase() } ?: return null
        pending.request_json?.let { return json.decodeFromString<AccountSyncErase>(it) }
        val state = loadState()
        requireSchema(state.schemaVersion)
        val generation = state.generations[pending.category] ?: 0L
        if (generation < 0L || generation == Long.MAX_VALUE) throw AccountSyncProtocolException("Invalid cloud generation")
        val request = AccountSyncErase(
            operationId = pending.operation_id,
            category = pending.category,
            generation = generation,
            scopeGeneration = 0,
        )
        database.await(inTransaction = true) {
            account_syncQueries.prepareErase(json.encodeToString(request), request.operationId)
        }
        return request
    }

    suspend fun acknowledgeErase(request: AccountSyncErase, ack: SyncAcknowledgement, allowed: () -> Boolean) {
        if (ack.operationId != request.operationId || ack.revision < 0 || ack.status !in ACK_STATUSES) {
            throw AccountSyncProtocolException("Invalid cloud deletion acknowledgement")
        }
        database.await(inTransaction = true) {
            if (!allowed()) return@await
            val queue = account_syncQueries
            if (ack.status != "applied" && ack.status != "duplicate") {
                queue.eraseFailed(request.operationId)
                return@await
            }
            // A cloud-only deletion leaves original local records and their upload baselines in place.
            queue.eraseOutbox(request.category, "")
            queue.eraseRecords(request.category, "")
            queue.saveGeneration(request.category, "", request.generation + 1, ack.revision)
            queue.saveCursor(request.category, ack.revision, 1)
            queue.acknowledgeErase(request.operationId)
        }
    }

    private fun AnimeDatabase.project(category: SyncCategory, change: SyncChange, batch: AccountSyncBatch): Boolean {
        val queue = account_syncQueries
        if (queue.queuedByEntity(change.entity, change.key).executeAsOneOrNull() != null) return false
        val projected = projection.apply(this, category, change, batch)
        if (projected) queue.saveBaseline(
            category.wire, change.entity, change.key, change.scope, fingerprint(change.payload),
        )
        return projected
    }

    private fun validatePage(category: SyncCategory, after: Long, page: AccountSyncPage) {
        if (page.nextRevision < after || page.hasMore && page.nextRevision <= after || page.changes.size > ACCOUNT_SYNC_PAGE_SIZE) {
            throw AccountSyncProtocolException("Invalid download cursor")
        }
        var revision = after
        for (change in page.changes) {
            if (change.revision <= revision || change.revision > page.nextRevision || change.generation < 0 || change.scopeGeneration < 0) {
                throw AccountSyncProtocolException("Invalid download revision")
            }
            val knownEntity = SyncEntity.entries.any { it.wire == change.entity && it.category == category }
            val marker = change.entity == "erase" && change.key == category.wire && change.intent == "erase"
            if (!marker && (!knownEntity || change.intent !in CHANGE_INTENTS)) {
                throw AccountSyncProtocolException("Unsupported synchronized record")
            }
            if ((change.payload == null) != (marker || change.intent == "delete")) {
                throw AccountSyncProtocolException("Invalid synchronized payload")
            }
            revision = change.revision
        }
    }

    private fun requireSchema(schema: Int) {
        if (schema != ACCOUNT_SYNC_SCHEMA) throw AccountSyncProtocolException("Synchronization schema $schema requires a compatible app")
    }

    private fun fingerprint(payload: JsonObject?): String {
        if (payload == null) return ""
        val canonical = canonicalJson(payload).toString().encodeToByteArray()
        return MessageDigest.getInstance("SHA-256").digest(canonical).joinToString("") { "%02x".format(it) }
    }

    private fun canonicalJson(value: JsonElement): JsonElement = when (value) {
        is JsonArray -> JsonArray(value.map(::canonicalJson))
        is JsonObject -> JsonObject(value.toSortedMap().mapValues { canonicalJson(it.value) })
        else -> value
    }

    companion object {
        private val ACK_STATUSES = setOf("applied", "duplicate", "conflict", "stale_generation")
        private val CHANGE_INTENTS = setOf("upsert", "delete", "checkpoint", "reset", "complete")
    }
}
