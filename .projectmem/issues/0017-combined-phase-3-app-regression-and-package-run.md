# #0017 Combined Phase 3 app regression and package run terminated with exit 143 after Kotlin compilation

- 2026-12-10T15:48:31Z `issue`: Combined Phase 3 app regression and package run terminated with exit 143 after Kotlin compilation [app/build.gradle.kts]
- 2026-12-10T15:48:48Z `attempt`: Stopped the isolated Android emulator and split APK assembly from app test execution to reduce contention (partial)
- 2026-12-10T15:52:15Z `fix`: Separate assembly produced verified signed ARM64 APK; independent targeted run passed all 60 app regressions [PHASE_3_REPORT.md]
