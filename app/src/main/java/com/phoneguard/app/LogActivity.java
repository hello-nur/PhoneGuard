package com.phoneguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

public class LogActivity extends Activity {
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Ui.screen(this, getString(R.string.log_title), true);
        page.addView(Ui.body(this, getString(R.string.log_intro)));
        list = Ui.card(this);
        page.addView(list);
        page.addView(Ui.secondaryButton(this, getString(R.string.btn_clear_log), v ->
                new AlertDialog.Builder(this)
                        .setMessage(R.string.dialog_clear_log)
                        .setPositiveButton(R.string.ok, (d, w) -> {
                            EventLog.clear(this);
                            show();
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show()));
        show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppLock.guard(this);
    }

    private void show() {
        list.removeAllViews();
        String log = EventLog.read(this);
        if (log.isEmpty()) {
            list.addView(Ui.body(this, getString(R.string.log_empty)));
            return;
        }
        boolean first = true;
        for (String entry : log.split("\n\n")) {
            String e = entry.trim();
            if (e.isEmpty()) {
                continue;
            }
            if (!first) {
                android.view.View d = Ui.divider(this);
                ((LinearLayout.LayoutParams) d.getLayoutParams()).leftMargin = 0;
                list.addView(d);
            }
            first = false;
            // "29 Nov 2026 12:13:52  message"
            int split = e.indexOf("  ");
            String when = split > 0 ? e.substring(0, split) : "";
            String what = split > 0 ? e.substring(split).trim() : e;
            TextView w = Ui.text(this, what, 14, Ui.TEXT, false);
            w.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));
            list.addView(w);
            if (!when.isEmpty()) {
                TextView t = Ui.text(this, when, 12, Ui.SUBTEXT, false);
                t.setTypeface(Typeface.MONOSPACE);
                t.setPadding(0, 0, 0, Ui.dp(this, 10));
                list.addView(t);
            }
        }
    }
}
