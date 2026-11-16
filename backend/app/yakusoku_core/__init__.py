"""
Copyright 2026 Yakusoku Contributors

Shared portable Python core for anime franchise title normalization,
identity validation, graph ordering, and canonical installment matching.
"""

from .models import (
    FranchiseDate,
    FranchiseEdge,
    FranchiseGraph,
    FranchiseNode,
    GraphIntegrity,
)
from .title import (
    SeasonPart,
    extract_base_franchise_title,
    matches_franchise_title,
    normalize_title,
    parse_season_part,
    same_franchise_title,
    strip_release_decorations,
)
from .ordering import is_canon_format, order_and_validate
from .matching import MatchScore, collapse_duplicates, score_candidate

__all__ = [
    "FranchiseDate",
    "FranchiseEdge",
    "FranchiseGraph",
    "FranchiseNode",
    "GraphIntegrity",
    "SeasonPart",
    "extract_base_franchise_title",
    "matches_franchise_title",
    "normalize_title",
    "parse_season_part",
    "same_franchise_title",
    "strip_release_decorations",
    "is_canon_format",
    "order_and_validate",
    "MatchScore",
    "collapse_duplicates",
    "score_candidate",
]
