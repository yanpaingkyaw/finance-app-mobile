# Deep Security Review — Mini Finance Tracker

> **Remediation update — 2026-08-25:** The confirmed actionable exploit paths in this historical review have been addressed in [pull request #1](https://github.com/yanpaingkyaw/finance-app-mobile/pull/1). See [`SECURITY_REMEDIATION.md`](SECURITY_REMEDIATION.md) for the finding-by-finding fix matrix, verification evidence, and accepted residual risks. The original findings below are intentionally preserved as the pre-remediation audit record.

**Review date:** 2026-08-25  
**Reviewed commit:** `cd854e55d536ea56aded4cc6f142179fdf54ef02`  
**Scope:** Android application, local persistence, lock/biometric flow, backup import/export and cryptography, manifests and backup rules, build/release configuration, dependencies, and repository-local Node.js documentation tooling.  
**Review type:** Manual source-to-sink inspection, trust-boundary analysis, focused non-destructive validation, Android lint/build/test verification, packaged-manifest inspection, secret scanning, and targeted dependency advisory checks.  
**Code changes:** None. This document is the only file produced by this review.

## Executive summary

The shipped application has a deliberately small remote attack surface: it is offline-only, the release manifest has no `INTERNET` or storage permission, Room uses parameterized queries, Android backup is disabled, and the only user-selected external data boundary is the Storage Access Framework backup flow. The PIN and backup primitives are sensible—PBKDF2-HMAC-SHA256, random salts, AES-256-GCM, constant-time PIN comparison—but several controls around those primitives are incomplete.

No Critical or High-severity vulnerability was confirmed. Seven Medium and five Low findings were confirmed. The most important application issues are resettable PIN throttling, a Unicode PIN lockout condition, and insufficient validation of untrusted backup cryptographic parameters and domain values. The repository's documentation preview tooling also exposes project files to the local network and executes unpinned CDN JavaScript. Finally, the configured minified release currently fails at R8, so the intended hardened release artifact cannot be produced.

| Severity | Count |
|---|---:|
| Critical | 0 |
| High | 0 |
| Medium | 7 |
| Low | 5 |

This severity distribution reflects the actual preconditions: the Android app has no remote input channel, malicious backup findings require the user to select a file, PIN attacks require physical access, and the documentation-tooling findings require a developer to run the preview server.

## Architecture and trust boundaries

| Boundary | Security relevance |
|---|---|
| Android sandbox → Room database | Primary store for financial records. The database is plaintext but private to the app sandbox and excluded from backup. |
| User → app lock | Optional six-digit PIN or biometric gate intended to deter casual access, not to encrypt the database. |
| Storage Access Framework provider → backup importer | Main untrusted-input boundary. A selected provider supplies up to 50 MB of JSON and all encryption-envelope values. |
| App → Storage Access Framework provider | Exported data leaves the sandbox. A blank passphrase produces plaintext JSON. |
| Android Keystore → encrypted PIN preferences | Protects the stored PBKDF2 verifier through `EncryptedSharedPreferences`. |
| Developer network → `scripts/serve.mjs` | Dev-only HTTP surface. It currently binds to all interfaces and can return repository files. |
| CDN → generated specification page | Remote Mermaid code executes in the local documentation page's origin. |
| Maven/Google/npm repositories → build | Build-time code and application dependencies. Wrapper distribution verification is incomplete. |

## Confirmed findings

### COD-SEC-01 — Documentation preview server exposes repository files beyond loopback

**Severity:** Medium  
**CWE:** CWE-200 (Exposure of Sensitive Information), CWE-22 (Improper Limitation of a Pathname)  
**Affected code:** `scripts/serve.mjs:15-16,28-47,55`

`server.listen(port)` omits the host. Node documents that an omitted host listens on the unspecified IPv6 or IPv4 address, normally exposing the service on all interfaces, not only localhost. A local run confirmed an attempted bind to `0.0.0.0:4181`. The server then permits any file under `repoRoot`, including dotfiles and ignored local files, rather than limiting responses to `spec.html` and its assets.

The containment check is also incorrect:

```js
if (!target.startsWith(repoRoot)) { /* reject */ }
```

String-prefix containment accepts a sibling whose name starts with the repository name. A focused path-resolution test confirmed that `/%2e%2e%2ffinance-app-mobile-secret/file` resolves to `/work/finance-app-mobile-secret/file` and passes the check for a `/work/finance-app-mobile` root. Symlinks inside the repository would also be followed by `stat()`/`readFile()` without a real-path containment check.

**Impact:** While the preview server runs, another host on the developer's LAN can request tracked source, `.git` data, or ignored secrets/signing material that happens to exist in the repository. The prefix bypass can reach specially named sibling directories. The present working tree did not contain a keystore, `.env`, `local.properties`, or detected hard-coded secret, which reduces current impact but does not make the server safe.

**Remediation:**

1. Bind explicitly: `server.listen(port, "127.0.0.1", ...)` (and optionally `::1` in a separate listener).
2. Serve an allowlist—ideally only `spec.html`—instead of the repository root.
3. If path serving remains necessary, use `path.relative()` plus separator-aware rejection, resolve both root and target with `realpath()`, reject symlinks and dotfiles, and return a generic 404.
4. Add `X-Content-Type-Options: nosniff`, a restrictive Content Security Policy, `Referrer-Policy: no-referrer`, and `Cross-Origin-Resource-Policy: same-origin`.

**Regression test:** Start the server, verify the listener is loopback-only, and assert 403/404 for `/.git/config`, `/local.properties`, encoded traversal, prefix-collision traversal, and an in-root symlink to an outside file.

Reference: [Node.js `server.listen()` host behavior](https://nodejs.org/api/net.html#serverlisten).

### COD-SEC-02 — Unpinned CDN JavaScript executes in the documentation origin

**Severity:** Medium  
**CWE:** CWE-829 (Inclusion of Functionality from Untrusted Control Sphere)  
**Affected code:** `scripts/assets/spec.js:284-327`, `scripts/build-spec-html.mjs:244-246`, generated `spec.html`

The generated page dynamically imports:

```js
import("https://cdn.jsdelivr.net/npm/mermaid@11/dist/mermaid.esm.min.mjs")
```

The major-version range is mutable, there is no integrity pin, and dynamic `import()` does not apply a script-tag SRI attribute. The imported module executes with the document's privileges. When opened through `serve.mjs`, compromised CDN content could fetch repository paths from the same local origin and exfiltrate them, compounding COD-SEC-01. `securityLevel: "strict"` constrains Mermaid diagram rendering; it does not sandbox the Mermaid library itself.

**Impact:** A compromised CDN, package publication, DNS/TLS trust path, or malicious future `@11` release could execute code in a developer's browser and read anything exposed by the preview server.

**Remediation:** Install and lock an exact Mermaid version, bundle it locally, and serve only the generated page plus that pinned asset. Add a CSP that disallows arbitrary remote script execution (`default-src 'none'`, narrowly scoped `script-src`, `style-src`, `img-src`, and `connect-src`). If a remote asset is unavoidable, pin an immutable version and verify it during the build before vendoring it.

**Regression test:** Build the page offline, block all external network requests, and confirm every feature still works. Fail CI if `spec.html` or `scripts/` contains a remote executable script/module URL.

### COD-SEC-03 — The configured hardened release cannot be built

**Severity:** Medium (operational security/release blocker)  
**CWE:** CWE-1104 (Use of Unmaintained Third-Party Components), defense-in-depth failure  
**Affected code:** `app/build.gradle.kts:27-36`, `gradle/libs.versions.toml:15`, `app/proguard-rules.pro`

The release configuration correctly enables R8 minification and resource shrinking, but `:app:assembleRelease` fails in `minifyReleaseWithR8`. R8 reports missing `com.google.errorprone.annotations.*` classes referenced by Tink. The resolved chain is:

```text
androidx.security:security-crypto:1.1.0-alpha06
  -> com.google.crypto.tink:tink-android:1.8.0
  -> com.google.code.gson:gson:2.8.9
```

The generated `app/build/outputs/mapping/release/missing_rules.txt` proposes four `-dontwarn com.google.errorprone.annotations...` rules. Android lint also reports that stable `security-crypto:1.1.0` is available; the project is on the April 2023 alpha. AndroidX has since deprecated Security Crypto APIs in favor of platform APIs and direct Android Keystore use.

**Impact:** CI or a developer cannot currently produce the intended minified release. Shipping a debug APK as a workaround would materially reduce security: the debug artifact is debuggable and contains exported Compose preview/tooling activities. The failure also means release-only behavior, logging removal, shrinking rules, and the final release manifest cannot be verified end-to-end.

**Remediation:** Upgrade off `1.1.0-alpha06`, then migrate from deprecated `EncryptedSharedPreferences`/`MasterKey` to a maintained Keystore-backed design. If the immediate dependency upgrade still leaves annotation-only references, add the generated narrow `-dontwarn` rules or the appropriate compile-only annotation artifact, then inspect the R8 output and run release tests. Do not use `-ignorewarnings` globally.

**Regression test:** Require `:app:testDebugUnitTest :app:lintRelease :app:assembleRelease` in CI, inspect the packaged release manifest/permissions, install the release APK, exercise PIN setup/unlock/change/disable and backup round-trips, and reject debug artifacts in distribution jobs.

Reference: [AndroidX Security release notes](https://developer.android.com/jetpack/androidx/releases/security).

### COD-SEC-04 — PIN brute-force state is reset by process restart

**Severity:** Medium  
**CWE:** CWE-307 (Improper Restriction of Excessive Authentication Attempts)  
**Affected code:** `ui/lock/LockViewModel.kt:38-45,110-157,170-182`, `data/security/PinStore.kt:93-119`, `ui/settings/SettingsViewModel.kt:181-230`

`consecutiveFailures`, the cooldown counter, and the timer job exist only in `LockViewModel`. Force-stopping, killing, or recreating the process clears all three. An attacker with physical access can therefore try five PINs, restart the app, and repeat without waiting. PIN verification in the change/disable dialogs has no throttling at all once a session is open.

The PIN keyspace is fixed at one million values and uses 120,000 PBKDF2-HMAC-SHA256 iterations. That is useful friction but below current OWASP guidance of 600,000 iterations for PBKDF2-HMAC-SHA256. Because verification is performed on the device, work factors must be benchmarked, but process-reset bypass makes the visible cooldown ineffective regardless of KDF cost.

The cooldown schedule also uses an unbounded left shift (`30L shl (group - 1)`). At sufficiently large group values it wraps or becomes non-positive, although process restart is a much easier bypass.

**Impact:** A determined person holding an otherwise unlocked device can conduct repeated online PIN guesses. This does not protect against root, instrumentation, or direct database extraction—the app lock is not database encryption—but it weakens the control for its stated casual physical-access threat model.

**Remediation:** Persist the failure count and a cooldown deadline outside the ViewModel; apply the same limiter to unlock, change, and disable flows. Use overflow-safe exponential calculation. Consider strong biometric/device credential as the primary gate. Version the stored PIN hash parameters and benchmark a higher PBKDF2 cost (or a memory-hard KDF where practical) so existing verifiers can be upgraded after successful authentication.

**Regression test:** Accumulate failures, recreate the activity, kill/relaunch the process, and reboot; verify the attempt count/cooldown remains enforced and cannot be bypassed by changing the wall clock. Test extreme failure groups for overflow.

Reference: [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html).

### COD-SEC-05 — Non-ASCII digits can create a PIN that the lock screen cannot enter

**Severity:** Medium (availability/data lockout)  
**CWE:** CWE-20 (Improper Input Validation)  
**Affected code:** `ui/settings/SettingsScreen.kt:317-339,399-431`, `ui/settings/SettingsViewModel.kt:154-177,197-230`, `data/repository/SettingsRepositoryImpl.kt:53-71`, `ui/lock/LockScreen.kt:193-267`

PIN creation filters and validates with `Char.isDigit()`. That predicate accepts many Unicode decimal digits, including full-width and Arabic-Indic digits. The lock screen, however, constructs a fixed keypad from integer literals `0..9` and appends their ASCII representations. A six-character non-ASCII numeric PIN can therefore be accepted, hashed, and used to enable the lock, but can never be reproduced from the lock screen.

This can happen through paste, an accessibility service, an IME, or a localized numeric keyboard. Reinstalling/clearing app data would remove the lock but also destroys the local-only financial database; there is no recovery path in the app.

**Impact:** Permanent in-app loss of access to financial data after a valid-looking PIN setup or change.

**Remediation:** Define the PIN alphabet once and enforce ASCII explicitly (`char in '0'..'9'`) in the UI, ViewModel, repository, and lock entry. Disable confirmation until exactly six ASCII digits are present. Add a durable consistency/recovery strategy for `lockEnabled == true` with a missing or invalid PIN verifier, preferably involving Android device credential rather than silently failing open.

**Regression test:** Paste full-width, Arabic-Indic, mixed-script, whitespace, and emoji input into setup/change/current-PIN fields; none should be accepted. Assert that every accepted PIN can be entered by the lock keypad.

### COD-SEC-06 — Backup-controlled KDF and payload structure permit resource exhaustion

**Severity:** Medium  
**CWE:** CWE-400 (Uncontrolled Resource Consumption)  
**Affected code:** `data/repository/BackupRepositoryImpl.kt:109-158,223-240,290-391,464-490`, `data/backup/BackupCrypto.kt:45-84`, `ui/settings/SettingsScreen.kt:445-525`

The 50 MB read cap is valuable, but the importer trusts `kdf.iterations` from the selected JSON and passes it directly to `PBEKeySpec`. A crafted encrypted backup can request up to `Int.MAX_VALUE` PBKDF2 iterations. Decryption is blocking and not cooperatively cancellable; killing the process is the practical recovery.

Related resource controls are absent:

- no exact bounds on decoded salt, IV, or payload lengths before allocation;
- no passphrase length cap;
- no record-count or cumulative string-length limits after JSON decoding;
- merge performs repeated database queries and calls `getForMonth()` for every budget item, allowing high query amplification; and
- oversized input is signaled by allocating a new zero-filled 50 MB + 1 byte array.

**Impact:** A malicious backup selected by the user can cause long CPU usage, memory pressure/out-of-memory termination, battery drain, or a very slow merge. No code execution was identified, and the user must select the file, so Medium rather than High is appropriate.

**Remediation:** Before any Base64 decode or KDF call, require supported algorithms, exact `tagBits`, 16-byte salt, 12-byte IV, and a bounded iteration range. For schema 1, accepting only the application's supported parameters is simplest. Set passphrase and per-collection count/field-length limits, reduce the total file cap to a product-justified value, and avoid N+1 merge queries by preloading/indexing existing keys. Return a small typed overflow result instead of allocating 50 MB. Preserve `CancellationException` and avoid catching fatal `Error` subclasses as ordinary validation failures.

**Regression test:** Add import tests for iteration values `-1`, `0`, `1`, the supported minimum/maximum, and `Int.MAX_VALUE`; malformed/oversized Base64; wrong salt/IV lengths; deeply nested/large arrays; slow content providers; cancellation; and merge query-count ceilings.

### COD-SEC-07 — Backup validation omits domain invariants and overflow bounds

**Severity:** Medium  
**CWE:** CWE-20 (Improper Input Validation), CWE-190 (Integer Overflow or Wraparound)  
**Affected code:** `data/repository/BackupRepositoryImpl.kt:243-272,324-390,403-461`, `data/repository/Mappers.kt:18-39`, `domain/budget/BudgetMath.kt:19-78`, `data/local/dao/TransactionDao.kt:98-140`

`validateData()` validates category types but never validates `BackupTransactionDto.type`. It also does not require a transaction's denormalized type to match the referenced category. An arbitrary value is persisted and later passed to `CategoryType.valueOf()`, which throws for an unknown value. A known but mismatched type silently corrupts income/expense totals and budget calculations.

Amounts are checked only for sign. `Long.MAX_VALUE` is accepted for transactions, budget plans, and carryover. Kotlin budget arithmetic uses unchecked `Long` addition/subtraction/negation, and SQLite `SUM()` can also overflow. A crafted backup can therefore cause negative/wrapped totals, failed report queries, or nonsensical carryover that persists after import.

Validation also does not enforce unique source IDs/natural keys, identifier length/shape, timestamp ranges, exact schema version, or supported `kdf.algorithm`, `cipher.algorithm`, and `tagBits`. Database constraints make some malformed Replace imports roll back safely, but Merge can remap ambiguous duplicate source identifiers and attach data to the wrong month/category.

**Impact:** A malicious or corrupted backup can persist values that break transaction screens/flows, corrupt financial reports, or cause later arithmetic/database failures. Import is transactional, but transactionality does not help when invalid values pass validation successfully.

**Remediation:** Build a complete pre-mutation validator: enum membership, transaction/category type equality, unique IDs and natural keys, bounded UUID/string/timestamp fields, supported envelope algorithms, exact schema version, and product-defined monetary maxima. Use checked arithmetic (`Math.addExact`, `subtractExact`, `negateExact`) or a wider decimal/integer representation and convert overflow into a validation error. Consider database `CHECK` constraints for type and non-negative/maximum amounts as defense in depth.

**Regression test:** Cover unknown/mismatched types, duplicate IDs/natural keys, maximum/minimum `Long` values, aggregate overflow across multiple valid rows, extreme timestamps, malformed schema metadata, and post-import observation of every screen/report.

### COD-SEC-08 — Lock and screenshot protection initially fail open

**Severity:** Low  
**CWE:** CWE-288 (Authentication Bypass Using an Alternate Path)  
**Affected code:** `MainActivity.kt:34-64,70-103`

`lockEnabled` is collected with `initialValue = false`. Until DataStore emits, the activity clears/does not set `FLAG_SECURE` and composes `AppNavHost()`. On a device with the lock enabled, this creates a short cold-start window in which the app is logically unlocked and screenshot/recents protection is absent. Database flows may not populate sensitive rows before the lock setting arrives, but the code is fail-open and the race is device-dependent.

**Remediation:** Represent settings initialization explicitly (`Loading`, `Disabled`, `Enabled`) and render no financial content until resolved. Apply `FLAG_SECURE` before `setContent()` or conservatively while the lock state is unknown; clear it only after a definitive disabled state.

**Regression test:** Delay DataStore reads and capture every startup frame. Assert no app content is composed and `FLAG_SECURE` remains set until a disabled state is confirmed.

### COD-SEC-09 — Blank or weak backup passphrases provide little confidentiality

**Severity:** Low  
**CWE:** CWE-521 (Weak Password Requirements), CWE-312 (Cleartext Storage of Sensitive Information)  
**Affected code:** `ui/settings/SettingsScreen.kt:209-242,445-525`, `data/repository/BackupRepositoryImpl.kt:56-103`, `data/backup/BackupCrypto.kt:94-101`

A blank passphrase intentionally exports all financial data as readable JSON, and the UI describes the passphrase only as optional without a clear plaintext warning. Non-empty passphrases have no minimum strength. Because an encrypted backup is portable and the KDF parameters are stored with it, attackers can run an offline dictionary attack. The 120,000-iteration work factor is below current OWASP PBKDF2-HMAC-SHA256 guidance.

**Remediation:** Make encryption the default, require explicit acknowledgement before plaintext export, explain that the chosen provider may sync the file, and enforce/encourage a strong passphrase with confirmation. Benchmark and version a stronger KDF configuration. Do not silently change existing backup parameters without retaining import compatibility.

**Regression test:** Verify plaintext export always requires a specific warning/confirmation and encrypted export rejects blank, trivially short, and mismatched passphrases according to the chosen policy.

### COD-SEC-10 — PINs and backup passphrases persist in immutable strings

**Severity:** Low  
**CWE:** CWE-316 (Cleartext Storage of Sensitive Information in Memory)  
**Affected code:** `ui/settings/SettingsScreen.kt:62-66,305-443,445-525`, `ui/lock/LockViewModel.kt:38,114`, `data/repository/SettingsRepositoryImpl.kt:53-70`, `domain/repository/BackupRepository.kt:11-22`

Although crypto boundaries use and clear `CharArray`, secrets originate and travel through Compose `String` state. `SettingsRepositoryImpl` converts a PIN back to an immutable `String` for validation, and `LockViewModel` builds the entered PIN in `StringBuilder` then calls `toString()`. Clearing `StringBuilder` length does not guarantee its backing buffer is overwritten. Backup passphrases remain `String?` through UI, ViewModel, use case, and repository. Backup plaintext byte arrays/strings are also not cleared after encryption/decryption.

**Impact:** Heap dumps, debugger/instrumentation access, or memory forensics may retain PIN/passphrase copies longer than intended. An attacker capable of this generally has a strong local foothold, so severity is Low.

**Remediation:** Avoid creating extra secret copies; validate PIN characters directly on `CharArray`; use a wipeable input abstraction where Compose permits; clear temporary plaintext/key buffers in `finally`; and document unavoidable immutable UI copies. This is defense in depth, not a substitute for sandbox/Keystore controls.

### COD-SEC-11 — Weak biometrics are accepted for the finance-app gate

**Severity:** Low  
**CWE:** CWE-308 (Use of Single-factor Authentication) / assurance downgrade  
**Affected code:** `ui/lock/LockScreen.kt:59-68,75-100`

The biometric prompt allows `BIOMETRIC_STRONG or BIOMETRIC_WEAK`. Android Class 2/weak biometrics have lower spoof-resistance than Class 3. This may be an intentional convenience tradeoff, but enabling biometric access can silently lower assurance below the six-digit PIN depending on the device's enrolled modality.

**Remediation:** Prefer `BIOMETRIC_STRONG`; optionally allow device credential as an explicit recovery/fallback policy. Clearly disclose if weak biometrics remain supported. Re-check capability when the setting is enabled, not only when showing the lock screen.

**Regression test:** Cover devices/emulators with weak-only, strong, no enrolled biometric, lockout, enrollment change, and device-credential fallback states.

### COD-SEC-12 — Gradle distribution integrity is not pinned

**Severity:** Low  
**CWE:** CWE-494 (Download of Code Without Integrity Check)  
**Affected code:** `gradle/wrapper/gradle-wrapper.properties:1-7`, repository build configuration

The wrapper uses HTTPS and validates the URL, but `distributionSha256Sum` is absent. There is also no Gradle dependency-verification metadata in the repository. A compromised download path/cache or artifact substitution would execute code during developer/CI builds.

**Remediation:** Add the official Gradle 8.11.1 distribution checksum, validate `gradle-wrapper.jar` in CI, and enable Gradle dependency verification with reviewed checksums/signatures. Treat wrapper, repository, plugin, and verification-metadata changes as security-sensitive review items.

**Regression test:** Corrupt a cached distribution/dependency in an isolated CI test and confirm verification fails before code executes.

References: [Gradle security best practices](https://docs.gradle.org/current/userguide/best_practices_security.html), [Gradle Wrapper verification](https://docs.gradle.org/current/userguide/wrapper.html#sec:verification).

## Security observations and accepted residual risks

### OBS-01 — Room database is plaintext at rest

`FinanceDatabase.build()` uses normal Room/SQLite without SQLCipher. Financial records are therefore readable after a successful root/debug/filesystem extraction. Android sandboxing, device file-based encryption, `allowBackup="false"`, and explicit backup exclusions substantially reduce ordinary exposure. The optional app PIN is a UI gate and should not be represented as database encryption. If the product threat model expands to rooted devices, forensic acquisition, or shared enterprise devices, use a carefully designed Keystore-backed database-encryption approach and plan key loss/recovery.

### OBS-02 — Security Crypto is deprecated and initialization has no recovery path

`EncryptedSharedPreferences` and `MasterKey` are deprecated in stable Security Crypto 1.1.0. `PinStore` constructs them eagerly; Keystore invalidation or corrupted encrypted preferences can crash app initialization or make every PIN fail. The PIN verifier and `lockEnabled` flag are stored in separate systems and changed through asynchronous preference writes, so an interrupted setup can theoretically leave the lock enabled without a usable verifier. Migrate to a maintained direct-Keystore design and make lock setup a recoverable, consistency-checked state transition.

Reference: [EncryptedSharedPreferences API deprecation and backup warning](https://developer.android.com/reference/androidx/security/crypto/EncryptedSharedPreferences).

### OBS-03 — Encrypted backup metadata is not authenticated as AAD

AES-GCM authenticates the serialized data payload, but outer `schemaVersion`, `appVersion`, `exportedAt`, `currency`, algorithm labels, and tag size are not supplied as additional authenticated data. Several are ignored after parsing. This currently has limited impact because the app uses fixed crypto primitives and validates payload content, but binding canonical envelope metadata as AAD would make the format less ambiguous and tamper-evident.

### OBS-04 — Erase-all does not re-authenticate

Typing `DELETE` is the only requirement for erasing data. Anyone holding an already unlocked session can destroy the local database. This is specification-compliant and does not expose confidentiality, but requiring PIN/device credential when the lock is enabled would improve destructive-action integrity.

### OBS-05 — Debug and release merged manifests differ materially

The debug APK contains exported Compose preview/tooling activities and is debuggable. The release merged manifest does not contain those activities. It does contain the exported AndroidX `ProfileInstallReceiver`, protected by the privileged `android.permission.DUMP` permission, so an ordinary third-party app cannot invoke it. The source-only manifest test does not catch transitive permissions/components; CI should inspect the packaged release manifest rather than assuming the source manifest is the final permission set.

### OBS-06 — Exception handling catches cancellation and fatal errors

Many repositories catch `Throwable`, including backup decode/decrypt/import. This captures `CancellationException` and fatal VM errors such as `OutOfMemoryError` as ordinary domain failures. Preserve coroutine cancellation and generally catch `Exception` or narrower expected failures. This improves availability and makes timeout/cancellation controls meaningful.

### OBS-07 — No hard-coded credential was found

Pattern searches found no API key, token, private-key block, keystore, `.env`, or `local.properties` in the working tree or matching sensitive filenames in Git history. `.gitignore` correctly excludes Android signing/local configuration patterns. This is evidence from pattern-based inspection, not a guarantee that arbitrary prose or binary blobs contain no secret.

### OBS-08 — Targeted advisory checks were clean, but dependency freshness is poor

`npm audit --json` reported zero advisories for the locked documentation dependency. OSV query-batch returned no advisories for the exact security-sensitive versions `tink-android:1.8.0`, `gson:2.8.9`, `security-crypto:1.1.0-alpha06`, and `marked:16.4.2`. GitHub's reviewed advisory confirms Gson 2.8.9 is the patched boundary for CVE-2022-25647. Android lint nevertheless reports many old dependencies; stale libraries increase future exposure and already contribute to the R8 failure. Adopt automated update/advisory monitoring and test upgrades incrementally.

Reference: [GitHub Advisory GHSA-4jrv-ppp4-jm57](https://github.com/advisories/GHSA-4jrv-ppp4-jm57).

## Positive controls observed

- The release merged manifest has no `INTERNET`, cleartext-network, broad storage, camera, microphone, contacts, location, or account permission.
- The only application-owned exported activity is the launcher and it consumes no attacker-controlled extras/deep links. AndroidX's other release components are non-exported or protected by `DUMP`.
- Storage Access Framework contracts avoid broad storage permission and make import/export user-mediated.
- Android backup is disabled and both legacy and Android 12+ rules exclude every database and the PIN encrypted preferences from cloud backup/device transfer.
- Room DAO queries are parameterized; no raw SQL string construction, WebView, JavaScript bridge, dynamic code loading, native app code, object deserialization, or command execution was found in the Android application.
- Foreign keys, unique indexes, and Room transactions provide useful persistence integrity. Replace/merge validation occurs before mutation and import writes are transactional.
- PIN verifiers use per-PIN random 16-byte salts, PBKDF2-HMAC-SHA256, a 256-bit output, encrypted preference storage, and constant-time comparison.
- Encrypted backups use fresh random 16-byte salts, 12-byte IVs, AES-256-GCM, and a 128-bit authentication tag.
- Key, salt, IV, hash, and selected `CharArray` buffers are cleared in several crypto paths.
- `FLAG_SECURE` is enabled after the persisted lock state resolves true and the app re-locks after more than 60 seconds in the background.
- Release configuration intends to enable R8/resource shrinking and strip Android logging calls; no sensitive logging call was found in `app/src/main`.
- The 50 MB import cap, strict JSON mode, schema ceiling, date/category validation, foreign-key checks, and atomic import are meaningful protections even though more bounds are required.
- Erase operations are transactional and backup replacement deletes tables in foreign-key-safe order.

## Verification performed

| Check | Result |
|---|---|
| `:app:testDebugUnitTest` | Passed: 29 tests, 0 failures/errors. |
| `:app:lintDebug` | Passed with warnings, no lint errors. Warnings were predominantly dependency freshness, resource, and localization issues. |
| `:app:assembleDebug` | Passed; produced a 21 MB debuggable APK. |
| `:app:assembleRelease` | **Failed** at `minifyReleaseWithR8` due to missing Error Prone annotation classes referenced by Tink. |
| Debug APK permission dump | `USE_BIOMETRIC`, transitive `USE_FINGERPRINT`, and an app-signature dynamic-receiver permission; no `INTERNET`. |
| Release merged manifest | `allowBackup=false`; only launcher plus `DUMP`-protected profile receiver exported; Room/startup components non-exported; no `INTERNET`. |
| `npm audit --json` | 0 known vulnerabilities. |
| Targeted OSV query | No entries for the four exact security-sensitive Maven/npm package versions queried. |
| Secret/file scan | No credential/private-key pattern or sensitive key/config file found. |
| Preview-server bind validation | Attempted `0.0.0.0:4181`, confirming non-loopback default. |
| Preview-server containment validation | Encoded traversal to a prefix-collision sibling passed `startsWith(repoRoot)`. |

The review did not install the app on a physical device, test biometric hardware/OEM behavior, perform rooted-device extraction, fuzz with a dedicated coverage-guided harness, or run a complete commercial SCA database across every transitive artifact. The failed release build prevented final release-APK inspection.

## Security test gaps

The present tests cover budget arithmetic, month helpers, one cooldown calculation, and a source-manifest string check. Security-critical missing coverage includes:

1. PIN store setup/verify/change/clear, Unicode input, interrupted writes, Keystore invalidation, corrupted preference recovery, and cross-process cooldown persistence.
2. A lock-gate UI/instrumentation test proving no financial composition or screenshot-capable frame exists before unlock.
3. Biometric strong/weak/no-enrollment/lockout/enrollment-change behavior.
4. Backup encrypted/plain round-trips, wrong passphrase, GCM tamper, envelope algorithm/length/iteration bounds, large/cancelled streams, count limits, duplicate identifiers, enum mismatch, and integer overflow.
5. Post-import smoke tests for Dashboard, Transactions, Budgets, Reports, and re-export.
6. Merged release manifest/APK permission and exported-component assertions.
7. Release R8 build/install/startup tests and verification that serialization/Hilt/Room/Keystore paths survive shrinking.
8. Documentation server loopback, allowlist, traversal, symlink, dotfile, header, and offline-asset tests.

## Prioritized remediation plan

### Before any release or external preview use

1. Fix COD-SEC-03 and make a minified release build/install test mandatory in CI.
2. Fix COD-SEC-01 and COD-SEC-02 before anyone runs the documentation preview on an untrusted network.
3. Fix COD-SEC-05 so the app cannot irrecoverably lock users out with accepted PIN input.
4. Add KDF/size/count/domain/overflow validation for COD-SEC-06 and COD-SEC-07 before treating arbitrary backup files as supported.

### Next hardening iteration

5. Persist and unify throttling for all PIN verification paths; benchmark/version stronger KDF parameters (COD-SEC-04).
6. Make startup lock resolution fail closed and apply `FLAG_SECURE` before sensitive composition (COD-SEC-08).
7. Improve backup passphrase UX/policy and memory hygiene (COD-SEC-09 and COD-SEC-10).
8. Decide and document the biometric assurance policy (COD-SEC-11).
9. Pin Gradle/dependency integrity and automate advisory/update monitoring (COD-SEC-12, OBS-08).

### Product/security decisions to document

10. State plainly that the app lock does not encrypt Room data or defend against root/instrumentation (OBS-01).
11. Define recovery behavior for Keystore/PIN-state loss and destructive-operation re-authentication (OBS-02, OBS-04).
12. Define maximum supported backup size, record counts, monetary value, identifier length, passphrase length, and KDF migration policy as part of the backup schema contract.
