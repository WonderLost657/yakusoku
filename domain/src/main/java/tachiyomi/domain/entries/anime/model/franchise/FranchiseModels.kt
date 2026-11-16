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

import kotlinx.serialization.Serializable

/**
 * Structured date representation for chronological ordering of franchise releases.
 */
@Serializable
data class FranchiseDate(
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null,
) : Comparable<FranchiseDate>, java.io.Serializable {

    override fun compareTo(other: FranchiseDate): Int {
        val y1 = year ?: 9999
        val y2 = other.year ?: 9999
        if (y1 != y2) return y1.compareTo(y2)

        val m1 = month ?: 99
        val m2 = other.month ?: 99
        if (m1 != m2) return m1.compareTo(m2)

        val d1 = day ?: 99
        val d2 = other.day ?: 99
        return d1.compareTo(d2)
    }

    val isKnown: Boolean get() = year != null
}

/**
 * Typed relationship edge linking one franchise node to another.
 */
@Serializable
data class FranchiseEdge(
    val targetAnilistId: Int,
    val relationType: String,
    val targetFormat: String? = null,
    val targetTitle: String? = null,
) : java.io.Serializable

/**
 * Canonical node representing a verified anime installment within a franchise graph.
 */
@Serializable
data class FranchiseNode(
    val anilistId: Int,
    val title: String,
    val englishTitle: String? = null,
    val romajiTitle: String? = null,
    val format: String? = null,
    val status: Int? = null,
    val episodes: Int? = null,
    val seasonYear: Int? = null,
    val startDate: FranchiseDate? = null,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val prequels: List<Int> = emptyList(),
    val sequels: List<Int> = emptyList(),
    val relatedMedia: List<FranchiseEdge> = emptyList(),
    val nativeTitle: String? = null,
    val synonyms: List<String> = emptyList(),
) : java.io.Serializable

/**
 * Integrity validation state of the assembled franchise graph.
 */
@Serializable
enum class GraphIntegrity {
    /**
     * Directed relationships are consistent, acyclic, and ordering is unambiguous.
     */
    VALID,

    /**
     * Multiple plausible mainline sequel or prequel branches exist.
     */
    BRANCHED,

    /**
     * Traversal could not resolve intermediate or referenced neighbor nodes.
     */
    INCOMPLETE,

    /**
     * Traversal detected a directed cycle among relationship edges.
     */
    CYCLIC,

    /**
     * Relationship directions contradict each other (e.g. reciprocal sequel declarations).
     */
    CONFLICTED,
}

/**
 * Validated, canonical directed franchise graph.
 */
@Serializable
data class FranchiseGraph(
    val franchiseId: String,
    val rootAnilistId: Int?,
    val primaryAnilistId: Int,
    val seedAnilistId: Int = primaryAnilistId,
    val canonSeasons: List<FranchiseNode>,
    val relatedMedia: List<FranchiseNode>,
    val integrity: GraphIntegrity,
    val lastUpdatedEpoch: Long,
    val validationNotes: List<String> = emptyList(),
) : java.io.Serializable {
    val totalInstallmentsCount: Int get() = canonSeasons.size + relatedMedia.size

    fun containsAnilistId(id: Int): Boolean {
        return id == primaryAnilistId ||
            id == seedAnilistId ||
            id == rootAnilistId ||
            canonSeasons.any { it.anilistId == id } ||
            relatedMedia.any { it.anilistId == id }
    }
}
