# Offline unified reference

[Python workspace](PYTHON_YTIE_ARCHITECTURE.md) conventions still apply. From the repository root, generate synthetic inputs and run the independent checks with assertions enabled.

```sh
YTIE_UNIFIED=/tmp/optimized.jsonl ./gradlew --offline --max-workers=1 --no-parallel :domain:testDebugUnitTest --tests '*UnifiedFixturesTest' --rerun
uv run --project ytie --offline --frozen python ytie/unified.py /tmp/optimized.jsonl
```

* [Structured extraction](../../ytie/content.py) uses the exchange taxonomy, normalized aliases, clamped ranks, best confidence then relevance, 0.45 spread threshold and 0.7 contradiction attenuation. Genres use 0.78/0.92. Missing or unknown labels yield nothing. Preserve source and reference.
* [Behaviour](../../ytie/behaviour.py) reconstructs engaged reading support and source observation IDs. Two distinct sessions are required. At most four contribute. Magnitude 0.55 and confidence 0.4 are independent of page speed. Viewing computes technical severity and withholding for event and session inputs without timeline data. Source reliability, scene alignment, reader activity detection and event collection stay in Kotlin.
* [Fusion](../../ytie/fusion.py) accepts independent content-feature units. Group within work, feature and direction. Add 0.35 times log1p of remaining mass to the strongest weight, capped at 1.6. Apply [continuous decay](TASTEFUSION_INCREMENTAL_ARCHITECTURE.md), shrink by 2.5 and derive confidence from effective count, diversity, quality and conflict. Filter pre-watermark samples and require two new works after rejection. Keep raw evidence references for provenance. Pair discovery uses the strongest five per direction, two-work minimum, different dimensions and 3.0 prior. Reconstruct title support, unknown taxonomy and profile statistics. [V3 projection](../../ytie/contracts.py) supplies shared choices and transferable priors.
* [Replay](../../ytie/unified.py) compares those fields with Kotlin, including the final projection. The two-feature fixture uses independent nonlegacy leaves without hierarchy propagation, scenes, characters or direct combination events. The Python reference does not reconstruct arbitrary database exports, explanatory prose, playback profiles, snapshots, historical corrections or every possible evidence type. Kotlin remains authoritative for those operations. No Python incremental state, executable model or user history.

No change to model development, statistical ranking, Android runtime, telemetry or collection.
