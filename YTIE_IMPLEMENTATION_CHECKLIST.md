# YAKUSOKU TASTE INTELLIGENCE ENGINE (YTIE) — PHASE 1A CHECKLIST

- Target: Comprehensive Behavioural Event Engine (local-first, privacy-controlled, non-destructive)
- Baseline Checkpoint: `328d5cc10` / `bd8a9f5b7`

## Stages

- [x] 1. Existing infrastructure inspection (SQLDelight `AnimeDatabase` v138, Injekt DI, `PlayerViewModel`/`PlayerActivity`/MPV, `HomeScreenModel`, `DiscoveryScreenModel`, `SearchScreenModel`, `AnimeScreenModel`, `FeedbackRepository`, `SyncManager`, `SettingsDataScreen`)
- [x] 2. Typed event contract, playback timeline reconstructor, and neutral feature models (`domain`: `tachiyomi.domain.ytie.*`)
- [x] 3. Persistent versioned event storage & non-destructive migration (`data`: `139.sqm`, `ytie_behavioural.sq`, `YtieEventRepositoryImpl`, legacy importer, portable export, deletion tombstones)
- [x] 4. Application & navigation session intelligence (`app`: `YtieBehaviouralEngine`, `ProcessLifecycleOwner`, `HomeScreen` tab transitions, unclean process-death recovery)
- [x] 5. Semantic interaction instrumentation (`HomeScreenModel`, `AnimeLibraryScreenModel`, `AnimeLibraryTab`, `ScheduleScreenModel`, `DiscoveryScreenModel`, `AnimeScreenModel`)
- [x] 6. Search & discovery instrumentation (`SearchScreenModel`, `DiscoveryScreenModel`, `HomeScreenModel` recommendation impressions & selections, `HomeComponents.PickedForYourTasteSection`)
- [x] 7. Anime Details interaction intelligence (`AnimeScreenModel`, `AnimeScreen`, `AnimeInfoHeader` synopsis expansion, related anime, source switching, active dwell tracking)
- [x] 8. Comprehensive MPV playback event instrumentation (`PlayerActivity`, `PlayerViewModel`, `PlayerObserver`)
- [x] 9. Episode timeline & interval reconstruction (`EpisodeTimelineReconstructor`: watched intervals, seeks, pauses, buffering, speed-adjusted real vs media duration, PiP vs background, edition separation, idempotent checkpoint persistence)
- [x] 10. Library & explicit-feedback instrumentation (`FeedbackRepository`, `AnimeScreenModel` library/favorite/track/rating mutations, `AnimeTrackInfoDialog`)
- [x] 11. Deterministic behavioural feature extraction (`YtieFeatureExtractor`: anime, episode, session features, rewatch vs resume vs error restart, explicit drop vs inactivity, `ContentSenseAttachment` interface)
- [x] 12. Privacy & user controls (`YtiePreferences`, `YtieBehaviouralDataControls` in `SettingsDataScreen`: enable/disable, query text opt-in, retention window, storage volume, export JSON, selective/full delete)
- [x] 13. Migration, compatibility, event, playback, timeline & feature extraction unit tests (`YtieTimelineAndFeatureTest` + `YtieEngineAndStorageTest`)
- [x] 14. Realistic workload performance benchmarks (`YtiePerformanceBenchmarkTest`)
- [x] 15. Signed ARM64 debug APK build & verification (`app/build/outputs/apk/...`)
