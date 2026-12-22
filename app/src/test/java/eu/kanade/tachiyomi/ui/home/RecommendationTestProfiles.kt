/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.home

import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import io.mockk.every
import io.mockk.mockk
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.library.anime.LibraryAnime
import java.util.Date

/**
 * Encapsulates a complete, isolated user profile with realistic viewing behavior and activity states.
 * Designed for testing and verifying Yakusoku's recommendation system without mutating real user databases.
 */
data class UserProfileData(
    val profileId: String,
    val name: String,
    val description: String,
    val targetGenres: List<String>,
    val library: List<LibraryAnime>,
    val history: List<AnimeHistoryWithRelations>,
    val localAnimeById: Map<Long, Anime>,
    val episodes: List<Episode>,
    val userRatings: Map<Long, Double>,
    val dismissedTokens: Set<String>,
    val expectedTopGenres: List<String>,
    val expectedPreferredCandidateIds: List<String>,
    val expectedDeprioritizedCandidateIds: List<String>,
    val expectedExcludedCandidateIds: List<String>,
)

/**
 * Signal audit report detailing which application signals the current recommendation engine
 * can consume versus signals that cannot currently be represented or consumed.
 */
data class RecommendationSignalAudit(
    val consumedSignals: List<String>,
    val nonConsumedSignals: List<String>,
    val technicalRationale: Map<String, String>,
)

/**
 * Standalone, deterministic test fixtures and profile definitions for recommendation testing.
 */
object RecommendationTestProfiles {

    // =========================================================================
    // Factory Helpers
    // =========================================================================

    fun createAnime(
        id: Long,
        title: String,
        genres: List<String>?,
        favorite: Boolean = true,
        status: Long = SAnime.COMPLETED.toLong(),
        thumbnailUrl: String = "https://example.com/cover_$id.jpg",
        description: String = "Synopsis for $title",
    ): Anime {
        val anime = mockk<Anime>(relaxed = true)
        every { anime.id } returns id
        every { anime.title } returns title
        every { anime.genre } returns genres
        every { anime.favorite } returns favorite
        every { anime.status } returns status
        every { anime.thumbnailUrl } returns thumbnailUrl
        every { anime.description } returns description
        return anime
    }

    fun createLibraryAnime(
        anime: Anime,
        seenCount: Long,
        totalCount: Long,
        lastSeen: Long = System.currentTimeMillis(),
        category: Long = 0L,
        bookmarkCount: Long = 0L,
        fillermarkCount: Long = 0L,
    ): LibraryAnime {
        return LibraryAnime(
            anime = anime,
            category = category,
            totalCount = totalCount,
            seenCount = seenCount,
            bookmarkCount = bookmarkCount,
            fillermarkCount = fillermarkCount,
            latestUpload = 0L,
            episodeFetchedAt = 0L,
            lastSeen = lastSeen,
        )
    }

    fun createHistory(
        id: Long,
        anime: Anime,
        episodeId: Long = anime.id * 1000 + 1,
        episodeNumber: Double = 1.0,
        seenAt: Date = Date(),
    ): AnimeHistoryWithRelations {
        val history = mockk<AnimeHistoryWithRelations>()
        every { history.id } returns id
        every { history.animeId } returns anime.id
        every { history.title } returns anime.title
        every { history.episodeId } returns episodeId
        every { history.episodeNumber } returns episodeNumber
        every { history.seenAt } returns seenAt
        val mockCover = mockk<AnimeCover>(relaxed = true)
        every { history.coverData } returns mockCover
        return history
    }

    fun createEpisode(
        id: Long,
        animeId: Long,
        name: String,
        episodeNumber: Double,
        seen: Boolean,
        lastSecondSeen: Long = if (seen) 1420L else 0L,
        totalSeconds: Long = 1420L,
    ): Episode {
        return Episode.create().copy(
            id = id,
            animeId = animeId,
            name = name,
            episodeNumber = episodeNumber,
            seen = seen,
            lastSecondSeen = lastSecondSeen,
            totalSeconds = totalSeconds,
        )
    }

    fun createCandidate(
        id: String,
        title: String,
        genres: List<String>,
        score: String = "85%",
        year: String = "2024",
        status: String = "Completed",
        format: String = "TV",
        localAnimeId: Long? = null,
        bannerUrl: String? = "https://example.com/banner.jpg",
        coverUrl: String? = "https://example.com/cover.jpg",
        description: String? = "Description for $title",
    ): HomeMediaItem {
        return HomeMediaItem(
            id = id,
            title = title,
            coverUrl = coverUrl,
            bannerUrl = bannerUrl,
            description = description,
            score = score,
            format = format,
            year = year,
            status = status,
            localAnimeId = localAnimeId,
            genres = genres,
        )
    }

