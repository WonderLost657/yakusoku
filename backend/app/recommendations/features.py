"""
Anime feature extraction, normalization, and provenance resolution.
Normalizes metadata across AniList, Kitsu, and AnimeKai while maintaining provenance.
"""

import re
from typing import Any, Dict, List, Optional
from app.recommendations.models import AnimeFeatures, AnimeProvenance, FranchiseInfo


def normalize_term(term: str) -> str:
    """Normalizes string for case and symbol invariant comparison."""
    return term.strip().lower()


def normalize_title(title: str) -> str:
    """Normalizes anime title by converting non-alphanumeric character sequences into hyphens."""
    return re.sub(r"[^a-z0-9]+", "-", title.lower().strip()).strip("-")


def extract_franchise_info(title: str, anime_id: Optional[str] = None) -> FranchiseInfo:
    """Extracts franchise root identity and season sequencing from title."""
    lower = title.lower().strip()
    root_base = re.split(r":\s*|\s*-\s*|\s*–\s*", lower)[0].strip()

    # Strip movie / season tokens for clean root
    without_season = re.sub(r"(?i)\s+(the\s+)?(movie|film|ova|special).*", "", root_base)
    without_season = re.sub(r"(?i)\s+(season|part|cour|act)\s+\d+.*", "", without_season)
    without_season = re.sub(r"(?i)\s+(ii|iii|iv|v|vi|vii|viii|ix|x)$", "", without_season)
    without_season = re.sub(r"(?i)\s+\d+(st|nd|rd|th)\s+season.*", "", without_season).strip()

    root_id = normalize_title(without_season) or normalize_title(title)

    # Detect season number
    season_match = re.search(r"(?i)\bseason\s*(\d+)", lower)
    if season_match:
        season_num = int(season_match.group(1))
    elif re.search(r"(?i)\b2nd\s+season\b", lower) or re.search(r"\b(ii|2)\b", lower):
        season_num = 2
    elif re.search(r"(?i)\b3rd\s+season\b", lower) or re.search(r"\b(iii|3)\b", lower):
        season_num = 3
    elif re.search(r"(?i)\b4th\s+season\b", lower) or re.search(r"\b(iv|4)\b", lower):
        season_num = 4
    else:
        season_num = 1

    return FranchiseInfo(
        root_id=root_id,
        root_title=without_season.title() or title,
        season_number=season_num,
        order_in_franchise=season_num,
        canonical_order=season_num,
        is_root=(season_num == 1),
    )


def build_anime_features(
    anime_id: Optional[str] = None,
    title: str = "",
    id: Optional[str] = None,
    genres: Optional[List[str]] = None,
    tags: Optional[List[str]] = None,
    themes: Optional[List[str]] = None,
    format: Optional[str] = None,
    format_type: str = "TV",
    release_year: Optional[int] = None,
    season: Optional[str] = None,
    studios: Optional[List[str]] = None,
    source_material: Optional[str] = None,
    narrative_characteristics: Optional[List[str]] = None,
    story_progression: Optional[str] = None,
    worldbuilding: Optional[str] = None,
    status: Optional[str] = None,
    total_episodes: Optional[int] = None,
    poster_url: Optional[str] = None,
    synopsis: Optional[str] = None,
    franchise: Optional[FranchiseInfo] = None,
    average_score: Optional[float] = None,
    score_mean: Optional[float] = None,
    popularity_score: Optional[float] = None,
    popularity: Optional[float] = None,
    provenance: Optional[List[AnimeProvenance]] = None,
    metadata_confidence: float = 0.85,
    anilist_id: Optional[int] = None,
    kitsu_id: Optional[str] = None,
    animekai_url: Optional[str] = None,
) -> AnimeFeatures:
    """Constructs validated AnimeFeatures entity with extracted franchise hierarchy."""
    resolved_id = anime_id or id or ""
    resolved_format = (format or format_type or "TV").upper()
    resolved_score = average_score if average_score is not None else score_mean
    raw_pop = popularity_score if popularity_score is not None else popularity
    if raw_pop is None:
        resolved_pop = 0.5
    elif raw_pop > 1.0:
        resolved_pop = raw_pop / 100.0
    else:
        resolved_pop = raw_pop

    norm_genres = [normalize_term(g) for g in (genres or []) if g and g.strip()]
    norm_tags = [normalize_term(t) for t in (tags or []) if t and t.strip()]
    norm_themes = [normalize_term(th) for th in (themes or []) if th and th.strip()]
    norm_studios = [normalize_term(s) for s in (studios or []) if s and s.strip()]
    norm_narrative = [normalize_term(n) for n in (narrative_characteristics or []) if n and n.strip()]

    resolved_franchise = franchise or extract_franchise_info(title, resolved_id)

    return AnimeFeatures(
        id=resolved_id,
        title=title,
        genres=norm_genres,
        tags=norm_tags,
        themes=norm_themes,
        format=resolved_format,
        release_year=release_year,
        season=season.capitalize() if season else None,
        studios=norm_studios,
        source_material=source_material,
        narrative_characteristics=norm_narrative,
        story_progression=story_progression,
        worldbuilding=worldbuilding,
        status=status,
        total_episodes=total_episodes,
        poster_url=poster_url,
        synopsis=synopsis,
        franchise=resolved_franchise,
        average_score=resolved_score,
        popularity_score=max(0.0, min(1.0, resolved_pop)),
        provenance=provenance or [AnimeProvenance(source="catalog", confidence=metadata_confidence)],
        metadata_confidence=max(0.0, min(1.0, metadata_confidence)),
        anilist_id=anilist_id,
        kitsu_id=kitsu_id,
        animekai_url=animekai_url,
    )
