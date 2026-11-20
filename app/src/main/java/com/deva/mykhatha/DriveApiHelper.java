package com.deva.mykhatha;

import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class DriveApiHelper {
    private static final String TAG = "DriveApiHelper";
    private static final String FILENAME = "my_khata_backup.json";
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 30000;

    /**
     * Set when the last backup lookup found no file at all, as opposed to the
     * lookup or download failing. Callers need this to avoid telling the user
     * "no backup found" when the backup exists but is merely unreachable.
     */
    private static boolean lastBackupMissing = false;
    private static String lastError = "Unknown error";

    public static String getLastError() {
        return lastError;
    }

    public static boolean wasLastBackupMissing() {
        return lastBackupMissing;
    }

    /**
     * Applies connection and read timeouts so a stalled network can never hang a
     * sync or restore thread forever.
     */
    private static HttpURLConnection openConnection(URL url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);
        return conn;
    }

    public static boolean uploadBackup(String accessToken, String jsonData) {
        lastError = "";
        try {
            String fileId = findFileId(accessToken);
            if (lastError != null && !lastError.isEmpty()) return false;

            if (fileId != null) {
                return updateFileContent(accessToken, fileId, jsonData);
            } else {
                return createFile(accessToken, jsonData);
            }
        } catch (Exception e) {
            lastError = e.toString();
            Log.e(TAG, "Error uploading backup", e);
            return false;
        }
    }

    public static String downloadBackup(String accessToken) {
        lastError = "";
        lastBackupMissing = false;
        try {
            String fileId = findFileId(accessToken);
            if (fileId == null) {
                if (lastError == null || lastError.isEmpty()) {
                    lastBackupMissing = true;
                }
                return null;
            }

            URL url = new URL("https://www.googleapis.com/drive/v3/files/" + fileId + "?alt=media");
            HttpURLConnection conn = openConnection(url);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Authorization", "Bearer " + accessToken);

            int code = conn.getResponseCode();
            if (code == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                br.close();
                return sb.toString();
            } else {
                lastError = readErrorStream(conn, code);
            }
        } catch (Exception e) {
            lastError = e.toString();
            Log.e(TAG, "Error downloading backup", e);
        }
        return null;
    }

    private static String findFileId(String accessToken) {
        try {
            String query = "name='" + FILENAME + "' and trashed=false";
            URL url = new URL("https://www.googleapis.com/drive/v3/files?q=" + java.net.URLEncoder.encode(query, StandardCharsets.UTF_8.toString()));
            HttpURLConnection conn = openConnection(url);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Authorization", "Bearer " + accessToken);

            int code = conn.getResponseCode();
            if (code == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                br.close();

                JSONObject json = new JSONObject(sb.toString());
                JSONArray files = json.getJSONArray("files");
                if (files.length() > 0) {
                    return files.getJSONObject(0).getString("id");
                }
            } else {
                lastError = readErrorStream(conn, code);
            }
        } catch (Exception e) {
            lastError = e.toString();
            Log.e(TAG, "Error finding file ID", e);
        }
        return null;
    }

    private static boolean createFile(String accessToken, String jsonData) {
        try {
            String boundary = "foo_bar_boundary";
            URL url = new URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart");
            HttpURLConnection conn = openConnection(url);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Authorization", "Bearer " + accessToken);
            conn.setRequestProperty("Content-Type", "multipart/related; boundary=" + boundary);
            conn.setDoOutput(true);

            String metadata = "{\"name\":\"" + FILENAME + "\", \"mimeType\":\"application/json\"}";
            String body = "--" + boundary + "\r\n" +
                    "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
                    metadata + "\r\n" +
                    "--" + boundary + "\r\n" +
                    "Content-Type: application/json\r\n\r\n" +
                    jsonData + "\r\n" +
                    "--" + boundary + "--";

            OutputStream os = conn.getOutputStream();
            os.write(body.getBytes(StandardCharsets.UTF_8));
            os.flush();
            os.close();

            int code = conn.getResponseCode();
            if (code == 200 || code == 201) {
                return true;
            } else {
                lastError = readErrorStream(conn, code);
            }
        } catch (Exception e) {
            lastError = e.toString();
            Log.e(TAG, "Error creating file", e);
        }
        return false;
    }

    private static boolean updateFileContent(String accessToken, String fileId, String jsonData) {
        try {
            URL url = new URL("https://www.googleapis.com/upload/drive/v3/files/" + fileId + "?uploadType=media");
            HttpURLConnection conn = openConnection(url);
            conn.setRequestMethod("PATCH");
            conn.setRequestProperty("Authorization", "Bearer " + accessToken);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);

            OutputStream os = conn.getOutputStream();
            os.write(jsonData.getBytes(StandardCharsets.UTF_8));
            os.flush();
            os.close();

            int code = conn.getResponseCode();
            if (code == 200) {
                return true;
            } else {
                lastError = readErrorStream(conn, code);
            }
        } catch (Exception e) {
            lastError = e.toString();
            Log.e(TAG, "Error updating file", e);
        }
        return false;
    }

    private static String readErrorStream(HttpURLConnection conn, int code) {
        try {
            if (conn.getErrorStream() != null) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                br.close();
                String err = "HTTP " + code + ": " + sb.toString();
                Log.e(TAG, err);
                return err;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error reading error stream", e);
        }
        return "HTTP " + code;
    }
}
