# V1C · Risk register

Order reflects consequence and dependencies. [Audit](STABILITY_AUDIT.md) identifies checks and limits. A source finding establishes code behavior only.

|Priority and evidence|Failure boundary|Next action and exit|
|---|---|---|
|#0108 closed in [V2A](STAGE_V2_REPORT.md)|Schema 35 passes strict parity from both 34 layouts with preserved progress, memo bytes and categories.|Still exercise large fixtures on physical Framework and Requery drivers, including low disk and interrupted upgrade rollback.|
|Gate · #0052 symptom, #0056 historical ANR|Stage E black screen/helper failure and API 37 interim startup ANR. Subsequent Home load inconclusive.|Capture fresh physical launch traces and blocked stacks. Repair any reproduced application cause before dependent stages. No emulator recovery loop.|
|Gate · #0084 recurring tool warning|D8 8.9.32 Kotlin metadata rewrite warnings including HomeScreen. Archive verification cannot test reflection.|Reproduce on clean release-like build, isolate affected input and compare compatible toolchain in isolation. Exercise serialization, startup, DEX and DI before accepting.|
|High · #0102 source defect|PlayerActivity:574 opens streams for font copy without deterministic close. Detached font/button jobs outlive activity scope. Late MPV writes possible.|Use nested use blocks and lifecycle-bound jobs with player generation checks. Slow-copy, destroy and replay 50 times. No late native calls or rising descriptors.|
|V4 · #0103 direct fusion|Same-instant reuse now requires a driver generation, owner and settings. Read failure, same-count replacement and forced parity tests passed.|Keep upstream same-timestamp replacement and cross-process stress separate. See [V4 limits](V4_STABILITY_AND_PRIVACY_REPORT.md).|
|High · isolation stress pending|Queued reading work, global caches, auth and journal interruption across switch or erase.|Suspend at each IO boundary, rotate slot, revoke, delete and resume. Zero stale UI, old-owner writes, resurrected records or wrong-profile notifications.|
|High · extension and media hardware|Trust and package tests pass. In-process third-party code, lifecycle and revocation still require device evidence.|Approved fixture only. Install, reject, update, revoke, restart, remove and retry. No disabled execution or progress loss.|
|Medium · #0109 source catch|MangaLibraryUpdateJob:299 catches Throwable per title including cancellation. Wrong notification possible.|Cancel during fetch and before write, propagate cancellation first, classify recoverable source errors only. No false failure or post-cancel update.|
|Medium · #0104–0106 source findings|Timeout ambiguous, filtered count controls pagination, stale grids lack feedback.|Use [V9 tests](UI_UX_REFINEMENT_BACKLOG.md) before changing catalogue processing.|
|Medium · memory and work risks|Per-event reading launches, full export, accumulated pages and independent worker queues. No sustained growth proven.|Bounded stress with delayed DB, long pagination and repeated navigation. Measure retained jobs, heap and retry counts after idle. Page or coalesce only if semantics survive.|
|Monitor · #0083, #0101 intermittent|Variable host timings and preference observation. No established device defect.|Keep original limits and assertions. Require repeated fresh and mixed runs and trace any failure.|

Historical #0097/#0098 account entry resolved for reported scope. Release-only gates including #0027, #0032, #0085 and #0086 continue in [release issues](../design/cinematic-noir-evolution/RELEASE_ISSUES.md).

## V7 runtime checkpoint

[V7 ANR evidence](STARTUP_ANR_INVESTIGATION.md) leaves #0052 and #0056 open. Separate host JIT failure #0127 from Android incidents. Preserve #0083, #0084 and #0112.