    fun createIsolatedPreferences(dismissedTokens: Set<String> = emptySet()): RecommendationPreferences {
        val store = InMemoryPreferenceStore()
        val prefs = RecommendationPreferences(store)
        if (dismissedTokens.isNotEmpty()) {
            prefs.dismissedAnimeIds().set(dismissedTokens)
        }
        return prefs
    }

    // =========================================================================
    // Candidate Catalog Pool (AniDB / AnimeKai realistic entries)
    // =========================================================================

    val candidateCatalog: List<HomeMediaItem> = listOf(
        // Shounen / Action candidates
        createCandidate(
            id = "anidb_9001",
            title = "Chainsaw Man",
            genres = listOf("Action", "Fantasy", "Supernatural"),
            score = "86%",
            year = "2022",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9002",
            title = "Solo Leveling",
            genres = listOf("Action", "Adventure", "Fantasy"),
            score = "85%",
            year = "2024",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9003",
            title = "Black Clover",
            genres = listOf("Action", "Comedy", "Fantasy", "Shounen"),
            score = "81%",
            year = "2021",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9004",
            title = "My Hero Academia Season 7",
            genres = listOf("Action", "Super Power", "Shounen"),
            score = "83%",
            year = "2024",
            status = "Airing",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9022",
            title = "Kaiju No. 8",
            genres = listOf("Action", "Sci-Fi", "Shounen"),
            score = "84%",
            year = "2024",
            status = "Airing",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9024",
            title = "Dandadan",
            genres = listOf("Action", "Comedy", "Supernatural", "Sci-Fi"),
            score = "87%",
            year = "2024",
            status = "Airing",
            format = "TV",
        ),

        // Romance / Drama / Slice-of-Life candidates
        createCandidate(
            id = "anidb_9005",
            title = "The Dangers in My Heart",
            genres = listOf("Comedy", "Romance", "School", "Slice of Life"),
            score = "88%",
            year = "2024",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9006",
            title = "Kimi ni Todoke: From Me to You",
            genres = listOf("Drama", "Romance", "School", "Slice of Life"),
            score = "82%",
            year = "2024",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9007",
            title = "Fruits Basket: The Final",
            genres = listOf("Drama", "Romance", "Slice of Life", "Supernatural"),
            score = "90%",
            year = "2021",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9008",
            title = "Kaguya-sama: Love is War Season 2",
            genres = listOf("Comedy", "Romance", "School", "Psychological"),
            score = "89%",
            year = "2020",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9025",
            title = "A Sign of Affection",
            genres = listOf("Romance", "Slice of Life"),
            score = "82%",
            year = "2024",
            status = "Completed",
            format = "TV",
        ),

        // Psychological / Mystery / Thriller candidates
        createCandidate(
            id = "anidb_9009",
            title = "Pluto",
            genres = listOf("Action", "Mystery", "Psychological", "Sci-Fi"),
            score = "88%",
            year = "2023",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9010",
            title = "Heavenly Delusion",
            genres = listOf("Adventure", "Mystery", "Psychological", "Sci-Fi"),
            score = "85%",
            year = "2023",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9011",
            title = "Summertime Render",
            genres = listOf("Mystery", "Supernatural", "Suspense", "Thriller"),
            score = "86%",
            year = "2022",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9012",
            title = "Shinsekai Yori",
            genres = listOf("Drama", "Horror", "Mystery", "Psychological", "Sci-Fi"),
            score = "84%",
            year = "2013",
            status = "Completed",
            format = "TV",
        ),

        // Mixed Multi-Genre (Action + Sci-Fi + Comedy) candidates
        createCandidate(
            id = "anidb_9013",
            title = "Trigun Stampede",
            genres = listOf("Action", "Comedy", "Sci-Fi"),
            score = "80%",
            year = "2023",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9014",
            title = "Blood Blockade Battlefront",
            genres = listOf("Action", "Comedy", "Fantasy", "Supernatural"),
            score = "79%",
            year = "2015",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9015",
            title = "Kill la Kill",
            genres = listOf("Action", "Comedy", "Sci-Fi"),
            score = "82%",
            year = "2014",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9016",
            title = "Mob Psycho 100 II",
            genres = listOf("Action", "Comedy", "Supernatural"),
            score = "89%",
            year = "2019",
            status = "Completed",
            format = "TV",
        ),

        // General / Other genre candidates (Sports, Music, Fantasy)
        createCandidate(
            id = "anidb_9017",
            title = "Blue Lock",
            genres = listOf("Sports", "Action", "Drama"),
            score = "82%",
            year = "2023",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9018",
            title = "Haikyuu!! To the Top",
            genres = listOf("Sports", "Comedy", "Drama", "School"),
            score = "87%",
            year = "2020",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9019",
            title = "Frieren: Beyond Journey's End",
            genres = listOf("Adventure", "Drama", "Fantasy"),
            score = "93%",
            year = "2024",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9020",
            title = "Bocchi the Rock!",
            genres = listOf("Comedy", "Music", "Slice of Life"),
            score = "88%",
            year = "2022",
            status = "Completed",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9021",
            title = "Delicious in Dungeon",
            genres = listOf("Adventure", "Comedy", "Fantasy"),
            score = "85%",
            year = "2024",
            status = "Ongoing",
            format = "TV",
        ),
        createCandidate(
            id = "anidb_9023",
            title = "Vinland Saga Season 2",
            genres = listOf("Action", "Adventure", "Drama", "Historical"),
            score = "89%",
            year = "2023",
            status = "Completed",
            format = "TV",
        ),

        // Dismissal / Disliked candidates for profile exclusion checks
        createCandidate(
            id = "anidb_8801",
            title = "Boruto: Naruto Next Generations",
            genres = listOf("Action", "Adventure", "Shounen"),
            score = "62%",
            year = "2017",
            status = "Completed",
            format = "TV",
            localAnimeId = 107L,
        ),
        createCandidate(
            id = "anidb_7701",
            title = "Rent-a-Girlfriend",
            genres = listOf("Comedy", "Romance"),
            score = "68%",
            year = "2020",
            status = "Completed",
            format = "TV",
            localAnimeId = 207L,
        ),
        createCandidate(
            id = "anidb_6601",
            title = "Future Diary",
            genres = listOf("Action", "Mystery", "Psychological", "Supernatural", "Thriller"),
            score = "74%",
            year = "2011",
            status = "Completed",
            format = "TV",
            localAnimeId = 307L,
        ),
        createCandidate(
            id = "anidb_5501",
            title = "Ex-Arm",
            genres = listOf("Action", "Sci-Fi"),
            score = "32%",
            year = "2021",
            status = "Completed",
            format = "TV",
            localAnimeId = 407L,
        ),
    )

