package eu.kanade.tachiyomi.ui.entries.anime.model

import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity
import tachiyomi.domain.entries.anime.model.franchise.FranchiseNode

/** Exact canonical identity only; a provider URL or season number is never an identity. */
val AnimeSeriesInstallment.canonicalId: Int?
    get() = canonicalAnilistId ?: Regex("^anilist_([0-9]+)$").matchEntire(id)?.groupValues?.get(1)?.toIntOrNull()

fun requireSeasonSelection(
    graph: FranchiseGraph?,
    activeId: Int?,
    group: AnimeSeriesGroup?,
    target: AnimeSeriesInstallment,
): FranchiseNode = run {
    require(graph != null && activeId != null) { "Canonical season identity is not ready" }
    val targetId = requireNotNull(target.canonicalId) { "Season identity needs verification" }
    if (target.franchiseId != null && target.franchiseId.isNotBlank() && graph.franchiseId.isNotBlank()) {
        val sameScheme = (target.franchiseId.contains(":") && graph.franchiseId.contains(":") &&
            target.franchiseId.substringBefore(":") == graph.franchiseId.substringBefore(":")) ||
            (!target.franchiseId.contains(":") && !graph.franchiseId.contains(":"))
        if (sameScheme) {
            require(target.franchiseId == graph.franchiseId) { "Season belongs to another franchise" }
        }
    }
    require(graph.containsAnilistId(targetId)) { "Season is outside the active canonical franchise" }
    if (group != null) {
        val inInstallments = group.installments.any {
            (it.canonicalId != null && it.canonicalId == targetId) || it.id == target.id
        }
        val inRelated = group.relatedMedia.any {
            (it.canonicalId != null && it.canonicalId == targetId) || it.id == target.id
        }
        require(inInstallments || inRelated) {
            "Season is outside the active canonical list"
        }
    }
    FranchiseIdentity.requireSeason(graph, activeId, targetId)
}

