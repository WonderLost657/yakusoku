# Stage F handoff

Stage F engineering is complete with focused automated verification and a signed ARM64 debug APK. Native device verification remains open because no physical device or healthy emulator was available; bounded emulator recovery was skipped per Stage E startup ANR findings. Stage G has not started.

## Build under test

- APK: `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`
- APK SHA-256: `a85046104f5eca1fe3e3bc8d3850986c905e14b9e9a98bccb7b53824b395c538`
- Signer: `CN=Android Debug` (certificate SHA-256 `62037049b0897a3f717f23c54f7e55cbf1bff62cbc866a377cd1206815aab4ee`)

## Native acceptance

Use a physical ARM64 device or reliable emulator with an isolated synthetic profile. Record device, Android version, font scale, timezone and build hash. Do not add fixture activity to a real account.

1. Compare Statistics overview, activity charts and calendar with the approved concept. Verify chart labels, actual calendar dates, empty days, zero counts, date-range changes and export. Exercise all seven analytical groups at phone, landscape, expanded and 1.6 font-scale sizes.
2. Inspect populated and insufficient-evidence taste profiles, explicit taxonomy search and polarity, spoiler reveal, conditional and character evidence, and separate inference correction, explicit preference clearing, feature reset and title feedback. Verify confirmations and persistence.
3. Inspect populated and legacy Watch History, filters, sorting, pagination, expanded timeline details, export and confirmed deletion. Confirm active time, media consumption and coverage remain distinct.
4. Inspect You, guest and signed-in Account, sync disabled/in-progress/failure, Settings and privacy. Verify actual state labels, consent boundaries and destructive confirmations. Two-device sync remains unverified.
5. Use TalkBack and keyboard focus to check selected and expanded states, 48 dp targets, chart summaries, text wrapping and reduced motion. Capture representative states.

Carry the Stage E startup ANR (#0052, #0056), intermittent YTIE recovery failure (#0061), issues #0027 and #0032, the pre-existing Stage D `SavedLibraryUiTest` failure and the pre-existing `TasteFusionIntegrationAndBenchmarkTest` migration 143→144 failure into Stage H. See [release issues](RELEASE_ISSUES.md).
