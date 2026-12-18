# #0121 Mixed app rerun failed MangaAdaptiveSourceSelectionTest after rapid dispose. Expected empty URL but observed /late. Initial mixed run passed.

- 2026-12-18T13:19:06Z `issue`: Mixed app rerun failed MangaAdaptiveSourceSelectionTest after rapid dispose. Expected empty URL but observed /late. Initial mixed run passed. [app/src/test/java/eu/kanade/tachiyomi/ui/entries/manga/MangaAdaptiveSourceSelectionTest.kt:739]
- 2026-12-18T13:19:58Z `attempt`: 49795cb6f invalidates source operations on disposal and checks ownership under the same lock as URL persistence. Test now rejects late manual selection as well. (partial)
- 2026-12-18T13:23:48Z `fix`: 49795cb6f passed MangaAdaptiveSourceSelectionTest rapid disposal with both original cache assertion and added late manual override assertion.
