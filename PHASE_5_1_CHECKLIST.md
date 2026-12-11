# Phase 5.1 physical-device acceptance

- [x] Inspect Phase 2 and 3 parity and production paths. [Inventory](PHASE_5_1_PARITY.md)
- [x] Separate and test correction, explicit clear and confirmed feature reset.
- [x] Review startup evidence and trace startup paths. [Findings](PHASE_5_1_REPORT.md)
- [x] Verify targeted tests and signed ARM64 debug APK. [Handoff](PHASE_5_1_HANDOFF.md)
- [ ] Complete the following physical-device acceptance.

Use the signed debug APK on a disposable guest profile. Use a sparse profile first, then a populated test profile with watched titles across dates, a replay, multiple annotated traits, and enough retained observations for an inferred profile. Record samples, Android version, device and font scale. Perform destructive steps only on test data.

| Check | Steps | Expected outcome |
| --- | --- | --- |
| Cold and warm startup | Finish onboarding. Set `p=xyz.jmir.tachiyomi.mi.dev` and `a="$p/eu.kanade.tachiyomi.ui.main.MainActivity"`. Run `adb shell am force-stop "$p"`, then `adb shell am start -W -n "$a"` three times, force-stopping before each. For a warm restart press Back from the root until the activity closes, verify the PID survives with `adb shell pidof "$p"`, and repeat the start three times. Record screen video and tap You as soon as the app accepts input. Repeat one cold run with System Trace and capture logcat if startup stalls. | Record framework display time, elapsed time until You opens, and any separately observed initialization/worker completion. Home and You respond. Capture app main-thread stack or trace for any reproduced app ANR. |
| Overview and date persistence | You → Statistics → select a Custom range containing one recorded day → All overview metrics. Enter a group and Back, then rotate. Export JSON and CSV. | Same selected dates and matching totals during navigation and recreation. Export has the same range and aggregate metrics. Back from overview returns to You. |
| Viewing habits | Statistics → Viewing habits → Viewing habits. Tap Session starts, then Timed viewing if enabled. Change Day/Week/Month/Year, select chart/calendar entries, and open Recorded activity. | Counts follow the date range. Zero days align with the calendar. Timed values show only supported checkpoints. Recorded activity shows retained counts without search text. |
| Anime and episodes | Open the group, search a fixture title, change sort and apply then clear Content filter. Open title, Anime details, Watch history, and an episode with a replay; expand a session. | Title filters update results. Links use the selected title. Episode edition, observed coverage, seek gap, pause and replay rows match recorded data. |
| Content breakdown | Change Titles → Episodes → Active time. | Values, denominators and coverage update with the selected measure. Missing observations have an understandable state. |
| Your taste | Open Your taste, compare long-term/recent/negative and saved snapshots. Change dates and follow the Personalization settings link. | Only snapshots respect the chosen interval. The link opens Personalization and Back returns to the statistics section. |
| Playback experience | Open both Playback experience and Playback reliability. | Observed language/quality/source/speed and reliability rows show real samples. Below-threshold shares and latency have an unavailable or insufficient-data state. |
| Recommendations | Open Recommendations under a range with retained impressions and one without mature exposures. | Exposure and follow-up rows appear where supported. The sparse interval describes the coverage limit. |
| Advanced diagnostics | Open Advanced diagnostics. Compare recording, time bounds and retained/annotation totals with known fixture state. | Current counters, retention, configured engine, artifact status and label gates are visible. |
| Populated taste and evidence | You → Personalization settings → Explore your taste → All inferred characteristics → expand a category and an inferred trait. Tap Evidence details. Open a conditional pattern or character where available, then inspect Profile evolution. For a spoiler row, inspect before and after Reveal. | Affinity and confidence are distinct. Evidence expands with provenance and available support. Sensitive names and explanation stay hidden before Reveal. Sparse profiles have meaningful empty sections. |
| Global clear and same-feature explicit preference | In Content preferences, set trait A to Like and B to Exclude. In Your Anime Taste, Reject A and tap Clear inference correction. Return to Content preferences with Show selected only. Force-stop, relaunch and recheck. Repeat A with Dislike and Exclude. | A keeps the same explicit choice each time. B stays Excluded. With no title rejection for A, its global rejected state and clear action disappear. |
| Explicit clear and combined reset | Reject A again. Use Content preferences → Clear explicit preference for A. Reapply a polarity. Open Your Anime Taste → A → Reset feature choices → Cancel, then repeat and confirm. | Explicit clear leaves the global rejection active. Cancel leaves both choices intact. Confirm clears both direct choices for A, and B stays Excluded. |
| Title-specific rejection | Use Android Studio Database Inspector on the disposable debug process. In its active anime DB pick a populated feature ID from `tf_feature_preferences` and the canonical key of a fixture title. Insert the scoped correction below. Then set that trait's explicit Like in Content preferences, Reject it globally in Your Anime Taste, and tap Clear inference correction. Force-stop and reopen; inspect the rows again. | Fixture title row remains active, global row is inactive, and the title rejection watermark remains in the reconstructed profile. The explicit Like remains. No global clear action remains for a title-only rejection. |
| Navigation and large fonts | At platform default, 130%, 150% and 200%, open all five personalization destinations and each statistics group. Use toolbar and system Back. On the largest scale, exercise filter, evidence/reveal, correction and confirmation with TalkBack. | Labels wrap or scroll, actions remain reachable, focus and names are understandable and Back returns to the expected parent. |
| Privacy and data management | In Advanced and privacy toggle recording off; open Data settings and Watch history. Cancel a deletion first, export history, then delete one disposable session and check its edition and overview. Test title deletion and clear all on a fresh copy, with and without legacy clear. In Advanced, confirm Reset inferred profile. If using a test account, sync and check the existing settings/history paths. | Recording status updates. Cancel preserves data. Export has recorded data without stream URLs. Confirmed delete removes only its stated scope and leaves library/progress available. Profile reset shows an empty or rebuilt profile and history remains available. Local feature corrections stay local; supported settings/history keep their established sync behavior. |

For the title-scoped fixture, substitute values obtained from the disposable profile. Run after the anime DB has opened.

```sql
INSERT INTO bs_user_corrections
    (correction_id, kind, canonical_anime_key, content_feature_id, created_at_utc, is_active)
VALUES
    ('phase51-device-title', 'INFERRED_PREFERENCE_INCORRECT', '<fixture-key>', '<feature-id>',
     CAST(strftime('%s', 'now') AS INTEGER) * 1000, 1);

SELECT correction_id, canonical_anime_key, is_active
FROM bs_user_corrections WHERE content_feature_id = '<feature-id>';

SELECT explicit_json FROM tf_explicit_preferences WHERE profile_id = 'default';
```
