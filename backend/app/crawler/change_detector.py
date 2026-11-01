"""
Change Detector for identifying updates, additions, and mutations in discovered anime and episodes.
"""

from typing import List
from app.crawler.provider import DiscoveredAnime, DiscoveredEpisode
from app.models.catalog import CanonicalAnime, CanonicalEpisode


class ChangeDetector:
    """
    Detects whether newly discovered anime or episode payloads introduce
    updates compared to currently persisted records.
    """

    def has_anime_changed(
        self,
        canonical: CanonicalAnime,
        discovered: DiscoveredAnime,
    ) -> bool:
        """
        Returns True if discovered anime has newer or more complete metadata.
        """
        if discovered.poster_url and discovered.poster_url != canonical.poster_url:
            return True
        if discovered.synopsis and discovered.synopsis != canonical.synopsis:
            return True
        if discovered.status and discovered.status != canonical.status:
            return True
        if discovered.season and discovered.season != canonical.season:
            return True
        if discovered.year and discovered.year != canonical.year:
            return True
        if discovered.episode_count and discovered.episode_count != canonical.episode_count:
            return True
        return False

    def filter_new_or_changed_episodes(
        self,
        existing_episodes: List[CanonicalEpisode],
        discovered_episodes: List[DiscoveredEpisode],
    ) -> tuple[List[DiscoveredEpisode], List[tuple[CanonicalEpisode, DiscoveredEpisode]]]:
        """
        Separates discovered episodes into brand-new episodes and modified episodes.
        Matches by episode_number.
        """
        existing_by_num = {ep.episode_number: ep for ep in existing_episodes}
        new_episodes: List[DiscoveredEpisode] = []
        changed_episodes: List[tuple[CanonicalEpisode, DiscoveredEpisode]] = []

        for disc in discovered_episodes:
            if disc.episode_number not in existing_by_num:
                new_episodes.append(disc)
            else:
                existing = existing_by_num[disc.episode_number]
                if self.has_episode_changed(existing, disc):
                    changed_episodes.append((existing, disc))

        return new_episodes, changed_episodes

    def has_episode_changed(
        self,
        canonical_ep: CanonicalEpisode,
        discovered_ep: DiscoveredEpisode,
    ) -> bool:
        """
        Returns True if episode title or filler status differs.
        """
        if discovered_ep.title and discovered_ep.title != canonical_ep.title:
            return True
        if discovered_ep.is_filler != canonical_ep.is_filler:
            return True
        return False
