# Mini Finance Tracker (Android)

Offline-first personal budgeting app with a monthly carryover pool. Built from [`SPEC.md`](SPEC.md).

## Stack

- Kotlin · Jetpack Compose · Material 3
- Room (SQLite) · Hilt · DataStore · EncryptedSharedPreferences
- No network — manifest declares no `INTERNET` permission

## Open in Android Studio

1. Open this folder as an Android Studio project.
2. Let Gradle sync (JDK 17+, Android SDK 36).
3. Run the `app` configuration on an emulator or device (`minSdk 26`).

## CLI

```bash
# Debug APK
./gradlew :app:assembleDebug

# Unit tests (domain BudgetMath, manifest guard, etc.)
./gradlew :app:testDebugUnitTest
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`

## Features

- Transactions, categories, monthly budgets, carryover pool
- Dashboard health (Good / Watch / Action)
- Reports with budget-vs-actual charts
- Optional PIN / biometric lock
- JSON backup export/import (optional passphrase encryption)
- Light / dark / system themes

## Security

The completed security-hardening work, review-to-fix mapping, verification evidence, and explicitly accepted residual risks are documented in [`SECURITY_REMEDIATION.md`](SECURITY_REMEDIATION.md). The implementation is tracked in [pull request #1](https://github.com/yanpaingkyaw/finance-app-mobile/pull/1).

## Package layout

```
app/src/main/java/com/ypk/financetracker/
  domain/     # pure Kotlin — BudgetMath, use cases, models
  data/       # Room, repositories, backup, PIN store
  ui/         # Compose screens
  di/         # Hilt modules
```
