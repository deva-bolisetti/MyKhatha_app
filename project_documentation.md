# My Khata Android Wrapper & Google Drive Sync - Project Documentation

This document provides a comprehensive overview of the **My Khata** Android application wrapper, its architecture, implementation details, troubleshooting steps, and release guide.

---

## 1. Project Overview
My Khata is a lightweight transactional ledger web application (`index.html`) featuring:
- **Client-Side Storage**: Powered by HTML5 `localStorage` (`khata_v1`).
- **Local Currency Formatting**: Formatted in Indian Rupees (`en-IN` for ₹).
- **PDF Customer Statement Import (v2.1)**: Parses customer PDF transaction statements from Khatabook and other ledger apps using native `PdfImporter` (PDFBox) with preview and confirmation before saving.
- **Android WebView Container**: Wraps the web ledger in a native Android app with DOM storage, JavaScript execution, and file access enabled.
- **Automated Cloud Backup**: Seamless background sync and restore with the user's personal Google Drive (`my_khata_backup.json`).

---

## 2. Architecture & Components

### A. Android Native Layer (`com.deva.mykhatha`)
- **[MainActivity.java](file:///C:/Users/devab/AndroidStudioProjects/MyKhatha/app/src/main/java/com/deva/mykhatha/MainActivity.java)**:
  - Initializes the `WebView`, configures `WebSettings` (JavaScript enabled, DOM storage enabled, file access enabled).
  - Registers the JavaScript interface bridge (`WebAppInterface`).
  - Launches PDF document picker for PDF statement import and forwards parsed JSON to JS (`onPdfParsed`).
  - Handles back navigation via modern AndroidX `OnBackPressedDispatcher` to support SPA history and modal closing.
- **[PdfImporter.java](file:///C:/Users/devab/AndroidStudioProjects/MyKhatha/app/src/main/java/com/deva/mykhatha/PdfImporter.java)**:
  - Uses PDFBox for Android (`PDFBoxResourceLoader`) to extract text and parse customer names, phone numbers, transaction dates, debit/credit types (gave/got), and amounts.
- **[WebAppInterface.java](file:///C:/Users/devab/AndroidStudioProjects/MyKhatha/app/src/main/java/com/deva/mykhatha/WebAppInterface.java)**:
  - Exposes native Android functions (`connectGoogleAccount`, `disconnectGoogleAccount`, `autoSync`, `restoreFromDrive`, `isSignedIn`, `pickPdfForImport`, `getAppVersion`, `updateState`) to JavaScript via `@JavascriptInterface`.
- **[DriveSyncManager.java](file:///C:/Users/devab/AndroidStudioProjects/MyKhatha/app/src/main/java/com/deva/mykhatha/DriveSyncManager.java)**:
  - Handles Google Sign-In account selection and token acquisition using Google Play Services (`play-services-auth`).
  - Manages background threads for uploading and downloading backups without blocking the main UI thread.
- **[DriveApiHelper.java](file:///C:/Users/devab/AndroidStudioProjects/MyKhatha/app/src/main/java/com/deva/mykhatha/DriveApiHelper.java)**:
  - Implements lightweight Google Drive REST API v3 requests (`HttpURLConnection`) to search, create, update, and download `my_khata_backup.json` in the user's visible Google Drive root folder.
- **[AndroidManifest.xml](file:///C:/Users/devab/AndroidStudioProjects/MyKhatha/app/src/main/AndroidManifest.xml)**:
  - Requires `<uses-permission android:name="android.permission.INTERNET" />`.

### B. Frontend Web Layer (`assets/www/index.html`)
- **Single Page Application (SPA)**: Renders customer list and customer detail views dynamically.
- **Multi-Select Deletion**: Supports selecting and deleting multiple ledger entries or multiple customers at once.
- **Google Drive Integration**: Auto-syncs changes on save, provides manual sync/restore, and displays last synced timestamps.

---

## 3. Google Cloud Console Configuration Guide

To enable Google Sign-In and Google Drive sync, the Google Cloud Project must be configured correctly:

### Step 1: Enable Google Drive API
1. Go to [Google Cloud Console](https://console.cloud.google.com/).
2. Navigate to **APIs & Services** > **Library**.
3. Search for **Google Drive API** and click **Enable**.

### Step 2: Configure OAuth Consent Screen & Branding
1. Go to **Audience** (OAuth consent screen).
2. Set User type to **External**.
3. Go to **Branding**:
   - App Name: `My Khatha`
   - User Support Email: Your Gmail address
   - App Home Page & Privacy Policy/Terms links (e.g., GitHub Gist or Google Docs).
   - **Authorised domains**: Add `google.com` and `github.com` (matching your link domains).
4. Go back to **Audience** and set publishing status to **In production** (Published).

### Step 3: Create Android OAuth Client ID & Add SHA-1 Fingerprints
Google Sign-In strictly verifies the cryptographic signature (SHA-1 fingerprint) of the installed APK. You must register **both** your Debug SHA-1 (for testing via USB) and your Release SHA-1 (for signed production APKs).

#### How to find your SHA-1 fingerprints:
* **Debug SHA-1** (for development/USB debugging):
  Run in Android Studio Terminal:
  ```powershell
  ./gradlew signingReport
  ```
  Copy the `SHA1:` string under the `debug` variant.
* **Release SHA-1** (for signed release APKs):
  Run in Android Studio Terminal:
  ```powershell
  keytool -list -v -keystore "path/to/your/release-key.jks" -alias your_key_alias
  ```
  Enter your keystore password and copy the `SHA1:` string.

#### Adding SHA-1 in Google Cloud Console:
1. Go to **Clients** in Google Cloud Console.
2. Create or edit your Android Client ID.
3. Package name: `com.deva.mykhatha`
4. Paste your Debug SHA-1.
5. Click **Add Another Certificate** and paste your Release SHA-1.
6. Click **Save**.

---

## 4. How to Generate a Signed Release APK in Android Studio

1. In Android Studio, go to top menu: **Build** > **Generate Signed Bundle / APK...**
2. Choose **APK** and click **Next**.
3. Click **Create new...** to create your signing keystore (`.jks` file):
   - Choose destination path and filename (e.g., `mykhatha-release.jks`).
   - Set a secure password and key alias (e.g., `mykhathakey`).
   - Fill in validity (e.g., 25 years) and your details.
4. Select your newly created keystore, enter passwords, and click **Next**.
5. Select **release** build type and check both **V1 (Jar Signature)** and **V2 (Full APK Signature Scheme)**.
6. Click **Finish**.
7. Find your finished production-ready APK at `app/release/app-release.apk`.

---

## 5. Troubleshooting & Common Issues

| Issue | Cause | Solution |
| :--- | :--- | :--- |
| **Sync failed: HTTP 403 (Service Disabled)** | Google Drive API is not enabled in Google Cloud Console. | Enable Google Drive API under *APIs & Services > Library*. |
| **Google Sign-In Canceled / Failed** | SHA-1 fingerprint mismatch between APK and Google Cloud Console. | Run `./gradlew signingReport` or `keytool`, get the correct SHA-1, and add it under *Clients* in Google Cloud Console. |
| **Sync failed: Missing Internet permission** | `INTERNET` permission missing in manifest. | Ensure `<uses-permission android:name="android.permission.INTERNET" />` is in `AndroidManifest.xml`. |
| **App opens to a blank screen** | JavaScript syntax error in `index.html`. | Check JavaScript `try/catch` and syntax blocks. |
