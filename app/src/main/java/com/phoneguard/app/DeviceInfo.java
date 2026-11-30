package com.phoneguard.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Collects the details for the alert email: the SIM, its number (when the SIM stores it),
 * the internet connection and public IP address, location, battery and the phone itself.
 */
final class DeviceInfo {
    private DeviceInfo() {
    }

    static String details(Context c, int subId, Location l) {
        StringBuilder sb = new StringBuilder();
        String time = new SimpleDateFormat("dd MMM yyyy, HH:mm:ss (zzz)", Locale.US).format(new Date());
        line(sb, "Time", time);
        line(sb, "Owner", Prefs.owner(c).isEmpty() ? "-" : Prefs.owner(c));
        line(sb, "Phone", Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE);
        line(sb, "IMEI 1", Prefs.imei1(c).isEmpty() ? "-" : Prefs.imei1(c));
        line(sb, "IMEI 2", Prefs.imei2(c).isEmpty() ? "-" : Prefs.imei2(c));
        sb.append('\n');

        sb.append("SIM CARDS NOW IN THE PHONE\n");
        List<Watch.Sim> sims = Watch.activeSims(c);
        if (sims.isEmpty()) {
            sb.append("  No SIM found (or phone permission is off).\n");
        }
        for (Watch.Sim s : sims) {
            sb.append("  Slot ").append(s.slot + 1).append(": ").append(s.carrier);
            if (s.subId == subId) {
                sb.append("  <-- NEW SIM");
            }
            sb.append('\n');
            sb.append("    Number: ").append(number(c, s.subId)).append('\n');
        }
        sb.append('\n');

        sb.append("LOCATION\n  ").append(Messages.location(l)).append('\n');
        if (l != null && l.getProvider() != null) {
            sb.append("  Source: ").append(l.getProvider()).append('\n');
        }
        sb.append('\n');

        sb.append("INTERNET\n");
        line(sb, "  Connection", connectionName(c));
        line(sb, "  Public IP", publicIp());
        sb.append("  (The police can ask the mobile operator or Wi-Fi provider who used this IP\n"
                + "  address at this exact time.)\n\n");

        line(sb, "Battery", battery(c));
        return sb.toString();
    }

    private static void line(StringBuilder sb, String label, String value) {
        sb.append(label).append(": ").append(value).append('\n');
    }

    /** The SIM's own phone number for the email, with a note when it is not known. */
    static String number(Context c, int subId) {
        String n = rawNumber(c, subId);
        if (n == null) {
            boolean allowed = c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                    == PackageManager.PERMISSION_GRANTED;
            return allowed ? "not stored on this SIM (see the sender of the alert SMS, or ask the operator)"
                    : "not available (phone permission is off)";
        }
        return n;
    }

    /** The SIM's own phone number, or null. Many SIMs in Bangladesh do not store it. */
    @SuppressWarnings("deprecation")
    static String rawNumber(Context c, int subId) {
        String n = null;
        try {
            boolean allowed = c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                    == PackageManager.PERMISSION_GRANTED;
            if (Build.VERSION.SDK_INT >= 26) {
                allowed = allowed || c.checkSelfPermission(Manifest.permission.READ_PHONE_NUMBERS)
                        == PackageManager.PERMISSION_GRANTED;
            }
            if (!allowed) {
                return null;
            }
            SubscriptionManager sm = c.getSystemService(SubscriptionManager.class);
            if (sm != null) {
                if (Build.VERSION.SDK_INT >= 33) {
                    n = sm.getPhoneNumber(subId);
                } else {
                    SubscriptionInfo info = sm.getActiveSubscriptionInfo(subId);
                    if (info != null) {
                        n = info.getNumber();
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Not allowed on this phone.
        }
        if (n == null || n.trim().isEmpty()) {
            return null;
        }
        n = n.trim();
        return n.length() > 30 ? n.substring(0, 30) : n;
    }

    @SuppressWarnings("deprecation")
    static String connectionName(Context c) {
        try {
            ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
            if (cm == null) {
                return "unknown";
            }
            Network net = cm.getActiveNetwork();
            NetworkCapabilities caps = net == null ? null : cm.getNetworkCapabilities(net);
            if (caps == null) {
                return "offline";
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                String ssid = null;
                WifiManager wm = c.getApplicationContext().getSystemService(WifiManager.class);
                if (wm != null) {
                    WifiInfo wi = wm.getConnectionInfo();
                    if (wi != null) {
                        ssid = wi.getSSID();
                    }
                }
                if (ssid == null || ssid.contains("unknown ssid")) {
                    return "Wi-Fi";
                }
                return "Wi-Fi, network name " + ssid;
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                return "mobile data";
            }
            return "other";
        } catch (RuntimeException e) {
            return "unknown";
        }
    }

    private static String publicIp() {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL("https://api.ipify.org").openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            con.setRequestProperty("User-Agent", "PhoneGuard-Android");
            if (con.getResponseCode() != 200) {
                return "unknown";
            }
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(con.getInputStream(), StandardCharsets.US_ASCII))) {
                String ip = r.readLine();
                return ip == null || ip.length() > 45 ? "unknown" : ip.trim();
            }
        } catch (Exception e) {
            return "unknown";
        } finally {
            if (con != null) {
                con.disconnect();
            }
        }
    }

    private static String battery(Context c) {
        try {
            BatteryManager bm = c.getSystemService(BatteryManager.class);
            if (bm == null) {
                return "unknown";
            }
            int pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            return pct > 0 ? pct + "%" : "unknown";
        } catch (RuntimeException e) {
            return "unknown";
        }
    }
}
