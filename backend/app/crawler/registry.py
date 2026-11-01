"""
Provider Registry for managing catalog discovery providers.
"""

from typing import Dict, List, Optional
from app.crawler.provider import AniDbProvider, ProviderInterface


class ProviderRegistry:
    def __init__(self):
        self._providers: Dict[str, ProviderInterface] = {}

    def register(self, provider: ProviderInterface) -> None:
        """Register a provider instance."""
        self._providers[provider.provider_id] = provider

    def unregister(self, provider_id: str) -> Optional[ProviderInterface]:
        """Unregister a provider by id."""
        return self._providers.pop(provider_id, None)

    def get(self, provider_id: str) -> Optional[ProviderInterface]:
        """Get provider by id."""
        return self._providers.get(provider_id)

    def list_providers(self) -> List[ProviderInterface]:
        """List all registered providers."""
        return list(self._providers.values())

    def clear(self) -> None:
        """Clear all registered providers."""
        self._providers.clear()


# Default global registry pre-seeded with AniDB
provider_registry = ProviderRegistry()
provider_registry.register(AniDbProvider())
