package eu.kanade.domain.feedback

import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.tachiyomi.data.feedback.FeedbackSession
import eu.kanade.tachiyomi.data.feedback.FeedbackSyncEngine
import eu.kanade.tachiyomi.data.feedback.FeedbackTransport
import eu.kanade.tachiyomi.data.feedback.FirestoreFeedbackClient
import eu.kanade.tachiyomi.data.feedback.FirestoreFeedbackGateway
import eu.kanade.tachiyomi.data.feedback.FirestoreFeedbackMapper
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId as withMangaAnilistId
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.entries.manga.model.Manga

class FirestoreFeedbackClientTest {

    private val uidA = "firebase_uid_alpha"
    private val uidB = "firebase_uid_beta"

    private fun animeTarget(id: Int = 154587) =
        FeedbackTarget.anime(Anime.create().copy(id = id.toLong(), source = 17L, url = "/anime/$id", genre = listOf("Fantasy")).withAnilistId(id))!!

    private fun mangaTarget(id: Int = 154587) =
        FeedbackTarget.manga(
            Manga.create().copy(
                id = id.toLong(),
                source = 99L,
                url = "/manga/$id",
                genre = listOf("Fantasy"),
                memo = Manga.create().memo.withMangaAnilistId(id),
            ),
        )!!

    @Test
    fun `explicit map serialization preserves anime fields and excludes manga records`() {
        val anime = animeTarget(154587)
        val record = FeedbackRecord(anime.key, anime, Reaction.LIKE, version = 42L, deviceId = "dev-1", pending = true)
        val encoded = FirestoreFeedbackMapper.encodeRecord(record)

        assertEquals(anime.key, encoded["target_key"])
        assertEquals("LIKE", encoded["reaction"])
        assertEquals(42L, encoded["version"])
        assertEquals("dev-1", encoded["device_id"])
        val targetMap = encoded["target"] as Map<*, *>
        assertEquals("anilist:154587", targetMap["anime_key"])
        assertEquals(154587L, targetMap["anilist_id"])
        assertEquals(17L, targetMap["provider_id"])
        assertEquals(listOf("fantasy"), (targetMap["features"] as Map<*, *>)["genres"])

        val decoded = FirestoreFeedbackMapper.decodeRecord(encoded)!!
        assertEquals(record.copy(pending = false), decoded)

        val manga = mangaTarget(154587)
        val mangaRecord = FeedbackRecord(manga.key, manga, Reaction.DISLIKE, version = 50L, deviceId = "dev-1", pending = true)
        assertTrue(FirestoreFeedbackMapper.isMangaRecord(mangaRecord))
        assertNull(FirestoreFeedbackMapper.decodeRecord(FirestoreFeedbackMapper.encodeRecord(mangaRecord)))
    }

