package eu.kanade.domain.feedback

import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.data.feedback.*
import eu.kanade.tachiyomi.data.reading.withMangaFeedback
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.tastefusion.model.TasteFusionProfile

class FeedbackTest {
    private val owner = "00000000-0000-0000-0000-000000000001"
    private val other = "00000000-0000-0000-0000-000000000002"
    private fun anime(id: Int = 154274, url: String = "/anime/a") = Anime.create().copy(id = id.toLong(), source = 17, url = url, genre = listOf("Fantasy")).withAnilistId(id)
    private fun target(id: Int = 154274) = FeedbackTarget.anime(anime(id))!!
    private fun episode(number: Int, id: Int = 154274, url: String = "/anime/a") = FeedbackTarget.episode(anime(id,url), Episode.create().copy(animeId = id.toLong(), url = "/episode/$number"))!!
    private fun item(id: Int, genre: String = "Fantasy") = HomeMediaItem(id.toString(), "Title $id", null,null,null,"80","TV","2026",null,genres=listOf(genre), anilistId=id)
    private fun record(target: FeedbackTarget = target(), reaction: Reaction = Reaction.LIKE, version: Long = 1, device: String = owner) = FeedbackRecord(target.key,target,reaction,version,device)
    private fun repo(store: InMemoryPreferenceStore = InMemoryPreferenceStore()) = FeedbackRepository(store, now = { 10 }).also { it.selectAccount(owner) }

    @Test fun `episode feedback remains durable and syncable without card controls`() = runTest {
        val store = InMemoryPreferenceStore()
        val original = repo(store)
        val target = episode(1)
        original.toggle(target, Reaction.DISLIKE)
        val restored = repo(store)
        assertEquals(Reaction.DISLIKE, restored.state.value.document.records[target.key]?.reaction)
        val transport = object : FeedbackTransport {
            override suspend fun exchange(token: String, deviceId: String, records: List<FeedbackRecord>, snapshot: TasteSnapshot?): FeedbackSyncResponse {
                assertEquals(target.key, records.single().targetKey)
                assertEquals(Reaction.DISLIKE, records.single().reaction)
                return FeedbackSyncResponse(records.map { it.copy(pending = false) })
            }
        }
        assertTrue(FeedbackSyncEngine(restored, transport) { FeedbackSession(owner, "test-token") }.sync())
        val record = repo(store).state.value.document.records[target.key]!!
        assertEquals(Reaction.DISLIKE, record.reaction)
        assertFalse(record.pending)
    }

