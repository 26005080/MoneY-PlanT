# MoneY PlanT

**MoneY PlanT** is an offline-first Android cash-savings tracker built with Kotlin, Jetpack Compose (Material 3), Room, DataStore, WorkManager, Firebase Authentication (Google Sign-In via Credential Manager), and Cloud Firestore.

Unlike ordinary expense trackers that only store a lump sum, MoneY PlanT tracks your physical savings **banknote by banknote and coin by coin** in Bangladeshi Taka (`৳`).

---

## Core Features

- **Denomination-Level Stock Tracking**
  - Default notes always active: `৳2, ৳5, ৳10, ৳20, ৳50, ৳100, ৳200, ৳500, ৳1000`.
  - Optional denominations toggleable in Settings (OFF by default): `৳1 Note` and Coins (`৳1, ৳2, ৳5`).
  - Notes and coins of equal face value (e.g., `৳2 Note` vs `৳2 Coin`) are tracked as strictly separate stock items.
- **Strict Pure-Kotlin Accounting Engine**
  - All money math uses integer `Int` / `Long` taka (never `Float` or `Double`).
  - Full chronological stock simulation prevents saving, editing, backdating, or deleting any transaction that would make any denomination stock negative on any date.
  - Transaction totals and reports are always derived from `transaction_items` (`sum(denomination × count)`).
- **Dashboard & Plant Growth**
  - Current total savings formatted with Bangladeshi digit grouping (`৳1,00,000`), savings goal progress bar, and a 5-stage custom Compose Canvas plant illustration (`Seed -> Sprout -> Small Plant -> Tree -> Fruit Tree`).
  - Today and This Month quick summaries plus a full current denomination stock table.
- **Reports & Exports**
  - **Daily, Monthly, Yearly, and Custom Date Range** reports with period-over-period comparison, custom Canvas grouped bar chart, 9-column denomination breakdown table, and **No activity in this period** zero-activity handling.
  - **Native Android PDF** export and **UTF-8 BOM CSV** export (supporting Bengali text in Excel/Sheets) shared via Android `FileProvider`.
- **Offline-First Google Account Sync**
  - Works completely offline and in guest mode (`ownerUid = null`) with Room as the single source of truth.
  - Optional Google Sign-In (Android Credential Manager + Firebase Auth, basic profile/email scopes only) syncs transactions (`users/{uid}/transactions/{transactionId}`) and settings (`users/{uid}/settings/profile`) to Cloud Firestore.
  - Uses UUID primary keys, `PENDING` / `SYNCED` / `ERROR` states, last-write-wins (`updatedAt`), tombstone deletes (`deletedAt`) to prevent resurrection, WorkManager + network reconnect auto-sync, first sign-in merge choices, and strict per-UID account isolation.
- **Bilingual Bengali & English + Security**
  - Default Bengali (`bn`) and English (`en`) runtime language switching, System/Light/Dark Material 3 themes, local JSON backup/restore, WorkManager deposit reminders, and optional 4-digit PIN + Biometric app lock.

---

## Project Specifications

- **Package Name (`applicationId`)**: `com.arafat.moneyplant`
- **Minimum SDK**: `26` (Android 8.0)
- **Target / Compile SDK**: `36`
- **Architecture**: Compose UI + ViewModel + Repository + Room/DataStore + Pure-Kotlin Domain Engines (`AccountingEngine`, `ReportEngine`, `SyncMergeEngine`, `MoneyFormatter`)

---

## Key Project Files

- `app/src/main/java/com/arafat/moneyplant/domain/`: `Models.kt`, `MoneyFormatter.kt`, `AccountingEngine.kt`, `ReportEngine.kt`, `SyncMergeEngine.kt`
- `app/src/main/java/com/arafat/moneyplant/data/local/`: `RoomEntities.kt`, `TransactionDao.kt`, `MoneyPlantDatabase.kt`, `SettingsDataStore.kt`
- `app/src/main/java/com/arafat/moneyplant/data/remote/`: `GoogleAuthHelper.kt`, `FirestoreSyncDataSource.kt`, `FirestoreErrorHandler.kt`
- `app/src/main/java/com/arafat/moneyplant/data/repository/`: `MoneyPlantRepository.kt`
- `app/src/main/java/com/arafat/moneyplant/data/backup/BackupCodec.kt` & `data/export/ReportExporter.kt`
- `app/src/main/java/com/arafat/moneyplant/worker/`: `SyncWorker.kt`, `ReminderWorker.kt`
- `app/src/main/java/com/arafat/moneyplant/ui/`: `MoneyPlantApp.kt`, `MoneyPlantViewModel.kt`, screens (`HomeScreen.kt`, `AddEditTransactionScreen.kt`, `HistoryScreen.kt`, `ReportScreen.kt`, `SettingsScreen.kt`, `AppLockScreen.kt`), and custom components (`DenominationChip.kt`, `MoneyPlantIllustration.kt`, `ReportBarChart.kt`)
- `firestore.rules` & `firebase-blueprint.json`: Zero-trust Cloud Firestore rules and schema

---

## Opening & Running in Android Studio

1. Open the root folder in Android Studio (Meerkat / Ladybug or newer with JDK 17/21 and Android SDK 36 installed).
2. Let Gradle sync dependencies.
3. Run the app on an Android 8.0+ (API 26+) device or emulator, or run unit/Robolectric tests from the terminal:
   ```bash
   gradle :app:testDebugUnitTest
   ```

> **Note:** Offline guest mode, Room persistence, reports, PDF/CSV exports, JSON backup/restore, reminders, and app lock all work immediately even without configuring `google-services.json`.

---

## Firebase & Google Sign-In Setup

This repository is provisioned with Firebase configuration, and you can also point it to your own Firebase project at any time:

1. **Create a Firebase Project** in the [Firebase Console](https://console.firebase.google.com/).
2. **Register the Android App** using package name `com.arafat.moneyplant`.
3. **Add Signing Fingerprints (SHA-1 and SHA-256)** in Firebase Project Settings -> Your apps:
   ```bash
   keytool -list -v -keystore debug.keystore -alias androiddebugkey -storepass android -keypass android
   ```
   Also add your release keystore SHA-1/SHA-256 if publishing a release build.
4. **Download `google-services.json`** and place it in `app/google-services.json`.
   - Ensure the Web OAuth client ID from Google Sign-In is present in `google-services.json` (`oauth_client` with `client_type: 3`) so Gradle generates `R.string.default_web_client_id` for Credential Manager.
5. **Enable Google Authentication**:
   - In Firebase Console -> **Authentication -> Sign-in method**, enable **Google**.
6. **Create Cloud Firestore & Deploy Rules**:
   - Create a Firestore database and deploy `firestore.rules`:
     ```bash
     firebase deploy --only firestore:rules
     ```
   - Security rules restrict every document under `users/{uid}/**` strictly to `request.auth != null && request.auth.uid == uid`.

---

## JSON Backup & Restore

- **Export**: Go to **Settings -> Local Backup -> Export JSON Backup** to save a versioned `moneyplant_backup_*.json` file containing your settings and all active transactions with their exact `id`, `kind` (`NOTE`/`COIN`), `denomination`, and `count`.
- **Restore**: Tap **Import / Restore JSON**, select a `.json` backup file, review the transaction count preview, and confirm. The app validates schema version, field types, and chronological denomination stock before replacing local data (and uploads to your signed-in account when online).
