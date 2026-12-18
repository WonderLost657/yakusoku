# TasteRank (Phase 1E) — Authoritative Implementation Specification

## 1. Module Boundaries & Data Flow

1. **Pure Domain (`domain`: `tachiyomi.domain.tasterank.*`)** — Android-free, deterministic, unit-testable:
   - `model/TasteRankModels.kt`: contexts, engine modes, language modes/policies, normalized candidate representations, score breakdowns, explanations, requests/results.
   - `service/CandidateContentNormalizer.kt`: `HomeMediaItem` + `HierarchicalAnimeContent?` + `SemanticFeatureExtractor` fallback -> `CandidateContentRepresentation`.
   - `service/HierarchicalTaxonomyDeduplicator.kt`: parent-child overlap damping, synonym collapsing, `relatedIds` cluster saturation, effective mass normalization.
   - `service/MultiChannelCandidateRetriever.kt`: bounded multi-channel candidate assembly preserving distinct seasons/OVAs/movies/remakes/specials.
   - `service/ConditionalPreferenceRefiner.kt`: residual lift above constituent baselines, sparse shrinkage, correlation damping.
   - `service/TasteRankStatisticalScorer.kt`: hard eligibility gates, confidence-aware component scoring, language intelligence, negative/explicit handling.
   - `service/TasteRankReranker.kt`: deterministic Maximal Marginal Relevance (MMR) + franchise/novelty/status constraints.
   - `service/TasteRankExplainer.kt`: structured breakdown + concise spoiler-safe explanations.
   - `service/TasteRankEngine.kt`: end-to-end orchestrator + optional validated ML residual blend.
   - `service/TasteRankEvaluator.kt`: baseline comparisons (Popularity, Legacy `LocalAnimeRecommendationEngine`, Basic Content, ContentSense, TasteFusion, Full TasteRank, Optional ML) + ablations.
   - `ml/TasteRankMlContracts.kt`: versioned 64-feature schema (`FEATURE_SCHEMA_VERSION = 1`), `TasteRankLearnedRanker`, `LinearRankerModel`, `CompactMlpRankerModel`, `SerializedModelArtifact`, `ModelArtifactValidator`, `TasteRankOfflineTrainer`.

2. **App / Production Integration (`app`: `eu.kanade.tachiyomi.data.tasterank.*` & UI ScreenModels)**:
   - `TasteRankRecommendationCache`: in-memory cache keyed by `(context, profileRevision, catalogFingerprint, explicitPrefHash, dismissedHash, engineMode, languageMode, limit)` with instant invalidation on profile, catalog, preference, feedback, or deletion updates.
   - `TasteRankCoordinator`: gathers `TasteFusionProfile`, `ContentSenseRepository` profiles (batch map), `LibraryAnime`, `AnimeHistoryWithRelations`, `FeedbackRepository`, `RecommendationPreferences`, `PlayerPreferences`/`AudioPreferences`/`SubtitlePreferences`, runs `TasteRankEngine` on `Dispatchers.Default`, supports `TasteRankEngineMode` (`ORIGINAL_LEGACY`, `TASTERANK_STATISTICAL`, `SHADOW_EVALUATION`, `TASTERANK_LEARNED`), and falls back to `LocalAnimeRecommendationEngine` on error or `ORIGINAL_LEGACY`.
   - `HomeScreenModel` & `DiscoveryScreenModel`: consume `TasteRankCoordinator` for Home ("Picked for your taste") and Explore (`DiscoveryCategory.RECOMMENDED`), preserving `HomeMediaItem` and Cinematic Noir UI.
   - `YtieEvent` / `YtieBehaviouralEngine`: optional attribution fields (`algorithmVersion`, `profileRevision`, `recommendationContext`, `candidateId`) on `YtieEventPayload.Recommendation`.

## 2. Multi-Channel Candidate Generation