    @Test fun `like toggles to neutral and unlike is mutually exclusive`() {
        val repo = repo(); val t = target()
        repo.toggle(t,Reaction.LIKE); assertEquals(Reaction.LIKE,repo.state.value.document.records[t.key]?.reaction)
        repo.toggle(t,Reaction.LIKE); assertEquals(Reaction.NEUTRAL,repo.state.value.document.records[t.key]?.reaction)
        repo.toggle(t,Reaction.DISLIKE); repo.toggle(t,Reaction.LIKE)
        assertEquals(Reaction.LIKE,repo.state.value.document.records[t.key]?.reaction)
        repo.toggle(t,Reaction.DISLIKE); repo.toggle(t,Reaction.DISLIKE)
        assertEquals(Reaction.NEUTRAL,repo.state.value.document.records[t.key]?.reaction)
    }
    @Test fun `outbox and tombstones survive repository recreation offline`() {
        val store = InMemoryPreferenceStore(); val first = repo(store); first.toggle(target(),Reaction.LIKE); first.toggle(target(),Reaction.LIKE)
        val restored = repo(store)
        assertEquals(Reaction.NEUTRAL,restored.state.value.document.records[target().key]?.reaction)
        assertTrue(restored.state.value.document.records.values.single().pending)
        assertEquals(first.deviceId,restored.deviceId)
    }
    @Test fun `account changes do not copy guest or other user feedback`() {
        val repo = repo(); repo.toggle(target(),Reaction.LIKE)
        repo.selectAccount(other); assertTrue(repo.state.value.document.records.isEmpty())
        repo.toggle(target(),Reaction.DISLIKE,owner); assertTrue(repo.state.value.document.records.isEmpty())
        repo.selectAccount(null); assertTrue(repo.state.value.document.records.isEmpty())
        repo.selectAccount(owner); assertEquals(Reaction.LIKE,repo.state.value.document.records.values.single().reaction)
    }
    @Test fun `stale responses cannot overwrite edits made during upload`() {
        val repo = repo(); repo.toggle(target(),Reaction.LIKE); val sent = repo.state.value.document.records.values.toList()
        repo.toggle(target(),Reaction.DISLIKE)
        repo.applySync(owner,sent,null,FeedbackSyncResponse(listOf(sent.single().copy(version=1000))))
        val latest = repo.state.value.document.records.values.single()
        assertEquals(Reaction.DISLIKE,latest.reaction); assertTrue(latest.pending); assertTrue(latest.version>1000)
    }
    @Test fun `response from old account is ignored`() {
        val repo = repo(); repo.selectAccount(other)
        repo.applySync(owner,emptyList(),null,FeedbackSyncResponse(listOf(record())))
        assertTrue(repo.state.value.document.records.isEmpty())
        repo.selectAccount(owner); assertTrue(repo.state.value.document.records.isEmpty())
    }
    @Test fun `cross device restore accepts newer neutral and rejects old like`() {
        val repo = repo()
        repo.applySync(owner,emptyList(),null,FeedbackSyncResponse(listOf(record(reaction=Reaction.NEUTRAL, version=20))))
        repo.applySync(owner,emptyList(),null,FeedbackSyncResponse(listOf(record(version=10))))
        assertEquals(Reaction.NEUTRAL,repo.state.value.document.records.values.single().reaction)
    }
    @Test fun `same revision converges by device identity`() {
        val repo = repo()
        repo.applySync(owner,emptyList(),null,FeedbackSyncResponse(listOf(record(device=owner))))
        repo.applySync(owner,emptyList(),null,FeedbackSyncResponse(listOf(record(reaction=Reaction.DISLIKE,device=other))))
        assertEquals(Reaction.DISLIKE,repo.state.value.document.records.values.single().reaction)
    }
    @Test fun `anime and episode keys cannot collide across seasons or providers`() {
        assertNotEquals(target().key,episode(1).key)
        assertNotEquals(episode(1).key,episode(2).key)
        assertNotEquals(episode(1).key,episode(1,id=172192).key)
        assertNotEquals(episode(1).key,episode(1,url="/anime/b").key)
        assertNull(FeedbackTarget.episode(anime(),Episode.create().copy(animeId=42,url="/episode/1")))
        assertFalse(episode(1).copy(catalogEntry="/wrong").isValid())
    }
    @Test fun `feedback identity survives memo persistence rather than title or position`() {
        val a=anime(); val encoded=Json.encodeToString(a.memo)
        val restored=a.copy(title="Alternate English title", memo=Json.decodeFromString(encoded))
        assertEquals(target().key,FeedbackTarget.anime(restored)?.key)
        assertEquals("anilist:154274",target().animeKey)
    }
    @Test fun `failed sync keeps durable operations and retry acknowledges exactly once`() = runTest {
        val repo=repo(); repo.toggle(target(),Reaction.LIKE); var calls=0
        val transport=object:FeedbackTransport {
            override suspend fun exchange(token:String,deviceId:String,records:List<FeedbackRecord>,snapshot:TasteSnapshot?):FeedbackSyncResponse {
                calls++; if(calls==1) error("Offline")
                return FeedbackSyncResponse(records.map { it.copy(pending=false) })
            }
        }
        val engine=FeedbackSyncEngine(repo,transport) { FeedbackSession(owner,"test-token") }
        assertFalse(engine.sync()); assertTrue(repo.state.value.document.records.values.single().pending)
        assertTrue(engine.sync()); assertFalse(repo.state.value.document.records.values.single().pending)
        assertEquals(2,calls)
    }
    @Test fun `guest feedback is never uploaded`() = runTest {
        val repo=repo(); repo.selectAccount(null); repo.toggle(target(),Reaction.LIKE)
        val transport=object:FeedbackTransport { override suspend fun exchange(token:String,deviceId:String,records:List<FeedbackRecord>,snapshot:TasteSnapshot?):FeedbackSyncResponse = error("Must not upload") }
        assertTrue(FeedbackSyncEngine(repo,transport) { error("Must not authenticate guest") }.sync())
    }
    @Test fun `mismatched authentication cannot upload another accounts outbox`() = runTest {
        val repo=repo(); repo.toggle(target(),Reaction.LIKE)
        val transport=object:FeedbackTransport { override suspend fun exchange(token:String,deviceId:String,records:List<FeedbackRecord>,snapshot:TasteSnapshot?):FeedbackSyncResponse = error("Wrong account") }
        assertTrue(FeedbackSyncEngine(repo,transport) { FeedbackSession(other,"test-token") }.sync())
        assertTrue(repo.state.value.document.records.values.single().pending)
    }
    @Test fun `profile change blocks feedback upload and response application`() = runTest {
        val repo = repo(); repo.toggle(target(), Reaction.LIKE)
        var allowed = false
        var calls = 0
        val transport = object : FeedbackTransport {
            override suspend fun exchange(token: String, deviceId: String, records: List<FeedbackRecord>, snapshot: TasteSnapshot?): FeedbackSyncResponse {
                calls++
                allowed = false
                return FeedbackSyncResponse(records.map { it.copy(pending = false) })
            }
        }
        val engine = FeedbackSyncEngine(repo, transport, isAllowed = { allowed }) { FeedbackSession(owner, "test-token") }
        assertFalse(engine.sync()); assertEquals(0, calls)
        allowed = true
        assertFalse(engine.sync()); assertEquals(1, calls)
        assertTrue(repo.state.value.document.records.values.single().pending)
    }
    @Test fun `recommendations react to like dislike and neutral without excluding entire franchise`() {
        val engine=LocalAnimeRecommendationEngine(); val liked=record()
        val profile=engine.buildTasteProfile(emptyList(),emptyList(),emptyMap(),feedback=listOf(liked))
        assertEquals(5.0,profile.positiveGenreWeights["fantasy"])
        assertTrue(engine.scoreCandidate(item(2),profile,0.8).totalScore>engine.scoreCandidate(item(3,"Sports"),profile,0.8).totalScore)
        val disliked=liked.copy(reaction=Reaction.DISLIKE)
        val result=engine.computeRecommendations(listOf(item(154274),item(172192)),emptyList(),emptyList(),emptyMap(),feedback=listOf(disliked))
        assertFalse(result.items.any { it.anilistId==154274 }); assertTrue(result.items.any { it.anilistId==172192 })
        val neutral=engine.computeRecommendations(listOf(item(154274)),emptyList(),emptyList(),emptyMap(),feedback=listOf(liked.copy(reaction=Reaction.NEUTRAL)))
        assertTrue(neutral.items.any { it.anilistId==154274 })
    }
    @Test fun `many episode likes are capped and a single episode dislike is contextual`() {
        val records=(1..100).map { record(episode(it)) }
        assertEquals(1.5,records.tasteWeights()["genres"]?.get("fantasy"))
        val disliked=record(episode(1),Reaction.DISLIKE)
        val engine=LocalAnimeRecommendationEngine()
        assertEquals(0.2,engine.buildTasteProfile(emptyList(),emptyList(),emptyMap(),feedback=listOf(disliked)).negativeGenreWeights["fantasy"])
        assertTrue(engine.computeRecommendations(listOf(item(154274)),emptyList(),emptyList(),emptyMap(),feedback=listOf(disliked)).items.isNotEmpty())
    }
    @Test fun `legacy dismissals retain their meaning without creating explicit dislikes`() {
        val store=InMemoryPreferenceStore(); val preferences=RecommendationPreferences(store)
        preferences.dismissAnime("154274","Legacy title")
        assertTrue(preferences.dismissedAnimeIds().get().contains("154274"))
        assertTrue(repo(store).state.value.document.records.isEmpty())
        val restored=LocalAnimeRecommendationEngine().computeRecommendations(listOf(item(154274)),emptyList(),emptyList(),emptyMap(),
            dismissedAnimeIds=preferences.dismissedAnimeIds().get(),feedback=listOf(record()))
        assertTrue(restored.items.isNotEmpty())
    }
    @Test fun `supabase serialization round trips scoped keys revisions and tombstones`() {
        val response=FeedbackSyncResponse(listOf(record(episode(1),Reaction.NEUTRAL)))
        assertEquals(response,Json.decodeFromString<FeedbackSyncResponse>(Json.encodeToString(response)))
        assertTrue(Json.encodeToString(response).contains("target_key"))
    }
    @Test fun `damaged local document is backed up before remote recovery`() {
        val store=InMemoryPreferenceStore()
        store.getString("feedback_v1_$owner").set("{broken")
        val restored=repo(store)
        assertTrue(restored.state.value.document.records.isEmpty())
        assertEquals("{broken",store.getString("feedback_recovery_$owner").get())
    }
    @Test fun `taste snapshots cannot lose edits made during upload`() {
        val repo=repo(); repo.saveSnapshot(owner,TasteSnapshot(positiveGenres=mapOf("fantasy" to 1.0)))
        val sent=repo.state.value.document.snapshot!!
        repo.saveSnapshot(owner,TasteSnapshot(positiveGenres=mapOf("fantasy" to 2.0)))
        repo.applySync(owner,emptyList(),sent,FeedbackSyncResponse(models=mapOf(repo.deviceId to sent.copy(version=1000))))
        val doc=repo.state.value.document
        assertEquals(2.0,doc.snapshot?.positiveGenres?.get("fantasy"))
        assertTrue(doc.snapshotPending); assertTrue(doc.snapshot!!.version>1000)
    }
    @Test fun `cancellation retains pending reactions for next worker`() = runTest {
        val repo=repo(); repo.toggle(target(),Reaction.LIKE)
        val transport=object:FeedbackTransport {
            override suspend fun exchange(token:String,deviceId:String,records:List<FeedbackRecord>,snapshot:TasteSnapshot?):FeedbackSyncResponse = throw kotlinx.coroutines.CancellationException("Worker replaced")
        }
        var cancelled=false
        try { FeedbackSyncEngine(repo,transport) { FeedbackSession(owner,"test-token") }.sync() }
        catch (_: kotlinx.coroutines.CancellationException) { cancelled=true }
        assertTrue(cancelled); assertTrue(repo.state.value.document.records.values.single().pending)
    }

