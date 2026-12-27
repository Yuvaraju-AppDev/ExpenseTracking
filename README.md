# Expense Tracker

> 📘 Full technical guide: every technology and concept, and why it was chosen: [docs/TECHNICAL_GUIDE.md](docs/TECHNICAL_GUIDE.md)

An **offline, encrypted** expense tracker for Android, built with Kotlin, Jetpack Compose, Hilt and MVVM + MVI.

Each entry has the same fields as the original Google Sheet: **Amount**, **From** (bank/card/cash), **Type** (category), **Date** and **For** (note).
The app adds automatic detection of payments from bank SMS and UPI apps, plus budgets, reminders and an encrypted backup.
Nothing ever leaves the phone: the app has no internet permission.

**Current version:** 1.3 (versionCode 4) · minSdk 26 · target/compile SDK 37

---

## Features

### Recording money
- **Expense / Income / Transfer.**
  - A transfer moves your own money: a credit-card bill, ATM cash, or between your accounts.
  - It has a *From* and a *To* account and isn't counted as spending or income, so nothing is counted twice.
- **Refunds.**
  - Income marked "This is a refund" goes against an expense category and can be linked to the original purchase.
  - It reduces that category's spending (never below ₹0) instead of counting as income.
- Editable **accounts** (bank, credit card, cash, UPI/wallet, optional last 4 digits) and **categories**: 22 expense and 4 income categories, reviewed from the sheet.
- **Overview** per month:
  - spent / received / net;
  - spending by category and by account;
  - budget progress, bills and recurring payments under *Coming up*;
  - recent entries.
- **Transactions** list with search and filters (Expenses / Income / Transfers, account, category), grouped by day.

### Automatic detection (all opt-in)
- **Bank SMS:**
  - Debit and credit alerts from Indian banks and cards are read on the phone.
  - They are listed under **Review**, with **Add** and **Ignore** buttons and the details already filled in: amount, account, category, date, merchant.
  - A bank alert is picked up the moment it arrives, with a notification that has Add and Ignore buttons. A catch-up scan also runs every 3 hours.
  - OTPs, payment requests, failed payments, offers and promotional (`-P`) senders are ignored. So is anything from a personal phone number.
  - ATM withdrawals and card-bill payments become **transfers** automatically.
  - Refund SMS are **linked to the original purchase** automatically.
- **UPI app notifications:**
  - Supported apps: Google Pay, PhonePe, Paytm, BHIM, Amazon Pay, CRED, MobiKwik, super.money, Navi, Airtel Thanks.
  - Reads "₹40 paid to …" and "Received ₹500 from …" notifications. No other app's notifications are read.
  - This matters because from **1 Jan 2027** banks may stop sending SMS for payments of ₹500 or less (RBI rule; HDFC and ICICI have announced it).
- The app **learns your categories**: what you picked for a merchant last time is suggested next time.
- **Possible duplicates:** an entry with the same amount within a day is flagged "Maybe already added".

### Reminders & alerts
| Alert | When |
|---|---|
| Daily reminder | Every day at a time you choose (default 9 PM). Shows how many items are waiting for review, or nudges you to log cash spends |
| Budget alerts | Once at 80% and once at 100% of a category's monthly budget |
| Credit-card bills | From statement SMS: 3 days before, 1 day before and on the due date. **Marked paid automatically** when the payment transfer is added |
| Recurring payments | Rent, EMIs, OTT, SIPs are found from your history. Reminder the day before and on the due day, with an "Add it" button |
| Weekly summary | Monday: "Last week you spent ₹X · Top: Food · 12% less than the week before" |

### App icon
An adaptive vector icon in the app's teal and amber brand colours: a wallet with a ₹ sign. There's also a monochrome ₹ layer, so Android 13+ themed icons work. It's all vector XML (`app/src/main/res/drawable/ic_launcher_*.xml`) with no bitmaps, because minSdk 26 always uses adaptive icons.

The **Play Store icon** (512×512 PNG) is `app/src/main/ic_launcher-playstore.png`. If you change the vector icon, regenerate it with `python scripts/render_playstore_icon.py app/src/main/ic_launcher-playstore.png` (needs Pillow).

### Home-screen widget: add an expense (Jetpack Glance)
- Add it from **Settings → Home-screen widget → Add widget to home screen**, or from the launcher's widget list.
- **Add-only.** The widget reads nothing from the database and shows no totals, amounts or history, so nothing about your money is ever on the home screen.
- Tapping it opens a small **Add expense** popup over the home screen:
  - the amount field is focused with the number keyboard up;
  - *For* (optional): typing "Swiggy" picks Food & Dining automatically;
  - *Paid from*: your last-used account is preselected;
  - *Category*.
- **Save** adds the entry for today, shows "Food & Dining added" and closes the popup. The amount isn't repeated on screen.
- The popup skips the app lock, because it only writes and shows nothing you've spent. It closes as soon as you leave it, never appears in Recents, and blocks screenshots in release builds.

