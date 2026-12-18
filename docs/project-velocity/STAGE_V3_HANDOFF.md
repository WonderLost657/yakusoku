# V3 handoff

Start at the [report](STAGE_V3_REPORT.md). Local commits only. Stop before V4.

## Reproduction

Use the [workspace commands](PYTHON_YTIE_ARCHITECTURE.md). Run the host comparison separately from other Gradle builds. Immediately run `python3 ytie/report.py` before another domain test overwrites the XML. Keep the XML under domain/build/test-results/testDebugUnitTest and app/build/test-results/testDebugUnitTest. Regenerate synthetic cases from code only. For broader coverage use these commands from the root with a warm offline cache.

```sh
python3 docs/design/cinematic-noir-evolution/check_upgrades.py
(cd native && cargo fmt --check && cargo clippy --offline --locked --all-targets -- -D warnings && cargo test --offline --release --locked --all-targets)
YTIE_FIXTURES="$PWD/ytie/fixtures.jsonl" VELOCITY_BENCH=1 ./gradlew --offline --no-parallel --max-workers=1 :domain:testDebugUnitTest --tests '*VelocityBenchmarkTest' --tests '*UnifiedReadingTest' --tests '*DomainTest' --tests '*RecommendationQualityEvaluatorTest' --rerun
./gradlew --offline --no-parallel --max-workers=1 :app:testDebugUnitTest --tests '*RecommendationCatalogScaleTest.LATENCY*' --rerun
```

The signed candidate used the following combined invocation at 563c71d70.

```sh
VELOCITY_BENCH=1 ./gradlew --offline --max-workers=2 --no-parallel --continue -PvelocityNative=true -PvelocityHost=true :app:testDebugUnitTest --tests '*Velocity*Test' --tests '*MangaRestorationTest' --tests '*MangaExtensionTest' --tests '*AccountRouteTest' --tests '*AccountSyncStoreTest' --tests '*LocalProfileStoreTest' --tests '*MangaProfileAndSyncIsolationTest' --tests '*YtieEngineAndStorageTest' --tests '*MangaCatalogueTest' --tests '*MangaExploreModelTest' --tests '*AdaptiveSourceSelectionTest' --tests '*MangaReaderStageM3Test' --tests '*MangaPersonalStageM4Test' --tests '*MediaSelectorTest' --tests '*UnifiedReadingIntegrationTest' --tests '*TasteRankIntegrationAndBenchmarkTest' --tests '*RecommendationCatalogScaleTest' --tests '*Home*Test' --rerun :app:compileDebugAndroidTestKotlin :app:assembleDebug
```

## Device acceptance

Inventory showed only a stopped API 37 emulator. No installation or repair attempted. On authorized disposable ARM64 fixtures use the [V2 instrumentation and upgrade procedure](STAGE_V2_HANDOFF.md), first 8419 to 8436 and then 8436 to this signed candidate, preserving both historical schema layouts. Verify certificate, synthetic row identities, backups, integrity and foreign keys, offline restart, recovery, 4/16 KiB hardware, API 26 Requery and 30+ Framework. Repeat on minified builds. Require explicit instrumentation evidence for VelocityParityTest. Ordinary Home usage cannot prove JNI execution.

Compare matched refreshes with frozen synthetic rows per [acceptance protocol](VELOCITY_ACCEPTANCE_CONTRACT.md). Include rich and partially changed metadata. Capture cold load, latency distributions, memory, battery, thermal and frame evidence. Test rapid navigation, Home, Explore, media switching, account settings, extension resolution, playback, reading, consent, incognito, transfer, correction, deletion during queued and in-flight writes, profile/account changes and process restart. Stop on stale results, ANR, crash, owner mismatch or data loss. No V3 JNI on-device claim is possible with this APK.

For rollback revert e8258c6ff to remove catalogue and MMR changes while retaining privacy fixes. No migration or cleanup is needed. The research workspace and host example can be omitted independently. Do not roll back privacy fences as a performance workaround.