Channels with bounded per-channel caps (total merged pool capped via `maxPoolSize`, default `600`, deduplicated by canonical key first, then normalized `(title, format, seasonNumber)` so Season 2, Movie, OVA, Remake are NEVER collapsed onto Season 1):
1. `LONG_TERM_TASTE`: candidates matching top positive long-term TasteFusion features.
2. `RECENT_INTEREST`: candidates matching emerging/recent TasteFusion features.
3. `EXPLICIT_SEED`: candidates matching explicit preferred features/genres/studios.
4. `FAVORITE_AND_REWATCH_SIMILAR`: cosine/feature similarity to favorites, high-rated (`>= 7.0`), and deliberately rewatched anime.
5. `CONDITIONAL_MATCH`: candidates containing valid refined conditional feature pairs.
6. `CHARACTER_AFFINITY`: candidates sharing preferred character traits/archetypes/IDs when available.
7. `FRANCHISE_RELATED`: sequels/prequels/side stories linked via `AnimeContentProfile.franchiseRelations` or `seriesGroup`.
8. `SEASONAL_FRESH`: current/recent year & airing candidates.
9. `PREVIOUSLY_CONSIDERED_OR_PLANNED`: library Plan-to-Watch (`seenCount == 0`) or details-visited/dismissed-never-watched? (explicitly excluded if dismissed/not-interested; considered = high dwell without negative feedback).
10. `EXPLORATION_NOVEL`: high-confidence unfamiliar features / high-quality community prior.
11. `CATALOG_AND_FALLBACK`: cached `CandidateCatalogRepository` + curated feeds.

## 3. Candidate Representation & Missingness

- Preserves `ContentFeatureObservation` provenance, `relevance in [0,1]`, `confidence in [0,1]`, `presenceState`, `isSpoilerSensitive`.
- When `HierarchicalAnimeContent` is absent, `CandidateContentNormalizer` invokes `SemanticFeatureExtractor` on `genres` (confidence `0.90`) and `description` (confidence `0.55-0.75`), never inventing traits, tags, characters, or scenes.
- **Invariant**: missing feature/dimension/language metadata = `UNKNOWN`, never `NEGATIVE` or `ABSENT`.
- `metadataCoverage = knownDimensions / totalCoreDimensions` is tracked separately from `affinity` so sparse candidates shrink gently toward neutral without letting 40-tag anime dominate via raw additive sums.

## 4. Hierarchical Deduplication & Correlation Control

For a candidate's feature set `F`:
1. Collapse duplicate synonyms to canonical `ContentTaxonomyRegistry` IDs (keep max `relevance * confidence`).
2. **Parent-child attenuation**: if child `c` and ancestor `p` are both present, attenuate `p`'s effective candidate weight by `0.35` (preventing `theme.kingdom_building` + `theme.political_intrigue` double-counting).
3. **Correlated cluster saturation**: group features connected by `relatedIds` on the candidate; each feature in cluster of size `k` scales by `1 / sqrt(k)` (so 5 correlated mind-game tags act like `~2.24` instead of `5.0`).
4. **Vector mass normalization**: normalize effective candidate feature weights so sum of weights is capped/normalized (`L1` / `L2` bounded), preventing tag-dense shows from automatically outscoring sparse ones.

## 5. Mathematical Statistical Scoring

Let candidate `c` have deduplicated feature weights `w_f in (0, 1]` and feature confidence `c_f`.

### Step A: Hard Eligibility Gate (evaluated before scoring & never overridden by ML)
Reject if:
- `canonicalKey in explicit.notInterestedAnimeKeys` or `isItemDismissed(c)` or `isDislikedAnime(c)`.
- Any feature `f` with `presenceState == PRESENT` and `w_f >= 0.25` is in `explicit.hardExcludedFeatureIds`.
- `isAdult && !allowAdultContent`.
- `context in {PERSONALIZED_DISCOVERY, SEASONAL}` and candidate is already completed (or in library when `excludeLibrary = true`).
- `context == PERSONALIZED_DISCOVERY`: candidate is `Season > 1` without prerequisite Season 1 in library/completed/history.
- `languagePolicy == REQUIRE_CONFIRMED_MATCH` and `languageStatus != CONFIRMED_COMPATIBLE`, OR `languageStatus == CONFIRMED_INCOMPATIBLE` under strict modes.

### Step B: Confidence-Aware Feature Matching (Affinity vs Confidence Separation)
For each feature `f` known in `TasteFusionProfile` (`fp != null && fp.status != UNKNOWN`):
- Effective weight: `u_f = w_f * c_f * (0.30 + 0.70 * fp.confidence)`.
- Note: `TasteFusionProfile` already folds BehaviourSense completeness/confounders/content confidence into `fp.confidence`; TasteRank does NOT re-apply those penalties to `fp.confidence` (only incorporates candidate-side `c_f`).
- **Long-term score**: `S_long = sum(u_f * fp.longTermAffinity) / (sum(u_f) + K_prior)` with `K_prior = 0.60` (shrinks sparse feature overlap toward `0`).
- **Recent score**: uses `fp.recentAffinity` when `fp.recentConfidence >= 0.20`, else `fp.longTermAffinity`; `S_recent = sum(u_f * rec_f) / (sum(u_f) + K_prior)`.
- **Explicit feature effect**:
  - `PREFERRED`: `+0.35 * w_f * c_f` (clamped).
  - `DISLIKED`: `-0.45 * w_f * c_f` (clamped).
