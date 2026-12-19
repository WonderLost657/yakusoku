# V7 measurement boundaries

## Android

The retained 8466 and candidate 8482 ARM64 APKs each occupy 100,854,722 bytes. Native size delta is zero. No Android benchmark ran. Only a stopped API 37 emulator was listed and the device agent failed before launch. No physical hardware, emulator, debug runtime or release-like results. Device model, OS build, ABI in use, refresh, ART mode, power, thermal, network, cache, fixture and device samples are therefore unavailable.

No measurements for cold, warm or hot startup, TTID, TTFD, usable Home, ANRs, main blocking, CPU, frame time, deadline misses, jank, recomposition, navigation, PSS, Java/native heap, graphics, peaks, allocation, GC, native startup or worker contention on Android. No target percentage can be scored. Keep [device protocol](STAGE_V7_HANDOFF.md) as the baseline definition.

## Host comparison

[WidgetComparison.kt](WidgetComparison.kt) replays ID equality on synthetic Long IDs outside the Android build. Each replay covers initial data, reversal, duplicate, removal, restoration and empty list. Both must yield the same notification mask (57). No database, authentication changes, network, flow dispatch, bitmap or widget rendering is included. The production authenticator flag remains part of the combined key. Host time is sensitive to contention.

Linux x86_64, OpenJDK 17.0.21, Kotlin 2.4.0. Three fresh JVMs during the debug build. Each size warms 1200 alternating replays then runs 50 batches per implementation, 20 replays per batch, in ABBA order. Times are per replay in microseconds, median and nearest-rank P95 across batch means for each JVM. Allocation is median thread bytes per replay. Tail latency varies widely. This is a predicate comparison only.

|Rows|Predicate|Medians|P95s|Bytes|
|---:|---|---|---|---:|
|20|Rebuild both sets|50.42, 84.01, 38.35|1790.09, 2108.95, 103.06|16584|
|20|Project once|17.45, 35.60, 19.00|274.22, 628.30, 65.14|7368|
|500|Rebuild both sets|440.73, 486.67, 570.93|1517.53, 1689.99, 4490.51|382640|
|500|Project once|218.34, 251.72, 238.50|1003.45, 823.38, 2172.64|181824|

Compile using kotlinc 2.4.0 and JDK 17. The original run invoked K2JVMCompiler from Gradle's cached compiler classpath. Each output row is size, projection flag, nanoseconds, bytes. Do not treat temporary allocations as retained heap or process savings.

```sh
kotlinc docs/project-velocity/WidgetComparison.kt -include-runtime -d /tmp/widgets.jar
for i in 1 2 3; do java -jar /tmp/widgets.jar > "/tmp/widgets-$i.txt"; done
```

## Regression reproduction

Use the [V4 commands](STAGE_V4_HANDOFF.md#reproduce) with the [V5 selections](STAGE_V5_HANDOFF.md). Run the domain export, Python unittest and unified replay, Rust release tests and strict upgrade check. For V7 app tests use the following union once. The local Gradle init script selects only the test worker JDK. Adjust its path for the host. No thresholds change.

```sh
cat > /tmp/v7jdk.gradle <<'GRADLE'
allprojects {
    tasks.withType(Test).configureEach {
        executable = '/usr/lib/jvm/java-17-openjdk-amd64/bin/java'
    }
}
GRADLE
VELOCITY_BENCH=1 ./gradlew -I /tmp/v7jdk.gradle --offline --max-workers=2 --no-parallel --continue -PvelocityNative=true -PvelocityHost=true :app:testDebugUnitTest \
  --tests '*Velocity*Test' \
  --tests '*MangaRestorationTest' \
  --tests '*MangaExtensionTest' \
  --tests '*AccountRouteTest' \
  --tests '*AccountSyncStoreTest' \
  --tests '*LocalProfileStoreTest' \
  --tests '*MangaProfileAndSyncIsolationTest' \
  --tests '*YtieEngineAndStorageTest' \
  --tests '*MangaCatalogueTest' \
  --tests '*MangaExploreModelTest' \
  --tests '*AdaptiveSourceSelectionTest' \
  --tests '*MangaReaderStageM3Test' \
  --tests '*MangaPersonalStageM4Test' \
  --tests '*MediaSelectorTest' \
  --tests '*UnifiedReadingIntegrationTest' \
  --tests '*TasteRankIntegrationAndBenchmarkTest' \
  --tests '*RecommendationCatalogScaleTest' \
  --tests '*Home*Test' \
  --tests '*TasteFusion*Test' \
  --tests '*BehaviourSense*Test' \
  --tests '*ContentSense*Test' \
  --tests '*RecommendationIntegrityRegressionTest' \
  --tests '*BottomNavVisibilityTest' \
  --tests '*Viewing*Test' \
  --tests '*Statistics*Test' \
  --tests '*History*Test' \
  --tests '*Identity*Test' \
  --tests '*YtieSessionSyncProjectionTest' \
  --tests '*YtiePerformanceBenchmarkTest' \
  --tests '*Player*Test' \
  --tests '*Reader*Test' \
  --tests '*AuthManagerTest' \
  --tests '*ProfileImageCacheTest' \
  --tests '*ColdComposeStartupTest' \
  --tests '*SettingsNavigationTest' \
  --tests '*CinematicMotionInteractionTest' \
  --tests '*AdaptiveNavigationAndLayoutTest' \
  --tests '*MetadataCacheInterceptorVerificationTest' --rerun :macrobenchmark:compileBenchmarkKotlin
```

## Independent repeat

After Gradle exited, repeated three fresh JVMs with the same parameters. Thread allocation medians matched the first runs exactly. P95s fell substantially in both variants. Do not pool results across contention states.

|Rows|Predicate|Medians (µs)|P95s (µs)|
|---:|---|---|---|
|20|Rebuild both sets|36.61, 30.90, 19.15|138.62, 54.10, 44.69|
|20|Project once|18.70, 14.62, 8.56|31.71, 21.30, 20.06|
|500|Rebuild both sets|165.26, 170.23, 167.96|206.34, 199.07, 201.93|
|500|Project once|83.59, 84.25, 85.27|116.92, 104.51, 108.52|
