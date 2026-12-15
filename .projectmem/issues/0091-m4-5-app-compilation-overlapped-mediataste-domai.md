# #0091 M4.5 app compilation overlapped MediaTaste domain edits. ReadingStore unresolved TasteScope. Rebuild all modules together.

- 2026-12-14T23:55:48Z `issue`: M4.5 app compilation overlapped MediaTaste domain edits. ReadingStore unresolved TasteScope. Rebuild all modules together.
- 2026-12-14T23:55:57Z `attempt`: First app compile used domain artifact from before M4.5D. Recompile after adding ranking. (failed)
- 2026-12-15T00:01:47Z `attempt`: Recompiled domain, data and app through M4.5E together. Gradle succeeded in 5m17s. (worked)
- 2026-12-15T00:01:55Z `fix`: App compile passed after domain rebuild including MediaTaste.