- **Dimension sub-scores** (for explainability & context weighting):
  - `S_narrative`: normalized weighted affinity over `NARRATIVE_THEME`, `GENRE`, `SETTING`.
  - `S_storytelling`: normalized weighted affinity over `STORYTELLING`, `TONE_MOOD`, `FORMAT_STRUCTURE`, `SCENE_CHARACTERISTIC`.
  - `S_character`: mean of `charPref.affinity * charPref.confidence` across matched `characterIds` + archetype matches, shrunk by `1 / (matched + 1.5)`.
- **Negative soft penalty**: computed over `negativePreferences` (`WEAK_NEGATIVE`, `STRONG_NEGATIVE`, inferred dislikes):
  `P_neg = (sum_{neg} w_f * c_f * |fp.affinity| * fp.confidence) / (sum_{all} w_f * c_f + 0.5)`.
  Technical playback errors and unwatched/inactive anime are excluded upstream in BehaviourSense/TasteFusion and never enter `negativePreferences`.

### Step C: Conditional Preference Refinement
For refined conditional pairs `(a, b)` present on candidate (`w_a >= 0.30 && w_b >= 0.30`):
- **Residual lift only**: `rawLift = cp.affinity - 0.5 * (aff_a + aff_b)` (or `cp.interactionLift`), discounted by `sameDimensionOrRelatedFactor` (`0.5` if related, `1.0` otherwise).
- **Sparse shrinkage**: `shrink = n_eff / (n_eff + 4.0)` where `n_anime == 2` caps confidence `<= 0.35` (low-confidence hypothesis).
- **Bounded contribution**: `S_cond = clamp(sum(rawLift * min(w_a, w_b) * cp.confidence * shrink * 0.30), -0.22, +0.22)`.
- Never duplicates constituent affinities and never asserts causality.

### Step D: Language, Semantic, Quality & Combined Score
- **Language compatibility `S_lang in [-0.35, +0.15]`**:
  - `CONFIRMED_COMPATIBLE`: `+0.10` (when user has Sub/Dub preference).
  - `UNKNOWN`: `0.0` (never penalized under soft preferences; governed by explicit `UnknownLanguagePolicy` under strict modes).
  - `CONFIRMED_INCOMPATIBLE` (soft preference): `-0.25`.
- **Semantic similarity `S_sem in [0, 1]`**: cosine similarity between candidate's L2 sparse feature vector and user's positive-preference L2 vector.
- **Quality & freshness priors `S_prior in [0, 1]`**: `0.65 * communityScoreNorm + 0.35 * freshnessNorm` (bounded weight `<= 0.12` in personalized mode so popularity cannot override taste).
- **Combined Statistical Score `Score_stat in [0, 1]`**:
  Map signed affinity `A_net` (`longTerm` + `recent` blend by context: `0.30` default, `0.65` for `RECENT_INTERESTS`, `0.15` for `REWATCH_SUGGESTIONS`) + `0.22 * S_narrative + 0.14 * S_storytelling + 0.12 * S_character + S_cond + S_explicit - 0.30 * P_neg` via `baseRelevance = 0.5 + 0.5 * tanh(1.35 * A_net)`, then combine:
  `Score_stat = clamp(0.68 * baseRelevance + 0.14 * S_sem + 0.08 * S_lang_norm + 0.10 * S_prior + contextBonus, 0.0, 1.0)`.
  - Cold start (`profile.isColdStart && explicit empty`): falls back gracefully to `0.55 * S_prior + 0.25 * S_sem + 0.20 * S_lang_norm` (or explicit-seed boost if user picked genres/favorites).

## 6. Re-Ranking (MMR + Constraints)