    @Test
    fun `unauthenticated FirestoreFeedbackClient fails cleanly`() = runTest {
        val gateway = FakeFirestoreFeedbackGateway()
        val client = FirestoreFeedbackClient(uidProvider = { null }, gatewayProvider = { gateway })
        val error = runCatching { client.exchange("tok", "dev-1", emptyList(), null) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertTrue(gateway.feedbackByUser.isEmpty())
    }

    @Test
    fun `firebase user routes away from guest isolates two UIDs syncs anime and excludes manga`() = runTest {
        val gateway = FakeFirestoreFeedbackGateway()
        val store = InMemoryPreferenceStore()
        var syncScheduled = 0
        val repo = FeedbackRepository(store, scheduleSync = { syncScheduled++ }, now = { 100L })
        var activeUid: String? = uidA
        val firestoreClient = FirestoreFeedbackClient(uidProvider = { activeUid }, gatewayProvider = { gateway }, now = { 200L })
        val supabaseClient = object : FeedbackTransport {
            override suspend fun exchange(token: String, deviceId: String, records: List<FeedbackRecord>, snapshot: TasteSnapshot?): FeedbackSyncResponse {
                error("Supabase client must not be used for FirebaseAuthenticated users")
            }
        }

        val authState = MutableStateFlow<AuthState>(AuthState.FirebaseAuthenticated(AuthUser(uidA, "alpha", "alpha@test.com")))
        val authManager = mockk<AuthManager>()
        every { authManager.state } returns authState

        val accountA = FeedbackSyncEngine.account(authState.value)!!
        assertNotEquals("guest", accountA)
        assertEquals(uidA, accountA)

        // Switching to a Firebase UID starting with "firebase_" must still schedule sync.
        repo.selectAccount(accountA)
        assertEquals(1, syncScheduled)

        val anime = animeTarget(101)
        val manga = mangaTarget(101)
        repo.toggle(anime, Reaction.LIKE)
        assertEquals(2, syncScheduled)
        repo.toggle(manga, Reaction.DISLIKE)
        // Manga toggle must stay local-only and not schedule cloud sync.
        assertEquals(2, syncScheduled)

        val snapshot = TasteSnapshot(version = 10L, positiveGenres = mapOf("fantasy" to 5.0))
        repo.saveSnapshot(uidA, snapshot)

        val engine = FeedbackSyncEngine(
            repository = repo,
            transport = supabaseClient,
            firebaseTransport = firestoreClient,
            session = { FeedbackSyncEngine.session(authManager, firebaseTokenProvider = { uid -> "id_token_$uid" }) },
        )
        assertTrue(engine.sync())

        // Anime record and snapshot synced; manga record excluded from cloud.
        val cloudA = gateway.feedbackByUser[uidA].orEmpty()
        assertEquals(listOf(anime.key), cloudA.keys.toList())
        assertFalse(cloudA.keys.any { it.startsWith("manga:") })
        assertEquals(5.0, gateway.snapshotsByUser[uidA]?.get(repo.deviceId)?.positiveGenres?.get("fantasy"))

        // Anime pending cleared; manga remains local-only.
        val stateAfterA = repo.state.value
        assertFalse(stateAfterA.document.records.getValue(anime.key).pending)
        assertTrue(stateAfterA.document.records.getValue(manga.key).pending)
        assertNull(stateAfterA.lastError)

        // Second Firebase UID is strictly isolated and never sees uidA data.
        activeUid = uidB
        authState.value = AuthState.FirebaseAuthenticated(AuthUser(uidB, "beta", "beta@test.com"))
        repo.selectAccount(FeedbackSyncEngine.account(authState.value))
        assertTrue(repo.state.value.document.records.isEmpty())
        assertTrue(engine.sync())
        assertTrue(repo.state.value.document.records.isEmpty())
        assertTrue(gateway.feedbackByUser[uidB].orEmpty().isEmpty())

        // Switching back to uidA preserves both anime and local manga.
        activeUid = uidA
        authState.value = AuthState.FirebaseAuthenticated(AuthUser(uidA, "alpha", "alpha@test.com"))
        repo.selectAccount(FeedbackSyncEngine.account(authState.value))
        assertEquals(Reaction.LIKE, repo.state.value.document.records[anime.key]?.reaction)
        assertEquals(Reaction.DISLIKE, repo.state.value.document.records[manga.key]?.reaction)
    }

    @Test
    fun `sync failure surfaces cleanly in FeedbackState lastError`() = runTest {
        val repo = FeedbackRepository(InMemoryPreferenceStore(), now = { 10L })
        repo.selectAccount(uidA)
        repo.toggle(animeTarget(202), Reaction.LIKE)
        val failingFirestore = object : FeedbackTransport {
            override suspend fun exchange(token: String, deviceId: String, records: List<FeedbackRecord>, snapshot: TasteSnapshot?): FeedbackSyncResponse {
                throw IllegalStateException("Missing or insufficient permissions.")
            }
        }
        val engine = FeedbackSyncEngine(
            repository = repo,
            transport = failingFirestore,
            firebaseTransport = failingFirestore,
            session = { FeedbackSession(uidA, "id-token", provider = "firebase") },
        )
        assertFalse(engine.sync())
        assertTrue(repo.state.value.syncError)
        assertTrue(repo.state.value.lastError!!.contains("Missing or insufficient permissions."))
    }

    private class FakeFirestoreFeedbackGateway : FirestoreFeedbackGateway {
        val feedbackByUser = mutableMapOf<String, MutableMap<String, FeedbackRecord>>()
        val snapshotsByUser = mutableMapOf<String, MutableMap<String, TasteSnapshot>>()

        override suspend fun upsertFeedbackChunk(uid: String, records: List<FeedbackRecord>) {
            val userMap = feedbackByUser.getOrPut(uid) { linkedMapOf() }
            for (r in records) {
                val existing = userMap[r.targetKey]
                if (existing == null || r.newerThan(existing)) {
                    userMap[r.targetKey] = r.copy(pending = false)
                }
            }
        }

        override suspend fun readAllFeedback(uid: String): List<FeedbackRecord> =
            feedbackByUser[uid]?.values?.toList().orEmpty()

        override suspend fun upsertAndReadSnapshots(
            uid: String,
            deviceId: String,
            snapshot: TasteSnapshot?,
            nowMillis: Long,
        ): Map<String, TasteSnapshot> {
            val map = snapshotsByUser.getOrPut(uid) { linkedMapOf() }
            if (snapshot != null) {
                val existing = map[deviceId]
                if (existing == null || snapshot.version >= existing.version) {
                    map[deviceId] = snapshot
                }
            }
            return map.toMap()
        }
    }
}
