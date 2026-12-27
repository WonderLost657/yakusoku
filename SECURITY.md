# Security Policy

## Supported Versions

Yakusoku is currently in early public beta. Security fixes are applied to the latest release only.

| Version | Supported |
| :--- | :--- |
| `v0.1.x-beta` (latest release) | :white_check_mark: |
| Older / modified builds | :x: |

## Reporting a Vulnerability

**Please do not report security vulnerabilities through public GitHub Issues.**

Instead, report them privately using GitHub's built-in **Private Vulnerability Reporting**:
- Go to the **Security** tab of this repository → **Advisories** → **Report a vulnerability** (`https://github.com/WonderLost657/yakusoku/security/advisories/new`).

To help reproduce and fix the issue quickly, please include:
- Yakusoku version (e.g. `v0.1.0-beta.1`) and APK ABI (`arm64-v8a`, `universal`, etc.)
- Android version and device model
- Clear steps to reproduce or a proof of concept
- Potential security or privacy impact

### Response Expectations
Yakusoku is a free, open-source solo hobby project with no bug bounty program. I'll do my best to acknowledge private reports within a few days and work with you on a fix before any public disclosure.

## Scope

### In Scope
- Local profile encryption and export/import (`AES-256-GCM` with `PBKDF2-SHA256`, 310,000 iterations)
- Local data privacy and on-device **YTIE** storage behavior (Yakusoku is designed to be 100% local-first with zero cloud accounts or telemetry)
- Built-in GitHub Releases updater and APK download/install flow
- App-level vulnerabilities introduced in Yakusoku

### Out of Scope
- Third-party extensions, external extension repositories, or external media websites (Yakusoku ships with no bundled media or extensions and has no control over external sources)
- Unofficial, modified, or re-signed APKs downloaded outside official releases
- Vulnerabilities exclusively in upstream projects (**Aniyomi** / **Mihon**) unrelated to Yakusoku's changes—please report those upstream as well

## Verifying Official APKs

Only download Yakusoku from the official [GitHub Releases](https://github.com/WonderLost657/yakusoku/releases) page (or via [getyakusoku.vercel.app](https://getyakusoku.vercel.app/), which pulls directly from GitHub Releases). Each release includes SHA-256 digests so you can verify your APK before installing.
