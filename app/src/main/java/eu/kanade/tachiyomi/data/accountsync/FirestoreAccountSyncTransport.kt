package eu.kanade.tachiyomi.data.accountsync

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import eu.kanade.domain.auth.service.FirebaseAuthService
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.security.MessageDigest

internal class AccountSyncAuthException(message: String) : IllegalStateException(message)

internal data class FirestoreMetaDocument(
    val schemaVersion: Int = ACCOUNT_SYNC_SCHEMA,
    val lastRevision: Long = 0L,
    val generations: Map<String, Long> = emptyMap(),
    val scopeGenerations: Map<String, Long> = emptyMap(),
)

internal data class FirestoreEventDocument(
    val category: String,
    val change: SyncChange,
)

internal data class FirestoreHeadDocument(
    val revision: Long = 0L,
    val generation: Long = 0L,
    val scopeGeneration: Long = 0L,
)

internal interface FirestoreAccountSyncGateway {
    suspend fun readMeta(uid: String): FirestoreMetaDocument
    suspend fun queryEventsAfter(uid: String, afterRevision: Long, limit: Int): List<FirestoreEventDocument>
    suspend fun pushChunk(
        uid: String,
        deviceId: String,
        mutations: List<SyncMutation>,
        nowMillis: Long,
    ): List<SyncAcknowledgement>

    suspend fun erase(uid: String, request: AccountSyncErase, nowMillis: Long): SyncAcknowledgement
}

/**
 * Explicit Map<String, Any?> serialization helpers for Cloud Firestore.
 * Avoids reflection-based POJO mapping so R8 full-mode cannot break serialization.
 */
internal object FirestoreAccountSyncMapper {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    const val MAX_DOCUMENT_BYTES = 900_000
    const val MAX_TRANSACTION_MUTATIONS = 50

    fun scopeKey(category: String, scope: String): String = "$category\n$scope"

    fun headId(entity: String, key: String): String = sha256("$entity\n$key")

    fun encodeMeta(meta: FirestoreMetaDocument, nowMillis: Long): Map<String, Any?> = linkedMapOf(
        "schemaVersion" to meta.schemaVersion.toLong(),
        "lastRevision" to meta.lastRevision,
        "generations" to LinkedHashMap<String, Long>(meta.generations),
        "scopeGenerations" to LinkedHashMap<String, Long>(meta.scopeGenerations),
        "updatedAt" to nowMillis,
    )

    fun decodeMeta(data: Map<String, Any?>?): FirestoreMetaDocument {
        if (data == null) return FirestoreMetaDocument()
        val schema = (data["schemaVersion"] as? Number)?.toInt() ?: ACCOUNT_SYNC_SCHEMA
        val lastRevision = (data["lastRevision"] as? Number)?.toLong() ?: 0L
        val generations = decodeLongMap(data["generations"])
        val scopeGenerations = decodeLongMap(data["scopeGenerations"])
        return FirestoreMetaDocument(
            schemaVersion = schema,
            lastRevision = lastRevision,
            generations = generations,
            scopeGenerations = scopeGenerations,
        )
    }

    fun encodeEvent(
        operationId: String,
        category: String,
        entity: String,
        key: String,
        scope: String,
        generation: Long,
        scopeGeneration: Long,
        revision: Long,
        intent: String,
        payload: JsonObject?,
        deviceId: String?,
        nowMillis: Long,
    ): Map<String, Any?> {
        val payloadJson = payload?.let { json.encodeToString(JsonObject.serializer(), it) }
        if (payloadJson != null && payloadJson.encodeToByteArray().size > MAX_DOCUMENT_BYTES) {
            throw AccountSyncProtocolException("Synchronized record exceeds Firestore document limit")
        }
        return linkedMapOf(
            "operationId" to operationId,
            "category" to category,
            "entity" to entity,
            "key" to key,
            "scope" to scope,
            "generation" to generation,
            "scopeGeneration" to scopeGeneration,
            "revision" to revision,
            "intent" to intent,
            "payloadJson" to payloadJson,
            "deviceId" to deviceId,
            "createdAt" to nowMillis,
        )
    }

