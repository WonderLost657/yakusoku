# #0025 An upload acknowledged before its download echo can overwrite a newer local checkpoint unless the echo is skipped

- 2026-12-10T20:59:20Z `issue`: An upload acknowledged before its download echo can overwrite a newer local checkpoint unless the echo is skipped [app/src/main/java/eu/kanade/tachiyomi/data/accountsync/AccountSyncStore.kt]
- 2026-12-10T22:37:35Z `fix`: Echo now stored at the acknowledged revision instead of its payload revision; acknowledgedEchoDoesNotOverwriteNewerLocalEdit reproduces and passes. [app/src/main/java/eu/kanade/tachiyomi/data/accountsync/AccountSyncStore.kt]
