# #0110 Velocity JNI strict Clippy rejects six constant chunks_exact loops.

- 2026-12-17T21:01:53Z `issue`: Velocity JNI strict Clippy rejects six constant chunks_exact loops. [native/velocity-jni/src/lib.rs:125]
- 2026-12-17T21:02:12Z `attempt`: Use typed slice chunks and direct byte arrays. Strict Clippy passes. (worked)
- 2026-12-17T21:02:19Z `fix`: cargo clippy --locked --offline --all-targets -- -D warnings passed after typed chunk conversion.
