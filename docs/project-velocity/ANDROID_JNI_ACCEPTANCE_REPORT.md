# JNI status

V2 Rust stays opt-in. VelocityJni has kept static capabilities and execute methods. Production intelligence remains Kotlin. App launch does not prove native execution. Host Rust tests cover core and examples. VelocityParityTest loads the host shared object, checks capability handshake, sparse numerical parity and malformed inputs. The same source compiles for Android. See [contract](JNI_SAFETY_CONTRACT.md).

Use [instrumentation](STAGE_V7_HANDOFF.md). Record ABI, page size and load time separately from pack, execute and unpack. Require five fresh processes, version 1/1, exact parity, rejected malformed buffers and unchanged Kotlin result on unavailable library. Cancel before dispatch and during execution, then change profile generation before publication. In-flight JNI cannot be preempted. Reject late results. Check the shrunk class and symbols and repeat using an instrumentation target matched to that build. Debug runner cannot certify benchmark.

On each device also load a trusted extension, decode an archive, run local MPV playback and resume, and open and resume a local reader chapter. No Android JNI, fallback, shrunk or media runtime acceptance.
