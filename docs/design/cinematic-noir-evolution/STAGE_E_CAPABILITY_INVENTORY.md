# Stage E playback capability inventory

Baseline: `a1091de3b`. Revised after tracing the player, activity, resolver and presentation entry points.

| Supported capability | Baseline location | Stage E location and contract |
|---|---|---|
| Start, pause, resume | Episode launch, center transport, media session and PiP actions | Same launch and media actions. Center play/pause stays prominent. |
| Previous, next, autoplay | Center transport, settings menu and end-of-file path | Same locations and autoplay preference. Episode transitions stay separate from in-episode seeks. |
| Episode selection, bookmark, filler | Title and Episodes shortcuts, lazy episode drawer | Dedicated Episodes action in the bottom strip. Drawer keeps reverse ordering and current-item scroll. Selected, watched and partial labels use stored data. |
| Seeking, duration, buffered position | Timeline, timer toggle, fixed 10-second buttons and configured gestures | Bottom timeline and center seek buttons. Seeker retains MPV read-ahead, chapter segments and existing preview. Completion invokes the existing seek path once. |
| Chapter and opening/ending skip | Current chapter chip, chapter sheet, skip action and AniSkip/chapter policy | Contextual row above the timeline. Existing chapter and skip callbacks, including configured automatic skip, still apply. |
| Audio and subtitle tracks | Top shortcuts and track sheets | Bottom shortcuts and shared tabbed sheets. Current tracks come from MPV. External files, primary/secondary subtitles and track-off options remain available. |
| Subtitle typography, colors and options, audio/subtitle delay | Settings, track sheets and corresponding panels | Existing panels via Settings or track sheets. |
| Speed and presets | Duplicate speed chip/menu, speed sheet | One bottom Speed shortcut. Existing slider, presets, pitch correction and default persistence. |
| Resolution, server and source | Initial selector, online quality sheet, Anime Details source picker | Bottom Quality and servers action online. HUD shows observed MPV video height. Details retains source-provider selection, including Phase 5 pending/confirmed-source behavior. The built-in Local Anime Source directly refreshes and shows its own episodes. |
| Remembered stream choice | View model and activity, committed by a matching MPV file-loaded event | Ready selector explains successful-load remembrance when enabled. Select only changes highlighted index. Confirm sets a pending identity after a unique match. Activity tracks the load generation and only records a matching loaded path; persisted identity has stable fingerprints and metadata. Missing or ambiguous matches return to the existing selection fallback. |
| Screen locking | Bottom lock action and locked overlay | Top lock and visible unlock action. Existing gesture gates, view-model state and timer behavior retained. |
| Brightness, volume, horizontal and double-tap seek | Existing gesture detector and player feedback | Existing gesture mappings and sensitivity. Compact double-tap feedback and existing brightness/volume indicators. |
| Aspect fit/stretch/crop and rotation | Bottom shortcuts and settings | Playback settings menu. Activity handles supported orientation changes in place and retains MPV aspect updates. |
| Picture-in-picture and background behavior | Bottom PiP, media session, automatic PiP and activity lifecycle | Settings menu PiP plus existing PiP/media behavior. Outside PiP, backgrounding saves progress and pauses playback. No separate audio-only background service was found. |
| Decoder, sleep timer, filters, screenshots, custom MPV commands | More sheet, long-press shortcut, player settings | Existing More and Filters entries, screenshot gesture and advanced settings screens. Rendering, hardware decoding, script/config paths and decoder options stay in place. |
| Resolving, failure, recovery | Initial stream selector, quality sheet, initial error dialog and MPV error toast | Explicit resolving Cancel and selector Retry. MPV error uses playback recovery dialog, with an HTTP status when provided and server selection when available. PiP still reports failure by toast. |
| Progress, history, YTIE, recommendations and sync | View-model progress persistence, lifecycle, MPV observers and YTIE engine | Same writers and callbacks. New MPV observer values are presentation-only. Runtime failure still records a technical error. UI state and animations do not write playback, taste or sync events. |

The static concept omits controls that production supports. The implemented layout keeps these actions reachable through transport, the bottom strip and contextual settings.
