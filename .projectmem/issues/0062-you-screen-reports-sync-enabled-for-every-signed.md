# #0062 You screen reports Sync enabled for every signed-in account without consulting sync preference or state

- 2026-12-13T05:27:44Z `issue`: You screen reports Sync enabled for every signed-in account without consulting sync preference or state [app/src/main/java/eu/kanade/presentation/more/MoreScreen.kt:97]
- 2026-12-13T05:29:01Z `attempt`: Changed authenticated hub subtitle to Signed in without assuming sync state. (partial)
- 2026-12-13T10:18:03Z `fix`: Verified MoreScreen displays Signed in without assuming sync state across Stage F build and tests.
