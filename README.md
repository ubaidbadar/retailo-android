# Retailo Android

Native Kotlin and Jetpack Compose client for the Retailo store API. The application ID is `app.retailo.shop`. It supports Android 8 and newer.

## Build

Use JDK 21, Android SDK 37 and the checked-in Gradle wrapper. The Android workflow uploads a debug APK. The UI workflow runs on an API 35 emulator with a fixture API. CI never needs a store password.

```sh
bash gradlew testDebugUnitTest assembleDebug
bash gradlew connectedDebugAndroidTest
```

The default API origin is `https://api.retailo.restora.live`. Override the origin in Gradle for a different installation. Omit the API path.

```sh
bash gradlew assembleDebug -PretailoApi=https://your-retailo-server.example
```

Google sign-in requires a public client ID from the server and a Google Android OAuth registration matching the app ID and signing certificate. Email verification and password recovery depend on the server mail settings.

## Code map

- `app/Shop.kt` owns navigation, the active store, permissions and session changes. `app/Routes.kt` maps destinations to screens.
- `ui/Controls.kt` owns reusable fields, sheets, loading states, lists and actions. Store appearance is applied in `ui/theme`.
- `data/Api.kt` owns HTTPS requests, cookies and the live bill stream. Android Keystore protects persisted sessions, cached price lists and pending sales.
- `feature/Checkout.kt` shares product selection between sales and purchases. The server makes the final stock and ledger changes. `data/Totals.kt` mirrors server rounding for the preview.

## Store operations

A signed-in cashier can reuse the last menu loaded in New bill if the connection drops. An unconfirmed sale appears under Pending bills. Check and sync reuses its original identifier after checking the account, store and branch. Pending copies are local to this installation. Sync them before clearing storage or uninstalling. Opening a session, searching customers, purchases and ledger edits require connectivity.

CSV imports use UTF-8 with a header row. Customer columns are name, phone, area and openingKhata. Product columns are name, category, price, size, unit, stock, barcode, brand and cost. The mobile importer accepts one variant per product. Use the product editor to add more variants.

Receipts use the Android print dialog and Save as PDF. Configure the WhatsApp business connection and Windows printer agents on the web. This project does not include production signing credentials or Play deployment.
