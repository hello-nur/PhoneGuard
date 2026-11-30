package com.phoneguard.app;

import android.content.Context;
import android.location.Location;
import android.os.BatteryManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Talks to the PhoneGuard Admin website (Laravel API /api/v1): logs in, registers this phone,
 * reports its state about every 15 minutes, sends alerts, and carries out commands from the
 * website (locate, Lost mode, alarm, new PIN). Every method blocks: never call on the main thread.
 */
final class Cloud {
    private static final Object LOCK = new Object();
    private static final int MAX_PENDING_EVENTS = 30;

    static final class ApiException extends IOException {
        private static final long serialVersionUID = 1L;
        final int code;

        ApiException(int code, String message) {
            super(message);
            this.code = code;
        }
    }

    private Cloud() {
    }

    /** "https://abc.ngrok.app/" -> "https://abc.ngrok.app". Returns null if it is not a valid https address. */
    static String cleanUrl(String raw) {
        if (raw == null) {
            return null;
        }
        String u = raw.trim();
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        if (u.endsWith("/api/v1")) {
            u = u.substring(0, u.length() - 7);
        }
        if (!u.startsWith("https://") || u.length() < 12 || u.contains(" ")) {
            return null;
        }
        return u;
    }

    // ---------------- Login ----------------

    /** Logs in (or creates the account when name is not null) and registers this phone. Returns null or an error. */
    static String connect(Context c, String url, String name, String email, String password) {
        synchronized (LOCK) {
            try {
                JSONObject body = new JSONObject();
                if (name != null) {
                    body.put("name", name);
                }
                body.put("email", email);
                body.put("password", password);
                body.put("device_name", Build.MANUFACTURER + " " + Build.MODEL);
                JSONObject res = request(url, name != null ? "/auth/register" : "/auth/login", null, body);
                String token = res.optString("token", "");
                if (token.isEmpty()) {
                    return "The server did not give a login token.";
                }
                Prefs.saveCloudLogin(c, url, email, token);
                registerDevice(c);
                EventLog.add(c, "Connected to the web dashboard as " + email);
                return null;
            } catch (ApiException e) {
                return e.getMessage();
            } catch (Exception e) {
                return "No connection to the server (" + e.getClass().getSimpleName() + ")";
            }
        }
    }

    static void disconnect(Context c) {
        synchronized (LOCK) {
            String url = Prefs.cloudUrl(c);
            String token = Prefs.cloudToken(c);
            if (!url.isEmpty() && !token.isEmpty()) {
                try {
                    request(url, "/auth/logout", token, new JSONObject());
                } catch (Exception ignored) {
                    // Forget the login anyway.
                }
            }
            Prefs.clearCloudLogin(c);
            EventLog.add(c, "Disconnected from the web dashboard.");
        }
    }

    private static void registerDevice(Context c) throws Exception {
        JSONObject body = new JSONObject();
        String id = Prefs.cloudDevice(c);
        if (!id.isEmpty()) {
            body.put("device_id", id);
        }
        String owner = Prefs.owner(c).trim();
        String phoneName = owner.isEmpty() ? Build.MODEL : owner + "'s phone";
        body.put("name", phoneName.length() > 100 ? phoneName.substring(0, 100) : phoneName);
        body.put("model", Build.MANUFACTURER + " " + Build.MODEL);
        putIfNotEmpty(body, "imei1", Prefs.imei1(c));
        putIfNotEmpty(body, "imei2", Prefs.imei2(c));
        body.put("app_version", BuildConfig.VERSION_NAME);
        JSONObject res = request(Prefs.cloudUrl(c), "/devices", Prefs.cloudToken(c), body);
        String newId = res.getJSONObject("device").getString("id");
        Prefs.saveCloudDevice(c, newId);
    }

    // ---------------- Sync ----------------

    /**
     * Sends this phone's state and carries out the waiting commands. freshFix asks for a new GPS
     * fix (slower, uses battery); otherwise the last known location is sent.
     */
    static void sync(Context c, boolean freshFix) {
        if (!Prefs.cloudConnected(c)) {
            return;
        }
        synchronized (LOCK) {
            try {
                flushEvents(c);
                JSONArray commands = sendState(c, freshFix ? Guard.FULL_WAIT_MS : 0L);
                for (int i = 0; i < commands.length(); i++) {
                    JSONObject cmd = commands.optJSONObject(i);
                    if (cmd != null) {
                        runCommand(c, cmd);
                    }
                }
                Prefs.setCloudResult(c, System.currentTimeMillis(), null);
            } catch (ApiException e) {
                if (e.code == 401) {
                    Prefs.clearCloudLogin(c);
                    EventLog.add(c, "Web dashboard login expired. Connect again in the app.");
                } else if (e.code == 404) {
                    // The phone was removed on the website: register it again next time.
                    Prefs.saveCloudDevice(c, "");
                    try {
                        registerDevice(c);
                    } catch (Exception ignored) {
                        // Try again at the next sync.
                    }
                }
                Prefs.setCloudResult(c, 0L, e.getMessage());
            } catch (Exception e) {
                Prefs.setCloudResult(c, 0L, "No connection (" + e.getClass().getSimpleName() + ")");
            }
        }
    }

