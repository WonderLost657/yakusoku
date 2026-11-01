# Milestone 11C.1 Report: Authentication Security Hardening & Device Verification

## Executive Summary

Milestone 11C.1 completed a targeted security audit, remediation, and hardening pass over the Android authentication subsystem implemented in Milestone 11C.

Key accomplishments:
1. **Network Security Remediation**: Eliminated globally permitted cleartext HTTP (`cleartextTrafficPermitted="true"`) from `src/main/res/xml/network_security_config.xml`. Created a debug-only override in `src/debug/res/xml/network_security_config.xml` that scopes cleartext HTTP strictly to approved local development hosts (`192.168.29.165`, `10.0.2.2`, `localhost`, `127.0.0.1`). Release builds remain strictly HTTPS-only.
2. **AuthInterceptor Hardening**: Enforced exact case-insensitive hostname matching, exact port matching, HTTPS scheme enforcement for non-dev environments, prevention of token leakage to redirect destinations or external endpoints (e.g. video streams, image CDNs, tracking services), and non-overwrite of existing `Authorization` headers.
3. **Session & Refresh Safety**: Hardened `AuthTokens.isExpired` so blank tokens are treated as expired. Fixed a subtle stale-token vulnerability in `AuthManager.getCurrentUser()`: when the server returns 401 (`SESSION_EXPIRED` or `INVALID_CREDENTIALS`), `AuthManager` now forces token refresh regardless of client-side `expiresAt`. If refresh fails, it cleanly resets session state to `AuthState.Guest`.
4. **Test Suite Expansion**: Added 9 new unit tests (7 in `AuthInterceptorTest`, 2 in `AuthManagerTest`), bringing the total auth test suite to 36 tests (all passing).
5. **Device Verification Status**: Checked ADB connectivity. No physical device was connected to the development environment (`adb devices` returned 0 devices). Provided an end-to-end device verification runbook and manual test checklist.

---

## 1. Network Security Configuration Audit & Remediation

### The Vulnerability in Milestone 11C
In Milestone 11C, `app/src/main/res/xml/network_security_config.xml` contained:
```xml
<network-security-config>
    <base-config cleartextTrafficPermitted="true">
        <trust-anchors>
            <certificates src="system" />
        </trust-anchors>
    </base-config>
</network-security-config>
```
Because this was placed in the `main` source set, `cleartextTrafficPermitted="true"` applied to all HTTP traffic across the application and would leak into production/release builds, allowing unencrypted communication with arbitrary hosts.

### Remediation Applied
1. **Production / Release Config** (`app/src/main/res/xml/network_security_config.xml`):
   ```xml
   <?xml version="1.0" encoding="utf-8"?>
   <network-security-config>
       <base-config cleartextTrafficPermitted="false">
           <trust-anchors>
               <certificates src="system" />
           </trust-anchors>
       </base-config>
   </network-security-config>
   ```
   Global cleartext HTTP is prohibited by default.

2. **Debug-Only Config** (`app/src/debug/res/xml/network_security_config.xml`):
   ```xml
   <?xml version="1.0" encoding="utf-8"?>
   <network-security-config>
       <base-config cleartextTrafficPermitted="false">
           <trust-anchors>
               <certificates src="system" />
           </trust-anchors>
       </base-config>

       <!-- Cleartext HTTP permitted ONLY for local development LAN and emulators in debug builds -->
       <domain-config cleartextTrafficPermitted="true">
           <domain includeSubdomains="false">192.168.29.165</domain>
           <domain includeSubdomains="false">10.0.2.2</domain>
           <domain includeSubdomains="false">localhost</domain>
           <domain includeSubdomains="false">127.0.0.1</domain>
       </domain-config>
   </network-security-config>
   ```
   Cleartext HTTP is strictly quarantined to specified development IP/hostnames and only packaged into debug variants.

3. **Manifest Verification**:
   Both debug and release manifests reference `@xml/network_security_config`. Gradle resource merging applies the debug XML overlay only during debug variant compilation, guaranteeing release builds are HTTPS-only.

---

## 2. AuthInterceptor Security Audit & Enhancements

