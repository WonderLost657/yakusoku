# Stage E handoff

[Stage E report](STAGE_E_REPORT.md) records the build, automated results and native verification limits. [Playback capability inventory](STAGE_E_CAPABILITY_INVENTORY.md) maps the baseline to the delivered UI.

## Physical-device checks

Use the signed ARM64 debug build with an authorized local fixture and an authorized online source. Record Android version, device, build hash, orientation, font size and recording preferences.

1. **Overlay and transport.** Exercise paused and playing states on bright and dark video. Show and hide controls rapidly, hold the timeline longer than the timeout, and leave Settings open past the timeout. With controls hidden, verify single taps and gestures reach the video. Repeat with TalkBack and animations disabled.
2. **Timeline and persistence.** Compare elapsed and total time with the fixture. Drag the thumb while position updates, verify one completed seek, and inspect thumbnail, buffered region, chapters, and opening or ending skips when the media supports them. Leave and reopen the episode and verify the saved position.
3. **Episodes and settings.** Open the current episode row and check order, watched mark and partial elapsed time. Switch episodes and verify previous/next boundaries and configured autoplay. Open audio, subtitles, speed and quality. Change a track and speed, add a local external track, and verify selected options and the actual video height.
4. **Stream selection.** Check Dub, Sub, Other and Unclassified ordering, descending known resolutions, and unknown fields. Change highlights without pressing Play, cancel resolution, retry a failure, and ensure none of these creates a remembered success. Verify a successful load can be remembered when enabled. Remove or duplicate that matching variant and confirm the selector opens. In Anime Details, verify the confirmed source updates only through the existing source-selection flow.
5. **Lock, insets and PiP.** Lock, hide and restore the overlay, check gestures are suppressed, and unlock. Rotate during playback in supported modes and check playback continuity with cutouts and large text. Enter and leave PiP. Background the activity without PiP and confirm that it pauses and persists position.
6. **Loading and recovery.** Use a throttled authorized fixture source and a failing source to exercise buffering and failure separately. Check Retry, Quality and servers, and Close without exposing a private URL. Capture visible/hidden and paused player, Episodes, Stream Selector, tracks, speed, playback settings, buffering, recovery and lock in representative portrait, landscape and large-font configurations.
7. **Playback observations.** With recording enabled, compare episode transitions, watched intervals, pause, buffering, seek, track, speed and quality observations to actual input. Repeat key actions with recording disabled. Confirm a technical failure does not create content-dislike evidence.

Stage F is outside this handoff.