    // =========================================================================
    // Profile A: Shounen / Action / Adventure Enthusiast
    // =========================================================================

    val profileA: UserProfileData by lazy {
        val anime101 = createAnime(
            101L,
            "Demon Slayer: Kimetsu no Yaiba",
            listOf("Action", "Adventure", "Fantasy", "Shounen", "Supernatural"),
            favorite = true,
        )
        val anime102 = createAnime(
            102L,
            "Jujutsu Kaisen",
            listOf("Action", "Fantasy", "Supernatural", "Shounen"),
            favorite = true,
        )
        val anime103 = createAnime(
            103L,
            "Fullmetal Alchemist: Brotherhood",
            listOf("Action", "Adventure", "Drama", "Fantasy", "Shounen"),
            favorite = true,
        )
        val anime104 = createAnime(104L, "Naruto", listOf("Action", "Adventure", "Fantasy", "Shounen"), favorite = true)
        val anime105 = createAnime(
            105L,
            "Hunter x Hunter (2011)",
            listOf("Action", "Adventure", "Fantasy", "Shounen"),
            favorite = true,
            status = SAnime.ONGOING.toLong(),
        )
        val anime106 = createAnime(
            106L,
            "Bleach",
            listOf("Action", "Adventure", "Supernatural", "Shounen"),
            favorite = false,
            status = SAnime.ONGOING.toLong(),
        )
        val anime107 = createAnime(
            107L,
            "Boruto: Naruto Next Generations",
            listOf("Action", "Adventure", "Shounen"),
            favorite = false,
            status = SAnime.ONGOING.toLong(),
        )

        val localMap = listOf(
            anime101,
            anime102,
            anime103,
            anime104,
            anime105,
            anime106,
            anime107,
        ).associateBy { it.id }

        val library = listOf(
            createLibraryAnime(anime101, seenCount = 26, totalCount = 26),
            createLibraryAnime(anime102, seenCount = 24, totalCount = 24),
            createLibraryAnime(anime103, seenCount = 64, totalCount = 64),
            createLibraryAnime(anime104, seenCount = 220, totalCount = 220),
            createLibraryAnime(anime105, seenCount = 75, totalCount = 148), // Currently watching
            createLibraryAnime(anime106, seenCount = 20, totalCount = 366), // Partially watched
            createLibraryAnime(anime107, seenCount = 5, totalCount = 293), // Dropped / Disliked
        )

        val history = listOf(
            createHistory(1L, anime101, episodeNumber = 26.0),
            createHistory(2L, anime102, episodeNumber = 24.0),
            createHistory(3L, anime103, episodeNumber = 64.0),
            createHistory(4L, anime104, episodeNumber = 1.0),
            createHistory(5L, anime104, episodeNumber = 135.0),
            createHistory(6L, anime104, episodeNumber = 220.0), // Rewatch
            createHistory(
                7L,
                anime105,
                episodeNumber = 75.0,
                seenAt = Date(System.currentTimeMillis() - 3600000L),
            ), // Active watching
            createHistory(8L, anime106, episodeNumber = 20.0),
        )

        val episodes = listOf(
            createEpisode(
                105075L,
                105L,
                "Episode 75",
                75.0,
                seen = false,
                lastSecondSeen = 1200L,
                totalSeconds = 1420L,
            ), // 84.5% progress
            createEpisode(106020L, 106L, "Episode 20", 20.0, seen = true, lastSecondSeen = 1400L, totalSeconds = 1400L),
            createEpisode(107005L, 107L, "Episode 5", 5.0, seen = true, lastSecondSeen = 1380L, totalSeconds = 1400L),
        )

        val userRatings = mapOf(
            101L to 9.5,
            102L to 9.0,
            103L to 10.0,
            104L to 8.5,
            105L to 9.0,
            106L to 7.0,
            107L to 2.0, // Explicit negative rating
        )

        val dismissedTokens = setOf(
            "anidb_8801",
            "8801",
            "title:borutonarutonextgenerations",
        )

        UserProfileData(
            profileId = "profile_a_shounen",
            name = "Profile A (Shounen Enthusiast)",
            description =
            "High positive engagement with Action, Adventure, Fantasy, Shounen. Dropped Boruto with explicit " +
                "negative rating (2.0) and dismissal token.",
            targetGenres = listOf("Action", "Adventure", "Fantasy", "Shounen"),
            library = library,
            history = history,
            localAnimeById = localMap,
            episodes = episodes,
            userRatings = userRatings,
            dismissedTokens = dismissedTokens,
            expectedTopGenres = listOf("action", "adventure", "fantasy", "shounen"),
            expectedPreferredCandidateIds = listOf(
                "anidb_9001",
                "anidb_9002",
                "anidb_9003",
                "anidb_9004",
                "anidb_9022",
            ),
            expectedDeprioritizedCandidateIds = listOf("anidb_9005", "anidb_9006", "anidb_9025"),
            expectedExcludedCandidateIds = listOf("anidb_8801"),
        )
    }

