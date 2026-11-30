package com.phoneguard.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Step-by-step guide for the one-time computer setup that lets PhoneGuard turn Location on. */
public class AutoLocationActivity extends Activity {
    static final String CMD_WINGET = "winget install Google.PlatformTools";
    static final String CMD_MAC = "brew install android-platform-tools";
    static final String CMD_DEVICES = "adb devices";
    static final String URL_TOOLS = "https://developer.android.com/tools/releases/platform-tools";

    private LinearLayout page;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        page = Ui.screen(this, getString(R.string.extra_autoloc), true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppLock.guard(this);
        render();
    }

    private void render() {
        page.removeAllViews();
        boolean ready = LocationGuard.canTurnOn(this);
        if (ready) {
            page.addView(Ui.notice(this, R.drawable.ic_check_circle, Ui.OK, Ui.OK_BG,
                    getString(R.string.al_ready_title), getString(R.string.autoloc_ready_text)));
        } else {
            page.addView(Ui.notice(this, R.drawable.ic_info, Ui.INFO, Ui.INFO_BG,
                    getString(R.string.al_why_title), getString(R.string.al_why)));
        }

        LinearLayout need = Ui.card(this);
        need.addView(Ui.text(this, getString(R.string.al_need_title), 17, Ui.TEXT, true));
        need.addView(Ui.body(this, getString(R.string.al_need)));
        page.addView(need);

        step(1, R.string.al_s1_title, R.string.al_s1, null,
                Ui.secondaryButton(this, getString(R.string.al_open_about),
                        v -> Ui.open(this, new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))));
        step(2, R.string.al_s2_title, R.string.al_s2, null,
                Ui.secondaryButton(this, getString(R.string.al_open_dev),
                        v -> Ui.open(this, new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))));
        step(3, R.string.al_s3_title, R.string.al_s3, null, null);
        step(4, R.string.al_s4_title, R.string.al_s4, null, null);
        step(5, R.string.al_s5_title, R.string.al_s5, new String[]{CMD_WINGET, CMD_MAC},
                Ui.secondaryButton(this, getString(R.string.al_open_download),
                        v -> Ui.open(this, new Intent(Intent.ACTION_VIEW, Uri.parse(URL_TOOLS)))));
        step(6, R.string.al_s6_title, R.string.al_s6, new String[]{CMD_DEVICES}, null);
        step(7, R.string.al_s7_title, R.string.al_s7, new String[]{LocationGuard.GRANT_COMMAND}, null);
        step(8, R.string.al_s8_title, R.string.al_s8, null, null);

        LinearLayout help = Ui.card(this);
        help.addView(Ui.text(this, getString(R.string.al_problems_title), 17, Ui.TEXT, true));
        help.addView(Ui.body(this, getString(R.string.al_problems)));
        page.addView(help);

        page.addView(Ui.primaryButton(this, getString(R.string.al_check), v -> {
            render();
            Ui.toast(this, getString(LocationGuard.canTurnOn(this) ? R.string.al_ready_title : R.string.al_not_yet));
        }));
    }

    private void step(int n, int title, int body, String[] commands, View extra) {
        LinearLayout card = Ui.card(this);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView num = Ui.text(this, String.valueOf(n), 15, 0xFFFFFFFF, true);
        num.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(Ui.BRAND);
        num.setBackground(circle);
        head.addView(num, new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
        TextView t = Ui.text(this, getString(title), 16, Ui.TEXT, true);
        t.setPadding(Ui.dp(this, 12), 0, 0, 0);
        head.addView(t);
        card.addView(head);
        TextView b = Ui.body(this, getString(body));
        b.setPadding(0, Ui.dp(this, 10), 0, 0);
        card.addView(b);
        if (commands != null) {
            for (String cmd : commands) {
                card.addView(commandBox(cmd));
            }
        }
        if (extra != null) {
            card.addView(extra);
        }
        page.addView(card);
    }

    /** A dark box with the command and a Copy button. */
    private View commandBox(String cmd) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Ui.rounded(this, 0xFF10201A, 12));
        int p = Ui.dp(this, 12);
        box.setPadding(p, p, Ui.dp(this, 8), p);
        TextView code = Ui.text(this, cmd, 13, 0xFFD2EFE3, false);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextIsSelectable(true);
        box.addView(code, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView copy = Ui.pill(this, getString(R.string.btn_copy), v -> {
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("command", cmd));
                Ui.toast(this, getString(R.string.toast_copied));
            }
        });
        box.addView(copy);
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(this, 10);
        box.setLayoutParams(lp);
        return box;
    }
}
