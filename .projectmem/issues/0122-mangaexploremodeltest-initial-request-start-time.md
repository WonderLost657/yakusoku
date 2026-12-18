# #0122 MangaExploreModelTest initial request start timed out at line 44 in mixed app suite. Unlike later waits the first wait does not drain the Robolectric main looper.

- 2026-12-18T13:23:57Z `issue`: MangaExploreModelTest initial request start timed out at line 44 in mixed app suite. Unlike later waits the first wait does not drain the Robolectric main looper. [app/src/test/java/eu/kanade/tachiyomi/ui/discovery/manga/MangaExploreModelTest.kt:44]
- 2026-12-18T13:24:13Z `attempt`: Drain the main looper in the first wait just like both completion waits. Preserve 5000 ms deadline, exact request count and row assertion. (partial)
- 2026-12-18T13:29:19Z `fix`: MangaExploreModelTest passes after draining the paused main looper on first request start. Mixed app selection passed 164/164 with unchanged assertions.
