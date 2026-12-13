# My Khatha

My Khatha is an Android customer ledger for tracking money you give and receive. Add a customer, record a transaction, and open their ledger to see the running balance in Indian rupees. Entries are saved on the device, so you can keep accounts offline.

[Download My Khatha v2.1.1 for Android](https://github.com/deva-bolisetti/MyKhatha_app/raw/refs/heads/master/downloads/MyKhatha-v2.1.1.apk) · Signed APK · 11 MB · Android 7.0 or later (version code 3).

## Statements and backups

- Generate a customer statement as a PDF and share it from the app.
- Import a supported customer statement PDF. Review the detected customer and transactions before saving them.
- Connect a Google account to back up the ledger to `my_khata_backup.json` in Google Drive and restore it later. Google sign-in is optional for local bookkeeping.

## Run locally

Open the repository root in Android Studio and install Android SDK Platform 37. The Gradle daemon configuration requests JDK 25. Select the **app** run configuration and launch it on a device or emulator running Android 7.0 (API 24) or later.

To build and test from the repository root on Windows, use the included Gradle wrapper. The last command requires a connected device or running emulator.

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat connectedDebugAndroidTest
```

On macOS or Linux, use `./gradlew` with the same task names. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Google Drive setup

To use Drive backup with your own build, enable the Google Drive API in your Google Cloud project and configure an Android OAuth client for package `com.deva.mykhatha` and the SHA-1 fingerprint of the certificate used to sign the installed app. Run the wrapper's `signingReport` task to find the fingerprint. See the [project documentation](project_documentation.md) for setup and troubleshooting.

## Code layout

| Location | Responsibility |
| --- | --- |
| [index.html](app/src/main/assets/www/index.html) | Ledger screens, transaction handling, and persistence in WebView local storage |
| [MainActivity.java](app/src/main/java/com/deva/mykhatha/MainActivity.java) and [WebAppInterface.java](app/src/main/java/com/deva/mykhatha/WebAppInterface.java) | Host the WebView and connect JavaScript actions to Android |
| [PdfGenerator.java](app/src/main/java/com/deva/mykhatha/PdfGenerator.java) and [PdfImporter.java](app/src/main/java/com/deva/mykhatha/PdfImporter.java) | Generate statements and parse imported PDFs |
| [DriveSyncManager.java](app/src/main/java/com/deva/mykhatha/DriveSyncManager.java) and [DriveApiHelper.java](app/src/main/java/com/deva/mykhatha/DriveApiHelper.java) | Handle Google sign-in and transfer backups through the Drive API |