    fun decodeEvent(data: Map<String, Any?>?): FirestoreEventDocument? {
        if (data == null) return null
        val category = data["category"] as? String ?: return null
        val entity = data["entity"] as? String ?: return null
        val key = data["key"] as? String ?: return null
        val scope = data["scope"] as? String ?: ""
        val generation = (data["generation"] as? Number)?.toLong() ?: 0L
        val scopeGeneration = (data["scopeGeneration"] as? Number)?.toLong() ?: 0L
        val revision = (data["revision"] as? Number)?.toLong() ?: return null
        val intent = data["intent"] as? String ?: return null
        val payloadJson = data["payloadJson"] as? String
        val payload = payloadJson?.let {
            runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull()
                ?: throw AccountSyncProtocolException("Corrupt synchronized payload in Firestore")
        }
        return FirestoreEventDocument(
            category = category,
            change = SyncChange(
                entity = entity,
                key = key,
                scope = scope,
                generation = generation,
                scopeGeneration = scopeGeneration,
                revision = revision,
                intent = intent,
                payload = payload,
            ),
        )
    }

    fun encodeHead(
        revision: Long,
        generation: Long,
        scopeGeneration: Long,
        operationId: String,
        intent: String,
    ): Map<String, Any?> = linkedMapOf(
        "revision" to revision,
        "generation" to generation,
        "scopeGeneration" to scopeGeneration,
        "operationId" to operationId,
        "intent" to intent,
    )

    fun decodeHead(data: Map<String, Any?>?): FirestoreHeadDocument {
        if (data == null) return FirestoreHeadDocument()
        return FirestoreHeadDocument(
            revision = (data["revision"] as? Number)?.toLong() ?: 0L,
            generation = (data["generation"] as? Number)?.toLong() ?: 0L,
            scopeGeneration = (data["scopeGeneration"] as? Number)?.toLong() ?: 0L,
        )
    }

    fun categoryForEntity(entityWire: String): SyncCategory =
        SyncEntity.entries.firstOrNull { it.wire == entityWire }?.category
            ?: throw AccountSyncProtocolException("Unknown sync entity: $entityWire")

    private fun decodeLongMap(raw: Any?): Map<String, Long> {
        val map = raw as? Map<*, *> ?: return emptyMap()
        val result = linkedMapOf<String, Long>()
        for ((k, v) in map) {
            val key = k as? String ?: continue
            val value = (v as? Number)?.toLong() ?: continue
            result[key] = value
        }
        return result
    }

    private fun sha256(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        val hex = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        bytes.forEachIndexed { index, byte ->
            val u = byte.toInt() and 0xff
            out[index * 2] = hex[u ushr 4]
            out[index * 2 + 1] = hex[u and 0xf]
        }
        return out.concatToString()
    }
}

internal class FirestoreAccountSyncTransport(
    private val uidProvider: () -> String? = { FirebaseAuthService.getCurrentFirebaseUser()?.uid },
    private val gatewayProvider: () -> FirestoreAccountSyncGateway = {
        AndroidFirestoreAccountSyncGateway(FirebaseFirestore.getInstance())
    },
    private val now: () -> Long = System::currentTimeMillis,
) : AccountSyncTransport {

    private fun requireUid(): String =
        uidProvider()?.takeIf { it.isNotBlank() }
            ?: throw AccountSyncAuthException("No signed-in Firebase user for account sync")

    override suspend fun push(token: String, request: AccountSyncPush): AccountSyncPushResult {
        val uid = requireUid()
        if (request.schemaVersion != ACCOUNT_SYNC_SCHEMA) {
            throw AccountSyncProtocolException("Unsupported sync schema: ${request.schemaVersion}")
        }
        if (request.mutations.isEmpty()) {
            return AccountSyncPushResult(ACCOUNT_SYNC_SCHEMA, emptyList())
        }
        val gateway = gatewayProvider()
        val acks = mutableListOf<SyncAcknowledgement>()
        val nowMillis = now()
        for (chunk in request.mutations.chunked(FirestoreAccountSyncMapper.MAX_TRANSACTION_MUTATIONS)) {
            acks += gateway.pushChunk(uid, request.deviceId, chunk, nowMillis)
        }
        return AccountSyncPushResult(ACCOUNT_SYNC_SCHEMA, acks)
    }

    override suspend fun pull(token: String, category: SyncCategory, revision: Long): AccountSyncPage {
        val uid = requireUid()
        val gateway = gatewayProvider()
        val rawEvents = gateway.queryEventsAfter(uid, revision, ACCOUNT_SYNC_PAGE_SIZE)
        if (rawEvents.isEmpty()) {
            return AccountSyncPage(ACCOUNT_SYNC_SCHEMA, emptyList(), revision, hasMore = false)
        }
        val maxSeenRevision = rawEvents.maxOf { it.change.revision }
        val filtered = rawEvents
            .filter { it.category == category.wire }
            .map { it.change }
            .sortedBy { it.revision }
        val hasMore = rawEvents.size >= ACCOUNT_SYNC_PAGE_SIZE
        val nextRevision = maxOf(revision, maxSeenRevision)
        return AccountSyncPage(
            schemaVersion = ACCOUNT_SYNC_SCHEMA,
            changes = filtered,
            nextRevision = nextRevision,
            hasMore = hasMore,
        )
    }

    override suspend fun state(token: String): AccountSyncRemoteState {
        val uid = requireUid()
        val meta = gatewayProvider().readMeta(uid)
        return AccountSyncRemoteState(meta.schemaVersion, meta.generations)
    }

    override suspend fun erase(token: String, request: AccountSyncErase): SyncAcknowledgement {
        val uid = requireUid()
        if (request.schemaVersion != ACCOUNT_SYNC_SCHEMA) {
            throw AccountSyncProtocolException("Unsupported sync schema: ${request.schemaVersion}")
        }
        return gatewayProvider().erase(uid, request, now())
    }
}

