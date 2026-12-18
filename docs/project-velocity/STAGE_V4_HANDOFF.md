# V4 handoff

Signed candidate 0.18.2.1-8457 uses source 49795cb6f. Use that commit for the binary and the latest test-only Explore wait correction for host verification. The [report](STAGE_V4_REPORT.md) contains the digest and mixed-run failures.

Start with the [stage report](STAGE_V4_REPORT.md). All commits are local. Stop before V5.

## Reproduce

Run the following from the root with V3's cached Android, NDK, Cargo and uv tools. Use only synthetic fixtures. Save the domain XML before the comparison driver overwrites it. The benchmark flag enables the existing host probes. The application build produces the configured splits. Retain the ARM64 APK. The [original comparison procedure](V4_INTELLIGENCE_PROCESSING_AUDIT.md) explains the baseline.

```sh
python3 docs/design/cinematic-noir-evolution/check_upgrades.py
(cd native && cargo fmt --check && cargo clippy --offline --locked --all-targets -- -D warnings && cargo test --offline --release --locked --all-targets)
VELOCITY_BENCH=1 YTIE_UNIFIED=/tmp/optimized.jsonl YTIE_FIXTURES="$PWD/ytie/fixtures.jsonl" ./gradlew --offline --no-parallel --max-workers=2 -PvelocityNative=true -PvelocityHost=true :domain:cleanCompileDebugUnitTestKotlin :domain:testDebugUnitTest --tests '*VelocityBenchmarkTest' --tests '*Unified*Test' --tests '*DomainTest' --tests '*RecommendationQualityEvaluatorTest' --rerun
(cd ytie && uv run --offline --frozen python -m unittest -v)
uv run --project ytie --frozen --offline python ytie/unified.py /tmp/optimized.jsonl
uv run --project ytie --frozen --offline python ytie/compare.py
VELOCITY_BENCH=1 ./gradlew --offline --max-workers=2 --no-parallel --continue -PvelocityNative=true -PvelocityHost=true :app:testDebugUnitTest --tests '*Velocity*Test' --tests '*MangaRestorationTest' --tests '*MangaExtensionTest' --tests '*AccountRouteTest' --tests '*AccountSyncStoreTest' --tests '*LocalProfileStoreTest' --tests '*MangaProfileAndSyncIsolationTest' --tests '*YtieEngineAndStorageTest' --tests '*MangaCatalogueTest' --tests '*MangaExploreModelTest' --tests '*AdaptiveSourceSelectionTest' --tests '*MangaReaderStageM3Test' --tests '*MangaPersonalStageM4Test' --tests '*MediaSelectorTest' --tests '*UnifiedReadingIntegrationTest' --tests '*TasteRankIntegrationAndBenchmarkTest' --tests '*RecommendationCatalogScaleTest' --tests '*Home*Test' --tests '*TasteFusion*Test' --tests '*BehaviourSense*Test' --tests '*ContentSense*Test' --tests '*RecommendationIntegrityRegressionTest' --tests '*BottomNavVisibilityTest' --rerun :app:compileDebugAndroidTestKotlin :app:assembleDebug
```

Verify the APK using build-tools 35.0.1 aapt dump badging, apksigner verify --verbose --print-certs, zipalign -c -P 16 -v 4, unzip -t and sha256sum. Compare the uncompressed lib/arm64-v8a entries against signed 8443. Check the source prefix in DEX and inspect ELF dependencies and LOAD segments with NDK llvm-readelf.

## Physical gates

Only a stopped Medium_Phone_API_37.0 emulator was listed. No installation or recovery attempted. Use the [V2 instrumentation procedure](STAGE_V2_HANDOFF.md) and [V3 upgrade matrix](STAGE_V3_HANDOFF.md) on authorized disposable ARM64 fixtures. Add signed 8443 to V4 upgrade and process restart. Test 4 and 16 KiB pages, both historical layouts, integrity, foreign keys and restored identities. Repeat on minified builds. Capture actual VelocityParityTest JNI execution and forced fallback. No ordinary refresh demonstrates JNI.

Use the [acceptance matrix](VELOCITY_ACCEPTANCE_CONTRACT.md). Trace startup, responsiveness, writer contention, refresh and cancellation. Verify Home, Explore, both libraries, search, scroll, filters, You, settings, playback, reading, consent, transfer, corrections, export and deletion during pending work and owner activation. Capture real [floating capsule](../../CINEMATIC_DUALITY_MOTION_SPEC.md) screenshots and interruption frames at normal and 200% fonts on phone and rail. Verify TalkBack, RTL, rotation, contrast and reduced motion. Stop for stale evidence, lost rows, ANR, crash or ownership mismatch.

## Rollback and V5 preparation

The selector commit is independent. No schema rollback. For a checkpoint fault disable same-instant reuse and retain read failure, owner and transaction safeguards. Revert normalization and session grouping separately and rerun byte comparison. Keep learning off.

Future work requires authorization. Profile SQL range plans and grouped statistics before native work. Measure per-title event and episode query counts, batch indexed reads and retain stable first-match ordering in Kotlin. Separate catalogue lookup and canonical identity costs from V3 ranking. Preserve source and edition boundaries. Only consider Rust for residual coarse CPU-bound interval or matching batches after full conversion cost clears the existing gate. Do not port database writes or duplicate V3 MMR and V4 reading grouping.

## Catalogue instability

For the isolated control, run the following after packaging has finished. To repeat the mixed app selection without packaging, remove the compileDebugAndroidTestKotlin and assembleDebug tasks from the combined invocation. Keep both timing outcomes and original thresholds.

```sh
VELOCITY_BENCH=1 ./gradlew --offline --no-parallel --max-workers=1 -PvelocityNative=true -PvelocityHost=true :app:testDebugUnitTest --tests '*RecommendationCatalogScaleTest.LATENCY*' --rerun
```