Greedy deterministic selection from top-scored eligible pool (`M <= 120`):
- `MMR(i) = lambda * (Score_i + noveltyTerm(i)) - (1 - lambda) * max_{j in S} sim(i, j)`
- Default `lambda = 0.78` (`relevance` dominates; diversity never promotes irrelevant items with `Score_i < minRelevanceFloor` when relevant items exist).
- `sim(i, j) = 0.65 * cosine(vec_i, vec_j) + 0.35 * sameFranchise(i, j)`.
- Enforces `maxPerFranchise` (with deterministic tie-break by `canonicalKey`, `title`).
- `noveltyTerm(i)` rewards unfamiliar high-confidence matches up to `+0.06` only when `Score_i >= 0.45`.

## 7. Explainability & Attribution

- `TasteRankScoreBreakdown` records all component contributions, matched positive/negative/conditional features, explicit effects, confidence & metadata limitations, MMR adjustment, `profileRevision`, `algorithmVersion = "tasterank-stat-v1"`.
- `TasteRankExplainer` renders concise 1-sentence UI copy (`HomeMediaItem.explanation`) strictly from non-spoiler, verified evidence (e.g., `"Matches your interest in Political Intrigue & Strategic Conflict"` or `"Next season of a series you completed"`), flagging low metadata/confidence when relevant.

## 8. Optional ML Ranking Framework & Guardrails

- **Feature Schema `TasteRankFeatureSchemaV1`**: fixed `FEATURE_DIM = 64`, deterministic float array `[0..63]` covering:
  - `[0..15]`: statistical affinity, long-term, recent, narrative, storytelling, character, conditional residual, negative penalty, explicit positive/negative, semantic cosine, coverage, profile confidence, candidate confidence, freshness, community prior.
  - `[16..23]`: language compatibility flags & confidence, format/context one-hots.
  - `[24..39]`: top-8 taxonomy dimension affinity & match coverage pairs.
  - `[40..51]`: user profile maturity stats (active evidence log-count, distinct anime log-count, contradiction, cold-start flag, novelty, franchise familiarity).
  - `[52..63]`: explicit missingness indicators (`missingGenres`, `missingSynopsis`, `missingTags`, `missingCharacters`, `missingLanguage`, `missingCommunityScore`, `missingYear`, `lowCoverageFlag`, etc.).
- **Models**:
  - `LinearRankerModel` (65 params: 64 weights + bias, L2 regularized).
  - `CompactMlpRankerModel` (`64 -> 32 -> 1`, ReLU/tanh hidden, 2,113 FP32 params ~8.3 KiB, pure Kotlin array inference).
- **Activation Gate (Hard)**:
  - Requires `genuineLabels >= minEffectiveSamples` (`>= 120` for linear, `>= 500` for MLP), chronological train/val/test split without future leakage, positive holdout NDCG@10 & Pairwise Accuracy gain over statistical TasteRank, valid `SerializedModelArtifact` checksum & matching `FEATURE_SCHEMA_VERSION` + `schemaHash`.
  - Residual integration only: `Score_final = clamp(Score_stat + 0.15 * tanh(mlScore), 0.0, 1.0)`. Never overrides hard exclusions/safety/eligibility/language policies.
  - Current genuine user-confirmed label audit: 0 confirmed BehaviourSense labels in cold repo; `FeedbackRepository` / `AnimeTrack` provide runtime labels only if populated by the user. Therefore production learned ranking remains **disabled** by default until genuine evaluation passes.

## 9. Production Rollback & Privacy Invariants

- `RecommendationPreferences.tasteRankEngineMode()` supports `TASTERANK_STATISTICAL` (default once verified), `ORIGINAL_LEGACY` (instant rollback), `SHADOW_EVALUATION` (serves legacy or statistical while logging comparison metrics locally), `TASTERANK_LEARNED` (only active if validated model passes gate; otherwise safely falls back to `TASTERANK_STATISTICAL`).
- All YTIE intelligence stays local-first; `YtieEventRepositoryImpl.clearAllBehaviouralData()` and `deleteDataForAnime()` invalidate `TasteRankRecommendationCache` and purge dependent state.

## Project Velocity V3

The [Python workspace](../../project-velocity/PYTHON_YTIE_ARCHITECTURE.md) is the development reference. [Kotlin preparation and incremental MMR](../../project-velocity/CATALOGUE_OPTIMIZATION_REPORT.md) remain local. Keep [model validation](../../project-velocity/YTIE_MODEL_DEVELOPMENT_CONTRACT.md) independent of synthetic experiments.
