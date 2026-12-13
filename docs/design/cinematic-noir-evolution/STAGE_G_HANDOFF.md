# Stage G handoff — Consolidated Stage H Verification Inventory

Stage G engineering is complete with focused automated verification (`225/225` tests passing across 29 classes) and a signed ARM64 debug APK. Native device verification remains open because `adb devices -l` returned no attached physical device or booted emulator, and bounded emulator recovery was skipped per Stage E startup ANR findings. Stage H has not started.

## Build under test

- APK: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` (`96M`)
- APK SHA-256: `e3bfb98edac15b3326744e5c81fea73f1e97036c1f16f2a8c7c1a8820e0a5da4`
- Signer: `C=US, O=Android, CN=Android Debug` (certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`)

## Consolidated Stage H native verification matrix

Use a physical ARM64 Android device (and an isolated synthetic profile so no fixture activity touches a real account). Record device model, Android version, font scale, timezone, display size and build SHA-256.

1. **Startup & ANR trace investigation (#0052, #0056)**:
   - Cold-launch the ARM64 debug APK on physical hardware; capture Perfetto/ANR traces if any startup stall occurs and confirm root cause before release acceptance.
2. **Global navigation, motion & adaptive layouts (Stage G)**:
   - Inspect bottom navigation (`YakusokuNavigationBar`) and `NavigationRail` across compact phone, standard/large phone, landscape, expanded tablet/foldable (`>840 dp`), 1.6x font scale and gesture-navigation insets.
   - Verify tab switching, rapid repeated navigation, interrupted transitions, predictive back / system back, destination scroll/filter restoration (Home, Explore, Search, Library, Schedule, Personalization, Statistics, Watch History) and bottom-nav ↔ rail state preservation across rotation/resize.
   - Toggle Android `Animator duration scale = 0` (reduced motion) and confirm transitions, dialogs, sheets and charts resolve immediately without blocking callbacks.
   - Verify TalkBack focus order, `Selected`/`Not selected` announcements, `48×48 dp` minimum targets (64 dp bottom nav slots), destructive `KineticDialog` differentiation and zero unintended vibration on ordinary card taps.
   - Capture short motion recordings and static screenshots (noting static captures do not prove smoothness).
3. **Discovery, Library & Schedule (Stages C–D)**:
   - Verify populated/loading/error Home, Continue Watching card → Details vs explicit `Resume episode`, Explore sections/genre tiles/pagination, Search filters/recent queries/results, Anime Details compact poster/title/backdrop scrim/source switch, Library categories/selection/progress, and Schedule week/date transitions and dialogs.
4. **Playback & MPV acceptance (Stage E)**:
   - Verify real MPV playback lifecycle, HUD visibility/auto-hide/touch release, timeline scrubbing/seek commit, stream selection & remembered variant persistence, audio/subtitle/speed sheets, episode drawer, PiP, screen lock, media error recovery and YTIE playback instrumentation.
5. **Personal experience, sync & privacy (Stage F)**:
   - Verify Statistics overview, all 7 analytical groups, real-date calendar cells and export; Personalization explicit vs inferred separation, spoiler reveal and separate correction/reset dialogs; Watch History grouping/timeline/export/deletion; You, Guest/Account/Firebase sync boundaries (including real two-device sync acceptance #0027); and YTIE privacy controls.

## Preserved release risks and test hygiene for Stage H

Carry all unresolved items from [release issues](RELEASE_ISSUES.md) into Stage H:

- Yakusoku startup ANRs (#0052, #0056).
- Intermittent YTIE recovery failure (#0061) at `YtieEngineAndStorageTest.kt:307`.
- Real two-device YTIE account synchronization acceptance (#0027).
- Deferred TasteFusion sync provenance (#0032).
- Pre-existing Stage D `SavedLibraryUiTest.continueWatchingKeepsResumeActionAndProgressWithoutHistoryLink` fixture failure.
- Pre-existing `TasteFusionIntegrationAndBenchmarkTest` migration `143 → 144` failure (`no such table: main.ytie_playback_sessions` at `TasteFusionIntegrationAndBenchmarkTest.kt:195`), including validation of the actual production migration chain.
- Outstanding native visual, motion, playback and TalkBack verification across Stages C–G.
