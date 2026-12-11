# Stage E handoff — incomplete

Continue Stage E only. Do not start Stage F.

1. Complete the capability inventory against the real player lifecycle and option panels, including source switching, background playback, errors, successful-load memory and YTIE event paths.
2. Finish the player, selector and sheet visual and adaptive review against the approved concept and amendments. Verify controls do not overlap at compact landscape and large font sizes. Check watched progress and selection semantics with TalkBack.
3. Run focused tests on the final tree, including stream grouping and memory, retry/cancellation, seek, track and episode transitions, configuration, progress and instrumentation. Investigate failures without weakening assertions.
4. Install an x86_64 build on the API 37 emulator and use the local `build/extension-playback/media/fixture.mp4` where authorized. Capture the requested player, selection, loading, error, lock and orientation states. Distinguish UI-only captures from real MPV playback. Prepare physical-device checks for all unverified states.
5. Build the signed ARM64 debug APK, verify its signature and SHA-256, update the report and memory, and make coherent local commits. Do not push.

Current edits are partial and must not be treated as Stage E acceptance. Preserve source-selection lifecycle, stable remembered variant matching and all playback event contracts.

## Physical-device checks

- Play a permitted local episode; pause/resume, drag the timeline, double-tap seek, and verify saved progress after leaving and reopening.
- Open settings longer than the auto-hide timeout; select audio, subtitles, speed and quality. Confirm active selections and external tracks.
- Switch episodes and sources, retry a failed stream, cancel resolving, and verify a remembered variant is saved only after successful loading.
- Lock/unlock, rotate during playback, enter/exit picture-in-picture, and test background playback according to the configured preference. Verify playback position and session continuity.
- Check chapter and opening/ending skips where present, brightness/volume gestures, large text, TalkBack and reduced motion in portrait and landscape.
- Compare watched intervals, pause/seek and transition observations against actual actions; verify technical failures do not create content-dislike feedback.
