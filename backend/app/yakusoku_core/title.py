"""
Copyright 2026 Yakusoku Contributors

Shared portable core title normalization, release decoration stripping,
and anchored token-boundary matching for anime franchises.
Cross-language parity target: tachiyomi.domain.entries.anime.model.franchise.TitleBasedFranchiseEngine
"""

from __future__ import annotations

import re
from dataclasses import dataclass
from typing import Optional, List

RELEASE_DECORATION_REGEX = re.compile(
    r"(?i)(?:\s*[\(\[](?:sub|dub|softsub|dual\s+audio|raw|uncensored|tv)[\)\]]|\s*\((?:19|20)\d{2}\)|\s+\b(?:sub|dub|softsub|raw)\b$)"
)

COMPOUND_SEASON_PART_REGEX = re.compile(
    r"(?i)(?:\s*[:\-–]\s*|\s+)(?:Season\s+(\d+)|(\d+)(?:st|nd|rd|th)\s+Season|The\s+Final(?:\s+Season)?|Final\s+Season|(First|Second|Third|Fourth)\s+Season)(?:\s+(?:Part|Cour)\s+(\d+))?(?:\s*[:\-–]\s*(.*)|\s+(.*))?$"
)

ACT_REGEX = re.compile(
    r"(?i)(?:\s*[:\-–]\s*|\s+)Act\s+([IVX]+|\d+)(?:\s+(?:Second|2nd|Third|3rd|Fourth|4th)\s+Season|\s+Season\s+(\d+))?(?:\s*[:\-–]\s*(.*)|\s+(.*))?$"
)

SIMPLE_PART_COUR_REGEX = re.compile(
    r"(?i)(?:\s*[:\-–]\s*|\s+)(?:Part|Cour)\s+(\d+)(?:\s*[:\-–]\s*(.*)|\s+(.*))?$"
)

ROMAN_NUMERAL_REGEX = re.compile(
    r"(?i)(?:\s*[:\-–]\s*|\s+)(II|III|IV|V|VI|VII|VIII|IX|X)(?:\s*[:\-–]\s*(.*))?$"
)

JAPANESE_SUFFIX_REGEX = re.compile(
    r"(?i)(?:\s*[:\-–]\s*|\s+)?(?:第(\d+)期|第(\d+)クール|第(\d+)部|完結編|前編|後編|シーズン(\d+)|パート(\d+)).*$"
)

SUBTITLE_SEPARATOR_REGEX = re.compile(
    r"(?::\s+|\s+-\s*|\s*-\s+|\s+–\s*)"
)

PUNCTUATION_REGEX = re.compile(r"[^\w\s]", flags=re.UNICODE)
WHITESPACE_REGEX = re.compile(r"\s+")

ORDINAL_WORD_MAP = {
    "first": 1,
    "second": 2,
    "third": 3,
    "fourth": 4,
}

ROMAN_MAP = {
    "II": 2, "III": 3, "IV": 4, "V": 5,
    "VI": 6, "VII": 7, "VIII": 8, "IX": 9, "X": 10,
}


@dataclass(frozen=True)
class SeasonPart:
    season_number: Optional[int] = None
    part_number: Optional[int] = None


def strip_release_decorations(title: str) -> str:
    """Strips release decorations (e.g. [Dub], (Sub), (2024), uncensored) from a title."""
    result = title.strip()
    while RELEASE_DECORATION_REGEX.search(result):
        result = RELEASE_DECORATION_REGEX.sub(" ", result).strip()
    return result


def _strip_suffix_from_root(title: str) -> str:
    current = title.strip()

    # Check Act suffix
    m_act = ACT_REGEX.search(current)
    if m_act:
        root = current[:m_act.start()].strip()
        if len(root) >= 2:
            return root

    # Check Compound Season/Part suffix
    m_season = COMPOUND_SEASON_PART_REGEX.search(current)
    if m_season:
        root = current[:m_season.start()].strip()
        if len(root) >= 2:
            return root

    # Check Simple Part/Cour suffix
    m_part = SIMPLE_PART_COUR_REGEX.search(current)
    if m_part:
        root = current[:m_part.start()].strip()
        if len(root) >= 2:
            return root

    # Check Roman Numeral suffix
    m_roman = ROMAN_NUMERAL_REGEX.search(current)
    if m_roman:
        root = current[:m_roman.start()].strip()
        if len(root) >= 2:
            return root

    # Check Japanese installment suffix
    m_jp = JAPANESE_SUFFIX_REGEX.search(current)
    if m_jp:
        root = current[:m_jp.start()].strip()
        if len(root) >= 2:
            return root

    return current


