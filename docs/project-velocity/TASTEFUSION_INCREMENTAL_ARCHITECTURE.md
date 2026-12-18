# V4B · TasteFusion validity

A single checkpoint belongs to one pipeline and its frozen profile driver. Under the run mutex it retains a generation, SHA-256 digest and report counts. No evidence cache or second database. Replacement, restart, forced rebuild and reset invalidate reuse. A process cannot recover a hit from the persisted diagnostic fingerprint.

The driver registers SQLDelight listeners on first processing. Evidence, corrections, playback, library tables, hierarchy, explicit choices, profile and state writes advance a counter on commit. A save must account for exactly one notification to install a checkpoint. External writes that bypass the profile's SQLDelight driver are outside this contract. Keep database restore and profile activation behind process recreation. Update observed tables if dependencies change.

The digest includes exact milliseconds, schema policy, spoiler visibility, recording and deletion state, account, dismissals and playback settings. A weak reference checks immutable feedback document identity without retaining or serializing its records. Revalidate during the write transaction. Consent and preference stores cannot participate in SQLite atomicity. Keep reset and deletion generations, owner checks and device race testing. Reading consent, shared choices and transfer apply independently at projection time. No projection is fed back into a direct profile.

Continuous exponential decay uses 21 and 365 days with a long-term floor of 0.25. Explicit evidence has a 0.75 long floor and 0.85 recent floor through 21 days. No time buckets. Even a 1 ms change misses. A routine scheduled refresh should expect a miss. Cohort diversity, rejection watermarks, saturating mass, hierarchy, pair lift and contradiction make independent additive profile deltas unsafe. Reconstruct on any miss. Only the upstream title selection and the targeted content reads are incremental.

The SQL transaction persists profile, explicit state, summaries, snapshots and checkpoint together. Cache invalidation follows publication. Reuse never increments revision or issues that callback. Existing merged library/legacy explicit provenance (#0032) is unchanged.
