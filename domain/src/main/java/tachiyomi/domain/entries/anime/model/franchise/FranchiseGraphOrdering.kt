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

import java.util.PriorityQueue

/**
 * Validates relationship integrity and performs deterministic topological ordering
 * on franchise graph nodes.
 */
object FranchiseGraphOrdering {

    private val EXCLUDED_FORMATS = setOf("MOVIE", "OVA", "SPECIAL", "MUSIC")
    private val EXCLUDED_TITLE_KEYWORDS = listOf(
        "movie",
        "gekijouban",
        "film",
        "special",
        "spin-off",
        "spinoff",
        "recap",
        "digest",
    )

    /**
     * Determines whether a node is eligible to be treated as a canon mainline season installment.
     */
    fun isCanonFormat(format: String?, title: String): Boolean {
        val f = format?.uppercase()?.trim() ?: ""
        if (f in EXCLUDED_FORMATS) return false
        if (f == "TV" || f == "TV_SHORT") return true
        val t = title.lowercase()
        if (EXCLUDED_TITLE_KEYWORDS.any { t.contains(it) }) return false
        return true
    }

    /**
     * Validates graph integrity and sorts canon installments into deterministic topological order.
     */
    fun orderAndValidate(
        nodes: Collection<FranchiseNode>,
        primaryAnilistId: Int,
        seedAnilistId: Int = primaryAnilistId,
        isIncomplete: Boolean = false,
        additionalNotes: List<String> = emptyList(),
        canonCandidateIds: Set<Int>? = null,
    ): FranchiseGraph {
        val notes = additionalNotes.toMutableList()
        val now = System.currentTimeMillis()

        if (nodes.isEmpty()) {
            return FranchiseGraph(
                franchiseId = "anilist:$primaryAnilistId",
                rootAnilistId = primaryAnilistId,
                primaryAnilistId = primaryAnilistId,
                seedAnilistId = seedAnilistId,
                canonSeasons = emptyList(),
                relatedMedia = emptyList(),
                integrity = if (isIncomplete) GraphIntegrity.INCOMPLETE else GraphIntegrity.VALID,
                lastUpdatedEpoch = now,
                validationNotes = notes,
            )
        }

        val nodeMap = nodes.associateBy { it.anilistId }
        val reachable = mutableSetOf<Int>()
        val pending = ArrayDeque<Int>()
        pending.add(seedAnilistId)
        while (pending.isNotEmpty()) {
            val id = pending.removeFirst()
            if (!reachable.add(id)) continue
            val node = nodeMap[id] ?: continue
            val neighbors = node.prequels +
                node.sequels +
                nodeMap.values.filter {
                    id in it.prequels || id in it.sequels
                }.map { it.anilistId }
            neighbors.forEach(pending::add)
        }
        var missingReference = isIncomplete

        // Check for missing referenced nodes in relations
        for (node in nodes) {
            for (p in node.prequels) {
                if (p !in nodeMap) {
                    missingReference = true
                    notes.add("Node ${node.anilistId} references uncollected prequel $p")
                }
            }
            for (s in node.sequels) {
                if (s !in nodeMap) {
                    missingReference = true
                    notes.add("Node ${node.anilistId} references uncollected sequel $s")
                }
            }
        }

        // Partition nodes into canon season candidates vs related media.
        // If canonCandidateIds is specified, only nodes discovered via mainline prequel/sequel
        // relationships may be considered for canonSeasons.
        val (initialCanon, initialRelated) = nodeMap.values.partition { node ->
            node.anilistId in reachable &&
                (canonCandidateIds == null || canonCandidateIds.contains(node.anilistId)) &&
                isCanonFormat(node.format, node.title)
        }

        // If no nodes qualified as canon seasons (e.g. standalone movie or movie-only set),
        // include the primary node in canonSeasons to maintain root identity.
        val canonNodes = if (initialCanon.isEmpty()) {
            listOfNotNull(nodeMap[primaryAnilistId]?.takeIf { it.anilistId in reachable })
        } else {
            initialCanon
        }
        val relatedNodes = if (initialCanon.isEmpty()) {
            initialRelated.filter { it.anilistId != canonNodes.firstOrNull()?.anilistId }
        } else {
            initialRelated
        }

        val canonIds = canonNodes.map { it.anilistId }.toSet()

        // 1. Detect direct contradictions (conflicts)
        var isConflicted = false
        for (u in canonNodes) {
            // Self-referencing check
            if (u.anilistId in u.prequels || u.anilistId in u.sequels) {
                isConflicted = true
                notes.add("Self-referencing relation detected on node ${u.anilistId}")
            }
            // Same target listed as both prequel and sequel
            val overlap = u.prequels.intersect(u.sequels.toSet())
            if (overlap.isNotEmpty()) {
                isConflicted = true
                notes.add("Node ${u.anilistId} lists $overlap as both prequel and sequel")
            }
            // Reciprocal sequel conflict: u -> v and v -> u
            for (s in u.sequels) {
                val target = nodeMap[s]
                if (target != null && target.sequels.contains(u.anilistId)) {
                    isConflicted = true
                    notes.add("Reciprocal sequel contradiction between ${u.anilistId} and ${target.anilistId}")
                }
            }
            // Reciprocal prequel conflict: u -> p and p -> u
            for (p in u.prequels) {
                val target = nodeMap[p]
                if (target != null && target.prequels.contains(u.anilistId)) {
                    isConflicted = true
                    notes.add("Reciprocal prequel contradiction between ${u.anilistId} and ${target.anilistId}")
                }
            }
        }

        // 2. Detect branching
        var isBranched = false
        for (u in canonNodes) {
            val canonSequels = u.sequels.filter { it in canonIds }.distinct()
            val canonPrequels = u.prequels.filter { it in canonIds }.distinct()
            if (canonSequels.size > 1) {
                isBranched = true
                notes.add("Node ${u.anilistId} branches into multiple sequels: $canonSequels")
            }
            if (canonPrequels.size > 1) {
                isBranched = true
                notes.add("Node ${u.anilistId} references multiple prequels: $canonPrequels")
            }
        }

        // 3. Build directed edges for canon nodes: u -> v means u must come before v
        val adj = mutableMapOf<Int, MutableSet<Int>>()
        val inDegree = mutableMapOf<Int, Int>()
        for (u in canonNodes) {
            adj[u.anilistId] = mutableSetOf()
            inDegree[u.anilistId] = 0
        }

        for (u in canonNodes) {
            for (v in u.sequels) {
                if (v in canonIds && v != u.anilistId) {
                    if (adj[u.anilistId]!!.add(v)) {
                        inDegree[v] = inDegree.getValue(v) + 1
                    }
                }
            }
            for (p in u.prequels) {
                if (p in canonIds && p != u.anilistId) {
                    if (adj[p]!!.add(u.anilistId)) {
                        inDegree[u.anilistId] = inDegree.getValue(u.anilistId) + 1
                    }
                }
            }
        }

        // Multiple roots check (more than one node with inDegree == 0)
        val roots = canonNodes.filter { inDegree.getValue(it.anilistId) == 0 }
        if (roots.size > 1 && canonNodes.size > 1) {
            isBranched = true
            notes.add("Multiple root nodes detected: ${roots.map { it.anilistId }}")
        }

        // Comparator for deterministic ordering: startDate -> seasonYear -> anilistId
        val tieBreaker = compareBy<FranchiseNode>(
            { it.startDate ?: FranchiseDate(9999, 99, 99) },
            { it.seasonYear ?: 9999 },
            { it.anilistId },
        )

        // Kahn's algorithm with priority queue
        val readyQueue = PriorityQueue(tieBreaker)
        roots.forEach { readyQueue.add(it) }

        val sortedCanon = mutableListOf<FranchiseNode>()
        while (readyQueue.isNotEmpty()) {
            val curr = readyQueue.poll() ?: continue
            sortedCanon.add(curr)
            val neighbors = adj[curr.anilistId] ?: emptySet()
            for (nextId in neighbors) {
                val deg = inDegree.getValue(nextId) - 1
                inDegree[nextId] = deg
                if (deg == 0) {
                    nodeMap[nextId]?.let { readyQueue.add(it) }
                }
            }
        }

        var isCyclic = false
        if (sortedCanon.size < canonNodes.size) {
            isCyclic = true
            notes.add(
                "Directed cycle detected among canon nodes (${canonNodes.size - sortedCanon.size} unranked nodes)",
            )
            val remaining = canonNodes.filter { it !in sortedCanon }.sortedWith(tieBreaker)
            sortedCanon.addAll(remaining)
        }

        val sortedRelated = relatedNodes.sortedWith(tieBreaker)

        val integrity = when {
            isConflicted -> GraphIntegrity.CONFLICTED
            isCyclic -> GraphIntegrity.CYCLIC
            missingReference -> GraphIntegrity.INCOMPLETE
            isBranched -> GraphIntegrity.BRANCHED
            else -> GraphIntegrity.VALID
        }

        val rootAnilistId = sortedCanon.firstOrNull()?.anilistId ?: primaryAnilistId
        val franchiseId = "anilist:$rootAnilistId"

        return FranchiseGraph(
            franchiseId = franchiseId,
            rootAnilistId = rootAnilistId,
            primaryAnilistId = primaryAnilistId,
            seedAnilistId = seedAnilistId,
            canonSeasons = sortedCanon,
            relatedMedia = sortedRelated,
            integrity = integrity,
            lastUpdatedEpoch = now,
            validationNotes = notes,
        )
    }
}
