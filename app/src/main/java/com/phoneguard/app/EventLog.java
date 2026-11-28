package com.phoneguard.app;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** A small activity log kept on the phone (newest last in the file, shown newest first). */
final class EventLog {
    private static final String FILE = "events.log";
    private static final int MAX_LINES = 300;

    private EventLog() {
    }

    static synchronized void add(Context c, String message) {
        try {
            File f = file(c);
            List<String> lines = readLines(f);
            String stamp = new SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.US).format(new Date());
            lines.add(stamp + "  " + message.replace('\n', ' '));
            while (lines.size() > MAX_LINES) {
                lines.remove(0);
            }
            try (Writer w = new OutputStreamWriter(new FileOutputStream(f, false), StandardCharsets.UTF_8)) {
                for (String l : lines) {
                    w.write(l);
                    w.write('\n');
                }
            }
        } catch (Exception ignored) {
            // Logging must never break the protection itself.
        }
    }

    static synchronized String read(Context c) {
        try {
            List<String> lines = readLines(file(c));
            StringBuilder sb = new StringBuilder();
            for (int i = lines.size() - 1; i >= 0; i--) {
                sb.append(lines.get(i)).append("\n\n");
            }
            return sb.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    static synchronized void clear(Context c) {
        File f = file(c);
        if (f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    private static File file(Context c) {
        return new File(Prefs.deviceContext(c).getFilesDir(), FILE);
    }

    private static List<String> readLines(File f) throws Exception {
        List<String> out = new ArrayList<>();
        if (!f.exists()) {
            return out;
        }
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.isEmpty()) {
                    out.add(line);
                }
            }
        }
        return out;
    }
}
