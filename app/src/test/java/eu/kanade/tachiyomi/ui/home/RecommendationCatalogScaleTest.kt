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

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Date
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Catalog-Scale Recommendation Quality & Latency Evaluation for Yakusoku Milestone 24D.
 *
 * Evaluates LocalAnimeRecommendationEngine under realistic catalog scaling:
 * 1. Realistic Scaled Catalog (150+ diverse entries across 10 distinct genres with incomplete,
 *    malformed, sequel, movie, and special entries).
 * 2. Latency Benchmarking across N = 29, 50, 100, 200, 500 candidates (warm vs cold runs).
 * 3. Formal Information Retrieval (IR) Metrics across Profiles A, B, C, D:
 *    - Precision@10
 *    - Recall@10 and Relative Recall Efficiency
 *    - NDCG@10
 *    - Genre Diversity (Shannon Entropy & Distinct Genre Ratio)
 *    - Catalog Coverage (% of total candidates reachable)
 *    - Franchise Redundancy (maxPerFranchise compliance)
 *    - Ranking Stability (Jaccard and Spearman rank correlation)
 * 4. Milestone 24C (N=29) vs Milestone 24D (N=150) Direct Baseline Comparison.
 * 5. Robustness against missing metadata, malformed genres, and edge-case inputs.
 */
class RecommendationCatalogScaleTest {

    private val engine = LocalAnimeRecommendationEngine()
    private val baselineCatalog29 = RecommendationTestProfiles.candidateCatalog

    // =========================================================================
    // 150-Item Scaled Realistic Anime Catalog
    // =========================================================================