    // =========================================================================
    // Profile B: Romance / Drama / Slice-of-Life Enthusiast
    // =========================================================================

    val profileB: UserProfileData by lazy {
        val anime201 = createAnime(
            201L,
            "Toradora!",
            listOf("Romance", "Drama", "Slice of Life", "School", "Comedy"),
            favorite = true,
        )
        val anime202 = createAnime(
            202L,
            "Your Lie in April",
            listOf("Drama", "Music", "Romance", "School"),
            favorite = true,
        )
        val anime203 = createAnime(
            203L,
            "Clannad: After Story",
            listOf("Drama", "Romance", "Slice of Life", "Supernatural"),
            favorite = true,
        )
        val anime204 = createAnime(
            204L,
            "Kaguya-sama: Love is War",
            listOf("Comedy", "Romance", "School", "Psychological"),
            favorite = true,
        )
        val anime205 = createAnime(
            205L,
            "Horimiya",
            listOf("Romance", "Slice of Life", "School", "Comedy"),
            favorite = true,
            status = SAnime.ONGOING.toLong(),
        )
        val anime206 = createAnime(
            206L,
            "Fruits Basket (2019)",
            listOf(
                "Drama",
                "Romance",
                "Slice of Life",
                "Supernatural",
            ),
            favorite = false,
            status = SAnime.ONGOING.toLong(),
        )
        val anime207 = createAnime(
            207L,
            "Rent-a-Girlfriend",
            listOf("Comedy", "Romance"),
            favorite = false,
            status = SAnime.ONGOING.toLong(),
        )

        val localMap = listOf(
            anime201,
            anime202,
            anime203,
            anime204,
            anime205,
            anime206,
            anime207,
        ).associateBy { it.id }

        val library = listOf(
            createLibraryAnime(anime201, seenCount = 25, totalCount = 25),
            createLibraryAnime(anime202, seenCount = 22, totalCount = 22),
            createLibraryAnime(anime203, seenCount = 24, totalCount = 24),
            createLibraryAnime(anime204, seenCount = 12, totalCount = 12),
            createLibraryAnime(anime205, seenCount = 8, totalCount = 13), // Currently watching
            createLibraryAnime(anime206, seenCount = 6, totalCount = 25), // Partially watched
            createLibraryAnime(anime207, seenCount = 2, totalCount = 12), // Dropped / Disliked
        )

        val history = listOf(
            createHistory(11L, anime201, episodeNumber = 25.0),
            createHistory(12L, anime202, episodeNumber = 22.0),
            createHistory(13L, anime203, episodeNumber = 24.0),
            createHistory(14L, anime204, episodeNumber = 1.0),
            createHistory(15L, anime204, episodeNumber = 6.0),
            createHistory(16L, anime204, episodeNumber = 12.0), // Rewatch
            createHistory(
                17L,
                anime205,
                episodeNumber = 8.0,
                seenAt = Date(System.currentTimeMillis() - 1800000L),
            ), // Active watching
            createHistory(18L, anime206, episodeNumber = 6.0),
        )

        val episodes = listOf(
            createEpisode(
                205008L,
                205L,
                "Episode 8",
                8.0,
                seen = false,
                lastSecondSeen = 1150L,
                totalSeconds = 1400L,
            ), // 82.1% progress
            createEpisode(206006L, 206L, "Episode 6", 6.0, seen = true, lastSecondSeen = 1410L, totalSeconds = 1410L),
            createEpisode(207002L, 207L, "Episode 2", 2.0, seen = true, lastSecondSeen = 1380L, totalSeconds = 1400L),
        )

        val userRatings = mapOf(
            201L to 9.0,
            202L to 9.5,
            203L to 10.0,
            204L to 9.5,
            205L to 8.5,
            206L to 7.5,
            207L to 2.5, // Explicit negative rating
        )

        val dismissedTokens = setOf(
            "anidb_7701",
            "7701",
            "title:rentagirlfriend",
        )

        UserProfileData(
            profileId = "profile_b_romance",
            name = "Profile B (Romance & Slice-of-Life Enthusiast)",
            description =
            "Strong positive engagement with Romance, Drama, Slice of Life, School. Completed Kaguya-sama " +
                "unlocks sequel bonus for Season 2. Disliked and dismissed Rent-a-Girlfriend.",
            targetGenres = listOf("Romance", "Drama", "Slice of Life", "School"),
            library = library,
            history = history,
            localAnimeById = localMap,
            episodes = episodes,
            userRatings = userRatings,
            dismissedTokens = dismissedTokens,
            expectedTopGenres = listOf("romance", "drama", "slice of life", "school"),
            expectedPreferredCandidateIds = listOf(
                "anidb_9005",
                "anidb_9006",
                "anidb_9007",
                "anidb_9008",
                "anidb_9025",
            ),
            expectedDeprioritizedCandidateIds = listOf("anidb_9001", "anidb_9002", "anidb_9013"),
            expectedExcludedCandidateIds = listOf("anidb_7701"),
        )
    }