### Quick add
- The home-screen widget (above).
- A **Quick Settings tile** ("Add expense") in the notification shade, which opens the full app (through the app lock).

### Backup & export
- **Encrypted backup** to any location: Drive, email, a pen drive.
  - Encrypted with AES-256-GCM, using a key derived from **your password** (PBKDF2-HMAC-SHA256, 310k iterations).
  - Restoring merges: entries are added or updated, nothing is deleted.
- **CSV export** with the sheet's columns (Date, Type, Amount, From, To, Category, For). It is not encrypted, and the app warns you first.

---

## Setting it up on a phone

1. Install `app-release.apk` (see [Build & release](#build--release)) and open the app.
2. **App lock:** unlock with fingerprint, face or your screen lock. If the phone has no screen lock, the app asks you to set one up.
3. *Settings → Automatic tracking:*
   - **Detect bank SMS.** Asks for SMS and notification permission. The first scan looks back 7 days.
   - **Read UPI app notifications.** Opens Android's *Notification access* screen; enable *Expense Tracker*.
   - **Daily reminder.** Pick a time when you're usually free.
4. Optional: *Settings → Accounts*. Add the **last 4 digits** of each account or card, so SMS are matched to the right one.
5. Optional: *Settings → Budgets*, then *Settings → Backup & export → Create backup*.

> **"Restricted setting" on Android 13+:** for apps installed from an APK file, Android may block SMS and notification access at first.
> Open *Settings → Apps → Expense Tracker → ⋮ → Allow restricted settings*, then turn the switch on again.

---

## Security & privacy

| Layer | What protects it |
|---|---|
| Database | SQLCipher, AES-256 full-file encryption (including the WAL). Detected SMS, bills and budgets are stored in it too |
| DB passphrase | Random 256-bit value, encrypted with an Android Keystore AES-256-GCM key, stored in `no_backup/` |
| Settings | DataStore file fully encrypted with the same Keystore key (AES-GCM, authenticated) |
| Opening the app | Biometric or device PIN/pattern, auto-lock after a set timeout, and re-authentication needed to turn the lock off. Notification taps and the tile go through the lock. The home-screen widget is add-only: it shows no data, and its popup only writes |
| Screen | `FLAG_SECURE` blocks screenshots, recording and recent-apps previews in **release** builds (debug builds allow screenshots for testing). Content is hidden from accessibility services while locked |
| Notifications | `VISIBILITY_PRIVATE`: the lock screen only shows "New transaction detected" or "Unlock to see details" |
| SMS & notifications | Parsed on the phone only. Personal numbers and non-UPI apps are skipped without being stored. No SMS text goes into WorkManager's (unencrypted) database |
| Network | No `INTERNET` permission, so data cannot leave the phone |
| Android backups | `allowBackup=false`, and both backup rule files exclude everything |
| Your backups | Password-encrypted `.etbk` file. Tampering is detected. Without the password nobody, including you, can open it |
| Release | R8 shrinking and obfuscation, signed with the release keystore |

Keystore keys can't be exported, so a copy of the app's files taken off the phone can't be decrypted.
**Uninstalling the app or clearing its data deletes everything.** Keep an encrypted backup.

**Google Play note:** SMS permissions are restricted on Play and need a *Permissions Declaration*. The applicationId `com.example.*` must also be changed before uploading. Sideloaded installs are not affected.

---

## Architecture

### Modules
```
app                    Application (Hilt + WorkManager factory), MainActivity, NavHost + bottom bar, deep links, lock overlay
core/model      (JVM)  Money (paise, never Float), Account, Category, Transaction (+ Transfer/refund), DetectedTransaction, Budget, BillReminder…
core/domain     (JVM)  Repository interfaces, use cases, BankSmsParser, BillDueParser, UpiNotificationParser,
                       CategorySuggester, RecurringDetector, RefundMatcher, Weekly/Monthly/Budget calculators
core/data              Offline repositories, encrypted backup (BackupCodec) + CSV export, Hilt bindings
core/database          Room + SQLCipher (schema v4), entities/DAOs, seed data, migrations
core/datastore         Encrypted DataStore for settings
core/security          Keystore keys, AES-GCM cipher, DB passphrase, BiometricPrompt
core/common            Dispatchers, application scope, Clock
core/ui                Theme, MviViewModel base, shared components, formatters
core/automation        SMS reader/receiver, UPI notification listener, importer, WorkManager workers,
                       notifications, budget watcher, insights checker, Quick Settings tile
feature/lock           AppLockManager (auto-lock timeout) + lock screen
feature/dashboard      Overview: totals, budgets, coming up, by category/account, recent
feature/transactions   List (search + filters) and add/edit form (expense/income/transfer/refund)
feature/review         Detected payments and card bills: Add / Ignore / Mark paid
feature/widget         Jetpack Glance add-only home-screen widget + the quick-add popup
feature/settings       Security, automatic tracking, alerts, accounts, categories, budgets, recurring, backup
build-logic            Convention plugins (expense.android.feature, expense.hilt, …)
```
Dependencies only point downwards (`feature → domain → model`), and features never depend on each other.
The parsers and detectors are pure Kotlin in `core/domain`, so they're tested on the JVM.

### MVVM + MVI
Each screen's ViewModel extends `MviViewModel<State, Intent, Effect>`:
- **State**: one immutable `StateFlow<UiState>` that the screen renders.
- **Intent**: the screen calls `onIntent(...)` for every user action.
- **Effect**: one-off events (navigate, snackbar, biometric prompt), sent through a `Channel`.

### Background work (WorkManager + Hilt)
| Work | Schedule |
|---|---|
| SMS catch-up scan | Every 3 h (battery not low), plus at app start |
| Insights: recurring due, bills due or paid, weekly summary | Every 12 h, plus at app start |
| Daily reminder | One-time job re-queued every day for the chosen time |
| Live SMS | `SMS_RECEIVED` broadcast receiver (instant) |
| UPI notifications | `NotificationListenerService` (instant) |
| Budget alerts | A Flow that reacts to every saved entry |

Settings screens only change preferences. `AutomationCoordinator`, started in `Application.onCreate`, schedules or cancels the work to match them.

### Database versions
| Version | Change | Migration |
|---|---|---|
| 1 | Accounts, categories, transactions | — |
| 2 | Category kind (expense/income), reviewed categories | Manual `MIGRATION_1_2` |
| 3 | `detected_transactions` | Auto-migration |
| 4 | Transfers (`toAccountId`), refunds (`refundOfId`), `budgets`, `bill_reminders`, hidden transfer category | Auto-migration + spec |

---

## Tech stack
Kotlin 2.2.10 · AGP 9.3.3 · Gradle 9.5 · Compose BOM 2026.02.01 (Material 3) · Hilt 2.60.1 · androidx.hilt 1.4.0 ·
Navigation 2.10.2 (type-safe routes) · Room 2.8.5 · SQLCipher 4.22.0 · DataStore 1.3.0 · WorkManager 2.12.0 ·
Biometric 1.4.0 · kotlinx.serialization 1.9.0 · Coroutines 1.10.2 · KSP 2.3.12

---

## Build & release

```
./gradlew assembleDebug                          # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease                        # app/build/outputs/apk/release/app-release.apk (signed)
./gradlew bundleRelease                          # app/build/outputs/bundle/release/app-release.aab (Play Store)
./gradlew test                                   # all JVM unit tests
./gradlew :core:database:connectedDebugAndroidTest   # DB migration tests on a device/emulator
```

**Signing:** release builds read `keystore.properties` from the project root (git-ignored). It holds the path to the release keystore (kept outside the project folder) and its passwords:

```
storeFile=<path to your .jks>
storePassword=…
keyAlias=…
keyPassword=…
```

Without this file, `assembleRelease` still builds, but the APK is unsigned.
Never commit or lose that keystore: without it, installed copies can't be updated.
For each release, increase `versionCode` and `versionName` in `app/build.gradle.kts`.

### Tests
| Suite | What it proves |
|---|---|
| `MoneyTest` | Paise arithmetic and parsing, no floating-point errors |
| `MonthlySummaryCalculatorTest`, `InsightsTest` | Totals skip transfers; refunds reduce spending but never below 0; recurring detection; weekly summary; refund matching; bill-due and UPI parsing |
| `BankSmsParserTest` | HDFC, SBI, ICICI, Axis, Kotak and SBI Card formats; ATM and card-bill payments become transfers; OTPs, requests, dues, failures and `-P` promos are rejected |
| `AccountMatchingTest` | SMS → account by last digits, card, or bank name; reminder timing |
| `BackupCodecTest` | Encrypt/decrypt round trip; wrong password and tampering detected |
| `MigrationTest` (device) | Upgrades v1 → v2, v2 → v3, v3 → v4 keep every entry |

**Trying detection on the emulator:**
```
adb emu sms send HDFCBK "Sent Rs.250.00 From HDFC Bank A/C *1234 To SWIGGY On 26/12/26 Ref 436512345678"
adb shell cmd notification post -t "Payment successful" tag "₹40 paid to Raju Tea Stall"   # debug builds only
```

---

## Roadmap
- **Firebase / Supabase sync.**
  - The data model is already sync-ready: UUID ids, `createdAt`/`updatedAt` on every row, soft-delete tombstones.
  - Add a remote data source and a sync worker behind the repository interfaces in `core/data`. No UI changes are needed.
  - Encrypt each record on the phone before upload, so the server only stores ciphertext.
- A Savings type, importing the old Google Sheet, trend charts.
- Before Play Store: change `applicationId`, file the SMS permission declaration, and write a privacy policy.
