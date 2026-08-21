# Mini Finance Tracker — Android (Offline-First) Specification

**Document version:** 1.0
**Status:** Approved for implementation
**Target:** Native Android app, on-device storage only, no backend
**Reference implementation:** [`yanpaingkyaw/finance-tracker-app`](https://github.com/yanpaingkyaw/finance-tracker-app) (React + Vite web client, Express + Prisma + Neon Postgres API)

---

## 1. Overview

Mini Finance Tracker is a personal budgeting app built around one distinctive idea: a **monthly carryover pool**. Money you did not spend in a category last month becomes a shared pool this month that automatically absorbs overspending in any category. The result is a budget that flexes with real life instead of showing red the moment one category goes over.

This document specifies an Android rewrite of that product. The feature set is preserved exactly; the architecture is fundamentally different.

### 1.1 What changes from the reference app

The reference app is a three-tier web application: a React SPA talks over HTTP to an Express API, which persists to Neon Postgres via Prisma. Authentication is email/password with bcrypt hashing and JWT bearer tokens, and every database query is scoped by `userId` to isolate users sharing the same database.

> **Correction to the original brief:** the reference repository does not use Supabase. It uses Neon Postgres accessed through Prisma from a custom Express API. The goal of removing the remote database and server still applies identically.

The Android app collapses all three tiers into a single process on the device:

| Concern | Reference (web) | Android (this spec) |
|---|---|---|
| UI | React + Vite + Tailwind | Jetpack Compose + Material 3 |
| Transport | HTTP + JSON over `fetch` | Direct in-process function calls |
| Business logic | Express services on the server | Kotlin domain layer in the app |
| Persistence | Neon Postgres via Prisma | Room (SQLite) in app-private storage |
| Identity | Email/password, bcrypt, JWT, `userId` on every row | Single local profile, optional PIN/biometric app lock, no `userId` column |
| Multi-device sync | Implicit via shared database | None; manual JSON export/import |
| Network | Required | **None** — the app declares no `INTERNET` permission |

### 1.2 Why these choices

Removing the server removes the reason accounts existed. There is no shared database, so there is nobody to isolate the user's data from at the query level; the Android sandbox already does that at the OS level. A password checked entirely offline against a local hash offers little real protection because an attacker with the device can read the database file directly. What genuinely helps is an OS-backed lock, so email/password is replaced by an **optional PIN or biometric app lock**.

Removing the server also removes the safety net of a hosted database. Data now lives in exactly one place, so **manual encrypted JSON export/import** is a first-class v1 feature rather than a nice-to-have.

---

## 2. Goals

1. Reproduce every user-facing capability of the reference web app: transactions, categories, monthly budgets, the carryover pool, the budget-health dashboard, and monthly reports.
2. Preserve the budget and carryover arithmetic **exactly**, so numbers computed by the Android app match the web app given identical input.
3. Work fully offline, permanently. No network calls, no accounts, no telemetry.
4. Keep all data in app-private storage that no other app can read.
5. Give the user a reliable way to back up and restore their data.
6. Ship a codebase an AI coding agent or a solo developer can build and extend, with the money-critical logic covered by tests.

## 3. Non-goals

These are explicitly **out of scope for v1** and must not be built speculatively:

- Cloud sync, accounts, or any server component.
- Multi-currency. The app is MMK-only, matching the reference.
- Multiple local profiles on one device (see [Open Questions](#17-open-questions)).
- Recurring or scheduled transactions.
- Savings goals, debt tracking, or net-worth tracking.
- Receipt photos, OCR, or bank/SMS transaction import.
- Widgets, notifications, or reminders.
- iOS or web builds.
- Any AI, LLM, or speech feature. The product has no AI surface; see [§13](#13-ai-workflow).

---

## 4. User stories

Written from the perspective of a single device owner tracking personal finances.

### 4.1 Onboarding and access

- **US-01** — As a first-time user, I want the app to open straight into a usable dashboard with sensible default categories, so I can record my first transaction without any setup.
- **US-02** — As a privacy-conscious user, I want to optionally require a PIN or my fingerprint to open the app, so someone holding my unlocked phone cannot browse my finances.
- **US-03** — As a user who set a PIN, I want to unlock with biometrics when available and fall back to the PIN when it fails, so unlocking is fast but never blocks me out.

### 4.2 Transactions

- **US-04** — As a user, I want to add an income or expense with an amount, category, date, and optional note, so my records reflect what actually happened.
- **US-05** — As a user, I want the transaction's income/expense nature to follow the category I picked, so I cannot accidentally file salary as an expense.
- **US-06** — As a user, I want to filter transactions by month, so I can review a specific period.
- **US-07** — As a user, I want to edit or delete a transaction, with a confirmation before deletion, so mistakes are recoverable and accidents are prevented.

### 4.3 Categories

- **US-08** — As a user, I want a starter set of income and expense categories, so the app is useful immediately.
- **US-09** — As a user, I want to create, rename, and re-type my own categories, so the app matches how I think about my money.
- **US-10** — As a user, I want the app to refuse to delete a category that transactions or budgets still reference, and to tell me why, so my history never breaks.

### 4.4 Budgets and carryover

- **US-11** — As a user, I want to set a planned monthly amount per expense category, so I have a target to measure against.
- **US-12** — As a user, I want each new month to inherit last month's plan automatically, so I do not re-enter the same numbers every month.
- **US-13** — As a user, I want money I did not spend last month to become a pool that absorbs this month's overspending, so one bad category does not make the whole month look like a failure.
- **US-14** — As a user, I want to see how much of the pool has been consumed and how much real deficit remains after the pool is applied, so I know whether I actually have a problem.
- **US-15** — As a user, I want to close a month, so the plan and pool roll forward deliberately rather than by accident.

### 4.5 Insight

- **US-16** — As a user, I want a dashboard showing what is left this month, my overall budget health, the categories closest to trouble, and my latest transactions, so one screen tells me where I stand.
- **US-17** — As a user, I want a report over a month range with income, expense, net, planned, spent, and deficit per month plus per-category totals, so I can see trends.
- **US-18** — As a user, I want budget-versus-actual bar charts by month and by category, so trends are visible at a glance.

### 4.6 Data ownership

- **US-19** — As a user, I want to export all my data to a single file I control, so I am protected against losing or replacing my phone.
- **US-20** — As a user, I want to import a previously exported file, so I can restore or migrate my history.
- **US-21** — As a user, I want to wipe all app data deliberately, so I can start over or hand the device on safely.

---

## 5. Functional requirements

Requirements are numbered `FR-<area>-<n>` and are testable. Rules marked **[parity]** replicate reference-app behaviour exactly and must not be "improved" without an explicit decision, because they affect computed money values.

### 5.1 Money and dates

- **FR-M-1** — All monetary values are stored as `Long` in **minor units**. **[parity]** For MMK the app treats one minor unit as one kyat: a stored value of `65000` means 65,000 MMK. This matches the reference app, where `Intl.NumberFormat` renders `amountMinor` directly with zero fraction digits. No division by 100 occurs anywhere.
- **FR-M-2** — Money is never represented as `Float` or `Double` in storage, domain logic, or serialization.
- **FR-M-3** — Money is displayed grouped by thousands with no decimals and an `MMK` marker, for example `65,000 MMK`. Negative values render with a leading minus, for example `-12,500 MMK`.
- **FR-M-4** — A transaction date is a **calendar date with no time component**, stored as `LocalDate.toEpochDay()`. This structurally eliminates the timezone-boundary drift the reference app worked around by storing timestamps at local noon.
- **FR-M-5** — A budget period is identified by a `yearMonth` string in `YYYY-MM` format, validated against `^\d{4}-(0[1-9]|1[0-2])$`. **[parity]**
- **FR-M-6** — A month's date range is `[first day of month, first day of next month)`, half-open. **[parity]**

### 5.2 App lock

- **FR-L-1** — App lock is **off by default**. A fresh install opens directly to the dashboard.
- **FR-L-2** — The user may enable a lock in Settings by choosing a 4–8 digit PIN, entered twice and required to match.
- **FR-L-3** — The PIN is never stored in plaintext. It is stored as a PBKDF2-HMAC-SHA256 hash (minimum 120,000 iterations) with a 16-byte random salt, inside `EncryptedSharedPreferences`.
- **FR-L-4** — When a lock is enabled and device biometrics are enrolled, the unlock screen offers biometric authentication with the PIN always available as fallback.
- **FR-L-5** — The lock screen is shown on cold start and whenever the app returns to the foreground after more than 60 seconds in the background.
- **FR-L-6** — After 5 consecutive failed PIN attempts the app imposes a 30-second cooldown, doubling on each subsequent group of 5 failures up to a 15-minute maximum. **The app never wipes data due to failed attempts.**
- **FR-L-7** — Disabling the lock requires entering the current PIN.
- **FR-L-8** — When a lock is enabled, `FLAG_SECURE` is set on the activity window, excluding the app from the recents thumbnail and blocking screenshots.

### 5.3 Categories

- **FR-C-1** — On first launch the app seeds these categories, each flagged `isSeed = true`: **[parity]**
  - Income: `Salary`, `Freelance`, `Other Income`
  - Expense: `Food`, `Transport`, `Utilities`, `Rent`, `Health`, `Shopping`, `Entertainment`, `Misc`
- **FR-C-2** — Seeding is idempotent and runs only when the category table is empty.
- **FR-C-3** — A category has a `name` (trimmed, 1–50 characters) and a `type` of `INCOME` or `EXPENSE`. **[parity]**
- **FR-C-4** — `(name, type)` is unique. Attempting to create a duplicate fails with `DuplicateCategory`. **[parity]**
- **FR-C-5** — Categories are listed sorted by `type` ascending then `name` ascending, so `EXPENSE` precedes `INCOME`. **[parity]**
- **FR-C-6** — A category may be renamed and its type changed, including seed categories.
- **FR-C-7** — Deleting a category referenced by any transaction or any budget item fails with `CategoryInUse`. The UI surfaces the message *"Cannot delete category already used in transactions or budgets."* **[parity]**
- **FR-C-8** — Deletion is preceded by a confirmation dialog.
- **FR-C-9** — Changing a category's type updates the `type` of all its existing transactions to match, keeping transactions consistent with `FR-T-2`.

> **Note on FR-C-9:** the reference app leaves existing transactions untouched when a category's type changes, producing rows whose `type` disagrees with their category. This is a defect, and correcting it is an intentional deviation. It cannot change carryover arithmetic, which reads only `EXPENSE` transactions joined by `categoryId`.

### 5.4 Transactions

- **FR-T-1** — A transaction has `amountMinor` (integer, strictly greater than 0), `categoryId`, `date`, and an optional `note` (trimmed, max 200 characters, empty string stored as `null`). **[parity]**
- **FR-T-2** — A transaction's `type` is **derived from its category's type** and is never chosen directly by the user. **[parity]**
- **FR-T-3** — Transactions are listed sorted by `date` descending, then `createdAt` descending. **[parity]**
- **FR-T-4** — The list can be filtered to a single `yearMonth`; with no filter, all transactions are returned.
- **FR-T-5** — Creating a transaction against a nonexistent category fails with `CategoryNotFound`. **[parity]**
- **FR-T-6** — Editing a transaction supports partial updates of amount, category, date, and note. Changing the category re-derives `type`. **[parity]**
- **FR-T-7** — Deletion is preceded by a confirmation dialog and is permanent.
- **FR-T-8** — The transaction list is paged, loading 50 rows at a time as the user scrolls. This addresses the unbounded-query concern raised in the reference code review.

### 5.5 Budget months

- **FR-B-1** — Budgeting is **expense-only**. Income categories never appear in a budget. **[parity]**
- **FR-B-2** — A `BudgetMonth` row is materialized on demand by `ensureBudgetMonth(yearMonth)`. **[parity]**
- **FR-B-3** — When materializing month `M`, if month `M-1` exists the app: **[parity]**
  1. copies every budget item from `M-1` into `M` with the same `plannedMinor`;
  2. sets `M.carryoverPoolMinor = (M-1).totalUnusedMinor + (M-1).carryoverRemainingMinor`.

  If `M-1` does not exist, `M` is created empty with `carryoverPoolMinor = 0`.
- **FR-B-4** — `ensureBudgetMonth` is idempotent and concurrency-safe: it runs inside a single database transaction and relies on the unique index on `yearMonth`, so two simultaneous callers cannot create duplicate rows. This fixes the race condition identified in the reference code review.
- **FR-B-5** — Saving a budget plan replaces **all** items for that month atomically: existing items are deleted and the submitted set is inserted. Duplicate `categoryId` entries in the submission are de-duplicated last-write-wins. **[parity]**
- **FR-B-6** — Every submitted `categoryId` must be an existing `EXPENSE` category; otherwise the save fails with `InvalidBudgetCategory` and nothing is written. **[parity]**
- **FR-B-7** — `plannedMinor` must be an integer greater than or equal to 0. **[parity]**
- **FR-B-8** — Closing month `M` stamps `M.closedAt` with the current instant and materializes month `M+1`. **[parity]**
- **FR-B-9** — Closing is preceded by a confirmation dialog explaining that unused budget will roll into the next month's pool.
- **FR-B-10** — A closed month remains fully editable. **[parity]** `closedAt` is informational in v1; it drives the "Closed" badge and nothing else.

### 5.6 Budget arithmetic — the core of the product

This section is normative. Every formula must be implemented exactly as written and covered by unit tests.

For a month `M`, given its budget items and the expense transactions that fall inside `M`:

```
spent(category)          = Σ amountMinor of EXPENSE transactions in M for that category
remaining(item)          = item.plannedMinor − spent(item.categoryId)

totalPlannedMinor        = Σ item.plannedMinor                     over all items
totalSpentMinor          = Σ spent(item.categoryId)                over all items
totalOverspentMinor      = Σ |remaining(item)| where remaining < 0
totalUnusedMinor         = Σ  remaining(item)  where remaining ≥ 0
totalRawRemainingMinor   = totalPlannedMinor − totalSpentMinor

carryoverUsedMinor       = min(carryoverPoolMinor, totalOverspentMinor)
carryoverRemainingMinor  = max(0, carryoverPoolMinor − carryoverUsedMinor)
effectiveDeficitMinor    = max(0, totalOverspentMinor − carryoverUsedMinor)
```

Four consequences are easy to get wrong and must be preserved:

- **FR-BM-1** — `totalSpentMinor` sums spend **only for categories that have a budget item** in `M`. Spending in an expense category with no budget item is invisible to the budget summary, though it still appears in the transaction list and in the report's `expenseMinor`. **[parity]**
- **FR-BM-2** — Overspend and unused are computed **per category and then aggregated**. They are not derived from `totalRawRemainingMinor`, so a month can simultaneously report a positive `totalRawRemainingMinor` and a positive `totalOverspentMinor`. **[parity]**
- **FR-BM-3** — The pool offsets **aggregate** overspend across all categories, not per-category overspend. **[parity]**
- **FR-BM-4** — The pool carried into the next month is `totalUnusedMinor + carryoverRemainingMinor`, so an unconsumed pool compounds forward. **[parity]**

The month view returned to the UI lists **all** expense categories, including those with no budget item, showing `plannedMinor = 0` and their actual `spentMinor`. **[parity]**

### 5.7 Reports

- **FR-R-1** — A report covers an inclusive `from`..`to` month range. `from` must be less than or equal to `to`; otherwise the request fails with `InvalidMonthRange`. **[parity]**
- **FR-R-2** — Per month, the report returns `yearMonth`, `incomeMinor`, `expenseMinor`, `netMinor` (`income − expense`), `totalPlannedMinor`, `totalSpentMinor`, and `effectiveDeficitMinor`. **[parity]**
- **FR-R-3** — `incomeMinor` and `expenseMinor` cover **all** transactions in the month regardless of budget membership, unlike `totalSpentMinor`. **[parity]**
- **FR-R-4** — Category totals aggregate `plannedMinor` and `spentMinor` across the whole range, sorted by `spentMinor` descending. **[parity]**
- **FR-R-5** — Generating a report materializes every `BudgetMonth` in the range as a deliberate, atomic step before reading, preserving the reference app's carryover chaining. See [ADR-005](#adr-005--report-generation-materializes-months-explicitly).
- **FR-R-6** — The range is capped at 24 months to bound work and chart width. Exceeding it fails with `MonthRangeTooLarge`.

### 5.8 Dashboard

The dashboard mirrors the reference app's mobile command-center layout. All formulas are **[parity]**.

- **FR-D-1** — Hero figure "Month remaining" = `totalRawRemainingMinor + carryoverRemainingMinor`.
- **FR-D-2** — Health label: `Action` when `effectiveDeficitMinor > 0`; otherwise `Watch` when `totalOverspentMinor > 0`; otherwise `Good`.
- **FR-D-3** — Health message: *"Warning: Monthly spending exceeded budget and carryover pool."* / *"Overspending detected, but carryover pool covered it this month."* / *"Healthy budget month so far."*
- **FR-D-4** — Progress bar = `min(100, round(totalSpentMinor / totalPlannedMinor × 100))`, and `0` when `totalPlannedMinor ≤ 0`.
- **FR-D-5** — "Needs attention" lists up to 3 categories where `plannedMinor > 0 || spentMinor > 0`, sorted with overspent categories first, then by usage ratio descending, where a category with `plannedMinor == 0` is assigned ratio `999`.
- **FR-D-6** — "Recent transactions" lists the 3 most recent transactions in the selected month by date descending.
- **FR-D-7** — Compact amounts abbreviate: `≥ 1,000,000` renders as `M` with one decimal (`1.2M`), `≥ 1,000` renders as rounded `k` (`65k`), otherwise the raw integer.
- **FR-D-8** — The month selector defaults to the current month.

### 5.9 Backup and restore

- **FR-X-1** — Export writes a single JSON document containing every category, transaction, budget month, and budget item, plus a schema version and export timestamp.
- **FR-X-2** — Export uses the Storage Access Framework (`ACTION_CREATE_DOCUMENT`), so the user picks the destination. The app requests no storage permissions.
- **FR-X-3** — The default filename is `finance-tracker-backup-YYYY-MM-DD-HHmm.json`.
- **FR-X-4** — Export may optionally be encrypted with a user-supplied passphrase using AES-256-GCM with a PBKDF2-HMAC-SHA256-derived key (minimum 120,000 iterations, 16-byte salt, 12-byte IV). Encrypted exports use the same envelope with `encrypted: true` and a Base64 `payload` field.
- **FR-X-5** — Import offers two modes, chosen explicitly by the user before anything is written:
  - **Replace** — wipe all existing data, then load the file.
  - **Merge** — insert rows whose `id` does not already exist; skip rows whose `id` collides. Categories additionally match on `(name, type)` and reuse the existing row's id, remapping references in the imported data.
- **FR-X-6** — Import validates the entire document before writing anything and runs as a single database transaction. A malformed file leaves existing data untouched and reports `InvalidBackupFile` with the failing field.
- **FR-X-7** — Import rejects a `schemaVersion` newer than the app supports with `UnsupportedBackupVersion`.
- **FR-X-8** — "Erase all data" in Settings requires a typed confirmation (the word `DELETE`), then clears the database and re-seeds default categories.

---

## 6. Non-functional requirements

- **NFR-1 — No network.** The manifest declares no `android.permission.INTERNET`. This is verified by an automated manifest-merger assertion in CI, making network access a build failure rather than a code-review concern.
- **NFR-2 — Cold start.** Time to interactive dashboard is under 1.5 s on a mid-range device (Snapdragon 6-series class, 4 GB RAM) with 5,000 transactions.
- **NFR-3 — Interaction latency.** Month switching and list scrolling stay under 16 ms per frame at the 95th percentile; no dropped-frame jank on the transaction list.
- **NFR-4 — Data volume.** Correct and responsive behaviour at 20,000 transactions, 100 categories, and 120 budget months.
- **NFR-5 — Main-thread purity.** No database or file I/O on the main thread. Enforced by StrictMode in debug builds.
- **NFR-6 — Durability.** Every multi-row mutation is atomic. A process kill mid-operation never leaves partial state.
- **NFR-7 — Offline permanence.** All features work in airplane mode, indefinitely, with no degradation.
- **NFR-8 — Accessibility.** All interactive targets are at least 48 × 48 dp; every icon-only control has a content description; the UI is usable at 200% font scale; colour is never the sole carrier of meaning (overspend shows a label as well as red).
- **NFR-9 — Localization readiness.** All user-facing strings live in `strings.xml`. v1 ships English only; Burmese is a v2 candidate.
- **NFR-10 — Theming.** Light and dark themes both supported, following the system setting, with a manual override in Settings.
- **NFR-11 — Test coverage.** Domain layer (`BudgetMath`, use cases, validators) at 90% line coverage minimum. The build fails below this threshold.
- **NFR-12 — APK size.** Release APK under 12 MB, aided by R8 minification and resource shrinking.
- **NFR-13 — Compatibility.** `minSdk 26`, `targetSdk 36`, `compileSdk 36`.
- **NFR-14 — No third-party analytics, crash reporting, or advertising SDKs.**

---

## 7. Architecture

### 7.1 Layers

The app follows a pragmatic Clean Architecture with three layers. The domain layer is pure Kotlin with no Android or Room dependencies, which is what makes the money logic cheaply and reliably testable.

```mermaid
graph TD
    subgraph P["Presentation — :app"]
        UI["Compose Screens<br/>Material 3"]
        VM["ViewModels<br/>StateFlow&lt;UiState&gt;"]
    end

    subgraph D["Domain — pure Kotlin, no Android"]
        UC["Use Cases"]
        BM["BudgetMath<br/>pure functions"]
        MOD["Domain Models"]
        REPO["Repository Interfaces"]
    end

    subgraph DA["Data"]
        IMPL["Repository Implementations"]
        DAO["Room DAOs"]
        DB[("Room / SQLite<br/>app-private")]
        DS["DataStore<br/>preferences"]
        SEC["EncryptedSharedPreferences<br/>PIN hash"]
        BAK["Backup Serializer<br/>kotlinx.serialization"]
    end

    UI --> VM
    VM --> UC
    UC --> REPO
    UC --> BM
    REPO -.implemented by.-> IMPL
    IMPL --> DAO
    IMPL --> DS
    IMPL --> SEC
    IMPL --> BAK
    DAO --> DB

    style D fill:#2f7a441a,stroke:#2f7a44
    style BM fill:#2f7a4438,stroke:#2f7a44,stroke-width:2px
```

Dependencies point inward only. The domain layer knows nothing about Room, Compose, or Android; the presentation layer never touches a DAO.

### 7.2 Technology stack

| Concern | Choice | Rationale |
|---|---|---|
| Language | Kotlin 2.1+ | Standard for Android; coroutines and `Flow` fit reactive local data. |
| UI | Jetpack Compose + Material 3 | Declarative model maps cleanly from the React reference; adaptive layouts for phone and tablet. |
| Navigation | Navigation Compose (type-safe routes) | Single-activity architecture. |
| DI | Hilt | Least-friction standard DI for Android; good test support. |
| Database | Room 2.7+ | Compile-time-verified SQL, `Flow` observability, first-party migration tooling. |
| Preferences | DataStore (Preferences) | Async, transactional, no `SharedPreferences` main-thread trap. |
| Secrets | `androidx.security:security-crypto` | PIN hash and salt at rest. |
| Biometrics | `androidx.biometric` | Unified fingerprint/face/device-credential prompt. |
| Serialization | `kotlinx.serialization` | Backup file format; no reflection, works with R8. |
| Charts | Custom Compose `Canvas` component | The reference chart is a simple paired bar chart; a bespoke component avoids a dependency and matches the existing design exactly. |
| Concurrency | Coroutines + `Flow` | Room integration; structured cancellation on screen exit. |
| Testing | JUnit5, Turbine, Room in-memory, Compose UI test, Robolectric | Layered coverage. |
| Build | Gradle KTS + version catalog (`libs.versions.toml`) | Reproducible, agent-friendly dependency management. |

### 7.3 Module structure

v1 ships as a **single Gradle module** with strict package boundaries. A single module keeps build configuration simple for a solo developer or coding agent; the package structure is deliberately shaped so it can be split into `:core:domain`, `:core:data`, and feature modules later without moving logic between layers.

```
app/src/main/java/com/ypk/financetracker/
├── FinanceTrackerApp.kt              # @HiltAndroidApp
├── MainActivity.kt                   # single activity, FLAG_SECURE handling
├── di/                               # Hilt modules
│   ├── DatabaseModule.kt
│   ├── RepositoryModule.kt
│   └── DispatcherModule.kt
├── domain/
│   ├── model/                        # Category, Transaction, BudgetMonthView, ...
│   ├── error/DomainError.kt
│   ├── budget/BudgetMath.kt          # pure arithmetic — the heart of the app
│   ├── repository/                   # interfaces only
│   └── usecase/
│       ├── category/
│       ├── transaction/
│       ├── budget/
│       ├── report/
│       └── backup/
├── data/
│   ├── local/
│   │   ├── FinanceDatabase.kt
│   │   ├── entity/
│   │   ├── dao/
│   │   ├── converter/Converters.kt
│   │   └── migration/
│   ├── prefs/SettingsDataStore.kt
│   ├── security/PinStore.kt
│   ├── backup/                       # BackupDto, BackupSerializer, BackupCrypto
│   ├── seed/DefaultCategories.kt
│   └── repository/                   # implementations
└── ui/
    ├── theme/
    ├── navigation/
    ├── component/                    # MoneyText, MonthPicker, BudgetVsActualChart, ConfirmDialog
    ├── lock/
    ├── dashboard/
    ├── transactions/
    ├── categories/
    ├── budgets/
    ├── reports/
    └── settings/
```

### 7.4 Architecture decision records

#### ADR-001 — Native Kotlin and Jetpack Compose

**Context.** The reference app is TypeScript/React, so React Native would maximize skill reuse. The requirement, however, is an Android app whose defining constraint is local-only storage.

**Decision.** Build natively in Kotlin with Jetpack Compose.

**Rationale.** The app's value is entirely local: SQLite access, biometric unlock, Storage Access Framework, and window security flags. Every one of these is a first-party Android API that React Native reaches only through bridges. Native also produces the smallest binary and the fastest cold start, and Compose's declarative model transfers React knowledge directly.

**Trade-off.** A future iOS version requires a full rewrite. Accepted: iOS is an explicit non-goal, and the pure-Kotlin domain layer is the part most worth porting, making a Kotlin Multiplatform migration feasible later.

#### ADR-002 — Drop accounts; use an optional device lock

**Context.** The reference app has email/password auth with bcrypt and JWT, and scopes every query by `userId`.

**Decision.** Remove users entirely. No `User` table, no `userId` foreign keys. Offer an optional PIN/biometric app lock instead.

**Rationale.** Server-side authentication existed to isolate users sharing one Postgres database. With one database per device inside the Android app sandbox, that isolation is provided by the OS. An offline password check is theatre: the verifier and the data sit on the same device, so anyone able to bypass the check can read the SQLite file directly. An OS-backed biometric or PIN gate is the control that actually raises the bar.

**Consequence.** Dropping `userId` removes a column and an index from every table, simplifying queries and shrinking the database.

#### ADR-003 — Room over raw SQLite or SQLDelight

**Decision.** Use Room.

**Rationale.** Room verifies SQL at compile time, exposes queries as `Flow` for automatic UI refresh on write, and provides Google-maintained migration and testing tooling. Its schema JSON export also gives migration tests a concrete artifact to assert against.

#### ADR-004 — Materialized budget months, not derived carryover

**Context.** `carryoverPoolMinor` could be recomputed on demand by walking the chain of months from the beginning of history.

**Decision.** Keep the reference app's model: persist a `BudgetMonth` row per month with a stored `carryoverPoolMinor`, created on demand.

**Rationale.** Parity is a stated goal, and the two models genuinely differ in observable behaviour. In the materialized model a month's pool is frozen when the month is created, so back-dating a transaction into a long-closed month does not silently rewrite every subsequent month's pool. Recomputing would also be `O(months)` on every dashboard load.

**Consequence.** Results depend on the order months are materialized, which is why [ADR-005](#adr-005--report-generation-materializes-months-explicitly) makes that ordering explicit.

#### ADR-005 — Report generation materializes months explicitly

**Context.** In the reference app, `getMonthlyReport` calls `getBudgetMonthView` per month, which calls `ensureBudgetMonth`, which **writes to the database**. A read-shaped operation therefore has write side effects, and the values it produces depend on which months happen to exist already.

**Decision.** Keep the behaviour for parity, but make it explicit and atomic. A report runs `ensureMonthRange(from, to)` — a single transaction that materializes every missing month **in ascending chronological order** — and only then reads.

**Rationale.** Ascending order is what makes the carryover chain correct: month `M` must be created after `M-1` for it to inherit a pool. Ordering was incidental in the reference implementation and is now guaranteed. Naming the operation honestly also prevents the next developer from "optimizing" the write away and silently zeroing everyone's carryover.

#### ADR-006 — Dates as epoch days, not timestamps

**Context.** The reference app stores transaction dates as timestamps pinned to local noon, a workaround for UTC-vs-local date drift.

**Decision.** Store `dateEpochDay: Long` from `LocalDate.toEpochDay()`.

**Rationale.** A transaction date is a calendar fact, not an instant. Storing it as a calendar date eliminates the entire class of timezone bugs rather than dodging it, and integer epoch-day range queries are efficient and index-friendly. Import converts legacy ISO timestamps by taking the local calendar date.

#### ADR-007 — Single Gradle module in v1

**Decision.** One `:app` module with enforced package boundaries.

**Rationale.** Multi-module builds add configuration overhead that pays off on larger teams and codebases. At this size, package discipline plus the dependency rule in [§7.1](#71-layers) achieves the same separation. The package layout is pre-shaped for a later split.

---

## 8. Data model

### 8.1 Entity relationship diagram

```mermaid
erDiagram
    CATEGORY ||--o{ TRANSACTION  : "classifies"
    CATEGORY ||--o{ BUDGET_ITEM  : "is planned in"
    BUDGET_MONTH ||--o{ BUDGET_ITEM : "contains"

    CATEGORY {
        TEXT    id PK
        TEXT    name
        TEXT    type "INCOME | EXPENSE"
        INTEGER isSeed "0 | 1"
        INTEGER createdAt "epoch millis"
        INTEGER updatedAt "epoch millis"
    }

    TRANSACTION {
        TEXT    id PK
        INTEGER amountMinor "> 0"
        TEXT    type "derived from category"
        INTEGER dateEpochDay
        TEXT    note "nullable, max 200"
        TEXT    categoryId FK
        INTEGER createdAt
        INTEGER updatedAt
    }

    BUDGET_MONTH {
        TEXT    id PK
        TEXT    yearMonth UK "YYYY-MM"
        INTEGER carryoverPoolMinor "default 0"
        INTEGER closedAt "nullable"
        INTEGER createdAt
        INTEGER updatedAt
    }

    BUDGET_ITEM {
        TEXT    id PK
        TEXT    budgetMonthId FK
        TEXT    categoryId FK
        INTEGER plannedMinor ">= 0"
        INTEGER createdAt
        INTEGER updatedAt
    }
```

The `User` table from the reference schema is deliberately absent, along with the `userId` column on all four remaining tables.

### 8.2 Room entities

```kotlin
@Entity(
    tableName = "categories",
    indices = [Index(value = ["name", "type"], unique = true)]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,          // "INCOME" | "EXPENSE"
    val isSeed: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [ForeignKey(
        entity = CategoryEntity::class,
        parentColumns = ["id"],
        childColumns = ["categoryId"],
        onDelete = ForeignKey.RESTRICT,
    )],
    indices = [Index("dateEpochDay"), Index("categoryId")]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val amountMinor: Long,
    val type: String,
    val dateEpochDay: Long,
    val note: String?,
    val categoryId: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "budget_months",
    indices = [Index(value = ["yearMonth"], unique = true)]
)
data class BudgetMonthEntity(
    @PrimaryKey val id: String,
    val yearMonth: String,
    val carryoverPoolMinor: Long,
    val closedAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "budget_items",
    foreignKeys = [
        ForeignKey(
            entity = BudgetMonthEntity::class,
            parentColumns = ["id"], childColumns = ["budgetMonthId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"], childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["budgetMonthId", "categoryId"], unique = true),
        Index("categoryId"),
    ]
)
data class BudgetItemEntity(
    @PrimaryKey val id: String,
    val budgetMonthId: String,
    val categoryId: String,
    val plannedMinor: Long,
    val createdAt: Long,
    val updatedAt: Long,
)
```

### 8.3 Index rationale

| Index | Serves |
|---|---|
| `categories(name, type)` unique | FR-C-4 duplicate prevention; category lookup during merge-import. |
| `transactions(dateEpochDay)` | Month-range filtering on every dashboard, budget, and report load. |
| `transactions(categoryId)` | Per-category spend aggregation; delete-guard counting. |
| `budget_months(yearMonth)` unique | FR-B-4 concurrency safety; month lookup. |
| `budget_items(budgetMonthId, categoryId)` unique | One plan row per category per month. |
| `budget_items(categoryId)` | Delete-guard counting. |

### 8.4 Key queries

Per-category spend for a month, pushed into SQL rather than aggregated in memory — this is the fix for the reference code review's "reports load everything into memory" finding:

```sql
SELECT categoryId, SUM(amountMinor) AS spentMinor
FROM transactions
WHERE type = 'EXPENSE'
  AND dateEpochDay >= :startEpochDay
  AND dateEpochDay <  :endEpochDay
GROUP BY categoryId;
```

Month income and expense totals in one pass:

```sql
SELECT type, SUM(amountMinor) AS totalMinor
FROM transactions
WHERE dateEpochDay >= :startEpochDay
  AND dateEpochDay <  :endEpochDay
GROUP BY type;
```

Category delete guard:

```sql
SELECT (SELECT COUNT(*) FROM transactions  WHERE categoryId = :id)
     + (SELECT COUNT(*) FROM budget_items  WHERE categoryId = :id) AS usageCount;
```

### 8.5 Identifiers and migrations

- **IDs** are `UUID.randomUUID().toString()`, generated in the data layer. The reference app uses cuid; both are opaque strings, so imported cuid values remain valid.
- **Schema version** starts at `1`. Room's `exportSchema = true` writes JSON to `app/schemas/`, which is committed to source control.
- **Migrations** are always explicit `Migration` objects. `fallbackToDestructiveMigration` is **never** enabled — with no server copy, destroying user data on upgrade is unacceptable.
- Every migration ships with a `MigrationTestHelper` test that seeds the old schema, migrates, and asserts the data survived.

---

## 9. Internal contracts

There is no HTTP API. The equivalent contract is the domain layer's use-case surface, which is what ViewModels call and what tests target.

### 9.1 Domain models

```kotlin
enum class CategoryType { INCOME, EXPENSE }

data class Category(
    val id: String,
    val name: String,
    val type: CategoryType,
    val isSeed: Boolean,
)

data class Transaction(
    val id: String,
    val amountMinor: Long,
    val type: CategoryType,
    val date: LocalDate,
    val note: String?,
    val categoryId: String,
    val categoryName: String,
)

data class BudgetItemView(
    val categoryId: String,
    val categoryName: String,
    val plannedMinor: Long,
    val spentMinor: Long,
    val remainingMinor: Long,     // plannedMinor - spentMinor, may be negative
)

data class BudgetSummary(
    val totalPlannedMinor: Long,
    val totalSpentMinor: Long,
    val totalRawRemainingMinor: Long,
    val totalOverspentMinor: Long,
    val totalUnusedMinor: Long,
    val carryoverPoolMinor: Long,
    val carryoverUsedMinor: Long,
    val carryoverRemainingMinor: Long,
    val effectiveDeficitMinor: Long,
)

data class BudgetMonthView(
    val yearMonth: YearMonth,
    val isClosed: Boolean,
    val summary: BudgetSummary,
    val items: List<BudgetItemView>,   // all EXPENSE categories, sorted by name
)

data class MonthlyReportRow(
    val yearMonth: YearMonth,
    val incomeMinor: Long,
    val expenseMinor: Long,
    val netMinor: Long,
    val totalPlannedMinor: Long,
    val totalSpentMinor: Long,
    val effectiveDeficitMinor: Long,
)

data class CategoryReportRow(
    val categoryId: String,
    val categoryName: String,
    val plannedMinor: Long,
    val spentMinor: Long,
)

data class MonthlyReport(
    val months: List<MonthlyReportRow>,
    val categoryTotals: List<CategoryReportRow>,   // sorted by spentMinor desc
)
```

These mirror the reference app's `shared/src/index.ts` DTOs one-for-one, with `Long` replacing `number` and `LocalDate`/`YearMonth` replacing ISO strings.

### 9.2 Errors

Domain failures are a sealed hierarchy, not exceptions with string messages. Each maps to a specific `strings.xml` entry, replacing the reference app's HTTP status plus error-code pairs.

```kotlin
sealed interface DomainError {
    data class Validation(val field: String, val reason: String) : DomainError
    data object CategoryNotFound            : DomainError
    data object TransactionNotFound         : DomainError
    data object DuplicateCategory           : DomainError
    data object CategoryInUse               : DomainError
    data object InvalidBudgetCategory       : DomainError
    data object InvalidMonthRange           : DomainError
    data object MonthRangeTooLarge          : DomainError
    data object InvalidBackupFile           : DomainError
    data object UnsupportedBackupVersion    : DomainError
    data class  Unexpected(val cause: Throwable) : DomainError
}

sealed interface Result<out T> {
    data class Success<T>(val value: T) : Result<T>
    data class Failure(val error: DomainError) : Result<Nothing>
}
```

Raw SQLite exceptions never cross the repository boundary. This is the Android equivalent of the reference review's "stop leaking Prisma errors to the client" finding.

### 9.3 Use cases

```kotlin
// Categories
class ObserveCategories   { operator fun invoke(): Flow<List<Category>> }
class CreateCategory      { suspend operator fun invoke(name: String, type: CategoryType): Result<Category> }
class UpdateCategory      { suspend operator fun invoke(id: String, name: String?, type: CategoryType?): Result<Category> }
class DeleteCategory      { suspend operator fun invoke(id: String): Result<Unit> }

// Transactions
class ObserveTransactions { operator fun invoke(yearMonth: YearMonth?): Flow<PagingData<Transaction>> }
class CreateTransaction   { suspend operator fun invoke(input: TransactionInput): Result<Transaction> }
class UpdateTransaction   { suspend operator fun invoke(id: String, patch: TransactionPatch): Result<Transaction> }
class DeleteTransaction   { suspend operator fun invoke(id: String): Result<Unit> }

// Budgets
class ObserveBudgetMonth  { operator fun invoke(yearMonth: YearMonth): Flow<BudgetMonthView> }
class SaveBudgetPlan      { suspend operator fun invoke(yearMonth: YearMonth, items: List<PlannedItem>): Result<BudgetMonthView> }
class CloseBudgetMonth    { suspend operator fun invoke(yearMonth: YearMonth): Result<CloseMonthResult> }

// Reports
class GenerateMonthlyReport { suspend operator fun invoke(from: YearMonth, to: YearMonth): Result<MonthlyReport> }

// Backup
class ExportBackup { suspend operator fun invoke(target: Uri, passphrase: String?): Result<Unit> }
class ImportBackup { suspend operator fun invoke(source: Uri, mode: ImportMode, passphrase: String?): Result<ImportSummary> }
class EraseAllData { suspend operator fun invoke(): Result<Unit> }
```

`ObserveBudgetMonth` returns a `Flow` so the budget screen refreshes automatically when a transaction is added elsewhere — the reactive replacement for the reference app's manual re-fetch after every mutation.

### 9.4 `BudgetMath` — the pure core

This object has no dependencies on Android, Room, or coroutines, so it is testable with plain JUnit. It is the single place the arithmetic from [§5.6](#56-budget-arithmetic--the-core-of-the-product) lives.

```kotlin
object BudgetMath {

    data class PoolUsage(
        val carryoverUsedMinor: Long,
        val carryoverRemainingMinor: Long,
        val effectiveDeficitMinor: Long,
    )

    fun computePoolUsage(totalOverspentMinor: Long, carryoverPoolMinor: Long): PoolUsage {
        val used = minOf(carryoverPoolMinor, totalOverspentMinor)
        return PoolUsage(
            carryoverUsedMinor = used,
            carryoverRemainingMinor = maxOf(0L, carryoverPoolMinor - used),
            effectiveDeficitMinor = maxOf(0L, totalOverspentMinor - used),
        )
    }

    fun summarize(
        plannedByCategoryId: Map<String, Long>,
        spentByCategoryId: Map<String, Long>,
        carryoverPoolMinor: Long,
    ): BudgetSummary { /* implements §5.6 exactly */ }

    /** Pool inherited by the following month: FR-BM-4. */
    fun nextMonthPool(summary: BudgetSummary): Long =
        summary.totalUnusedMinor + summary.carryoverRemainingMinor
}
```

### 9.5 Backup file format

```json
{
  "schemaVersion": 1,
  "appVersion": "1.0.0",
  "exportedAt": "2026-08-21T10:54:00+06:30",
  "currency": "MMK",
  "encrypted": false,
  "data": {
    "categories": [
      {
        "id": "b3f1c0d2-4a5e-4d7b-9c11-2f8a6e0d1234",
        "name": "Food",
        "type": "EXPENSE",
        "isSeed": true,
        "createdAt": 1767225600000,
        "updatedAt": 1767225600000
      }
    ],
    "transactions": [
      {
        "id": "9d2a7e11-6b34-4c8f-a012-5e7c9b3d4456",
        "amountMinor": 65000,
        "type": "EXPENSE",
        "date": "2026-01-20",
        "note": "Groceries",
        "categoryId": "b3f1c0d2-4a5e-4d7b-9c11-2f8a6e0d1234",
        "createdAt": 1768867200000,
        "updatedAt": 1768867200000
      }
    ],
    "budgetMonths": [
      {
        "id": "1a4c8f90-2d55-4e63-b7a8-0c1e2f3a4567",
        "yearMonth": "2026-01",
        "carryoverPoolMinor": 0,
        "closedAt": 1769817600000,
        "createdAt": 1767225600000,
        "updatedAt": 1769817600000
      }
    ],
    "budgetItems": [
      {
        "id": "7c5b2e83-9f01-4a26-8d4e-3b6a1c9f7788",
        "budgetMonthId": "1a4c8f90-2d55-4e63-b7a8-0c1e2f3a4567",
        "categoryId": "b3f1c0d2-4a5e-4d7b-9c11-2f8a6e0d1234",
        "plannedMinor": 100000,
        "createdAt": 1767225600000,
        "updatedAt": 1767225600000
      }
    ]
  }
}
```

Encrypted envelope:

```json
{
  "schemaVersion": 1,
  "encrypted": true,
  "kdf": { "algorithm": "PBKDF2WithHmacSHA256", "iterations": 120000, "saltBase64": "…" },
  "cipher": { "algorithm": "AES/GCM/NoPadding", "ivBase64": "…", "tagBits": 128 },
  "payloadBase64": "…"
}
```

Notes for the implementer:

- `date` is a plain `YYYY-MM-DD` string, not a timestamp, matching ADR-006. Importing a legacy ISO-8601 timestamp from the web app takes its **local** calendar date.
- `amountMinor` and `plannedMinor` are whole kyat per FR-M-1.
- Timestamps are epoch milliseconds.
- Unknown fields are ignored on import so newer minor versions degrade gracefully; an unknown **major** `schemaVersion` is rejected per FR-X-7.

---

## 10. UI and user flows

### 10.1 Navigation

Single activity, bottom navigation bar with five destinations matching the reference app, plus Settings reached from the top app bar.

```mermaid
graph LR
    LAUNCH([Launch]) --> LOCKED{Lock enabled?}
    LOCKED -- No --> DASH
    LOCKED -- Yes --> UNLOCK[Unlock screen<br/>biometric or PIN]
    UNLOCK -- success --> DASH

    DASH[Dashboard] <--> TXN[Transactions]
    TXN <--> CAT[Categories]
    CAT <--> BUD[Budgets]
    BUD <--> REP[Reports]

    DASH --> SET[Settings]
    SET --> EXPORT[Export backup]
    SET --> IMPORT[Import backup]
    SET --> LOCKCFG[Lock settings]
    SET --> ERASE[Erase all data]

    DASH -. FAB .-> TXNADD[Add transaction sheet]
    TXN -. FAB .-> TXNADD
```

### 10.2 Screens

#### Dashboard — `ui/dashboard`

The default destination, ported from the reference app's mobile command center.

- Month selector in the top app bar, defaulting to the current month.
- **Hero card:** "Month remaining" (FR-D-1) as the dominant figure, health label (FR-D-2) top-right, progress bar with "N% of planned budget used" (FR-D-4).
- **Two stat cards:** Planned and Spent.
- **Two quick actions:** "+ Transaction" and "Edit Budget".
- **Needs attention:** up to 3 category rows (FR-D-5), each showing a circular initial avatar, name, "N% used this month", and remaining amount in compact form, red when negative. Empty state: *"No category needs attention."*
- **Recent transactions:** 3 rows (FR-D-6) showing initial avatar, category name, date and note, and compact amount. Empty state: *"No transactions for this month yet."*
- **FAB:** opens the add-transaction sheet.
- On tablets and in landscape, an expanded layout additionally shows the full per-category budget table and income/expense/net cards, matching the reference desktop view.

#### Transactions — `ui/transactions`

- Month filter chip in the app bar.
- Paged list grouped by date, each row showing category, note, type indicator, and amount, with expenses in red.
- Row tap opens the edit sheet; swipe or overflow offers Delete with confirmation.
- Add/edit bottom sheet fields: Amount (numeric, minimum 1), Category (searchable picker showing name and type), Date (Material date picker, defaults to today), Note (optional, max 200). The submit button is disabled until the form is valid, and inline errors appear under offending fields.
- Empty state: *"No transactions for this month yet."*

#### Categories — `ui/categories`

- Two sections, Expense then Income, matching FR-C-5 ordering.
- Each row shows name, type chip, and a "Seed" or "Custom" badge.
- Add via FAB; edit via row tap; delete via overflow with confirmation.
- Attempting to delete an in-use category shows a non-dismissible error dialog explaining the reason (FR-C-7).

#### Budgets — `ui/budgets`

- Month selector plus "Close Month" and "Save Plan" actions.
- Four summary cards: Current Planned, Draft Planned, Carryover Pool, Pool Remaining.
- One editable row per expense category: name, numeric planned input, spent amount, and live-computed remaining that recalculates from the **draft** value as the user types, red when negative. **[parity]**
- Unsaved changes are tracked; navigating away prompts to discard.
- "Close Month" opens a confirmation explaining that unused budget rolls into next month's pool (FR-B-9).
- A "Closed" badge appears when `closedAt` is set.

#### Reports — `ui/reports`

- From/To month pickers and a "Run Report" button; results render only after an explicit run. **[parity]**
- Two `BudgetVsActualChart` components — by month, then by category — each with paired Budget/Actual bars, a legend, over-budget bars tinted red, horizontal scrolling when items exceed the viewport, and compact axis labels (FR-D-7). Empty state: *"No budget or transaction data for this range yet."*
- Monthly summary table: Month, Income, Expense, Net, Planned, Spent, Deficit, with deficit in red when positive.
- Category totals table: Category, Planned, Spent, Variance, with negative variance in red.
- Tables scroll horizontally on narrow screens.

#### Settings — `ui/settings`

- **Security:** enable/disable app lock, change PIN, toggle biometric unlock.
- **Appearance:** System / Light / Dark.
- **Data:** Export backup (with optional passphrase), Import backup (Replace or Merge), Erase all data.
- **About:** app version, database schema version, and an explicit statement that the app stores all data on the device and makes no network connections.

### 10.3 UI state contract

Every screen exposes exactly one immutable state object from its ViewModel:

```kotlin
data class DashboardUiState(
    val yearMonth: YearMonth,
    val isLoading: Boolean = true,
    val budget: BudgetMonthView? = null,
    val attentionItems: List<BudgetItemView> = emptyList(),
    val recentTransactions: List<Transaction> = emptyList(),
    val errorMessage: UiText? = null,
)
```

Rules that apply to every screen:

- **Loading** — skeleton placeholders, never a blank screen or a bare spinner over content.
- **Empty** — an illustration, an explanatory line, and a primary action where one makes sense.
- **Error** — an inline card with the message and a Retry button. Errors never crash the screen.
- **Success** — content.

One-off events (snackbars, navigation) are delivered through a `Channel`, not held in state, so they do not replay on rotation.

### 10.4 Design system

**Chosen direction (2026-08-21): Option C — Dark Command Center.** Light and system themes still ship (NFR-10); dark is the default and the visual source of truth.

- Material 3. Default dark surfaces: background `#0E1311`, elevated `#141B18`, accent mint `#35D6AB`. Dynamic colour on Android 12+ may tint the accent, but must not replace the semantic expense/income/warning colours.
- Semantic colours: `expense` rose, `income`/positive mint, `warning` amber for the Watch health state, `action` rose for Effective Deficit / health Action.
- Density: compact 12 dp vertical rhythm, tabular figures for money, circular initial avatars on list rows.
- Dashboard hero: remaining amount as the dominant figure, mint progress ring or bar (FR-D-4), health chip top-right.
- Primary actions: mint filled buttons and a mint FAB on Dashboard and Transactions. Budgets, Reports, Categories, and Settings do not use a FAB.
- Navigation: 5-item dark bottom bar (Home, Txns, Cat, Budget, Report) plus Settings from the top app bar.
- Typography: Material 3 defaults, with a display style for hero money figures.
- Money is always rendered through a shared `MoneyText` composable so formatting cannot drift between screens.

Mockups in `assets/option-c-*.png` set look-and-feel only. Fields, copy, and behaviour follow this specification, not extra controls the mockups invented (search on Transactions, payment method, profile/notifications rows, donut charts).

### 10.5 Rollover flow

```mermaid
sequenceDiagram
    actor U as User
    participant UI as Budgets screen
    participant UC as CloseBudgetMonth
    participant R as BudgetRepository
    participant M as BudgetMath
    participant DB as Room

    U->>UI: Tap "Close Month" (2026-01)
    UI->>U: Confirm dialog
    U->>UI: Confirm
    UI->>UC: invoke(2026-01)
    UC->>R: closeMonth(2026-01)

    rect rgba(47, 122, 68, 0.14)
    note over R,DB: Single database transaction
    R->>DB: UPDATE budget_months SET closedAt = now WHERE yearMonth = '2026-01'
    R->>DB: SELECT budget items + grouped spend for 2026-01
    R->>M: summarize(planned, spent, pool)
    M-->>R: BudgetSummary
    R->>M: nextMonthPool(summary)
    M-->>R: totalUnused + carryoverRemaining
    R->>DB: INSERT budget_months (2026-02, carryoverPoolMinor = pool)
    R->>DB: INSERT budget_items copied from 2026-01
    end

    R-->>UC: CloseMonthResult(closed = 2026-01, next = 2026-02)
    UC-->>UI: Success
    UI->>U: Snackbar "January closed. 35,000 MMK rolled into February."
```

Worked example, taken directly from the reference test suite:

1. January plans 100,000 for Food and spends 65,000. Unused = 35,000.
2. Closing January materializes February with `carryoverPoolMinor = 35,000`, inheriting the 100,000 Food plan.
3. The user lowers February's Food plan to 30,000 and spends 50,000. Overspend = 20,000.
4. The pool absorbs it: `carryoverUsed = 20,000`, `carryoverRemaining = 15,000`, `effectiveDeficit = 0`.
5. The dashboard shows health `Good` because `effectiveDeficit` is zero, with the message noting the pool covered the overspend.

---

## 11. Security considerations

### 11.1 Threat model

The realistic adversary is **someone with physical access to an unlocked phone**, not a remote attacker. Removing the server eliminated the entire remote attack surface: there is no login endpoint to brute-force, no token to steal, no CORS policy, no TLS configuration, and no shared database in which another user's rows could leak. Every finding in the reference code review relating to rate limiting, JWT secrets, `localStorage` token theft, and CSRF is **structurally not applicable** here.

What remains:

| Threat | Mitigation |
|---|---|
| Casual snooping on an unlocked device | Optional PIN/biometric lock (FR-L-1 – FR-L-8); `FLAG_SECURE` when enabled. |
| Another app reading the database | Room database lives in app-private internal storage, isolated by the Android sandbox. No content provider, no exported components. |
| Data extraction via ADB backup or cloud backup | `android:allowBackup="false"` and `dataExtractionRules` excluding the database. The user chose manual export over Android Auto Backup, so no copy leaves the device implicitly. |
| Physical extraction from a rooted or forensically imaged device | Out of scope for v1 with plaintext Room; see [Open Questions](#17-open-questions) on SQLCipher. Encrypted export (FR-X-4) protects the backup artifact. |
| Backup file leaking from shared storage | Optional AES-256-GCM passphrase encryption (FR-X-4); the user chooses the destination via SAF; the app writes nothing to shared storage on its own. |
| Malicious or corrupt import file | Full validation before any write, atomic transaction, strict typing, no reflection-based deserialization, size cap of 50 MB (FR-X-6). |
| Sensitive data in logs | No logging of amounts, notes, or category names in release builds. Logging is stripped by R8 in release. |
| Sensitive data in crash traces | No crash-reporting SDK. Domain errors carry codes, not user content. |

### 11.2 Concrete requirements

- **SEC-1** — The manifest declares **no permissions** other than `USE_BIOMETRIC`. Notably absent: `INTERNET`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`.
- **SEC-2** — `android:allowBackup="false"`, `android:dataExtractionRules` excludes the database and encrypted preferences.
- **SEC-3** — No activity, service, receiver, or provider is exported except the launcher activity.
- **SEC-4** — The PIN is stored only as a PBKDF2-HMAC-SHA256 hash with a per-install random salt in `EncryptedSharedPreferences`, whose master key is held in the Android Keystore.
- **SEC-5** — PIN comparison uses a constant-time equality check.
- **SEC-6** — Backup encryption uses AES-256-GCM with a fresh random 12-byte IV per export. IVs are never reused.
- **SEC-7** — Passphrases and derived key material are held in `CharArray`/`ByteArray` and zeroed after use, never in `String`.
- **SEC-8** — Release builds enable R8 with minification, resource shrinking, and log stripping.
- **SEC-9** — File access is exclusively through SAF `Uri` values with transient permission grants. The app never persists a `Uri` permission.
- **SEC-10** — StrictMode in debug builds detects disk and network access on the main thread; the network detector doubles as a regression guard against accidentally introducing a network dependency.
- **SEC-11** — The imported file is parsed with `kotlinx.serialization` configured with `ignoreUnknownKeys = true` and `isLenient = false`, so type confusion is rejected rather than coerced.

---

## 12. Testing strategy

Coverage is concentrated where a defect costs the user money.

### 12.1 Layers

**Domain unit tests (JUnit5, no Android)** — highest priority, 90% line coverage required.

`BudgetMathTest` must include, at minimum, these cases ported verbatim from the reference suite:

```kotlin
// From server/tests/budget-math.test.ts
computePoolUsage(overspent = 1200, pool = 500) shouldBe
    PoolUsage(used = 500, remaining = 0, effectiveDeficit = 700)

computePoolUsage(overspent = 400, pool = 900) shouldBe
    PoolUsage(used = 400, remaining = 500, effectiveDeficit = 0)
```

Plus, for `summarize`: empty budget; single category exactly on plan; overspend with no pool; overspend fully covered by pool; overspend partially covered; mixed overspend and underspend in the same month (asserting FR-BM-2, that `totalRawRemainingMinor` can be positive while `totalOverspentMinor` is positive); spend in a category with no budget item (asserting FR-BM-1); and zero-planned categories.

**Repository tests (Room in-memory, Robolectric)** — the full rollover scenario from [§10.5](#105-rollover-flow) asserting `carryoverPoolMinor == 35000` in February, then `totalOverspent == 20000`, `carryoverUsed == 20000`, `carryoverRemaining == 15000`, `effectiveDeficit == 0`. Also: `ensureBudgetMonth` idempotency under concurrent callers; the category delete guard; and atomic rollback of `SaveBudgetPlan` when one `categoryId` is invalid.

**DAO tests (instrumented)** — month-boundary correctness, including the last day of a month and a leap-year February; index usage verified with `EXPLAIN QUERY PLAN`.

**Migration tests** — one per schema version bump, using `MigrationTestHelper`.

**Backup round-trip tests** — export then import must reproduce byte-identical domain state, both plaintext and encrypted; malformed and truncated files must fail cleanly leaving data untouched.

**ViewModel tests (Turbine)** — state transitions across loading, success, empty, and error; the correct `DomainError` surfacing the correct message.

**Compose UI tests** — add a transaction end to end; delete confirmation appears and cancelling preserves the row; the budget draft remaining value recalculates as the user types; lock screen blocks content until unlocked.

**Manifest assertion test** — fails the build if `android.permission.INTERNET` appears in the merged manifest.

### 12.2 Cross-implementation parity

Because the arithmetic must match the web app exactly, parity is verified against fixtures rather than by inspection. A shared JSON fixture file, `parity-fixtures.json`, holds inputs and expected `BudgetSummary` outputs and is consumed by a parameterized Kotlin test. The same fixture can be run against the reference TypeScript implementation to confirm agreement.

### 12.3 Definition of done for any task

A task is complete only when the code compiles, `./gradlew test` and `./gradlew lint` pass, new logic has tests, the acceptance criteria in the task are demonstrably met, and no new lint or deprecation warnings are introduced.

---

## 13. AI workflow

**The product has no AI features.** There is no speech-to-text, no LLM, no summarization, and no inference of any kind — consistent with the no-network constraint in NFR-1. This section instead describes how AI coding agents should build the app.

### 13.1 Build order for an agent

Work through [§15](#15-development-tasks) in order. The dependency graph is deliberately linear at the start so each task compiles and tests green before the next begins.

### 13.2 Rules for agents working in this repository

1. **Never alter a formula marked [parity]** without an explicit instruction. These values are money.
2. **Never enable `fallbackToDestructiveMigration`.** There is no server backup; a destructive migration is permanent data loss.
3. **Never add a networking dependency.** Retrofit, OkHttp, Ktor client, Firebase, and analytics SDKs are all prohibited by NFR-1 and SEC-1.
4. **Never represent money as `Float` or `Double`.**
5. **Keep the domain layer free of Android imports.** If a domain file needs `android.*` or `androidx.*`, the design is wrong.
6. **Write the test alongside the code**, not in a later cleanup task.
7. **Prefer adding to `BudgetMath`** over embedding arithmetic in a ViewModel or DAO.
8. When a requirement is ambiguous, implement the reference app's observable behaviour and record the ambiguity in [§17](#17-open-questions) rather than inventing a rule.

---

## 14. Implementation plan

Seven phases. Each ends in a state that builds, tests green, and is manually demonstrable.

```mermaid
gantt
    title Implementation phases
    dateFormat X
    axisFormat %s
    section Foundation
    P1 Project scaffold        :p1, 0, 2
    P2 Data layer              :p2, after p1, 3
    section Core domain
    P3 Budget engine           :p3, after p2, 3
    section Features
    P4 Transactions & categories :p4, after p3, 3
    P5 Budgets & dashboard     :p5, after p4, 3
    P6 Reports & charts        :p6, after p5, 2
    section Hardening
    P7 Lock, backup, polish    :p7, after p6, 3
```

**Phase 1 — Project scaffold.** Gradle KTS with a version catalog, Hilt, Compose, Material 3 theme in light and dark, single activity, bottom navigation with five empty destinations, StrictMode in debug, and the manifest permission assertion test. *Exit criterion: the app installs and navigates between five placeholder screens.*

**Phase 2 — Data layer.** Room entities, DAOs, converters, database class with `exportSchema = true`, default-category seeding on first launch, DataStore settings, and repository implementations for categories and transactions. *Exit criterion: instrumented tests create, read, update, and delete categories and transactions; seeding is verified idempotent.*

**Phase 3 — Budget engine.** `BudgetMath`, `ensureBudgetMonth` with its transactional guarantees, the month view assembly, plan replacement, and month closing — all behind repository interfaces, with no UI. *Exit criterion: the full rollover scenario from §10.5 passes, and every `BudgetMathTest` case in §12.1 is green.*

**Phase 4 — Transactions and categories UI.** Both screens complete with add, edit, delete-with-confirmation, month filtering, paging, validation, and empty/error states. *Exit criterion: a user can record a month of real transactions entirely through the UI.*

**Phase 5 — Budgets and dashboard UI.** The budget editor with live draft remaining and close-month, then the dashboard with hero card, stat cards, quick actions, needs-attention, and recent transactions. *Exit criterion: the §10.5 worked example is reproducible by hand in the running app, showing the same numbers.*

**Phase 6 — Reports and charts.** The `BudgetVsActualChart` Compose component, both report tables, range validation, and the 24-month cap. *Exit criterion: a three-month report renders correct totals and both charts.*

**Phase 7 — Lock, backup, and polish.** PIN and biometric lock, export and import with both modes and optional encryption, erase-all-data, Settings, accessibility pass, R8 configuration, and release build verification. *Exit criterion: export from a populated app, erase, import, and confirm the state matches exactly.*

---

## 15. Development tasks

Tasks are ordered by dependency. Each is small enough to complete and verify in one sitting.

### Phase 1 — Scaffold

**T-101 — Create the Gradle project**
Files: `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/main/AndroidManifest.xml`
Dependencies: none
Acceptance: `minSdk 26`, `targetSdk 36`, `compileSdk 36`, Kotlin 2.1+, Compose compiler plugin, application id `com.ypk.financetracker`. All dependency versions declared in the version catalog.
Verify: `./gradlew assembleDebug` succeeds.

**T-102 — Add Hilt and the Application class**
Files: `FinanceTrackerApp.kt`, `MainActivity.kt`, `di/DispatcherModule.kt`
Dependencies: T-101
Acceptance: `@HiltAndroidApp` and `@AndroidEntryPoint` in place; `DispatcherModule` provides qualified IO and Default dispatchers.
Verify: app launches; a smoke test injects a dispatcher.

**T-103 — Theme and design tokens**
Files: `ui/theme/Color.kt`, `Type.kt`, `Theme.kt`
Dependencies: T-101
Acceptance: light and dark schemes, dynamic colour on API 31+, semantic `expense`/`income`/`warning` colours exposed through a custom `LocalSemanticColors` composition local.
Verify: a preview renders both themes.

**T-104 — Navigation shell**
Files: `ui/navigation/AppNavHost.kt`, `Destinations.kt`, `ui/component/AppScaffold.kt`
Dependencies: T-102, T-103
Acceptance: five bottom-nav destinations with icons and labels matching the reference app; state preserved across tab switches; Settings reachable from the top app bar.
Verify: Compose UI test navigates to each destination and asserts its title.

**T-105 — Guardrails: StrictMode and the permission assertion**
Files: `FinanceTrackerApp.kt`, `app/src/test/.../ManifestPermissionTest.kt`
Dependencies: T-102
Acceptance: StrictMode enabled in debug with disk-read, disk-write, and network detection; the test parses the merged manifest and fails if `INTERNET` is present.
Verify: temporarily adding the permission makes `./gradlew test` fail.

### Phase 2 — Data layer

**T-201 — Room entities and converters**
Files: `data/local/entity/*.kt`, `data/local/converter/Converters.kt`
Dependencies: T-101
Acceptance: four entities exactly as specified in §8.2, including every index and foreign key.
Verify: the project compiles and Room generates the schema JSON.

**T-202 — Database class and DI**
Files: `data/local/FinanceDatabase.kt`, `di/DatabaseModule.kt`, `app/schemas/` committed
Dependencies: T-201, T-102
Acceptance: `version = 1`, `exportSchema = true`, foreign key enforcement on, **no** `fallbackToDestructiveMigration`.
Verify: an instrumented test opens the database and confirms the four tables exist.

**T-203 — DAOs**
Files: `data/local/dao/CategoryDao.kt`, `TransactionDao.kt`, `BudgetMonthDao.kt`, `BudgetItemDao.kt`
Dependencies: T-202
Acceptance: all queries from §8.4 implemented; list reads return `Flow`; ordering matches FR-C-5 and FR-T-3.
Verify: instrumented DAO tests cover each query including month boundaries and a leap-year February.

**T-204 — Category seeding**
Files: `data/seed/DefaultCategories.kt`, `data/repository/CategoryRepositoryImpl.kt`
Dependencies: T-203
Acceptance: the 11 categories from FR-C-1 with the exact names and types; seeding runs only when the table is empty.
Verify: a test runs seeding twice and asserts exactly 11 rows.

**T-205 — Category repository and use cases**
Files: `domain/repository/CategoryRepository.kt`, `domain/usecase/category/*.kt`, `data/repository/CategoryRepositoryImpl.kt`
Dependencies: T-204
Acceptance: FR-C-3 through FR-C-9 implemented; `DuplicateCategory` and `CategoryInUse` returned as `DomainError`, never as raw SQLite exceptions.
Verify: repository tests cover duplicate rejection, the delete guard, and the FR-C-9 type cascade.

**T-206 — Transaction repository and use cases**
Files: `domain/repository/TransactionRepository.kt`, `domain/usecase/transaction/*.kt`, `data/repository/TransactionRepositoryImpl.kt`
Dependencies: T-205
Acceptance: FR-T-1 through FR-T-8; `type` derived from the category on both create and update; paging via `PagingSource`.
Verify: tests confirm type derivation, `CategoryNotFound`, note trimming to `null`, and ordering.

**T-207 — Settings DataStore**
Files: `data/prefs/SettingsDataStore.kt`
Dependencies: T-102
Acceptance: theme mode, lock-enabled flag, and biometric-enabled flag exposed as `Flow` with suspend setters.
Verify: a test writes and reads each key.

### Phase 3 — Budget engine

**T-301 — `BudgetMath`**
Files: `domain/budget/BudgetMath.kt`, `domain/model/BudgetSummary.kt`
Dependencies: none beyond Kotlin
Acceptance: §5.6 implemented exactly; the object has no Android or Room imports.
Verify: `BudgetMathTest` covers every case listed in §12.1, including the two ported `computePoolUsage` assertions.

**T-302 — `ensureBudgetMonth`**
Files: `data/repository/BudgetRepositoryImpl.kt`
Dependencies: T-203, T-301
Acceptance: FR-B-2, FR-B-3, FR-B-4 — runs in one transaction, copies the previous month's items, computes the inherited pool via `BudgetMath.nextMonthPool`, and is idempotent under concurrency.
Verify: a test launching 10 concurrent coroutines for the same month asserts exactly one row is created.

**T-303 — Budget month view**
Files: `domain/usecase/budget/ObserveBudgetMonth.kt`, `BudgetRepositoryImpl.kt`
Dependencies: T-302
Acceptance: returns every expense category including unbudgeted ones with `plannedMinor = 0`, sorted by name; spend aggregated in SQL, not in Kotlin; emits a new value when a relevant transaction changes.
Verify: a Turbine test adds a transaction and asserts the `Flow` re-emits with updated `spentMinor`.

**T-304 — Save budget plan**
Files: `domain/usecase/budget/SaveBudgetPlan.kt`, `BudgetRepositoryImpl.kt`
Dependencies: T-303
Acceptance: FR-B-5 through FR-B-7 — atomic delete-then-insert, duplicate `categoryId` de-duplicated last-write-wins, non-expense or unknown category rejected with `InvalidBudgetCategory` and nothing written.
Verify: a test submitting one valid and one invalid item asserts the month's items are unchanged.

**T-305 — Close month**
Files: `domain/usecase/budget/CloseBudgetMonth.kt`
Dependencies: T-304
Acceptance: FR-B-8 — stamps `closedAt` and materializes the next month in the same transaction.
Verify: the §10.5 rollover scenario passes end to end with all four February assertions.

**T-306 — Report generation**
Files: `domain/usecase/report/GenerateMonthlyReport.kt`, `data/repository/ReportRepositoryImpl.kt`
Dependencies: T-305
Acceptance: FR-R-1 through FR-R-6 — `ensureMonthRange` materializes missing months in ascending order first (ADR-005); income and expense totals from a single grouped SQL query; category totals sorted by spend descending; range validated and capped at 24 months.
Verify: a three-month fixture asserts every column of every row, plus `InvalidMonthRange` and `MonthRangeTooLarge`.

### Phase 4 — Transactions and categories UI

**T-401 — Shared UI components**
Files: `ui/component/MoneyText.kt`, `CompactMoneyText.kt`, `MonthPicker.kt`, `ConfirmDialog.kt`, `EmptyState.kt`, `ErrorCard.kt`, `LoadingSkeleton.kt`
Dependencies: T-103
Acceptance: `MoneyText` implements FR-M-3; `CompactMoneyText` implements FR-D-7; `ConfirmDialog` takes title, body, destructive-action label, and cancel.
Verify: unit tests on both formatters covering zero, negative, 999, 1,000, 999,999, 1,000,000, and 1,250,000.

**T-402 — Categories screen**
Files: `ui/categories/CategoriesScreen.kt`, `CategoriesViewModel.kt`, `CategoryEditSheet.kt`
Dependencies: T-205, T-401, T-104
Acceptance: the §10.2 Categories spec, including the seed/custom badge, section ordering, and the FR-C-7 in-use error dialog.
Verify: a UI test creates, renames, and attempts to delete an in-use category, asserting the error message.

**T-403 — Transactions screen**
Files: `ui/transactions/TransactionsScreen.kt`, `TransactionsViewModel.kt`, `TransactionEditSheet.kt`
Dependencies: T-206, T-401
Acceptance: the §10.2 Transactions spec, including month filtering, paging at 50 rows, delete confirmation, and inline validation.
Verify: a UI test adds a transaction and asserts it appears with the correct derived type; a second test cancels a delete and asserts the row survives.

### Phase 5 — Budgets and dashboard UI

**T-501 — Budgets screen**
Files: `ui/budgets/BudgetsScreen.kt`, `BudgetsViewModel.kt`
Dependencies: T-304, T-305, T-401
Acceptance: the §10.2 Budgets spec, including the four summary cards, live draft-based remaining, unsaved-changes prompt, and the close-month confirmation.
Verify: a UI test types a planned value and asserts remaining updates before saving.

**T-502 — Dashboard screen**
Files: `ui/dashboard/DashboardScreen.kt`, `DashboardViewModel.kt`, `HeroCard.kt`, `AttentionList.kt`, `RecentTransactionsList.kt`
Dependencies: T-303, T-401
Acceptance: FR-D-1 through FR-D-8 exactly, including the `999` ratio rule for zero-planned categories in the attention sort.
Verify: a ViewModel test with a fixture asserts the health label, progress percentage, and the exact ordering and membership of the attention list.

**T-503 — Adaptive expanded layout**
Files: `ui/dashboard/DashboardExpanded.kt`
Dependencies: T-502
Acceptance: at expanded window width, the dashboard additionally shows the per-category budget table and income/expense/net cards.
Verify: a UI test at a tablet window size asserts the table is present.

### Phase 6 — Reports and charts

**T-601 — `BudgetVsActualChart`**
Files: `ui/component/BudgetVsActualChart.kt`
Dependencies: T-401
Acceptance: paired Budget/Actual bars drawn on `Canvas`, legend, over-budget bars tinted red, horizontal scroll beyond the viewport, compact value labels, empty state, and a `contentDescription` summarizing the series for screen readers.
Verify: a screenshot test at three data sizes plus an accessibility assertion.

**T-602 — Reports screen**
Files: `ui/reports/ReportsScreen.kt`, `ReportsViewModel.kt`
Dependencies: T-306, T-601
Acceptance: the §10.2 Reports spec — results appear only after an explicit run, both charts render, both tables render with the correct red highlighting.
Verify: a UI test runs a three-month report and asserts one row per month.

### Phase 7 — Lock, backup, and polish

**T-701 — PIN storage**
Files: `data/security/PinStore.kt`
Dependencies: T-207
Acceptance: FR-L-3 and SEC-4, SEC-5, SEC-7 — PBKDF2-HMAC-SHA256 at 120,000+ iterations, 16-byte salt, `EncryptedSharedPreferences`, constant-time comparison, key material zeroed.
Verify: tests confirm a correct PIN verifies, a wrong PIN fails, and no plaintext PIN appears anywhere in the preferences file.

**T-702 — Lock screen and lifecycle gating**
Files: `ui/lock/LockScreen.kt`, `LockViewModel.kt`, `MainActivity.kt`
Dependencies: T-701
Acceptance: FR-L-1, FR-L-2, FR-L-4 through FR-L-8 — biometric prompt with PIN fallback, 60-second background threshold, escalating cooldown that never wipes data, `FLAG_SECURE` applied when the lock is enabled.
Verify: a UI test with the lock enabled asserts content is unreachable until unlocked; a unit test asserts the cooldown schedule.

**T-703 — Backup export**
Files: `domain/usecase/backup/ExportBackup.kt`, `data/backup/BackupDto.kt`, `BackupSerializer.kt`, `BackupCrypto.kt`
Dependencies: T-206, T-306
Acceptance: FR-X-1 through FR-X-4 and SEC-6 — SAF destination, correct default filename, the exact JSON shape from §9.5, optional AES-256-GCM with a fresh IV.
Verify: a test exports a populated database and validates the JSON against the schema, plaintext and encrypted.

**T-704 — Backup import**
Files: `domain/usecase/backup/ImportBackup.kt`
Dependencies: T-703
Acceptance: FR-X-5 through FR-X-7 and SEC-11 — Replace and Merge modes, full validation before any write, single transaction, version rejection, 50 MB cap, legacy ISO-timestamp dates converted to local calendar dates.
Verify: a round-trip test asserts identical domain state; malformed, truncated, and future-version files each fail cleanly with data untouched.

**T-705 — Settings screen**
Files: `ui/settings/SettingsScreen.kt`, `SettingsViewModel.kt`
Dependencies: T-702, T-704
Acceptance: the §10.2 Settings spec, including the typed `DELETE` confirmation for erase-all-data (FR-X-8) and the About statement about local-only storage.
Verify: a UI test asserts erase requires the typed word and that categories are re-seeded afterwards.

**T-706 — Accessibility and localization pass**
Files: `res/values/strings.xml`, all screens
Dependencies: T-705
Acceptance: NFR-8 and NFR-9 — no hard-coded user-facing strings, every icon-only control has a content description, all touch targets at least 48 dp, layouts survive 200% font scale, overspend conveyed by label as well as colour.
Verify: Accessibility Scanner reports no critical issues; a UI test at `fontScale = 2.0` asserts no clipped text.

**T-707 — Release hardening**
Files: `app/build.gradle.kts`, `proguard-rules.pro`, `AndroidManifest.xml`
Dependencies: T-706
Acceptance: SEC-2, SEC-3, SEC-8, NFR-12 — R8 minification and resource shrinking, logs stripped, `allowBackup="false"`, `dataExtractionRules` set, nothing exported except the launcher activity, release APK under 12 MB.
Verify: `./gradlew assembleRelease` succeeds, the APK installs and runs, `aapt dump badging` confirms the permission set, and the size budget is met.

---

## 16. Acceptance criteria

The release is complete when all of the following hold.

### 16.1 Functional

- **AC-1** — A fresh install opens to a dashboard with the 11 default categories available and no crash.
- **AC-2** — A user can add an expense, see it in the transaction list, and see the dashboard "Spent" figure increase by the same amount.
- **AC-3** — A transaction's income/expense nature always matches its category's type, including after the category is changed.
- **AC-4** — Deleting a category used by a transaction or a budget item is blocked with the message from FR-C-7.
- **AC-5** — Setting a plan for month `M` and then opening `M+1` shows the same plan copied forward.
- **AC-6** — The §10.5 worked example reproduces exactly in the running app: February shows a 35,000 pool; after the described spending it shows overspent 20,000, pool used 20,000, pool remaining 15,000, and effective deficit 0.
- **AC-7** — The dashboard health label follows FR-D-2 in all three states, with the matching message from FR-D-3.
- **AC-8** — A three-month report returns correct income, expense, net, planned, spent, and deficit per month, and category totals sorted by spend descending.
- **AC-9** — Both charts render correctly with 1, 3, and 24 data groups, and show the empty state with none.
- **AC-10** — Export produces a file that, after "Erase all data" and a Replace import, restores the application to a state indistinguishable from before.
- **AC-11** — Merge import of the same file twice does not duplicate any row.
- **AC-12** — With the lock enabled, the app content is unreachable on cold start until the PIN or biometric succeeds.

### 16.2 Non-functional

- **AC-13** — The merged release manifest contains no `INTERNET` permission, verified by an automated test.
- **AC-14** — Every feature works with the device in airplane mode.
- **AC-15** — With 20,000 seeded transactions, the dashboard loads in under 1.5 s and the transaction list scrolls without dropped frames on a mid-range device.
- **AC-16** — Domain-layer line coverage is at or above 90%, enforced by the build.
- **AC-17** — `./gradlew test`, `./gradlew connectedAndroidTest`, and `./gradlew lint` all pass with no warnings introduced by this codebase.
- **AC-18** — Accessibility Scanner reports no critical issues on any screen.
- **AC-19** — Light and dark themes are both complete, with no unreadable text in either.
- **AC-20** — The release APK is under 12 MB.

### 16.3 Parity

- **AC-21** — Every fixture in `parity-fixtures.json` produces identical `BudgetSummary` output in the Kotlin and TypeScript implementations.
- **AC-22** — Every rule marked **[parity]** in [§5](#5-functional-requirements) has at least one test asserting it.

---

## 17. Open questions

Items needing a decision. None block the start of Phase 1; each is flagged with the phase by which it must be resolved.

| # | Question | Assumption used in this spec | Needed by |
|---|---|---|---|
| **Q-1** | Should the Room database be encrypted at rest with SQLCipher? | **No** for v1. Android's sandbox plus full-disk encryption covers the realistic threat model, and SQLCipher adds roughly 4 MB and a measurable query cost. Encrypted export (FR-X-4) protects the artifact that actually leaves the device. | Phase 2 |
| **Q-2** | Is the application id `com.ypk.financetracker` correct, and what is the Play Store listing name? | Used throughout this spec. Trivially changed before the first release, effectively permanent afterwards. | Phase 1 |
| **Q-3** | Should closed months become read-only? | **No** — matching the reference app, where `closedAt` is purely informational. Making them read-only would prevent legitimate back-dated corrections. | Phase 3 |
| **Q-4** | Should spending in an expense category with no budget item count toward the budget summary? | **No** — preserving FR-BM-1. This is arguably a defect (untracked spending is invisible to budget health), but changing it would break parity. A future "unbudgeted spending" callout on the dashboard could surface it without altering the arithmetic. | Phase 3 |
| **Q-5** | Should the app support multiple local profiles? | **No** for v1. Note that adding it later requires a `profileId` column on all four tables and a migration, so it is worth confirming now if it is likely. | Phase 2 |
| **Q-6** | Is MMK-only acceptable, and is one minor unit really one kyat? | Yes, per FR-M-1, matching the reference. Confirm that no sub-kyat precision is ever needed, because changing it later requires migrating every stored amount. | Phase 2 |
| **Q-7** | Should Burmese (`my`) localization ship in v1? | **No** — English only, with all strings externalized so translation is a drop-in later. | Phase 7 |
| **Q-8** | Is the 24-month report cap (FR-R-6) acceptable? | Assumed yes. Two years covers year-over-year comparison, and the chart becomes unreadable beyond it. | Phase 6 |
| **Q-9** | Should the app offer scheduled automatic exports as a reminder-driven prompt? | Out of scope for v1 (no notifications). Worth revisiting, since a manual-only backup that users forget to run is a real data-loss risk. | Post-v1 |
| **Q-10** | Should import support the reference web app's export format directly, if one exists? | Assumed not needed; the reference app has no export feature. If a database dump can be produced, a one-time converter script would be more appropriate than in-app support. | Phase 7 |

---

## 18. Traceability

Mapping from reference-app artifacts to this specification, for anyone cross-checking behaviour against the original source.

| Reference artifact | Android equivalent | Section |
|---|---|---|
| `server/src/services/budget-service.ts` → `computePoolUsage` | `BudgetMath.computePoolUsage` | §5.6, §9.4 |
| `budget-service.ts` → `buildSnapshot` | `BudgetMath.summarize` | §5.6 |
| `budget-service.ts` → `ensureBudgetMonth` | `BudgetRepository.ensureBudgetMonth` | FR-B-2 – FR-B-4 |
| `budget-service.ts` → `getBudgetMonthView` | `ObserveBudgetMonth` | FR-B-1, §9.3 |
| `budget-service.ts` → `replaceBudgetItems` | `SaveBudgetPlan` | FR-B-5 – FR-B-7 |
| `budget-service.ts` → `closeBudgetMonth` | `CloseBudgetMonth` | FR-B-8, §10.5 |
| `budget-service.ts` → `getMonthlyReport` | `GenerateMonthlyReport` | §5.7, ADR-005 |
| `server/src/utils/date.ts` | `YearMonth` helpers + epoch-day conversion | FR-M-4 – FR-M-6, ADR-006 |
| `server/src/services/seed.ts` | `DefaultCategories` | FR-C-1 |
| `server/src/routes/auth.ts` | **Removed** — replaced by the app lock | ADR-002, §5.2 |
| `server/src/routes/categories.ts` | `CategoryRepository` + use cases | §5.3 |
| `server/src/routes/transactions.ts` | `TransactionRepository` + use cases | §5.4 |
| `server/prisma/schema.prisma` | Room entities, minus `User` and `userId` | §8 |
| `shared/src/index.ts` | `domain/model` | §9.1 |
| `client/src/pages/DashboardPage.tsx` | `ui/dashboard` | §5.8, §10.2 |
| `client/src/pages/TransactionsPage.tsx` | `ui/transactions` | §10.2 |
| `client/src/pages/CategoriesPage.tsx` | `ui/categories` | §10.2 |
| `client/src/pages/BudgetsPage.tsx` | `ui/budgets` | §10.2 |
| `client/src/pages/ReportsPage.tsx` | `ui/reports` | §10.2 |
| `client/src/components/BudgetVsActualChart.tsx` | `ui/component/BudgetVsActualChart` | T-601 |
| `client/src/utils/format.ts` | `MoneyText`, `CompactMoneyText` | FR-M-3, FR-D-7 |
| `server/tests/budget-math.test.ts` | `BudgetMathTest`, rollover repository test | §12.1 |
| `Sr.Claude_Engineer_review.md` P0/P1 findings | Addressed or made non-applicable | §11.1, FR-B-4, FR-T-8, §9.2 |
