package com.phoneguard.app;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Checks the GitHub releases of this app and installs a newer APK.
 * The new APK must be signed with the same key, which the GitHub build makes sure of.
 */
final class Updater {

    static final class Info {
        String version;
        String notes;
        String apkUrl;
        long size;
    }

    interface CheckCallback {
        /** info is null when there is no newer version; error is null when the check worked. */
        void done(Info info, String error);
    }

    interface InstallCallback {
        void progress(int percent);

        /** error is null when the APK was handed to Android for installing. */
        void done(String error);
    }

    private Updater() {
    }

    static void check(CheckCallback cb) {
        new Thread(() -> {
            Info found = null;
            String error = null;
            try {
                found = fetchLatest();
                if (found != null && compareVersions(found.version, BuildConfig.VERSION_NAME) <= 0) {
                    found = null;
                }
            } catch (Exception e) {
                error = e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "");
            }
            cb.done(found, error);
        }, "update-check").start();
    }

    private static Info fetchLatest() throws Exception {
        URL url = new URL("https://api.github.com/repos/" + BuildConfig.GITHUB_REPO + "/releases/latest");
        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        try {
            con.setConnectTimeout(15000);
            con.setReadTimeout(20000);
            con.setRequestProperty("Accept", "application/vnd.github+json");
            con.setRequestProperty("User-Agent", "PhoneGuard-Android");
            int code = con.getResponseCode();
            if (code == 404) {
                return null; // No release published yet.
            }
            if (code != 200) {
                throw new IOException("GitHub answered " + code);
            }
            JSONObject o;
            try (InputStream in = con.getInputStream()) {
                o = new JSONObject(readAll(in));
            }
            String tag = o.optString("tag_name", "");
            Info info = new Info();
            info.version = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
            info.notes = o.optString("body", "");
            JSONArray assets = o.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (a.optString("name", "").toLowerCase(java.util.Locale.US).endsWith(".apk")) {
                        info.apkUrl = a.optString("browser_download_url", null);
                        info.size = a.optLong("size", -1L);
                        break;
                    }
                }
            }
            if (info.version.isEmpty() || info.apkUrl == null) {
                return null;
            }
            return info;
        } finally {
            con.disconnect();
        }
    }

    /** Downloads the APK straight into Android's installer, then Android asks the user to confirm. */
    static void install(Context context, Info info, InstallCallback cb) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            PackageInstaller installer = app.getPackageManager().getPackageInstaller();
            int sessionId = -1;
            try {
                PackageInstaller.SessionParams params =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(app.getPackageName());
                sessionId = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(sessionId)) {
                    HttpURLConnection con = (HttpURLConnection) new URL(info.apkUrl).openConnection();
                    con.setConnectTimeout(15000);
                    con.setReadTimeout(30000);
                    con.setInstanceFollowRedirects(true);
                    con.setRequestProperty("User-Agent", "PhoneGuard-Android");
                    try {
                        int code = con.getResponseCode();
                        if (code != 200) {
                            throw new IOException("Download answered " + code);
                        }
                        long total = con.getContentLengthLong();
                        if (total <= 0) {
                            total = info.size;
                        }
                        try (InputStream in = con.getInputStream();
                             OutputStream out = session.openWrite("base.apk", 0, total > 0 ? total : -1)) {
                            byte[] buf = new byte[64 * 1024];
                            long done = 0;
                            int lastPercent = -1;
                            int n;
                            while ((n = in.read(buf)) != -1) {
                                out.write(buf, 0, n);
                                done += n;
                                if (total > 0) {
                                    int p = (int) (done * 100 / total);
                                    if (p != lastPercent) {
                                        lastPercent = p;
                                        cb.progress(p);
                                    }
                                }
                            }
                            session.fsync(out);
                        }
                    } finally {
                        con.disconnect();
                    }

                    Intent result = new Intent(app, InstallResultReceiver.class);
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                    if (Build.VERSION.SDK_INT >= 31) {
                        flags |= PendingIntent.FLAG_MUTABLE;
                    }
                    PendingIntent pi = PendingIntent.getBroadcast(app, sessionId, result, flags);
                    session.commit(pi.getIntentSender());
                }
                cb.done(null);
            } catch (Exception e) {
                if (sessionId != -1) {
                    try {
                        installer.abandonSession(sessionId);
                    } catch (RuntimeException ignored) {
                        // Already gone.
                    }
                }
                cb.done(e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : ""));
            }
        }, "update-install").start();
    }

    /** Compares "1.2.10" and "1.2.9" by numbers. Returns >0 when a is newer. */
    static int compareVersions(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        int len = Math.max(x.length, y.length);
        for (int i = 0; i < len; i++) {
            int p = i < x.length ? number(x[i]) : 0;
            int q = i < y.length ? number(y[i]) : 0;
            if (p != q) {
                return Integer.compare(p, q);
            }
        }
        return 0;
    }

    private static int number(String s) {
        StringBuilder d = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch >= '0' && ch <= '9') {
                d.append(ch);
            } else {
                break;
            }
        }
        if (d.length() == 0) {
            return 0;
        }
        try {
            return Integer.parseInt(d.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }
}
