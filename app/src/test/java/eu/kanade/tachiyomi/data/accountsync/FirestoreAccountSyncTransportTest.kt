package eu.kanade.tachiyomi.data.accountsync

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FirestoreAccountSyncTransportTest {

    @Test
    fun `map serialization round trips meta event and head without reflection`() {
        val meta = FirestoreMetaDocument(
            schemaVersion = ACCOUNT_SYNC_SCHEMA,
            lastRevision = 12L,
            generations = mapOf("library" to 2L, "settings" to 1L),
            scopeGenerations = mapOf(FirestoreAccountSyncMapper.scopeKey("history", "s1") to 3L),
        )
        val encodedMeta = FirestoreAccountSyncMapper.encodeMeta(meta, nowMillis = 999L)
        assertEquals(meta, FirestoreAccountSyncMapper.decodeMeta(encodedMeta))

        val payload = buildJsonObject {
            put("title", "Frieren")
            put("score", 9.5)
            put("episodes", 28)
            put("favorite", true)
        }
        val encodedEvent = FirestoreAccountSyncMapper.encodeEvent(
            operationId = "op-1",
            category = SyncCategory.LIBRARY.wire,
            entity = SyncEntity.LIBRARY_ENTRY.wire,
            key = "anime:154587",
            scope = "",
            generation = 2L,
            scopeGeneration = 0L,
            revision = 7L,
            intent = "upsert",
            payload = payload,
            deviceId = "dev-a",
            nowMillis = 1234L,
        )
        val decodedEvent = FirestoreAccountSyncMapper.decodeEvent(encodedEvent)!!
        assertEquals(SyncCategory.LIBRARY.wire, decodedEvent.category)
        assertEquals(7L, decodedEvent.change.revision)
        assertEquals(payload, decodedEvent.change.payload)

        val encodedDelete = FirestoreAccountSyncMapper.encodeEvent(
            operationId = "op-del",
            category = SyncCategory.LIBRARY.wire,
            entity = SyncEntity.LIBRARY_ENTRY.wire,
            key = "anime:154587",
            scope = "",
            generation = 2L,
            scopeGeneration = 0L,
            revision = 8L,
            intent = "delete",
            payload = null,
            deviceId = "dev-a",
            nowMillis = 1235L,
        )
        assertNull(FirestoreAccountSyncMapper.decodeEvent(encodedDelete)!!.change.payload)

        val encodedHead = FirestoreAccountSyncMapper.encodeHead(8L, 2L, 0L, "op-del", "delete")
        assertEquals(FirestoreHeadDocument(8L, 2L, 0L), FirestoreAccountSyncMapper.decodeHead(encodedHead))
    }

    @Test
    fun `oversized event payload is rejected before Firestore write`() {
        val huge = buildJsonObject {
            put("blob", "x".repeat(FirestoreAccountSyncMapper.MAX_DOCUMENT_BYTES + 1))
        }
        assertThrows(AccountSyncProtocolException::class.java) {
            FirestoreAccountSyncMapper.encodeEvent(
                operationId = "op-big",
                category = SyncCategory.SETTINGS.wire,
                entity = SyncEntity.SETTING.wire,
                key = "big",
                scope = "",
                generation = 0L,
                scopeGeneration = 0L,
                revision = 1L,
                intent = "upsert",
                payload = huge,
                deviceId = "dev-a",
                nowMillis = 1L,
            )
        }
    }

    @Test
    fun `unauthenticated user is rejected on every operation`() = runTest {
        val gateway = FakeFirestoreAccountSyncGateway()
        val transport = FirestoreAccountSyncTransport(uidProvider = { null }, gatewayProvider = { gateway })
        val blankTransport = FirestoreAccountSyncTransport(uidProvider = { "  " }, gatewayProvider = { gateway })

        assertTrue(runCatching { transport.state("unused") }.exceptionOrNull() is AccountSyncAuthException)
        assertTrue(runCatching { transport.pull("unused", SyncCategory.LIBRARY, 0L) }.exceptionOrNull() is AccountSyncAuthException)
        assertTrue(
            runCatching {
                transport.push("unused", AccountSyncPush(deviceId = "dev-1", mutations = listOf(mutation("op-1"))))
            }.exceptionOrNull() is AccountSyncAuthException,
        )
        assertTrue(
            runCatching {
                blankTransport.erase(
                    "unused",
                    AccountSyncErase(operationId = "er-1", category = SyncCategory.LIBRARY.wire, generation = 0L, scopeGeneration = 0L),
                )
            }.exceptionOrNull() is AccountSyncAuthException,
        )
        assertTrue(gateway.users.isEmpty())
    }

    @Test
    fun `push pull cursor round trip handles idempotency conflicts erase and user isolation`() = runTest {
        val gateway = FakeFirestoreAccountSyncGateway()
        var currentUid: String? = "uid_alpha"
        val transport = FirestoreAccountSyncTransport(uidProvider = { currentUid }, gatewayProvider = { gateway }, now = { 100L })

        val m1 = mutation("op-1", entity = SyncEntity.LIBRARY_ENTRY, key = "anime:1", value = "watching")
        val m2 = mutation("op-2", entity = SyncEntity.SETTING, key = "theme", value = "dark")
        val push1 = transport.push("tok", AccountSyncPush(deviceId = "dev-a", mutations = listOf(m1, m2)))
        assertEquals(listOf("applied", "applied"), push1.acknowledgements.map { it.status })
        assertEquals(listOf(1L, 2L), push1.acknowledgements.map { it.revision })

        // Duplicate opId is acknowledged as duplicate with original revision.
        val dup = transport.push("tok", AccountSyncPush(deviceId = "dev-a", mutations = listOf(m1)))
        assertEquals("duplicate", dup.acknowledgements.single().status)
        assertEquals(1L, dup.acknowledgements.single().revision)

        // Stale baseRevision produces conflict.
        val stale = mutation("op-stale", entity = SyncEntity.LIBRARY_ENTRY, key = "anime:1", value = "dropped", baseRevision = 0L)
        val conflict = transport.push("tok", AccountSyncPush(deviceId = "dev-a", mutations = listOf(stale)))
        assertEquals("conflict", conflict.acknowledgements.single().status)
        assertEquals(1L, conflict.acknowledgements.single().revision)

        // Fresh install pull filters by category and advances cursor safely.
        val libPage = transport.pull("tok", SyncCategory.LIBRARY, 0L)
        assertEquals(1, libPage.changes.size)
        assertEquals("anime:1", libPage.changes.single().key)
        assertEquals(2L, libPage.nextRevision)
        assertFalse(libPage.hasMore)

        val settingsPage = transport.pull("tok", SyncCategory.SETTINGS, 0L)
        assertEquals(1, settingsPage.changes.size)
        assertEquals("theme", settingsPage.changes.single().key)
        assertEquals(2L, settingsPage.nextRevision)

        // Pulling from cursor returns empty.
        assertTrue(transport.pull("tok", SyncCategory.LIBRARY, libPage.nextRevision).changes.isEmpty())

        // Erase increments generation and fences stale pushes.
        val eraseAck = transport.erase(
            "tok",
            AccountSyncErase(operationId = "er-1", category = SyncCategory.LIBRARY.wire, generation = 0L, scopeGeneration = 0L),
        )
        assertEquals("applied", eraseAck.status)
        assertEquals(3L, eraseAck.revision)
        assertEquals(1L, transport.state("tok").generations[SyncCategory.LIBRARY.wire])

        val afterErase = transport.pull("tok", SyncCategory.LIBRARY, 2L)
        assertEquals("erase", afterErase.changes.single().intent)
        assertNull(afterErase.changes.single().payload)

        val staleGenPush = transport.push(
            "tok",
            AccountSyncPush(deviceId = "dev-b", mutations = listOf(mutation("op-gen", baseRevision = 3L, generation = 0L))),
        )
        assertEquals("stale_generation", staleGenPush.acknowledgements.single().status)

        // Distinct Firebase UID is completely isolated.
        currentUid = "uid_beta"
        assertTrue(transport.state("tok").generations.isEmpty())
        assertTrue(transport.pull("tok", SyncCategory.LIBRARY, 0L).changes.isEmpty())
    }

    private fun mutation(
        opId: String,
        entity: SyncEntity = SyncEntity.LIBRARY_ENTRY,
        key: String = "anime:1",
        value: String = "v",
        baseRevision: Long = 0L,
        generation: Long = 0L,
    ) = SyncMutation(
        operationId = opId,
        entity = entity.wire,
        key = key,
        scope = "",
        generation = generation,
        scopeGeneration = 0L,
        baseRevision = baseRevision,
        intent = "upsert",
        payload = buildJsonObject { put("value", value) },
    )

    private class FakeFirestoreAccountSyncGateway : FirestoreAccountSyncGateway {
        class Bucket {
            var meta = FirestoreMetaDocument()
            val events = linkedMapOf<String, FirestoreEventDocument>()
            val heads = mutableMapOf<String, FirestoreHeadDocument>()
        }

        val users = mutableMapOf<String, Bucket>()

        private fun bucket(uid: String) = users.getOrPut(uid) { Bucket() }

        override suspend fun readMeta(uid: String): FirestoreMetaDocument = bucket(uid).meta

        override suspend fun queryEventsAfter(uid: String, afterRevision: Long, limit: Int): List<FirestoreEventDocument> =
            bucket(uid).events.values
                .filter { it.change.revision > afterRevision }
                .sortedBy { it.change.revision }
                .take(limit)

        override suspend fun pushChunk(
            uid: String,
            deviceId: String,
            mutations: List<SyncMutation>,
            nowMillis: Long,
        ): List<SyncAcknowledgement> {
            val b = bucket(uid)
            val acks = mutableListOf<SyncAcknowledgement>()
            for (m in mutations) {
                val existing = b.events[m.operationId]
                if (existing != null) {
                    acks += SyncAcknowledgement(m.operationId, existing.change.revision, "duplicate")
                    continue
                }
                val category = FirestoreAccountSyncMapper.categoryForEntity(m.entity)
                val currentGen = b.meta.generations[category.wire] ?: 0L
                if (m.generation != currentGen) {
                    acks += SyncAcknowledgement(m.operationId, b.meta.lastRevision, "stale_generation")
                    continue
                }
                val headKey = FirestoreAccountSyncMapper.headId(m.entity, m.key)
                val currentRev = b.heads[headKey]?.revision ?: 0L
                if (m.baseRevision < currentRev) {
                    acks += SyncAcknowledgement(m.operationId, currentRev, "conflict")
                    continue
                }
                val nextRev = b.meta.lastRevision + 1L
                val encoded = FirestoreAccountSyncMapper.encodeEvent(
                    m.operationId, category.wire, m.entity, m.key, m.scope,
                    m.generation, m.scopeGeneration, nextRev, m.intent, m.payload, deviceId, nowMillis,
                )
                b.events[m.operationId] = FirestoreAccountSyncMapper.decodeEvent(encoded)!!
                b.heads[headKey] = FirestoreHeadDocument(nextRev, m.generation, m.scopeGeneration)
                b.meta = b.meta.copy(lastRevision = nextRev)
                acks += SyncAcknowledgement(m.operationId, nextRev, "applied")
            }
            return acks
        }

        override suspend fun erase(uid: String, request: AccountSyncErase, nowMillis: Long): SyncAcknowledgement {
            val b = bucket(uid)
            b.events[request.operationId]?.let {
                return SyncAcknowledgement(request.operationId, it.change.revision, "duplicate")
            }
            val currentGen = b.meta.generations[request.category] ?: 0L
            if (request.generation != currentGen) {
                return SyncAcknowledgement(request.operationId, b.meta.lastRevision, "stale_generation")
            }
            val nextRev = b.meta.lastRevision + 1L
            val nextGen = currentGen + 1L
            val encoded = FirestoreAccountSyncMapper.encodeEvent(
                request.operationId, request.category, "erase", request.category, request.scope,
                nextGen, request.scopeGeneration, nextRev, "erase", null, null, nowMillis,
            )
            b.events[request.operationId] = FirestoreAccountSyncMapper.decodeEvent(encoded)!!
            b.meta = b.meta.copy(
                lastRevision = nextRev,
                generations = b.meta.generations + (request.category to nextGen),
            )
            return SyncAcknowledgement(request.operationId, nextRev, "applied")
        }
    }
}
