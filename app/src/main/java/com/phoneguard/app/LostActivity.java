package com.phoneguard.app;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Opened from the "Owner? Enter your PhoneGuard PIN" notification while the phone is Lost.
 * The PhoneGuard PIN screen comes first; after the right PIN the owner can end Lost mode.
 * Leaving without the right PIN lets the Lost-mode lock lock the phone again.
 */
public class LostActivity extends Activity {
    private boolean askedForPin = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        LostLock.pinScreenVisible = true;
        if (!Prefs.isLost(this)) {
            finish();
            return;
        }
        if (AppLock.isLocked(this)) {
            if (askedForPin) {
                // The PIN screen was left without the right PIN.
                finish();
                return;
            }
            askedForPin = true;
            AppLock.guard(this);
            return;
        }
        Notifs.cancelLostPrompt(this);
        show();
    }

    @Override
    protected void onPause() {
        LostLock.pinScreenVisible = false;
        super.onPause();
    }

    private void show() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        int pad = Ui.dp(this, 28);
        root.setPadding(pad, pad, pad, pad);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.BRAND_DARK, Ui.BRAND, Ui.BRAND_LIGHT}));
        root.setFitsSystemWindows(true);

        root.addView(Ui.iconCircle(this, R.drawable.ic_shield, 0xFFFFFFFF, 0x33FFFFFF, 76));
        TextView title = Ui.text(this, getString(R.string.lost_screen_title), 24, 0xFFFFFFFF, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 8));
        root.addView(title, Ui.matchWrap());
        TextView text = Ui.text(this, getString(R.string.lost_screen_text), 15, 0xDDFFFFFF, false);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, 0, 0, Ui.dp(this, 24));
        root.addView(text, Ui.matchWrap());

        root.addView(Ui.dangerButton(this, getString(R.string.btn_lost_off), v -> {
            LostLock.endByOwner(this);
            Ui.toast(this, getString(R.string.toast_lost_off));
            finish();
        }), Ui.matchWrap());
        TextView keep = Ui.text(this, getString(R.string.btn_keep_lost), 15, 0xFFFFFFFF, true);
        keep.setGravity(Gravity.CENTER);
        int kp = Ui.dp(this, 14);
        keep.setPadding(kp, kp, kp, kp);
        keep.setOnClickListener(v -> finish());
        root.addView(keep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
    }
}
