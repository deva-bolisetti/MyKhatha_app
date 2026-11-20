package com.deva.mykhatha;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import org.json.JSONObject;

import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements DriveSyncManager.DriveSyncListener {

    private WebView webView;
    private DriveSyncManager driveSyncManager;
    private ActivityResultLauncher<Intent> googleSignInLauncher;
    private ActivityResultLauncher<Intent> pdfPickerLauncher;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Initialize PDFBox Resource Loader
        PDFBoxResourceLoader.init(getApplicationContext());

        webView = findViewById(R.id.khataWebView);

        // Core Configurations for Local Storage Ledger Engines
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                if (request != null && request.getUrl() != null) {
                    String url = request.getUrl().toString();
                    if (url.startsWith("mailto:") || url.startsWith("tel:") || url.startsWith("http://") || url.startsWith("https://")) {
                        try {
                            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                            startActivity(intent);
                            return true;
                        } catch (Exception ignored) {}
                    }
                }
                return super.shouldOverrideUrlLoading(view, request);
            }
        });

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

        // Setup activity result launcher for PDF import
        pdfPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null && result.getData().getData() != null) {
                        Uri pdfUri = result.getData().getData();
                        processPdfImport(pdfUri);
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

    public void startPdfPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        pdfPickerLauncher.launch(intent);
    }

    private void processPdfImport(Uri pdfUri) {
        Toast.makeText(this, "Parsing PDF statement...", Toast.LENGTH_SHORT).show();
        Executors.newSingleThreadExecutor().execute(() -> {
            JSONObject parsed = PdfImporter.parsePdf(this, pdfUri);
            String jsonStr = parsed.toString();
            runOnUiThread(() -> {
                webView.evaluateJavascript("if(typeof onPdfParsed === 'function') onPdfParsed(" + jsonStr + ");", null);
            });
        });
    }

    @Override
    public void onSignInComplete(boolean success, String emailOrError) {
        if (success) {
            Toast.makeText(this, "Connected: " + emailOrError, Toast.LENGTH_SHORT).show();
            webView.evaluateJavascript(
                    "if(typeof onGoogleConnected === 'function') onGoogleConnected(" + quote(emailOrError) + ");", null);
        } else {
            Toast.makeText(this, emailOrError, Toast.LENGTH_SHORT).show();
            webView.evaluateJavascript("if(typeof onGoogleDisconnected === 'function') onGoogleDisconnected();", null);
        }
    }

    @Override
    public void onSyncComplete(boolean success, String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        webView.evaluateJavascript("if(typeof onSyncStatus === 'function') onSyncStatus(" + success + ", "
                + quote(message) + ");", null);
    }

    @Override
    public void onRestoreComplete(boolean success, String jsonDataOrError) {
        if (!success || jsonDataOrError == null) {
            String msg = (jsonDataOrError == null || jsonDataOrError.trim().isEmpty())
                    ? "Restore failed or no backup found"
                    : jsonDataOrError;
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            webView.evaluateJavascript("if(typeof onSyncStatus === 'function') onSyncStatus(false, "
                    + quote(msg) + ");", null);
            return;
        }

        // Only claim success once the payload is a usable ledger; otherwise the
        // user would see "Restored!" while nothing changed.
        String validationError = validateBackup(jsonDataOrError);
        if (validationError != null) {
            Toast.makeText(this, validationError, Toast.LENGTH_LONG).show();
            webView.evaluateJavascript("if(typeof onSyncStatus === 'function') onSyncStatus(false, "
                    + quote(validationError) + ");", null);
            return;
        }

        webView.evaluateJavascript("if(typeof onRestoreData === 'function') onRestoreData("
                + quote(jsonDataOrError) + ");", null);
        Toast.makeText(this, "Restored from Google Drive!", Toast.LENGTH_SHORT).show();
    }

    /**
     * Returns null when the payload is a usable backup, or a user-facing message
     * explaining why it cannot be restored.
     */
    private static String validateBackup(String json) {
        try {
            JSONObject root = new JSONObject(json);
            Object customers = root.opt("customers");
            if (!(customers instanceof org.json.JSONArray)) {
                return "Backup is invalid: missing customer list.";
            }
            return null;
        } catch (Exception e) {
            return "Backup is not valid JSON and was not restored.";
        }
    }

    /**
     * Builds a JavaScript string literal. A plain replace of quotes is not enough
     * because an email or message may contain backslashes, line breaks or a
     * closing script sequence; JSONObject.quote handles every case.
     */
    private static String quote(String value) {
        return value == null ? "''" : JSONObject.quote(value);
    }
}
