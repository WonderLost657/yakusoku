# #0042 Token contrast unit test calls Android Color methods unavailable in local JVM

- 2026-12-11T21:10:43Z `issue`: Token contrast unit test calls Android Color methods unavailable in local JVM [app/src/test/java/eu/kanade/presentation/theme/CinematicTokenContractTest.kt:53]
- 2026-12-11T21:10:46Z `attempt`: Replace Android Color channel helpers with direct ARGB bit extraction for JVM-safe contrast checks [app/src/test/java/eu/kanade/presentation/theme/CinematicTokenContractTest.kt] (partial)
- 2026-12-11T21:12:23Z `attempt`: Contrast checks now use JVM-safe ARGB bit extraction; focused app compile and token contract tests pass [app/src/test/java/eu/kanade/presentation/theme/CinematicTokenContractTest.kt] (worked)
- 2026-12-11T21:12:25Z `fix`: Token contrast test avoids nonmocked Android Color channel methods; JVM-safe test passes [app/src/test/java/eu/kanade/presentation/theme/CinematicTokenContractTest.kt]
