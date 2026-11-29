package com.phoneguard.app;

import android.accounts.AccountManager;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class SetupActivity extends Activity {
    private static final int REQ_ACCOUNT = 30;

    private EditText currentPin;
    private EditText owner;
    private final EditText[] contacts = new EditText[3];
    private EditText pin;
    private EditText pin2;
    private EditText imei1;
    private EditText imei2;
    private EditText mailTo;
    private boolean wasSetUp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        wasSetUp = Prefs.isSetupDone(this);
        LinearLayout page = Ui.screen(this, getString(R.string.setup_title), true);

        int text = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS;
        int phone = InputType.TYPE_CLASS_PHONE;
        int number = InputType.TYPE_CLASS_NUMBER;
        int secret = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        int email = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;

        if (wasSetUp) {
            LinearLayout sec = Ui.card(this);
            sec.addView(Ui.text(this, getString(R.string.card_security), 17, Ui.TEXT, true));
            currentPin = Ui.input(sec, getString(R.string.label_current_pin), getString(R.string.hint_pin), secret);
            page.addView(sec);
        }

        // You
        LinearLayout you = Ui.card(this);
        you.addView(Ui.text(this, getString(R.string.card_you), 17, Ui.TEXT, true));
        owner = Ui.input(you, getString(R.string.label_owner), getString(R.string.hint_owner), text);
        owner.setText(Prefs.owner(this));
        page.addView(you);

        // Trusted contacts
        LinearLayout people = Ui.card(this);
        people.addView(Ui.text(this, getString(R.string.label_contacts), 17, Ui.TEXT, true));
        TextView help = Ui.body(this, getString(R.string.help_contacts));
        people.addView(help);
        List<String> saved = Prefs.contacts(this);
        for (int i = 0; i < contacts.length; i++) {
            contacts[i] = Ui.input(people, getString(R.string.hint_contact, i + 1), "01XXXXXXXXX", phone);
            if (i < saved.size()) {
                contacts[i].setText(saved.get(i));
            }
        }
        page.addView(people);

        // Email
        LinearLayout mail = Ui.card(this);
        mail.addView(Ui.text(this, getString(R.string.label_email), 17, Ui.TEXT, true));
        mail.addView(Ui.body(this, getString(R.string.help_email)));
        mail.addView(Ui.secondaryButton(this, getString(R.string.btn_pick_gmail), v -> pickAccount()));
        mailTo = Ui.input(mail, getString(R.string.label_mail_to), getString(R.string.hint_mail_to), email);
        mailTo.setText(Prefs.mailToRaw(this));
        mail.addView(Ui.secondaryButton(this, getString(R.string.btn_test_email), v -> testEmail()));
        page.addView(mail);

        // PIN
        LinearLayout pinCard = Ui.card(this);
        pinCard.addView(Ui.text(this, getString(wasSetUp ? R.string.label_new_pin_optional : R.string.label_pin),
                17, Ui.TEXT, true));
        pinCard.addView(Ui.body(this, getString(R.string.help_pin)));
        pin = Ui.input(pinCard, getString(R.string.hint_pin), "••••", secret);
        pin2 = Ui.input(pinCard, getString(R.string.hint_pin_again), "••••", secret);
        page.addView(pinCard);

        // IMEI
        LinearLayout imei = Ui.card(this);
        imei.addView(Ui.text(this, getString(R.string.label_imei), 17, Ui.TEXT, true));
        imei.addView(Ui.body(this, getString(R.string.help_imei)));
        imei1 = Ui.input(imei, getString(R.string.hint_imei1), "35XXXXXXXXXXXXX", number);
        imei1.setText(Prefs.imei1(this));
        imei2 = Ui.input(imei, getString(R.string.hint_imei2), "35XXXXXXXXXXXXX", number);
        imei2.setText(Prefs.imei2(this));
        page.addView(imei);

        page.addView(Ui.primaryButton(this, getString(R.string.btn_save), v -> save()));
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppLock.guard(this);
    }

    // ---------------- Email ----------------

    /** Shows the Google accounts on this phone; the chosen address is added to the list. */
    @SuppressWarnings("deprecation")
    private void pickAccount() {
        Intent i;
        String[] google = new String[]{"com.google"};
        if (Build.VERSION.SDK_INT >= 26) {
            i = AccountManager.newChooseAccountIntent(null, null, google, null, null, null, null);
        } else {
            i = AccountManager.newChooseAccountIntent(null, null, google, false, null, null, null, null);
        }
        try {
            startActivityForResult(i, REQ_ACCOUNT);
        } catch (RuntimeException e) {
            Ui.toast(this, getString(R.string.cannot_open));
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_ACCOUNT || resultCode != RESULT_OK || data == null) {
            return;
        }
        String name = data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
        if (name == null || !Mailer.looksLikeEmail(name)) {
            return;
        }
        List<String> list = Mailer.splitAddresses(mailTo.getText().toString());
        if (!list.contains(name)) {
            list.add(name);
        }
        mailTo.setText(android.text.TextUtils.join(", ", list));
    }

    /** Returns the cleaned address list, or null after showing what is wrong. */
    private String readMailTo() {
        List<String> list = Mailer.splitAddresses(mailTo.getText().toString());
        for (String a : list) {
            if (!Mailer.looksLikeEmail(a)) {
                Ui.toast(this, getString(R.string.toast_bad_mail_to, a));
                return null;
            }
        }
        if (list.size() > 3) {
            Ui.toast(this, getString(R.string.toast_max_emails));
            return null;
        }
        return android.text.TextUtils.join(", ", list);
    }

    private void testEmail() {
        String to = readMailTo();
        if (to == null) {
            return;
        }
        if (to.isEmpty()) {
            Ui.toast(this, getString(R.string.toast_need_email));
            return;
        }
        Ui.toast(this, getString(R.string.toast_sending_email));
        final List<String> recipients = Mailer.splitAddresses(to);
        final String name = owner.getText().toString().trim();
        new Thread(() -> {
            String err = Mailer.send(this, recipients, "PhoneGuard test email",
                    "Email alerts work" + (name.isEmpty() ? "" : " for " + name + "'s phone") + ".\n"
                            + "If the phone is stolen, alerts with the new SIM, location and IP address"
                            + " will come to this inbox.\n\n"
                            + "ইমেইল সতর্কবার্তা কাজ করছে। ফোন চুরি হলে নতুন সিম, লোকেশন ও আইপি"
                            + " ঠিকানাসহ সতর্কবার্তা এই ইনবক্সে আসবে।\n");
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                new AlertDialog.Builder(this)
                        .setMessage(err == null ? getString(R.string.dialog_email_ok)
                                : getString(R.string.dialog_email_failed, err))
                        .setPositiveButton(R.string.ok, null)
                        .show();
            });
        }, "test-email").start();
    }

    // ---------------- Save ----------------

    private void save() {
        if (wasSetUp && !Prefs.checkPin(this, currentPin.getText().toString())) {
            Ui.toast(this, getString(R.string.toast_wrong_pin));
            return;
        }

        List<String> list = new ArrayList<>();
        for (EditText e : contacts) {
            String raw = e.getText().toString().trim();
            if (raw.isEmpty()) {
                continue;
            }
            String n = cleanNumber(raw);
            if (n == null) {
                Ui.toast(this, getString(R.string.toast_bad_number, raw));
                return;
            }
            if (!list.contains(n)) {
                list.add(n);
            }
        }
        if (list.isEmpty()) {
            Ui.toast(this, getString(R.string.toast_need_contact));
            return;
        }

        String p1 = pin.getText().toString().trim();
        String p2 = pin2.getText().toString().trim();
        String newPin = null;
        if (!p1.isEmpty() || !wasSetUp) {
            if (!p1.matches("\\d{4,8}")) {
                Ui.toast(this, getString(R.string.toast_bad_pin));
                return;
            }
            if (!p1.equals(p2)) {
                Ui.toast(this, getString(R.string.toast_pin_mismatch));
                return;
            }
            newPin = p1;
        }

        String i1 = imei1.getText().toString().trim();
        String i2 = imei2.getText().toString().trim();
        if ((!i1.isEmpty() && !i1.matches("\\d{15}")) || (!i2.isEmpty() && !i2.matches("\\d{15}"))) {
            Ui.toast(this, getString(R.string.toast_bad_imei));
            return;
        }

        String to = readMailTo();
        if (to == null) {
            return;
        }

        Prefs.saveSetup(this, owner.getText().toString().trim(), list, newPin, i1, i2);
        Prefs.saveMailTo(this, to);
        AppLock.unlock();
        EventLog.add(this, wasSetUp ? "Setup changed." : "Setup finished.");
        // SIMs are saved as the owner's own only the first time (or if none were saved yet),
        // so a stranger cannot mark his SIM as trusted from this screen.
        if (!wasSetUp || Prefs.knownSims(this).isEmpty()) {
            if (Watch.hasPhonePermission(this)) {
                Watch.trustCurrentSims(this);
            }
        }
        if (newPin != null) {
            // Make sure the owner knows what this PIN is for.
            new AlertDialog.Builder(this)
                    .setTitle(R.string.pin_saved_title)
                    .setMessage(R.string.pin_saved_text)
                    .setCancelable(false)
                    .setPositiveButton(R.string.ok, (d, w) -> finish())
                    .show();
        } else {
            Ui.toast(this, getString(R.string.toast_saved));
            finish();
        }
    }

    /** Keeps digits and a leading +. Returns null if it does not look like a phone number. */
    static String cleanNumber(String raw) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch >= '0' && ch <= '9') {
                sb.append(ch);
            } else if (ch == '+' && sb.length() == 0) {
                sb.append(ch);
            } else if (ch != ' ' && ch != '-' && ch != '(' && ch != ')') {
                return null;
            }
        }
        String digits = sb.toString().replace("+", "");
        if (digits.length() < 6 || digits.length() > 15) {
            return null;
        }
        return sb.toString();
    }
}
