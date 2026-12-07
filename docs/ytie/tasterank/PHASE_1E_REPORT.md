# Phase 1E — TasteRank Final Report

## Delivered
- **Statistical TasteRank engine** wired into production Home and Explore recommendations.
- **Engine modes**: `TASTERANK_STATISTICAL` (active), `ORIGINAL_LEGACY` (instant rollback), `SHADOW_EVALUATION` (overlap telemetry), `TASTERANK_LEARNED` (gated, currently disabled).
- **Attribution**: recommendation events now carry `algorithmVersion`, `profileRevision`, `recommendationContext`, and optional `candidateId`.
- **UI preserved**: Cinematic Noir screens unchanged; `HomeMediaItem` contract retained; MPV playback untouched.
- **Signed ARM64 debug APK**: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`
  - SHA-256 `f6773b78e09a3a20fb7a4c11ca698c5ccdb3f5a86954a907547e84021ea96223`
  - Android Debug signing certificate (`CN=Android Debug`)

## How ranking works
1. **Normalization** — candidate metadata is normalized with confidence and provenance; unknown metadata is neutral, never negative.
2. **Hierarchical dedup** — parent features attenuated (0.35) when children exist; correlated clusters saturated by `1/sqrt(n)`; prior shrinkage `K_prior = 0.60`.
3. **Multi-channel retrieval** — bounded pools preserve distinct seasons, movies, OVAs, remakes and specials.
4. **Scoring** — confidence-aware affinity from `TasteFusionProfile`, plus candidate-side metadata confidence (BehaviourSense penalties are **not** double-applied).
5. **Conditional refinement** — residual-only interaction bonus, shrunk by `n_eff/(n_eff+4.0)`, capped at 0.35 confidence for n=2, clamped to `[-0.22,+0.22]`.
6. **Re-ranking** — deterministic MMR relevance/diversity, including language compatibility and explicit exclusions.
7. **Explanation** — short, spoiler-safe, evidence-backed strings.

## Learned ranker status
- Schema v1: 64 features; `LinearRankerModel` (65 params); `CompactMlpRankerModel` (64→32→1, 2113 params).
- Activation gates: ≥120 genuine labels (linear), ≥500 (MLP), plus chronological holdout improvement.
- **Current genuine BehaviourSense labels: 0** → learned ranking remains disabled; statistical engine is production.
- Invalid, unvalidated, or checksum-mismatched artifacts safely fall back to statistical ranking.

## Verification
- `:domain:testDebugUnitTest` — **243/243 pass** (incl. `TasteRankDomainTest` 19/19).
- `:app:testDebugUnitTest` — **162/162 pass** (incl. `TasteRankIntegrationAndBenchmarkTest` 2/2).
- `:app:assembleDebug` — **success**.

### Benchmarks (debug build, synthetic catalogues)
| Catalogue | Feature build | Rank e2e | ML inference (600) | Cold coord | Cached coord |
|----------:|--------------:|---------:|-------------------:|-----------:|-------------:|
| 1k | 291.54 ms | 63.26 ms | 10.59 ms | 493.30 ms | 7.73 ms |
| 5k | 628.67 ms | 96.76 ms | 6.10 ms | — | — |
| 10k | 869.02 ms | 60.36 ms | 5.82 ms | — | — |
| 25k | 1883.37 ms | 160.11 ms | 1.57 ms | — | — |

## Limitations (explicit)
- Benchmarks are **synthetic**; they do not establish real-world ranking superiority or scene-level accuracy.
- Observational interaction data supports correlation, **never causal** claims.
- Language availability is never assumed; unknown is treated as compatible-unknown, and recommendations do not resolve streams.
- Phase 1F should validate calibration and intelligence against genuine user feedback before enabling learned ranking.

## Commits
- `e83ef3bbf` — Stage A domain engine (statistical + ML contracts + evaluation).
- `98120218f` — coordinator, cache, preferences, attribution plumbing, DI.
- `317444d5d` — Home/Explore integration.
- `a84e2234e` — integration, rollback, invalidation and benchmark tests.
