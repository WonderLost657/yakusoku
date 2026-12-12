# #0053 Episode drawer displays stored milliseconds as seconds in partial progress

- 2026-12-12T00:06:57Z `issue`: Episode drawer displays stored milliseconds as seconds in partial progress [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/dialogs/EpisodeListDialog.kt]
- 2026-12-12T00:23:22Z `fix`: Convert stored milliseconds to seconds in the drawer. Compose test displays 65,000 ms as the 65-second elapsed label.
