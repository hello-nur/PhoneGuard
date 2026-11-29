package com.phoneguard.app;

import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Sends alert emails through Gmail (smtp.gmail.com, port 465, SSL) with a Google App password.
 * Emails that cannot go out (no internet) are kept and sent when the phone is online again.
 */
final class Mailer {
    private static final String HOST = "smtp.gmail.com";
    private static final int PORT = 465;
    private static final int MAX_PENDING = 20;
    private static final Object LOCK = new Object();

    private Mailer() {
    }

    /** Saves the email, tries to send everything waiting now, and schedules a retry if needed. */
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
        // Schedule the retry first: if Android stops us in the middle, the email still goes out
        // when the phone is next online. With nothing left waiting, the retry ends at once.
        Scheduler.scheduleMailRetry(c);
        sendPending(c);
    }

    /** Sends all waiting emails. Returns true when nothing is left waiting. Blocks. */
    static boolean sendPending(Context c) {
        synchronized (LOCK) {
            if (!Prefs.mailConfigured(c)) {
                Prefs.setPendingMail(c, "[]");
                return true;
            }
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
            JSONArray left = new JSONArray();
            String lastError = null;
            for (int i = 0; i < pending.length(); i++) {
                JSONObject m = pending.optJSONObject(i);
                if (m == null) {
                    continue;
                }
                if (lastError != null) {
                    left.put(m); // Already failed once this round; keep the rest for later.
                    continue;
                }
                String err = send(Prefs.mailUser(c), Prefs.mailPass(c), Prefs.mailTo(c),
                        m.optString("s"), m.optString("b"));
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

    /** Sends one email. Returns null on success, or a short error text. Blocks; never on main thread. */
    static String send(String user, String appPassword, List<String> to, String subject, String body) {
        if (user == null || user.isEmpty() || appPassword == null || appPassword.isEmpty() || to.isEmpty()) {
            return "Email is not set up";
        }
        SSLSocket socket = null;
        try {
            socket = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
            socket.connect(new InetSocketAddress(HOST, PORT), 20000);
            socket.setSoTimeout(30000);
            socket.startHandshake();
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(HOST, socket.getSession())) {
                return "Secure connection check failed";
            }
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            OutputStream out = socket.getOutputStream();

            expect(in, 220);
            command(out, "EHLO phoneguard");
            expect(in, 250);
            byte[] auth = ("\0" + user + "\0" + appPassword).getBytes(StandardCharsets.UTF_8);
            command(out, "AUTH PLAIN " + Base64.encodeToString(auth, Base64.NO_WRAP));
            int authCode = read(in);
            if (authCode != 235) {
                return "Gmail refused the login (check the Gmail address and App password)";
            }
            command(out, "MAIL FROM:<" + user + ">");
            expect(in, 250);
            for (String r : to) {
                command(out, "RCPT TO:<" + r + ">");
                int code = read(in);
                if (code != 250 && code != 251) {
                    return "Gmail refused the address " + r;
                }
            }
            command(out, "DATA");
            expect(in, 354);
            out.write(message(user, to, subject, body).getBytes(StandardCharsets.US_ASCII));
            out.write(".\r\n".getBytes(StandardCharsets.US_ASCII));
            out.flush();
            expect(in, 250);
            command(out, "QUIT");
            return null;
        } catch (IOException e) {
            return "No connection to Gmail (" + e.getClass().getSimpleName() + ")";
        } catch (RuntimeException e) {
            return "Email error (" + e.getClass().getSimpleName() + ")";
        } finally {
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                    // Closed already.
                }
            }
        }
    }

    private static String message(String from, List<String> to, String subject, String body) {
        String date = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(new Date());
        String encodedSubject = "=?UTF-8?B?" + Base64.encodeToString(
                subject.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP) + "?=";
        // Base64 body: safe for Bangla text and never contains a line with a single dot.
        String encodedBody = Base64.encodeToString(body.getBytes(StandardCharsets.UTF_8), Base64.DEFAULT)
                .replace("\r", "").replace("\n", "\r\n");
        if (!encodedBody.endsWith("\r\n")) {
            encodedBody += "\r\n";
        }
        return "From: PhoneGuard <" + from + ">\r\n"
                + "To: " + android.text.TextUtils.join(", ", to) + "\r\n"
                + "Subject: " + encodedSubject + "\r\n"
                + "Date: " + date + "\r\n"
                + "MIME-Version: 1.0\r\n"
                + "Content-Type: text/plain; charset=UTF-8\r\n"
                + "Content-Transfer-Encoding: base64\r\n"
                + "\r\n"
                + encodedBody;
    }

    private static void command(OutputStream out, String line) throws IOException {
        out.write((line + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    /** Reads one (possibly multi-line) reply and returns its code. */
    private static int read(BufferedReader in) throws IOException {
        String line;
        do {
            line = in.readLine();
            if (line == null) {
                throw new IOException("Connection closed");
            }
        } while (line.length() > 3 && line.charAt(3) == '-');
        if (line.length() < 3) {
            throw new IOException("Bad reply");
        }
        try {
            return Integer.parseInt(line.substring(0, 3));
        } catch (NumberFormatException e) {
            throw new IOException("Bad reply");
        }
    }

    private static void expect(BufferedReader in, int code) throws IOException {
        int got = read(in);
        if (got != code) {
            throw new IOException("Server answered " + got);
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
        return s != null && s.matches("[^@\\s<>]+@[^@\\s<>]+\\.[^@\\s<>]+");
    }
}
