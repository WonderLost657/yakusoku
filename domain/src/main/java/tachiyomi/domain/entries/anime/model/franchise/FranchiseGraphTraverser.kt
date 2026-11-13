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

package tachiyomi.domain.entries.anime.model.franchise

import kotlinx.coroutines.CancellationException
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService

/**
 * Traverses bidirectional AniList franchise relationships (PREQUEL, SEQUEL)
 * to assemble a complete multi-hop directed franchise graph.
 */
class FranchiseGraphTraverser(
    private val anilistMetadataService: AnilistMetadataService,
) {

    /**
     * Traverses the franchise graph beginning at [seedAnilistId], exploring up to [maxDepth] hops
     * across bidirectional PREQUEL and SEQUEL relations.
     *
     * @param seedAnilistId AniList media ID of the root/entry anime.
     * @param maxDepth Maximum hop distance from seed to prevent unbounded network recursion.
     * @param seedMedia Optional pre-fetched [AnilistMedia] for the seed to avoid duplicate network calls.
     */
    suspend fun traverse(
        seedAnilistId: Int,
        maxDepth: Int = 25,
        seedMedia: AnilistMedia? = null,
        knownMedia: Map<Int, AnilistMedia> = emptyMap(),
        onMedia: (AnilistMedia) -> Unit = {},
    ): FranchiseGraph {
        val visited = mutableSetOf<Int>()
        val discoveredNodes = mutableMapOf<Int, FranchiseNode>()
        val discoveredRelated = mutableMapOf<Int, FranchiseNode>()
        val queue = ArrayDeque<Pair<Int, Int>>() // Pair of (anilistId, depth)
        var hasErrorsOrMissing = false
        val notes = mutableListOf<String>()

        val mainlineCandidateIds = mutableSetOf<Int>()
        val relatedMediaIds = mutableSetOf<Int>()

        // 1. Seed anime must be included in the mainline candidate set
        mainlineCandidateIds.add(seedAnilistId)

        queue.add(seedAnilistId to 0)

        while (queue.isNotEmpty()) {
            val (currentId, depth) = queue.removeFirst()
            if (currentId in visited) continue
            visited.add(currentId)

            val media: AnilistMedia? = if (currentId == seedAnilistId && seedMedia != null) {
                seedMedia
            } else {
                try {
                    knownMedia[currentId] ?: anilistMetadataService.getAnimeById(currentId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    hasErrorsOrMissing = true
                    notes.add("Failed to fetch AniList metadata for ID $currentId: ${e.message}")
                    null
                }
            }

            if (media == null || media.id != currentId) {
                hasErrorsOrMissing = true
                notes.add("Node $currentId returned null metadata from AniList")
                continue
            }

            onMedia(media)
            val prequels = mutableListOf<Int>()
            val sequels = mutableListOf<Int>()
            val relatedEdges = mutableListOf<FranchiseEdge>()

            for (relation in media.relations) {
                val relType = relation.relationType.uppercase().trim()
                when (relType) {
                    "PREQUEL" -> {
                        prequels.add(relation.id)
                        mainlineCandidateIds.add(relation.id)
                        if (depth < maxDepth && relation.id !in visited && relation.id != currentId) {
                            queue.add(relation.id to (depth + 1))
                        }
                    }
                    "SEQUEL" -> {
                        sequels.add(relation.id)
                        mainlineCandidateIds.add(relation.id)
                        if (depth < maxDepth && relation.id !in visited && relation.id != currentId) {
                            queue.add(relation.id to (depth + 1))
                        }
                    }
                    else -> {
                        relatedMediaIds.add(relation.id)
                        relatedEdges.add(
                            FranchiseEdge(
                                targetAnilistId = relation.id,
                                relationType = relation.relationType,
                                targetFormat = relation.format,
                                targetTitle = relation.title,
                            ),
                        )
                        if (relation.id !in discoveredRelated && relation.id !in discoveredNodes) {
                            val relStartDate = relation.startDate?.let {
                                FranchiseDate(it.year, it.month, it.day)
                            }
                            discoveredRelated[relation.id] = FranchiseNode(
                                anilistId = relation.id,
                                title = relation.title,
                                format = relation.format,
                                status = relation.status,
                                episodes = relation.episodes,
                                startDate = relStartDate,
                                coverUrl = relation.coverImageUrl,
                                bannerUrl = relation.bannerImageUrl,
                                prequels = emptyList(),
                                sequels = emptyList(),
                                relatedMedia = emptyList(),
                            )
                        }
                    }
                }
            }

            val startDate = media.startDate?.let {
                FranchiseDate(it.year, it.month, it.day)
            }

            val node = FranchiseNode(
                anilistId = media.id,
                title = media.preferredTitle,
                englishTitle = media.englishTitle,
                romajiTitle = media.romajiTitle,
                nativeTitle = media.nativeTitle,
                synonyms = media.synonyms,
                format = media.format,
                status = media.status,
                episodes = media.episodes,
                seasonYear = media.seasonYear,
                startDate = startDate,
                coverUrl = media.coverImageUrl,
                bannerUrl = media.bannerImageUrl,
                prequels = prequels.distinct(),
                sequels = sequels.distinct(),
                relatedMedia = relatedEdges,
            )

            discoveredNodes[media.id] = node
            discoveredRelated.remove(media.id)
        }

        val allNodes = discoveredNodes.values + discoveredRelated.values

        return FranchiseGraphOrdering.orderAndValidate(
            nodes = allNodes,
            primaryAnilistId = seedAnilistId,
            seedAnilistId = seedAnilistId,
            isIncomplete = hasErrorsOrMissing,
            additionalNotes = notes,
            canonCandidateIds = mainlineCandidateIds,
        )
    }
}
