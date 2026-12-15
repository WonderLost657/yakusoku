# #0093 Anime Home and Discovery observe only persisted anime profiles. A local transfer toggle can leave already displayed recommendations stale.

- 2026-12-15T00:06:34Z `issue`: Anime Home and Discovery observe only persisted anime profiles. A local transfer toggle can leave already displayed recommendations stale.
- 2026-12-15T00:34:08Z `attempt`: Added TasteRankRecommendationCache.transferChanges (MutableSharedFlow, buffer 1, DROP_OLDEST). ReadingStore.changed() emits only while transfer is enabled; setTransfer() always emits so disabling transfer still refreshes displayed anime recommendations. (worked)
- 2026-12-15T00:34:08Z `fix`: HomeScreenModel collects transferChanges into refreshRecommendations and DiscoveryScreenModel reloads recommended rails only. Verified by compilation and focused Home, Discovery, TasteFusion and Anime Details suites; on-device refresh confirmation remains with M4.5-04.
