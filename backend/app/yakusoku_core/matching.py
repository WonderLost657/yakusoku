"""
Copyright 2026 Yakusoku Contributors

Canonical anime installment matching, confidence scoring, and duplicate collapsing.
Cross-language parity target: tachiyomi.domain.entries.anime.model.franchise.TitleBasedFranchiseEngine
and eu.kanade.tachiyomi.metadata.anilist.AnilistMatchingHelper
"""

from __future__ import annotations

from dataclasses import dataclass
from typing import List, Optional

from .models import FranchiseNode
from .title import (
    extract_base_franchise_title,
    matches_franchise_title,
    normalize_title,
    parse_season_part,
    strip_release_decorations,
)


@dataclass
class MatchScore:
    node: FranchiseNode
    confidence: float
    title_score: float
    season_score: float


def score_candidate(
    candidate: FranchiseNode,
    target_title: str,
    target_season: Optional[int] = None,
    target_part: Optional[int] = None,
) -> MatchScore:
    """Computes confidence score for matching candidate to target installment."""
    cand_norm = normalize_title(candidate.title)
    target_norm = normalize_title(target_title)

    if cand_norm == target_norm:
        t_score = 1.0
    elif matches_franchise_title(candidate.title, target_title) or matches_franchise_title(target_title, candidate.title):
        t_score = 0.85
    else:
        base_cand = extract_base_franchise_title(candidate.title)
        base_target = extract_base_franchise_title(target_title)
        if normalize_title(base_cand) == normalize_title(base_target):
            t_score = 0.70
        else:
            t_score = 0.0

    cand_parsed = parse_season_part(candidate.title)
    s_score = 1.0
    if target_season is not None:
        if cand_parsed.season_number == target_season:
            s_score = 1.0
        elif cand_parsed.season_number is None and target_season == 1:
            s_score = 0.90
        elif cand_parsed.season_number is not None and cand_parsed.season_number != target_season:
            s_score = 0.10

    if target_part is not None:
        if cand_parsed.part_number == target_part:
            s_score = min(1.0, s_score + 0.1)
        elif cand_parsed.part_number is not None and cand_parsed.part_number != target_part:
            s_score *= 0.5

    confidence = (t_score * 0.65) + (s_score * 0.35)
    return MatchScore(
        node=candidate,
        confidence=confidence,
        title_score=t_score,
        season_score=s_score,
    )


def collapse_duplicates(nodes: List[FranchiseNode]) -> List[FranchiseNode]:
    """Collapses exact duplicates (such as split-release or duplicate IDs) deterministically."""
    seen_ids = set()
    result = []
    for node in nodes:
        if node.anilist_id not in seen_ids:
            seen_ids.add(node.anilist_id)
            result.append(node)
    return result
