# V8A triage at bc1e47569

Clean main. V7 source 9ef34687c and retained 8482 SHA match the [handoff](STAGE_V7_REPORT.md). Local Android inventory contains only stopped Medium_Phone_API_37.0. V7 agent startup failed twice. No emulator recovery, hardware, production access or user data used. Host cases use Gradle 8.13, OpenJDK 17.0.21 test workers, Robolectric where configured, disposable stores and fake transports. Host results cannot certify Android.

|Priority and issue|Impact and reproduction|Evidence, classification and exit|
|---|---|---|
|P0 #0052|Black launch on Stage E emulator|Helper lacked foreground content. Insufficient evidence. Capture first frames and process timeline.|
|P1 #0056|Interim API 37 startup ANR|Historical ANR, later Home reached. No attributable stack. Require paired PID traces and corrected rerun.|
|P0 #0108, #0114|Upgrade divergence or revoked queued write|Previously fixed locally. Repeat strict schema and consent checks. Physical upgrade outstanding.|
|P1 #0112|16 KiB device may fail to load native dependencies|Reproduced ELF defect. Require equivalent rebuilds and runtime matrix.|
|P1 #0128|Cannot exercise shrunk app|Reproduced missing isolated client. External registration required.|
|P2 #0102|Repeated MPV setup retains streams and detached work|Source defect. Force copy failure and destroy during setup. Check descriptors on phone.|
|P2 #0129|Failed chapter retry abandons loader|Source defect. Inject failure, cancel, retry and count recycling.|
|P2 #0109|Cancelled title treated as failed or worker success|Source defect across both media. Inject cancellation and ordinary IO failure separately.|
|P2 #0083, #0127|Unreliable regression gate|Separate warm latency misses from C2 crash. Compare independent JVMs and mixed load.|
|P2 #0084|Potential reflection breakage|Recurring D8 metadata diagnostic. Compare compatible reader and exercise shrunk runtime.|
|P2 #0027, #0032|Remote convergence and feedback origin|Physical replay blocked on authorized service. Provenance deferred to separate data contract.|
|P2 #0104–106|Ambiguous timeout, truncated pages, stale status|Source findings tracked in [backlog](UI_UX_REFINEMENT_BACKLOG.md). No matching or filtering change.|

See [root causes](V8_ROOT_CAUSE_REGISTER.md) for dispositions. Retain historical closures in the [release register](../design/cinematic-noir-evolution/RELEASE_ISSUES.md).
