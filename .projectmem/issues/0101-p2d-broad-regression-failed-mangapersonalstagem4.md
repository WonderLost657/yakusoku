# #0101 P2D broad regression failed MangaPersonalStageM4Test.libraryPreservesCustomCategoriesFilteringSortingDisplayModesAndBulkActions

- 2026-12-17T13:27:50Z `issue`: P2D broad regression failed MangaPersonalStageM4Test.libraryPreservesCustomCategoriesFilteringSortingDisplayModesAndBulkActions
- 2026-12-17T13:29:13Z `attempt`: Two-thread probe of LibraryPreferences.filterUnread on fresh InMemoryPreferenceStore diverged in 1/2000 trials, preinitialized 0/2000. Plausible cause of M4 line 401. (partial)
- 2026-12-17T13:31:12Z `attempt`: Unchanged 23-suite run passed 179/179 including M4. Rerunning after initializing the fixture preference before concurrent observers. (partial)
- 2026-12-17T13:33:57Z `attempt`: Preinitializing only filterUnread was insufficient. 178/179, filter active but category still had 1 row at line 404. (failed)
- 2026-12-17T13:36:16Z `attempt`: Used AndroidPreferenceStore with isolated Robolectric preferences for the M4 library fixture. Original bulk actions and unread assertions passed. (worked)
- 2026-12-17T13:37:13Z `fix`: Removed concurrent first-read map hazard in M4 fixture using isolated AndroidPreferenceStore. 179/179 passed. Monitor intermittent filter assertion on later broad runs.
