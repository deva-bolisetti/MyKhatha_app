package com.deva.mykhatha;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity implements DriveSyncManager.DriveSyncListener {

    private WebView webView;
    private DriveSyncManager driveSyncManager;
    private ActivityResultLauncher<Intent> googleSignInLauncher;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        webView = findViewById(R.id.khataWebView);

        // Core Configurations for Local Storage Ledger Engines
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);

        webView.setWebViewClient(new WebViewClient());

        driveSyncManager = new DriveSyncManager(this, this);

        // Setup activity result launcher for Google Sign-In
        googleSignInLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        driveSyncManager.handleSignInResult(result.getData());
                    } else {
                        Toast.makeText(this, "Google Sign-In canceled or failed", Toast.LENGTH_SHORT).show();
                    }
                }
        );

        WebAppInterface webAppInterface = new WebAppInterface(this, driveSyncManager);
        webView.addJavascriptInterface(webAppInterface, "AndroidBridge");

        // Target Path (Maps to: app/src/main/assets/www/index.html)
        webView.loadUrl("file:///android_asset/www/index.html");

        // Check if already signed in
        driveSyncManager.checkExistingSignIn();

        // Handle back navigation using WebAppInterface state
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webAppInterface.hasSheet()) {
                    webView.evaluateJavascript("if(typeof closeActiveSheet === 'function') closeActiveSheet();", null);
                } else if (webAppInterface.isDetail()) {
                    webView.evaluateJavascript("navigate('list')", null);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    public void startGoogleSignIn() {
        Intent signInIntent = driveSyncManager.getSignInIntent();
        googleSignInLauncher.launch(signInIntent);
    }

    @Override
    public void onSignInComplete(boolean success, String emailOrError) {
        if (success) {
            Toast.makeText(this, "Connected: " + emailOrError, Toast.LENGTH_SHORT).show();
            webView.evaluateJavascript("if(typeof onGoogleConnected === 'function') onGoogleConnected('" + emailOrError + "');", null);
        } else {
            Toast.makeText(this, emailOrError, Toast.LENGTH_SHORT).show();
            webView.evaluateJavascript("if(typeof onGoogleDisconnected === 'function') onGoogleDisconnected();", null);
        }
    }

    @Override
    public void onSyncComplete(boolean success, String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        String safeMsg = message.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n");
        webView.evaluateJavascript("if(typeof onSyncStatus === 'function') onSyncStatus(" + success + ", '" + safeMsg + "');", null);
    }

    @Override
    public void onRestoreComplete(boolean success, String jsonData) {
        if (success && jsonData != null) {
            String escaped = jsonData.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n").replace("\r", "");
            webView.evaluateJavascript("if(typeof onRestoreData === 'function') onRestoreData('" + escaped + "');", null);
            Toast.makeText(this, "Restored from Google Drive!", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Restore failed or no backup found", Toast.LENGTH_SHORT).show();
        }
    }
}