    private static JSONArray sendState(Context c, long waitMs) throws Exception {
        JSONObject body = new JSONObject();
        Location l = LocationHelper.get(c, waitMs);
        if (l != null) {
            body.put("lat", l.getLatitude());
            body.put("lng", l.getLongitude());
            if (l.hasAccuracy()) {
                body.put("accuracy", (double) l.getAccuracy());
            }
            body.put("located_at", l.getTime());
        }
        int battery = battery(c);
        if (battery >= 0) {
            body.put("battery", battery);
        }
        JSONArray sims = new JSONArray();
        for (Watch.Sim s : Watch.activeSims(c)) {
            JSONObject o = new JSONObject();
            o.put("slot", s.slot);
            o.put("carrier", s.carrier.length() > 60 ? s.carrier.substring(0, 60) : s.carrier);
            String n = DeviceInfo.rawNumber(c, s.subId);
            if (n != null) {
                o.put("number", n);
            }
            sims.put(o);
        }
        body.put("sims", sims);
        body.put("lost_mode", Prefs.isLost(c));
        body.put("location_on", LocationHelper.isEnabled(c));
        String newSim = Prefs.pendingNewSim(c);
        body.put("new_sim", newSim == null ? JSONObject.NULL : newSim);
        body.put("app_version", BuildConfig.VERSION_NAME);
        String net = DeviceInfo.connectionName(c);
        body.put("network", net.length() > 120 ? net.substring(0, 120) : net);

        JSONObject res = request(Prefs.cloudUrl(c), "/devices/" + Prefs.cloudDevice(c) + "/sync",
                Prefs.cloudToken(c), body);
        JSONArray cmds = res.optJSONArray("commands");
        return cmds == null ? new JSONArray() : cmds;
    }

    private static void runCommand(Context c, JSONObject cmd) throws Exception {
        long id = cmd.optLong("id", -1L);
        String kind = cmd.optString("kind", "");
        if (id < 0) {
            return;
        }
        List<String> done = new ArrayList<>(Arrays.asList(Prefs.cloudDoneCommands(c).split(",")));
        String key = String.valueOf(id);
        String status = "done";
        String result;
        boolean wipeAfterAck = false;
        if (done.contains(key)) {
            result = "already done";
        } else {
            EventLog.add(c, "Web command: " + kind);
            switch (kind) {
                case "locate":
                    if (LocationGuard.protecting(c)) {
                        LocationGuard.turnOn(c);
                    }
                    sendState(c, Guard.FULL_WAIT_MS);
                    result = "location sent";
                    break;
                case "lost_on":
                    Prefs.setLost(c, true, null, System.currentTimeMillis());
                    LocationGuard.turnOn(c);
                    LostLock.ensure(c);
                    result = AdminHelper.isActive(c) ? "Lost mode on, phone locks after every unlock"
                            : "Lost mode on (screen lock off: device admin is off)";
                    break;
                case "lost_off":
                    Prefs.setLost(c, false, null, System.currentTimeMillis());
                    LostLock.stop(c);
                    result = "Lost mode off";
                    break;
                case "wipe":
                    if (AdminHelper.canWipe(c)) {
                        wipeAfterAck = true;
                        result = "erasing the phone now";
                    } else {
                        status = "failed";
                        result = AdminHelper.isActive(c)
                                ? "not allowed yet: on the phone open PhoneGuard and tap Device admin to allow Erase"
                                : "not possible: PhoneGuard's protection (device admin) is off";
                    }
                    break;
                case "alarm":
                    Alarm.play(c, Guard.ALARM_MS);
                    result = "alarm rang";
                    break;
                case "set_pin": {
                    JSONObject p = cmd.optJSONObject("payload");
                    String hash = p == null ? "" : p.optString("pin_hash", "");
                    int len = p == null ? 0 : p.optInt("pin_len", 0);
                    if (hash.matches("[0-9a-f]{64}") && len >= 4 && len <= 8) {
                        Prefs.setPinHash(c, hash, len);
                        result = "new PIN set";
                    } else {
                        status = "failed";
                        result = "bad PIN data";
                    }
                    break;
                }
                default:
                    status = "failed";
                    result = "unknown command";
            }
            done.add(key);
            while (done.size() > 50) {
                done.remove(0);
            }
            Prefs.setCloudDoneCommands(c, android.text.TextUtils.join(",", done));
        }
        JSONObject ack = new JSONObject();
        ack.put("status", status);
        ack.put("result", result);
        request(Prefs.cloudUrl(c), "/devices/" + Prefs.cloudDevice(c) + "/commands/" + id + "/ack",
                Prefs.cloudToken(c), ack);
        if (wipeAfterAck) {
            EventLog.add(c, "Erasing the phone (web command).");
            try {
                AdminHelper.wipe(c);
            } catch (RuntimeException e) {
                EventLog.add(c, "Erase failed: " + e.getClass().getSimpleName());
                JSONObject ev = new JSONObject();
                ev.put("kind", "info");
                ev.put("message", "Erase failed on the phone: " + e.getClass().getSimpleName());
                request(Prefs.cloudUrl(c), "/devices/" + Prefs.cloudDevice(c) + "/events", Prefs.cloudToken(c), ev);
            }
        }
    }

