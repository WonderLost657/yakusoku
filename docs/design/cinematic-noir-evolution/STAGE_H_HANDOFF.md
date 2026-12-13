# Stage H review index

**Decision: hold production.** Review the [candidate and status matrix](RELEASE_READINESS_REPORT.md) first. The debug candidate is for isolated physical-device testing. No push or deployment occurred.

| Checkpoint | Evidence | Resume |
|---|---|---|
| H1 Reliability | [Startup, ordering and integrity findings](STAGE_H_REPORT.md#h1-reliability-and-data-integrity), [migration check](check_upgrades.py) | Capture the app ANR stack and complete the upgrade comparison. |
| H2 Regression | [Commands, results and benchmarks](REGRESSION_RESULTS.md), [Android class results](ANDROID_RESULTS.csv) | Review failures separately from reruns. Use isolated accounts only. |
| H3 Visual acceptance | [Per-screen comparison and rubric](VISUAL_ACCEPTANCE_REPORT.md), [component inventory](COMPONENT_MIGRATION_INVENTORY.md) | Collect current captures, interaction recordings and TalkBack evidence. |
| H4 Security and performance | [Review](STAGE_H_REPORT.md#h4-security-and-performance), [issues](RELEASE_ISSUES.md) | Verify runtime redaction, grants and performance on target hardware. |
| H5 Candidate | [Checklist](RELEASE_CHECKLIST.md), [device steps](PHYSICAL_DEVICE_ACCEPTANCE.md), [deployment runbook](PRODUCTION_DEPLOYMENT_RUNBOOK.md) | Complete A and B locally. C follows a separately authorized deployment. |

[Roadmap](IMPLEMENTATION_ROADMAP.md) · [Stage G handoff](STAGE_G_HANDOFF.md) · [Phase 5.1 parity](../../../PHASE_5_1_PARITY.md) · [Sync architecture](../../../PHASE_4_SYNC_ARCHITECTURE.md)
