package com.phoneguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** The PhoneGuard design system: colors, cards, buttons, inputs and list rows, built in code. */
final class Ui {
    // Colors
    static final int BRAND = 0xFF0B6E4F;
    static final int BRAND_DARK = 0xFF06543B;
    static final int BRAND_LIGHT = 0xFF12A37F;
    static final int BG = 0xFFF2F5F4;
    static final int CARD = 0xFFFFFFFF;
    static final int TEXT = 0xFF10201A;
    static final int SUBTEXT = 0xFF5D6B66;
    static final int DIVIDER = 0xFFE3E9E6;
    static final int OK = 0xFF1E9E6A;
    static final int OK_BG = 0xFFE5F5EE;
    static final int WARN = 0xFFC98A0B;
    static final int WARN_BG = 0xFFFFF4DD;
    static final int DANGER = 0xFFD64545;
    static final int DANGER_BG = 0xFFFDECEC;
    static final int INFO = 0xFF2F6FDB;
    static final int INFO_BG = 0xFFE8F0FD;

    interface PinCallback {
        void onResult(boolean correct);
    }

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable rounded(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    // ---------------- Screens ----------------

    /**
     * A screen with a green top bar (title and optional back arrow) and a scrolling column.
     * Returns the column to add content to.
     */
    static LinearLayout screen(Activity a, CharSequence title, boolean back) {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);

        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(BRAND);
        bar.setPadding(dp(a, back ? 4 : 20), dp(a, 6), dp(a, 16), dp(a, 6));
        bar.setMinimumHeight(dp(a, 60));
        if (back) {
            ImageView arrow = icon(a, R.drawable.ic_arrow_back, 0xFFFFFFFF, 24);
            int p = dp(a, 12);
            arrow.setPadding(p, p, p, p);
            arrow.setBackground(ripple(rounded(a, 0x00000000, 24), 0x33FFFFFF));
            arrow.setOnClickListener(v -> a.finish());
            arrow.setContentDescription(a.getString(R.string.back));
            bar.addView(arrow, new LinearLayout.LayoutParams(dp(a, 48), dp(a, 48)));
        }
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(20);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(a, back ? 4 : 0), 0, 0, 0);
        bar.addView(t);
        root.addView(bar, matchWrap());

        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        LinearLayout column = new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 16);
        column.setPadding(p, p, p, dp(a, 32));
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        a.setContentView(root);
        return column;
    }

    // ---------------- Text ----------------

    static TextView text(Context c, CharSequence s, float sizeSp, int color, boolean bold) {
        TextView v = new TextView(c);
        v.setText(s);
        v.setTextSize(sizeSp);
        v.setTextColor(color);
        v.setLineSpacing(0f, 1.2f);
        if (bold) {
            v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        return v;
    }

    static TextView section(Context c, CharSequence s) {
        TextView v = text(c, s, 13, SUBTEXT, true);
        v.setAllCaps(true);
        v.setLetterSpacing(0.06f);
        v.setPadding(dp(c, 4), dp(c, 22), 0, dp(c, 8));
        return v;
    }

    static TextView body(Context c, CharSequence s) {
        TextView v = text(c, s, 15, SUBTEXT, false);
        v.setPadding(0, dp(c, 2), 0, dp(c, 2));
        return v;
    }

    /** Kept for screens that show plain text blocks. */
    static TextView heading(Context c, CharSequence s) {
        TextView v = text(c, s, 18, TEXT, true);
        v.setPadding(0, dp(c, 14), 0, dp(c, 6));
        return v;
    }

    // ---------------- Cards ----------------

    static LinearLayout card(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rounded(c, CARD, 18));
        box.setElevation(dp(c, 1.5f));
        int p = dp(c, 16);
        box.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(c, 4);
        lp.bottomMargin = dp(c, 8);
        box.setLayoutParams(lp);
        return box;
    }

    /** A colored message card with an icon, for warnings and notes. */
    static LinearLayout notice(Context c, int iconRes, int color, int bg, CharSequence title, CharSequence message) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(rounded(c, bg, 18));
        int p = dp(c, 16);
        box.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(c, 4);
        lp.bottomMargin = dp(c, 8);
        box.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(icon(c, iconRes, color, 22));
        TextView t = text(c, title, 16, TEXT, true);
        t.setPadding(dp(c, 10), 0, 0, 0);
        top.addView(t);
        box.addView(top);
        if (message != null) {
            TextView m = text(c, message, 14, SUBTEXT, false);
            m.setPadding(0, dp(c, 8), 0, 0);
            box.addView(m);
        }
        return box;
    }

    static View divider(Context c) {
        View d = new View(c);
        d.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1));
        lp.leftMargin = dp(c, 56);
        d.setLayoutParams(lp);
        return d;
    }

    // ---------------- Icons ----------------

    static ImageView icon(Context c, int res, int tint, int sizeDp) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setImageTintList(ColorStateList.valueOf(tint));
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return iv;
    }

    /** An icon inside a soft colored circle. */
    static FrameLayout iconCircle(Context c, int res, int tint, int bg, int sizeDp) {
        FrameLayout f = new FrameLayout(c);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(bg);
        f.setBackground(g);
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setImageTintList(ColorStateList.valueOf(tint));
        int inner = Math.round(sizeDp * 0.52f);
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dp(c, inner), dp(c, inner), Gravity.CENTER);
        f.addView(iv, ip);
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return f;
    }

    // ---------------- Buttons ----------------

    static TextView primaryButton(Context c, CharSequence label, View.OnClickListener l) {
        return button(c, label, l, BRAND, 0xFFFFFFFF, 0);
    }

    static TextView secondaryButton(Context c, CharSequence label, View.OnClickListener l) {
        return button(c, label, l, OK_BG, BRAND, 0);
    }

    static TextView dangerButton(Context c, CharSequence label, View.OnClickListener l) {
        return button(c, label, l, DANGER, 0xFFFFFFFF, 0);
    }

    private static TextView button(Context c, CharSequence label, View.OnClickListener l, int bg, int fg, int stroke) {
        TextView b = text(c, label, 15, fg, true);
        b.setGravity(Gravity.CENTER);
        GradientDrawable shape = rounded(c, bg, 14);
        if (stroke != 0) {
            shape.setStroke(dp(c, 1), stroke);
        }
        b.setBackground(ripple(shape, fg == 0xFFFFFFFF ? 0x33FFFFFF : 0x220B6E4F));
        b.setMinHeight(dp(c, 50));
        b.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(c, 8);
        b.setLayoutParams(lp);
        return b;
    }

    /** A small rounded pill button, used on the right of list rows. */
    static TextView pill(Context c, CharSequence label, View.OnClickListener l) {
        TextView b = text(c, label, 13, 0xFFFFFFFF, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(rounded(c, BRAND, 20), 0x33FFFFFF));
        b.setPadding(dp(c, 14), dp(c, 7), dp(c, 14), dp(c, 7));
        b.setOnClickListener(l);
        b.setClickable(true);
        return b;
    }

    // ---------------- Rows ----------------

    /**
     * A list row: icon in a circle, title and subtitle, and on the right either a pill button
     * (when action is not null) or a chevron (when the row itself is clickable).
     */
    static LinearLayout row(Context c, int iconRes, int iconTint, int iconBg, CharSequence title,
                            CharSequence subtitle, CharSequence action, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(c, 10), 0, dp(c, 10));
        row.addView(iconCircle(c, iconRes, iconTint, iconBg, 40));

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(c, 14), 0, dp(c, 8), 0);
        TextView t = text(c, title, 15, TEXT, true);
        texts.addView(t);
        if (subtitle != null && subtitle.length() > 0) {
            TextView s = text(c, subtitle, 13, SUBTEXT, false);
            s.setPadding(0, dp(c, 2), 0, 0);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (action != null && l != null) {
            row.addView(pill(c, action, l));
        } else if (l != null) {
            row.addView(icon(c, R.drawable.ic_chevron_right, SUBTEXT, 22));
            row.setBackground(ripple(rounded(c, 0x00000000, 12), 0x14000000));
            row.setOnClickListener(l);
        }
        return row;
    }

    // ---------------- Inputs ----------------

    /** A labeled text field with a soft rounded background. Adds both to the parent. */
    static EditText input(LinearLayout parent, CharSequence label, CharSequence hint, int inputType) {
        Context c = parent.getContext();
        TextView l = text(c, label, 13, SUBTEXT, true);
        l.setPadding(dp(c, 4), dp(c, 12), 0, dp(c, 6));
        parent.addView(l);
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(0xFF9AA7A2);
        e.setTextColor(TEXT);
        e.setTextSize(16);
        e.setInputType(inputType);
        boolean multi = (inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        e.setSingleLine(!multi);
        if (multi) {
            e.setMinLines(4);
            e.setGravity(Gravity.TOP | Gravity.START);
        }
        GradientDrawable bg = rounded(c, 0xFFF5F8F7, 12);
        bg.setStroke(dp(c, 1), DIVIDER);
        e.setBackground(bg);
        int p = dp(c, 14);
        e.setPadding(p, dp(c, 12), p, dp(c, 12));
        parent.addView(e, matchWrap());
        return e;
    }

    // ---------------- Helpers ----------------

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

    static View padded(Context c, View v) {
        FrameLayout f = new FrameLayout(c);
        int p = dp(c, 20);
        f.setPadding(p, dp(c, 8), p, 0);
        f.addView(v);
        return f;
    }

    static void askPin(Activity a, CharSequence title, PinCallback cb) {
        EditText pin = new EditText(a);
        pin.setHint(a.getString(R.string.hint_pin));
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pin.setSingleLine(true);
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(padded(a, pin))
                .setPositiveButton(R.string.ok, (d, w) -> cb.onResult(Prefs.checkPin(a, pin.getText().toString())))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    static boolean isEmpty(CharSequence s) {
        return TextUtils.isEmpty(s);
    }
}
