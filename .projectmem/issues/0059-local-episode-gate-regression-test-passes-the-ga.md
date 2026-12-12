# #0059 Local episode gate regression test passes the gate assertion but expects source text outside the composed lazy viewport

- 2026-12-12T00:30:07Z `issue`: Local episode gate regression test passes the gate assertion but expects source text outside the composed lazy viewport [app/src/test/java/eu/kanade/presentation/entries/anime/AnimeDetailsTabRegressionTest.kt:200]
- 2026-12-12T00:31:12Z `attempt`: Changed viewport-dependent source text check to a real local episode row in the existing tablet Details test. Focused rerun pending. (partial)
- 2026-12-12T05:01:59Z `fix`: Local Details regression now renders the fixture episode and passes with UiPreferences supplied.
