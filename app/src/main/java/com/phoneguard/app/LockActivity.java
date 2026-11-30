package com.phoneguard.app;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen PIN pad that protects PhoneGuard. Three wrong PINs send an alert to the contacts. */
public class LockActivity extends Activity {
    private static final int MAX_LEN = 8;
    private static final long WAIT_MS = 30_000L;
    private static final int REQ_RESET = 40;

    private final StringBuilder entered = new StringBuilder();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout dots;
    private TextView message;
    private boolean waiting = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // No screenshots or screen recording of the PIN screen.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(this, 24);
        root.setPadding(pad, Ui.dp(this, 36), pad, pad);

        FrameLayout badge = Ui.iconCircle(this, R.drawable.ic_shield, 0xFFFFFFFF, 0x33FFFFFF, 76);
        root.addView(badge);

        TextView title = Ui.text(this, getString(R.string.lock_title), 24, 0xFFFFFFFF, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 6));
        root.addView(title, Ui.matchWrap());

        message = Ui.text(this, getString(R.string.lock_enter_pin), 15, 0xDDFFFFFF, false);
        message.setGravity(Gravity.CENTER);
        root.addView(message, Ui.matchWrap());

        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, Ui.dp(this, 26), 0, Ui.dp(this, 30));
        root.addView(dots, Ui.matchWrap());
        drawDots();

        root.addView(keypad());

        TextView forgot = Ui.text(this, getString(R.string.lock_forgot), 15, 0xFFFFFFFF, true);
        forgot.setGravity(Gravity.CENTER);
        int fp = Ui.dp(this, 12);
        forgot.setPadding(fp, fp, fp, fp);
        forgot.setBackground(Ui.ripple(Ui.rounded(this, 0x00000000, 20), 0x33FFFFFF));
        forgot.setOnClickListener(v -> startActivityForResult(
                new android.content.Intent(this, ResetActivity.class), REQ_RESET));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(this, 8);
        root.addView(forgot, flp);

        // Scrolls on small screens so the keypad and "Forgot PIN?" are always reachable.
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.BRAND_DARK, Ui.BRAND, Ui.BRAND_LIGHT}));
        scroll.addView(root, new android.widget.ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        refreshWait();
    }

    private View keypad() {
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"OK", "0", "DEL"}};
        for (String[] r : keys) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER);
            for (String k : r) {
                row.addView(key(k));
            }
            pad.addView(row);
        }
        return pad;
    }

    private View key(String k) {
        int size = Ui.dp(this, 72);
        FrameLayout f = new FrameLayout(this);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0x26FFFFFF);
        f.setBackground(Ui.ripple(circle, 0x55FFFFFF));
        f.setClickable(true);
        if ("DEL".equals(k)) {
            ImageView iv = Ui.icon(this, R.drawable.ic_backspace, 0xFFFFFFFF, 26);
            f.addView(iv, new FrameLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26), Gravity.CENTER));
            f.setContentDescription(getString(R.string.delete));
            f.setOnClickListener(v -> {
                if (entered.length() > 0) {
                    entered.deleteCharAt(entered.length() - 1);
                    drawDots();
                }
            });
        } else if ("OK".equals(k)) {
            ImageView iv = Ui.icon(this, R.drawable.ic_done, 0xFFFFFFFF, 28);
            f.addView(iv, new FrameLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28), Gravity.CENTER));
            f.setContentDescription(getString(R.string.ok));
            f.setOnClickListener(v -> check());
        } else {
            TextView t = Ui.text(this, k, 28, 0xFFFFFFFF, false);
            t.setGravity(Gravity.CENTER);
            f.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            f.setOnClickListener(v -> type(k));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        int m = Ui.dp(this, 9);
        lp.setMargins(m, m, m, m);
        f.setLayoutParams(lp);
        return f;
    }

    private void type(String digit) {
        if (waitLeftMs() > 0 || entered.length() >= MAX_LEN) {
            return;
        }
        entered.append(digit);
        drawDots();
        int len = Prefs.pinLength(this);
        if (len > 0 && entered.length() == len) {
            check();
        }
    }

    private void check() {
        if (waitLeftMs() > 0 || entered.length() < 4) {
            return;
        }
        if (Prefs.checkPin(this, entered.toString())) {
            Prefs.resetAppPinFails(this);
            AppLock.unlock();
            finish();
            overridePendingTransition(0, 0);
            return;
        }
        int fails = Prefs.addAppPinFail(this);
        entered.setLength(0);
        drawDots();
        EventLog.add(this, "Wrong PhoneGuard PIN (" + fails + " in a row).");
        if (fails % 3 == 0) {
            if (Watch.allowWrongPinAlert(this)) {
                Bundle task = Guard.task(Guard.T_WRONG_PIN, -1, null);
                task.putInt(Guard.EXTRA_COUNT, fails);
                task.putBoolean(Guard.EXTRA_APP_PIN, true);
                Guard.dispatch(this, task, null);
            }
        }
        if (fails >= 5) {
            Prefs.setAppPinWaitUntil(this, SystemClock.elapsedRealtime() + WAIT_MS);
        }
        message.setText(getString(R.string.lock_wrong_pin));
        message.setTextColor(0xFFFFD6D6);
        refreshWait();
    }

    private long waitLeftMs() {
        long until = Prefs.appPinWaitUntil(this);
        long left = until - SystemClock.elapsedRealtime();
        // A restart resets elapsedRealtime; never wait longer than the wait time.
        return left > WAIT_MS ? 0 : Math.max(0, left);
    }

    private void refreshWait() {
        handler.removeCallbacksAndMessages(null);
        long left = waitLeftMs();
        if (left > 0) {
            waiting = true;
            message.setText(getString(R.string.lock_wait, (int) ((left + 999) / 1000)));
            message.setTextColor(0xFFFFD6D6);
            handler.postDelayed(this::refreshWait, 1000);
        } else if (waiting) {
            waiting = false;
            message.setText(getString(R.string.lock_enter_pin));
            message.setTextColor(0xDDFFFFFF);
        }
    }

    private void drawDots() {
        dots.removeAllViews();
        int known = Prefs.pinLength(this);
        int count = Math.max(known > 0 ? known : 4, entered.length());
        for (int i = 0; i < count; i++) {
            View d = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (i < entered.length()) {
                g.setColor(0xFFFFFFFF);
            } else {
                g.setColor(0x00000000);
                g.setStroke(Ui.dp(this, 2), 0xAAFFFFFF);
            }
            d.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14));
            int m = Ui.dp(this, 8);
            lp.setMargins(m, 0, m, 0);
            dots.addView(d, lp);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_RESET && resultCode == RESULT_OK) {
            finish();
            overridePendingTransition(0, 0);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Leaving the PIN screen leaves PhoneGuard; it never opens the app behind it.
        moveTaskToBack(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        LostLock.pinScreenVisible = true;
    }

    @Override
    protected void onPause() {
        LostLock.pinScreenVisible = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
