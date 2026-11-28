package com.phoneguard.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

/**
 * Makes a clear, ready-to-share report for the police from the GD details and the alert SMS
 * that the trusted contacts received. Works on any phone that has the app.
 */
public class ReportActivity extends Activity {
    private EditText name;
    private EditText model;
    private EditText imei1;
    private EditText imei2;
    private EditText when;
    private EditText where;
    private EditText gd;
    private EditText station;
    private EditText alerts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Ui.page(this);
        page.addView(Ui.body(this, getString(R.string.report_intro)));
        page.addView(Ui.button(this, getString(R.string.btn_online_gd), v ->
                Ui.open(this, new Intent(Intent.ACTION_VIEW, Uri.parse("https://gd.police.gov.bd")))));

        int text = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        int number = InputType.TYPE_CLASS_NUMBER;

        name = add(page, R.string.r_owner, text);
        name.setText(Prefs.owner(this));
        model = add(page, R.string.r_model, text);
        model.setText(Build.MANUFACTURER + " " + Build.MODEL);
        imei1 = add(page, R.string.hint_imei1, number);
        imei1.setText(Prefs.imei1(this));
        imei2 = add(page, R.string.hint_imei2, number);
        imei2.setText(Prefs.imei2(this));
        when = add(page, R.string.r_when, text);
        where = add(page, R.string.r_where, text);
        gd = add(page, R.string.r_gd, text);
        station = add(page, R.string.r_station, text);
        alerts = add(page, R.string.r_alerts, text | InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        page.addView(Ui.button(this, getString(R.string.btn_share_report), v -> share()));
    }

    private EditText add(LinearLayout page, int labelRes, int type) {
        page.addView(Ui.label(this, getString(labelRes)));
        EditText e = Ui.field(this, getString(labelRes), type);
        page.addView(e);
        return e;
    }

    private static String v(EditText e) {
        String s = e.getText().toString().trim();
        return s.isEmpty() ? "-" : s;
    }

    private void share() {
        String report = "LOST / STOLEN MOBILE PHONE REPORT\n"
                + "হারানো / চুরি হওয়া মোবাইল ফোনের তথ্য\n\n"
                + "Owner / মালিক: " + v(name) + "\n"
                + "Phone / ফোন: " + v(model) + "\n"
                + "IMEI 1: " + v(imei1) + "\n"
                + "IMEI 2: " + v(imei2) + "\n"
                + "Lost on / হারানোর সময়: " + v(when) + "\n"
                + "Place / স্থান: " + v(where) + "\n"
                + "GD number / জিডি নম্বর: " + v(gd) + "\n"
                + "Police station / থানা: " + v(station) + "\n\n"
                + "Tracking information / ট্র্যাকিং তথ্য:\n" + v(alerts) + "\n\n"
                + "Note: the PhoneGuard alert SMS is sent automatically by the stolen phone"
                + " from the SIM card that is inside it now. The sender number of that SMS is"
                + " the number being used in the stolen phone.\n"
                + "নোট: চুরি হওয়া ফোনে নতুন সিম ঢোকালে ফোনটি নিজে থেকেই সেই সিম থেকে সতর্কবার্তা পাঠায়।"
                + " ওই এসএমএস যে নম্বর থেকে এসেছে, সেটিই এখন ফোনে ব্যবহার হচ্ছে।";
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Lost phone report - GD " + v(gd));
        send.putExtra(Intent.EXTRA_TEXT, report);
        Ui.open(this, Intent.createChooser(send, getString(R.string.btn_share_report)));
    }
}
