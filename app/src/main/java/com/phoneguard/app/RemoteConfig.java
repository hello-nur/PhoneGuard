package com.phoneguard.app;

import android.content.Context;

import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Small settings file kept in the GitHub repository (config.json). It holds the address of the
 * PhoneGuard mail service, so the service can move without a new app version.
 */
final class RemoteConfig {
    private static final String URL_CONFIG =
            "https://raw.githubusercontent.com/" + BuildConfig.GITHUB_REPO + "/main/config.json";

    private RemoteConfig() {
    }

    /** Refreshes the saved settings in the background. */
    static void refreshAsync(Context c) {
        final Context app = c.getApplicationContext();
        new Thread(() -> fetch(app), "config").start();
    }

    /** Returns {relayUrl, relayKey}. Fetches the settings first if none are saved. Blocks. */
    static String[] relay(Context c) {
        if (Prefs.relayUrl(c).isEmpty()) {
            fetch(c);
        }
        return new String[]{Prefs.relayUrl(c), Prefs.relayKey(c)};
    }

    /** Suggested PhoneGuard Admin address from config.json (may be empty). */
    static String apiUrl(Context c) {
        return Prefs.defaultApiUrl(c);
    }

    private static void fetch(Context c) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(URL_CONFIG + "?t=" + (System.currentTimeMillis() / 60000L))
                    .openConnection();
            con.setConnectTimeout(15000);
            con.setReadTimeout(15000);
            con.setRequestProperty("User-Agent", "PhoneGuard-Android");
            if (con.getResponseCode() != 200) {
                return;
            }
            JSONObject o = new JSONObject(Mailer.readAll(con.getInputStream()));
            String url = o.optString("mailRelayUrl", "").trim();
            String key = o.optString("mailRelayKey", "").trim();
            if (url.isEmpty() || url.startsWith("https://")) {
                Prefs.saveRelay(c, url, key);
            }
            String api = o.optString("apiUrl", "").trim();
            if (api.isEmpty() || api.startsWith("https://")) {
                Prefs.saveDefaultApiUrl(c, api);
            }
        } catch (Exception ignored) {
            // Keep the saved settings.
        } finally {
            if (con != null) {
                con.disconnect();
            }
        }
    }
}