    // =========================================================================
    // Profile C: Psychological / Mystery / Thriller Enthusiast
    // =========================================================================

    val profileC: UserProfileData by lazy {
        val anime301 = createAnime(
            301L,
            "Death Note",
            listOf("Mystery", "Psychological", "Supernatural", "Thriller"),
            favorite = true,
        )
        val anime302 = createAnime(
            302L,
            "Steins;Gate",
            listOf(
                "Drama",
                "Mystery",
                "Psychological",
                "Sci-Fi",
                "Thriller",
            ),
            favorite = true,
        )
        val anime303 = createAnime(
            303L,
            "Parasyte -the maxim-",
            listOf("Action", "Horror", "Psychological", "Sci-Fi"),
            favorite = true,
        )
        val anime304 = createAnime(
            304L,
            "Psycho-Pass",
            listOf(
                "Action",
                "Mystery",
                "Psychological",
                "Sci-Fi",
                "Thriller",
            ),
            favorite = true,
        )
        val anime305 = createAnime(
            305L,
            "Monster",
            listOf("Drama", "Mystery", "Psychological", "Suspense", "Thriller"),
            favorite = true,
            status = SAnime.ONGOING.toLong(),
        )
        val anime306 = createAnime(
            306L,
            "Erased",
            listOf("Mystery", "Psychological", "Supernatural", "Thriller"),
            favorite = false,
            status = SAnime.ONGOING.toLong(),
        )
        val anime307 = createAnime(
            307L,
            "Future Diary",
            listOf(
                "Action",
                "Mystery",
                "Psychological",
                "Supernatural",
                "Thriller",
            ),
            favorite = false,
            status = SAnime.ONGOING.toLong(),
        )

        val localMap = listOf(
            anime301,
            anime302,
            anime303,
            anime304,
            anime305,
            anime306,
            anime307,
        ).associateBy { it.id }

        val library = listOf(
            createLibraryAnime(anime301, seenCount = 37, totalCount = 37),
            createLibraryAnime(anime302, seenCount = 24, totalCount = 24),
            createLibraryAnime(anime303, seenCount = 24, totalCount = 24),
            createLibraryAnime(anime304, seenCount = 22, totalCount = 22),
            createLibraryAnime(anime305, seenCount = 38, totalCount = 74), // Currently watching
            createLibraryAnime(anime306, seenCount = 4, totalCount = 12), // Partially watched
            createLibraryAnime(anime307, seenCount = 3, totalCount = 26), // Dropped / Disliked
        )

        val history = listOf(
            createHistory(21L, anime301, episodeNumber = 37.0),
            createHistory(22L, anime302, episodeNumber = 24.0),
            createHistory(23L, anime303, episodeNumber = 24.0),
            createHistory(24L, anime304, episodeNumber = 1.0),
            createHistory(25L, anime304, episodeNumber = 11.0),
            createHistory(26L, anime304, episodeNumber = 22.0), // Rewatch
            createHistory(
                27L,
                anime305,
                episodeNumber = 38.0,
                seenAt = Date(System.currentTimeMillis() - 7200000L),
            ), // Active watching
            createHistory(28L, anime306, episodeNumber = 4.0),
        )

        val episodes = listOf(
            createEpisode(
                305038L,
                305L,
                "Episode 38",
                38.0,
                seen = false,
                lastSecondSeen = 1350L,
                totalSeconds = 1440L,
            ), // 93.8% progress
            createEpisode(306004L, 306L, "Episode 4", 4.0, seen = true, lastSecondSeen = 1380L, totalSeconds = 1380L),
            createEpisode(307003L, 307L, "Episode 3", 3.0, seen = true, lastSecondSeen = 1400L, totalSeconds = 1400L),
        )

        val userRatings = mapOf(
            301L to 10.0,
            302L to 10.0,
            303L to 9.0,
            304L to 9.0,
            305L to 9.5,
            306L to 8.0,
            307L to 3.0, // Explicit negative rating
        )

        val dismissedTokens = setOf(
            "anidb_6601",
            "6601",
            "title:futurediary",
        )

        UserProfileData(
            profileId = "profile_c_psychological",
            name = "Profile C (Psychological & Mystery Enthusiast)",
            description =
            "High positive engagement with Psychological, Mystery, Thriller, Suspense, Sci-Fi. Disliked and " +
                "dismissed Future Diary.",
            targetGenres = listOf("Psychological", "Mystery", "Thriller", "Sci-Fi"),
            library = library,
            history = history,
            localAnimeById = localMap,
            episodes = episodes,
            userRatings = userRatings,
            dismissedTokens = dismissedTokens,
            expectedTopGenres = listOf("psychological", "mystery", "thriller", "sci-fi"),
            expectedPreferredCandidateIds = listOf("anidb_9009", "anidb_9010", "anidb_9011", "anidb_9012"),
            expectedDeprioritizedCandidateIds = listOf("anidb_9005", "anidb_9020", "anidb_9025"),
            expectedExcludedCandidateIds = listOf("anidb_6601"),
        )
    }

