# #0004 Player title always displays SUB, including English dub and unclassified streams.

- 2026-12-04T23:43:37Z `issue`: Player title always displays SUB, including English dub and unclassified streams. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/TopLeftPlayerControls.kt]
- 2026-12-04T23:44:26Z `attempt`: Use only current episode and quality in the player header. Removed unconditional SUB marker. Compile pending. (partial)
- 2026-12-05T02:57:28Z `fix`: Player title renders the actual episode and available quality label. The hardcoded SUB label is gone, and player and stream selector regressions passed.
