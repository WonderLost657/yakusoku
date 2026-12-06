# #0008 Shared UI compile failed on missing MaterialTheme and dp imports in Schedule, AudioTracksSheet and SubtitleTracksSheet.

- 2026-12-05T02:01:53Z `issue`: Shared UI compile failed on missing MaterialTheme and dp imports in Schedule, AudioTracksSheet and SubtitleTracksSheet. [app/src/main/java/eu/kanade/presentation/schedule/ScheduleComponents.kt:146]
- 2026-12-05T02:02:17Z `attempt`: Restored MaterialTheme import in Schedule and dp imports in the audio and subtitle sheets. Rebuilding and rerunning targeted regressions. (partial)
- 2026-12-05T02:17:28Z `attempt`: The import patch matched the audio and subtitle imports, but Schedule uses a different import form. Build still reports missing MaterialTheme in Schedule. (failed)
- 2026-12-05T02:18:13Z `attempt`: Inserted the missing MaterialTheme import after Schedule's ExperimentalMaterial3Api import and verified that the exact import exists. Build running from the committed fix. (partial)
- 2026-12-05T02:38:39Z `fix`: The Schedule MaterialTheme and audio/subtitle dp imports are in committed source. Kotlin and Java compiled, and the build reached dexBuilderDebug.