def extract_base_franchise_title(title: str) -> str:
    """
    Extracts the base franchise title from an anime title by stripping release decorations
    and recognized installment suffixes.
    """
    cleaned = strip_release_decorations(title)

    sep_match = SUBTITLE_SEPARATOR_REGEX.search(cleaned)
    if sep_match and sep_match.start() > 0:
        candidate_prefix = cleaned[:sep_match.start()].rstrip(" :-–,").strip()
        if len(candidate_prefix) > 2 and candidate_prefix.lower() != "re":
            stripped_prefix = _strip_suffix_from_root(candidate_prefix).rstrip(" :-–,").strip()
            if len(stripped_prefix) >= 2:
                return stripped_prefix

    return _strip_suffix_from_root(cleaned).rstrip(" :-–,").strip()


def normalize_title(title: str) -> str:
    """
    Normalizes a title for safe comparison by:
    1. Stripping release decorations and standardizing multiplication symbols.
    2. Converting to lower case.
    3. Removing punctuation symbols (preserving letters, numbers, and whitespace).
    4. Collapsing multiple spaces into a single space and trimming.
    """
    if not title:
        return ""
    stripped = strip_release_decorations(title).replace("×", " x ").replace("\u00d7", " x ")
    cleaned = PUNCTUATION_REGEX.sub(" ", stripped.lower())
    return " ".join(cleaned.split())


def matches_franchise_title(candidate_title: str, base_title: str) -> bool:
    """
    Compares candidate and base title using anchored, token-boundary-aware matching.
    Candidate must start with the base title and transition at a token boundary.
    """
    c_norm = normalize_title(candidate_title)
    b_norm = normalize_title(base_title)
    if not c_norm or not b_norm:
        return False
    if c_norm == b_norm:
        return True

    if c_norm.startswith(b_norm):
        if len(c_norm) > len(b_norm):
            return c_norm[len(b_norm)] == " "
        return True
    return False


def parse_season_part(title: str) -> SeasonPart:
    """Parses season and part/cour numbers from installment titles."""
    cleaned = strip_release_decorations(title)

    m = COMPOUND_SEASON_PART_REGEX.search(cleaned)
    if m:
        s_num = None
        if m.group(1):
            s_num = int(m.group(1))
        elif m.group(2):
            s_num = int(m.group(2))
        elif m.group(3):
            s_num = ORDINAL_WORD_MAP.get(m.group(3).lower())

        p_num = int(m.group(4)) if m.group(4) else None
        if s_num is not None or p_num is not None:
            return SeasonPart(season_number=s_num, part_number=p_num)

    m_act = ACT_REGEX.search(cleaned)
    if m_act:
        act_val = m_act.group(1)
        s_num = int(act_val) if act_val.isdigit() else ROMAN_MAP.get(act_val.upper())
        p_num = int(m_act.group(2)) if m_act.group(2) else None
        return SeasonPart(season_number=s_num, part_number=p_num)

    m_part = SIMPLE_PART_COUR_REGEX.search(cleaned)
    if m_part:
        return SeasonPart(season_number=None, part_number=int(m_part.group(1)))

    m_roman = ROMAN_NUMERAL_REGEX.search(cleaned)
    if m_roman:
        return SeasonPart(season_number=ROMAN_MAP.get(m_roman.group(1).upper()), part_number=None)

    m_jp = JAPANESE_SUFFIX_REGEX.search(cleaned)
    if m_jp:
        s_num = int(m_jp.group(1)) if m_jp.group(1) else (int(m_jp.group(4)) if m_jp.group(4) else None)
        p_num = int(m_jp.group(2)) if m_jp.group(2) else (int(m_jp.group(5)) if m_jp.group(5) else None)
        return SeasonPart(season_number=s_num, part_number=p_num)

    return SeasonPart()


def same_franchise_title(candidate: str, target_aliases: List[str]) -> bool:
    """Checks whether candidate title matches any target alias at a token boundary."""
    c_norm = normalize_title(candidate)
    for alias in target_aliases:
        a_norm = normalize_title(alias)
        if not a_norm:
            continue
        if c_norm == a_norm or matches_franchise_title(candidate, alias) or matches_franchise_title(alias, candidate):
            return True
    return False