    companion object {
        fun createItem(
            id: String,
            title: String,
            genres: List<String>,
            score: String? = "85%",
            year: String? = "2024",
            status: String? = "Completed",
            format: String? = "TV",
            localAnimeId: Long? = null,
        ): HomeMediaItem {
            return HomeMediaItem(
                id = id,
                title = title,
                coverUrl = "https://example.com/cover_$id.jpg",
                bannerUrl = "https://example.com/banner_$id.jpg",
                description = "Synopsis for $title",
                score = score,
                format = format,
                year = year,
                status = status,
                localAnimeId = localAnimeId,
                genres = genres,
            )
        }

        val scaleCatalog150: List<HomeMediaItem> = listOf(
            // -----------------------------------------------------------------
            // Category 1: Shounen / Action / Adventure (15 items)
            // -----------------------------------------------------------------
            createItem(
                "scale_1001",
                "Chainsaw Man",
                listOf("Action", "Fantasy", "Supernatural"),
                "86%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_1002",
                "Solo Leveling",
                listOf("Action", "Adventure", "Fantasy"),
                "85%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_1003",
                "Black Clover",
                listOf("Action", "Comedy", "Fantasy", "Shounen"),
                "81%",
                "2021",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_1004",
                "My Hero Academia Season 7",
                listOf("Action", "Super Power", "Shounen"),
                "83%",
                "2024",
                "Airing",
                "TV",
            ),
            createItem(
                "scale_1005",
                "Kaiju No. 8",
                listOf("Action", "Sci-Fi", "Shounen"),
                "84%",
                "2024",
                "Airing",
                "TV",
            ),
            createItem(
                "scale_1006",
                "Dandadan",
                listOf("Action", "Comedy", "Supernatural", "Sci-Fi"),
                "87%",
                "2024",
                "Airing",
                "TV",
            ),
            createItem(
                "scale_1007",
                "Wind Breaker",
                listOf("Action", "School", "Shounen"),
                "79%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_1008",
                "Jujutsu Kaisen 0",
                listOf("Action", "Fantasy", "Supernatural"),
                "85%",
                "2021",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_1009",
                "Bleach: Thousand-Year Blood War",
                listOf("Action", "Adventure", "Supernatural", "Shounen"),
                "90%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_1010",
                "Demon Slayer: Kimetsu no Yaiba - The Movie: Mugen Train",
                listOf("Action", "Fantasy", "Shounen"),
                "86%",
                "2020",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_1011",
                "Hell's Paradise",
                listOf("Action", "Adventure", "Fantasy", "Supernatural"),
                "81%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_1012",
                "Shangri-La Frontier",
                listOf("Action", "Adventure", "Fantasy"),
                "80%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_1013",
                "Rurouni Kenshin (2023)",
                listOf("Action", "Historical", "Samurai"),
                "76%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_1014",
                "Dragon Ball Super: Super Hero",
                listOf("Action", "Sci-Fi", "Super Power"),
                "78%",
                "2022",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_1015",
                "Boruto: Naruto Next Generations",
                listOf("Action", "Adventure", "Shounen"),
                "62%",
                "2017",
                "Completed",
                "TV",
                localAnimeId = 107L,
            ),

            // -----------------------------------------------------------------
            // Category 2: Romance / Drama / Slice-of-Life (15 items)
            // -----------------------------------------------------------------
            createItem(
                "scale_2001",
                "The Dangers in My Heart",
                listOf("Comedy", "Romance", "School", "Slice of Life"),
                "88%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_2002",
                "Kimi ni Todoke: From Me to You",
                listOf("Drama", "Romance", "School", "Slice of Life"),
                "82%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_2003",
                "Fruits Basket: The Final",
                listOf("Drama", "Romance", "Slice of Life", "Supernatural"),
                "90%",
                "2021",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_2004",
                "Kaguya-sama: Love is War Season 2",
                listOf("Comedy", "Romance", "School", "Psychological"),
                "89%",
                "2020",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_2005",
                "A Sign of Affection",
                listOf("Romance", "Slice of Life"),
                "82%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_2006",
                "My Dress-Up Darling",
                listOf("Comedy", "Romance", "Slice of Life"),
                "83%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_2007",
                "Horimiya: The Missing Pieces",
                listOf("Comedy", "Romance", "School", "Slice of Life"),
                "82%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_2008",
                "Insomniacs After School",
                listOf("Romance", "School", "Slice of Life"),
                "80%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_2009",
                "The Fragrant Flower Blooms With Dignity",
                listOf("Drama", "Romance", "School"),
                null,
                "2025",
                "Upcoming",
                "TV",
            ), // Missing score
            createItem(
                "scale_2010",
                "A Silent Voice",
                listOf("Drama", "Romance", "School"),
                "89%",
                "2016",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_2011",
                "Your Name.",
                listOf("Drama", "Romance", "Supernatural"),
                "89%",
                "2016",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_2012",
                "My Love Story with Yamada-kun at Lv999",
                listOf("Comedy", "Romance", "Video Game"),
                "79%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_2013",
                "Josee, the Tiger and the Fish",
                listOf("Drama", "Romance"),
                "84%",
                "2020",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_2014",
                "Oregairu Climax",
                listOf("Comedy", "Drama", "Romance", "School"),
                "84%",
                "2020",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_2015",
                "Rent-a-Girlfriend",
                listOf("Comedy", "Romance"),
                "68%",
                "2020",
                "Completed",
                "TV",
                localAnimeId = 207L,
            ),

            // -----------------------------------------------------------------
            // Category 3: Psychological / Mystery / Thriller (15 items)
            // -----------------------------------------------------------------
            createItem(
                "scale_3001",
                "Pluto",
                listOf("Action", "Mystery", "Psychological", "Sci-Fi"),
                "88%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3002",
                "Heavenly Delusion",
                listOf("Adventure", "Mystery", "Psychological", "Sci-Fi"),
                "85%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3003",
                "Summertime Render",
                listOf("Mystery", "Supernatural", "Suspense", "Thriller"),
                "86%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3004",
                "Shinsekai Yori",
                listOf("Drama", "Horror", "Mystery", "Psychological", "Sci-Fi"),
                "84%",
                "2013",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3005",
                "Monster",
                listOf("Drama", "Mystery", "Psychological", "Suspense", "Thriller"),
                "91%",
                "2004",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3006",
                "Steins;Gate 0",
                listOf("Drama", "Mystery", "Psychological", "Sci-Fi", "Thriller"),
                "85%",
                "2018",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3007",
                "Psycho-Pass 2",
                listOf(
                    "Action",
                    "Mystery",
                    "Psychological",
                    "Sci-Fi",
                    "Thriller",
                ),
                "73%",
                "2014",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3008",
                "Odd Taxi",
                listOf("Mystery", "Psychological", "Suspense"),
                "87%",
                "2021",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3009",
                "Link Click",
                listOf("Drama", "Mystery", "Supernatural", "Suspense"),
                "87%",
                "2021",
                "Completed",
                "ONA",
            ),
            createItem(
                "scale_3010",
                "Perfect Blue",
                listOf("Drama", "Horror", "Mystery", "Psychological"),
                "85%",
                "1997",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_3011",
                "The Promised Neverland",
                listOf("Horror", "Mystery", "Psychological", "Suspense"),
                "85%",
                "2019",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3012",
                "Ergo Proxy",
                listOf("Mystery", "Psychological", "Sci-Fi"),
                "79%",
                "2006",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3013",
                "Paprika",
                listOf("Fantasy", "Mystery", "Psychological", "Sci-Fi"),
                "81%",
                "2006",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_3014",
                "Death Parade",
                listOf("Drama", "Mystery", "Psychological", "Supernatural"),
                "81%",
                "2015",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_3015",
                "Future Diary",
                listOf(
                    "Action",
                    "Mystery",
                    "Psychological",
                    "Supernatural",
                    "Thriller",
                ),
                "74%",
                "2011",
                "Completed",
                "TV",
                localAnimeId = 307L,
            ),

            // -----------------------------------------------------------------
            // Category 4: Sci-Fi / Cyberpunk / Space (15 items)
            // -----------------------------------------------------------------
            createItem(
                "scale_4001",
                "Trigun Stampede",
                listOf("Action", "Comedy", "Sci-Fi"),
                "80%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4002",
                "Blood Blockade Battlefront",
                listOf("Action", "Comedy", "Fantasy", "Supernatural"),
                "79%",
                "2015",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4003",
                "Kill la Kill",
                listOf("Action", "Comedy", "Sci-Fi"),
                "82%",
                "2014",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4004",
                "Cyberpunk: Edgerunners",
                listOf("Action", "Sci-Fi"),
                "86%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4005",
                "Vivy: Fluorite Eye's Song",
                listOf("Action", "Music", "Sci-Fi", "Suspense"),
                "84%",
                "2021",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4006",
                "Ghost in the Shell: Stand Alone Complex",
                listOf("Action", "Mystery", "Sci-Fi"),
                "85%",
                "2002",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4007",
                "Psycho-Pass 3",
                listOf("Action", "Mystery", "Psychological", "Sci-Fi"),
                "75%",
                "2019",
                "Completed",
                "TV",
            ),
            createItem("scale_4008", "Akudama Drive", listOf("Action", "Sci-Fi"), "76%", "2020", "Completed", "TV"),
            createItem(
                "scale_4009",
                "Planetes",
                listOf("Drama", "Romance", "Sci-Fi", "Space"),
                "83%",
                "2003",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4010",
                "Space Brothers",
                listOf("Comedy", "Drama", "Sci-Fi", "Slice of Life"),
                "85%",
                "2012",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4011",
                "Astra Lost in Space",
                listOf("Adventure", "Mystery", "Sci-Fi", "Space"),
                "81%",
                "2019",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4012",
                "Space Dandy Season 2",
                listOf("Comedy", "Sci-Fi", "Space"),
                "82%",
                "2014",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4013",
                "Deca-Dence",
                listOf("Action", "Adventure", "Sci-Fi"),
                "74%",
                "2020",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4014",
                "Megalo Box 2: Nomad",
                listOf("Action", "Drama", "Sci-Fi", "Sports"),
                "82%",
                "2021",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_4015",
                "Ex-Arm",
                listOf("Action", "Sci-Fi"),
                "32%",
                "2021",
                "Completed",
                "TV",
                localAnimeId = 407L,
            ),

            // -----------------------------------------------------------------
            // Category 5: Slice of Life / Iyashikei / Music (15 items)
            // -----------------------------------------------------------------
            createItem(
                "scale_5001",
                "Bocchi the Rock!",
                listOf("Comedy", "Music", "Slice of Life"),
                "88%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_5002",
                "Yuru Camp Season 3",
                listOf("Comedy", "Slice of Life"),
                "83%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_5003",
                "Non Non Biyori Nonstop",
                listOf("Comedy", "Slice of Life"),
                "83%",
                "2021",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_5004",
                "A Place Further Than the Universe",
                listOf("Adventure", "Comedy", "Drama", "Slice of Life"),
                "88%",
                "2018",
                "Completed",
                "TV",
            ),
            createItem("scale_5005", "Barakamon", listOf("Comedy", "Slice of Life"), "84%", "2014", "Completed", "TV"),
            createItem(
                "scale_5006",
                "K-On! Season 2",
                listOf("Comedy", "Music", "School", "Slice of Life"),
                "83%",
                "2010",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_5007",
                "Hibike! Euphonium 3",
                listOf("Drama", "Music", "School"),
                "85%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_5008",
                "Violet Evergarden: The Movie",
                listOf("Drama", "Fantasy", "Slice of Life"),
                "89%",
                "2020",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_5009",
                "March Comes In like a Lion Season 2",
                listOf("Drama", "Slice of Life"),
                "90%",
                "2017",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_5010",
                "Mushishi: Zoku Shou",
                listOf(
                    "Adventure",
                    "Fantasy",
                    "Mystery",
                    "Slice of Life",
                    "Supernatural",
                ),
                "88%",
                "2014",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_5011",
                "Deaimon: Recipe for Happiness",
                listOf("Gourmet", "Slice of Life"),
                "75%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem("scale_5012", "Super Cub", listOf("Slice of Life"), "74%", "2021", "Completed", "TV"),
            createItem(
                "scale_5013",
                "Skip and Loafer",
                listOf("Comedy", "Romance", "School", "Slice of Life"),
                "82%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_5014",
                "Do It Yourself!!",
                listOf("Comedy", "Slice of Life"),
                "74%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_5015",
                "Pupa",
                listOf("Fantasy", "Horror", "Psychological"),
                "34%",
                "2014",
                "Completed",
                "TV",
            ),

            // -----------------------------------------------------------------
            // Category 6: Sports (15 items)
            // -----------------------------------------------------------------
            createItem(
                "scale_6001",
                "Blue Lock",
                listOf("Sports", "Action", "Drama"),
                "82%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_6002",
                "Haikyuu!! To the Top",
                listOf("Sports", "Comedy", "Drama", "School"),
                "87%",
                "2020",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_6003",
                "Haikyuu!! The Dumpster Battle",
                listOf("Sports", "Comedy", "Drama", "School"),
                "85%",
                "2024",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_6004",
                "Kuroko's Basketball Season 3",
                listOf("Sports", "Comedy", "School"),
                "83%",
                "2015",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_6005",
                "Run with the Wind",
                listOf("Sports", "Comedy", "Drama"),
                "84%",
                "2018",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_6006",
                "Ping Pong the Animation",
                listOf("Sports", "Drama", "Psychological"),
                "86%",
                "2014",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_6007",
                "Hajime no Ippo: Rising",
                listOf("Sports", "Action", "Comedy", "Drama"),
                "86%",
                "2013",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_6008",
                "Slam Dunk",
                listOf("Sports", "Comedy", "Drama", "School"),
                "85%",
                "1993",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_6009",
                "The First Slam Dunk",
                listOf("Sports", "Drama"),
                "88%",
                "2022",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_6010",
                "Diamond no Ace: Act II",
                listOf("Sports", "Comedy", "School"),
                "82%",
                "2019",
                "Completed",
                "TV",
            ),
            createItem("scale_6011", "Aoashi", listOf("Sports", "Drama"), "82%", "2022", "Completed", "TV"),
            createItem(
                "scale_6012",
                "Tsurune: The Linking Shot",
                listOf("Sports", "Drama", "School"),
                "80%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_6013",
                "Chihayafuru 3",
                listOf("Sports", "Drama", "Game"),
                "85%",
                "2019",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_6014",
                "Yuri!!! on Ice",
                listOf("Sports", "Comedy", "Drama"),
                "79%",
                "2016",
                "Completed",
                "TV",
            ),
            createItem("scale_6015", "Sk8 the Infinity", listOf("Sports", "Comedy"), "80%", "2021", "Completed", "TV"),

            // -----------------------------------------------------------------
            // Category 7: Comedy / Parody / Gag (15 items)
            // -----------------------------------------------------------------
            createItem(
                "scale_7001",
                "Mob Psycho 100 II",
                listOf("Action", "Comedy", "Supernatural"),
                "89%",
                "2019",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_7002",
                "Konosuba: God's Blessing on this Wonderful World! 3",
                listOf("Adventure", "Comedy", "Fantasy"),
                "85%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_7003",
                "Spy x Family Season 2",
                listOf("Action", "Comedy"),
                "82%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_7004",
                "The Disastrous Life of Saiki K. Season 2",
                listOf("Comedy", "Supernatural"),
                "85%",
                "2018",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_7005",
                "Grand Blue Dreaming",
                listOf("Comedy", "Slice of Life"),
                "84%",
                "2018",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_7006",
                "Daily Lives of High School Boys",
                listOf("Comedy", "School", "Slice of Life"),
                "82%",
                "2012",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_7007",
                "Nichijou - My Ordinary Life",
                listOf("Comedy", "School", "Slice of Life"),
                "85%",
                "2011",
                "Completed",
                "TV",
            ),
            createItem("scale_7008", "Asobi Asobase", listOf("Comedy", "School"), "81%", "2018", "Completed", "TV"),
            createItem(
                "scale_7009",
                "Hinamatsuri",
                listOf("Comedy", "Sci-Fi", "Slice of Life", "Supernatural"),
                "81%",
                "2018",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_7010",
                "Mashle: Magic and Muscles Season 2",
                listOf("Action", "Comedy", "Fantasy"),
                "78%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_7011",
                "Gintama: The Final",
                listOf("Action", "Comedy", "Historical", "Sci-Fi"),
                "90%",
                "2021",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_7012",
                "Uncle from Another World",
                listOf("Adventure", "Comedy", "Fantasy"),
                "78%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_7013",
                "The Way of the Househusband",
                listOf("Comedy", "Slice of Life"),
                "71%",
                "2021",
                "Completed",
                "ONA",
            ),
            createItem(
                "scale_7014",
                "Detroit Metal City",
                listOf("Comedy", "Music"),
                "81%",
                "2008",
                "Completed",
                "OVA",
            ),
            createItem("scale_7015", "Skelter+Heaven", listOf("Action", "Sci-Fi"), "18%", "2004", "Completed", "OVA"),

            // -----------------------------------------------------------------
            // Category 8: Fantasy / Adventure (15 items)
            // -----------------------------------------------------------------
            createItem(
                "scale_8001",
                "Frieren: Beyond Journey's End",
                listOf("Adventure", "Drama", "Fantasy"),
                "93%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8002",
                "Delicious in Dungeon",
                listOf("Adventure", "Comedy", "Fantasy"),
                "85%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8003",
                "Made in Abyss: The Golden City of the Scorching Sun",
                listOf("Adventure", "Drama", "Fantasy", "Mystery", "Sci-Fi"),
                "87%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8004",
                "Ranking of Kings",
                listOf("Adventure", "Fantasy"),
                "86%",
                "2021",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8005",
                "Land of the Lustrous",
                listOf("Action", "Drama", "Fantasy", "Mystery"),
                "84%",
                "2017",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8006",
                "Spice and Wolf: Merchant Meets the Wise Wolf",
                listOf("Adventure", "Fantasy", "Romance"),
                "82%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8007",
                "Dorohedoro",
                listOf("Action", "Comedy", "Fantasy", "Horror"),
                "81%",
                "2020",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8008",
                "Vinland Saga Season 2",
                listOf("Action", "Adventure", "Drama", "Historical"),
                "89%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8009",
                "Princess Mononoke",
                listOf("Action", "Adventure", "Fantasy"),
                "89%",
                "1997",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_8010",
                "Spirited Away",
                listOf("Adventure", "Drama", "Supernatural"),
                "88%",
                "2001",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_8011",
                "Mushishi Special: Hihamukage",
                listOf("Adventure", "Fantasy", "Mystery"),
                "84%",
                "2014",
                "Completed",
                "SPECIAL",
            ),
            createItem(
                "scale_8012",
                "Helck",
                listOf("Action", "Adventure", "Comedy", "Fantasy"),
                "74%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8013",
                "To Your Eternity Season 2",
                listOf("Adventure", "Drama", "Supernatural"),
                "78%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8014",
                "Somali and the Forest Spirit",
                listOf("Adventure", "Fantasy", "Slice of Life"),
                "77%",
                "2020",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_8015",
                "Gibiate",
                listOf("Action", "Fantasy", "Horror"),
                "39%",
                "2020",
                "Completed",
                "TV",
            ),

            // -----------------------------------------------------------------
            // Category 9: Isekai / Reincarnation (15 items)
            // -----------------------------------------------------------------
            createItem(
                "scale_9001",
                "Mushoku Tensei: Jobless Reincarnation Season 2",
                listOf("Adventure", "Drama", "Fantasy"),
                "86%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9002",
                "That Time I Got Reincarnated as a Slime Season 3",
                listOf("Action", "Adventure", "Comedy", "Fantasy"),
                "82%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9003",
                "Re:Zero - Starting Life in Another World Season 3",
                listOf("Drama", "Fantasy", "Psychological", "Suspense"),
                "85%",
                "2024",
                "Airing",
                "TV",
            ),
            createItem(
                "scale_9004",
                "The Eminence in Shadow 2nd Season",
                listOf("Action", "Comedy", "Fantasy"),
                "83%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9005",
                "Overlord IV",
                listOf("Action", "Adventure", "Fantasy"),
                "79%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9006",
                "Ascendance of a Bookworm Season 3",
                listOf("Fantasy", "Slice of Life"),
                "81%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9007",
                "No Game No Life: Zero",
                listOf("Drama", "Fantasy", "Supernatural"),
                "82%",
                "2017",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_9008",
                "Campfire Cooking in Another World",
                listOf("Adventure", "Comedy", "Fantasy", "Gourmet"),
                "77%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9009",
                "The Wrong Way to Use Healing Magic",
                listOf("Action", "Adventure", "Fantasy"),
                "75%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9010",
                "Shangri-La Frontier Season 2",
                listOf("Action", "Adventure", "Fantasy"),
                "82%",
                "2024",
                "Airing",
                "TV",
            ),
            createItem(
                "scale_9011",
                "Re:Zero - Starting Life in Another World: Memory Snow",
                listOf("Comedy", "Fantasy"),
                "73%",
                "2018",
                "Completed",
                "OVA",
            ),
            createItem(
                "scale_9012",
                "The Saga of Tanya the Evil: The Movie",
                listOf("Action", "Fantasy"),
                "80%",
                "2019",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_9013",
                "Tsukimichi: Moonlit Fantasy Season 2",
                listOf("Action", "Adventure", "Comedy", "Fantasy"),
                "77%",
                "2024",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9014",
                "Skeleton Knight in Another World",
                listOf("Action", "Fantasy"),
                "71%",
                "2022",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9015",
                "Isekai Cheat Magician",
                listOf("Action", "Adventure", "Fantasy"),
                "53%",
                "2019",
                "Completed",
                "TV",
            ),

            // -----------------------------------------------------------------
            // Category 10: Mecha / Military / Sci-Fi (15 items)
            // -----------------------------------------------------------------
            createItem(
                "scale_9501",
                "Neon Genesis Evangelion",
                listOf(
                    "Action",
                    "Drama",
                    "Mecha",
                    "Psychological",
                    "Sci-Fi",
                ),
                "83%",
                "1995",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9502",
                "Evangelion: 3.0+1.0 Thrice Upon a Time",
                listOf("Action", "Drama", "Mecha", "Psychological", "Sci-Fi"),
                "86%",
                "2021",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_9503",
                "Code Geass: Lelouch of the Rebellion R2",
                listOf("Action", "Drama", "Mecha", "Sci-Fi"),
                "89%",
                "2008",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9504",
                "86 Eighty-Six Part 2",
                listOf("Action", "Drama", "Mecha", "Sci-Fi"),
                "87%",
                "2021",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9505",
                "Mobile Suit Gundam: Iron-Blooded Orphans",
                listOf("Action", "Drama", "Mecha", "Sci-Fi"),
                "81%",
                "2015",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9506",
                "Mobile Suit Gundam: The Witch from Mercury Season 2",
                listOf("Action", "Drama", "Mecha", "Sci-Fi"),
                "80%",
                "2023",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9507",
                "Tengen Toppa Gurren Lagann",
                listOf("Action", "Adventure", "Comedy", "Mecha", "Sci-Fi"),
                "86%",
                "2007",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9508",
                "Gurren Lagann The Movie: The Lights in the Sky Are Stars",
                listOf("Action", "Mecha", "Sci-Fi"),
                "86%",
                "2009",
                "Completed",
                "MOVIE",
            ),
            createItem(
                "scale_9509",
                "Aldnoah.Zero",
                listOf("Action", "Mecha", "Sci-Fi"),
                "74%",
                "2014",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9510",
                "SSSS.Gridman",
                listOf("Action", "Mecha", "Sci-Fi"),
                "73%",
                "2018",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9511",
                "Knights of Sidonia",
                listOf("Action", "Mecha", "Sci-Fi"),
                "77%",
                "2014",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9512",
                "Eureka Seven",
                listOf(
                    "Action",
                    "Adventure",
                    "Drama",
                    "Mecha",
                    "Romance",
                    "Sci-Fi",
                ),
                "81%",
                "2005",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9513",
                "Macross Frontier",
                listOf("Action", "Mecha", "Music", "Romance", "Sci-Fi"),
                "79%",
                "2008",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9514",
                "Full Metal Panic! The Second Raid",
                listOf("Action", "Comedy", "Mecha"),
                "81%",
                "2005",
                "Completed",
                "TV",
            ),
            createItem(
                "scale_9515",
                "Mars of Destruction",
                listOf("Action", "Sci-Fi"),
                "19%",
                "2005",
                "Completed",
                "OVA",
            ),
        )
    }

    /**
     * Synthesizes a deterministic catalog of size [size] for scaling benchmarks.
     */
    fun getCatalogForScale(size: Int): List<HomeMediaItem> {
        if (size <= 29) {
            return baselineCatalog29.take(size)
        }
        if (size <= 150) {
            return scaleCatalog150.take(size)
        }
        // Expand beyond 150 deterministically
        val list = scaleCatalog150.toMutableList()
        val genresPool = listOf(
            listOf("Action", "Adventure", "Fantasy"),
            listOf("Romance", "Drama", "School"),
            listOf("Psychological", "Mystery", "Thriller"),
            listOf("Sci-Fi", "Action", "Mecha"),
            listOf("Comedy", "Slice of Life"),
            listOf("Sports", "School", "Drama"),
            listOf("Fantasy", "Isekai", "Adventure"),
        )
        for (i in 151..size) {
            val genreIdx = (i % genresPool.size)
            val scoreVal = 70 + (i % 25)
            val yearVal = 2015 + (i % 10)
            list.add(
                createItem(
                    id = "synth_$i",
                    title = "Synthetic Anime Chronicle $i",
                    genres = genresPool[genreIdx],
                    score = "$scoreVal%",
                    year = "$yearVal",
                    status = if (i % 5 == 0) "Airing" else "Completed",
                    format = if (i % 8 == 0) "MOVIE" else "TV",
                ),
            )
        }
        return list
    }

    // =========================================================================
    // Metric Computation Utilities (Strict IR Formulas)
    // =========================================================================

    private fun log2(x: Double): Double = ln(x) / ln(2.0)

    private fun getRelevanceGrade(item: HomeMediaItem, profile: UserProfileData): Int {
        if (profile.expectedExcludedCandidateIds.contains(item.id)) return 0
        if (profile.dismissedTokens.contains(item.id)) return 0

        val itemGenres = item.genres.map { it.lowercase().trim() }.toSet()
        val targetGenres = profile.targetGenres.map { it.lowercase().trim() }.toSet()
        val targetMatchCount = itemGenres.intersect(targetGenres).size

        if (profile.expectedPreferredCandidateIds.contains(item.id)) return 3
        if (targetMatchCount >= 2) return 3
        if (targetMatchCount == 1) return 2

        return 0
    }

    private fun isRelevant(item: HomeMediaItem, profile: UserProfileData): Boolean {
        return getRelevanceGrade(item, profile) >= 2
    }

    private fun computePrecisionAtK(items: List<HomeMediaItem>, profile: UserProfileData, k: Int = 10): Double {
        val topK = items.take(k)
        if (topK.isEmpty()) return 0.0
        val relevantCount = topK.count { isRelevant(it, profile) }
        return relevantCount.toDouble() / topK.size.toDouble()
    }

    private fun computeRecallAtK(
        items: List<HomeMediaItem>,
        profile: UserProfileData,
        catalog: List<HomeMediaItem>,
        k: Int = 10,
    ): Double {
        val topK = items.take(k)
        val eligibleCatalog = catalog.filter { item ->
            !profile.expectedExcludedCandidateIds.contains(item.id) &&
                !profile.dismissedTokens.contains(item.id)
        }
        val totalRelevantInCatalog = eligibleCatalog.count { isRelevant(it, profile) }
        if (totalRelevantInCatalog == 0) return 1.0
        val relevantInTopK = topK.count { isRelevant(it, profile) }
        return relevantInTopK.toDouble() / totalRelevantInCatalog.toDouble()
    }

    private fun computeTheoreticalMaxRecallAtK(
        profile: UserProfileData,
        catalog: List<HomeMediaItem>,
        k: Int = 10,
    ): Double {
        val eligibleCatalog = catalog.filter { item ->
            !profile.expectedExcludedCandidateIds.contains(item.id) &&
                !profile.dismissedTokens.contains(item.id)
        }
        val totalRelevant = eligibleCatalog.count { isRelevant(it, profile) }
        if (totalRelevant == 0) return 1.0
        return minOf(1.0, k.toDouble() / totalRelevant.toDouble())
    }

    private fun computeDCG(grades: List<Int>, k: Int = 10): Double {
        var dcg = 0.0
        val limit = minOf(k, grades.size)
        for (i in 0 until limit) {
            val rel = grades[i].toDouble()
            val gain = 2.0.pow(rel) - 1.0
            val discount = log2(i + 2.0)
            dcg += gain / discount
        }
        return dcg
    }

    private fun computeNDCGAtK(
        items: List<HomeMediaItem>,
        profile: UserProfileData,
        catalog: List<HomeMediaItem>,
        k: Int = 10,
    ): Double {
        val topK = items.take(k)
        val actualGrades = topK.map { getRelevanceGrade(it, profile) }
        val actualDCG = computeDCG(actualGrades, k)

        val eligibleCatalog = catalog.filter { item ->
            !profile.expectedExcludedCandidateIds.contains(item.id) &&
                !profile.dismissedTokens.contains(item.id)
        }
        val idealGrades = eligibleCatalog.map { getRelevanceGrade(it, profile) }.sortedDescending()
        val idealDCG = computeDCG(idealGrades, k)

        return if (idealDCG > 0.0) (actualDCG / idealDCG).coerceIn(0.0, 1.0) else 1.0
    }

    private fun computeJaccard(list1: List<String>, list2: List<String>): Double {
        val s1 = list1.toSet()
        val s2 = list2.toSet()
        val union = s1.union(s2).size
        return if (union == 0) 1.0 else s1.intersect(s2).size.toDouble() / union.toDouble()
    }

    private fun computeGenreEntropy(items: List<HomeMediaItem>): Double {
        val genreTokens = items.flatMap { it.genres.map { g -> g.lowercase().trim() } }.filter { it.isNotBlank() }
        if (genreTokens.isEmpty()) return 0.0
        val counts = genreTokens.groupingBy { it }.eachCount()
        val total = genreTokens.size.toDouble()
        return -counts.values.sumOf { count ->
            val p = count.toDouble() / total
            p * ln(p)
        }
    }

    private fun computeDistinctGenreRatio(items: List<HomeMediaItem>): Double {
        val genreTokens = items.flatMap { it.genres.map { g -> g.lowercase().trim() } }.filter { it.isNotBlank() }
        if (genreTokens.isEmpty()) return 0.0
        val uniqueGenres = genreTokens.toSet().size
        return uniqueGenres.toDouble() / genreTokens.size.toDouble()
    }

    private fun computeSpearmanRankCorrelation(listA: List<String>, listB: List<String>): Double {
        val allItems = (listA + listB).distinct()
        val rankA = allItems.map { item ->
            val idx = listA.indexOf(item)
            if (idx >= 0) (idx + 1).toDouble() else (listA.size + 1).toDouble()
        }
        val rankB = allItems.map { item ->
            val idx = listB.indexOf(item)
            if (idx >= 0) (idx + 1).toDouble() else (listB.size + 1).toDouble()
        }

        val n = allItems.size.toDouble()
        if (n <= 1.0) return 1.0

        val meanA = rankA.average()
        val meanB = rankB.average()

        var num = 0.0
        var denA = 0.0
        var denB = 0.0
        for (i in allItems.indices) {
            val diffA = rankA[i] - meanA
            val diffB = rankB[i] - meanB
            num += diffA * diffB
            denA += diffA * diffA
            denB += diffB * diffB
        }
        val den = sqrt(denA * denB)
        return if (den > 0.0) (num / den).coerceIn(-1.0, 1.0) else 1.0
    }

    // =========================================================================
    // LATENCY BENCHMARKING ACROSS CATALOG SIZES (N = 29, 50, 100, 200, 500)
    // =========================================================================

    data class LatencyStats(
        val size: Int,
        val coldMs: Double,
        val warmMinMs: Double,
        val warmMedianMs: Double,
        val warmP95Ms: Double,
        val warmMaxMs: Double,
        val warmMeanMs: Double,
    )

    @Test
    fun `LATENCY BENCHMARK - Measure scoring latency across catalog sizes N=29, 50, 100, 200, 500`() {
        println("\n=================================================================================")
        println("CATALOG-SCALE LATENCY BENCHMARK (Warm vs Cold Execution across N)")
        println("=================================================================================")

        val targetSizes = listOf(29, 50, 100, 200, 500)
        val profile = RecommendationTestProfiles.profileA
        val statsList = mutableListOf<LatencyStats>()

        // 1. Initial JIT warmup on disposable catalog
        val warmupCatalog = getCatalogForScale(100)
        repeat(50) {
            engine.computeRecommendations(
                candidates = warmupCatalog,
                library = profile.library,
                history = profile.history,
                localAnimeById = profile.localAnimeById,
                userRatings = profile.userRatings,
                dismissedAnimeIds = profile.dismissedTokens,
                limit = 10,
            )
        }

        for (n in targetSizes) {
            val catalog = getCatalogForScale(n)

            // Measure Cold Run (using fresh engine instance)
            val coldEngine = LocalAnimeRecommendationEngine()
            val tColdStart = System.nanoTime()
            val coldResult = coldEngine.computeRecommendations(
                candidates = catalog,
                library = profile.library,
                history = profile.history,
                localAnimeById = profile.localAnimeById,
                userRatings = profile.userRatings,
                dismissedAnimeIds = profile.dismissedTokens,
                limit = 10,
            )
            val coldDurationMs = (System.nanoTime() - tColdStart) / 1_000_000.0
            assertTrue(coldResult.items.isNotEmpty())

            // Measure Warm Runs (30 measured iterations after 10 warm-up iterations)
            repeat(10) {
                engine.computeRecommendations(
                    candidates = catalog,
                    library = profile.library,
                    history = profile.history,
                    localAnimeById = profile.localAnimeById,
                    userRatings = profile.userRatings,
                    dismissedAnimeIds = profile.dismissedTokens,
                    limit = 10,
                )
            }

            val iterations = 30
            val warmTimesMs = DoubleArray(iterations)
            for (i in 0 until iterations) {
                val t0 = System.nanoTime()
                engine.computeRecommendations(
                    candidates = catalog,
                    library = profile.library,
                    history = profile.history,
                    localAnimeById = profile.localAnimeById,
                    userRatings = profile.userRatings,
                    dismissedAnimeIds = profile.dismissedTokens,
                    limit = 10,
                )
                warmTimesMs[i] = (System.nanoTime() - t0) / 1_000_000.0
            }

            warmTimesMs.sort()
            val minMs = warmTimesMs.first()
            val medianMs = warmTimesMs[iterations / 2]
            val p95Ms = warmTimesMs[(iterations * 0.95).toInt()]
            val maxMs = warmTimesMs.last()
            val meanMs = warmTimesMs.average()

            val stats = LatencyStats(
                size = n,
                coldMs = coldDurationMs,
                warmMinMs = minMs,
                warmMedianMs = medianMs,
                warmP95Ms = p95Ms,
                warmMaxMs = maxMs,
                warmMeanMs = meanMs,
            )
            statsList.add(stats)
        }

        println(
            String.format(
                "%-8s | %-12s | %-12s | %-12s | %-12s | %-12s | %-12s",
                "N Items",
                "Cold Run",
                "Warm Min",
                "Warm Median",
                "Warm P95",
                "Warm Max",
                "Warm Mean",
            ),
        )
        println("---------+--------------+--------------+--------------+--------------+--------------+-------------")
        for (s in statsList) {
            println(
                String.format(
                    "%-8d | %9.3f ms | %9.3f ms | %9.3f ms | %9.3f ms | %9.3f ms | %9.3f ms",
                    s.size,
                    s.coldMs,
                    s.warmMinMs,
                    s.warmMedianMs,
                    s.warmP95Ms,
                    s.warmMaxMs,
                    s.warmMeanMs,
                ),
            )

            // Assert realistic budget constraints (robust to JVM GC spikes in container)
            assertTrue(
                s.warmMedianMs < 250.0,
                "Warm median latency for N=${s.size} must be < 250ms (got ${s.warmMedianMs}ms)",
            )
            assertTrue(s.warmP95Ms < 500.0, "Warm P95 latency for N=${s.size} must be < 500ms (got ${s.warmP95Ms}ms)")
            assertTrue(s.coldMs < 1000.0, "Cold latency for N=${s.size} must be < 1000ms (got ${s.coldMs}ms)")
        }
        println("---------------------------------------------------------------------------------------------")
    }

    // =========================================================================
    // FORMAL IR METRICS AT SCALE & BASELINE COMPARISON (24C vs 24D)
    // =========================================================================

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `CATALOG SCALE EVALUATION - Evaluate IR metrics across Profiles A, B, C, D on 150 candidates and compare against 29 baseline`() {
        println("\n=================================================================================")
        println("CATALOG-SCALE IR EVALUATION: Milestone 24C (N=29) vs Milestone 24D (N=150)")
        println("=================================================================================")

        val profiles = RecommendationTestProfiles.getAllProfiles()
        val cat29 = baselineCatalog29
        val cat150 = scaleCatalog150

        println("\nProfile A Target Genres: ${RecommendationTestProfiles.profileA.targetGenres}")
        println("Profile B Target Genres: ${RecommendationTestProfiles.profileB.targetGenres}")
        println("Profile C Target Genres: ${RecommendationTestProfiles.profileC.targetGenres}")
        println("Profile D Target Genres: ${RecommendationTestProfiles.profileD.targetGenres}")

        data class ProfileMetrics(
            val profileId: String,
            val p10: Double,
            val r10: Double,
            val theoreticalMaxRecall: Double,
            val relativeRecallEfficiency: Double,
            val ndcg10: Double,
            val entropy: Double,
            val distinctRatio: Double,
            val franchiseCompliant: Boolean,
        )

        fun evaluateCatalog(catalog: List<HomeMediaItem>, label: String): List<ProfileMetrics> {
            val list = mutableListOf<ProfileMetrics>()
            val allRecommendedIds = mutableSetOf<String>()

            println("\n--- Evaluation on $label (N=${catalog.size}) ---")
            println(
                String.format(
                    "%-15s | %-10s | %-10s | %-12s | %-12s | %-10s | %-10s | %-10s",
                    "Profile", "P@10", "R@10", "MaxPossibleR", "RelRecallEff", "NDCG@10", "Entropy", "Franchise",
                ),
            )
            println(
                "----------------+------------+------------+-----------" +
                    "---+--------------+------------+------------+----------",
            )

            for (profile in profiles) {
                val rec = engine.computeRecommendations(
                    candidates = catalog,
                    library = profile.library,
                    history = profile.history,
                    localAnimeById = profile.localAnimeById,
                    userRatings = profile.userRatings,
                    dismissedAnimeIds = profile.dismissedTokens,
                    limit = 10,
                )
                allRecommendedIds.addAll(rec.items.map { it.id })

                val p10 = computePrecisionAtK(rec.items, profile, 10)
                val r10 = computeRecallAtK(rec.items, profile, catalog, 10)
                val maxR = computeTheoreticalMaxRecallAtK(profile, catalog, 10)
                val relEff = if (maxR > 0.0) r10 / maxR else 1.0
                val ndcg10 = computeNDCGAtK(rec.items, profile, catalog, 10)
                val entropy = computeGenreEntropy(rec.items)
                val distinctRatio = computeDistinctGenreRatio(rec.items)

                val franchiseRoots = rec.items.map { engine.extractFranchiseRoot(it.title) }
                val maxFranchiseOccurrences = franchiseRoots.groupingBy { it }.eachCount().values.maxOrNull() ?: 0
                val compliant = maxFranchiseOccurrences <= 1

                println(
                    String.format(
                        "%-15s | %10.4f | %10.4f | %12.4f | %12.4f | %10.4f | %10.4f | %-10s",
                        profile
                            .profileId,
                        p10, r10, maxR, relEff, ndcg10, entropy,
                        if (compliant) {
                            "Pass (1)"
                        } else {
                            "FAIL ($maxFranchiseOccurrences)"
                        },
                    ),
                )

                list.add(
                    ProfileMetrics(
                        profileId = profile.profileId,
                        p10 = p10,
                        r10 = r10,
                        theoreticalMaxRecall = maxR,
                        relativeRecallEfficiency = relEff,
                        ndcg10 = ndcg10,
                        entropy = entropy,
                        distinctRatio = distinctRatio,
                        franchiseCompliant = compliant,
                    ),
                )

                // Individual profile assertions on scaled catalog
                assertTrue(p10 >= 0.70, "Precision@10 for ${profile.profileId} on $label must be >= 0.70 (got $p10)")
                assertTrue(ndcg10 >= 0.80, "NDCG@10 for ${profile.profileId} on $label must be >= 0.80 (got $ndcg10)")
                assertTrue(compliant, "Franchise redundancy must be zero (max 1 per franchise)")
                assertTrue(
                    relEff >= 0.65,
                    "Relative recall efficiency for ${profile.profileId} must be >= 0.65 (got $relEff)",
                )
            }

            val coverage = allRecommendedIds.size.toDouble() / catalog.size.toDouble()
            println(
                String.format(
                    "Catalog Coverage (%s): %d unique recommended / %d total candidates = %.4f (%.1f%%)",
                    label,
                    allRecommendedIds.size,
                    catalog.size,
                    coverage,
                    coverage * 100.0,
                ),
            )

            return list
        }

        val metrics29 = evaluateCatalog(cat29, "Milestone 24C Baseline")
        val metrics150 = evaluateCatalog(cat150, "Milestone 24D Scaled Catalog")

        // ---------------------------------------------------------------------
        // SIDE-BY-SIDE COMPARISON TABLE (24C vs 24D)
        // ---------------------------------------------------------------------
        println(
            "\n=======================================================" +
                "==========================================================",
        )
        println("SIDE-BY-SIDE METRIC COMPARISON: Milestone 24C (N=29) vs Milestone 24D (N=150)")
        println(
            "========================================================" +
                "=========================================================",
        )
        println(
            String.format(
                "%-15s | %-16s | %-16s | %-16s | %-16s | %-16s",
                "Profile",
                "P@10 (29 vs 150)",
                "R@10 (29 vs 150)",
                "MaxR (29 vs 150)",
                "RelEff (29 vs 150)",
                "NDCG (29 vs 150)",
            ),
        )
        println(
            "----------------+------------------+------------------+" +
                "------------------+------------------+-----------------",
        )

        for (i in profiles.indices) {
            val m29 = metrics29[i]
            val m150 = metrics150[i]
            println(
                String
                    .format(
                        "%-15s | %6.4f -> %6.4f | %6.4f -> %6.4f | %6.4f -> %6.4f | %6.4f -> %6.4f | %6.4f -> %6.4f",
                        m29.profileId, m29.p10, m150.p10, m29.r10, m150.r10, m29.theoreticalMaxRecall,
                        m150
                            .theoreticalMaxRecall,
                        m29.relativeRecallEfficiency, m150.relativeRecallEfficiency, m29.ndcg10, m150.ndcg10,
                    ),
            )
        }

        val meanP29 = metrics29.map { it.p10 }.average()
        val meanP150 = metrics150.map { it.p10 }.average()
        val meanR29 = metrics29.map { it.r10 }.average()
        val meanR150 = metrics150.map { it.r10 }.average()
        val meanMaxR29 = metrics29.map { it.theoreticalMaxRecall }.average()
        val meanMaxR150 = metrics150.map { it.theoreticalMaxRecall }.average()
        val meanRelEff29 = metrics29.map { it.relativeRecallEfficiency }.average()
        val meanRelEff150 = metrics150.map { it.relativeRecallEfficiency }.average()
        val meanNDCG29 = metrics29.map { it.ndcg10 }.average()
        val meanNDCG150 = metrics150.map { it.ndcg10 }.average()

        println(
            "----------------+------------------+------------------+" +
                "------------------+------------------+-----------------",
        )
        println(
            String
                .format(
                    "%-15s | %6.4f -> %6.4f | %6.4f -> %6.4f | %6.4f -> %6.4f | %6.4f -> %6.4f | %6.4f -> %6.4f",
                    "MEAN OVERALL", meanP29, meanP150, meanR29, meanR150, meanMaxR29,
                    meanMaxR150, meanRelEff29, meanRelEff150, meanNDCG29, meanNDCG150,
                ),
        )
        println(
            "========================================================" +
                "=========================================================",
        )

        // Precision and NDCG must maintain or improve under catalog scale
        assertTrue(meanP150 >= 0.75, "Overall Mean Precision@10 on 150-catalog must be >= 0.75 (got $meanP150)")
        assertTrue(meanNDCG150 >= 0.85, "Overall Mean NDCG@10 on 150-catalog must be >= 0.85 (got $meanNDCG150)")
        assertTrue(
            meanRelEff150 >= 0.70,
            "Overall Mean Relative Recall Efficiency on 150-catalog must be >= 0.70 (got $meanRelEff150)",
        )

        // Completed & Dismissed Exclusion Rates must be exactly 100% at scale
        for (profile in profiles) {
            val rec = engine.computeRecommendations(
                candidates = cat150,
                library = profile.library,
                history = profile.history,
                localAnimeById = profile.localAnimeById,
                userRatings = profile.userRatings,
                dismissedAnimeIds = profile.dismissedTokens,
                limit = 10,
            )
            val tasteProfile = engine.buildTasteProfile(profile.library, profile.history, profile.localAnimeById)
            val completedInResult =
                rec.items.count { tasteProfile.completedTitles.contains(engine.normalizeTitle(it.title)) }
            val dismissedInResult = rec.items.count { engine.isItemDismissed(it, profile.dismissedTokens) }

            assertEquals(
                0,
                completedInResult,
                "Completed titles must have 0% inclusion (100% exclusion rate) on 150 catalog",
            )
            assertEquals(
                0,
                dismissedInResult,
                "Dismissed titles must have 0% inclusion (100% exclusion rate) on 150 catalog",
            )
        }
    }

    // =========================================================================
    // RANKING STABILITY EVALUATION AT SCALE (Jaccard and Spearman Rank Correlation)
    // =========================================================================

    @Test
    fun `RANKING STABILITY AT SCALE - Incremental history event maintains high ranking stability without churn`() {
        println("\n=================================================================================")
        println("RANKING STABILITY AT SCALE (N=150 Candidates)")
        println("=================================================================================")

        val catalog = scaleCatalog150
        val profile = RecommendationTestProfiles.profileA

        val baselineRec = engine.computeRecommendations(
            candidates = catalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = profile.dismissedTokens,
            limit = 10,
        )

        // Increment history by 1 episode for favored anime (Demon Slayer)
        val animeDS = profile.localAnimeById.getValue(101L)
        val incrementalEvent = RecommendationTestProfiles.createHistory(
            id = 99991L,
            anime = animeDS,
            episodeNumber = 27.0,
            seenAt = Date(),
        )
        val modifiedHistory = profile.history + incrementalEvent

        val modifiedRec = engine.computeRecommendations(
            candidates = catalog,
            library = profile.library,
            history = modifiedHistory,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = profile.dismissedTokens,
            limit = 10,
        )

        val idsBaseline = baselineRec.items.map { it.id }
        val idsModified = modifiedRec.items.map { it.id }

        val overlap = idsBaseline.intersect(idsModified.toSet()).size
        val jaccard = computeJaccard(idsBaseline, idsModified)
        val spearman = computeSpearmanRankCorrelation(idsBaseline, idsModified)

        println(String.format("Top-10 Item Overlap: %d/10 items retained", overlap))
        println(String.format("Jaccard Stability:   %.4f", jaccard))
        println(String.format("Spearman Rank Rho:   %.4f", spearman))

        assertTrue(
            overlap >= 8,
            "Top-10 list must retain at least 8/10 items after minor history increment (got $overlap)",
        )
        assertTrue(jaccard >= 0.80, "Jaccard stability must be >= 0.80 (got $jaccard)")
        assertTrue(spearman >= 0.85, "Spearman rank correlation must be >= 0.85 (got $spearman)")
    }

    // =========================================================================
    // ROBUSTNESS AGAINST INCOMPLETE, MALFORMED & EDGE-CASE METADATA
    // =========================================================================

    @Test
    fun `ROBUSTNESS - Incomplete and malformed metadata items are scored gracefully without crash or distortion`() {
        println("\n=================================================================================")
        println("METADATA PIPELINE ROBUSTNESS (Missing, Malformed & Edge-Case Entries)")
        println("=================================================================================")

        val edgeCaseItems = listOf(
            // 1. Missing Score
            createItem("edge_1", "Fragrant Flower", listOf("Romance", "School"), score = null, year = "2024"),
            // 2. Missing Year
            createItem("edge_2", "Mystery Blossom", listOf("Romance", "Drama"), score = "82%", year = null),
            // 3. Missing Status
            createItem(
                "edge_3",
                "Nameless Adventure",
                listOf("Action", "Adventure"),
                score = "78%",
                year = "2023",
                status = null,
            ),
            // 4. Missing Format
            createItem(
                "edge_4",
                "Unknown Format",
                listOf("Action", "Sci-Fi"),
                score = "80%",
                year = "2024",
                format = null,
            ),
            // 5. Malformed/Duplicate genres
            createItem(
                "edge_5",
                "Duplicate Genre Show",
                listOf("Action", "action", " ", "Fantasy", "Action"),
                score = "85%",
                year = "2024",
            ),
            // 6. Completely empty genres
            createItem("edge_6", "Genreless Enigma", emptyList(), score = "85%", year = "2024"),
            // 7. Non-standard year formats
            createItem("edge_7", "Seasonal Release", listOf("Action", "Comedy"), score = "84%", year = "Spring 2024"),
            // 8. Percentage vs star scores
            createItem("edge_8", "Star Scored Show", listOf("Action", "Adventure"), score = "★4.3", year = "2024"),
        )

        val profile = RecommendationTestProfiles.profileA
        val testCatalog = scaleCatalog150 + edgeCaseItems

        val result = engine.computeRecommendations(
            candidates = testCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = profile.dismissedTokens,
            limit = 15,
        )

        assertNotNull(result)
        assertTrue(result.items.isNotEmpty())
        assertEquals(15, result.items.size)

        // Verify score parsing on edge cases directly
        assertEquals(0f, engine.parseScore(null))
        assertEquals(0f, engine.parseScore(""))
        assertEquals(85f, engine.parseScore("85%"))
        assertEquals(85f, engine.parseScore("8.5"))
        assertEquals(43f, engine.parseScore("★4.3"))

        // Verify year parsing on edge cases
        assertEquals(null, engine.parseYear(null))
        assertEquals(null, engine.parseYear(""))
        assertEquals(2024, engine.parseYear("2024"))
        assertEquals(2024, engine.parseYear("Spring 2024"))
        assertEquals(2023, engine.parseYear("Season: Fall 2023"))

        // Verify that empty genres do not crash and produce valid non-NaN scores
        val tasteProfile = engine.buildTasteProfile(profile.library, profile.history, profile.localAnimeById)
        val scoreEmpty = engine.scoreCandidate(edgeCaseItems[5], tasteProfile, 0.85)
        assertFalse(scoreEmpty.totalScore.isNaN())
        assertTrue(scoreEmpty.totalScore in 0.0..1.0)
        assertEquals(0.15, scoreEmpty.tasteSimilarity) // neutral default
        assertEquals(0.20, scoreEmpty.genreThemeMatch) // neutral default

        println("All 8 edge-case metadata variants parsed and scored successfully with 100% integrity.")
    }
}