### Security Requirements Verified
1. **Exact Hostname Matching**: Uses case-insensitive exact host comparison (`url.host.equals(targetHost, ignoreCase = true)`).
2. **Exact Port Matching**: Validates `url.port == targetPort` (accounting for default ports 80/443).
3. **Scheme Enforcement**:
   - Production / arbitrary hosts require `https`.
   - Cleartext `http` is permitted only when targeting explicitly approved development hosts (`192.168.29.165`, `10.0.2.2`, `localhost`, `127.0.0.1`).
4. **Redirect Isolation**:
   - In OkHttp, an interceptor chain processes each request sequentially. If a server responds with a redirect (302/307) to an external CDN, tracking endpoint, or different host/scheme, subsequent requests passing through the chain must not inject credentials into the new destination.
   - `AuthInterceptor` re-checks the target URL against `isEligibleForAuthToken(request.url, authUrl)` for every request.
5. **No Header Overwrite**:
   - If a request already contains an `Authorization` header, `AuthInterceptor` preserves it without overwriting.
6. **No Token Leakage to Third-Party Services**:
   - Anime video CDNs, image CDNs, Anilist/MAL trackers, or manga sources never match the configured auth backend URL and thus never receive JWT tokens.

---

## 3. Refresh and Session Safety

### Analysis of Edge Cases
1. **Stale / Server-Rejected Tokens (`getCurrentUser` 401)**:
   - *Previous behavior*: `getCurrentUser()` caught 401 and called `refreshTokenInternal()`. But `refreshTokenInternal()` only refreshed if `currentTokens.isExpired()`. If the token was revoked server-side while client-side `expiresAt` was still valid, the client skipped refresh, leaving the state stale or in an unrecoverable loop.
   - *Fix*: Added `force: Boolean = false` parameter to `refreshTokenInternal()`. When `getCurrentUser()` catches 401, it calls `refreshTokenInternal(force = true)`. If that refresh fails (e.g. invalid or revoked refresh token), it resets state to `AuthState.Guest` immediately.
2. **Concurrent Refresh Handling**:
   - `AuthManager` uses a `Mutex` in `refreshTokenInternal()` with double-checked token expiration. If multiple coroutines trigger a refresh concurrently, the first acquires the lock and rotates tokens; subsequent coroutines observe updated, non-expired tokens and return immediately without firing redundant network requests.
3. **10-Second Grace Period & HTTP 409 Recovery**:
   - The FastAPI backend implements a 10-second grace period for refresh token rotation. If network latency or a race causes a second request with the previous refresh token within 10 seconds, the backend returns the current valid token pair rather than rejecting it.
   - If an unexpected 409 or 401 occurs, `AuthManager` resets tokens and falls back to `AuthState.Guest`.
4. **Offline Resilience**:
   - In `AuthManager.refreshToken()`, when network failure occurs (`e is AuthClient.AuthNetworkException`), the cached tokens are preserved, and the active session is maintained without erroneously logging the user out.

---

## 4. Test Count Reconciliation

### Historical Discrepancy
- **Milestone 11C Report**: Reported "22 passing tests".
- **Actual Baseline Count**: Running the test suite prior to 11C.1 actually executed **27 tests**:
  - `AuthClientTest`: 5 tests
  - `AuthInterceptorTest`: 6 tests
  - `AuthManagerTest`: 16 tests
  - *Reconciliation*: The "22" figure in the 11C report was derived from an earlier intermediate checkpoint where `AuthManagerTest` had 11 tests (5 + 6 + 11 = 22). When 5 additional tests were added to `AuthManagerTest` during 11C completion, the documentation was not updated from 22 to 27.

### Milestone 11C.1 Test Suite Expansion
Added **9 new security tests**:
- **7 new tests** in `AuthInterceptorTest`:
  1. `intercept does not inject token if host does not match`
  2. `intercept does not inject token if port does not match`
  3. `intercept does not inject token for http scheme on non dev host`
  4. `intercept permits http scheme for approved dev host`
  5. `intercept does not overwrite existing Authorization header`
  6. `intercept does not inject token when access token is blank`
  7. `intercept does not inject token to external redirect destination`
