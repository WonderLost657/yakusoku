# #0085 M1: HomeScreen maps retained manga routes to anime destinations. Verify profile isolation before exposing them.

- 2026-12-14T07:12:01Z `issue`: M1: HomeScreen maps retained manga routes to anime destinations. Verify profile isolation before exposing them.
- 2026-12-14T07:19:10Z `attempt`: Initial compile overlapped storage and shortcut edits. App saw stale domain/core symbols. Rerunning with all modules. (failed)
- 2026-12-14T07:24:46Z `attempt`: App compiled, test compilation saw four missing preference methods added during build. Retrying frozen production tree 47d2f799e. (partial)
- 2026-12-14T07:28:46Z `attempt`: All five M1 tests passed. Five MangaDownloadRegressionTest cases failed. Checking shared setup and baseline. (partial)
- 2026-12-14T07:29:18Z `attempt`: Moved optional profile after sourcePreferences in MangaDownloader. Existing positional MockK calls previously inferred String and failed. No assertions changed. (partial)
- 2026-12-14T07:36:57Z `attempt`: Frozen tree 08efce443 passed 488 checks (159 app, 272 domain, 57 source API) and :app:assembleDebug. All six MangaDownloadRegressionTest cases passed. (worked)
- 2026-12-14T07:37:02Z `fix`: M1 restored isolated manga destinations and local reader wiring. MangaRestorationTest passed 5/5. Live extensions and native acceptance remain open.
