# Stage M1 handoff

Start with [the report](STAGE_M1_REPORT.md), [capability audit](MANGA_CAPABILITY_AUDIT.md) and [media architecture](MEDIA_ARCHITECTURE.md). Baseline e9123faad. Local production changes 47d2f799e and 246ffbd49. Regression coverage 08efce443. No push, service deployment, schema migration, authentication rewrite, MTIE or sync implementation.

## Reproduce

1. Use JDK 17 and the configured Android SDK. Run the Gradle command in the report from the repository root. Preserve existing assertion thresholds. Verify the fresh split with Android Build Tools apksigner and aapt. Compare its signing certificate to Patch 01. Commit count contributes to the version suffix.
2. Use a disposable profile and storage root. Under local for the original slot or local_profile_UUID for a separate slot, create Series/Chapter 1 with numbered image files. Use only permitted test material. Select Manga, then Explore, then Local manga source. Search Series, open Details, favorite and open a chapter. Test resume from Home and Updates after adding an eligible new chapter. Do not clear existing databases or point the fixture at personal files.
3. Follow [the acceptance protocol](MANGA_FUNCTIONAL_PRESERVATION.md). Confirm independent navigation, guest adoption and account changes before release. Local manga history is the M1 Home. Third-party source loading remains disabled. No HTTP reading was verified.
4. Keep the [release issues](../design/cinematic-noir-evolution/RELEASE_ISSUES.md) open until evidence supports closure. Projectmem generated 0085 for M1 despite an older Patch 01 file with the same number. Refer to the titled records. M1-01 and M1-02 are the release identifiers.

The [roadmap](MANGA_IMPLEMENTATION_ROADMAP.md) is the next-stage entry point. Stop at M1. M6 and M7 require separate authorization.
