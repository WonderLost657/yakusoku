# Stage E report — in progress

Stage E is **not engineering-complete**. The approved player concept was reviewed against source; native player comparison and real playback acceptance remain outstanding.

## Changes

- Player lock, speed, skip and episode actions have 48 dp minimum heights. The lock icon is decorative because the adjacent label already names the action.
- The settings menu reports its visibility to the existing overlay timer. The timer pauses while the menu is open and restarts when it closes.
- The episode drawer displays stored watched or partial elapsed state, uses champagne for the current episode, and gives bookmark and filler actions 48 dp targets. Episode ordering and callbacks are unchanged.
- [Playback capability inventory](STAGE_E_CAPABILITY_INVENTORY.md) records the initial source inspection. Existing MPV, selection, seek and instrumentation services remain in place.

## Verification and limits

`:app:assembleDebug` and the focused `StreamSelectorTest` (12 tests) and `CinematicMotionInteractionTest` (17 tests) passed. The latter covers settings-menu callbacks, episode watched/partial labels and skip/episode target heights. Another 55 tests passed across timeline segments, MPV player, playback routing, episode loading, YTIE storage and Anime Details source selection. The API 37 emulator installed the new x86_64 build. After launch, the device helper twice reported `Android snapshot helper returned insufficient foreground app content`; its screenshot showed a black screen. No cause was established. No native player captures, real playback or physical-device acceptance are claimed here.

The signed ARM64 debug APK is `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`. APK Signature Scheme v2 verifies. SHA-256: `52aa7e65fd6466e57e7cb36119a85bf3cffdcc74097fb1da59074c4962a513a1`. This is an interim build, not Stage E acceptance.

Stage D's pre-existing `SavedLibraryUiTest.continueWatchingKeepsResumeActionAndProgressWithoutHistoryLink` failure remains separate. Remaining work is listed in [STAGE_E_HANDOFF.md](STAGE_E_HANDOFF.md).