    // =========================================================================
    // Profile D: Mixed Multi-Genre Viewer (Action + Sci-Fi + Comedy)
    // =========================================================================

    val profileD: UserProfileData by lazy {
        val anime401 = createAnime(401L, "Cowboy Bebop", listOf("Action", "Sci-Fi", "Space"), favorite = true)
        val anime402 = createAnime(402L, "Mob Psycho 100", listOf("Action", "Comedy", "Supernatural"), favorite = true)
        val anime403 = createAnime(403L, "One Punch Man", listOf("Action", "Comedy", "Sci-Fi"), favorite = true)
        val anime404 = createAnime(404L, "Gintama", listOf("Action", "Comedy", "Sci-Fi", "Historical"), favorite = true)
        val anime405 = createAnime(
            405L,
            "Space Dandy",
            listOf("Action", "Comedy", "Sci-Fi", "Space"),
            favorite = true,
            status = SAnime.ONGOING.toLong(),
        )
        val anime406 = createAnime(
            406L,
            "Cyberpunk: Edgerunners",
            listOf("Action", "Sci-Fi"),
            favorite = false,
            status = SAnime.ONGOING.toLong(),
        )
        val anime407 = createAnime(
            407L,
            "Ex-Arm",
            listOf("Action", "Sci-Fi"),
            favorite = false,
            status = SAnime.ONGOING.toLong(),
        )

        val localMap = listOf(
            anime401,
            anime402,
            anime403,
            anime404,
            anime405,
            anime406,
            anime407,
        ).associateBy { it.id }

        val library = listOf(
            createLibraryAnime(anime401, seenCount = 26, totalCount = 26),
            createLibraryAnime(anime402, seenCount = 12, totalCount = 12),
            createLibraryAnime(anime403, seenCount = 12, totalCount = 12),
            createLibraryAnime(anime404, seenCount = 201, totalCount = 201),
            createLibraryAnime(anime405, seenCount = 7, totalCount = 13), // Currently watching
            createLibraryAnime(anime406, seenCount = 4, totalCount = 10), // Partially watched
            createLibraryAnime(anime407, seenCount = 1, totalCount = 12), // Dropped / Disliked
        )

        val history = listOf(
            createHistory(31L, anime401, episodeNumber = 26.0),
            createHistory(32L, anime402, episodeNumber = 12.0),
            createHistory(33L, anime403, episodeNumber = 12.0),
            createHistory(34L, anime404, episodeNumber = 1.0),
            createHistory(35L, anime404, episodeNumber = 50.0),
            createHistory(36L, anime404, episodeNumber = 201.0), // Rewatch
            createHistory(
                37L,
                anime405,
                episodeNumber = 7.0,
                seenAt = Date(System.currentTimeMillis() - 5400000L),
            ), // Active watching
            createHistory(38L, anime406, episodeNumber = 4.0),
        )

        val episodes = listOf(
            createEpisode(
                405007L,
                405L,
                "Episode 7",
                7.0,
                seen = false,
                lastSecondSeen = 1200L,
                totalSeconds = 1420L,
            ), // 84.5% progress
            createEpisode(406004L, 406L, "Episode 4", 4.0, seen = true, lastSecondSeen = 1410L, totalSeconds = 1410L),
            createEpisode(407001L, 407L, "Episode 1", 1.0, seen = true, lastSecondSeen = 1380L, totalSeconds = 1400L),
        )

        val userRatings = mapOf(
            401L to 9.5,
            402L to 9.0,
            403L to 9.0,
            404L to 9.5,
            405L to 8.5,
            406L to 8.0,
            407L to 1.0, // Explicit negative rating
        )

        val dismissedTokens = setOf(
            "anidb_5501",
            "5501",
            "title:exarm",
        )

        UserProfileData(
            profileId = "profile_d_mixed",
            name = "Profile D (Mixed Multi-Genre Enthusiast: Action + Sci-Fi + Comedy)",
            description =
            "Balanced multi-genre interest across Action, Sci-Fi, and Comedy. Completed Mob Psycho 100 unlocks " +
                "sequel bonus for Mob Psycho 100 II. Disliked and dismissed Ex-Arm.",
            targetGenres = listOf("Action", "Sci-Fi", "Comedy"),
            library = library,
            history = history,
            localAnimeById = localMap,
            episodes = episodes,
            userRatings = userRatings,
            dismissedTokens = dismissedTokens,
            expectedTopGenres = listOf("action", "sci-fi", "comedy"),
            expectedPreferredCandidateIds = listOf(
                "anidb_9013",
                "anidb_9014",
                "anidb_9015",
                "anidb_9016",
                "anidb_9024",
            ),
            expectedDeprioritizedCandidateIds = listOf("anidb_9006", "anidb_9025"),
            expectedExcludedCandidateIds = listOf("anidb_5501"),
        )
    }

