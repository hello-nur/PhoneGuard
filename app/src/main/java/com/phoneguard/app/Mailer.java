package com.phoneguard.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Sends alert emails through the PhoneGuard mail service (a small Google Apps Script web app).
 * The user only gives an email address; no password is stored on the phone. Emails that cannot
 * go out (no internet) are kept and sent when the phone is online again.
 */
final class Mailer {
    private static final int MAX_PENDING = 20;
    private static final Object LOCK = new Object();

    private Mailer() {
    }

    /** Saves the email, schedules a retry, then tries to send everything waiting now. Blocks. */
    static void queueAndSend(Context c, String subject, String body) {
        if (!Prefs.mailConfigured(c)) {
            return;
        }
        synchronized (LOCK) {
            try {
                JSONArray pending = new JSONArray(Prefs.pendingMail(c));
                JSONObject m = new JSONObject();
                m.put("s", subject);
                m.put("b", body);
                pending.put(m);
                while (pending.length() > MAX_PENDING) {
                    pending.remove(0);
                }
                Prefs.setPendingMail(c, pending.toString());
            } catch (Exception e) {
                EventLog.add(c, "Could not save email: " + e.getClass().getSimpleName());
            }
        }
        // Schedule first: if Android stops us halfway, the email still goes out when online.
        Scheduler.scheduleMailRetry(c);
        sendPending(c);
    }

    /** Sends all waiting emails. Returns true when nothing is left waiting. Blocks. */
    static boolean sendPending(Context c) {
        synchronized (LOCK) {
            JSONArray pending;
            try {
                pending = new JSONArray(Prefs.pendingMail(c));
            } catch (Exception e) {
                Prefs.setPendingMail(c, "[]");
                return true;
            }
            if (pending.length() == 0) {
                return true;
            }
            if (!Prefs.mailConfigured(c)) {
                Prefs.setPendingMail(c, "[]");
                return true;
            }
            JSONArray left = new JSONArray();
            String lastError = null;
            for (int i = 0; i < pending.length(); i++) {
                JSONObject m = pending.optJSONObject(i);
                if (m == null) {
                    continue;
                }
                if (lastError != null) {
                    left.put(m);
                    continue;
                }
                String err = send(c, Prefs.mailTo(c), m.optString("s"), m.optString("b"));
                if (err == null) {
                    EventLog.add(c, "Email sent: " + m.optString("s"));
                } else {
                    lastError = err;
                    left.put(m);
                }
            }
            Prefs.setPendingMail(c, left.toString());
            if (lastError != null) {
                EventLog.add(c, "Email waiting (" + left.length() + "): " + lastError);
            }
            return left.length() == 0;
        }
    }

    /** Sends one email now. Returns null on success, or a short error text. Never on the main thread. */
    static String send(Context c, List<String> to, String subject, String body) {
        if (to.isEmpty()) {
            return "No email address set";
        }
        String[] relay = RemoteConfig.relay(c);
        if (relay[0].isEmpty()) {
            return "The PhoneGuard mail service is not ready yet";
        }
        try {
            JSONObject req = new JSONObject();
            req.put("key", relay[1]);
            req.put("to", android.text.TextUtils.join(",", to));
            req.put("subject", subject);
            req.put("body", body);
            req.put("app", BuildConfig.VERSION_NAME);
            byte[] payload = req.toString().getBytes(StandardCharsets.UTF_8);

            HttpURLConnection con = (HttpURLConnection) new URL(relay[0]).openConnection();
            String reply;
            try {
                con.setConnectTimeout(20000);
                con.setReadTimeout(30000);
                con.setDoOutput(true);
                con.setRequestMethod("POST");
                // Apps Script runs the request, then redirects to the result; read it ourselves.
                con.setInstanceFollowRedirects(false);
                con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                con.setRequestProperty("User-Agent", "PhoneGuard-Android");
                con.setFixedLengthStreamingMode(payload.length);
                try (OutputStream out = con.getOutputStream()) {
                    out.write(payload);
                }
                int code = con.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String next = con.getHeaderField("Location");
                    if (next == null) {
                        return "Mail service gave no answer";
                    }
                    reply = get(next);
                } else if (code == 200) {
                    reply = readAll(con.getInputStream());
                } else {
                    return "Mail service answered " + code;
                }
            } finally {
                con.disconnect();
            }
            JSONObject res = new JSONObject(reply);
            if (res.optBoolean("ok", false)) {
                return null;
            }
            return "Mail service: " + res.optString("error", "unknown error");
        } catch (IOException e) {
            return "No internet connection (" + e.getClass().getSimpleName() + ")";
        } catch (Exception e) {
            return "Email error (" + e.getClass().getSimpleName() + ")";
        }
    }

    private static String get(String url) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        try {
            con.setConnectTimeout(20000);
            con.setReadTimeout(30000);
            con.setRequestProperty("User-Agent", "PhoneGuard-Android");
            if (con.getResponseCode() != 200) {
                throw new IOException("HTTP " + con.getResponseCode());
            }
            return readAll(con.getInputStream());
        } finally {
            con.disconnect();
        }
    }

    static String readAll(InputStream in) throws IOException {
        try (InputStream s = in) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = s.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /** Splits "a@x.com, b@y.com" into a clean list. */
    static List<String> splitAddresses(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) {
            return out;
        }
        for (String s : raw.split("[,;\\s]+")) {
            String t = s.trim();
            if (!t.isEmpty() && !out.contains(t)) {
                out.add(t);
            }
        }
        return out;
    }

    static boolean looksLikeEmail(String s) {
        return s != null && s.matches("[^@\\s<>,;]+@[^@\\s<>,;]+\\.[^@\\s<>,;]+");
    }
}
