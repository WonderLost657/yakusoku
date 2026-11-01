"""
Identity Resolver for cross-provider anime entity resolution and deduplication.
Enforces strict guardrails against unsafe automatic merges across sequels, remakes,
movies, and ambiguous matches, while preserving all provider mappings.
"""

import re
from typing import List, Optional
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.crawler.provider import DiscoveredAnime
from app.models.catalog import CanonicalAnime, ProviderAnimeMapping


def normalize_title(title: str) -> str:
    """
    Normalizes anime title by converting to lower case, removing punctuation,
    and collapsing whitespace.
    """
    if not title:
        return ""
    # Strip symbols and punctuation, keep alphanumeric
    cleaned = re.sub(r"[^\w\s]", " ", title.lower(), flags=re.UNICODE)
    # Collapse multiple whitespaces
    return " ".join(cleaned.split())


class IdentityResolver:
    """
    Resolves discovered provider items to canonical database entities.
    Guarantees:
    1. Deterministic mapping: existing (provider_id, provider_anime_id) always resolves to its canonical anime.
    2. Guarded matching: prevents unsafe merges for remakes, reboots, distinct seasons, movies vs TV.
    3. Ambiguity aversion: if multiple canonical candidates match title without clear disambiguation,
       it avoids guessing and treats the item as distinct.
    4. Mapping preservation: unresolved or distinct items receive their own canonical entity with provider mapping intact.
    """

    async def resolve_anime(
        self,
        session: AsyncSession,
        discovered: DiscoveredAnime,
    ) -> Optional[CanonicalAnime]:
        """
        Attempts to safely resolve a DiscoveredAnime to an existing CanonicalAnime.
        Returns matched CanonicalAnime if verified with high confidence, or None if unsafe/distinct.
        """
        # Step 1: Check existing provider mapping (exact provider key)
        mapping_stmt = (
            select(ProviderAnimeMapping)
            .where(
                ProviderAnimeMapping.provider_id == discovered.provider_id,
                ProviderAnimeMapping.provider_anime_id == discovered.provider_anime_id,
            )
            .options(selectinload(ProviderAnimeMapping.canonical_anime))
        )
        mapping_result = await session.execute(mapping_stmt)
        mapping = mapping_result.scalar_one_or_none()
        if mapping and mapping.canonical_anime:
            return mapping.canonical_anime

        # Step 2: Match by normalized title
        norm_title = normalize_title(discovered.title)
        if not norm_title:
            return None

        title_stmt = (
            select(CanonicalAnime)
            .where(CanonicalAnime.title_normalized == norm_title)
            .options(
                selectinload(CanonicalAnime.provider_mappings),
                selectinload(CanonicalAnime.episodes),
            )
        )
        title_result = await session.execute(title_stmt)
        candidates: List[CanonicalAnime] = list(title_result.scalars().all())

        if not candidates:
            return None

        # Step 3: Filter candidates through safety guardrails to prevent unsafe automatic merges
        safe_candidates: List[CanonicalAnime] = []
        for cand in candidates:
            if not self._is_safe_merge(cand, discovered):
                continue
            safe_candidates.append(cand)

        # Ambiguity check: Only merge if exactly ONE candidate safely satisfies all guardrails
        if len(safe_candidates) == 1:
            return safe_candidates[0]

        # In ambiguous cases (>1) or incompatible cases (0), return None so a separate canonical record is created
        return None

    def _is_safe_merge(self, canonical: CanonicalAnime, discovered: DiscoveredAnime) -> bool:
        """
        Evaluates whether merging discovered anime with an existing canonical record is safe.
        Rejects remakes, reboots, movies vs TV series, distinct release years, and different seasons.
        """
        # 1. Year check (remakes/reboots e.g. 2001 vs 2019)
        if canonical.year is not None and discovered.year is not None:
            # Allow at most 1 year difference to account for split seasons / boundary air dates
            if abs(canonical.year - discovered.year) > 1:
                return False

        # 2. Season check (different seasons/cours in the same year)
        if (
            canonical.season is not None
            and discovered.season is not None
            and canonical.year is not None
            and discovered.year is not None
            and canonical.year == discovered.year
        ):
            if canonical.season.strip().lower() != discovered.season.strip().lower():
                return False

        # 3. Format / Type check (e.g. Movie vs TV series)
        disc_type = (discovered.metadata_payload.get("type") or "").strip().lower()
        if disc_type:
            # Check if canonical has episode count indicating TV series (>1) while discovered is Movie (1)
            if disc_type in ("movie", "film", "special") and canonical.episode_count and canonical.episode_count > 3:
                return False
            if disc_type in ("tv", "tv series") and discovered.episode_count and discovered.episode_count > 3:
                if canonical.episode_count == 1:
                    return False

        # 4. Episode count divergence
        if canonical.episode_count and discovered.episode_count:
            # E.g. 12 vs 175 or 1 vs 24
            if abs(canonical.episode_count - discovered.episode_count) > 5 and min(canonical.episode_count, discovered.episode_count) <= 3:
                return False

        return True
