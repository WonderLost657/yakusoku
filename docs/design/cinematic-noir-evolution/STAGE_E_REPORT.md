# Stage E report — Immersive Playback

Stage E applies Cinematic Noir v2 to the existing MPV screens. The [capability inventory](STAGE_E_CAPABILITY_INVENTORY.md) records the supported controls and their production locations.

## Delivered

- The HUD uses deep edge scrims, ivory controls and silver metadata. Back, title, actual MPV resolution, lock and settings occupy the top. Play/pause and seek sit in the center, with Episodes, Audio, Subtitles, Speed and Quality and servers in the bottom strip. The least-used device controls remain in settings. Short landscape layouts place time labels beside the timeline to save height.
- The Seeker still uses MPV position, duration, buffered read-ahead and chapter markers. It keeps drag position local and invokes the existing seek callback only on a completed selection. Existing preview data stays attached to the seek interaction.
- A 150 ms opacity transition uses the Stage B motion token. Hidden controls release their hit areas immediately while the decorative scrim fades. Auto-hide pauses during timeline touches, seeks, selection panels and TalkBack touch exploration. Brightness and volume retain their existing indicators. Double-tap feedback is now a compact static label.
- The episode drawer keeps its lazy list, playback ordering, bookmark and filler actions. It uses an explicit current-episode label and stored watched or elapsed progress. Stored progress is converted from milliseconds for display.
- Local Anime Source refreshes its existing episode catalogue when Details opens. Local playback no longer waits for an extension choice. Online source selection keeps the Phase 5 confirmation flow.
- Stream selector rows identify provider labels and resolution, including unknown values. Language grouping, descending resolution ordering, safe fallback and successful-load memory use the original matcher. Resolving has an explicit Cancel action. Audio, subtitles, speed and quality reuse the same sheet shell and expose selected tabs.
- Media recovery distinguishes seeking, buffering and load failure. The existing failure path records a technical playback error and presents Retry and, when available, Quality and servers. Private URLs and headers are omitted from the error UI.

## Concept differences

The concept shows three transport glyphs. Production keeps dedicated episode and ten-second seek actions as well as play/pause. Quality and server access appears only where the capability is available. The audio and subtitle views show actual tracks, including external and secondary options supported by the player.

## Verification

Gradle assembled the ARM64 and x86_64 debug builds. The final focused rerun passed 54 tests across AnimeDetailsTabRegressionTest, CinematicMotionInteractionTest, StreamSelectorTest and YtieEngineAndStorageTest. An earlier broad run passed 92 tests, including playback routing, episode loading and PiP. A later YTIE recovery run failed once and passed on the final rerun. Its timing dependence remains unresolved. The API 37 emulator installed the final x86_64 build. Yakusoku displayed a startup ANR, and the device helper could not recover from it. Playback and native captures remain unverified. Native acceptance checks are documented in the [handoff](STAGE_E_HANDOFF.md).

The ARM64 debug APK at `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` verifies with Android Debug and APK Signature Scheme v2.

- ARM64 SHA-256: `66ab3f8d0a5eb8d219404d90ab81f2165b4ff74857f38ed5c2e12c13875b90ee`
- x86_64 SHA-256: `ffee57fb1af9ebd13d79e41131efcd081d945d735e22c84eaa84354a44f242fa`

Stage D's pre-existing `SavedLibraryUiTest.continueWatchingKeepsResumeActionAndProgressWithoutHistoryLink` failure remains separate from the Stage E regression run.

Native fixture discovery exposed a local source API mismatch. The built-in source now forwards independent Details refresh requests to its existing file readers. The final build installed, but the API 37 emulator reported a Yakusoku ANR and device recovery failed. No native player capture or real playback verification is claimed.
