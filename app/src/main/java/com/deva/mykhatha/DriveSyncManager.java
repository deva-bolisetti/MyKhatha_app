package com.deva.mykhatha;

import android.app.Activity;
import android.content.Intent;
import android.util.Log;
import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.Scope;

public class DriveSyncManager {
    private static final String TAG = "DriveSyncManager";
    private static final String DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.file";
    private final Activity activity;
    private final GoogleSignInClient googleSignInClient;
    private GoogleSignInAccount signedInAccount;
    private final DriveSyncListener listener;

    public interface DriveSyncListener {
        void onSignInComplete(boolean success, String emailOrError);
        void onSyncComplete(boolean success, String message);
        void onRestoreComplete(boolean success, String jsonData);
    }

    public DriveSyncManager(Activity activity, DriveSyncListener listener) {
        this.activity = activity;
        this.listener = listener;

        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail()
                .requestScopes(new Scope(DRIVE_SCOPE))
                .build();
        googleSignInClient = GoogleSignIn.getClient(activity, gso);
    }

    public Intent getSignInIntent() {
        return googleSignInClient.getSignInIntent();
    }

    public void handleSignInResult(Intent data) {
        GoogleSignIn.getSignedInAccountFromIntent(data)
                .addOnSuccessListener(account -> {
                    signedInAccount = account;
                    Log.d(TAG, "Signed in successfully: " + account.getEmail());
                    if (listener != null) {
                        listener.onSignInComplete(true, account.getEmail());
                    }
                })
                .addOnFailureListener((Exception e) -> {
                    Log.e(TAG, "Sign in failed", e);
                    if (listener != null) {
                        listener.onSignInComplete(false, e.toString());
                    }
                });
    }

    public void signOut() {
        googleSignInClient.signOut().addOnCompleteListener(activity, task -> {
            signedInAccount = null;
            if (listener != null) {
                listener.onSignInComplete(false, "Disconnected");
            }
        });
    }

    public void checkExistingSignIn() {
        GoogleSignInAccount account = GoogleSignIn.getLastSignedInAccount(activity);
        if (account != null && GoogleSignIn.hasPermissions(account, new Scope(DRIVE_SCOPE))) {
            signedInAccount = account;
            if (listener != null) {
                listener.onSignInComplete(true, account.getEmail());
            }
        }
    }

    public boolean isSignedIn() {
        return signedInAccount != null;
    }

    public void syncDataToDrive(String jsonData) {
        if (signedInAccount == null) {
            if (listener != null) {
                listener.onSyncComplete(false, "Not signed in");
            }
            return;
        }
        new Thread(() -> {
            try {
                String token = GoogleAuthUtil.getToken(
                        activity,
                        signedInAccount.getAccount(),
                        "oauth2:" + DRIVE_SCOPE
                );

                boolean success = DriveApiHelper.uploadBackup(token, jsonData);
                String msg = success ? "Synced to Google Drive" : ("Sync failed: " + DriveApiHelper.getLastError());
                activity.runOnUiThread(() -> {
                    if (listener != null) {
                        listener.onSyncComplete(success, msg);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Sync to Drive error", e);
                final String err = e.toString();
                activity.runOnUiThread(() -> {
                    if (listener != null) {
                        listener.onSyncComplete(false, "Sync error: " + err);
                    }
                });
            }
        }).start();
    }

    public void restoreFromDrive() {
        if (signedInAccount == null) {
            if (listener != null) {
                listener.onRestoreComplete(false, "Not signed in");
            }
            return;
        }
        new Thread(() -> {
            try {
                String token = GoogleAuthUtil.getToken(
                        activity,
                        signedInAccount.getAccount(),
                        "oauth2:" + DRIVE_SCOPE
                );
                String jsonData = DriveApiHelper.downloadBackup(token);
                final String failure = (jsonData == null && !DriveApiHelper.wasLastBackupMissing())
                        ? "Restore failed: " + DriveApiHelper.getLastError()
                        : null;
                activity.runOnUiThread(() -> {
                    if (listener != null) {
                        listener.onRestoreComplete(jsonData != null,
                                jsonData != null ? jsonData : failure);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Restore from Drive error", e);
                final String err = e.getLocalizedMessage() != null
                        ? e.getLocalizedMessage()
                        : e.getClass().getSimpleName();
                activity.runOnUiThread(() -> {
                    if (listener != null) {
                        listener.onRestoreComplete(false, "Restore failed: " + err);
                    }
                });
            }
        }).start();
    }
}
