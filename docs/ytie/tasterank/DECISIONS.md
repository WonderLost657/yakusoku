# TasteRank (Phase 1E) — Engineering Decisions

1. **Gradle Test Task (`testDebugUnitTest`, not `test`)**:
   - `:domain` and `:app` are Android Gradle modules; `--tests` only works on `:domain:testDebugUnitTest` and `:app:testDebugUnitTest`.

2. **Do Not Modify or Replace `LocalAnimeRecommendationEngine` Semantics**:
   - Keep `LocalAnimeRecommendationEngine` intact as both the fallback engine and the reproducible baseline comparator. Existing `LocalAnimeRecommendationEngineTest` must keep passing unchanged.

3. **Do Not Double-Apply BehaviourSense Uncertainty Penalties**:
   - `TasteFusionProfile` (`FeaturePreference.confidence`) already incorporates BehaviourSense `completeness`, `confoundingFactors`, and `contentAnnotationConfidence`.
   - TasteRank must combine `fp.confidence` with **candidate-side** metadata confidence (`obs.confidence`) rather than multiplying BehaviourSense penalties a second time.

4. **Hierarchical Deduplication & Sparse-vs-Rich Metadata Fairness**:
   - Never use unnormalized additive sums over candidate tags (causes 40-tag anime to dominate 3-genre anime).
   - Attenuate parent taxonomy features when child features are present on the same candidate, apply `1 / sqrt(clusterSize)` over `relatedIds` clusters, and normalize candidate weights + apply Bayesian prior shrinkage (`K_prior = 0.60`) in denominator.

5. **Unknown != Negative**:
   - Features missing from `TasteFusionProfile` or marked `PreferenceStatus.UNKNOWN` contribute `0.0` affinity (never negative) and reduce coverage/confidence rather than penalizing the candidate.
   - Missing language availability is `UNKNOWN`, never `CONFIRMED_INCOMPATIBLE`; soft preferences (`PREFER_SUB`/`PREFER_DUB`) must never eliminate `UNKNOWN` candidates. Never resolve streams for recommendation candidates.

6. **Conditional Preferences Are Residual & Bounded**:
   - `TasteFusion` computes `interactionLift = affinity - 0.5 * (affA + affB)`. TasteRank must ONLY add the **residual** interaction bonus after constituent features are scored, shrunk by `n_eff / (n_eff + 4.0)`, capped for `n_anime == 2` (`<= 0.35` confidence), and clamped to `[-0.22, +0.22]`. Never claim causal preference.

7. **Preserve Distinct Installments Across Candidate Deduplication**:
   - Deduplicate provider clones of the *exact same* entry (matching canonical AniList ID or `(normalizedTitle, format, seasonNumber)`), NEVER collapse Season 2, Movie, OVA, Remake, or Special onto Season 1.

8. **ML Ranking Guardrail (Zero Genuine Labels in Cold Repo)**:
   - Implement a compact, versioned 64-feature schema (`FEATURE_SCHEMA_VERSION = 1`), pure Kotlin array-based `LinearRankerModel` and `CompactMlpRankerModel`, artifact checksum/schema validation, and chronological offline trainer.
   - Because genuine user-confirmed labels are currently absent/sparse (`TasteFusionEvaluator` confirms 0 confirmed BehaviourSense labels), **never** activate random or synthetic-trained model weights in production. Keep `TASTERANK_STATISTICAL` as the active production engine.

9. **Cinematic Noir UI & Privacy Preservation**:
   - Keep `HomeScreenModel` / `DiscoveryScreenModel` emitting `HomeMediaItem` with concise spoiler-safe `explanation` strings. Do not redesign UI screens.
   - Respect `YtiePreferences.enabled()`, incognito mode, and coupled deletion (`YtieEventRepositoryImpl.clearAllBehaviouralData()` / `deleteDataForAnime()`).
