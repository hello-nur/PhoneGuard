package com.phoneguard.app;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Forgot PIN: a 6-digit code is sent only to the trusted contacts (SMS) and the alert email,
 * never shown on this phone. The owner gets the code from family and sets a new PIN.
 */
public class ResetActivity extends Activity {
    private static final long CODE_VALID_MS = 15L * 60L * 1000L;
    private static final long MIN_GAP_MS = 10L * 60L * 1000L;
    private static final int MAX_PER_DAY = 5;

    private EditText code;
    private EditText pin;
    private EditText pin2;
    private LinearLayout entry;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout page = Ui.screen(this, getString(R.string.reset_title), true);

        boolean canSms = SmsHelper.hasPermissions(this) && !Prefs.contacts(this).isEmpty();
        boolean canMail = Prefs.mailConfigured(this);

        // Step 1: send the code
        LinearLayout send = Ui.card(this);
        send.addView(Ui.text(this, getString(R.string.reset_step1), 17, Ui.TEXT, true));
        send.addView(Ui.body(this, getString(R.string.reset_explain)));
        String where = destinations(canSms, canMail);
        if (!where.isEmpty()) {
            send.addView(Ui.row(this, R.drawable.ic_send, Ui.BRAND, Ui.OK_BG,
                    getString(R.string.reset_goes_to), where, null, null));
            send.addView(Ui.primaryButton(this, getString(R.string.reset_send), v -> sendCode()));
        }
        page.addView(send);
        if (where.isEmpty()) {
            page.addView(Ui.notice(this, R.drawable.ic_warning, Ui.WARN, Ui.WARN_BG,
                    getString(R.string.reset_no_way_title), getString(R.string.reset_no_way)));
        }

        // Step 2: enter the code and a new PIN
        entry = Ui.card(this);
        entry.addView(Ui.text(this, getString(R.string.reset_step2), 17, Ui.TEXT, true));
        int digits = InputType.TYPE_CLASS_NUMBER;
        int secret = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        code = Ui.input(entry, getString(R.string.reset_code_label), "123456", digits);
        pin = Ui.input(entry, getString(R.string.reset_new_pin), "••••", secret);
        pin2 = Ui.input(entry, getString(R.string.hint_pin_again), "••••", secret);
        entry.addView(Ui.primaryButton(this, getString(R.string.reset_confirm), v -> confirm()));
        page.addView(entry);
        entry.setAlpha(Prefs.hasActiveResetCode(this, System.currentTimeMillis()) ? 1f : 0.55f);

        // Last resort
        page.addView(Ui.notice(this, R.drawable.ic_info, Ui.INFO, Ui.INFO_BG,
                getString(R.string.reset_last_title), getString(R.string.reset_last)));
    }

    private String destinations(boolean canSms, boolean canMail) {
        List<String> parts = new ArrayList<>();
        if (canSms) {
            for (String n : Prefs.contacts(this)) {
                parts.add(maskPhone(n));
            }
        }
        if (canMail) {
            for (String m : Prefs.mailTo(this)) {
                parts.add(maskEmail(m));
            }
        }
        return TextUtils.join(", ", parts);
    }

    private void sendCode() {
        long now = System.currentTimeMillis();
        List<Long> sent = Prefs.resetSentTimes(this, now);
        if (sent.size() >= MAX_PER_DAY) {
            Ui.toast(this, getString(R.string.reset_too_many));
            return;
        }
        for (long t : sent) {
            if (now - t < MIN_GAP_MS) {
                int min = (int) ((MIN_GAP_MS - (now - t) + 59_999L) / 60_000L);
                Ui.toast(this, getString(R.string.reset_wait, min));
                return;
            }
        }
        String c = String.format(Locale.US, "%06d", new SecureRandom().nextInt(1_000_000));
        Prefs.saveResetCode(this, c, now, now + CODE_VALID_MS);
        Bundle task = Guard.task(Guard.T_RESET_CODE, -1, null);
        task.putString(Guard.EXTRA_CODE, c);
        Guard.dispatch(this, task, null);
        EventLog.add(this, "PIN reset requested.");
        entry.setAlpha(1f);
        code.requestFocus();
        Ui.toast(this, getString(R.string.reset_sent));
    }

    private void confirm() {
        String p1 = pin.getText().toString().trim();
        String p2 = pin2.getText().toString().trim();
        if (!p1.matches("\\d{4,8}")) {
            Ui.toast(this, getString(R.string.toast_bad_pin));
            return;
        }
        if (!p1.equals(p2)) {
            Ui.toast(this, getString(R.string.toast_pin_mismatch));
            return;
        }
        int r = Prefs.checkResetCode(this, code.getText().toString(), System.currentTimeMillis());
        if (r == 1) {
            Prefs.setPin(this, p1);
            AppLock.unlock();
            EventLog.add(this, "PIN was changed with a reset code.");
            Ui.toast(this, getString(R.string.reset_done));
            setResult(RESULT_OK);
            finish();
        } else if (r == 0) {
            code.setText("");
            Ui.toast(this, getString(R.string.reset_wrong_code));
        } else {
            code.setText("");
            entry.setAlpha(0.55f);
            Ui.toast(this, getString(R.string.reset_no_code));
        }
    }

    static String maskPhone(String n) {
        if (n.length() <= 6) {
            return n;
        }
        StringBuilder sb = new StringBuilder(n.substring(0, 3));
        for (int i = 3; i < n.length() - 3; i++) {
            sb.append('•');
        }
        return sb.append(n.substring(n.length() - 3)).toString();
    }

    static String maskEmail(String e) {
        int at = e.indexOf('@');
        if (at <= 1) {
            return e;
        }
        return e.charAt(0) + "•••" + e.substring(at);
    }
}
