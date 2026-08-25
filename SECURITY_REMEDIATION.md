# Security Remediation Status

**Updated:** 2026-08-25  
**Branch:** `codex/security-hardening`  
**Pull request:** [#1 — Security hardening](https://github.com/yanpaingkyaw/finance-app-mobile/pull/1)  
**Reviews reconciled:** OxAlpha Max LLM, Codex GPT Sol Extra High, and Cursor PR review

## Status

All confirmed, actionable exploit paths reported by the two source reviews and the subsequent Cursor review have been addressed. The table below records the implementation rather than rewriting the historical reviews; their original severity and evidence remain useful as the pre-remediation baseline.

Some broader recommendations remain explicit product or migration decisions, not hidden claims of completion. These include database encryption, migration away from deprecated AndroidX Security Crypto, a future Argon2id backup format, explicit plaintext-export UX, and full Gradle dependency-verification metadata.

## Codex finding remediation matrix

| Finding | Original severity | Status | Implemented remediation | Commit(s) |
|---|---:|---|---|---|
| COD-SEC-01 — documentation preview exposure | Medium | Fixed | Preview binds only to `127.0.0.1`, serves the generated specification only, rejects traversal and unsupported methods, and sends CSP/security headers. | `19a73d6` |
| COD-SEC-02 — remote documentation JavaScript | Medium | Fixed | Removed runtime CDN/Mermaid execution and regenerated the self-contained documentation artifact. | `19a73d6`, `aebeca2` |
| COD-SEC-03 — minified release build failure | Medium | Fixed; migration remains | Added narrow R8 rules for Tink's compile-time annotations. The minified release now builds. Migration from deprecated Security Crypto remains a separate design change. | `19a73d6` |
| COD-SEC-04 — restartable PIN throttling | Medium | Fixed | Failed-attempt and cooldown state is encrypted and persistent, bounded against clock rollback, and shared by unlock and sensitive settings re-authentication. | `369636c`, `1a6ba40` |
| COD-SEC-05 — Unicode PIN lockout | Medium | Fixed | PIN policy is ASCII-only throughout setup, validation, and entry. | `369636c` |
| COD-SEC-06 — backup resource exhaustion | Medium | Fixed; device test remains | Schema-v1 KDF parameters are exact-allowlisted before derivation; encoded fields, decrypted size, records, strings, and passphrases are bounded; merge queries are preloaded; cancellation is preserved. Near-limit low-memory device behavior still warrants instrumentation. | `0cdb7e7`, `6cb0fa7` |
| COD-SEC-07 — missing import invariants/overflow bounds | Medium | Fixed | Added strict enum, type/reference, date, timestamp, identifier, duplicate, money, aggregate, category-collision, month-collision, and global budget-item-ID checks before transactional persistence. | `0cdb7e7`, `4417d19`, `6cb0fa7` |
| COD-SEC-08 — fail-open startup | Low | Fixed | Startup waits for authoritative PIN and settings state, renders no financial content while unresolved, repairs inconsistent flags, and remains fail closed. | `369636c`, `1a6ba40`, `f125c0f` |
| COD-SEC-09 — weak backup passphrases | Low | Risk reduced; UX decision remains | New encrypted exports require a nonblank passphrase of at least 12 characters; legacy encrypted imports remain readable. Plaintext export remains an intentional option and still needs an explicit UI acknowledgement if product policy requires it. | `0cdb7e7` |
| COD-SEC-10 — immutable secret copies | Low | Defense-in-depth improved | Lock entry uses direct `CharArray` handling and crypto plaintext/key buffers are cleared. Compose text fields still necessarily create some immutable UI strings. | `369636c`, `0cdb7e7` |
| COD-SEC-11 — weak biometric acceptance | Low | Fixed | The gate now permits strong biometrics only; enabling biometrics requires current-PIN re-authentication under the shared throttle. | `369636c`, `1a6ba40` |
| COD-SEC-12 — Gradle distribution integrity | Low | Fixed for wrapper; broader verification remains | Pinned the official Gradle 8.11.1 distribution SHA-256 and added an immutable-SHA-pinned official wrapper-validation workflow. Full dependency verification metadata is a separate supply-chain enhancement. | `19a73d6`, `aebeca2` |

## OxAlpha overlap

Every substantive OxAlpha finding is covered by the implementation above.

| OxAlpha finding | Corresponding Codex finding | Status |
|---|---|---|
| HIGH-1 — unbounded PBKDF2 iterations | COD-SEC-06 | Fixed |
| MEDIUM-1 — transaction type not validated | COD-SEC-07 | Fixed |
| MEDIUM-2 — memory-only brute-force state | COD-SEC-04 | Fixed |
| MEDIUM-3 — imported amount overflow | COD-SEC-07 | Fixed |
| LOW-1 — unlocked cold-start flash | COD-SEC-08 | Fixed |
| LOW-2 — weak biometrics | COD-SEC-11 | Fixed |
| LOW-3 — passphrases transit as `String` | COD-SEC-10 | Defense-in-depth improved; unavoidable UI copies documented |

## Cursor PR review follow-up

All actionable Cursor comments and the validator follow-up were addressed:

- cancellation now propagates through inner and outer backup-import paths;
- the generated specification's theme handler no longer calls removed diagram code, with a DOM-level regression test;
- duplicate category natural keys and global budget-item ID collisions are rejected;
- backup validation and persistence share one strict date parser;
- stored PIN presence is authoritative even when settings flags are stale;
- biometric enablement requires throttled current-PIN verification;
- category/month merge collisions fail closed unless their natural identities match;
- settings repository code rethrows cancellation and fatal errors;
- PIN-presence publication is synchronous after secure-store mutation, closing the same-process stale-state race; and
- the Gradle wrapper JAR is checked by the official validation action.

## Verification evidence

The integrated branch was verified after the final remediation:

- Android unit tests: **75 passed**, 0 failed, 0 skipped;
- Android lint: `:app:lintDebug` passed;
- debug build: `:app:assembleDebug` passed;
- minified release/R8 build: `:app:assembleRelease` passed;
- documentation tests: **2 passed** (preview-server containment and the actual theme-button handler);
- specification generation: `npm run build:spec` passed with all internal links resolved;
- GitHub Gradle Wrapper Validation: passed; and
- independent exploit-focused validation: no blocking bypass confirmed.

## Accepted residual risks and future work

These items are deliberately visible so “fixed” is not confused with “zero risk”:

1. **Room data is plaintext inside the app sandbox.** The app PIN is a local UI gate, not database encryption. Android sandboxing, file-based encryption, disabled Android backup, and explicit exclusions remain the protection model.
2. **AndroidX Security Crypto is deprecated.** A direct Android Keystore migration needs a versioned, recoverable data-migration design and was not bundled into this focused hardening PR.
3. **PBKDF2 remains the schema-v1 backup KDF for compatibility.** The dangerous attacker-controlled work factor is removed by exact parameter allowlisting. Argon2id is the preferred candidate for a future versioned format after selecting a vetted Android implementation and benchmarking memory, time, parallelism, and low-memory behavior. Existing PBKDF2 backups must remain importable.
4. **Plaintext export remains supported.** Encrypted exports enforce the new passphrase policy, but the UI does not yet require a separate plaintext-export acknowledgement.
5. **The six-digit PIN is intentionally an online-throttled local control.** It is not a high-entropy encryption key and does not defend against root, instrumentation, or filesystem acquisition.
6. **Near-limit imports remain worth device testing.** Input is bounded, but instrumentation on low-memory Android devices should confirm product-acceptable behavior near the configured limits.
7. **Wrapper validation is advisory until branch protection requires it.** The workflow passes, but repository settings must mark it as a required check to make it a merge gate.

