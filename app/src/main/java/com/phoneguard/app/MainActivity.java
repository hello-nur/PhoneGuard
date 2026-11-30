package com.phoneguard.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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

    private LinearLayout page;
    private boolean updateChecked = false;
    private AlertDialog progressDialog;

    /** One item of the protection checklist. */
    private static final class Check {
        final boolean ok;
        final int icon;
        final int title;
        final int subtitle;
        final int fix;
        final Runnable action;

        Check(boolean ok, int icon, int title, int subtitle, int fix, Runnable action) {
            this.ok = ok;
            this.icon = icon;
            this.title = title;
            this.subtitle = subtitle;
            this.fix = fix;
            this.action = action;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFitsSystemWindows(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Notifs.ensureChannels(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppLock.guard(this);
        Scheduler.ensurePeriodic(this);
        Watch.trustSimsIfMissing(this);
        LostLock.ensure(this);
        refresh();
        if (Prefs.cloudConnected(this)
                && System.currentTimeMillis() - Prefs.cloudLastSync(this) > 5L * 60L * 1000L) {
            final android.content.Context app = getApplicationContext();
            new Thread(() -> Cloud.sync(app, false), "web-sync").start();
        }
        if (!updateChecked) {
            updateChecked = true;
            RemoteConfig.refreshAsync(this);
            checkUpdate(false);
        }
    }

    // ---------------- Page ----------------

    private void refresh() {
        page.removeAllViews();
        List<Check> checks = checks();
        int done = 0;
        for (Check c : checks) {
            if (c.ok) {
                done++;
            }
        }
        page.addView(hero(done, checks.size()));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        body.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 32));
        page.addView(body, Ui.matchWrap());

        addBanners(body);

        body.addView(Ui.section(this, getString(R.string.quick_actions)));
        body.addView(tiles());

        body.addView(Ui.section(this, getString(R.string.status_heading)));
        LinearLayout list = Ui.card(this);
        list.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        boolean first = true;
        // Items that need attention first.
        for (int pass = 0; pass < 2; pass++) {
            for (Check c : checks) {
                if ((pass == 0) == c.ok) {
                    continue;
                }
                if (!first) {
                    list.addView(Ui.divider(this));
                }
                first = false;
                if (c.ok) {
                    list.addView(Ui.row(this, c.icon, Ui.OK, Ui.OK_BG, getString(c.title),
                            getString(R.string.state_on), null, null));
                } else {
                    list.addView(Ui.row(this, c.icon, Ui.WARN, Ui.WARN_BG, getString(c.title),
                            getString(c.subtitle), getString(c.fix), v -> c.action.run()));
                }
            }
        }
        body.addView(list);

        body.addView(Ui.section(this, getString(R.string.extra_safety)));
        LinearLayout extra = Ui.card(this);
        extra.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        boolean web = Prefs.cloudConnected(this);
        extra.addView(Ui.row(this, R.drawable.ic_refresh, web ? Ui.OK : Ui.BRAND, Ui.OK_BG,
                getString(R.string.web_title),
                web ? getString(R.string.web_connected_as, Prefs.cloudEmail(this)) : getString(R.string.web_not_connected),
                null, v -> startActivity(new Intent(this, WebActivity.class))));
        extra.addView(Ui.divider(this));
        boolean auto = LocationGuard.canTurnOn(this);
        extra.addView(Ui.row(this, R.drawable.ic_place, auto ? Ui.OK : Ui.WARN, auto ? Ui.OK_BG : Ui.WARN_BG,
                getString(R.string.extra_autoloc), getString(auto ? R.string.extra_autoloc_ready : R.string.extra_autoloc_sub),
                null, v -> startActivity(new Intent(this, AutoLocationActivity.class))));
        extra.addView(Ui.divider(this));
        extra.addView(Ui.row(this, R.drawable.ic_lock, Ui.INFO, Ui.INFO_BG,
                getString(R.string.extra_qs), getString(R.string.extra_qs_sub), null, v -> showQuickSettingsHelp()));
        extra.addView(Ui.divider(this));
        extra.addView(Ui.row(this, R.drawable.ic_account, Ui.INFO, Ui.INFO_BG,
                getString(R.string.extra_google), getString(R.string.extra_google_sub), null,
                v -> Ui.open(this, new Intent(Settings.ACTION_SYNC_SETTINGS))));
        extra.addView(Ui.divider(this));
        extra.addView(Ui.row(this, R.drawable.ic_refresh, Ui.INFO, Ui.INFO_BG,
                getString(R.string.extra_autostart), getString(R.string.extra_autostart_sub), null,
                v -> openAutostart()));
        extra.addView(Ui.divider(this));
        extra.addView(Ui.row(this, R.drawable.ic_info, Ui.INFO, Ui.INFO_BG,
                getString(R.string.extra_restricted), getString(R.string.extra_restricted_sub), null,
                v -> openAppInfo()));
        body.addView(extra);

        TextView version = Ui.text(this, getString(R.string.version_label, BuildConfig.VERSION_NAME),
                13, Ui.SUBTEXT, false);
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, Ui.dp(this, 20), 0, 0);
        body.addView(version, Ui.matchWrap());
        body.addView(Ui.secondaryButton(this, getString(R.string.btn_update), v -> checkUpdate(true)));

        if (Prefs.isSetupDone(this)) {
            TextView remove = Ui.text(this, getString(R.string.btn_remove_app), 14, Ui.DANGER, true);
            remove.setGravity(Gravity.CENTER);
            int rp = Ui.dp(this, 14);
            remove.setPadding(rp, rp, rp, rp);
            remove.setOnClickListener(v -> confirmRemove());
            body.addView(remove, Ui.matchWrap());
        }
    }

    /** The owner's way to uninstall: PIN first, then no alert is sent and the phone is not locked. */
    private void confirmRemove() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_remove_title)
                .setMessage(R.string.dialog_remove_text)
                .setPositiveButton(R.string.btn_remove_confirm, (d, w) ->
                        Ui.askPin(this, getString(R.string.btn_remove_app), ok -> {
                            if (!ok) {
                                Ui.toast(this, getString(R.string.toast_wrong_pin));
                                return;
                            }
                            removeApp();
                        }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void removeApp() {
        Prefs.setOwnerRemoving(this, System.currentTimeMillis() + 5L * 60L * 1000L);
        EventLog.add(this, "The owner is removing PhoneGuard.");
        final android.content.Context app = getApplicationContext();
        new Thread(() -> Cloud.event(app, "owner_removed",
                "The owner removed PhoneGuard from this phone (with the PhoneGuard PIN).", null), "remove").start();
        LostLock.stop(this);
        try {
            DevicePolicyManager dpm = getSystemService(DevicePolicyManager.class);
            if (dpm != null && AdminHelper.isActive(this)) {
                dpm.removeActiveAdmin(AdminHelper.component(this));
            }
        } catch (RuntimeException ignored) {
            // The uninstall screen below says if it is still blocked.
        }
        // Give Android a moment to drop the device admin before asking to uninstall.
        page.postDelayed(() -> {
            Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + getPackageName()));
            Ui.open(this, i);
        }, 1200);
    }

    private View hero(int done, int total) {
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Ui.BRAND_DARK, Ui.BRAND, Ui.BRAND_LIGHT});
        float r = Ui.dp(this, 28);
        bg.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        hero.setBackground(bg);
        int p = Ui.dp(this, 20);
        hero.setPadding(p, Ui.dp(this, 14), p, Ui.dp(this, 26));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = Ui.text(this, getString(R.string.app_name), 20, 0xFFFFFFFF, true);
        top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (Prefs.isSetupDone(this)) {
            ImageView lock = Ui.icon(this, R.drawable.ic_lock, 0xFFFFFFFF, 22);
            FrameLayout lockBox = new FrameLayout(this);
            lockBox.setBackground(Ui.ripple(Ui.rounded(this, 0x26FFFFFF, 20), 0x44FFFFFF));
            lockBox.addView(lock, new FrameLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20), Gravity.CENTER));
            lockBox.setContentDescription(getString(R.string.lock_now));
            lockBox.setOnClickListener(v -> {
                AppLock.lockNow();
                AppLock.guard(this);
            });
            top.addView(lockBox, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        }
        hero.addView(top, Ui.matchWrap());

        boolean all = done == total;
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setPadding(0, Ui.dp(this, 18), 0, 0);
        center.addView(Ui.iconCircle(this, all ? R.drawable.ic_shield : R.drawable.ic_warning,
                0xFFFFFFFF, 0x33FFFFFF, 88));
        TextView status = Ui.text(this, getString(all ? R.string.hero_protected : R.string.hero_attention),
                24, 0xFFFFFFFF, true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 4));
        center.addView(status, Ui.matchWrap());
        TextView sub = Ui.text(this, getString(R.string.hero_progress, done, total), 14, 0xDDFFFFFF, false);
        sub.setGravity(Gravity.CENTER);
        center.addView(sub, Ui.matchWrap());

        // Progress bar
        LinearLayout track = new LinearLayout(this);
        track.setBackground(Ui.rounded(this, 0x33FFFFFF, 6));
        View fill = new View(this);
        fill.setBackground(Ui.rounded(this, 0xFFFFFFFF, 6));
        track.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(this, 8), Math.max(done, 0.001f)));
        View rest = new View(this);
        track.addView(rest, new LinearLayout.LayoutParams(0, Ui.dp(this, 8), Math.max(total - done, 0.001f)));
        LinearLayout.LayoutParams tp = Ui.matchWrap();
        tp.topMargin = Ui.dp(this, 14);
        tp.leftMargin = Ui.dp(this, 24);
        tp.rightMargin = Ui.dp(this, 24);
        center.addView(track, tp);
        hero.addView(center, Ui.matchWrap());
        return hero;
    }

    private void addBanners(LinearLayout body) {
        if (Alarm.isRinging()) {
            LinearLayout box = Ui.notice(this, R.drawable.ic_notifications, Ui.DANGER, Ui.DANGER_BG,
                    getString(R.string.alarm_notif_title), getString(R.string.banner_alarm));
            box.addView(Ui.dangerButton(this, getString(R.string.btn_stop_alarm), v -> {
                Alarm.stop();
                Ui.toast(this, getString(R.string.alarm_stopped));
                body.postDelayed(this::refresh, 600);
            }));
            body.addView(box);
        }
        String newSim = Prefs.pendingNewSim(this);
        if (newSim != null) {
            LinearLayout box = Ui.notice(this, R.drawable.ic_sim, Ui.DANGER, Ui.DANGER_BG,
                    getString(R.string.notif_new_sim_title), getString(R.string.banner_new_sim, newSim));
            box.addView(Ui.dangerButton(this, getString(R.string.btn_trust_sim), v ->
                    Ui.askPin(this, getString(R.string.btn_trust_sim), ok -> {
                        if (ok) {
                            Watch.trustCurrentSims(this);
                            Ui.toast(this, getString(R.string.toast_sim_trusted));
                        } else {
                            Ui.toast(this, getString(R.string.toast_wrong_pin));
                        }
                        refresh();
                    })));
            body.addView(box);
        } else if (Prefs.isLost(this)) {
            LinearLayout box = Ui.notice(this, R.drawable.ic_place, Ui.DANGER, Ui.DANGER_BG,
                    getString(R.string.lost_title), getString(R.string.banner_lost));
            box.addView(Ui.dangerButton(this, getString(R.string.btn_lost_off), v ->
                    Ui.askPin(this, getString(R.string.btn_lost_off), ok -> {
                        if (ok) {
                            LostLock.endByOwner(this);
                            Ui.toast(this, getString(R.string.toast_lost_off));
                        } else {
                            Ui.toast(this, getString(R.string.toast_wrong_pin));
                        }
                        refresh();
                    })));
            body.addView(box);
        }
    }

    private View tiles() {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout r1 = new LinearLayout(this);
        r1.addView(tile(R.drawable.ic_person, R.string.tile_setup,
                v -> startActivity(new Intent(this, SetupActivity.class))));
        r1.addView(tile(R.drawable.ic_send, R.string.tile_test, v -> confirmTest()));
        LinearLayout r2 = new LinearLayout(this);
        r2.addView(tile(R.drawable.ic_report, R.string.tile_report,
                v -> startActivity(new Intent(this, ReportActivity.class))));
        r2.addView(tile(R.drawable.ic_history, R.string.tile_log,
                v -> startActivity(new Intent(this, LogActivity.class))));
        grid.addView(r1, Ui.matchWrap());
        grid.addView(r2, Ui.matchWrap());
        return grid;
    }

    private View tile(int icon, int label, View.OnClickListener l) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setBackground(Ui.ripple(Ui.rounded(this, Ui.CARD, 18), 0x1A0B6E4F));
        t.setElevation(Ui.dp(this, 1.5f));
        int p = Ui.dp(this, 14);
        t.setPadding(p, p, p, p);
        t.addView(Ui.iconCircle(this, icon, Ui.BRAND, Ui.OK_BG, 42));
        TextView tv = Ui.text(this, getString(label), 14, Ui.TEXT, true);
        tv.setPadding(0, Ui.dp(this, 10), 0, 0);
        t.addView(tv);
        t.setClickable(true);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        int m = Ui.dp(this, 4);
        lp.setMargins(m, m, m, m);
        t.setLayoutParams(lp);
        return t;
    }

    private List<Check> checks() {
        List<Check> list = new ArrayList<>();
        boolean setup = Prefs.isSetupDone(this);
        list.add(new Check(setup, R.drawable.ic_person, R.string.st_setup, R.string.sub_setup,
                R.string.fix_setup, () -> startActivity(new Intent(this, SetupActivity.class))));
        list.add(new Check(SmsHelper.hasPermissions(this), R.drawable.ic_sms, R.string.st_sms,
                R.string.sub_sms, R.string.fix_allow,
                () -> ask(REQ_SMS, Manifest.permission.SEND_SMS)));
        list.add(new Check(hasPhonePermissions(), R.drawable.ic_phone, R.string.st_phone,
                R.string.sub_phone, R.string.fix_allow, this::askPhone));
        if (setup && Watch.hasPhonePermission(this)) {
            list.add(new Check(!Prefs.knownSims(this).isEmpty(), R.drawable.ic_sim, R.string.st_sim_saved,
                    R.string.sub_sim_saved, R.string.fix_save, () -> {
                        if (Watch.trustCurrentSims(this) == 0) {
                            Ui.toast(this, getString(R.string.toast_no_sim));
                        }
                        refresh();
                    }));
        }
        list.add(new Check(Prefs.mailConfigured(this), R.drawable.ic_email, R.string.st_email,
                R.string.sub_email, R.string.fix_setup,
                () -> startActivity(new Intent(this, SetupActivity.class))));
        list.add(new Check(LocationHelper.hasFine(this), R.drawable.ic_place, R.string.st_location,
                R.string.sub_location, R.string.fix_allow,
                () -> ask(REQ_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION)));
        if (Build.VERSION.SDK_INT >= 29) {
            list.add(new Check(LocationHelper.hasBackground(this), R.drawable.ic_place, R.string.st_location_bg,
                    R.string.sub_location_bg, R.string.fix_allow, this::askBackgroundLocation));
        }
        list.add(new Check(LocationHelper.isEnabled(this), R.drawable.ic_place, R.string.st_location_on,
                R.string.sub_location_on, R.string.fix_turn_on,
                () -> Ui.open(this, new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))));
        if (Build.VERSION.SDK_INT >= 33) {
            list.add(new Check(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED, R.drawable.ic_notifications,
                    R.string.st_notifications, R.string.sub_notifications, R.string.fix_allow,
                    () -> ask(REQ_NOTIFICATIONS, Manifest.permission.POST_NOTIFICATIONS)));
        }
        list.add(new Check(isBatteryFree(), R.drawable.ic_battery, R.string.st_battery,
                R.string.sub_battery, R.string.fix_allow, this::askBattery));
        boolean adminOn = AdminHelper.isActive(this);
        list.add(new Check(adminOn && AdminHelper.canWipe(this), R.drawable.ic_shield, R.string.st_admin,
                adminOn ? R.string.sub_admin_refresh : R.string.sub_admin,
                adminOn ? R.string.fix_allow : R.string.fix_turn_on, this::askAdmin));
        list.add(new Check(isScreenLockSet(), R.drawable.ic_lock, R.string.st_screen_lock,
                R.string.sub_screen_lock, R.string.fix_set,
                () -> Ui.open(this, new Intent(Settings.ACTION_SECURITY_SETTINGS))));
        return list;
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


    private void showQuickSettingsHelp() {
        String maker = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase(Locale.US);
        int text;
        if (maker.contains("samsung")) {
            text = R.string.qs_samsung;
        } else if (maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco")) {
            text = R.string.qs_xiaomi;
        } else if (maker.contains("oneplus") || maker.contains("oppo") || maker.contains("realme")) {
            text = R.string.qs_oppo;
        } else {
            text = R.string.qs_other;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.extra_qs)
                .setMessage(text)
                .setPositiveButton(R.string.btn_open_settings, (d, w) -> Ui.open(this, new Intent(Settings.ACTION_SETTINGS)))
                .setNegativeButton(R.string.cancel, null)
                .show();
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
                .setTitle(R.string.tile_test)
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
