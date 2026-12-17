# Manga extension compatibility · Repair 01

## Reference and scope

The [M2 reference](https://github.com/aniyomiorg/aniyomi/tree/97414446b8a95994c72dd33c41c971a89d4d25b8), [v0.18.2.1](https://github.com/aniyomiorg/aniyomi/releases/tag/v0.18.2.1) and upstream main all resolved to `97414446b8a95994c72dd33c41c971a89d4d25b8` during review. The release loader reads the prefix before the last dot, accepts 1.4–1.5 and discovers the `tachiyomi.extension` feature. The release catalogue uses `index.min.json`. [PR 2403](https://github.com/aniyomiorg/aniyomi/pull/2403) was open and unmerged. We compared its [head](https://github.com/Xyndra/aniyomi/commit/7646c70cc31e5c9ede0a29bc51c6f0bf36491b02) including the source API, HTTP hooks, factory, update flags, V2 index, database, model conversions and backups. The PR is experimental evidence. It does not establish compatibility with every external binary.

| Input or stage | Expected disposition |
|---|---|
| Legacy 1.4.N or 1.5.N | Eligible for review. Preserve Rx and suspend catalogue methods, chapter and page APIs. |
| 1.6.N with a supported HTTP catalogue | Eligible for review. Combined updates, source language, home URL, page constructor and manga/chapter JSON memo are supported. |
| Explicit tachiyomix.extensionLib | Authoritative API declaration. A separate nonblank package version is required. Index and archive must agree on package, API, exact version name and code. |
| Other API, malformed version, missing metadata | Reject with a separate reason. Ambiguous numeric aliases such as 1.60 are invalid. |
| No feature declaration | Outside the Android extension scan. Archive review rejects a missing feature. There is no package-prefix allowlist. |
| Relative, absolute or semicolon-separated classes | Expand relative names. Require a child-loaded entry, a supported catalogue or factory, nonzero distinct IDs and nonblank source names and languages. Linkage errors can retry via parent-first Android loading. |
| Unsupported source or missing dependency | Reject unsupported interfaces. API 1.6 requires the HTTP page loader. Report initialization failure for runtime loader failures. No dependency bypass. |
| Missing or multiple signing certificates | Invalid package. A new signer, build or install identity never inherits trust. Updates also require signer continuity and an increasing version code. |
| Valid certificate awaiting trust | An installed build with a valid certificate stays untrusted until reviewed. Revocation unregisters it. |
| Disabled by Android, disabled package, hidden source | Distinct controls. Disabled sources do not participate in automatic resolution. |
| Restricted or missing content declaration | Block restricted packages and reject missing or invalid declarations. Repository approval cannot override content policy. |
| Unapproved repository | Excluded until the user verifies its fingerprint. HTTPS legacy JSON and repo.json with index_v2 are supported. V2 accepts bounded JSON or protobuf with optional gzip. Duplicate package names across repositories are withheld. |
| Fetch failure | Retry the repository. A network failure alone says nothing about package compatibility. |

M5 used a strict 1.4/1.5 version pattern and required integer zero in the legacy content field. It conflated loader failures under “Incompatible or restricted”. These are reproducible rejection paths. The reported APKs and their manifests were unavailable, so the specific phone failure remains undiagnosed. QUERY_ALL_PACKAGES is already declared. Android visibility, third-party DEX linkage, dependency versions, consent dialogs and provider behavior need native verification.

For a reproduction, collect only package name, version name and code, API declaration, feature and metadata key names, signature digest, Android version and the displayed reason. Use an authorized build. Do not include private repository URLs, credentials, tokens or personal records.
