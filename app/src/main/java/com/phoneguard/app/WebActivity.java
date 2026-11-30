package com.phoneguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Connect this phone to the PhoneGuard web dashboard (log in or create an account). */
public class WebActivity extends Activity {
    private LinearLayout page;
    private boolean busy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        page = Ui.screen(this, getString(R.string.web_title), true);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppLock.guard(this);
    }

    private void render() {
        page.removeAllViews();
        if (Prefs.cloudConnected(this)) {
            renderConnected();
        } else {
            renderLogin();
        }
    }

    private void renderConnected() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.row(this, R.drawable.ic_check_circle, Ui.OK, Ui.OK_BG,
                getString(R.string.web_connected), Prefs.cloudEmail(this), null, null));
        card.addView(Ui.divider(this));
        long last = Prefs.cloudLastSync(this);
        String when = last == 0 ? getString(R.string.web_never)
                : DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
        card.addView(Ui.row(this, R.drawable.ic_refresh, Ui.BRAND, Ui.OK_BG,
                getString(R.string.web_last_sync), when, null, null));
        String err = Prefs.cloudError(this);
        if (!err.isEmpty()) {
            card.addView(Ui.divider(this));
            card.addView(Ui.row(this, R.drawable.ic_warning, Ui.WARN, Ui.WARN_BG,
                    getString(R.string.web_problem), err, null, null));
        }
        card.addView(Ui.divider(this));
        card.addView(Ui.row(this, R.drawable.ic_info, Ui.INFO, Ui.INFO_BG,
                getString(R.string.web_server), Prefs.cloudUrl(this), null, null));
        page.addView(card);

        page.addView(Ui.notice(this, R.drawable.ic_info, Ui.INFO, Ui.INFO_BG,
                getString(R.string.web_how_title), getString(R.string.web_how)));

        page.addView(Ui.primaryButton(this, getString(R.string.web_sync_now), v -> {
            if (busy) {
                return;
            }
            busy = true;
            Ui.toast(this, getString(R.string.web_syncing));
            final android.content.Context app = getApplicationContext();
            new Thread(() -> {
                Cloud.sync(app, true);
                runOnUiThread(() -> {
                    busy = false;
                    if (!isFinishing() && !isDestroyed()) {
                        String e = Prefs.cloudError(this);
                        Ui.toast(this, e.isEmpty() ? getString(R.string.web_synced) : e);
                        render();
                    }
                });
            }, "web-sync").start();
        }));
        page.addView(Ui.secondaryButton(this, getString(R.string.web_disconnect), v ->
                new AlertDialog.Builder(this)
                        .setMessage(R.string.web_disconnect_confirm)
                        .setPositiveButton(R.string.ok, (d, w) -> {
                            final android.content.Context app = getApplicationContext();
                            new Thread(() -> {
                                Cloud.disconnect(app);
                                runOnUiThread(() -> {
                                    if (!isFinishing() && !isDestroyed()) {
                                        render();
                                    }
                                });
                            }, "web-logout").start();
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show()));
    }

    private void renderLogin() {
        page.addView(Ui.notice(this, R.drawable.ic_info, Ui.INFO, Ui.INFO_BG,
                getString(R.string.web_intro_title), getString(R.string.web_intro)));

        LinearLayout form = Ui.card(this);
        int text = InputType.TYPE_CLASS_TEXT;
        EditText url = Ui.input(form, getString(R.string.web_server), "https://…", text | InputType.TYPE_TEXT_VARIATION_URI);
        String saved = Prefs.cloudUrl(this);
        url.setText(saved.isEmpty() ? RemoteConfig.apiUrl(this) : saved);
        TextView urlHelp = Ui.text(this, getString(R.string.web_server_help), 12, Ui.SUBTEXT, false);
        urlHelp.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), 0, 0);
        form.addView(urlHelp);

        LinearLayout nameBox = new LinearLayout(this);
        nameBox.setOrientation(LinearLayout.VERTICAL);
        EditText name = Ui.input(nameBox, getString(R.string.label_owner), getString(R.string.hint_owner),
                text | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setText(Prefs.owner(this));
        nameBox.setVisibility(View.GONE);
        form.addView(nameBox);

        EditText email = Ui.input(form, getString(R.string.web_email), "you@gmail.com",
                text | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setText(Prefs.cloudEmail(this));
        EditText pass = Ui.input(form, getString(R.string.web_password), "••••••••",
                text | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        page.addView(form);

        final boolean[] creating = {false};
        TextView main = Ui.primaryButton(this, getString(R.string.web_login), null);
        TextView switcher = Ui.secondaryButton(this, getString(R.string.web_create_instead), null);
        switcher.setOnClickListener(v -> {
            creating[0] = !creating[0];
            nameBox.setVisibility(creating[0] ? View.VISIBLE : View.GONE);
            main.setText(creating[0] ? R.string.web_create : R.string.web_login);
            switcher.setText(creating[0] ? R.string.web_login_instead : R.string.web_create_instead);
        });
        main.setOnClickListener(v -> {
            if (busy) {
                return;
            }
            String u = Cloud.cleanUrl(url.getText().toString());
            String e = email.getText().toString().trim().toLowerCase(java.util.Locale.US);
            String p = pass.getText().toString();
            String n = name.getText().toString().trim();
            if (u == null) {
                Ui.toast(this, getString(R.string.web_bad_url));
                return;
            }
            if (!Mailer.looksLikeEmail(e)) {
                Ui.toast(this, getString(R.string.toast_bad_mail_to, e));
                return;
            }
            if (p.length() < (creating[0] ? 8 : 1)) {
                Ui.toast(this, getString(R.string.web_bad_password));
                return;
            }
            if (creating[0] && n.isEmpty()) {
                Ui.toast(this, getString(R.string.web_need_name));
                return;
            }
            busy = true;
            main.setAlpha(0.6f);
            Ui.toast(this, getString(R.string.web_connecting));
            final android.content.Context app = getApplicationContext();
            final boolean create = creating[0];
            new Thread(() -> {
                String err = Cloud.connect(app, u, create ? n : null, e, p);
                if (err == null) {
                    Cloud.sync(app, false);
                }
                runOnUiThread(() -> {
                    busy = false;
                    main.setAlpha(1f);
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (err == null) {
                        Ui.toast(this, getString(R.string.web_connected));
                        render();
                    } else {
                        new AlertDialog.Builder(this).setMessage(err).setPositiveButton(R.string.ok, null).show();
                    }
                });
            }, "web-login").start();
        });
        page.addView(main);
        page.addView(switcher);
    }
}
