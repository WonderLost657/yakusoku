# Release issue register

These issues carry into Stage H release readiness. Passing a rerun does not close an intermittent failure.

| Issue | Evidence | Status and acceptance |
|---|---|---|
| Yakusoku startup ANR (#0052, #0056) | Stage E API 37 x86_64 emulator reported `Process ... failed to complete startup`; the device helper could not recover. Cause is unconfirmed. Earlier Phase 5.1 captures lacked a Yakusoku ANR trace. | Open. Capture an app-specific trace on a physical device or reliable emulator and establish cause before release acceptance. |
| YTIE application-session recovery (#0061) | `YtieEngineAndStorageTest.application session foreground, background, PiP, and unclean process death recovery` failed on a repeated Stage E Gradle run: `expected:<UNCLEAN_OR_PROCESS_DEATH> but was:<ACTIVE>` at `YtieEngineAndStorageTest.kt:307`. The test uses asynchronous recovery and a 150 ms delay. It passed before and on the final focused rerun under variable host/emulator load. | Open. Reproduce and identify the timing or ordering cause; one passing rerun does not resolve it. Stage F does not change recovery. |
| YTIE account synchronization (#0027) | Real two-device restoration and on-device YTIE replay remain unverified. | Open. Validate a real two-device restore and replay with appropriate consent. |
| TasteFusion sync provenance (#0032) | Merged library and legacy feedback can be persisted as explicit preferences, obscuring provenance. | Deferred. Preserve current scope and track separately. |
| Stage D library test | `SavedLibraryUiTest.continueWatchingKeepsResumeActionAndProgressWithoutHistoryLink` also failed on a clean pre-Stage D tree. | Pre-existing fixture failure; do not treat as a Stage F regression. |
| Stage E native playback | API 37 emulator startup ANR prevented captures and real playback verification. | Open. Complete the physical-device matrix in [Stage E handoff](STAGE_E_HANDOFF.md). |
| Stage F native verification | `adb devices -l` returned no attached device or booted emulator during Stage F; bounded emulator recovery was skipped due to the open Stage E startup ANR/device failure. | Open. Complete physical-device matrix in [Stage F handoff](STAGE_F_HANDOFF.md). |
| TasteFusion migration 143→144 test | `TasteFusionIntegrationAndBenchmarkTest > migration 143 to 144 preserves existing bs and cs tables and creates all tf tables` fails with `SQLiteException: no such table: main.ytie_playback_sessions` at `TasteFusionIntegrationAndBenchmarkTest.kt:195` (test `onCreate` schema fixture omits `ytie_playback_sessions` referenced by a later index migration). Five other tests in the class pass. | Pre-existing test-fixture failure; Stage F made no schema changes. Track for Stage H test hygiene. |
