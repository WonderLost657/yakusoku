# V7 runtime evidence

Baseline fb8a4e74d, clean main. V6 changed backend only. Retained 018c547e2 ARM64 debug 8466 matched the [V5 report](STAGE_V5_REPORT.md) hash. Compare that binary with 8482 for debug only. For benchmark A/B use identical benchmark sources against each app revision.

| Path | Evidence and decision |
|---|---|
| Launch and DI | [Ordering](ANDROID_STARTUP_OPTIMIZATION_REPORT.md), [ANRs](STARTUP_ANR_INVESTIGATION.md). Host startup tests use a test Application. |
| Main and background | [Scheduling](MAIN_THREAD_AND_SCHEDULING_REPORT.md). Widget subscriptions and main executor were concrete targets. |
| Retention | [Memory](ANDROID_MEMORY_OPTIMIZATION_REPORT.md). Avoid speculative image and decoder changes. |
| Frame work | [Rendering](COMPOSE_RENDERING_OPTIMIZATION_REPORT.md). Trace actual frames before changing additional screens. |
| ART and DEX | [Profiles](BASELINE_PROFILE_AND_COMPILATION_REPORT.md), [metadata](R8_D8_COMPATIBILITY_REPORT.md). |
| Native | [ELF and ZIP](ANDROID_16K_COMPATIBILITY_REPORT.md), [JNI](ANDROID_JNI_ACCEPTANCE_REPORT.md). |

Reuse Macrobenchmark 1.3.3, startup and frame metrics, Perfetto output and UI Automator. Separate host predicate comparison covers local allocation cost. No additional Microbenchmark module. Use Android Studio allocation sampling, heap dumps, Layout Inspector recomposition counters and debug StrictMode disk/network logging in separate diagnostic runs. Instrumentation perturbs timings. Never log private data or ship probes. See [procedure](STAGE_V7_HANDOFF.md) and [comparison](V7_PERFORMANCE_COMPARISON.md).