    /**
     * Returns all four pre-configured user profiles.
     */
    fun getAllProfiles(): List<UserProfileData> = listOf(profileA, profileB, profileC, profileD)

    /**
     * Looks up a user profile by ID.
     */
    fun getProfile(id: String): UserProfileData {
        return getAllProfiles().first { it.profileId.equals(id, ignoreCase = true) }
    }

    // =========================================================================
    // Signal Verification Audit
    // =========================================================================

    val signalAudit: RecommendationSignalAudit = RecommendationSignalAudit(
        consumedSignals = listOf(
            "candidate.genres: Matched against positive and negative taste vectors.",
            "candidate.title: Used for title normalization, franchise deduplication, sequel season gating, and title " +
                "dismissal token matching.",
            "candidate.score: Parsed to normalized score (0.0..1.0) for discovery factor and cold-start ranking.",
            "candidate.year: Parsed release year evaluated relative to referenceYear for freshness factor.",
            "candidate.status: 'Ongoing' / 'Airing' status grants freshness bonus (0.90).",
            "candidate.format: Matched against preferredFormats distribution.",
            "candidate.id / candidate.localAnimeId: Excluded when matching dismissedAnimeIds or negativeAnimeIds.",
            "library.anime.genre: Case-normalized to compute positiveGenreWeights and completed/favorited/rewatched " +
                "genre sets.",
            "library.anime.favorite: Grants +2.0 positive anime weight and populates favoritedGenres for behavior " +
                "affinity.",
            "library.anime.status == SAnime.COMPLETED: Combined with seenCount >= totalCount grants +3.0 completion " +
                "weight and completedGenres.",
            "library.seenCount / library.totalCount: Positive progress signal (+min(2.0, seenCount * 0.2)) and " +
                "completion detection.",
            "history count per anime: First watch +1.5 weight; rewatches (count > 1) grant +1.0 per rewatch and " +
                "populate rewatchedGenres for behavior affinity.",
            "userRatings: Ratings <= 4.0 register negativeAnimeIds and negativeGenreWeights (+3.5/genre penalty); " +
                "ratings >= 7.0 grant +3.0 weight; 5.0..6.9 grant +1.0.",
            "dismissedAnimeIds: Matched against exact ID, raw numeric ID, prefixed ID ('anidb_X'), localAnimeId " +
                "('X'), and normalized title token ('title:xxx').",
            "excludeCompleted / excludeLibrary: Flags to prevent already completed or owned anime from polluting " +
                "discovery rails.",
            "maxPerFranchise: Diversity gate capping maximum recommendations from the same root franchise.",
        ),
        nonConsumedSignals = listOf(
            "Episode.lastSecondSeen & Episode.totalSeconds: Second-level playback timestamp and watch-time counters " +
                "(consumed only by HomeScreenModel Continue Watching row, not the recommendation engine).",
            "AnimeHistoryWithRelations.seenAt / LibraryAnime.lastSeen: Exact timestamp recency / chronological decay " +
                "(engine counts watch occurrences but does not apply time decay).",
            "Explicit tracker 'DROPPED' status enum: Domain Anime entity uses SAnime source statuses; dropped anime " +
                "is signaled via low user ratings (<= 4.0) or dismissal tokens.",
            "LibraryAnime.bookmarkCount & fillermarkCount: Stored in database but not factored into recommendation " +
                "scoring weights.",
            "Anime tags, themes, and studios: Only the 'genre' list and 'title' are parsed by the recommendation " +
                "engine.",
        ),
        technicalRationale = mapOf(
            "Episode.lastSecondSeen" to "LocalAnimeRecommendationEngine operates on LibraryAnime and " +
                "AnimeHistoryWithRelations level. Second-level precision is used by UI continue-watching but not by " +
                "taste profiling.",
            "Temporal Decay" to "The current ranking model uses total event counts and rewatch counts; seenAt " +
                "timestamps are present in AnimeHistoryWithRelations but not yet integrated into exponential decay " +
                "scoring.",
            "Dropped Status" to "Yakusoku's database schema maps Anime status to SAnime publishing statuses " +
                "(ONGOING, COMPLETED). Negative taste preferences are therefore captured through userRatings (<= " +
                "4.0) and RecommendationPreferences dismissal tokens.",
        ),
    )
}