- **2 new tests** in `AuthManagerTest`:
  1. `getCurrentUser when access token rejected by server rotates refresh token and succeeds`
  2. `getCurrentUser when access token rejected and refresh also fails resets to Guest`

### Total Test Count: **36 tests** (all passing)
```
eu.kanade.tachiyomi.data.auth.AuthClientTest: 5 passed
eu.kanade.tachiyomi.data.auth.AuthInterceptorTest: 13 passed
eu.kanade.tachiyomi.data.auth.AuthManagerTest: 18 passed
Total: 36 passed in 25s
```

---

## 5. Physical Device Verification Assessment

### ADB Connectivity Check
Executed `adb devices`:
```
List of devices attached
[empty]
```
**Conclusion**: No physical Android device or active emulator instance is connected to the ADB daemon in this development environment.

To adhere strictly to engineering integrity guidelines, **no claim of on-device physical verification is made**.

### Device Verification Runbook
When a physical device or emulator is connected over ADB, follow this verification procedure:

1. **Prerequisites**:
   ```bash
   adb devices
   # Verify device appears (e.g. 192.168.29.xxx:5555 or device serial)
   ```
2. **Backend Setup**:
   Ensure FastAPI backend is running and bound to LAN interface:
   ```bash
   cd backend
   uvicorn app.main:app --host 0.0.0.0 --port 8000
   ```
3. **Install Debug APK**:
   ```bash
   ./gradlew installDebug
   ```
4. **Interactive Verification Steps**:
   - **Registration**: Navigate to *More > Account > Register*. Create `dev_tester@yakusoku.local` / `P@ssword123!`. Verify successful login and transition to authenticated profile screen.
   - **Logcat Monitoring**:
     ```bash
     adb logcat -s "AuthManager" "AuthInterceptor" "AuthClient"
     ```
   - **Session Persistence**: Force-close the app (`adb shell am force-stop eu.kanade.tachiyomi.debug`) and relaunch. Verify account remains logged in with restored username and email.
   - **Token Refresh**: Wait for token expiration (or adjust clock) and perform a profile fetch. Verify refresh token rotation occurs seamlessly.
   - **Cleartext Host Enforcement**: In `Settings > Advanced > Account Server`, attempt entering an arbitrary cleartext HTTP host (e.g. `http://example.com:8000`). Make a request and verify network security config blocks unencrypted cleartext traffic with `java.io.IOException: Cleartext HTTP traffic to example.com not permitted`.
   - **Token Leakage Check**: Stream an anime episode. Inspect OkHttp logs and network traffic. Verify external video CDN requests DO NOT include the `Authorization: Bearer <jwt>` header.
   - **Logout**: Tap *Log Out*. Verify tokens are wiped from encrypted SharedPreferences, backend invalidates the refresh token, and UI reverts to Guest state.

---

## 6. Files Changed in Milestone 11C.1

1. `app/src/main/res/xml/network_security_config.xml`: Removed global cleartext permissions; set base-config cleartext permitted to `false`.
2. `app/src/debug/res/xml/network_security_config.xml`: Created debug-specific config scoping cleartext HTTP to local dev LAN hosts only.
3. `app/src/main/java/eu/kanade/domain/auth/model/AuthModels.kt`: Hardened `AuthTokens.isExpired` for blank tokens.
4. `app/src/main/java/eu/kanade/tachiyomi/data/auth/AuthInterceptor.kt`: Implemented strict scheme/host/port matching and redirect isolation.
5. `app/src/main/java/eu/kanade/domain/auth/service/AuthManager.kt`: Added `force` refresh on server 401 and clean fallback to Guest.
6. `app/src/test/java/eu/kanade/tachiyomi/data/auth/AuthInterceptorTest.kt`: Added 7 security unit tests.
7. `app/src/test/java/eu/kanade/tachiyomi/data/auth/AuthManagerTest.kt`: Added 2 session safety unit tests.

---

## 7. Readiness for Milestone 11D

The Android authentication subsystem is hardened, unit-tested (36 tests passing), protected against cleartext leakage in release builds, and resilient to stale sessions. The project is fully ready to proceed to **Milestone 11D: Cloud Synchronization Architecture and Design**.
