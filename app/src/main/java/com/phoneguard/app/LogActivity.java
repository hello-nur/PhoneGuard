package com.phoneguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

public class LogActivity extends Activity {
    private TextView text;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Ui.page(this);
        page.addView(Ui.body(this, getString(R.string.log_intro)));
        page.addView(Ui.button(this, getString(R.string.btn_clear_log), v ->
                new AlertDialog.Builder(this)
                        .setMessage(R.string.dialog_clear_log)
                        .setPositiveButton(R.string.ok, (d, w) -> {
                            EventLog.clear(this);
                            show();
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show()));
        text = Ui.body(this, "");
        text.setTextSize(13);
        page.addView(text);
        show();
    }

    private void show() {
        String log = EventLog.read(this);
        text.setText(log.isEmpty() ? getString(R.string.log_empty) : log);
    }
}
