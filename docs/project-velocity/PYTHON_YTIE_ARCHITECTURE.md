# YTIE research workspace

[ytie](../../ytie) is a standalone CPython 3.14.4 project. Run from the repository root with Git history, the [V2 toolchain](NATIVE_BUILD_AND_TOOLCHAIN.md) and uv.

```sh
uv sync --project ytie --frozen --offline
YTIE_FIXTURES="$PWD/ytie/fixtures.jsonl" ./gradlew --offline --max-workers=1 :domain:testDebugUnitTest --tests '*TasteRankDomainTest' --rerun
(cd ytie && uv run --frozen --offline python -m unittest -v)
uv run --project ytie --frozen --offline python ytie/compare.py
(cd ytie && uv run --frozen --offline python benchmark.py)
```

The opt-in [JVM exporter](../../domain/src/test/java/tachiyomi/domain/tasterank/ReferenceFixtures.kt) emits only constructed cases. Regenerate after contract changes. The ignored file needs no network, production DB, credentials or server. Do not substitute user exports. No Gradle production source set imports this workspace. No embedded interpreter, startup work or model retrieval.

- [Contracts](YTIE_SHARED_CONTRACTS.md) isolate prepared observations, profile projection and taxonomy from retrieval, scoring and evaluation. ContentSense owns unstructured extraction. BehaviourSense owns observations and consent. TasteFusion owns independent direct profiles. Future V4 can exercise each boundary without Android or a new wire format.
- [Reference](TASTERANK_PYTHON_REFERENCE.md), [training](YTIE_MODEL_DEVELOPMENT_CONTRACT.md) and [host comparison](TASTERANK_CROSS_LANGUAGE_PARITY.md) use the standard library. Sparse ordered maps and explicit Float rounding make a dense NumPy representation unnecessary here. unittest, seeded invariant checks and perf_counter_ns cover this scale. Revisit Hypothesis for wider generators or pyperf for isolated Python tuning. Scikit-learn estimators would change the custom updates. PyTorch and ONNX add no demonstrated benefit for 65 or 2,113 parameters.
- Android keeps ownership, lifecycle, background execution, cache policy and eligibility in Kotlin. SQL retains indexed retrieval and persistence. Rust is an optional bounded numerical experiment. The account synchronization backend has no YTIE research role.

V4 remains unstarted. First reproduce V1's approximately 321 ms no-change fusion case. Prove revision correctness for same-count edits (#0103), corrections, transfer mode, retention, deletion and owner changes. Compare unchanged, incremental and forced reconstruction before accelerating unavoidable work.
