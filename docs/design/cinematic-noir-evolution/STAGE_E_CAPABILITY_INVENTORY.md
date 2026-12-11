# Stage E playback capability inventory

Source inspection baseline: `a1091de3b`. Proposed locations retain existing callbacks and playback services.

| Capability | Current location | Proposed location |
|---|---|---|
| Play/pause; previous/next episode; 10-second seek | Center transport | Center transport |
| Timeline, elapsed/duration, buffered read-ahead, chapters, thumbnail preview | Bottom timeline | Bottom timeline |
| Episode selection and progress | Title/episodes button opens episode drawer | Episode drawer |
| Audio and subtitle tracks, external tracks, subtitle settings and delay, audio delay | Top controls and track sheets/panels | Contextual track sheets/panels |
| Speed | Bottom chip and settings menu; speed sheet | Speed sheet |
| Quality and server variants | Pre-playback selector and quality sheet | Selector and quality sheet |
| Lock/unlock; rotation; aspect ratio; picture-in-picture | Bottom controls and locked overlay | Existing controls |
| Brightness, volume, double-tap and horizontal seek | Gesture handler and feedback overlays | Existing gestures and compact feedback |
| Opening/ending skips and chapters | Contextual skip action, timeline, chapters sheet | Existing action and timeline |
| Autoplay, sleep timer, decoder, filters, screenshots and custom actions | Settings menu and more sheet | Contextual settings and more sheet |
| Stream resolving, retry, cancellation and failure | Stream selector dialog | Stream selector dialog |
| Remembered stream variant | Stream selection memory after successful loading | Same successful-load contract |
| Background playback, progress and playback observations | Player lifecycle and view model | Unchanged services |

This is an initial source inventory, not proof of runtime behavior. Native playback, configuration changes, source switching and instrumentation require verification. Unknown or unsupported metadata must not be fabricated.
