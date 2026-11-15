package eu.kanade.tachiyomi.ui.entries.anime.model

import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity

/** Exact canonical identity only; a provider URL or season number is never an identity. */
val AnimeSeriesInstallment.canonicalId: Int?
    get() = canonicalAnilistId ?: Regex("^anilist_([0-9]+)$").matchEntire(id)?.groupValues?.get(1)?.toIntOrNull()

fun requireSeasonSelection(
    graph: FranchiseGraph?,
    activeId: Int?,
    group: AnimeSeriesGroup?,
    target: AnimeSeriesInstallment,
) = run {
    require(graph != null && activeId != null) { "Canonical season identity is not ready" }
    val targetId = requireNotNull(target.canonicalId) { "Season identity needs verification" }
    require(target.franchiseId == graph.franchiseId) { "Season belongs to another franchise" }
    require(
        group?.installments?.any { it.id == target.id && it.canonicalId == targetId } == true ||
            group?.relatedMedia?.any { it.id == target.id && it.canonicalId == targetId } == true
    ) {
        "Season is outside the active canonical list"
    }
    FranchiseIdentity.requireSeason(graph, activeId, targetId)
}
