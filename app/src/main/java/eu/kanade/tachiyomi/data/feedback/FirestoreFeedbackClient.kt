package eu.kanade.tachiyomi.data.feedback

import com.google.firebase.firestore.FirebaseFirestore
import eu.kanade.domain.auth.service.FirebaseAuthService
import eu.kanade.domain.feedback.FeedbackRecord
import eu.kanade.domain.feedback.FeedbackSyncResponse
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.feedback.TasteSnapshot
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

internal interface FirestoreFeedbackGateway {
    suspend fun upsertFeedbackChunk(uid: String, records: List<FeedbackRecord>)
    suspend fun readAllFeedback(uid: String): List<FeedbackRecord>
    suspend fun upsertAndReadSnapshots(uid: String, deviceId: String, snapshot: TasteSnapshot?, nowMillis: Long): Map<String, TasteSnapshot>
}

/**
 * Explicit Map<String, Any?> serialization helpers for Cloud Firestore taste/feedback sync.
 * Preserves the exact anime feedback payload fields and strictly excludes "manga:" items.
 */
internal object FirestoreFeedbackMapper {
    private const val SCHEMA_VERSION = 1L
    const val MAX_TRANSACTION_RECORDS = 50

    fun isMangaRecord(record: FeedbackRecord): Boolean =
        record.target.isManga ||
            record.targetKey.startsWith("manga:") ||
            record.target.animeKey.startsWith("manga:")

    fun docId(targetKey: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(targetKey.toByteArray(Charsets.UTF_8))
        val hex = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        bytes.forEachIndexed { index, byte ->
            val u = byte.toInt() and 0xff
            out[index * 2] = hex[u ushr 4]
            out[index * 2 + 1] = hex[u and 0xf]
        }
        return out.concatToString()
    }

    fun encodeRecord(record: FeedbackRecord): Map<String, Any?> = linkedMapOf(
        "target_key" to record.targetKey,
        "reaction" to record.reaction.name,
        "version" to record.version,
        "device_id" to record.deviceId,
        "target" to linkedMapOf<String, Any?>(
            "anime_key" to record.target.animeKey,
            "episode_key" to record.target.episodeKey,
            "anilist_id" to record.target.anilistId?.toLong(),
            "provider_id" to record.target.providerId,
            "catalog_entry" to record.target.catalogEntry,
            "episode_entry" to record.target.episodeEntry,
            "features" to record.target.features.mapValues { (_, values) -> values.toList() },
        ),
    )

    fun decodeRecord(data: Map<String, Any?>?): FeedbackRecord? {
        if (data == null) return null
        val targetKey = data["target_key"] as? String ?: return null
        if (targetKey.startsWith("manga:")) return null
        val reactionName = data["reaction"] as? String ?: return null
        val reaction = runCatching { Reaction.valueOf(reactionName) }.getOrNull() ?: return null
        val version = (data["version"] as? Number)?.toLong() ?: return null
        val deviceId = data["device_id"] as? String ?: return null
        val targetMap = data["target"] as? Map<*, *> ?: return null
        val animeKey = targetMap["anime_key"] as? String ?: return null
        if (animeKey.startsWith("manga:")) return null
        val target = FeedbackTarget(
            animeKey = animeKey,
            episodeKey = targetMap["episode_key"] as? String,
            anilistId = (targetMap["anilist_id"] as? Number)?.toInt(),
            providerId = (targetMap["provider_id"] as? Number)?.toLong(),
            catalogEntry = targetMap["catalog_entry"] as? String,
            episodeEntry = targetMap["episode_entry"] as? String,
            features = decodeFeatures(targetMap["features"]),
        )
        if (target.isManga || !target.isValid() || targetKey != target.key || version < 0) return null
        return FeedbackRecord(
            targetKey = targetKey,
            target = target,
            reaction = reaction,
            version = version,
            deviceId = deviceId,
            pending = false,
        )
    }

    fun encodeSnapshot(snapshot: TasteSnapshot): Map<String, Any?> = linkedMapOf(
        "version" to snapshot.version,
        "positiveGenres" to LinkedHashMap<String, Double>(snapshot.positiveGenres),
        "negativeGenres" to LinkedHashMap<String, Double>(snapshot.negativeGenres),
        "formats" to LinkedHashMap<String, Double>(snapshot.formats),
    )

    fun decodeSnapshot(raw: Any?): TasteSnapshot? {
        val map = raw as? Map<*, *> ?: return null
        val version = (map["version"] as? Number)?.toLong() ?: return null
        return TasteSnapshot(
            version = version,
            positiveGenres = decodeDoubleMap(map["positiveGenres"]),
            negativeGenres = decodeDoubleMap(map["negativeGenres"]),
            formats = decodeDoubleMap(map["formats"]),
        )
    }

    fun encodeSnapshotDocument(models: Map<String, TasteSnapshot>, nowMillis: Long): Map<String, Any?> = linkedMapOf(
        "schemaVersion" to SCHEMA_VERSION,
        "updatedAt" to nowMillis,
        "models" to models.mapValues { (_, snapshot) -> encodeSnapshot(snapshot) },
    )

