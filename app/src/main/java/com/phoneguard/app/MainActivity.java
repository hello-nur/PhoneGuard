package com.phoneguard.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_SMS = 10;
    private static final int REQ_PHONE = 11;
    private static final int REQ_LOCATION = 12;
    private static final int REQ_BG_LOCATION = 13;
    private static final int REQ_NOTIFICATIONS = 14;

    private LinearLayout status;
    private boolean updateChecked = false;
    private AlertDialog progressDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Ui.page(this);
        page.addView(Ui.heading(this, getString(R.string.main_title)));
        page.addView(Ui.body(this, getString(R.string.main_intro)));

        status = new LinearLayout(this);
        status.setOrientation(LinearLayout.VERTICAL);
        page.addView(status);

        page.addView(Ui.heading(this, getString(R.string.tools_heading)));
        page.addView(Ui.button(this, getString(R.string.btn_setup),
                v -> startActivity(new Intent(this, SetupActivity.class))));
        page.addView(Ui.button(this, getString(R.string.btn_test), v -> confirmTest()));
        page.addView(Ui.button(this, getString(R.string.btn_report),
                v -> startActivity(new Intent(this, ReportActivity.class))));
        page.addView(Ui.button(this, getString(R.string.btn_log),
                v -> startActivity(new Intent(this, LogActivity.class))));
        page.addView(Ui.button(this, getString(R.string.btn_update), v -> checkUpdate(true)));
        page.addView(Ui.body(this, getString(R.string.version_label, BuildConfig.VERSION_NAME)));

        Notifs.ensureChannels(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Scheduler.ensurePeriodic(this);
        Watch.trustSimsIfMissing(this);
        refresh();
        if (!updateChecked) {
            updateChecked = true;
            checkUpdate(false);
        }
    }

    // ---------------- Status list ----------------

    private void refresh() {
        status.removeAllViews();

        String newSim = Prefs.pendingNewSim(this);
        if (newSim != null) {
            LinearLayout box = Ui.card(this, Ui.RED_BG);
            box.addView(Ui.body(this, getString(R.string.banner_new_sim, newSim)));
            box.addView(Ui.button(this, getString(R.string.btn_trust_sim), v ->
                    Ui.askPin(this, getString(R.string.btn_trust_sim), ok -> {
                        if (ok) {
                            Watch.trustCurrentSims(this);
                            Ui.toast(this, getString(R.string.toast_sim_trusted));
                        } else {
                            Ui.toast(this, getString(R.string.toast_wrong_pin));
                        }
                        refresh();
                    })));
            status.addView(box);
        } else if (Prefs.isLost(this)) {
            LinearLayout box = Ui.card(this, Ui.RED_BG);
            box.addView(Ui.body(this, getString(R.string.banner_lost)));
            box.addView(Ui.button(this, getString(R.string.btn_lost_off), v ->
                    Ui.askPin(this, getString(R.string.btn_lost_off), ok -> {
                        if (ok) {
                            Prefs.setLost(this, false, null, System.currentTimeMillis());
                        } else {
                            Ui.toast(this, getString(R.string.toast_wrong_pin));
                        }
                        refresh();
                    })));
            status.addView(box);
        }

        status.addView(Ui.heading(this, getString(R.string.status_heading)));

        boolean setup = Prefs.isSetupDone(this);
        row(setup, R.string.st_setup, R.string.fix_setup,
                () -> startActivity(new Intent(this, SetupActivity.class)));

        row(SmsHelper.hasPermissions(this), R.string.st_sms, R.string.fix_allow,
                () -> ask(REQ_SMS, Manifest.permission.SEND_SMS));

        row(hasPhonePermissions(), R.string.st_phone, R.string.fix_allow, this::askPhone);

        row(Prefs.mailConfigured(this), R.string.st_email, R.string.fix_email,
                () -> startActivity(new Intent(this, SetupActivity.class)));

        if (setup && Watch.hasPhonePermission(this)) {
            row(!Prefs.knownSims(this).isEmpty(), R.string.st_sim_saved, R.string.fix_sim_saved, () -> {
                if (Watch.trustCurrentSims(this) == 0) {
                    Ui.toast(this, getString(R.string.toast_no_sim));
                }
                refresh();
            });
        }

        row(LocationHelper.hasFine(this), R.string.st_location, R.string.fix_allow,
                () -> ask(REQ_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION));

        if (Build.VERSION.SDK_INT >= 29) {
            row(LocationHelper.hasBackground(this), R.string.st_location_bg, R.string.fix_location_bg,
                    this::askBackgroundLocation);
        }

        row(LocationHelper.isEnabled(this), R.string.st_location_on, R.string.fix_turn_on,
                () -> Ui.open(this, new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));

        if (Build.VERSION.SDK_INT >= 33) {
            row(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
                    R.string.st_notifications, R.string.fix_allow,
                    () -> ask(REQ_NOTIFICATIONS, Manifest.permission.POST_NOTIFICATIONS));
        }

        row(isBatteryFree(), R.string.st_battery, R.string.fix_battery, this::askBattery);

        row(AdminHelper.isActive(this), R.string.st_admin, R.string.fix_admin, this::askAdmin);

        row(isScreenLockSet(), R.string.st_screen_lock, R.string.fix_screen_lock,
                () -> Ui.open(this, new Intent(Settings.ACTION_SECURITY_SETTINGS)));

        // Things the app cannot check by itself.
        LinearLayout info = Ui.card(this, Ui.BLUE_BG);
        info.addView(Ui.body(this, getString(R.string.info_google)));
        info.addView(Ui.button(this, getString(R.string.btn_accounts),
                v -> Ui.open(this, new Intent(Settings.ACTION_SYNC_SETTINGS))));
        info.addView(Ui.body(this, getString(R.string.info_autostart)));
        info.addView(Ui.button(this, getString(R.string.btn_autostart), v -> openAutostart()));
        info.addView(Ui.body(this, getString(R.string.info_restricted)));
        info.addView(Ui.button(this, getString(R.string.btn_app_info), v -> openAppInfo()));
        status.addView(info);
    }

    private void row(boolean ok, int labelRes, int fixRes, Runnable fix) {
        LinearLayout box = Ui.card(this, ok ? Ui.GREEN_BG : Ui.ORANGE_BG);
        String mark = ok ? "✅ " : "⚠️ ";
        TextView t = Ui.body(this, mark + getString(labelRes));
        box.addView(t);
        if (!ok && fix != null) {
            box.addView(Ui.button(this, getString(fixRes), v -> fix.run()));
        }
        status.addView(box);
    }

    // ---------------- Permissions ----------------

    private void ask(int code, String... permissions) {
        List<String> missing = new ArrayList<>();
        for (String p : permissions) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                missing.add(p);
            }
        }
        if (missing.isEmpty()) {
            refresh();
            return;
        }
        requestPermissions(missing.toArray(new String[0]), code);
    }

    private boolean hasPhonePermissions() {
        boolean ok = Watch.hasPhonePermission(this);
        if (Build.VERSION.SDK_INT >= 26) {
            ok = ok && checkSelfPermission(Manifest.permission.READ_PHONE_NUMBERS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return ok;
    }

    private void askPhone() {
        if (Build.VERSION.SDK_INT >= 26) {
            ask(REQ_PHONE, Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS);
        } else {
            ask(REQ_PHONE, Manifest.permission.READ_PHONE_STATE);
        }
    }

    private void askBackgroundLocation() {
        if (!LocationHelper.hasFine(this)) {
            Ui.toast(this, getString(R.string.toast_location_first));
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.st_location_bg)
                .setMessage(R.string.dialog_location_bg)
                .setPositiveButton(R.string.ok, (d, w) ->
                        ask(REQ_BG_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        boolean allGranted = results.length > 0;
        for (int r : results) {
            if (r != PackageManager.PERMISSION_GRANTED) {
                allGranted = false;
            }
        }
        if (!allGranted) {
            int msg = requestCode == REQ_SMS ? R.string.dialog_denied_sms : R.string.dialog_denied;
            new AlertDialog.Builder(this)
                    .setMessage(msg)
                    .setPositiveButton(R.string.btn_app_info, (d, w) -> openAppInfo())
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        }
        if (requestCode == REQ_PHONE) {
            Watch.trustSimsIfMissing(this);
        }
        refresh();
    }

    private boolean isBatteryFree() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void askBattery() {
        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + getPackageName()));
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            Ui.open(this, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    private void askAdmin() {
        Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
        i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminHelper.component(this));
        i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_explanation));
        Ui.open(this, i);
    }

    private boolean isScreenLockSet() {
        KeyguardManager km = getSystemService(KeyguardManager.class);
        return km != null && km.isDeviceSecure();
    }

    private void openAppInfo() {
        Ui.open(this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
    }

    /** Opens the phone maker's auto-start screen if we know it, else the app info screen. */
    private void openAutostart() {
        String maker = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase(Locale.US);
        String[][] screens = {
                {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"},
                {"com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"},
                {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
                {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
                {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
                {"com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"},
        };
        boolean known = maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco")
                || maker.contains("oppo") || maker.contains("realme") || maker.contains("oneplus")
                || maker.contains("vivo") || maker.contains("iqoo") || maker.contains("huawei")
                || maker.contains("honor") || maker.contains("tecno") || maker.contains("infinix")
                || maker.contains("itel");
        if (known) {
            for (String[] s : screens) {
                Intent i = new Intent();
                i.setComponent(new ComponentName(s[0], s[1]));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    startActivity(i);
                    return;
                } catch (RuntimeException ignored) {
                    // Try the next one.
                }
            }
        }
        openAppInfo();
    }

    // ---------------- Tools ----------------

    private void confirmTest() {
        if (!Prefs.isSetupDone(this)) {
            Ui.toast(this, getString(R.string.toast_setup_first));
            return;
        }
        if (!SmsHelper.hasPermissions(this) && !Prefs.mailConfigured(this)) {
            Ui.toast(this, getString(R.string.toast_sms_first));
            return;
        }
        int n = Prefs.contacts(this).size();
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_test)
                .setMessage(getString(R.string.dialog_test, n)
                        + (Prefs.mailConfigured(this) ? "\n\n" + getString(R.string.dialog_test_email) : ""))
                .setPositiveButton(R.string.send, (d, w) -> {
                    Guard.dispatch(this, Guard.task(Guard.T_TEST, -1, null), null);
                    Ui.toast(this, getString(R.string.toast_test_sending));
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }


    // ---------------- Updates ----------------

    private void checkUpdate(boolean userAsked) {
        if (userAsked) {
            Ui.toast(this, getString(R.string.toast_checking));
        }
        Updater.check((info, error) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (error != null) {
                if (userAsked) {
                    Ui.toast(this, getString(R.string.toast_update_error));
                }
                return;
            }
            if (info == null) {
                if (userAsked) {
                    Ui.toast(this, getString(R.string.toast_up_to_date));
                }
                return;
            }
            String notes = info.notes == null || info.notes.trim().isEmpty() ? "" : "\n\n" + info.notes.trim();
            new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.dialog_update_title, info.version))
                    .setMessage(getString(R.string.dialog_update_text, BuildConfig.VERSION_NAME) + notes)
                    .setPositiveButton(R.string.btn_install, (d, w) -> startInstall(info))
                    .setNegativeButton(R.string.later, null)
                    .show();
        }));
    }

    private void startInstall(Updater.Info info) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setMessage(R.string.dialog_allow_install)
                    .setPositiveButton(R.string.ok, (d, w) -> Ui.open(this,
                            new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }
        final TextView text = Ui.body(this, getString(R.string.downloading, 0));
        progressDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.btn_update)
                .setView(Ui.padded(this, text))
                .setCancelable(false)
                .show();
        Updater.install(this, info, new Updater.InstallCallback() {
            @Override
            public void progress(int percent) {
                runOnUiThread(() -> text.setText(getString(R.string.downloading, percent)));
            }

            @Override
            public void done(String error) {
                runOnUiThread(() -> {
                    if (progressDialog != null && progressDialog.isShowing() && !isDestroyed()) {
                        progressDialog.dismiss();
                    }
                    if (error != null) {
                        Ui.toast(MainActivity.this, getString(R.string.update_failed));
                        EventLog.add(MainActivity.this, "Update download failed: " + error);
                    }
                });
            }
        });
    }
}
