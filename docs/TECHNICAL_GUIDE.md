# Expense Tracker: Technical Guide

This document explains **every technical decision in the app**: what each technology is, how it works, how it is used here, and **why** it was chosen over the alternatives.
It is written so you can understand (and explain in an interview) every part of the codebase.

---

## Table of contents

1. [What the app does](#1-what-the-app-does)
2. [Tech stack at a glance](#2-tech-stack-at-a-glance)
3. [Multi-module architecture](#3-multi-module-architecture)
4. [Build system: Gradle, version catalog, convention plugins](#4-build-system)
5. [Clean architecture layers and data flow](#5-clean-architecture-layers-and-data-flow)
6. [MVVM + MVI hybrid](#6-mvvm--mvi-hybrid)
7. [Kotlin concepts used](#7-kotlin-concepts-used)
8. [Jetpack Compose UI](#8-jetpack-compose-ui)
9. [Navigation](#9-navigation)
10. [Dependency injection with Hilt](#10-dependency-injection-with-hilt)
11. [Data layer: Room, migrations, repositories](#11-data-layer)
12. [Handling money correctly](#12-handling-money-correctly)
13. [Security, in depth](#13-security-in-depth)
14. [Category design](#14-category-design)
15. [Testing](#15-testing)
16. [Building, signing and releasing](#16-building-signing-and-releasing)
17. [Automatic tracking: bank SMS, WorkManager, reminders](#17-automatic-tracking-bank-sms-workmanager-reminders)
18. [Future: Firebase / Supabase sync](#18-future-firebase--supabase-sync)
19. [Glossary](#19-glossary)

---

## 1. What the app does

A personal expense tracker that replaces a Google Sheet with these columns:

| Sheet column | In the app | Notes |
|---|---|---|
| Amount | `Transaction.amount` (`Money`) | Stored in paise (see §12) |
| From | `Account` | SBI, HDFC, ICICI, Credit card, Hand cash, plus any you add |
| Type | `Category` | 22 expense + 4 income categories (see §14) |
| Date | `Transaction.date` (`LocalDate`) | Date picker, plus "Today"/"Yesterday" shortcuts |
| For | `Transaction.note` | Free text, up to 120 characters |
| Pivot table | Overview tab | Spent / Received / Net, broken down by category and by account |

**Screens**

- **Lock screen**: biometric or PIN unlock.
- **Overview**: month switcher, summary card, "where the money went" with % bars, totals by account, recent entries.
- **Transactions**: search, filter chips (Expense/Income, account, category), list grouped by day with daily totals.
- **New/Edit entry**: Expense/Income toggle, large amount field, account chips, category chips, date, note, delete.
- **Settings**: app lock on/off, auto-lock timeout, "Lock now", manage Accounts, manage Categories, and a card explaining how the data is protected.

**Constraints from the brief:** Kotlin, multi-module, Compose, Hilt (required), MVVM/MVI mix, fully offline for now, cloud sync later, and banking data that must be protected.

---

## 2. Tech stack at a glance

| Area | Technology | Version | Why this one |
|---|---|---|---|
| Language | Kotlin | 2.2.10 | Official Android language: null-safety, coroutines, concise |
| Build | Gradle + Android Gradle Plugin | 9.5 / 9.3.3 | Standard Android build; AGP 9 has Kotlin built in |
| UI | Jetpack Compose + Material 3 | BOM 2026.02.01 | Declarative UI, less code than XML, modern design system |
| DI | Hilt (on Dagger) | 2.60.1 | Compile-time DI, Android-aware scopes, required by the brief |
| Annotation processing | KSP | 2.3.12 | Up to 2× faster than KAPT, needed by Room and Hilt |
| Async | Kotlin Coroutines + Flow | 1.10.2 | Structured concurrency, reactive streams from the DB |
| Database | Room | 2.8.5 | Type-safe SQLite, compile-time-checked queries, Flow support |
| DB encryption | SQLCipher for Android | 4.22.0 | Industry-standard full-database AES-256 encryption |
| Settings storage | DataStore (core) | 1.3.0 | Async and transactional; replaces SharedPreferences |
| Serialization | kotlinx.serialization | 1.9.0 | Settings JSON and type-safe navigation routes |
| Navigation | Navigation Compose | 2.10.2 | Back stack, type-safe routes, saved state |
| Auth | AndroidX Biometric | 1.4.0 | One API for fingerprint, face and device PIN/pattern |
| Key storage | Android Keystore | platform | Hardware-backed keys that cannot be exported |
| Lifecycle | Lifecycle (ViewModel, Process) | 2.11.0 | ViewModels, lifecycle-aware collection, app foreground/background |
| Home-screen widget | Jetpack Glance (appwidget + material3) | 1.2.0 | Compose-style widget code instead of hand-written RemoteViews |
| Shrinking | R8 | in AGP | Removes unused code and obfuscates the release build |

**SDK levels:** `minSdk 26` (Android 8.0), `targetSdk 37`, `compileSdk 37`, Java 17 bytecode.

- *Why minSdk 26?* `java.time` (`LocalDate`, `YearMonth`) is built in from API 26, so no desugaring is needed. Keystore AES-GCM is reliable from 23+. Android 8+ covers almost every active device.

---

## 3. Multi-module architecture

### 3.1 The concept

A **module** is a separately compiled unit with its own `build.gradle.kts`. Instead of one giant `app` module, the code is split by **layer** (core) and by **feature**.

### 3.2 Why modularize?

| Benefit | What it means here |
|---|---|
| **Enforced boundaries** | A feature *cannot* touch the database directly. It doesn't depend on `core:database`, so the compiler refuses. |
| **Faster builds** | Gradle recompiles only changed modules and reuses cached outputs. Change a dashboard screen and only `feature:dashboard` + `app` rebuild. |
| **Parallel builds** | Independent modules compile at the same time (`org.gradle.parallel=true`). |
| **Encapsulation** | `internal` classes (e.g. repository implementations) are invisible outside their module. |
| **Replaceability** | Swapping offline storage for Supabase later is done in `core:data`. No UI module changes. |
| **Testability** | `core:model` and `core:domain` are pure JVM and their tests run in milliseconds without an emulator. |

### 3.3 The modules

```
ExpenseTracking/
├── app/                      Entry point: Application, MainActivity, NavHost, lock overlay
├── build-logic/convention/   Gradle convention plugins (shared build config)
├── core/
│   ├── model/      (JVM)     Plain data types: Money, Account, Category, Transaction...
│   ├── domain/     (JVM)     Repository interfaces + use cases (business rules)
│   ├── data/                 Repository implementations (offline-first)
│   ├── database/             Room + SQLCipher: entities, DAOs, migrations, seed data
│   ├── datastore/            Encrypted settings (DataStore)
│   ├── security/             Keystore keys, AES-GCM cipher, DB passphrase, biometrics
│   ├── common/               Coroutine dispatchers, app-wide scope, Clock
│   └── ui/                   Theme, MVI base class, shared composables, formatters
└── feature/
    ├── lock/                 App lock manager + lock screen
    ├── dashboard/            Monthly overview
    ├── transactions/         List + add/edit form
    └── settings/             Settings, manage accounts & categories
```

### 3.4 Dependency graph

```mermaid
graph TD
    app --> feature_lock[feature:lock]
    app --> feature_dashboard[feature:dashboard]
    app --> feature_transactions[feature:transactions]
    app --> feature_settings[feature:settings]
    app --> core_data[core:data]

    feature_lock --> core_ui[core:ui]
    feature_dashboard --> core_ui
    feature_transactions --> core_ui
    feature_settings --> core_ui
    feature_lock --> core_domain[core:domain]
    feature_dashboard --> core_domain
    feature_transactions --> core_domain
    feature_settings --> core_domain
    feature_lock --> core_security[core:security]
    feature_settings --> core_security

    core_data --> core_domain
    core_data --> core_database[core:database]
    core_data --> core_datastore[core:datastore]
    core_database --> core_security
    core_datastore --> core_security
    core_domain --> core_model[core:model]
    core_ui --> core_model
```

**The rules that keep the architecture clean:**

1. **Features never depend on other features.** Navigation between them is wired in `app` (for example, Settings receives an `onLockNow` lambda instead of importing `feature:lock`).
2. **Features depend on `core:domain` (interfaces), never on `core:data` (implementations).** Hilt connects the two at runtime.
3. **`core:model` and `core:domain` have no Android dependencies.** They are plain Kotlin/JVM, so business logic is portable and fast to test.

### 3.5 Why `core:model` and `core:domain` are JVM modules

They use the `expense.jvm.library` plugin (Kotlin/JVM, not Android). This means:

- They **can't** accidentally use `Context`, `Log` or other Android classes, so business logic stays pure.
- Their unit tests run on the plain JVM, with no Robolectric and no emulator.
- They could be reused for a backend or a Kotlin Multiplatform app later.

---

## 4. Build system

### 4.1 Version catalog (`gradle/libs.versions.toml`)

Every library and plugin version is defined in **one file**:

```toml
[versions]
room = "2.8.5"

[libraries]
room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
```

Modules then write `implementation(libs.room.runtime)`.

**Why:** no version drift between modules, type-safe accessors with IDE autocomplete, and one place to upgrade.

### 4.2 Convention plugins (`build-logic/`)

**The problem:** 12 modules each repeating `compileSdk`, `minSdk`, Java version, Compose setup and Hilt setup leads to copy-paste errors.

**The solution:** `build-logic` is an *included build* that defines our own Gradle plugins. Each one is a Kotlin class:

| Plugin id | What it applies |
|---|---|
| `expense.android.application` | `com.android.application` + SDK levels + Java 17 |
| `expense.android.library` | `com.android.library` + SDK levels + Java 17 + test deps |
| `expense.android.compose` | Compose compiler plugin, `buildFeatures.compose`, Compose BOM + Material 3 |
| `expense.hilt` | KSP + Hilt plugin + `hilt-android` / `hilt-compiler` |
| `expense.android.room` | Room plugin + KSP + Room deps + schema export directory |
| `expense.android.feature` | library + compose + hilt + serialization + `core:ui/domain/model` + navigation + lifecycle |
| `expense.jvm.library` | Kotlin/JVM + Java 17 + test deps |

So a whole feature module's build file is just:

```kotlin
plugins { alias(libs.plugins.expense.android.feature) }
android { namespace = "com.example.expensetracking.feature.dashboard" }
```

This is the same pattern Google uses in its *Now in Android* reference app.

**Why the root `build.gradle.kts` lists every plugin with `apply false`:** it loads AGP, Kotlin, KSP, Hilt and Room once, on the root classloader. The convention plugins compile against them as `compileOnly`, and at runtime they all share the same classes. Without this you get "plugin loaded twice / class not found" errors.

### 4.3 Other build details

- **AGP 9 built-in Kotlin:** AGP 9 compiles Kotlin itself, so no `org.jetbrains.kotlin.android` plugin is needed.
- **KSP (Kotlin Symbol Processing):** Room and Hilt generate code at compile time (DAO implementations, DI graphs). KSP reads Kotlin directly, unlike KAPT, which had to generate Java stubs first, so it is much faster.
- **Type-safe project accessors** (`enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")`): `implementation(projects.core.data)` instead of `project(":core:data")`, so typos are compile errors. This is also why the root project name is `ExpenseTracking` (no spaces allowed).
- **Configuration cache + build cache + parallel** (`gradle.properties`) speed up repeated builds.
- **Room schema export** (`core/database/schemas/*.json`): Room writes the exact schema of every DB version to JSON. These files are checked in and used by the migration test (§15).

---

## 5. Clean architecture layers and data flow

### 5.1 The three layers

```
┌─────────────────────────────────────────────────────┐
│ UI layer        Composable screens + ViewModels     │  feature/*, core/ui
│                 "How it looks, what the user did"    │
├─────────────────────────────────────────────────────┤
│ Domain layer    Use cases + repository interfaces   │  core/domain, core/model
│                 "The business rules"                 │
├─────────────────────────────────────────────────────┤
│ Data layer      Repository implementations,          │  core/data, core/database,
│                 Room DAOs, DataStore, crypto         │  core/datastore, core/security
│                 "Where and how data is stored"       │
└─────────────────────────────────────────────────────┘
```

Dependencies point **inwards/downwards only**. The domain layer knows nothing about Room, Compose or Android. This is the **Dependency Inversion Principle**: the domain defines `interface TransactionRepository`, and the data layer provides `OfflineTransactionRepository : TransactionRepository`.

### 5.2 Walkthrough: saving an expense

```mermaid
sequenceDiagram
    participant U as User
    participant S as TransactionEditorScreen
    participant VM as TransactionEditorViewModel
    participant UC as SaveTransactionUseCase
    participant R as OfflineTransactionRepository
    participant DAO as TransactionDao (Room)
    participant DB as SQLCipher DB

    U->>S: taps "Save"
    S->>VM: onIntent(Save)
    VM->>VM: setState { isSaving = true }
    VM->>UC: invoke(amountText, kind, accountId, ...)
    UC->>UC: validate (amount > 0, account, category, note length)
    UC->>R: save(TransactionInput)
    R->>DAO: upsert(TransactionEntity)
    DAO->>DB: INSERT ... ON CONFLICT DO UPDATE (encrypted on disk)
    UC-->>VM: SaveTransactionResult.Saved(id)
    VM-->>S: effect Saved
    S->>S: onDone() → pop back stack
```

### 5.3 Walkthrough: the dashboard updates itself

There is **no manual refresh** anywhere. Room DAOs return `Flow<List<...>>`. When any row in `transactions` changes, Room re-runs the query and emits the new list:

```
DB write → Room invalidation → DAO Flow emits → repository maps to models
→ ObserveMonthlySummaryUseCase recalculates → DashboardViewModel updates state
→ Compose recomposes only the changed parts of the screen
```

This is called **reactive / single source of truth**: the database is the truth, and the UI just observes it.

---

## 6. MVVM + MVI hybrid

### 6.1 The two patterns

- **MVVM (Model–View–ViewModel):** the `ViewModel` holds UI data and survives rotation. The View (Compose) observes it. It is Android's officially recommended pattern.
- **MVI (Model–View–Intent):** the UI is a pure function of **one immutable State**. The user's actions are **Intents** sent to a single entry point. One-off events are **Effects**. Data flows in one direction only.

### 6.2 What "the mix" means here

We use a real Jetpack `ViewModel` (MVVM: lifecycle, Hilt injection, `SavedStateHandle`) but structure its API the MVI way. The base class is `core/ui/.../mvi/MviViewModel.kt`:

```kotlin
abstract class MviViewModel<S : UiState, I : UiIntent, E : UiEffect>(initialState: S) : ViewModel() {
    val state: StateFlow<S>          // ONE immutable state for the whole screen
    val effects: Flow<E>             // one-off events (navigate, show prompt)
    abstract fun onIntent(intent: I) // the ONLY way the UI talks to the ViewModel
    protected fun setState(reducer: S.() -> S)
    protected fun sendEffect(effect: E)
}
```

```mermaid
graph LR
    UI[Composable] -- Intent --> VM[ViewModel.onIntent]
    VM -- setState / reducer --> ST[(StateFlow&lt;State&gt;)]
    ST -- collectAsStateWithLifecycle --> UI
    VM -- sendEffect --> EF[Channel&lt;Effect&gt;]
    EF -- CollectEffects --> UI
```

### 6.3 A concrete example (the editor)

```kotlin
data class TransactionEditorUiState(          // State: everything the screen shows
    val kind: TransactionKind, val amountText: String,
    val selectedAccountId: String?, val errors: Set<TransactionFormError>, ...
) : UiState

sealed interface TransactionEditorIntent : UiIntent {   // Intents: everything the user can do
    data class AmountChanged(val text: String) : TransactionEditorIntent
    data class AccountSelected(val id: String) : TransactionEditorIntent
    data object Save : TransactionEditorIntent
}

sealed interface TransactionEditorEffect : UiEffect {   // Effects: happen once
    data object Saved : TransactionEditorEffect
}
```

### 6.4 Why this hybrid?

| Problem in plain MVVM | How the MVI side fixes it |
|---|---|
| Many separate `LiveData`/`StateFlow` fields can get out of sync | One immutable `State` object is always consistent |
| Dozens of public ViewModel methods | One `onIntent()`. The sealed interface lists every possible action in one place |
| "Event fired twice after rotation" bugs (SingleLiveEvent hacks) | `Effects` go through a `Channel`, so each one is delivered exactly once |
| Hard to test | Send an Intent, assert on the State. Deterministic |
| Hard to preview UI | Screens take `state` + `onIntent`, so previews and tests can pass any fake state |

**Why not pure MVI (e.g. Orbit or Redux libraries)?** Too much ceremony for this app. Plain ViewModels with a 40-line base class give the benefits without another dependency. Navigation clicks are passed as simple lambdas (MVVM style), and effects are used only where the ViewModel decides something (e.g. "saved → close").

### 6.5 Route / Screen split

Each feature has two composables:

```kotlin
@Composable fun DashboardRoute(viewModel: DashboardViewModel = hiltViewModel(), ...)  // wires VM
@Composable internal fun DashboardScreen(state: DashboardUiState, onIntent: ...)     // pure UI
```

`Screen` knows nothing about Hilt or ViewModels, so it is stateless, previewable and testable. This is called **state hoisting**.

---

## 7. Kotlin concepts used

| Concept | Where | Why |
|---|---|---|
| **Coroutines** (`suspend`, `viewModelScope.launch`) | All DB/DataStore calls | Async code written sequentially. `viewModelScope` cancels work automatically when the screen is gone, so nothing leaks |
| **Flow** | DAOs, repositories, use cases | A stream of values over time (DB changes) |
| **StateFlow** | `MviViewModel.state` | Always has a current value, emits only on change. Ideal for UI state |
| **Channel** | `MviViewModel.effects` | Delivers each value once to one collector. Ideal for one-off events |
| **`flatMapLatest`** | Dashboard/Transactions month switching | When the month changes, cancel the old month's DB query and switch to the new one |
| **`combine`** | Merge transactions + filters + accounts + categories | Recompute the screen state whenever *any* input changes |
| **Dispatchers** (`IO`, `Default`) | `core:common` (injected) | Injected rather than hard-coded, so tests can swap them |
| **`@JvmInline value class Money`** | `core:model` | Type safety (`Money` ≠ `Long`) with zero runtime cost. It compiles down to a plain `long` |
| **`sealed interface`** | Intents, Effects, `AuthResult`, `SaveTransactionResult` | Exhaustive `when`: the compiler forces you to handle every case |
| **`data class` + `copy()`** | All state | Immutable updates: `state.copy(amountText = "50")` |
| **`data object`** | Routes, simple intents | Singleton with a nice `toString()`, works with serialization |
| **Extension functions** | Mappers (`AccountEntity.toModel()`), nav helpers | Readable conversion without utility classes |
| **`internal`** | Repository impls, DataStore module | Hidden outside the module, enforcing the architecture |

---

## 8. Jetpack Compose UI

### 8.1 Concepts

- **Declarative UI:** you describe *what* the screen looks like for a given state, and Compose figures out *how* to update the views. There are no `findViewById` calls and no manual view mutation.
- **Recomposition:** when the state changes, Compose re-runs only the composables that read that state.
- **`collectAsStateWithLifecycle()`:** collects the ViewModel's `StateFlow` **only while the screen is visible**, which saves battery and avoids work in the background.
- **`remember` / `LaunchedEffect`:** keep values across recompositions and run side effects (e.g. auto-show the biometric prompt once).
- **Lazy lists with `key`s** (`items(list, key = { it.id })`): stable identity, so rows animate and keep state correctly when the list changes.

### 8.2 Design system (`core/ui/theme`)

- **Material 3** with a custom **teal** colour scheme (trust and finance) and an amber accent, with full **light and dark** palettes.
- Dynamic (wallpaper) colour is deliberately off, so the app keeps a consistent brand.
- **Tabular figures** (`fontFeatureSettings = "tnum"`) on all amounts, so digits line up in columns.
- `incomeColor`: green for income, readable in both themes. Expenses show as `−₹500` in normal text colour, not alarming red.
- **Emoji for categories and accounts** instead of an icon library. They are colourful, need zero assets, and users can pick any emoji for new categories. This avoids the very large `material-icons-extended` library (thousands of icons).

### 8.3 Shared components (`core/ui/component`)

`EmojiBadge`, `AmountText`, `MonthSwitcher`, `SectionHeader`, `EmptyState`, `LoadingState` and `TransactionRow` are reused by several features, so the look stays consistent.

### 8.4 Edge-to-edge and insets

`enableEdgeToEdge()` draws behind the status and navigation bars (required for modern Android).
The app's root `Scaffold` uses `contentWindowInsets = WindowInsets(0)` and `consumeWindowInsets(padding)`, so inner screens don't double-pad. This is the standard pattern for nested Scaffolds.

### 8.5 Formatting (`core/ui/format`)

- `MoneyFormatter` uses `NumberFormat` with the **en-IN** locale, which gives Indian digit grouping (₹1,23,456) and shows decimals only when needed.
- `DateFormatter` shows "Today", "Yesterday" or "Thu, 24 Dec", and adds the year only when it isn't the current one.

---

## 9. Navigation

### 9.1 Type-safe routes

Navigation Compose 2.8+ lets routes be **Kotlin classes** instead of strings:

```kotlin
@Serializable data object DashboardDestination
@Serializable data class TransactionEditorDestination(val transactionId: String? = null)

navController.navigate(TransactionEditorDestination(transactionId = "abc"))
// In the ViewModel:
savedStateHandle.toRoute<TransactionEditorDestination>().transactionId
```

**Why:** no string-building bugs like `"editor/$id"`, arguments are type-checked, and nullable `transactionId` means "add" vs "edit" in a single destination. `kotlinx.serialization` generates the serializer that encodes the route.

### 9.2 Feature-owned navigation

Each feature exposes a `NavGraphBuilder` extension (`dashboardScreen(...)`, `transactionsScreen(...)`, `settingsScreens(...)`), and `app/navigation/ExpenseApp.kt` assembles them. Features stay independent; only `app` knows the whole graph.

### 9.3 Bottom navigation

Three top-level destinations: Overview, Transactions and Settings. Switching tabs uses:

```kotlin
navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
```

This keeps each tab's scroll position and state when you switch back. The bottom bar is hidden on the editor and the manage screens.

---

## 10. Dependency injection with Hilt

### 10.1 The concept

**Dependency injection** means a class *receives* its dependencies instead of creating them:

```kotlin
// Without DI: hard-wired, untestable
class DashboardViewModel { val repo = OfflineTransactionRepository(Room.databaseBuilder(...)) }

// With DI: Hilt provides whatever implementation is bound
@HiltViewModel
class DashboardViewModel @Inject constructor(
    observeMonthlySummary: ObserveMonthlySummaryUseCase,
    transactionRepository: TransactionRepository,   // an interface!
) : ...
```

**Hilt** is Google's Android layer on top of **Dagger**. It generates the wiring code at **compile time** (via KSP), so a missing dependency is a build error, not a runtime crash, and there is no reflection cost.

### 10.2 Annotations used

| Annotation | Where | Meaning |
|---|---|---|
| `@HiltAndroidApp` | `ExpenseApplication` | Creates the app-wide DI container |
| `@AndroidEntryPoint` | `MainActivity` | Lets the activity receive `@Inject` fields (`appLockManager`) |
| `@HiltViewModel` + `@Inject constructor` | Every ViewModel | Hilt builds the VM; `hiltViewModel()` scopes it to the nav destination |
| `@Inject constructor` | Repos, use cases, crypto classes | "Hilt knows how to build this class" |
| `@Module @InstallIn(SingletonComponent::class)` | `DatabaseModule`, `DataStoreModule`, `DataModule`, `CommonModule` | Recipes for things Hilt can't build by itself |
| `@Provides` | e.g. the Room database, DAOs | "Run this function to create it" |
| `@Binds` | `DataModule` | "When someone asks for `TransactionRepository`, give `OfflineTransactionRepository`" |
| `@Singleton` | DB, DataStore, `KeystoreCipher`, `AppLockManager` | One instance for the whole app |
| Qualifiers `@Dispatcher(IO)`, `@ApplicationScope` | `core:common` | Tell apart two things of the same type (two `CoroutineDispatcher`s) |
| `@ApplicationContext` | DB/DataStore providers | Inject the Application context safely, without leaking an Activity |

### 10.3 Why Hilt (vs Koin or manual DI)?

- It was **required by the brief**, and it is Google's recommended DI for Android.
- **Compile-time safety:** Koin resolves at runtime, so a missing binding only crashes when the screen opens.
- **First-class ViewModel + Navigation + `SavedStateHandle` integration.**
- It makes the multi-module boundary work: features depend on interfaces, and Hilt in `app` sees all modules and binds the implementations.

---

## 11. Data layer

### 11.1 Room

Room is an abstraction over SQLite:

- **`@Entity`** = a table (`AccountEntity`, `CategoryEntity`, `TransactionEntity`).
- **`@Dao`** = an interface with SQL queries; Room generates the implementation via KSP and **checks the SQL at compile time**.
- **`Flow` return types** = reactive queries (§5.3).
- **`@Upsert`** = insert, or update if the id already exists. One method for "add" and "edit".
- **`@Relation` + `@Embedded`** (`TransactionWithRelations`) load a transaction together with its account and category in one call (`@Transaction` makes it atomic).
- **Foreign keys with `RESTRICT`**: you can't delete an account or category that has transactions. That's why they are **archived** instead: they stay in history and are hidden from pickers.
- **Indices** on `accountId`, `categoryId` and `dateEpochDay` keep filtering and month queries fast as data grows.

**Schema (v2)**

```
accounts(id PK, name, type, emoji, lastFourDigits?, isArchived, sortOrder, createdAt, updatedAt)
categories(id PK, name, emoji, colorArgb, kind DEFAULT 'EXPENSE', isArchived, sortOrder, createdAt, updatedAt)
transactions(id PK, amountMinor, kind, accountId FK, categoryId FK, dateEpochDay, note,
             createdAt, updatedAt, isDeleted)
```

**Storage choices explained**

- `amountMinor: Long`: paise, never floating point (§12).
- `dateEpochDay: Long`: days since 1970-01-01. It sorts and compares correctly, has no timezone bugs, and month queries are a simple `BETWEEN`.
- Enums are stored as their **name** (`"EXPENSE"`), not their ordinal, so reordering the enum later can't corrupt data.
- `createdAt` / `updatedAt` are epoch milliseconds.

### 11.2 Entities vs models (mappers)

`core:database` has `*Entity` classes (shaped for SQL), and `core:model` has clean domain classes (`Transaction` with real `Account`, `Category`, `Money` and `LocalDate`). `core:data/Mappers.kt` converts between them.

**Why two sets of classes?** The UI and domain never see database details. If the storage changes (e.g. a cloud DTO), only the mappers change.

### 11.3 Repository pattern

A repository is the **single entry point** for one type of data. It hides *where* data comes from:

```kotlin
interface TransactionRepository {                // core:domain (the contract)
    fun observeTransactions(from: LocalDate, to: LocalDate): Flow<List<Transaction>>
    suspend fun save(input: TransactionInput): String
    suspend fun delete(id: String)
}
internal class OfflineTransactionRepository(...) : TransactionRepository   // core:data
```

Today it is "offline". Later a `SyncingTransactionRepository` can write locally and queue an upload, with **zero UI changes**.

### 11.4 Soft delete and sync readiness

- `delete()` sets `isDeleted = 1` (a **tombstone**) instead of removing the row. Every query filters `isDeleted = 0`.
- IDs are **UUID strings**, not auto-increment integers, so two devices can create records offline without ID collisions.
- `updatedAt` on every row enables "last write wins" conflict resolution during sync.

These three things are exactly what a future Firebase/Supabase sync needs (§17).

### 11.5 Seed data and migrations

- **Seed data** (`SeedData.callback`): a `RoomDatabase.Callback.onCreate` inserts the default accounts and categories the first time the database is created.
- **Migrations** (`SeedData.MIGRATION_1_2`): when the schema changes, Room needs a script to upgrade existing installs **without losing data**. Version 1 → 2 did the following:
  1. `ALTER TABLE categories ADD COLUMN kind TEXT NOT NULL DEFAULT 'EXPENSE'`
  2. Set kind, order, emoji and colour of the default categories by id.
  3. Rename defaults **only if the user hasn't renamed them** (`WHERE id = ? AND name = <old name>`).
  4. Insert the new categories (`CONFLICT_IGNORE` leaves existing ones untouched).
  5. Archive "Onetime" (not delete, because old entries still reference it).
- `exportSchema = true` + the JSON files let `MigrationTest` verify that the migrated DB **exactly matches** what Room expects for v2.

### 11.6 DataStore (settings)

DataStore replaces SharedPreferences:

- Fully **asynchronous**. It never blocks the main thread (SharedPreferences `apply()`/`commit()` can cause ANRs).
- **Transactional** `updateData { }`: no half-written files.
- Exposes a `Flow`, so settings changes propagate automatically (e.g. turning the lock off updates `AppLockManager` instantly).

We use **typed DataStore** with a custom `Serializer` (not "Preferences DataStore") because that is what allows encrypting the whole file (§13.6). Settings stored: `appLockEnabled`, `autoLockTimeoutSeconds`, `lastUsedAccountId`.

---

## 12. Handling money correctly

### 12.1 Never use `Float`/`Double` for money

```kotlin
0.1 + 0.2 == 0.30000000000000004   // binary floating point can't represent 0.1 exactly
```

Summing hundreds of expenses with `Double` accumulates rounding errors, so totals end up wrong by paise.

### 12.2 What we do

- `Money` is a `value class` wrapping a **`Long` of paise**: ₹1,250.50 → `125050`. Integer math is exact.
- `Math.addExact` throws on overflow instead of silently wrapping around.
- **Parsing** (`Money.parseOrNull`) uses `BigDecimal` with `setScale(2, UNNECESSARY)`. It rejects more than 2 decimals, negatives and garbage, and caps at ₹99,99,99,999.99.
- **Input sanitizing** (`AmountInput.sanitize`) runs on every keystroke: digits and one `.` only, at most 2 decimals and 9 integer digits, and leading zeros are stripped. Invalid keystrokes are simply ignored.
- **Display** uses Indian grouping via the `en-IN` locale (§8.5).
- Both are covered by unit tests (`MoneyTest`).

---

## 13. Security, in depth

### 13.1 Threat model: what we defend against

| Threat | Defence |
|---|---|
| Someone picks up your unlocked phone and opens the app | **App lock** (biometric/PIN), auto-lock timeout |
| Phone stolen; files extracted (adb backup, forensic copy, root) | **SQLCipher** DB encryption + **encrypted DataStore**; keys in **Keystore** |
| Database file copied to another device | Useless: the passphrase is wrapped by a key that **only exists in this phone's hardware** |
| Cloud backup / Google One / device-to-device transfer leaking data | `allowBackup="false"` + backup rules exclude everything |
| Screenshots, screen recording, recent-apps thumbnail | `FLAG_SECURE` |
| Screen readers / accessibility services reading data while locked | `clearAndSetSemantics {}` on the app content while locked |
| Network interception / data leaving the device | No `INTERNET` permission at all |
| Reverse engineering the APK | R8 obfuscation + shrinking in release |
| Tampered encrypted data | AES-**GCM** is authenticated: any modified byte makes decryption fail |

### 13.2 Android Keystore

The **Android Keystore** is a system service that stores cryptographic keys inside **secure hardware**: the TEE (Trusted Execution Environment, an isolated processor mode), or a dedicated StrongBox chip on some phones.

- The app asks the Keystore to **generate** an AES-256 key. The raw key bytes **never enter the app's memory**.
- The app can only say "encrypt this" / "decrypt this". The operation runs inside the secure hardware.
- Keys are **non-exportable** and bound to this app on this device. Even root access can't simply copy the key out.

`KeystoreKeyProvider` creates the key with:

```kotlin
KeyGenParameterSpec.Builder(alias, PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
    .setBlockModes(BLOCK_MODE_GCM)
    .setEncryptionPaddings(ENCRYPTION_PADDING_NONE)
    .setKeySize(256)
    .setRandomizedEncryptionRequired(true)   // forces a fresh random IV each time
```

### 13.3 AES-256-GCM explained (`KeystoreCipher`)

- **AES** (Advanced Encryption Standard) is a symmetric block cipher; the same key encrypts and decrypts. **256** is the key size in bits, and it is considered quantum-resistant at that size.
- **GCM** (Galois/Counter Mode) is a mode of operation that gives **confidentiality + integrity**:
  - **IV / nonce** (12 random bytes): makes each encryption of the same data look different. It must never repeat with the same key, so the Keystore generates it.
  - **Authentication tag** (128 bits): a cryptographic checksum. If anyone changes even one bit of the ciphertext, decryption throws instead of returning garbage.
  - **AAD** (Additional Authenticated Data): context that is authenticated but not encrypted. We use different AAD strings for the DB passphrase and the settings file, so one blob can't be swapped in for the other.

Our blob format:

```
[ version (1 byte) | IV length (1 byte) | IV (12 bytes) | ciphertext + 16-byte tag ]
```

The version byte lets the format change in future without breaking old data.

### 13.4 Envelope encryption: protecting the database key

SQLCipher needs a passphrase, and that passphrase must be stored somewhere. Storing it in plain text would defeat the purpose. The solution is **envelope encryption** (key wrapping):

```mermaid
graph LR
    K[Keystore AES-256 key<br/>never leaves hardware] -- encrypts/decrypts --> P[DB passphrase<br/>random 256-bit]
    P -- unlocks --> DB[(SQLCipher database<br/>AES-256)]
    P -. stored only as .-> F[no_backup/vault.key<br/>= AES-GCM ciphertext]
```

`DatabasePassphraseProvider`:

1. On first launch it generates **32 random bytes** with `SecureRandom` and hex-encodes them (pure ASCII, no NUL bytes, as SQLCipher expects).
2. It **encrypts them with the Keystore key** and writes only the ciphertext to `no_backup/vault.key`. The write is atomic (temp file + rename), so a crash can't leave a half-written key.
3. On every later launch it decrypts the file to get the passphrase back.

**Why not use the Keystore key directly as the SQLCipher key?** SQLCipher needs the raw key bytes in memory, and Keystore keys are deliberately non-extractable. Wrapping a separate passphrase keeps the root key in hardware.

### 13.5 SQLCipher

SQLCipher is an open-source SQLite fork, used by banking and health apps, that encrypts **the entire database file**: every page, including table names, indices and the WAL journal.

- Cipher: **AES-256** per page, with **HMAC-SHA512** per page to detect tampering.
- The passphrase is stretched with **PBKDF2-HMAC-SHA512 (256,000 iterations)**, which makes brute-forcing very slow.
- It plugs into Room through `SupportOpenHelperFactory(passphrase)` in `DatabaseModule`. The rest of the Room code is unchanged.

**Verified on the emulator:** the DB file header is random bytes instead of `SQLite format 3`, and searching the DB and WAL files for "HDFC", "Food" or "1250" finds nothing.

### 13.6 Encrypted settings

`EncryptedPreferencesSerializer` is a DataStore `Serializer` that:

- **write:** `settings → JSON (kotlinx.serialization) → AES-GCM encrypt → file`
- **read:** `file → AES-GCM decrypt → JSON parse → settings`

If the file can't be decrypted (e.g. the key was wiped), it throws `CorruptionException`, and `ReplaceFileCorruptionHandler` falls back to **secure defaults** (app lock ON) instead of crashing.

**Why not `EncryptedSharedPreferences` (Jetpack Security)?** That library is **deprecated**. Our approach uses the same primitives (Keystore + AES-GCM) with the modern DataStore.

### 13.7 App lock (`feature:lock`)

**`AppLockManager`** is a singleton that decides when to lock. It has three states: `CHECKING` → `LOCKED` / `UNLOCKED`.

- **Cold start:** it waits for the first settings value. If the lock is enabled it goes to `LOCKED`. While `CHECKING`, a blank surface is shown, so data never flashes on screen.
- **Background → foreground:** it observes `ProcessLifecycleOwner` (whole-app lifecycle, not one activity).
  - `onStop`: if unlocked, it remembers the time.
  - `onStart`: if `elapsed ≥ timeout` (Immediately / 30 s / 1 min / 5 min), it locks.
- It uses **`SystemClock.elapsedRealtime()`**, not wall-clock time, so changing the phone's date/time can't bypass the timeout.
- **"Lock now"** in Settings locks immediately.
- **Turning the lock off requires authenticating first**, so someone with a briefly unlocked app can't disable protection.

**`DeviceAuthenticator`** wraps **BiometricPrompt**:

- **Android 11+:** `BIOMETRIC_STRONG or DEVICE_CREDENTIAL` (Class 3 fingerprint/face, or PIN/pattern/password).
- **Android 8–10:** `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`, because the STRONG + credential combination isn't supported there.
- If the phone has **no screen lock at all**, the app explains the risk and offers "Set up screen lock" or "Continue for now". With no device lock there is nothing to verify the user against.

**`MainActivity`** is a `FragmentActivity` (BiometricPrompt needs one).

- The lock screen is drawn **over** the app so navigation state survives a lock.
- While locked, the app content gets `clearAndSetSemantics {}`, which makes it invisible to accessibility services.
- Pressing back on the lock screen closes the app instead of reaching content underneath.

**Design choice:** the encryption keys are **not** tied to biometric authentication (`setUserAuthenticationRequired`). That would make the database unreadable from background work and adds failure modes (e.g. keys invalidated when a new fingerprint is enrolled). Disk encryption protects data at rest; the app lock protects the UI. The trade-off is that on a rooted, unlocked, compromised phone, malware running as the app could read data. No app-level measure fully defends against that.

### 13.8 Platform hardening

| Setting | File | Effect |
|---|---|---|
| `FLAG_SECURE` | `MainActivity` | Blocks screenshots, screen recording, casting and the recent-apps preview |
| `android:allowBackup="false"` | `AndroidManifest.xml` | No adb/cloud backup |
| `backup_rules.xml` / `data_extraction_rules.xml` | `res/xml` | Exclude **all** domains from cloud backup and device transfer (Android 12+ ignores `allowBackup` for D2D transfer, so these rules matter) |
| No `INTERNET` permission | Manifest | The app physically cannot send data anywhere |
| `no_backup/` directory for the key file | `DatabasePassphraseProvider` | Never included in any backup, even if backup rules change |
| R8 enabled | `app/build.gradle.kts` | Shrinks and obfuscates. Keep rules preserve SQLCipher's JNI classes (`rules.keep`) |
| Only last 4 digits of cards/accounts | Account editor | Full account or card numbers are never collected, so they can't leak |

### 13.9 Honest limitations

- **Uninstalling the app or "Clear data" deletes everything permanently**, by design: no backups. The planned fix is an encrypted export or cloud sync (§17).
- Keystore keys can be lost if the user resets the device's lock or clears credentials on some OEM builds. The data would then be unrecoverable (fail-safe rather than fail-open).
- `FLAG_SECURE` is always on, even in debug builds. For development screenshots, comment out that line temporarily.

---

## 14. Category design

### 14.1 Principle

A category answers **"what was the money spent on?"** Other questions ("how often?", "was it necessary?", "is it paid?") are attributes of an entry, not categories. Mixing them makes reports misleading.

### 14.2 What changed from the sheet (DB v2)

| Sheet | App | Reason |
|---|---|---|
| Grocery, Rent, Entertainment, Stationery, School Fee, Office Day, Investment | Kept | Clear and specific |
| Food | Food & Dining | Separates eating out from Grocery |
| Essential | Household & Essentials | "Essential" overlapped with Grocery and Medicine |
| Medicine | Medicine & Health | Includes doctor visits and tests |
| Clothing | Clothing & Shopping | Broader shopping |
| OTT | OTT & Subscriptions | Spotify, cloud storage, apps |
| Gym | Gym & Fitness | |
| Trip | Trip & Travel | |
| Gift | Gifts & Donations | Temple and charity |
| Due | EMI & Dues | Loan and EMI payments |
| Credit | **Credit & Refunds (Income)** | Money coming in is not spending |
| Onetime | **Archived** | It describes frequency, not purpose |
| *(new)* | Bills & Utilities, Transport & Fuel, Insurance, Personal Care, Family Support | Common Indian household spends with no slot before |
| *(new, income)* | Salary, Interest & Dividends, Other Income | |

- Categories have a **kind** (Expense / Income). The editor shows only categories that match the selected kind.
- Categories are **ordered by how often they're used**, so the most common chips appear first.

### 14.3 Known gaps (next steps)

- **Credit card bill payments and ATM withdrawals** should be **Transfers**. Logging them as expenses double-counts money already logged on the card or in cash.
- **Investment** should be a separate **Savings** type, so it doesn't inflate "Spent".

---

## 15. Testing

| Test | Location | Type | What it proves |
|---|---|---|---|
| `MoneyTest` | `core/model/src/test` | JVM unit | Money parsing, rejection of bad input, editable formatting, amount sanitizer |
| `MonthlySummaryCalculatorTest` | `core/domain/src/test` | JVM unit | Totals, income excluded from category breakdown, % shares, per-account split, empty month |
| `MigrationTest` | `core/database/src/androidTest` | Instrumented (device/emulator) | The v1 → v2 upgrade renames correctly, respects the user's own renames, moves Credit to Income, archives Onetime, inserts new categories, keeps entries intact, **and** the final schema matches Room's v2 schema exactly |

**Why these tests?** They cover the code where a bug silently corrupts data: money math, the numbers on the dashboard, and the upgrade path for real user data. UI code is kept thin, with logic in pure functions and ViewModels, so it is easy to test later.

```bash
./gradlew :core:model:test :core:domain:test           # fast JVM tests
./gradlew :core:database:connectedDebugAndroidTest     # needs a running emulator/device
```

---

## 16. Building, signing and releasing

### 16.1 Build variants

| Variant | Command | Output | Notes |
|---|---|---|---|
| Debug | `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` | Debuggable, not shrunk, debug-signed |
| Release APK | `./gradlew assembleRelease` | `app/build/outputs/apk/release/app-release.apk` | R8, signed with your key, ~10 MB |
| Release AAB | `./gradlew bundleRelease` | `app/build/outputs/bundle/release/app-release.aab` | Required format for Google Play |

**APK vs AAB:** an APK installs directly (sideloading). An **AAB (Android App Bundle)** is uploaded to Play, which generates optimized APKs per device (only that device's CPU, screen density and language). That makes downloads smaller.

### 16.2 Signing

Android only installs APKs that are **cryptographically signed**. The signature proves updates come from the same developer. An update signed with a different key is rejected.

- **Keystore:** a `.jks` file whose path is set in `keystore.properties`. PKCS12, RSA 4096, alias `expense-tracking`, valid about 27 years, kept **outside the project folder**.
- **Certificate SHA-256:** `6150d5735abc4b790aefa6a0834adb8b8b0aa14a9a1bd08830bda1b3d2acdb86`
- **Passwords** live in `keystore.properties` at the project root, which is **git-ignored** together with `*.jks` and `*.keystore`. `app/build.gradle.kts` reads that file and only applies the signing config if it exists, so the build never contains secrets.
- **Signature scheme:** v2 (APK Signature Scheme v2), the modern whole-file signature. v1 (JAR) isn't needed because minSdk is 26.

> ⚠️ **Back up the `.jks` and `keystore.properties`** (password manager / encrypted drive). Without them you can never ship an update to installed copies.

### 16.3 Releasing an update

1. Increase `versionCode` (and `versionName`) in `app/build.gradle.kts`. Android refuses to install a lower or equal `versionCode` over an existing install.
2. If the DB schema changed, add a Room migration plus a test (see §11.5).
3. Run `./gradlew assembleRelease bundleRelease`.

### 16.4 Before publishing on Google Play

- ✅ Done in v1.3: `applicationId` is **`com.yuvaraju.expensetracker`**. Play rejects `com.example` package names, and the id can never change after the first upload. The Kotlin `namespace` (`com.example.expensetracking`, used for `R` and class packages) is deliberately unchanged, because it isn't visible to users or to Play.
- With **Play App Signing**, the key above becomes your *upload key*, and Google holds the final signing key.
- Play will require a privacy policy and a Data Safety form. The answers are simple: no data collected or shared, and everything is stored encrypted on the device.

---

## 17. Automatic tracking: bank SMS, WorkManager, reminders

**Goal:** you shouldn't have to remember every payment. When your bank sends a debit or credit SMS, the app picks it up and lists it under **Review**. One tap on **Add expense** opens the normal entry form, pre-filled. A daily reminder at a time you choose catches what never sends an SMS (cash, small payments).

Everything here is **opt-in**: it is off until you switch it on in *Settings → Automatic tracking*.

### 17.1 The flow

```mermaid
flowchart LR
    SMS[Bank SMS arrives] --> R[SmsReceiver<br/>instant]
    W[SmsScanWorker<br/>every 3 h + app start] --> Inbox[(SMS inbox)]
    R --> I[SmsImporter]
    Inbox --> I
    I --> P[BankSmsParser<br/>core:domain]
    P -->|not a transaction| X[dropped, never stored]
    P -->|transaction| D[(detected_transactions<br/>SQLCipher)]
    D --> N[Notification<br/>Add / Ignore]
    D --> RV[Review tab + badge]
    RV -->|Add expense| E[Editor pre-filled]
    E -->|Save| T[(transactions)]
    E -->|marks ADDED| D
```

| Piece | Module | Why it exists |
|---|---|---|
| `BankSmsParser`, `CategorySuggester` | `core:domain` (pure Kotlin) | Turn SMS text into amount, debit/credit, merchant, bank, last digits, UPI ref, balance. Pure Kotlin means fast JVM unit tests. |
| `SmsInboxReader` | `core:automation` | Reads the inbox via `Telephony.Sms` (needs `READ_SMS`). Skips anything from a phone number. |
| `SmsReceiver` | `core:automation` | `SMS_RECEIVED` broadcast (needs `RECEIVE_SMS`), so the "₹250 paid to Swiggy — Add?" notification appears seconds after paying. |
| `SmsScanWorker` | `core:automation` | WorkManager **periodic work every 3 hours** (flex 1 h, battery-not-low). Catches anything the receiver missed (phone off, app force-stopped). |
| `DailyReminderWorker` | `core:automation` | One notification per day at *your* time. |
| `AutomationScheduler` / `AutomationCoordinator` | `core:automation` | The settings screen only changes preferences. The coordinator watches them and schedules or cancels the work. |
| `TransactionNotifier` | `core:automation` | Channels, privacy, Add/Ignore actions. |
| `feature:review` | feature | The Review screen. |
| `feature:widget` | feature | The add-only Glance home-screen widget and its quick-add popup (§17.9). |

### 17.2 Why WorkManager (and how it's used)

WorkManager is Jetpack's API for **deferrable, guaranteed background work**. It survives app restarts and reboots and respects Doze and battery limits. It picks JobScheduler or AlarmManager under the hood.

- **Periodic scan:** `enqueueUniquePeriodicWork("sms_scan_periodic", KEEP, 3 h)`. `KEEP` means re-scheduling on every app start doesn't reset the timer. Fifteen minutes is the platform minimum; three hours balances freshness and battery, and the live receiver covers "instant".
- **Daily reminder:** periodic work drifts, so it uses a **one-time work with an initial delay** until the next 9:00 PM (or your time). When it runs, it queues tomorrow's run with `APPEND_OR_REPLACE`. Changing the time re-enqueues with `REPLACE`.
- **Hilt + WorkManager:** workers are `@HiltWorker` with `@AssistedInject`. `ExpenseApplication` implements `Configuration.Provider` with `HiltWorkerFactory`. The default `WorkManagerInitializer` is removed in the manifest so Hilt's factory is used.
- **Privacy detail:** WorkManager keeps its queue in its own *unencrypted* database. So no SMS text or amount is ever put into work input data; workers only receive their name. The live receiver handles the SMS in memory and writes straight to the encrypted DB.

### 17.3 How messages are recognised: what the providers say officially

Banks publish their **sender IDs** on their fraud-awareness pages. They don't publish verbatim alert templates, so the parser is built around those IDs plus the common structure of Indian alerts. It is unit-tested against realistic samples (`BankSmsParserTest`).

**Sender headers.** TRAI's DLT system requires every business SMS to come from a registered header such as `VM-HDFCBK`. Since **6 May 2025** every header also ends with a category suffix: **-T** transactional, **-S** service, **-G** government, **-P** promotional.

- The parser **rejects `-P` outright**: a bank's promotional message can say "Rs 500 cashback credited" without being a transaction.
- It also rejects anything from a 10-digit number, because banks never send alerts from personal numbers.

**Official sender IDs used to name the bank:**

| Provider | Official headers (from the provider's own pages) |
|---|---|
| HDFC Bank | `HDFCBK`, `HDFCBN` |
| SBI | `SBIINB`, `SBIPSG`, `SBICRD` (SBI Card). Also seen: `SBIBNK`, `SBIYONO`, `CBSSBI` |
| Axis Bank | `AXSBKS` (service), `AXSBKT` (transactions), `AXISMRP` (promotions). Older pages: `AXISBK`, `AXISMR` |
| ICICI, Kotak, others | No official list published. Common DLT headers (`ICICIB`/`ICICIT`, `KOTAKB`, `PNBSMS`, `BOBTXN`…) are matched by prefix |

A message is accepted only if it has **all** of:

1. A transaction verb: *debited, spent, sent, paid, withdrawn, credited, received, refund…*. When both appear, as in ICICI's "*Acct XX123 debited …; ZOMATO credited*", the first one describes your account.
2. An amount (`Rs`, `Rs.`, `INR`, `₹`, or "debited by 20.0"). Amounts after "Avl bal", "limit" or "due" are not treated as the transaction amount.
3. A bank detail: a masked account or card (`XX1234`, `*1234`, `ending 5678`) or a UPI/IMPS/NEFT/ref keyword.

And **none** of the reject phrases. These cover OTPs ("do not share"), future debits ("will be debited", mandates), payment *requests* ("has requested money"), bill reminders ("min amt due", "due by"), failed or declined payments, and offers ("pre-approved", "apply now").

**Formats covered by tests:**

- HDFC UPI "Sent Rs.… From HDFC Bank A/C *1234 To … Ref …"
- SBI UPI "A/C X1234 debited by … trf to … Refno …"
- ICICI "Acct XX123 debited for Rs … ; PAYEE credited. UPI:…"
- Card spends "spent on … Card x5678 at MERCHANT … Avl bal"
- Salary or NEFT credits with UTR
- UPI credits "by VPA name@bank"
- IMPS "Info: IMPS/P2A/…/NAME"
- ATM withdrawals and refunds

**What gets filled in automatically:**

- **Account:** first by the last digits you saved on the account, then a credit-card account for card spends, then by bank name.
- **Category:** first whatever **you** chose the last time for that merchant (it learns), then a keyword list (Swiggy → Food, Netflix → OTT, IRCTC → Trip, Zerodha → Investment, salary → Salary…). Otherwise you pick.
- **Possible duplicates:** if an entry with the same amount exists within ±1 day, the card shows "Maybe already added".
- **Never twice:** each SMS gets a SHA-256 fingerprint id (sender + send time + text). The same UPI reference number, or the same amount on the same account within 3 minutes (bank + card alert for one payment), is also skipped.

### 17.4 Important: from 1 January 2027 small payments may not send an SMS

RBI's amended directions (issued 24 June 2026, effective **1 Jan 2027**) keep SMS mandatory only **above ₹500**. For ₹500 or less, SMS becomes optional, and email remains.

- **HDFC:** stops UPI SMS of ₹500 or less from 1 Jan 2027.
- **ICICI:** stops SMS for *all* electronic transactions of ₹500 or less from 7 Jan 2027 (FASTag excepted).
- **Canara:** only debits above ₹200 and credits above ₹500.

So SMS detection alone will miss tea, auto rides and other small UPI payments. That is why the **daily reminder** exists: when nothing is waiting for review, it says "Did you spend anything today? Cash and small payments don't always send an SMS". A UPI-app notification listener (§17.7) would close the gap.

### 17.5 Notifications and privacy

- Two channels: **Detected transactions** and **Daily reminder**, so you can mute one in system settings.
- Every notification is `VISIBILITY_PRIVATE` with a neutral public version. The lock screen shows "New transaction detected", and the amount appears only after unlocking.
- Actions: **Add** opens the pre-filled editor. **Ignore** is handled by `NotificationActionReceiver` without opening the app. Tapping a notification still goes through the **app lock**.
- Android 13+ needs `POST_NOTIFICATIONS`; it is requested together with the SMS permission.

### 17.6 Permissions and the Play Store

- `READ_SMS` and `RECEIVE_SMS` are **dangerous** permissions, granted at runtime. The app still has **no `INTERNET` permission**, so SMS content cannot leave the phone. WorkManager adds `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` and `FOREGROUND_SERVICE` for its scheduler; none of these give network access.
- **Sideloaded APKs (Android 13+):** Android may block sensitive permissions for apps installed from an APK file. If the switch can't be turned on, open *App info → ⋮ → Allow restricted settings*, then grant SMS. The app's dialog explains this.
- **Google Play:** SMS permissions are restricted. An app must file a *Permissions Declaration* and qualify for a permitted use, such as "SMS-based financial transactions", subject to review. Personal sideloaded use is unaffected.

### 17.7 Smart features (v1.2)

All of these are built and tested on the emulator. Account balances were left out on purpose.

**Transfers (`TransactionKind.TRANSFER`).** Moving your own money is not spending.

- A transfer has a *From* and a *To* account, and is left out of both "Spent" and "Received".
- The database needs a category on every row, so transfers point at a hidden system category, `cat_transfer`.
- These SMS become transfers automatically:
  - ATM withdrawals → *bank → Hand cash*
  - Card-bill payments (`credit card payment`, `towards … credit card`, `to CRED`) → *bank → Credit card*
  - The card's own "payment received" SMS → *→ Credit card*
- One bill payment produces two SMS, one from the bank and one from the card. Two transfers with the same amount within ±2 days are treated as one.

**Refunds.** A refund is income recorded against an **expense** category, optionally linked to the purchase it refunds (`refundOfId`).

- It reduces that category's spending instead of counting as income, but never below ₹0.
- A refund SMS is matched to the purchase automatically by merchant name and amount over the last 90 days (`RefundMatcher`).
- In the editor, "This is a refund" plus "Link the original payment" does the same thing by hand.

**Budgets.** Settings → Budgets sets a monthly limit per expense category.

- Overview shows a progress bar for each budget.
- `BudgetWatcher` reacts to every saved entry and alerts **once** at 80% and **once** at 100% per category per month.
- Alerts already shown are remembered in the encrypted settings (`sentAlertKeys`).

**Recurring payments (`RecurringDetector`, pure Kotlin).** A payment counts as recurring when it has:

- the same category and the same "For" text,
- happened in **consecutive** months,
- on about the same day (±5 days),
- for about the same amount (±20%),
- and last happened within the past 45 days.

It shows under *Coming up* on Overview and in Settings → Recurring payments, where "Not recurring" hides it. A reminder goes out on the day before and on the due date. Its **Add it** button opens a new entry copied from the last one, dated today.

**Card-bill reminders (`BillDueParser`).** Statement SMS ("Total Amt Due … Min Amt Due … Due by 05-Jan-27") become bills.

- They are shown on Review and under *Coming up*.
- Reminders go out 3 days before, 1 day before and on the due date.
- A bill is **marked paid automatically** when a transfer to a credit card for at least the minimum due is added after the statement.
- Dates in many formats are understood: `05-Jan-27`, `12/01/2027`, `Jan 8`, `05JAN27`. A due date with no year is placed in the coming year when needed.

**UPI app notifications (`UpiNotificationListener`, `UpiNotificationParser`).** This is an opt-in `NotificationListenerService`.

- It reads **only** Google Pay, PhonePe, Paytm, BHIM, Amazon Pay, CRED, MobiKwik, super.money, Navi and Airtel Thanks.
- Every other app's notifications are dropped immediately.
- It understands wording like "₹40 paid to X", "Received ₹500 from Y" and "Y sent you ₹250".
- Requests, reminders, offers and failed payments are rejected.
- It covers the ₹500-and-under payments that banks may stop sending SMS for from 2027.
- The apps don't document their notification text, so matching is loose on wording and strict on structure.

**Weekly summary.** On Monday (or Tuesday or Wednesday if the phone was off), one notification: "Last week you spent ₹X · Top: Food ₹Y · 12% less than the week before".

**Quick add.**

- A Quick Settings tile ("Add expense"). On a locked phone it asks you to unlock first, and the app lock still applies.
- The add-only home-screen widget, which opens a quick-add popup (§17.9).

**Encrypted backup and export.**

- Settings → Backup & export writes an `.etbk` file to any place you choose through the system file picker (no storage permission needed).
- The file is AES-256-GCM encrypted with a key derived from your password (PBKDF2-HMAC-SHA256, 310,000 iterations, random salt). The header is authenticated, so tampering is detected.
- Why a password and not the Keystore: Keystore keys can't leave the phone, so they would be useless for restoring onto a new one.
- Restore *merges*: rows are added or updated by id, and nothing is deleted.
- CSV export uses the same columns as the original Google Sheet. It warns first that CSV is not encrypted, and protects against spreadsheet formula injection.

**Background schedule (WorkManager).**

| Work | When |
|---|---|
| SMS catch-up scan | every 3 h (battery not low), plus at app start |
| Insights: recurring due, bills due, bills paid, weekly summary | every 12 h, plus at app start |
| Daily reminder | once a day at your chosen time |
| Budget alerts | immediately, whenever an entry changes (a Flow, not a job) |

**Database v4.** A Room **auto-migration** adds `toAccountId` and `refundOfId` to `transactions`, three columns to `detected_transactions`, and the new `budgets` and `bill_reminders` tables. An `AutoMigrationSpec` inserts the transfer category. The upgrade is covered by `MigrationTest` (v1 → v2, v2 → v3, v3 → v4).

### 17.8 What was tested on the emulator (API 37)

- **Upgrade:** release v1.2 installed over the old v1.0 with its data. The v2 → v4 database upgrade and the insights worker ran with no errors.
- **Bank SMS:** sent as real incoming SMS from bank headers.
  - Swiggy debit → Food & Dining on HDFC.
  - ATM → transfer SBI → Hand cash.
  - Card statement → bill with due date and minimum.
  - OTP → ignored.
  - Refund → auto-linked to the Amazon purchase.
  - Card-bill payment to CRED → transfer HDFC → Credit card, after which the bill was marked paid automatically.
- **UPI notifications:** "₹40 paid to …" and "Received ₹500 from …" were picked up; "… requested ₹300" was ignored.
- **Budget:** the 80% alert fired once; lock-screen versions of all notifications show no amounts.
- **Recurring:** Netflix on 27 Oct and 27 Nov → listed as due 27 Dec, with a reminder; Add it pre-fills the entry.
- **Backup:** the file contains no plain text; a wrong password is rejected; restore with the right one restored 7 entries; CSV export is correct.
- **Tile and schedule:** the Quick Settings tile opens a new entry; WorkManager shows all three jobs with the expected delays.
- **Not tested on screen:** the weekly summary (it only fires Monday to Wednesday). It is covered by unit tests and code paths shared with features that were tested. The home-screen widget was tested in v1.3; see §17.9.

**Debug vs release.** Debug builds skip `FLAG_SECURE` so the UI can be screenshot-tested. Release builds always block screenshots.

### 17.9 Home-screen widget: add-only (v1.3, Jetpack Glance)

**What it is.** A 4×1 widget that looks like an input: `₹ Enter amount` and **+ Add**. It can be resized, and when it's taller it adds an "Add an expense" title. Tapping anywhere opens `QuickAddActivity`, a small popup over the home screen.

**Add-only by design.** The widget reads **nothing** from the database. `QuickAddWidget.provideGlance()` only composes static UI, so:

- no totals, amounts or history are ever drawn on the home screen (the launcher is a different app, its widgets can be screenshotted, and the app lock doesn't cover them);
- there is nothing to keep fresh: `updatePeriodMillis = 0`, no updater, no Flow collection.

**Why Glance.** The widget is written as `@Composable` functions (`Row`, `Box`, `Text`), and Glance turns them into `RemoteViews`. Widgets can't host real text fields, which is why the "input" opens a popup.

**The popup (`QuickAddActivity` + `QuickAddViewModel`).**

| Part | Detail |
|---|---|
| Window | Translucent theme (`Theme.ExpenseTracking.QuickAdd`), edge-to-edge. A Compose scrim with a bottom sheet sits above the keyboard (`imePadding`) and below the status bar. Tapping the scrim closes it |
| Task | `taskAffinity=""` + `NEW_TASK \| CLEAR_TASK`, so it never brings the main app's screens up behind it. `excludeFromRecents`, `noHistory`: leaving it closes it |
| Fields | Amount (focused, decimal keyboard, `AmountInput.sanitize`). *For* (optional): `CategorySuggester` picks a category from it until the user picks one. *Paid from*: last-used account preselected. *Category*: expense categories only, without the hidden transfer category |
| Reads | Only account and category **names** for the pickers. No amounts, totals or entries |
| Saves | `SaveTransactionUseCase` (same validation as the main editor): kind EXPENSE, date today. Errors are shown inline. On success a toast ("Food & Dining added") appears and the popup closes |
| App lock | Not required: the popup can only add, and it shows nothing you've spent |
| Screenshots | `FLAG_SECURE` in release builds, like the main app |

The main app's other screens (Overview, budgets and so on) update on their own when you next open them, because they observe Room Flows.

**Adding it.** Settings offers *Add widget to home screen*, which calls `AppWidgetManager.requestPinAppWidget()`. It is hidden when the launcher doesn't support pinning. Screens reach it through the `HomeWidgetController` interface in `core:domain`, which is implemented in `feature:widget` and bound with Hilt. `feature:settings` therefore doesn't depend on another feature.

**Tested on the emulator (API 37, Pixel launcher):**

- *Add widget to home screen* opens the launcher's pin dialog with the preview, and the widget is placed.
- Tapping the widget opens the popup with the amount focused and the keyboard up, and SBI preselected.
- Amount 240 and For "Swiggy" auto-selected Food & Dining. Save showed "Food & Dining added", the popup closed, and Transactions showed "1 entry · spent ₹240" (SBI, today).
- Save on an empty form stays open and shows "Enter an amount above ₹0" and "Category — pick one".
- Pressing Home while the popup is open closes it, and it isn't left in the activity stack.
- The release (R8) build compiles and has no `INTERNET` permission.

---


### 17.10 App icon (v1.3)

| Layer | File | What it draws |
|---|---|---|
| Background | `drawable/ic_launcher_background.xml` | Diagonal teal gradient, `#00897B` → `#005048` (brand Teal30) |
| Foreground | `drawable/ic_launcher_foreground.xml` | White wallet, a mint card peeking out, an amber clasp, and a teal ₹ (Material Symbols `currency_rupee` path) |
| Monochrome | `drawable/ic_launcher_monochrome.xml` | The ₹ alone, which the launcher tints for Android 13+ themed icons |

`mipmap-anydpi-v26/ic_launcher(_round).xml` combine these layers. All shapes stay inside the 66 dp safe zone of the 108 dp canvas, so circle, squircle and teardrop masks never clip them. The old per-density `.webp` robot icons were deleted. With minSdk 26 every device uses the adaptive icon, so they were never shown. Checked in the Pixel launcher's app drawer on the emulator.

## 18. Future: Firebase / Supabase sync

The app is already built **offline-first**, the right foundation for sync:

```
UI ──► Repository ──► Room (local, encrypted) ◄── source of truth
                         ▲
                         │ background SyncWorker (WorkManager)
                         ▼
                 Firebase / Supabase (remote)
```

Plan:

1. **Auth:** Firebase Auth or Supabase Auth (Google sign-in).
2. **Client-side (end-to-end) encryption:** encrypt each record on the phone *before* upload, so the server only ever stores ciphertext. Neither the provider nor a breach can read your banking data. The encryption key would be derived from a user passphrase, so a new phone can decrypt after restore.
3. **Sync engine:** a WorkManager job pushes rows where `updatedAt > lastSyncedAt` (including `isDeleted` tombstones) and pulls remote changes. Conflicts resolve by **last-write-wins** on `updatedAt`. UUID ids prevent collisions.
4. **Repositories stay the same interfaces.** Only `core:data` gains a remote data source, and no screen changes.
5. Add the `INTERNET` permission only in that version.

Other ideas for later: a Savings type, import from the Google Sheet, trend charts. (Transfers, budgets, recurring payments, backup/CSV and quick add are done: see §17.7.)

---

## 19. Glossary

| Term | Meaning |
|---|---|
| **AAD** | Additional Authenticated Data: context bound to a ciphertext, checked but not encrypted |
| **AAB** | Android App Bundle, the upload format for Google Play |
| **AES** | Advanced Encryption Standard, the symmetric cipher used everywhere here |
| **AGP** | Android Gradle Plugin |
| **ANR** | "Application Not Responding": the main thread blocked for too long |
| **BOM** | Bill of Materials: one version that pins a whole family of libraries (Compose) |
| **DAO** | Data Access Object: a Room interface with SQL queries |
| **DI** | Dependency Injection |
| **Effect** | One-off UI event (MVI) |
| **Envelope encryption** | Encrypting a data key with a master key (key wrapping) |
| **Flow / StateFlow** | Kotlin streams of values over time / with a current value |
| **GCM** | Galois/Counter Mode: authenticated AES mode |
| **Intent (MVI)** | A user action sent to the ViewModel (not an Android `Intent`) |
| **IV / nonce** | Random value making each encryption unique |
| **KSP** | Kotlin Symbol Processing, a compile-time code generator |
| **Keystore** | Android's hardware-backed key storage |
| **Migration** | A script that upgrades an existing database to a new schema |
| **PBKDF2** | Password-based key derivation (slows brute-force) |
| **R8** | Android's code shrinker/optimizer/obfuscator |
| **Recomposition** | Compose re-running UI functions when state changes |
| **Repository** | The single access point for a type of data |
| **SQLCipher** | Encrypted SQLite |
| **Soft delete / tombstone** | Marking a row deleted instead of removing it (for sync) |
| **State hoisting** | Moving state up so composables become stateless |
| **TEE** | Trusted Execution Environment: an isolated secure area of the processor |
| **Use case** | A single business operation (e.g. "save a transaction with validation") |
| **Value class** | A Kotlin wrapper type with zero runtime overhead |
| **WAL** | Write-Ahead Log, SQLite's journal file (also encrypted by SQLCipher) |