    @Test fun `manga feedback target uses manga prefix and never collides with anime`() {
        val store = InMemoryPreferenceStore()
        val repo = repo(store)
        val animeTarget = target(154274)
        val mangaMedia = AnilistMedia(
            id = 154274,
            idMal = null,
            preferredTitle = "Sample Manga",
            romajiTitle = null,
            englishTitle = "Sample Manga",
            nativeTitle = null,
            synonyms = emptyList(),
            description = "Test",
            status = 1,
            episodes = null,
            seasonYear = 2024,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = listOf("Fantasy", "Action"),
            format = "MANGA",
            averageScore = 88,
        )
        val mangaFromMedia = FeedbackTarget.manga(mangaMedia)!!
        val mangaFromDb = FeedbackTarget.manga(
            Manga.create().copy(
                id = 10L,
                source = 99L,
                url = "/manga/sample",
                title = "Sample Manga",
                genre = listOf("Fantasy"),
                memo = Manga.create().memo.withAnilistId(154274),
            ),
        )!!
        val sourceOnlyManga = FeedbackTarget.manga(
            Manga.create().copy(id = 11L, source = 99L, url = "/manga/source-only", title = "Localish"),
        )!!

        assertTrue(mangaFromMedia.isManga)
        assertTrue(mangaFromMedia.isValid())
        assertTrue(mangaFromMedia.key.startsWith("manga:"))
        assertEquals(mangaFromMedia.key, mangaFromDb.key)
        assertNotEquals(animeTarget.key, mangaFromMedia.key)
        assertTrue(sourceOnlyManga.isManga && sourceOnlyManga.isValid())
        assertTrue(sourceOnlyManga.key.startsWith("manga:provider:99:"))

        repo.toggle(animeTarget, Reaction.LIKE)
        repo.toggle(mangaFromMedia, Reaction.DISLIKE)
        val restored = repo(store)
        assertEquals(Reaction.LIKE, restored.state.value.document.records[animeTarget.key]?.reaction)
        assertEquals(Reaction.DISLIKE, restored.state.value.document.records[mangaFromMedia.key]?.reaction)

        // Toggle same reaction resets manga to NEUTRAL tombstone.
        restored.toggle(mangaFromMedia, Reaction.DISLIKE)
        assertEquals(Reaction.NEUTRAL, restored.state.value.document.records[mangaFromMedia.key]?.reaction)
    }

