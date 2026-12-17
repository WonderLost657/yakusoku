# Patch 02 handoff

Use the ARM64 debug build from `204363f8b440e154da8c041b7f89ee3df2e77b33`. P2D contains a test fixture adjustment, release records and project memory only. A rebuild from a later commit has a different version suffix.

## Local checkpoints

1. `d37dc00ec` (P2A) fixes journal dependency resolution. Run AccountRouteTest first if account entry regresses. Keep the live principal and local owner checks.
2. `cc2eeebf3` (P2B) adds the segmented selector in both existing locations. Run MediaSelectorTest and MangaRestorationTest.
3. `204363f8b` (P2C) connects content, navigation and indicator motion. It retains manga pages across tab disposal. Run CinematicMotionInteractionTest and MangaExploreModelTest alongside P2B.
4. P2D records the [regression run and APK identity](PATCH_02_REPORT.md), [release gates](docs/design/cinematic-noir-evolution/RELEASE_ISSUES.md) and [device checklist, section M](docs/design/cinematic-noir-evolution/PHYSICAL_DEVICE_ACCEPTANCE.md).

## Remaining gate

Use a test profile and the signed build. Verify both You entries in both modes, cached offline entry and recovery, account isolation, a recorded reversal, saved filters and scroll, reduced motion, Back and reader/player return. Capture only redacted evidence. If the phone still crashes, compare the first app frames against the journal trace before changing authentication.

No physical device was attached. The only listed emulator was stopped and previously failed to start its agent. No screenshots or recording were captured. No backend deployment, Firebase configuration change or push occurred. Stop here until the user confirms both fixes on their phone. Do not start Project Velocity.
