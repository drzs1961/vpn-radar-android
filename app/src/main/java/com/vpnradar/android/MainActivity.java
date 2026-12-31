package com.vpnradar.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.app.UiModeManager;
import java.util.Locale;
import java.util.Date;
import java.text.DateFormat;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;

public final class MainActivity extends Activity {
    private static final int BG = 0xff000000, CARD = 0xff142b43, GREEN = 0xff32ddb5, CONNECT_GREEN = 0xff38df72,
            WHITE = 0xfff1f8ff, MUTED = 0xffa9c3da, SECONDARY = 0xff234562,
            AMBER = 0xfff6c16d, AMBER_BG = 0xff382e27, BLUE = 0xff72ceff;
    private static final int PICK_PROFILE = 100, VPN_PERMISSION = 101;
    private RadarVpn vpn;
    private TextView status, profile, note, traffic, deviceStatus;
    private Button activationKey;
    private RadarView radar;
    private Locale deviceLocale, uiLocale;
    private boolean russian, foreground;
    private View cornerDot;
    private boolean tv, wide, phone, compact;
    private TextView subscriptionLine;
    private Button subscriptionAction;
    private LinearLayout subscriptionBox;
    // Until an authenticated account service supplies the entitlement, the status is unknown.
    private SubscriptionStatus subscription = SubscriptionStatus.unknown();
    private int margin;
    private String deviceType, deviceModel;
    private Button toggle, developerButton;
    private String publicKey;
    private boolean busy, up, hasProfile, stateKnown, refreshing, profileInvalid, toggleDisconnectState;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        public void run() { if (!busy) refresh(); handler.postDelayed(this, 2500); }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        deviceLocale = android.os.LocaleList.getDefault().get(0);
        boolean forceEnglish = getPreferences(MODE_PRIVATE).getBoolean("force_english", false);
        russian = !forceEnglish && "ru".equals(deviceLocale.getLanguage());
        uiLocale = russian ? Locale.forLanguageTag("ru-RU") : Locale.ENGLISH;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        vpn = RadarVpn.get(this);
        Configuration configuration = getResources().getConfiguration();
        UiModeManager modes = (UiModeManager) getSystemService(UI_MODE_SERVICE);
        tv = (modes != null && modes.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION)
                || getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK)
                || getPackageManager().hasSystemFeature("android.hardware.type.television");
        phone = !tv && configuration.smallestScreenWidthDp < 600;
        wide = configuration.screenWidthDp >= 720 || (phone && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE);
        compact = phone && configuration.screenHeightDp < 650;
        margin = tv ? 36 : compact ? 12 : 20;
        deviceType = tv ? "Android TV" : configuration.smallestScreenWidthDp >= 600 ? tr("Планшет Android", "Android tablet") : "Android";
        deviceModel = (Build.MANUFACTURER + " " + Build.MODEL).trim();
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        if (!phone) screen.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int top = tv ? 24 : compact ? 8 : 16;
        int bottom = compact ? 8 : 16;
        root.setPadding(dp(margin), dp(top), dp(margin), dp(bottom));
        if (phone) screen.addView(root, new FrameLayout.LayoutParams(-1, -1));
        else scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        cornerDot = new View(this);
        FrameLayout.LayoutParams dotParams = new FrameLayout.LayoutParams(dp(8), dp(8), Gravity.TOP | Gravity.RIGHT);
        dotParams.topMargin = dp(12);
        dotParams.rightMargin = dp(12);
        screen.addView(cornerDot, dotParams);
        cornerDot.setVisibility(View.INVISIBLE);
        cornerDot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setContentView(screen);
        screen.setOnApplyWindowInsetsListener((v, insets) -> {
            root.setPadding(dp(margin) + insets.getSystemWindowInsetLeft(), dp(top) + insets.getSystemWindowInsetTop(),
                         dp(margin) + insets.getSystemWindowInsetRight(), dp(bottom) + insets.getSystemWindowInsetBottom());
            dotParams.topMargin = dp(12) + insets.getSystemWindowInsetTop();
            dotParams.rightMargin = dp(12) + insets.getSystemWindowInsetRight();
            cornerDot.setLayoutParams(dotParams);
            return insets;
        });
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));
        TextView title = text(header, "VPN Radar", tv ? 32 : compact ? 22 : 29, WHITE, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        Button language = button(header, tr("Язык / EN", "Language / EN"), SECONDARY, WHITE);
        language.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        language.setMinHeight(dp(36));
        language.setOnClickListener(v -> showLanguage());
        if (!compact || !wide) text(root, deviceType + "  •  WireGuard", compact ? 12 : 14, GREEN, false);
        gap(root, compact ? 6 : 12);
        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.addView(columns, phone ? new LinearLayout.LayoutParams(-1, 0, 1f) : new LinearLayout.LayoutParams(-1, -2));
        LinearLayout state = new LinearLayout(this);
        state.setOrientation(LinearLayout.VERTICAL);
        state.setGravity(phone ? Gravity.CENTER : Gravity.CENTER_HORIZONTAL);
        int cardPadding = compact ? 8 : 20;
        state.setPadding(dp(cardPadding), dp(tv ? 26 : cardPadding), dp(cardPadding), dp(cardPadding));
        state.setBackground(rounded(CARD, 24));
        LinearLayout.LayoutParams stateParams = phone
                ? (wide ? new LinearLayout.LayoutParams(0, -1, 65f) : new LinearLayout.LayoutParams(-1, 0))
                : (wide ? new LinearLayout.LayoutParams(0, -2, 1f) : new LinearLayout.LayoutParams(-1, -2));
        columns.addView(state, stateParams);
        if (phone && !wide) {
            // 65% of the usable window, not of the content below the header.
            root.addOnLayoutChangeListener((v,l,t,r,bottomBound,ol,ot,orr,ob) -> {
                int usable = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom();
                if (usable <= 0) return;
                int height = Math.min(Math.round(usable * .65f), Math.max(dp(180), usable - dp(compact ? 178 : 204)));
                if (stateParams.height != height) {
                    stateParams.height = height;
                    state.setLayoutParams(stateParams);
                }
            });
        }
        radar = new RadarView(this);
        int radarSize = tv ? 105 : compact ? (wide ? 42 : 54) : phone ? 98 : 72;
        state.addView(radar, new LinearLayout.LayoutParams(-1, dp(radarSize)));
        radar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        status = text(state, tr("Проверка…", "Checking…"), compact ? 18 : 24, WHITE, true);
        status.setGravity(Gravity.CENTER);
        status.setFocusable(tv);
        if (tv) status.setBackground(focusOnly());
        status.setOnClickListener(v -> showConnectionDetails());
        gap(state, compact ? 2 : 8);
        traffic = text(state, "↓ —     ↑ —", compact ? 13 : 16, MUTED, false);
        traffic.setGravity(Gravity.CENTER);
        gap(state, compact ? 5 : 14);
        toggle = button(state, tr("Подключить", "Connect"), CONNECT_GREEN, BG);
        if (phone) { toggle.setTextSize(compact ? 15 : 18); toggle.setMinHeight(dp(compact ? 44 : 52)); }
        toggle.setOnClickListener(v -> {
            if (busy || !stateKnown) return;
            if (up || vpn.health != ConnectionHealth.State.OFF) job(() -> vpn.disconnect(), tr("Туннель выключен.", "Tunnel switched off."));
            else if (!hasProfile) {
                if (!profileInvalid) createPersonalProfile();
            } else {
                if (BuildConfig.PARALLEL_TEST && !BuildConfig.PAIRING_URL.isEmpty()) {
                    showEnrollment(true);
                } else if (BuildConfig.PARALLEL_TEST) {
                    dialog().setTitle(tr("Тестовое подключение", "Test connection"))
                        .setMessage(tr("Сначала отключи рабочий VPN Radar и убедись, что администратор зарегистрировал отдельный тестовый профиль. Android поддерживает один активный VPN.", "Disconnect the working VPN Radar first and confirm that the administrator registered a separate test profile. Android supports one active VPN."))
                        .setNegativeButton(tr("Отмена", "Cancel"), null)
                        .setPositiveButton(tr("Профиль зарегистрирован", "Profile registered"), (d, w) -> requestVpnConnection())
                        .show();
                } else requestVpnConnection();
            }
        });
        gap(state, compact ? 4 : 12);
        subscriptionBox = new LinearLayout(this);
        subscriptionBox.setOrientation(LinearLayout.VERTICAL);
        subscriptionBox.setGravity(Gravity.CENTER_HORIZONTAL);
        subscriptionBox.setPadding(dp(8), dp(compact ? 2 : 6), dp(8), dp(compact ? 2 : 6));
        state.addView(subscriptionBox, new LinearLayout.LayoutParams(-1, -2));
        subscriptionLine = text(subscriptionBox, "", compact ? 12 : 14, AMBER, false);
        subscriptionLine.setGravity(Gravity.CENTER);
        subscriptionAction = button(subscriptionBox, tr("Посмотреть тарифы", "View plans"), BLUE, BG);
        subscriptionAction.setMinHeight(dp(compact ? 34 : 44));
        subscriptionAction.setMinimumHeight(0);
        subscriptionAction.setOnClickListener(v -> showPlans());
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rightParams = wide ? new LinearLayout.LayoutParams(0, -2, 1.15f) : new LinearLayout.LayoutParams(-1, -2);
        if (wide) rightParams.leftMargin = dp(20); else rightParams.topMargin = dp(18);
        if (phone) {
            rightParams = wide ? new LinearLayout.LayoutParams(0, -1, 35f) : new LinearLayout.LayoutParams(-1, 0, 1f);
            if (wide) rightParams.leftMargin = dp(10); else rightParams.topMargin = dp(4);
            right.setGravity(Gravity.CENTER_VERTICAL);
        }
        columns.addView(right, rightParams);
        if (!phone) text(right, tr("Сервер", "Server"), 18, WHITE, true);
        profile = text(right, tr("Загрузка профиля…", "Loading profile…"), phone ? 12 : 15, MUTED, false);
        if (phone) compactLine(profile);
        gap(right, phone ? 3 : 12);
        activationKey = button(right, tr("Код активации", "Activation code"), SECONDARY, WHITE);
        activationKey.setMinHeight(dp(phone ? 36 : tv ? 60 : 48));
        activationKey.setOnClickListener(v -> showPairingCode());
        if (BuildConfig.DEVELOPER_TOOLS) {
            developerButton = button(right, tr("Инструменты разработчика", "Developer tools"), SECONDARY, WHITE);
            developerButton.setOnClickListener(v -> showDeveloperTools());
        }
        gap(right, phone ? 3 : 20);
        note = text(right, tr("Нажми «Подключить» для первичной настройки.", "Select Connect for initial setup."), phone ? 11 : 14, MUTED, false);
        if (phone) {
            compactLine(note);
            note.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage(note.getText()).setPositiveButton(tr("Закрыть", "Close"), null).show());
        }
        gap(right, phone ? 3 : 16);
        Button devices = button(right, tr("Мои устройства", "My devices"), SECONDARY, WHITE);
        devices.setOnClickListener(v -> showDevices());
        deviceStatus = text(right, deviceModel + tr(" • текущее устройство", " • current device"), phone ? 10 : 13, MUTED, false);
        if (phone) { compactLine(deviceStatus); if (compact) deviceStatus.setVisibility(View.GONE); }
        else {
            gap(root, 14);
            text(root, "VPN Radar " + BuildConfig.VERSION_NAME + tr(" • тестовая версия", " • test version"), 12, MUTED, false);
        }
        render();
    }

    private void requestVpnConnection() {
        if (busy || !stateKnown || up || !hasProfile || profileInvalid
                || vpn.health != ConnectionHealth.State.OFF) return;
        Intent request = VpnService.prepare(this);
        if (request != null) {
            busy = true;
            showCorner(ConnectionHealth.State.CONNECTING);
            render();
            startActivityForResult(request, VPN_PERMISSION);
        } else connect();
    }

    private void createPersonalProfile() {
        if (busy || !stateKnown || profileInvalid || hasProfile || up
                || vpn.health != ConnectionHealth.State.OFF) return;
        job(() -> {
            if (vpn.isUp() || vpn.store.load() != null)
                throw new IllegalStateException("Profile already exists");
            vpn.store.savePersonal(PersonalProfiles.create());
        }, tr("Профиль создан. Нажми «Код активации».", "Profile created. Select Activation code."));
    }

    private void showPairingCode() {
        if (busy || !stateKnown || up || profileInvalid) return;
        if (!hasProfile) {
            createPersonalProfile();
            return;
        }
        final String key = publicKey;
        if (key == null) return;
        if (BuildConfig.PAIRING_URL.isEmpty()) {
            showPairingUnavailable(tr("Сервис коротких кодов ещё не настроен. Для текущего теста доступен открытый ключ.", "Short-code service is not configured yet. The public key is available for this test."));
            return;
        }
        if (BuildConfig.PARALLEL_TEST) { showEnrollment(false); return; }
        AlertDialog loading = dialog().setTitle(tr("Код активации", "Activation code"))
            .setMessage(tr("Получаем код…", "Requesting code…"))
            .setNegativeButton(tr("Отмена", "Cancel"), null).create();
        loading.show();
        new Thread(() -> {
            try {
                PairingClient.Code code = PairingClient.request(BuildConfig.PAIRING_URL, key);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !loading.isShowing()) return;
                    loading.dismiss();
                    LinearLayout layout = new LinearLayout(this);
                    layout.setOrientation(LinearLayout.VERTICAL);
                    layout.setPadding(dp(24), dp(12), dp(24), dp(16));
                    TextView value = text(layout, code.value, 40, GREEN, true);
                    value.setGravity(Gravity.CENTER);
                    TextView expiry = text(layout, tr("Действует до ", "Valid until ") + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, uiLocale).format(new Date(code.expires * 1000L)), 16, WHITE, false);
                    expiry.setGravity(Gravity.CENTER);
                    text(layout, tr("Подтверди устройство в панели управления. Код сам по себе не даёт доступ к VPN.", "Approve the device in the management panel. The code alone does not grant VPN access."), 14, MUTED, false);
                    dialog().setTitle(tr("Код активации", "Activation code"))
                        .setView(layout).setPositiveButton(tr("Закрыть", "Close"), null)
                        .setNeutralButton(tr("Открытый ключ", "Public key"), (d,w) -> showActivationKey()).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !loading.isShowing()) return;
                    loading.dismiss();
                    showPairingUnavailable(tr("Не удалось получить код. Проверь интернет и сервис активации.", "Could not obtain a code. Check internet and the activation service."));
                });
            }
        }, "pairing-code").start();
    }

    private void showEnrollment(boolean connectAfter) {
        if (busy || up || !stateKnown || profileInvalid || publicKey == null || !BuildConfig.PARALLEL_TEST) return;
        busy = true; render();
        final String expectedKey = publicKey;
        AlertDialog loading = dialog().setTitle(tr("Код активации", "Activation code"))
            .setMessage(tr("Проверяем регистрацию…", "Checking enrollment…")).setCancelable(false).create();
        loading.show();
        vpn.worker.execute(() -> {
            org.json.JSONObject result = null;
            try {
                String saved = vpn.store.load();
                if (vpn.isUp() || !expectedKey.equals(PersonalProfiles.publicKey(saved)))
                    throw new IllegalStateException("Profile changed");
                String token = vpn.store.enrollmentToken(expectedKey);
                result = PairingClient.enroll(BuildConfig.PAIRING_URL, expectedKey, tv ? "tv" : "mobile", token);
                String state = result.getString("state");
                if ("active".equals(state)) {
                    vpn.store.savePersonal(PersonalProfiles.withEnrollment(saved,result));
                } else if ("expired".equals(state) || "revoked".equals(state)) {
                    vpn.store.resetEnrollmentToken();
                } else if ("waiting".equals(state)) {
                    PairingClient.parseCode(result);
                }
            } catch (Exception e) { result = null; }
            final org.json.JSONObject response = result;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                loading.dismiss(); busy = false; refresh();
                if (response == null) {
                    dialog().setTitle(tr("Код активации", "Activation code"))
                        .setMessage(tr("Не удалось проверить регистрацию. Проверь интернет и повтори.", "Could not verify enrollment. Check internet and retry."))
                        .setPositiveButton(tr("Закрыть", "Close"), null).show();
                    return;
                }
                String state = response.optString("state");
                if ("active".equals(state)) {
                    AlertDialog.Builder confirmed = dialog().setTitle(tr("Устройство зарегистрировано", "Device registered"))
                        .setMessage(tr("Тестовый профиль получен. Перед подключением отключи рабочий VPN Radar.", "Test profile received. Disconnect the working VPN Radar before connecting."))
                        .setNegativeButton(tr("Закрыть", "Close"), null);
                    if (connectAfter) confirmed.setPositiveButton(tr("Подключить", "Connect"), (d,w) -> requestVpnConnection());
                    confirmed.show();
                } else if ("waiting".equals(state)) {
                    String code = response.optString("code");
                    dialog().setTitle(tr("Код активации", "Activation code"))
                        .setMessage(code + "\n" + tr("Передай код администратору. Действует 10 минут с момента выдачи.", "Give the code to your administrator. Valid for 10 minutes from issuance."))
                        .setPositiveButton(tr("Проверить", "Check"), (d,w) -> showEnrollment(connectAfter))
                        .setNegativeButton(tr("Закрыть", "Close"), null).show();
                } else {
                    dialog().setTitle(tr("Код активации", "Activation code"))
                        .setMessage(tr("Регистрация пока не подтверждена или её срок истёк. Повтори проверку.", "Enrollment is not confirmed or has expired. Check again."))
                        .setPositiveButton(tr("Проверить", "Check"), (d,w) -> showEnrollment(connectAfter))
                        .setNegativeButton(tr("Закрыть", "Close"), null).show();
                }
            });
        });
    }

    private void showPairingUnavailable(String reason) {
        dialog().setTitle(tr("Код активации", "Activation code")).setMessage(reason)
            .setPositiveButton(tr("Закрыть", "Close"), null)
            .setNeutralButton(tr("Открытый ключ", "Public key"), (d,w) -> showActivationKey()).show();
    }

    private void showActivationKey() {
        final String key = publicKey;
        if (key == null) return;
        new AlertDialog.Builder(this).setTitle(tr("Ключ активации (открытый)", "Activation key (public)"))
            .setMessage(key + (BuildConfig.PARALLEL_TEST
                ? tr("\nТестовый профиль: 10.77.0.250/32, fd77:77:77::fa/128. Администратор должен проверить адреса и зарегистрировать этот ключ. Отключи рабочий VPN перед подключением.", "\nTest profile: 10.77.0.250/32, fd77:77:77::fa/128. The administrator must verify the addresses and register this key. Disconnect the working VPN before connecting.")
                : tr("\nПередай этот ключ один раз администратору. После регистрации нажми «Подключить».", "\nSend this key to the administrator once. After registration, select Connect.")))
            .setPositiveButton(tr("Копировать", "Copy"), (d,w) -> {
                android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("WireGuard public key", key));
            }).setNegativeButton(tr("Закрыть", "Close"), null).show();
    }

    private void showDeveloperTools() {
        if (!BuildConfig.DEVELOPER_TOOLS || busy || !stateKnown || up
                || vpn.health != ConnectionHealth.State.OFF) return;
        new AlertDialog.Builder(this).setTitle(tr("Инструменты разработчика", "Developer tools"))
            .setItems(new String[]{tr("Настроить Амстердам", "Configure Amsterdam"), tr("Импорт конфигурации .conf", "Import .conf configuration"), tr("Удалить профиль", "Delete profile")}, (d, which) -> {
                if (!BuildConfig.DEVELOPER_TOOLS || busy || !stateKnown || up
                        || vpn.health != ConnectionHealth.State.OFF) return;
                if (which == 0) {
                    if (hasProfile || profileInvalid) {
                        new AlertDialog.Builder(this).setMessage(tr("Профиль уже существует. Для повторной настройки сначала удали его.", "A profile already exists. Delete it first to configure again."))
                            .setPositiveButton(tr("Закрыть", "Close"), null).show();
                    } else createPersonalProfile();
                } else if (which == 1) {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    busy = true; render();
                    startActivityForResult(i, PICK_PROFILE);
                } else {
                    new AlertDialog.Builder(this).setTitle(tr("Удалить профиль?", "Delete profile?"))
                        .setMessage(tr("Для подключения понадобится повторная активация.", "You will need to activate again to connect."))
                        .setNegativeButton(tr("Отмена", "Cancel"), null)
                        .setPositiveButton(tr("Удалить", "Delete"), (dialog,w) -> {
                            if (!BuildConfig.DEVELOPER_TOOLS || busy || !stateKnown || up
                                    || vpn.health != ConnectionHealth.State.OFF) return;
                            job(() -> {
                                if (vpn.isUp()) throw new IllegalStateException("Tunnel active");
                                vpn.store.clear();
                            }, tr("Профиль удалён.", "Profile deleted."));
                        }).show();
                }
            }).setNegativeButton(tr("Закрыть", "Close"), null).show();
    }

    private void compactLine(TextView view) {
        view.setSingleLine(true);
        view.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }

    private void renderSubscription() {
        SubscriptionStatus.Kind kind = subscription.stateAt(System.currentTimeMillis());
        boolean valid = kind == SubscriptionStatus.Kind.PAID || kind == SubscriptionStatus.Kind.TRIAL;
        String date = subscription.endEpochMillis() > 0
            ? DateFormat.getDateInstance(DateFormat.MEDIUM, uiLocale)
                .format(new Date(subscription.endEpochMillis())) : "";
        String label;
        switch (kind) {
            case PAID: label = tr("Подписка до ", "Subscription until ") + date; break;
            case TRIAL: label = tr("Пробный период до ", "Trial until ") + date; break;
            case EXPIRED: label = tr("Срок действия истёк ", "Expired on ") + date; break;
            case NONE: label = tr("Подписка не оформлена", "No subscription"); break;
            default: label = tr("Статус подписки не подтверждён", "Subscription status unconfirmed");
        }
        subscriptionLine.setText(label);
        subscriptionLine.setTextColor(valid ? MUTED : AMBER);
        subscriptionLine.setTextSize(tv ? 14 : compact ? 11 : valid ? 12 : 14);
        subscriptionBox.setBackground(valid ? null : rounded(AMBER_BG, 12));
        subscriptionAction.setText(kind == SubscriptionStatus.Kind.UNKNOWN
                ? tr("Посмотреть тарифы", "View plans") : kind == SubscriptionStatus.Kind.EXPIRED
                ? tr("Продлить подписку", "Renew subscription") : tr("Оформить подписку", "Subscribe"));
        subscriptionAction.setVisibility(valid ? View.GONE : View.VISIBLE);
    }

    private void showDevices() {
        new AlertDialog.Builder(this)
                .setTitle(tr("Мои устройства", "My devices"))
                .setMessage(deviceModel + "\n" + deviceType + tr(" • это устройство\n", " • this device\n")
                    + (up ? tr("Туннель запущен", "Tunnel running") : tr("VPN выключен", "VPN off"))
                    + tr("\n\nСписок аккаунта пока не синхронизирован. Два места включены в базовый тариф.", "\n\nAccount devices are not synchronized yet. Two slots are included in the base plan."))
                .setPositiveButton(tr("Добавить устройство", "Add device"), (d,w) -> showPlans())
                .setNegativeButton(tr("Закрыть", "Close"), null).show();
    }

    private void showPlans() {
        java.util.Currency currency = null;
        try { currency = java.util.Currency.getInstance(deviceLocale); }
        catch (IllegalArgumentException ignored) {}
        final java.util.Currency target = currency;
        if (target == null || "CAD".equals(target.getCurrencyCode()) || "RU".equals(deviceLocale.getCountry())) {
            showPlanPrices(target, null);
            return;
        }
        CadRates rates = new CadRates(getApplicationContext());
        CadRates.Quote cached = rates.cached(target.getCurrencyCode());
        if (cached != null && cached.isFresh()) {
            showPlanPrices(target, cached);
            return;
        }
        AlertDialog loading = new AlertDialog.Builder(this)
            .setTitle(tr("Тарифы", "Plans"))
            .setMessage(tr("Получаем курс CAD…", "Fetching CAD exchange rate…"))
            .setNegativeButton(tr("Отмена", "Cancel"), null)
            .create();
        loading.show();
        new Thread(() -> {
            CadRates.Quote quote = rates.get(target.getCurrencyCode());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !loading.isShowing()) return;
                loading.dismiss();
                showPlanPrices(target, quote);
            });
        }, "cad-rates").start();
    }

    private void showPlanPrices(java.util.Currency target, CadRates.Quote quote) {
        final boolean cad = target != null && "CAD".equals(target.getCurrencyCode());
        final boolean russia = "RU".equals(deviceLocale.getCountry());
        final boolean converted = !russia && target != null && !cad && quote != null;
        String[] plans = new String[4];
        String[] monthly = new String[4];
        String[] annual = new String[4];
        for (int i = 0; i < plans.length; i++) {
            int slots = i + 2;
            int cents = DevicePlans.monthlyCents(slots);
            java.util.Currency shown = russia ? java.util.Currency.getInstance("RUB") : converted ? target : java.util.Currency.getInstance("CAD");
            java.math.BigDecimal amount = russia ? java.math.BigDecimal.valueOf(DevicePlans.monthlyRubles(slots)) : CadPrice.convert(cents,
                converted ? quote.rate : java.math.BigDecimal.ONE, shown.getDefaultFractionDigits());
            java.text.NumberFormat money = java.text.NumberFormat.getCurrencyInstance(deviceLocale);
            money.setCurrency(shown);
            money.setMinimumFractionDigits(russia ? 0 : shown.getDefaultFractionDigits());
            money.setMaximumFractionDigits(russia ? 0 : shown.getDefaultFractionDigits());
            String prefix = converted ? "≈ " : "";
            String suffix = " " + shown.getCurrencyCode();
            monthly[i] = prefix + money.format(amount) + suffix;
            annual[i] = prefix + money.format(DevicePlans.annualAmount(amount).setScale(russia ? 0 : shown.getDefaultFractionDigits(), java.math.RoundingMode.HALF_UP)) + suffix;
            String price = monthly[i] + tr("/мес.", "/month");
            plans[i] = String.format(uiLocale, tr("%d устройств • до %d телеф. • %s", "%d devices • up to %d phones • %s"),
                    slots, DevicePlans.phoneLimit(slots), price);
        }
        String info = russia ? tr("Цены для России", "Russia prices") : converted
            ? tr("Курс CAD на ", "CAD rate as of ") + DateFormat.getDateInstance(DateFormat.SHORT, uiLocale).format(new Date(quote.updated * 1000L))
              + (quote.isFresh() ? "" : tr(" (сохранённый)", " (cached)"))
            : cad ? tr("Базовые цены CAD", "CAD base prices")
                  : tr("Курс недоступен • цены CAD", "Rate unavailable • CAD prices");
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
            .setTitle(tr("Тарифы • ", "Plans • ") + info)
            .setItems(plans, (dialog,index) -> showSubscriptionPeriod(index + 2, monthly[index], annual[index]))
            .setNegativeButton(tr("Назад", "Back"), null);
        if (converted) {
            builder.setNeutralButton("Rates By Exchange Rate API", (d,w) -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.exchangerate-api.com"))); }
                catch (android.content.ActivityNotFoundException e) {
                    android.widget.Toast.makeText(this, "www.exchangerate-api.com", android.widget.Toast.LENGTH_LONG).show();
                }
            });
        }
        builder.show();
    }
    private void showSubscriptionPeriod(int slots, String monthly, String annual) {
        String title = String.format(uiLocale, tr("%d устройств • до %d телеф.", "%d devices • up to %d phones"), slots, DevicePlans.phoneLimit(slots));
        String[] periods = {tr("1 месяц • ", "1 month • ") + monthly,
                            tr("1 год (−15%) • ", "1 year (−15%) • ") + annual};
        dialog().setTitle(title).setItems(periods, (d,index) ->
            dialog().setTitle(periods[index])
                .setMessage(tr("Предварительная цена. Оплата пока не подключена.", "Estimated price. Payments are not connected yet."))
                .setPositiveButton(tr("Закрыть", "Close"), null).show())
            .setNegativeButton(tr("Назад", "Back"), (d,w) -> showPlans()).show();
    }

    private void showCorner(ConnectionHealth.State state) {
        int color = state == ConnectionHealth.State.CONNECTED ? 0xff75a58a :
                state == ConnectionHealth.State.CONNECTING ? 0xffc29a65 : 0xffb16f72;
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(color);
        cornerDot.setBackground(circle);
        cornerDot.setVisibility(state == ConnectionHealth.State.OFF ? View.INVISIBLE : View.VISIBLE);
    }
    private void showConnectionDetails() {
        String details;
        switch (vpn.reason) {
            case OFF: details = tr("VPN выключен.", "VPN off."); break;
            case WAITING_FOR_PEER: details = tr("Ожидаем подтверждение от WireGuard-сервера.", "Waiting for a response from the WireGuard server."); break;
            case PEER_VERIFIED: details = tr("Получен недавний ответ WireGuard-сервера. Это не проверка доступности всех сайтов.", "A recent WireGuard server response was received. This does not verify access to every website."); break;
            case PEER_UNCONFIRMED: details = tr("Туннель запущен, но недавний ответ сервера не подтверждён. Проверь интернет и состояние сервера.", "The tunnel is running but a recent server response has not been confirmed. Check internet and server status."); break;
            case NO_NETWORK: details = tr("Нет доступной исходной сети. Проверь Wi-Fi или Ethernet.", "No underlying network available. Check Wi-Fi or Ethernet."); break;
            case PERMISSION_REQUIRED: details = tr("Разрешение VPN отсутствует. Отключи и подключи VPN снова, подтвердив системный запрос.", "VPN permission missing. Disconnect and reconnect, confirming the system prompt."); break;
            case WAITING_FOR_FOREGROUND: details = tr("Автоматическая попытка восстановления возможна при открытом приложении.", "Automatic recovery is possible while the app is open."); break;
            case RETRY_PENDING: details = tr("Ожидаем очередную попытку восстановления подключения.", "Waiting for the next reconnection attempt."); break;
            default: details = tr("Не удалось проверить или запустить туннель. Проверь профиль и сеть.", "Could not verify or start the tunnel. Check the profile and network.");
        }
        new AlertDialog.Builder(this).setTitle(tr("Диагностика подключения", "Connection diagnostics"))
                .setMessage(details).setPositiveButton(tr("Закрыть", "Close"), null).show();
    }
    private String rate(long bytes) {
        return String.format(uiLocale, tr("%.1f Мбит/с", "%.1f Mbps"), bytes * 8 / 1000000.0);
    }

    private interface Task { void run() throws Exception; }
    private void connect() { showCorner(ConnectionHealth.State.CONNECTING); job(() -> vpn.connect(), tr("Туннель запущен. Доступность сервера ещё не проверена.", "Tunnel started. Server availability has not been verified yet.")); }
    private void job(Task work, String success) {
        if (busy) return;
        busy = true; render();
        vpn.worker.execute(() -> {
            String result;
            try { work.run(); result = success; }
            catch (Exception e) { result = tr("Операция не выполнена. Проверь профиль, разрешение VPN и сеть.", "Operation failed. Check profile, VPN permission and network."); }
            final String message = result;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false; note.setText(message); refresh();
            });
        });
    }
    private void refresh() {
        if (busy || refreshing) return;
        refreshing = true;
        vpn.worker.execute(() -> {
            boolean active = false, available = false, known = false, invalid = false;
            String publicValue = null;
            try { active = vpn.isUp(); known = true; } catch (Exception ignored) {}
            try {
                String saved = vpn.store.load();
                available = saved != null;
                if (available && vpn.store.isPersonal()) publicValue = PersonalProfiles.publicKey(saved);
            } catch (Exception e) { invalid = true; available = false; }
            final boolean a = active, p = available, k = known, bad = invalid;
            final String key = publicValue;
            runOnUiThread(() -> {
                refreshing = false;
                if (isDestroyed() || busy) return;
                up = a; hasProfile = p; stateKnown = k; publicKey = key; profileInvalid = bad;
                render();
            });
        });
    }
    private void render() {
        ConnectionHealth.State health = vpn.health;
        renderSubscription();
        status.setText(!stateKnown ? tr("Проверка состояния", "Checking status") :
            health == ConnectionHealth.State.CONNECTED ? tr("VPN подключён", "VPN connected") :
            health == ConnectionHealth.State.CONNECTING ? tr("Подключение…", "Connecting…") :
            health == ConnectionHealth.State.LOST ? tr("Связь не подтверждена", "Connection unconfirmed") : tr("VPN выключен", "VPN off"));
        if (!busy) showCorner(health);
        radar.setState(health, foreground && stateKnown);
        traffic.setText(up ? "↓ " + rate(vpn.rxRate) + "     ↑ " + rate(vpn.txRate) : "↓ —     ↑ —");
        boolean disconnect = up || health != ConnectionHealth.State.OFF;
        toggle.setText(disconnect ? tr("Отключить", "Disconnect") : tr("Подключить", "Connect"));
        if (disconnect != toggleDisconnectState) {
            toggle.setBackground(buttonBackground(disconnect ? GREEN : CONNECT_GREEN));
            toggleDisconnectState = disconnect;
        }
        toggle.setEnabled(!busy && stateKnown && (up || !profileInvalid || health != ConnectionHealth.State.OFF));
        toggle.setAlpha(toggle.isEnabled() ? 1f : .45f);
        profile.setText((phone ? tr("Сервер • ", "Server • ") : "") + (profileInvalid
                ? tr("Профиль недоступен. Обратись к администратору.", "Profile unavailable. Contact the administrator.")
                : hasProfile ? (publicKey == null ? tr("Профиль сохранён на устройстве", "Profile saved on this device") : tr("Амстердам • персональный профиль", "Amsterdam • personal profile"))
                : tr("Нет сохранённого профиля", "No saved profile")));
        activationKey.setVisibility(View.VISIBLE);
        activationKey.setEnabled(!busy && stateKnown && !up && !profileInvalid
                && health == ConnectionHealth.State.OFF && (!hasProfile || publicKey != null));
        activationKey.setAlpha(activationKey.isEnabled() ? 1f : .45f);
        if (developerButton != null) {
            developerButton.setEnabled(!busy && stateKnown && !up && health == ConnectionHealth.State.OFF);
            developerButton.setAlpha(developerButton.isEnabled() ? 1f : .45f);
        }
    }
    @Override protected void onResume() { super.onResume(); foreground = true; radar.setState(vpn.health, stateKnown); vpn.foreground(true); handler.removeCallbacks(ticker); handler.post(ticker); }
    @Override protected void onPause() { foreground = false; radar.setState(vpn.health, false); vpn.foreground(false); handler.removeCallbacks(ticker); super.onPause(); }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == VPN_PERMISSION) {
            busy = false;
            if (result == RESULT_OK) connect();
            else { note.setText(tr("Разрешение VPN не предоставлено.", "VPN permission not granted.")); refresh(); }
        } else if (BuildConfig.DEVELOPER_TOOLS && request == PICK_PROFILE) {
            busy = false;
            if (result != RESULT_OK || data == null || data.getData() == null) { refresh(); return; }
            final android.net.Uri uri = data.getData();
            job(() -> {
                if (vpn.isUp()) throw new IllegalStateException("Tunnel active");
                InputStream stream = getContentResolver().openInputStream(uri);
                String config = Profiles.read(stream);
                Profiles.parse(config);
                vpn.store.save(config);
            }, tr("Профиль принят. Можно подключаться.", "Profile accepted. Ready to connect."));
        }
    }
    private String tr(String ru, String en) { return russian ? ru : en; }
    private void showLanguage() {
        boolean english = getPreferences(MODE_PRIVATE).getBoolean("force_english", false);
        new AlertDialog.Builder(this).setTitle(tr("Язык", "Language"))
            .setSingleChoiceItems(new String[] {tr("Автоматически (система)", "Automatic (system)"), "English"}, english ? 1 : 0,
                (dialog, index) -> {
                    dialog.dismiss();
                    if (english != (index == 1)) {
                        getPreferences(MODE_PRIVATE).edit().putBoolean("force_english", index == 1).apply();
                        recreate();
                    }
                }).setNegativeButton(tr("Закрыть", "Close"), null).show();
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private GradientDrawable rounded(int c, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(c); d.setCornerRadius(dp(radius)); return d; }
    private TextView text(LinearLayout parent, String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(tv ? size * 1.12f : size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        parent.addView(t, new LinearLayout.LayoutParams(-1, -2)); return t;
    }
    private android.graphics.drawable.StateListDrawable focusOnly() {
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        GradientDrawable highlighted = rounded(0xff244a70, 10);
        highlighted.setStroke(dp(4), 0xffffdf69);
        states.addState(new int[]{android.R.attr.state_focused}, highlighted);
        states.addState(new int[]{}, rounded(Color.TRANSPARENT, 10));
        return states;
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, R.style.RadarDialogTheme) {
            @Override public AlertDialog create() {
                AlertDialog result = super.create();
                result.setOnShowListener(d -> {
                    for (int which : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
                        Button control = result.getButton(which);
                        if (control != null) {
                            control.setTextColor(WHITE);
                            control.setBackground(focusOnly());
                            control.setMinHeight(dp(44));
                        }
                    }
                    android.widget.ListView list = result.getListView();
                    if (list != null) {
                        GradientDrawable selection = rounded(0xff244a70, 8);
                        selection.setStroke(dp(4), 0xffffdf69);
                        list.setSelector(selection);
                        list.setDrawSelectorOnTop(false);
                    }
                });
                return result;
            }
        };
    }

    private Button button(LinearLayout parent, String label, int color, int fg) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setTextSize(tv ? 19 : phone ? 12 : 15); b.setFocusable(true); b.setPadding(dp(phone ? 6 : 12), dp(phone ? 2 : 8), dp(phone ? 6 : 12), dp(phone ? 2 : 8)); b.setTextColor(fg);
        b.setBackground(buttonBackground(color));
        b.setMinimumHeight(0); b.setMinHeight(dp(tv ? 60 : phone ? 44 : 52)); parent.addView(b, new LinearLayout.LayoutParams(-1, -2)); return b;
    }
    private android.graphics.drawable.Drawable buttonBackground(int color) {
        GradientDrawable focused = rounded(color, 16);
        focused.setStroke(dp(tv ? 5 : 3), 0xffffdf69);
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, focused);
        states.addState(new int[] {}, rounded(color, 16));
        return new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33ffffff), states, null);
    }
    private void gap(LinearLayout p, int n) { View v = new View(this); p.addView(v, new LinearLayout.LayoutParams(1, dp(n))); }
}

