package com.phoneguard.app;

import android.app.Activity;
import android.os.Bundle;

/**
 * Opened from the "Alarm ringing" notification. PhoneGuard's PIN screen comes first (AppLock),
 * so only the owner can stop the alarm; then it stops and closes.
 */
public class StopAlarmActivity extends Activity {
    private boolean askedForPin = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (AppLock.isLocked(this)) {
            if (askedForPin) {
                // The PIN screen was left without the right PIN: keep ringing.
                finish();
                return;
            }
            askedForPin = true;
            AppLock.guard(this);
            return;
        }
        if (Alarm.isRinging()) {
            Alarm.stop();
            Ui.toast(this, getString(R.string.alarm_stopped));
        }
        finish();
    }
}
