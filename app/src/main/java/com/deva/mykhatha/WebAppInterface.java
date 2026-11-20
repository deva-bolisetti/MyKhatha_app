package com.deva.mykhatha;

import android.content.Intent;
import android.webkit.JavascriptInterface;

public class WebAppInterface {
    private final MainActivity activity;
    private final DriveSyncManager driveSyncManager;
    private boolean isDetail = false;
    private boolean hasSheet = false;

    public WebAppInterface(MainActivity activity, DriveSyncManager driveSyncManager) {
        this.activity = activity;
        this.driveSyncManager = driveSyncManager;
    }

    @JavascriptInterface
    public void updateState(String viewMode, boolean sheetOpen) {
        this.isDetail = "detail".equals(viewMode);
        this.hasSheet = sheetOpen;
    }

    public boolean isDetail() {
        return isDetail;
    }

    public boolean hasSheet() {
        return hasSheet;
    }

    @JavascriptInterface
    public void connectGoogleAccount() {
        activity.runOnUiThread(activity::startGoogleSignIn);
    }

    @JavascriptInterface
    public void disconnectGoogleAccount() {
        activity.runOnUiThread(driveSyncManager::signOut);
    }

    @JavascriptInterface
    public void autoSync(String jsonData) {
        driveSyncManager.syncDataToDrive(jsonData);
    }

    @JavascriptInterface
    public void restoreFromDrive() {
        driveSyncManager.restoreFromDrive();
    }

    @JavascriptInterface
    public boolean isSignedIn() {
        return driveSyncManager.isSignedIn();
    }

    @JavascriptInterface
    public void shareText(String text) {
        activity.runOnUiThread(() -> {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TEXT, text);
            Intent chooser = Intent.createChooser(intent, "Share Ledger via");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(chooser);
        });
    }

    @JavascriptInterface
    public void sharePdf(String customerName, String balanceText, String entriesJsonStr) {
        sharePdf(customerName, balanceText, entriesJsonStr, "");
    }

    @JavascriptInterface
    public void sharePdf(String customerName, String balanceText, String entriesJsonStr, String profileName) {
        activity.runOnUiThread(() -> {
            PdfGenerator.generateAndSharePdf(activity, customerName, balanceText, entriesJsonStr, profileName);
        });
    }

    @JavascriptInterface
    public void pickPdfForImport() {
        activity.runOnUiThread(activity::startPdfPicker);
    }

    @JavascriptInterface
    public String getAppVersion() {
        try {
            return activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.0";
        }
    }
}
