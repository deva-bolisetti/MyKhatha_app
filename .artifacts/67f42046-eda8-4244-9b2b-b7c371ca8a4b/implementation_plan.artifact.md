# Google Drive Auto-Sync Implementation Plan

Add seamless Google Account connection and automated Google Drive backup sync to the My Khata transactional ledger app.

## User Review Required

> [!IMPORTANT]
> **Google Cloud Console Prerequisite**: To enable Google Sign-In and Google Drive API integration on Android, a Google Cloud Project with OAuth 2.0 Client ID (configured with the app's package name `com.example.mykhatha` and debug/release SHA-1 signing certificates) is required. We will implement the complete Android and JavaScript integration structure.

## Open Questions
- Should backups be stored in the App Data Folder (hidden from user's visible Drive) or the main Drive root folder (visible to user as `my_khata_backup.json`)? (Recommendation: Visible Drive folder so the user can easily find or manage their backup).

## Proposed Changes

### Android Native Component (`com.example.mykhatha`)

#### [NEW] [DriveSyncManager.java](file:///C:/Users/devab/AndroidStudioProjects/MyKhatha/app/src/main/java/com/example/mykhatha/DriveSyncManager.java)
- Handles Google Sign-In intent / Account selection.
- Requests OAuth 2.0 token for Google Drive (`https://www.googleapis.com/auth/drive.file`).
- Implements background HTTP requests to search, create, or update `my_khata_backup.json` in Google Drive.

#### [NEW] [WebAppInterface.java](file:///C:/Users/devab/AndroidStudioProjects/MyKhatha/app/src/main/java/com/example/mykhatha/WebAppInterface.java)
- Exposes methods via `@JavascriptInterface` to JavaScript:
  - `connectAccount()`
  - `autoSync(String jsonData)`
  - `restoreBackup()`

#### [MODIFY] [MainActivity.java](file:///C:/Users/devab/AndroidStudioProjects/MyKhatha/app/src/main/java/com/example/mykhatha/MainActivity.java)
- Wires up `WebAppInterface` to the `WebView`.
- Manages activity result callbacks for Google Sign-In.

### Frontend Web Component (`assets/www`)

#### [MODIFY] [index.html](file:///C:/Users/devab/AndroidStudioProjects/MyKhatha/app/src/main/assets/www/index.html)
- Adds a Google Account connection button & sync status indicator in the backup sheet and header.
- Automatically calls `AndroidBridge.autoSync()` whenever `save()` executes.

## Verification Plan

### Automated Tests
- Build verification via `gradle_build` (`app:assembleDebug`).

### Manual Verification
- Deploy app to connected Android device/emulator.
- Tap "Connect Google Account" and verify OAuth prompt.
- Modify ledger entries and verify background auto-sync to Google Drive.
