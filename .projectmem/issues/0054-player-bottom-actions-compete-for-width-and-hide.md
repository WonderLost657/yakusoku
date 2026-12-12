# #0054 Player bottom actions compete for width and hide controls on compact screens with skip available

- 2026-12-12T00:06:57Z `issue`: Player bottom actions compete for width and hide controls on compact screens with skip available [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/PlayerControls.kt]
- 2026-12-12T00:23:22Z `fix`: One width-constrained playback strip and a separate contextual row replace the competing clusters. The 264 dp Compose test finds Skip, Episodes and Quality actions at 48 dp.
