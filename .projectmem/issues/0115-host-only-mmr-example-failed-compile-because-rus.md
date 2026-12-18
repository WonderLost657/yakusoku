# #0115 Host-only MMR example failed compile because Rust forbid(unsafe_code) rejects exported JNI no_mangle symbol.

- 2026-12-18T07:19:41Z `issue`: Host-only MMR example failed compile because Rust forbid(unsafe_code) rejects exported JNI no_mangle symbol.
- 2026-12-18T07:19:59Z `attempt`: Confined no_mangle lint allowance to the uniquely named host test JNI export. Release example compiles. (worked)
- 2026-12-18T07:20:03Z `fix`: cargo build --offline --locked --release --example mmr passed. Unsafe code denied elsewhere in example.
