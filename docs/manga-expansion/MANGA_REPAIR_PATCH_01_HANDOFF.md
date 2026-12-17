# Repair 01 handoff

Start with the [report](MANGA_REPAIR_PATCH_01_REPORT.md), [extension matrix](MANGA_EXTENSION_COMPATIBILITY_MATRIX.md) and section L of [physical acceptance](../design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md).

## Resume points

| Checkpoint | Local commit | Contents |
|---|---|---|
| R1A | b8df55f62 and 24cc30287 | Initial loader and source API work, diagnostics and archive agreement |
| R1B | 9af70ddc0 | Shared AniList discovery, canonical details and saves, Home and ranking |
| R1C | c69bcde30 | Shared Hub presentation and controls |
| R1D | bc82527c2, d42544aa7, cc1a34a08 | Durable provider memo, M5 picker, fixture APK variants, regression checks and SQL fixture updates |

Keep the full sequence for device verification. The app and generated SQL interfaces must come from the same checkout. The APK revision precedes documentation-only commits.

## Reproduction

Use a disposable profile with permitted data. The app has no built-in extension repository. Open Manga Explore without online extensions, select a region and a genre, search, open a work and save it. Check Library, return to Details and compare both Extension Hub tabs. Use Sources for the original provider search.

For the controlled package sequence, compile the debug unit tests, then run `bash scripts/build-manga-fixture.sh` with ANDROID_HOME set. Test-only APKs are under `app/build/outputs/manga-m2/fixture/apk`. Builds 1 and 2 are 1.5, build 3 exercises the 1.6 memo and page contract and build 4 declares unsupported 1.7. The fixture intercepts its own HTTP requests. Refresh its chapter list after updating to build 3. Check the trust prompt on each build. A real matching authorized catalogue is still needed to verify the complete AniList-to-reader flow.

## Remaining gate

Record the user's original package/API metadata and the exact classification on their phone. Confirm independent discovery and visual parity there. Keep Project Velocity deferred. No push or deployment is authorized.
