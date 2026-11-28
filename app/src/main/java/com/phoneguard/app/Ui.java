package com.phoneguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Small helpers to build simple screens in code. */
final class Ui {
    static final int GREEN_BG = 0xFFE8F5E9;
    static final int ORANGE_BG = 0xFFFFF3E0;
    static final int RED_BG = 0xFFFFEBEE;
    static final int BLUE_BG = 0xFFE3F2FD;

    interface PinCallback {
        void onResult(boolean correct);
    }

    private Ui() {
    }

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Makes a scrolling page, sets it as the screen and returns the column to add views to. */
    static LinearLayout page(Activity a) {
        ScrollView scroll = new ScrollView(a);
        scroll.setFitsSystemWindows(true);
        scroll.setFillViewport(true);
        LinearLayout column = new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 16);
        column.setPadding(p, p, p, p);
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        a.setContentView(scroll);
        return column;
    }

    static TextView heading(Context c, CharSequence text) {
        TextView v = new TextView(c);
        v.setText(text);
        v.setTextSize(19);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setTextColor(0xFF1B1B1B);
        v.setPadding(0, dp(c, 14), 0, dp(c, 6));
        return v;
    }

    static TextView body(Context c, CharSequence text) {
        TextView v = new TextView(c);
        v.setText(text);
        v.setTextSize(15);
        v.setTextColor(0xFF333333);
        v.setLineSpacing(0f, 1.15f);
        v.setPadding(0, dp(c, 2), 0, dp(c, 2));
        v.setTextIsSelectable(true);
        return v;
    }

    static Button button(Context c, CharSequence text, View.OnClickListener listener) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 4);
        b.setLayoutParams(lp);
        return b;
    }

    static EditText field(Context c, CharSequence hint, int inputType) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setInputType(inputType);
        boolean multi = (inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        e.setSingleLine(!multi);
        if (multi) {
            e.setMinLines(3);
        }
        return e;
    }

    static TextView label(Context c, CharSequence text) {
        TextView v = new TextView(c);
        v.setText(text);
        v.setTextSize(14);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setTextColor(0xFF0B6E4F);
        v.setPadding(0, dp(c, 10), 0, 0);
        return v;
    }

    static LinearLayout card(Context c, int color) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 12);
        box.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(c, 10));
        box.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 8);
        box.setLayoutParams(lp);
        return box;
    }

    static void toast(Context c, CharSequence text) {
        Toast.makeText(c, text, Toast.LENGTH_LONG).show();
    }

    static void open(Activity a, Intent intent) {
        try {
            a.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            toast(a, a.getString(R.string.cannot_open));
        }
    }

    /** Wraps a view with side padding, for use inside dialogs. */
    static View padded(Context c, View v) {
        FrameLayout f = new FrameLayout(c);
        int p = dp(c, 20);
        f.setPadding(p, dp(c, 8), p, 0);
        f.addView(v);
        return f;
    }

    static void askPin(Activity a, CharSequence title, PinCallback cb) {
        EditText pin = field(a, a.getString(R.string.hint_pin),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(padded(a, pin))
                .setPositiveButton(R.string.ok, (d, w) -> cb.onResult(Prefs.checkPin(a, pin.getText().toString())))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
