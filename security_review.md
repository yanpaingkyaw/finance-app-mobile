# Security Review — Mini Finance Tracker (Android)

> **Remediation update — 2026-08-25:** All seven substantive findings in this historical review are covered by the fixes in [pull request #1](https://github.com/yanpaingkyaw/finance-app-mobile/pull/1). See [`SECURITY_REMEDIATION.md`](SECURITY_REMEDIATION.md) for the exact cross-review mapping, tests, and remaining design decisions. The original OxAlpha assessment below is preserved unchanged as the pre-remediation baseline.

**Scope:** Full source tree of `app/` (`com.ypk.financetracker`), manifest, Gradle config, backup rules.
**Date:** 2026-08-23
**Reviewer:** ox-alpha (automated deep inspection)
**Overall assessment:** Strong security posture for an offline-first v1. No network attack surface, disciplined crypto primitives and memory hygiene. Main gaps are input validation on the import path and non-persistent lock brute-force protection.

---

## 1. Architecture & Attack Surface

| Aspect | Finding |
|---|---|
| Permissions | Only `android.permission.USE_BIOMETRIC` (`AndroidManifest.xml:4`). No `INTERNET`, no storage. |
| Components | Single activity (`MainActivity`, `exported=true` as launcher). No services/receivers/providers. |
| Network | None. Enforced by unit test `ManifestPermissionTest.kt`. |
| IPC | None beyond SAF file URIs chosen by the user via system picker. |

**Verdict:** Minimal attack surface. The primary untrusted-input boundary is **backup file import**.

---

## 2. What Is Done Well

### PIN storage (`data/security/PinStore.kt`)
- PBKDF2-HMAC-SHA256, 120,000 iterations, random 16-byte salt per PIN (`PinStore.kt:45-58,93-101`).
- Constant-time hash comparison (`PinStore.kt:103-110`).
- `CharArray` PINs, salts, and hashes zeroed after use in `finally` blocks (`PinStore.kt:53-57,76-83`).
- Stored in EncryptedSharedPreferences with AES256-SIV keys / AES256-GCM values, master key in Android Keystore (`PinStore.kt:26-35`).

### Backup encryption (`data/backup/BackupCrypto.kt`)
- AES-256-GCM with fresh `SecureRandom` 12-byte IV per export — no IV reuse (`BackupCrypto.kt:20-21`).
- PBKDF2 key derivation; passphrase CharArray and derived key zeroed (`BackupCrypto.kt:37-42,64-70`).

### System backup hygiene
- `allowBackup="false"` + explicit exclusion of the Room database and `pin_store` from cloud backup and device transfer (`res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`).
- Encrypted prefs excluded so a restored PIN hash can't pair with a fresh device keystore (which would be useless anyway) — defense in depth.

### Import hardening (`data/repository/BackupRepositoryImpl.kt`)
- Read capped at 50 MB before parsing (`BackupRepositoryImpl.kt:464-483`, checked at `120`).
- Schema version gate rejects newer formats (`132-134`).
- Entire document validated **before** any DB mutation; writes happen in a single Room transaction (`144-154`).
- Merge mode remaps IDs safely by `(name, type)` natural key; uses `INSERT OR IGNORE` against unique indices.

### Destructive operations
- Erase-all requires typing exactly "DELETE" (`ui/settings/SettingsViewModel.kt:294`).
- Disabling or changing the PIN requires verifying the current PIN first (`SettingsViewModel.kt:181-195,197-231`).

### Screen / session
- `FLAG_SECURE` set whenever lock is enabled — blocks screenshots and recents thumbnails (`MainActivity.kt:50-57`).
- Auto-relock when app was backgrounded >60 s (`MainActivity.kt:79-91`); relocks immediately on cold start.
- Escalating cooldown on wrong PINs, never wipes data (per FR-L-6): 30 s doubling, capped at 15 min (`LockViewModel.kt:178-182`).

### Build config
- Release: `minifyEnabled` + `shrinkResources` (`app/build.gradle.kts:29-36`). `debuggable` defaults to false for release.
- No logging of sensitive data anywhere in `app/src/main` (verified by grep for `Log.` / `println` / `printStackTrace`).

---

## 3. Findings

### 🔴 HIGH-1 — Unbounded PBKDF2 iteration count from untrusted backup (DoS)
**File:** `data/repository/BackupRepositoryImpl.kt:230-241`
`resolveData()` forwards `kdf.iterations` verbatim from the imported JSON into `PBEKeySpec`. A crafted backup declaring e.g. `"iterations": 2000000000` makes decryption spin effectively forever inside the coroutine (UI shows busy, battery/CPU drained). There is no lower bound either (iterations = 1 weakens KDF if a user restores such a file).

**Recommendation:** Reject files whose `kdf.iterations` falls outside `[60_000, 600_000]` (or clamp), and validate before calling `crypto.decrypt`.

### 🟠 MEDIUM-1 — Transaction `type` not validated on import → persistent crash
**Files:** `data/repository/BackupRepositoryImpl.kt:250-259` (validation), `data/repository/Mappers.kt:23` (consumer)
`validateData()` checks category `type ∈ {INCOME, EXPENSE}` but never checks `transaction.type`. A row like `"type": "FOO"` imports cleanly, then `CategoryType.valueOf(t.type)` throws `IllegalArgumentException` during UI mapping — every subsequent visit to Transactions/Dashboard crashes until data is erased.

**Recommendation:** Validate `t.type == "INCOME" || t.type == "EXPENSE"` in `validateData()`.

### 🟠 MEDIUM-2 — Brute-force counter and cooldown are memory-only
**File:** `ui/lock/LockViewModel.kt:44-45,138-157`
`consecutiveFailures` and the running cooldown live in the ViewModel/process. Killing and relaunching the app resets both. The PIN is fixed 6 digits (10⁶ keyspace); at ~100 ms per PBKDF2 verification, full enumeration ≈ 28 device-hours ignoring cooldowns — feasible for a determined attacker with physical access.

**Recommendation:** Persist failure count + cooldown-until timestamp in DataStore; read them when `LockViewModel` initializes.

### 🟠 MEDIUM-3 — No upper bound on imported amounts (Long overflow)
**File:** `data/repository/BackupRepositoryImpl.kt:252`
Validation requires `amountMinor > 0` but accepts `Long.MAX_VALUE`. Several large rows make domain sums overflow to negative totals, silently corrupting budgets, reports, and carryover math.

**Recommendation:** Cap imported amounts to a sane maximum (e.g. ≤ 10¹² minor units) in `validateData()`.

### 🟡 LOW-1 — Unlocked flash at cold start
**File:** `MainActivity.kt:41-43`
`lockEnabled` is collected with `initialValue = false`, so until DataStore emits, `LockGatedContent` renders `AppNavHost` unlocked and FLAG_SECURE is unset. The window is short but real (task-switcher snapshot / shoulder surf on slow storage).

**Recommendation:** Default to locked (initial value `true`) and clear once settings load proves otherwise.

### 🟡 LOW-2 — Weak biometrics accepted
**File:** `ui/lock/LockScreen.kt:63-68,92`
Authenticators are `BIOMETRIC_STRONG or BIOMETRIC_WEAK`; Class-2 face unlock can bypass the 6-digit PIN. For a finance app consider STRONG-only, or document the tradeoff explicitly in the spec.

### 🟡 LOW-3 — Passphrases transit as `String`
**Files:** `domain/repository/BackupRepository.kt`, `BackupRepositoryImpl.kt:56-58`, Settings export/import dialogs
Export/import passphrases are `String?` end-to-end and cannot be zeroed (the repo converts to CharArray only at the crypto boundary). Heap-lifetime exposure only — notable given how rigorously CharArrays are handled elsewhere.

**Recommendation:** Thread CharArray through use cases and UI state if practical; otherwise accept and document.

### ℹ️ INFO

| # | Note | Reference |
|---|---|---|
| I-1 | Room database is plaintext at rest (no SQLCipher). Rooted-device risk; mitigated by cloud-backup exclusions and no network. Accepted tradeoff per spec. | `di/DatabaseModule.kt` |
| I-2 | AES-GCM ciphertext carries no AAD binding envelope metadata (schemaVersion, currency). Field-swap tampering undetected; low impact since payload validates afterward. | `BackupCrypto.kt:24-30` |
| I-3 | `readUriCapped` signals overflow by returning a zero-filled 51 200 KB array instead of null — works only because the caller checks size, but allocates 50 MB needlessly and is fragile. | `BackupRepositoryImpl.kt:474-476` |
| I-4 | Erase-all does not require the lock PIN (typed "DELETE" suffices). Spec-compliant, but anyone holding an unlocked phone can destroy data. Consider requiring PIN when enabled. | `SettingsViewModel.kt:293-307` |
| I-5 | Cooldown timer runs on `viewModelScope.delay`; leaving LockScreen composition or process death cancels it (related to MEDIUM-2). | `LockViewModel.kt:144-157` |
| I-6 | PIN policy (6 digits, numeric-only) enforced in ViewModel, not domain Validators — consistent today, but easy to diverge later. | `SettingsViewModel.kt:156` |

---

## 4. Priority Remediation Order

1. **HIGH-1** — Clamp/validate `kdf.iterations` before decrypt (small fix, prevents worst DoS).
2. **MEDIUM-1** — Validate transaction type enum on import (prevents persistent post-restore crash).
3. **MEDIUM-2** — Persist failure counter/cooldown deadline across restarts.
4. **MEDIUM-3** — Upper-bound imported amounts.
5. LOW-1..3 as convenient follow-ups.

## 5. Test Coverage Gaps (security-relevant)

No automated tests exist for:
- Backup round-trip with wrong passphrase / tampered payloads / oversized iteration counts.
- Import validation edge cases (bad type enums, duplicate natural keys, overflow amounts).
- PinStore under Robolectric (hash format, constant-time path).

Adding these would lock in the fixes above.
