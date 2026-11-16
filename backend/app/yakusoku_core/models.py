"""
Copyright 2026 Yakusoku Contributors

Shared portable core models for franchise graph identity, dates, and relations.
Cross-language parity target: tachiyomi.domain.entries.anime.model.franchise.FranchiseModels
"""

from __future__ import annotations

from dataclasses import dataclass, field
from enum import Enum
from typing import List, Optional


@dataclass(frozen=True)
class FranchiseDate:
    """Structured date representation for chronological ordering of franchise releases."""
    year: Optional[int] = None
    month: Optional[int] = None
    day: Optional[int] = None

    def __lt__(self, other: FranchiseDate) -> bool:
        y1 = self.year if self.year is not None else 9999
        y2 = other.year if other.year is not None else 9999
        if y1 != y2:
            return y1 < y2

        m1 = self.month if self.month is not None else 99
        m2 = other.month if other.month is not None else 99
        if m1 != m2:
            return m1 < m2

        d1 = self.day if self.day is not None else 99
        d2 = other.day if other.day is not None else 99
        return d1 < d2

    def __le__(self, other: FranchiseDate) -> bool:
        return self < other or self == other

    @property
    def is_known(self) -> bool:
        return self.year is not None


@dataclass(frozen=True)
class FranchiseEdge:
    """Typed relationship edge linking one franchise node to another."""
    target_anilist_id: int
    relation_type: str
    target_format: Optional[str] = None
    target_title: Optional[str] = None


@dataclass
class FranchiseNode:
    """Canonical node representing a verified anime installment within a franchise graph."""
    anilist_id: int
    title: str
    english_title: Optional[str] = None
    romaji_title: Optional[str] = None
    format: Optional[str] = None
    status: Optional[int] = None
    episodes: Optional[int] = None
    season_year: Optional[int] = None
    start_date: Optional[FranchiseDate] = None
    cover_url: Optional[str] = None
    banner_url: Optional[str] = None
    prequels: List[int] = field(default_factory=list)
    sequels: List[int] = field(default_factory=list)
    related_media: List[FranchiseEdge] = field(default_factory=list)
    native_title: Optional[str] = None
    synonyms: List[str] = field(default_factory=list)


class GraphIntegrity(str, Enum):
    """Integrity validation state of the assembled franchise graph."""
    VALID = "VALID"
    BRANCHED = "BRANCHED"
    INCOMPLETE = "INCOMPLETE"
    CYCLIC = "CYCLIC"
    CONFLICTED = "CONFLICTED"


@dataclass
class FranchiseGraph:
    """Validated directed graph representing canonical progression of an anime franchise."""
    franchise_id: str
    root_anilist_id: int
    primary_anilist_id: int
    seed_anilist_id: int
    canon_seasons: List[FranchiseNode]
    related_media: List[FranchiseNode]
    integrity: GraphIntegrity
    last_updated_epoch: int
    validation_notes: List[str] = field(default_factory=list)