    // ---------------- Events ----------------

    /** Queues an alert for the website and tries to send it now. Blocks. */
    static void event(Context c, String kind, String message, Location l) {
        if (!Prefs.cloudConnected(c)) {
            return;
        }
        synchronized (LOCK) {
            try {
                JSONArray q = new JSONArray(Prefs.cloudPendingEvents(c));
                JSONObject e = new JSONObject();
                e.put("kind", kind);
                e.put("message", message.length() > 1900 ? message.substring(0, 1900) : message);
                if (l != null) {
                    e.put("lat", l.getLatitude());
                    e.put("lng", l.getLongitude());
                }
                q.put(e);
                while (q.length() > MAX_PENDING_EVENTS) {
                    q.remove(0);
                }
                Prefs.setCloudPendingEvents(c, q.toString());
                flushEvents(c);
            } catch (Exception ignored) {
                // Sent at the next sync.
            }
        }
    }

    private static void flushEvents(Context c) throws Exception {
        JSONArray q = new JSONArray(Prefs.cloudPendingEvents(c));
        while (q.length() > 0) {
            try {
                request(Prefs.cloudUrl(c), "/devices/" + Prefs.cloudDevice(c) + "/events",
                        Prefs.cloudToken(c), q.getJSONObject(0));
            } catch (ApiException e) {
                // An older website may not know a new kind of alert (422): drop it, keep the rest.
                if (e.code != 422) {
                    throw e;
                }
            }
            q.remove(0);
            Prefs.setCloudPendingEvents(c, q.toString());
        }
    }

    // ---------------- HTTP ----------------

    private static JSONObject request(String base, String path, String token, JSONObject body) throws Exception {
        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection con = (HttpURLConnection) new URL(base + "/api/v1" + path).openConnection();
        try {
            con.setConnectTimeout(20000);
            con.setReadTimeout(30000);
            con.setRequestMethod("POST");
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            con.setRequestProperty("Accept", "application/json");
            con.setRequestProperty("User-Agent", "PhoneGuard-Android/" + BuildConfig.VERSION_NAME);
            // ngrok shows a warning page to browsers; this header skips it for the app.
            con.setRequestProperty("ngrok-skip-browser-warning", "1");
            if (token != null) {
                con.setRequestProperty("Authorization", "Bearer " + token);
            }
            con.setFixedLengthStreamingMode(payload.length);
            try (OutputStream out = con.getOutputStream()) {
                out.write(payload);
            }
            int code = con.getResponseCode();
            InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream();
            String text = in == null ? "" : Mailer.readAll(in);
            JSONObject json;
            try {
                json = text.isEmpty() ? new JSONObject() : new JSONObject(text);
            } catch (Exception e) {
                throw new ApiException(code, "The server address does not look like PhoneGuard (HTTP " + code + ")");
            }
            if (code >= 400) {
                throw new ApiException(code, errorText(code, json));
            }
            return json;
        } finally {
            con.disconnect();
        }
    }

    private static String errorText(int code, JSONObject json) {
        JSONObject errors = json.optJSONObject("errors");
        if (errors != null && errors.length() > 0) {
            JSONArray first = errors.optJSONArray(errors.keys().next());
            if (first != null && first.length() > 0) {
                return first.optString(0);
            }
        }
        if (code == 401) {
            return "Please log in again.";
        }
        if (code == 429) {
            return "Too many tries. Wait a minute.";
        }
        String m = json.optString("message", "");
        return m.isEmpty() ? "Server error " + code : m;
    }

    private static void putIfNotEmpty(JSONObject o, String key, String value) throws Exception {
        if (value != null && !value.trim().isEmpty()) {
            o.put(key, value.trim());
        }
    }

    private static int battery(Context c) {
        try {
            BatteryManager bm = c.getSystemService(BatteryManager.class);
            return bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        } catch (RuntimeException e) {
            return -1;
        }
    }
}
