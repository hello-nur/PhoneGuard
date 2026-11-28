package com.phoneguard.app;

import android.app.Activity;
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

        Prefs.saveSetup(this, owner.getText().toString().trim(), list, newPin, i1, i2);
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