private class AndroidFirestoreAccountSyncGateway(
    private val firestore: FirebaseFirestore,
) : FirestoreAccountSyncGateway {

    private fun metaRef(uid: String) =
        firestore.collection("users").document(uid).collection("account_sync").document("meta")

    private fun headRef(uid: String, entity: String, key: String) =
        metaRef(uid).collection("heads").document(FirestoreAccountSyncMapper.headId(entity, key))

    private fun eventsCol(uid: String) =
        firestore.collection("users").document(uid).collection("account_sync_events")

    override suspend fun readMeta(uid: String): FirestoreMetaDocument {
        val snap = metaRef(uid).get().await()
        return FirestoreAccountSyncMapper.decodeMeta(snap.data)
    }

    override suspend fun queryEventsAfter(
        uid: String,
        afterRevision: Long,
        limit: Int,
    ): List<FirestoreEventDocument> {
        val snapshot = eventsCol(uid)
            .whereGreaterThan("revision", afterRevision)
            .orderBy("revision", Query.Direction.ASCENDING)
            .limit(limit.toLong())
            .get()
            .await()
        return snapshot.documents.mapNotNull { FirestoreAccountSyncMapper.decodeEvent(it.data) }
    }

    override suspend fun pushChunk(
        uid: String,
        deviceId: String,
        mutations: List<SyncMutation>,
        nowMillis: Long,
    ): List<SyncAcknowledgement> {
        val metaDocRef = metaRef(uid)
        val eventsCollection = eventsCol(uid)
        return firestore.runTransaction { tx ->
            // Read all documents before performing any writes (Firestore transaction requirement).
            val meta = FirestoreAccountSyncMapper.decodeMeta(tx.get(metaDocRef).data)
            val eventDocs = mutations.map { mutation ->
                tx.get(eventsCollection.document(mutation.operationId))
            }
            val headKeys = mutations.map { FirestoreAccountSyncMapper.headId(it.entity, it.key) }.distinct()
            val headRefs = mutations.associate { mutation ->
                val id = FirestoreAccountSyncMapper.headId(mutation.entity, mutation.key)
                id to headRef(uid, mutation.entity, mutation.key)
            }
            val headRevisions = headKeys.associateWith { id ->
                FirestoreAccountSyncMapper.decodeHead(tx.get(headRefs.getValue(id)).data).revision
            }.toMutableMap()

            var lastRevision = meta.lastRevision
            val pendingEventWrites = mutableListOf<Pair<String, Map<String, Any?>>>()
            val pendingHeadWrites = linkedMapOf<String, Map<String, Any?>>()
            val seenOpRevisions = mutableMapOf<String, Long>()
            val acks = mutableListOf<SyncAcknowledgement>()

            for (index in mutations.indices) {
                val mutation = mutations[index]
                val existingEvent = eventDocs[index]
                if (existingEvent.exists()) {
                    val rev = existingEvent.getLong("revision") ?: 0L
                    acks += SyncAcknowledgement(mutation.operationId, rev, "duplicate")
                    continue
                }
                val inBatchRev = seenOpRevisions[mutation.operationId]
                if (inBatchRev != null) {
                    acks += SyncAcknowledgement(mutation.operationId, inBatchRev, "duplicate")
                    continue
                }
                val category = FirestoreAccountSyncMapper.categoryForEntity(mutation.entity)
                val currentGen = meta.generations[category.wire] ?: 0L
                val currentScopeGen = if (mutation.scope.isNotEmpty()) {
                    meta.scopeGenerations[FirestoreAccountSyncMapper.scopeKey(category.wire, mutation.scope)] ?: 0L
                } else {
                    0L
                }
                if (mutation.generation != currentGen || (mutation.scope.isNotEmpty() && mutation.scopeGeneration != currentScopeGen)) {
                    acks += SyncAcknowledgement(mutation.operationId, lastRevision, "stale_generation")
                    continue
                }
                val id = FirestoreAccountSyncMapper.headId(mutation.entity, mutation.key)
                val currentEntityRevision = headRevisions[id] ?: 0L
                if (mutation.baseRevision < currentEntityRevision) {
                    acks += SyncAcknowledgement(mutation.operationId, currentEntityRevision, "conflict")
                    continue
                }
                lastRevision += 1L
                val eventMap = FirestoreAccountSyncMapper.encodeEvent(
                    operationId = mutation.operationId,
                    category = category.wire,
                    entity = mutation.entity,
                    key = mutation.key,
                    scope = mutation.scope,
                    generation = mutation.generation,
                    scopeGeneration = mutation.scopeGeneration,
                    revision = lastRevision,
                    intent = mutation.intent,
                    payload = mutation.payload,
                    deviceId = deviceId,
                    nowMillis = nowMillis,
                )
                pendingEventWrites += mutation.operationId to eventMap
                pendingHeadWrites[id] = FirestoreAccountSyncMapper.encodeHead(
                    revision = lastRevision,
                    generation = mutation.generation,
                    scopeGeneration = mutation.scopeGeneration,
                    operationId = mutation.operationId,
                    intent = mutation.intent,
                )
                headRevisions[id] = lastRevision
                seenOpRevisions[mutation.operationId] = lastRevision
                acks += SyncAcknowledgement(mutation.operationId, lastRevision, "applied")
            }

            for ((opId, map) in pendingEventWrites) {
                tx.set(eventsCollection.document(opId), map)
            }
            for ((id, map) in pendingHeadWrites) {
                tx.set(headRefs.getValue(id), map)
            }
            if (lastRevision != meta.lastRevision) {
                tx.set(metaDocRef, FirestoreAccountSyncMapper.encodeMeta(meta.copy(lastRevision = lastRevision), nowMillis))
            }
            acks
        }.await()
    }

    override suspend fun erase(uid: String, request: AccountSyncErase, nowMillis: Long): SyncAcknowledgement {
        val metaDocRef = metaRef(uid)
        val eventRef = eventsCol(uid).document(request.operationId)
        return firestore.runTransaction { tx ->
            val existing = tx.get(eventRef)
            if (existing.exists()) {
                val rev = existing.getLong("revision") ?: 0L
                return@runTransaction SyncAcknowledgement(request.operationId, rev, "duplicate")
            }
            val meta = FirestoreAccountSyncMapper.decodeMeta(tx.get(metaDocRef).data)
            val currentGen = meta.generations[request.category] ?: 0L
            val scopeKey = FirestoreAccountSyncMapper.scopeKey(request.category, request.scope)
            val currentScopeGen = if (request.scope.isNotEmpty()) meta.scopeGenerations[scopeKey] ?: 0L else 0L
            if (request.generation != currentGen || (request.scope.isNotEmpty() && request.scopeGeneration != currentScopeGen)) {
                return@runTransaction SyncAcknowledgement(request.operationId, meta.lastRevision, "stale_generation")
            }
            val nextRevision = meta.lastRevision + 1L
            val nextGenerations = meta.generations.toMutableMap()
            val nextScopeGenerations = meta.scopeGenerations.toMutableMap()
            val eventGen: Long
            val eventScopeGen: Long
            if (request.scope.isEmpty()) {
                eventGen = currentGen + 1L
                eventScopeGen = request.scopeGeneration
                nextGenerations[request.category] = eventGen
            } else {
                eventGen = currentGen
                eventScopeGen = currentScopeGen + 1L
                nextScopeGenerations[scopeKey] = eventScopeGen
            }
            val eventMap = FirestoreAccountSyncMapper.encodeEvent(
                operationId = request.operationId,
                category = request.category,
                entity = "erase",
                key = request.category,
                scope = request.scope,
                generation = eventGen,
                scopeGeneration = eventScopeGen,
                revision = nextRevision,
                intent = "erase",
                payload = null,
                deviceId = null,
                nowMillis = nowMillis,
            )
            tx.set(eventRef, eventMap)
            tx.set(
                metaDocRef,
                FirestoreAccountSyncMapper.encodeMeta(
                    meta.copy(
                        lastRevision = nextRevision,
                        generations = nextGenerations,
                        scopeGenerations = nextScopeGenerations,
                    ),
                    nowMillis,
                ),
            )
            SyncAcknowledgement(request.operationId, nextRevision, "applied")
        }.await()
    }
}
