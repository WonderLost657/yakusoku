# #0014 Phase 3 regression run reproduced AniList playback test failure: TrackerManager.activeTracker() has no MockK answer

- 2026-12-10T15:24:59Z `issue`: Phase 3 regression run reproduced AniList playback test failure: TrackerManager.activeTracker() has no MockK answer [app/src/test/java/eu/kanade/tachiyomi/data/track/anilist/AnilistPlaybackTrackingTest.kt]
- 2026-12-10T15:25:25Z `attempt`: Configured AniList as the selected tracker in the test fixture and retained its update assertion (partial)
- 2026-12-10T15:52:12Z `fix`: All 23 AniList playback tests pass with the real selected-tracker fixture path and original update assertion [app/src/test/java/eu/kanade/tachiyomi/data/track/anilist/AnilistPlaybackTrackingTest.kt:840]
