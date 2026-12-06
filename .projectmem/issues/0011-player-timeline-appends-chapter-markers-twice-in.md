# #0011 Player timeline appends chapter markers twice, including when no synthetic zero marker is needed.

- 2026-12-05T18:03:29Z `issue`: Player timeline appends chapter markers twice, including when no synthetic zero marker is needed. [app/src/main/java/eu/kanade/tachiyomi/ui/player/controls/components/SeekBar.kt]
- 2026-12-05T18:14:44Z `fix`: Timeline renders each in-range chapter once and prepends a zero marker only if needed. TimelineSegmentsTest passed for existing and synthetic zero markers and bounds.
