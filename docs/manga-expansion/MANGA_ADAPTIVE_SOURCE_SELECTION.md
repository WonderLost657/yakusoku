# Manga Adaptive Source Selection (M5A)

## Architecture

Adaptive manga source selection reuses YTIE's `ytie_reading` storage and extracts shared ranking mechanics without introducing a separate manga intelligence engine or mixing anime playback counts with manga reading counts.

- Shared ranker: `app/src/main/java/eu/kanade/tachiyomi/ui/entries/AdaptiveSourceRanker.kt` provides media-independent `eligibleSources` and `rankCandidates`. Both `AdaptiveSourceSelector` (anime) and `MangaAdaptiveSourceSelector` (manga) delegate ranking to it.
- Manga evidence aggregation: `ReadingStore.successfulSourceUsageStats()` queries bounded recent rows (`events(2048L)`), requires `owner.isCurrent()`, filters to `ReadingKind.ENGAGED`, `work.startsWith("manga:")`, `source != 0L && source != -1L`, `(chapter ?: 0L) > 0L`, non-blank `session`, and non-imported context, counts distinct sessions per `sourceId`, and sorts by `(sessionCount DESC, lastLoadedUtcMs DESC, sourceId ASC)`. Results are cached per `(revision, rawEventRetentionDays)` and invalidated on evidence mutation or deletion.
- Eligibility gates (`MangaAdaptiveSourceSelector`): requires installed extension support for API `1.4..1.5` (`MangaExtensionLoader.supportsLibraryVersion`), excludes disabled sources (`disabledMangaSources`), enforces NSFW preference (`showNsfwSource`), filters enabled manga languages (`mangaLanguages`), excludes local/stub sources, and promotes compatible enabled sibling sources within the same multi-source extension when the primary used source is disabled.

## Precedence and Non-Destructive Preservation

In `MangaScreenModel`:

1. Explicit manual source selection (`sourcePreferences.mangaSelectedSourceId(mangaId)`).
2. Highest-ranked eligible installed manga source matching the canonical work.
3. Next-ranked eligible installed source with a reliable match.
4. Original/existing manga source (`primaryManga.source`) fallback.

Switching to an alternate source (`M2`) resolves or inserts an independent non-favorite `Manga` row (`favorite = false`, copying viewer/chapter flags on initial insert only) via `resolveNonDestructiveSourceManga` and `mangaProviderUrl(primaryId, sourceId)`. The original `Manga` row (`M1`), library membership, categories, chapter read/unread states, bookmarks, `lastPageRead`, reading history, trackers, and per-series reader preferences remain untouched.

## Canonical Matching and Chapter Safety

`CanonicalMangaMatcher` requires exact normalized title match (`normalizeTitle` or verified alternative-title match), compatible format/edition tokens (`editionsCompatible`), non-contradictory author/artist (`creatorsCompatible`), unambiguous single top candidate, and post-detail verification (`verifyDetailsCompatible`) before selecting a match. Substring similarity and ambiguous ties are rejected.

Chapter progress is not cross-reconciled by chapter number alone; chapters retain independent per-source progress on `M2` while preserving `M1`. Asynchronous source matching skips local manga and incognito mode, bounds network search/detail verification (max 3 candidates, `8s`/`10s` timeouts), and cancels/ignores stale results on manga change, screen disposal, source revocation, or profile switch.

## Settings

`PersonalizationSettingsScreen` (`ReadingPreferences`) exposes `Automatically select preferred manga source` (`SourcePreferences.autoSelectPreferredMangaSource()`, default `true`) independently from anime auto-selection (`autoSelectPreferredAnimeSource`) and without enabling `ytie_reading` consent (`false` by default). Deleting reading data immediately removes source ranking influence.