    fun decodeSnapshotDocument(data: Map<String, Any?>?): Map<String, TasteSnapshot> {
        val rawModels = data?.get("models") as? Map<*, *> ?: return emptyMap()
        val result = linkedMapOf<String, TasteSnapshot>()
        for ((k, v) in rawModels) {
            val key = k as? String ?: continue
            val snapshot = decodeSnapshot(v) ?: continue
            result[key] = snapshot
        }
        return result
    }

    private fun decodeFeatures(raw: Any?): Map<String, List<String>> {
        val map = raw as? Map<*, *> ?: return emptyMap()
        val result = linkedMapOf<String, List<String>>()
        for ((k, v) in map) {
            val dim = k as? String ?: continue
            val list = (v as? List<*>)?.mapNotNull { it as? String } ?: continue
            result[dim] = list
        }
        return result
    }

    private fun decodeDoubleMap(raw: Any?): Map<String, Double> {
        val map = raw as? Map<*, *> ?: return emptyMap()
        val result = linkedMapOf<String, Double>()
        for ((k, v) in map) {
            val key = k as? String ?: continue
            val value = (v as? Number)?.toDouble() ?: continue
            result[key] = value
        }
        return result
    }
}

class FirestoreFeedbackClient internal constructor(
    private val uidProvider: () -> String? = { FirebaseAuthService.getCurrentFirebaseUser()?.uid },
    private val gatewayProvider: () -> FirestoreFeedbackGateway = {
        AndroidFirestoreFeedbackGateway(FirebaseFirestore.getInstance())
    },
    private val now: () -> Long = System::currentTimeMillis,
) : FeedbackTransport {

    constructor() : this(
        uidProvider = { FirebaseAuthService.getCurrentFirebaseUser()?.uid },
        gatewayProvider = { AndroidFirestoreFeedbackGateway(FirebaseFirestore.getInstance()) },
        now = System::currentTimeMillis,
    )

    override suspend fun exchange(
        token: String,
        deviceId: String,
        records: List<FeedbackRecord>,
        snapshot: TasteSnapshot?,
    ): FeedbackSyncResponse {
        val uid = uidProvider()?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("No signed-in Firebase user for feedback sync")
        val gateway = gatewayProvider()

        // Strictly exclude manga feedback from cloud payloads.
        val animeRecords = records.filter { !FirestoreFeedbackMapper.isMangaRecord(it) && it.target.isValid() }
        for (chunk in animeRecords.chunked(FirestoreFeedbackMapper.MAX_TRANSACTION_RECORDS)) {
            gateway.upsertFeedbackChunk(uid, chunk)
        }

        val remoteRecords = gateway.readAllFeedback(uid)
            .filter { !FirestoreFeedbackMapper.isMangaRecord(it) && it.target.isValid() }
        val remoteModels = gateway.upsertAndReadSnapshots(uid, deviceId, snapshot, now())

        return FeedbackSyncResponse(records = remoteRecords, models = remoteModels)
    }
}

private class AndroidFirestoreFeedbackGateway(
    private val firestore: FirebaseFirestore,
) : FirestoreFeedbackGateway {

    private fun feedbackCol(uid: String) =
        firestore.collection("users").document(uid).collection("taste_sync_feedback")

    private fun snapshotRef(uid: String) =
        firestore.collection("users").document(uid).collection("taste_sync").document("snapshot")

    override suspend fun upsertFeedbackChunk(uid: String, records: List<FeedbackRecord>) {
        if (records.isEmpty()) return
        val col = feedbackCol(uid)
        firestore.runTransaction { tx ->
            // Read all target docs before performing any writes.
            val refs = records.map { col.document(FirestoreFeedbackMapper.docId(it.targetKey)) }
            val existing = refs.map { ref -> FirestoreFeedbackMapper.decodeRecord(tx.get(ref).data) }
            val pendingInBatch = mutableMapOf<String, FeedbackRecord>()
            for (index in records.indices) {
                val candidate = records[index]
                val current = pendingInBatch[candidate.targetKey] ?: existing[index]
                if (current == null || candidate.newerThan(current)) {
                    tx.set(refs[index], FirestoreFeedbackMapper.encodeRecord(candidate))
                    pendingInBatch[candidate.targetKey] = candidate
                }
            }
            null
        }.await()
    }

    override suspend fun readAllFeedback(uid: String): List<FeedbackRecord> {
        val snapshot = feedbackCol(uid).get().await()
        return snapshot.documents.mapNotNull { FirestoreFeedbackMapper.decodeRecord(it.data) }
    }

    override suspend fun upsertAndReadSnapshots(
        uid: String,
        deviceId: String,
        snapshot: TasteSnapshot?,
        nowMillis: Long,
    ): Map<String, TasteSnapshot> {
        val ref = snapshotRef(uid)
        if (snapshot == null) {
            val doc = ref.get().await()
            return FirestoreFeedbackMapper.decodeSnapshotDocument(doc.data)
        }
        return firestore.runTransaction { tx ->
            val models = FirestoreFeedbackMapper.decodeSnapshotDocument(tx.get(ref).data).toMutableMap()
            val current = models[deviceId]
            if (current == null || snapshot.version >= current.version) {
                models[deviceId] = snapshot
                tx.set(ref, FirestoreFeedbackMapper.encodeSnapshotDocument(models, nowMillis))
            }
            models
        }.await()
    }
}
