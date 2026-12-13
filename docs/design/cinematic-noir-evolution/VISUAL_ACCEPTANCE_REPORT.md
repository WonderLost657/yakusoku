# Native visual acceptance

**Current candidate pending.** Device inventory exposed only powered-off Medium_Phone_API_37.0. This is the same unreliable AVD family implicated in startup failure. No physical phone or stable alternate emulator was available. No new screenshots, motion samples, TalkBack results or runtime contrast measurements are claimed.

Use [approved concepts](concepts/index.html), [Stitch finals](../../../design/stitch-final/screenshots/), [design system](DESIGN_SYSTEM_V2.md), [amendments](DESIGN_REVIEW.md) and [functional preservation](FUNCTIONAL_PRESERVATION.md). Compare with the exact fingerprint in the [candidate record](RELEASE_READINESS_REPORT.md). The following judgments apply only to the indicated evidence.

| Screen | Current classification | Comparison and decisive check |
|---|---|---|
| Home | Native verification unavailable | [Stage D capture](concepts/captures/stage-d-home.png) predates G. Check hero contrast, horizontal landscape progress cards, explicit Resume and distinct collections. |
| Explore | Native verification unavailable | Verify search prominence, genres, ranked rows and visible-only recommendations on phone and rail layouts. |
| Search | Native verification unavailable | Verify compact interactive results, individual filter removal, IME and restoration. |
| Anime Details | Native verification unavailable | Check first-viewport action reach, synopsis expansion, sources and episodes under long titles and absent artwork. |
| Library | Native verification unavailable | [Stage D empty state](concepts/captures/stage-d-library.png) meets direction for that historical state. Clear heading, centered copy and one prominent gold action. Populated grid, category bar and selection still need comparison. |
| Schedule | Native verification unavailable | [Stage D populated state](concepts/captures/stage-d-schedule.png) meets direction at captured scale. Selected day, timezone and time column read distinctly. Long title truncates at two lines. Check accessible full text, date strip and overflow at large scale. |
| Player | Native verification unavailable | Check timeline versus episode navigation on bright and dark video, 56 dp primary controls, lock and landscape. |
| Stream Selector | Native verification unavailable | Inspect language, resolution, server, selected and failed variants, source sheet and disabled actions. |
| Statistics | Native verification unavailable | [Phase 5.1](../../ytie/phase-5-1/stats-after.png) has a heavier metric card and less calendar detail than the [concept](concepts/captures/stats.png). This predates F. The captured overlapping genres correctly exceed 100% in total. Require real day buckets and month dates, never the prototype's inconsistent sample counts. |
| Personalization | Native verification unavailable | [Earlier overview](../../ytie/phase-5-1/personalization-after.png) predates F. Compare populated evidence, insufficient data and distinct reset choices. |
| Watch History | Native verification unavailable | Verify grouped timestamps, paging, editable search, resume and removal. |
| You | Native verification unavailable | Check identity, signed-in versus sync status and destination hierarchy. |
| Account | Native verification unavailable | Check guest adoption, consent, restore state, errors and safe sign-out. |
| Settings and Privacy | Native verification unavailable | Check grouped controls, status descriptions, retention and destructive confirmations. |
| Dialogs, sheets, loading, empty and error states | Native verification unavailable | Verify modal focus containment, retry action, cancellation, insets and disabled controls across routes. |

No current material discrepancy established. Retained C/D layouts remain subject to comparison. No aesthetic rewrite followed from historical images.

## Capture and score

1. Exercise [device workflow A](PHYSICAL_DEVICE_ACCEPTANCE.md) at compact, standard and large phone widths, landscape, expanded window above 840 dp and tablet. Repeat representative long labels, charts, player and destructive prompts at 100%, 130%, 150% and 200%. Record actual window dp. Check keyboard, cutouts, both navigation modes, wrapping, no clipping or overlapping hit areas. Verify 48 dp effective targets and 56 dp prominent player controls. Check contrast against the brightest artwork.
2. With TalkBack verify focus order, selected/expanded/disabled announcements, chart summaries, full titles, decorative image silence and accessible cancel/confirm. Check only the active route accepts touch and focus. Switch tab/rail during a transition and inspect destination state after Back.
3. Record normal, interrupted and repeated transitions plus animator scale zero and haptics disabled. Inspect frame timing, stable-ID artwork crossfade, cache snap and missing artwork. This is a crossfade. Still images cannot prove smoothness.
4. Attach redacted evidence by screen and mark meets, minor discrepancy, material discrepancy or unavailable. Subjective rubric weights are composition 25, consistency 20, usability 20, identity 15, artwork and typography 10, accessibility and performance feasibility 10. Target 90/100. **All scores pending.** Never average unavailable screens into a pass. Functional preservation, privacy, accessibility and playback each gate release independently.