    @Test fun `manga feedback weights feed YTIE reading profile without leaking to anime`() {
        val repo = repo()
        val mangaLiked = FeedbackTarget.manga(
            Manga.create().copy(
                id = 1L,
                source = 5L,
                url = "/manga/liked",
                genre = listOf("Fantasy"),
                memo = Manga.create().memo.withAnilistId(101),
            ),
        )!!
        val mangaDisliked = FeedbackTarget.manga(
            Manga.create().copy(
                id = 2L,
                source = 5L,
                url = "/manga/disliked",
                genre = listOf("Horror"),
                memo = Manga.create().memo.withAnilistId(202),
            ),
        )!!
        repo.toggle(mangaLiked, Reaction.LIKE)
        repo.toggle(mangaDisliked, Reaction.DISLIKE)
        val records = repo.state.value.document.records.values

        // FeedbackTaste produces +5.0 for LIKE and -5.0 for DISLIKE.
        val weights = records.tasteWeights()["genres"].orEmpty()
        assertEquals(5.0, weights["fantasy"])
        assertEquals(-5.0, weights["horror"])

        // Applied to YTIE reading profile.
        val base = TasteFusionProfile(profileId = "manga")
        val updated = base.withMangaFeedback(records)
        assertTrue(updated.explicitPreferences.preferredFeatureIds.contains("genre.fantasy"))
        assertTrue(updated.explicitPreferences.dislikedFeatureIds.contains("genre.horror"))
        assertTrue(updated.explicitPreferences.favoriteAnimeKeys.contains("anilist_manga:101"))
        assertTrue(updated.explicitPreferences.notInterestedAnimeKeys.contains("anilist_manga:202"))
        assertEquals("LIKE", updated.explicitPreferences.explicitAnimeReactions["anilist_manga:101"])
        assertEquals("DISLIKE", updated.explicitPreferences.explicitAnimeReactions["anilist_manga:202"])

        // Isolated from LocalAnimeRecommendationEngine.
        val animeTaste = LocalAnimeRecommendationEngine().buildTasteProfile(
            emptyList(),
            emptyList(),
            emptyMap(),
            feedback = records,
        )
        assertTrue(animeTaste.positiveGenreWeights.isEmpty())
        assertTrue(animeTaste.negativeGenreWeights.isEmpty())
        assertTrue(animeTaste.dislikedKeys.isEmpty())
    }
}
