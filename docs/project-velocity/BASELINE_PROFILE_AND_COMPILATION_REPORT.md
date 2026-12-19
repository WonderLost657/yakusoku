# V7F compilation

AGP 8.9.1, Kotlin 2.4.0, ProfileInstaller and an existing 37,789-line baseline-prof.txt. The app benchmark variant inherits release shrinking, is profileable and non-debuggable, and uses debug signing. Keep the separate AndroidX test APK. Changed obsolete generator navigation to the current English fixture. Never generate rules from host tests. No separate startup rules generated.

Use [Android's profile guidance](https://developer.android.com/topic/performance/baselineprofiles/overview) and [DEX layout guidance](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization). Baseline rules guide ART compilation. A startup subset can inform optimized DEX layout. Generate that subset only from launch through first usable Home. Keep later navigation in the broader baseline. Compare primary DEX membership and class loads against cold Perfetto traces before enabling new layout rules.

Use [handoff](STAGE_V7_HANDOFF.md) for None, one-warmup Partial without baseline, Full and required Partial runs. Verify assets/dexopt/baseline.prof and .profm in the benchmark APK, then require installation success and inspect package dexopt state. A source file or packaged asset alone proves no speedup. No generation, install or ART comparison completed.

The 8482 debug DEX contains ProfileInstaller. No assets/dexopt profile is present in this debug split. Macrobenchmark code compiled separately. Neither HomeFrameBenchmark nor the AndroidX macro package was found in debug DEX.
