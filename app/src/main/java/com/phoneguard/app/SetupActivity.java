package com.phoneguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

public class SetupActivity extends Activity {
    private EditText currentPin;
    private EditText owner;
    private final EditText[] contacts = new EditText[3];
    private EditText pin;
    private EditText pin2;
    private EditText imei1;
    private EditText imei2;
    private EditText mailUser;
    private EditText mailPass;
    private EditText mailTo;
    private boolean wasSetUp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        wasSetUp = Prefs.isSetupDone(this);
        LinearLayout page = Ui.page(this);
        page.addView(Ui.body(this, getString(R.string.setup_intro)));

        int text = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS;
        int phone = InputType.TYPE_CLASS_PHONE;
        int number = InputType.TYPE_CLASS_NUMBER;
        int secret = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD;

        if (wasSetUp) {
            page.addView(Ui.label(this, getString(R.string.label_current_pin)));
            currentPin = Ui.field(this, getString(R.string.hint_pin), secret);
            page.addView(currentPin);
        }

        page.addView(Ui.label(this, getString(R.string.label_owner)));
        owner = Ui.field(this, getString(R.string.hint_owner), text);
        owner.setText(Prefs.owner(this));
        page.addView(owner);

        page.addView(Ui.label(this, getString(R.string.label_contacts)));
        page.addView(Ui.body(this, getString(R.string.help_contacts)));
        List<String> saved = Prefs.contacts(this);
        for (int i = 0; i < contacts.length; i++) {
            contacts[i] = Ui.field(this, getString(R.string.hint_contact, i + 1), phone);
            if (i < saved.size()) {
                contacts[i].setText(saved.get(i));
            }
            page.addView(contacts[i]);
        }

        page.addView(Ui.label(this, getString(wasSetUp ? R.string.label_new_pin_optional : R.string.label_pin)));
        page.addView(Ui.body(this, getString(R.string.help_pin)));
        pin = Ui.field(this, getString(R.string.hint_pin), secret);
        page.addView(pin);
        pin2 = Ui.field(this, getString(R.string.hint_pin_again), secret);
        page.addView(pin2);

        page.addView(Ui.label(this, getString(R.string.label_imei)));
        page.addView(Ui.body(this, getString(R.string.help_imei)));
        imei1 = Ui.field(this, getString(R.string.hint_imei1), number);
        imei1.setText(Prefs.imei1(this));
        page.addView(imei1);
        imei2 = Ui.field(this, getString(R.string.hint_imei2), number);
        imei2.setText(Prefs.imei2(this));
        page.addView(imei2);

        page.addView(Ui.label(this, getString(R.string.label_email)));
        page.addView(Ui.body(this, getString(R.string.help_email)));
        page.addView(Ui.button(this, getString(R.string.btn_app_passwords), v -> Ui.open(this,
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/apppasswords")))));
        int emailType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
        mailUser = Ui.field(this, getString(R.string.hint_mail_user), emailType);
        mailUser.setText(Prefs.mailUser(this));
        page.addView(mailUser);
        mailPass = Ui.field(this, getString(R.string.hint_mail_pass),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        mailPass.setText(Prefs.mailPass(this));
        page.addView(mailPass);
        mailTo = Ui.field(this, getString(R.string.hint_mail_to), emailType);
        mailTo.setText(Prefs.mailToRaw(this));
        page.addView(mailTo);
        page.addView(Ui.button(this, getString(R.string.btn_test_email), v -> testEmail()));

        page.addView(Ui.button(this, getString(R.string.btn_save), v -> save()));
    }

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

        String[] mail = readMail(true);
        if (mail == null) {
            return;
        }

        Prefs.saveSetup(this, owner.getText().toString().trim(), list, newPin, i1, i2);
        Prefs.saveMail(this, mail[0], mail[1], mail[2]);
        EventLog.add(this, wasSetUp ? "Setup changed." : "Setup finished.");
        // SIMs are saved as the owner's own only the first time (or if none were saved yet),
        // so a thief who opens this screen cannot mark his SIM as trusted.
        if (!wasSetUp || Prefs.knownSims(this).isEmpty()) {
            if (Watch.hasPhonePermission(this)) {
                Watch.trustCurrentSims(this);
            }
        }
        Ui.toast(this, getString(R.string.toast_saved));
        finish();
    }

    /**
     * Reads the email fields. Returns {user, appPassword, to} (all empty = email off), or null after
     * showing what is wrong. With allowEmpty false, empty fields count as wrong.
     */
    private String[] readMail(boolean allowEmpty) {
        String user = mailUser.getText().toString().trim();
        String pass = mailPass.getText().toString().replace(" ", "").trim();
        String to = mailTo.getText().toString().trim();
        if (user.isEmpty() && pass.isEmpty() && to.isEmpty()) {
            if (allowEmpty) {
                return new String[]{"", "", ""};
            }
            Ui.toast(this, getString(R.string.toast_bad_mail_user));
            return null;
        }
        if (!Mailer.looksLikeEmail(user)) {
            Ui.toast(this, getString(R.string.toast_bad_mail_user));
            return null;
        }
        if (!pass.matches("[A-Za-z]{16}")) {
            Ui.toast(this, getString(R.string.toast_bad_mail_pass));
            return null;
        }
        for (String a : Mailer.splitAddresses(to)) {
            if (!Mailer.looksLikeEmail(a)) {
                Ui.toast(this, getString(R.string.toast_bad_mail_to, a));
                return null;
            }
        }
        return new String[]{user, pass, to};
    }

    private void testEmail() {
        String[] mail = readMail(false);
        if (mail == null) {
            return;
        }
        java.util.List<String> to = Mailer.splitAddresses(mail[2]);
        if (to.isEmpty()) {
            to.add(mail[0]);
        }
        Ui.toast(this, getString(R.string.toast_sending_email));
        final java.util.List<String> recipients = to;
        new Thread(() -> {
            String err = Mailer.send(mail[0], mail[1], recipients, "PhoneGuard test email",
                    "Email alerts work. If this phone is stolen, alerts with the new SIM, location"
                            + " and IP address will come to this inbox.\n"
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
