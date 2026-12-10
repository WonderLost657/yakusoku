# #0032 TasteFusion profile save persists merged library and legacy feedback as explicit preferences, obscuring sync provenance

- 2026-12-10T21:13:00Z `issue`: TasteFusion profile save persists merged library and legacy feedback as explicit preferences, obscuring sync provenance [data/src/main/java/tachiyomi/data/tastefusion/TasteFusionRepositoryImpl.kt:108]
- 2026-12-10T22:37:44Z `attempt`: Deferred: merged explicit preferences come from user gestures that sync as separate personalization records, and derived taste snapshots remain disabled, so Phase 4 does not expose obscured provenance. Revisit before enabling snapshot/model transport. [data/src/main/java/tachiyomi/data/tastefusion/TasteFusionPipeline.kt] (partial)
