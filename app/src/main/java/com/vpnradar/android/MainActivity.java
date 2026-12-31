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
    private static final int BG = 0xff0a1728, CARD = 0xff142b43, GREEN = 0xff32ddb5,
            WHITE = 0xfff1f8ff, MUTED = 0xffa9c3da, SECONDARY = 0xff234562,
            AMBER = 0xfff6c16d, AMBER_BG = 0xff382e27;
    private static final int PICK_PROFILE = 100, VPN_PERMISSION = 101;
    private RadarVpn vpn;
    private TextView status, profile, note, dot, activationKey, traffic, deviceStatus;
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
    private boolean busy, up, hasProfile, stateKnown, refreshing, profileInvalid;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        public void run() { if (!busy) refresh(); handler.postDelayed(this, 2500); }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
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
        deviceType = tv ? "Android TV" : configuration.smallestScreenWidthDp >= 600 ? "Планшет Android" : "Android";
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
        FrameLayout.LayoutParams dotParams = new FrameLayout.LayoutParams(4, 4, Gravity.TOP | Gravity.RIGHT);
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
        text(root, "VPN Radar", tv ? 32 : compact ? 22 : 29, WHITE, true);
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
        dot = text(state, "○", tv ? 90 : compact ? (wide ? 33 : 44) : phone ? 88 : 60, MUTED, true);
        dot.setGravity(Gravity.CENTER);
        status = text(state, "Проверка…", compact ? 18 : 24, WHITE, true);
        status.setGravity(Gravity.CENTER);
        status.setFocusable(tv);
        status.setOnClickListener(v -> showConnectionDetails());
        gap(state, compact ? 2 : 8);
        traffic = text(state, "↓ —     ↑ —", compact ? 13 : 16, MUTED, false);
        traffic.setGravity(Gravity.CENTER);
        gap(state, compact ? 5 : 14);
        toggle = button(state, "Подключить", GREEN, BG);
        if (phone) { toggle.setTextSize(compact ? 15 : 18); toggle.setMinHeight(dp(compact ? 44 : 52)); }
        toggle.setOnClickListener(v -> {
            if (busy || !stateKnown) return;
            if (up || vpn.health != ConnectionHealth.State.OFF) job(() -> vpn.disconnect(), "Туннель выключен.");
            else if (!hasProfile) {
                if (!profileInvalid) createPersonalProfile();
            } else {
                if (BuildConfig.PARALLEL_TEST) {
                    new AlertDialog.Builder(this).setTitle("Тестовое подключение")
                        .setMessage("Сначала отключи рабочий VPN Radar и убедись, что администратор зарегистрировал отдельный тестовый профиль. Android поддерживает один активный VPN.")
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Профиль зарегистрирован", (d, w) -> requestVpnConnection())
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
        subscriptionAction = button(subscriptionBox, "Посмотреть тарифы", AMBER, BG);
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
        if (!phone) text(right, "Сервер", 18, WHITE, true);
        profile = text(right, "Загрузка профиля…", phone ? 12 : 15, MUTED, false);
        if (phone) compactLine(profile);
        gap(right, phone ? 3 : 12);
        activationKey = text(right, "", phone ? 12 : 16, WHITE, false);
        activationKey.setVisibility(View.GONE);
        if (phone) compactLine(activationKey);
        activationKey.setFocusable(true);
        activationKey.setOnClickListener(v -> showActivationKey());
        if (BuildConfig.DEVELOPER_TOOLS) {
            developerButton = button(right, "Инструменты разработчика", SECONDARY, WHITE);
            developerButton.setOnClickListener(v -> showDeveloperTools());
        }
        gap(right, phone ? 3 : 20);
        note = text(right, "Нажми «Подключить» для первичной настройки.", phone ? 11 : 14, MUTED, false);
        if (phone) {
            compactLine(note);
            note.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage(note.getText()).setPositiveButton("Закрыть", null).show());
        }
        gap(right, phone ? 3 : 16);
        Button devices = button(right, "Мои устройства", SECONDARY, WHITE);
        devices.setOnClickListener(v -> showDevices());
        deviceStatus = text(right, deviceModel + " • текущее устройство", phone ? 10 : 13, MUTED, false);
        if (phone) { compactLine(deviceStatus); if (compact) deviceStatus.setVisibility(View.GONE); }
        else {
            gap(root, 14);
            text(root, "VPN Radar " + BuildConfig.VERSION_NAME + " • тестовая версия", 12, MUTED, false);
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
        }, "Профиль создан. Передай открытый ключ администратору для активации.");
    }

    private void showActivationKey() {
        final String key = publicKey;
        if (key == null) return;
        new AlertDialog.Builder(this).setTitle("Ключ активации (открытый)")
            .setMessage(key + (BuildConfig.PARALLEL_TEST
                ? "\nТестовый профиль: 10.77.0.250/32, fd77:77:77::fa/128. Администратор должен проверить адреса и зарегистрировать этот ключ. Отключи рабочий VPN перед подключением."
                : "\nПередай этот ключ один раз администратору. После регистрации нажми «Подключить»."))
            .setPositiveButton("Копировать", (d,w) -> {
                android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("WireGuard public key", key));
            }).setNegativeButton("Закрыть", null).show();
    }

    private void showDeveloperTools() {
        if (!BuildConfig.DEVELOPER_TOOLS || busy || !stateKnown || up
                || vpn.health != ConnectionHealth.State.OFF) return;
        new AlertDialog.Builder(this).setTitle("Инструменты разработчика")
            .setItems(new String[]{"Настроить Амстердам", "Импорт конфигурации .conf", "Удалить профиль"}, (d, which) -> {
                if (!BuildConfig.DEVELOPER_TOOLS || busy || !stateKnown || up
                        || vpn.health != ConnectionHealth.State.OFF) return;
                if (which == 0) {
                    if (hasProfile || profileInvalid) {
                        new AlertDialog.Builder(this).setMessage("Профиль уже существует. Для повторной настройки сначала удали его.")
                            .setPositiveButton("Закрыть", null).show();
                    } else createPersonalProfile();
                } else if (which == 1) {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    busy = true; render();
                    startActivityForResult(i, PICK_PROFILE);
                } else {
                    new AlertDialog.Builder(this).setTitle("Удалить профиль?")
                        .setMessage("Для подключения понадобится повторная активация.")
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Удалить", (dialog,w) -> {
                            if (!BuildConfig.DEVELOPER_TOOLS || busy || !stateKnown || up
                                    || vpn.health != ConnectionHealth.State.OFF) return;
                            job(() -> {
                                if (vpn.isUp()) throw new IllegalStateException("Tunnel active");
                                vpn.store.clear();
                            }, "Профиль удалён.");
                        }).show();
                }
            }).setNegativeButton("Закрыть", null).show();
    }

    private void compactLine(TextView view) {
        view.setSingleLine(true);
        view.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }

    private void renderSubscription() {
        SubscriptionStatus.Kind kind = subscription.stateAt(System.currentTimeMillis());
        boolean valid = kind == SubscriptionStatus.Kind.PAID || kind == SubscriptionStatus.Kind.TRIAL;
        String date = subscription.endEpochMillis() > 0
            ? DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.forLanguageTag("ru-RU"))
                .format(new Date(subscription.endEpochMillis())) : "";
        String label;
        switch (kind) {
            case PAID: label = "Подписка до " + date; break;
            case TRIAL: label = "Пробный период до " + date; break;
            case EXPIRED: label = "Срок действия истёк " + date; break;
            case NONE: label = "Подписка не оформлена"; break;
            default: label = "Статус подписки не подтверждён";
        }
        subscriptionLine.setText(label);
        subscriptionLine.setTextColor(valid ? MUTED : AMBER);
        subscriptionLine.setTextSize(tv ? 14 : compact ? 11 : valid ? 12 : 14);
        subscriptionBox.setBackground(valid ? null : rounded(AMBER_BG, 12));
        subscriptionAction.setText(kind == SubscriptionStatus.Kind.UNKNOWN
                ? "Посмотреть тарифы" : kind == SubscriptionStatus.Kind.EXPIRED
                ? "Продлить подписку" : "Оформить подписку");
        subscriptionAction.setVisibility(valid ? View.GONE : View.VISIBLE);
    }

    private void showDevices() {
        new AlertDialog.Builder(this)
                .setTitle("Мои устройства")
                .setMessage(deviceModel + "\n" + deviceType + " • это устройство\n"
                    + (up ? "Туннель запущен" : "VPN выключен")
                    + "\n\nСписок аккаунта пока не синхронизирован. Два места включены в базовый тариф.")
                .setPositiveButton("Добавить устройство", (d,w) -> showPlans())
                .setNegativeButton("Закрыть", null).show();
    }

    private void showPlans() {
        String[] plans = new String[4];
        for (int i = 0; i < plans.length; i++) {
            int slots = i + 2;
            plans[i] = String.format(Locale.US, "%d устройств • до %d телеф. • %.2f CAD/мес.",
                    slots, DevicePlans.phoneLimit(slots), DevicePlans.monthlyCents(slots) / 100.0);
        }
        new AlertDialog.Builder(this).setTitle("Тарифы • предварительный просмотр")
            .setItems(plans, (dialog,index) -> new AlertDialog.Builder(this)
                .setTitle(plans[index])
                .setMessage("Дополнительные места: +35% от базы; пятое +50%. Оплата, регистрация и удалённое отключение пока не подключены.")
                .setPositiveButton("Закрыть", null).show())
            .setNegativeButton("Назад", null).show();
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
            case OFF: details = "VPN выключен."; break;
            case WAITING_FOR_PEER: details = "Ожидаем подтверждение от WireGuard-сервера."; break;
            case PEER_VERIFIED: details = "Получен недавний ответ WireGuard-сервера. Это не проверка доступности всех сайтов."; break;
            case PEER_UNCONFIRMED: details = "Туннель запущен, но недавний ответ сервера не подтверждён. Проверь интернет и состояние сервера."; break;
            case NO_NETWORK: details = "Нет доступной исходной сети. Проверь Wi-Fi или Ethernet."; break;
            case PERMISSION_REQUIRED: details = "Разрешение VPN отсутствует. Отключи и подключи VPN снова, подтвердив системный запрос."; break;
            case WAITING_FOR_FOREGROUND: details = "Автоматическая попытка восстановления возможна при открытом приложении."; break;
            case RETRY_PENDING: details = "Ожидаем очередную попытку восстановления подключения."; break;
            default: details = "Не удалось проверить или запустить туннель. Проверь профиль и сеть.";
        }
        new AlertDialog.Builder(this).setTitle("Диагностика подключения")
                .setMessage(details).setPositiveButton("Закрыть", null).show();
    }
    private String rate(long bytes) {
        return String.format(Locale.US, "%.1f Мбит/с", bytes * 8 / 1000000.0);
    }

    private interface Task { void run() throws Exception; }
    private void connect() { showCorner(ConnectionHealth.State.CONNECTING); job(() -> vpn.connect(), "Туннель запущен. Доступность сервера ещё не проверена."); }
    private void job(Task work, String success) {
        if (busy) return;
        busy = true; render();
        vpn.worker.execute(() -> {
            String result;
            try { work.run(); result = success; }
            catch (Exception e) { result = "Операция не выполнена. Проверь профиль, разрешение VPN и сеть."; }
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
        status.setText(!stateKnown ? "Проверка состояния" :
            health == ConnectionHealth.State.CONNECTED ? "VPN подключён" :
            health == ConnectionHealth.State.CONNECTING ? "Подключение…" :
            health == ConnectionHealth.State.LOST ? "Связь не подтверждена" : "VPN выключен");
        if (!busy) showCorner(health);
        dot.setText(health == ConnectionHealth.State.CONNECTED ? "◉" : "○");
        dot.setTextColor(health == ConnectionHealth.State.CONNECTED ? GREEN : health == ConnectionHealth.State.LOST ? 0xffb16f72 : MUTED);
        traffic.setText(up ? "↓ " + rate(vpn.rxRate) + "     ↑ " + rate(vpn.txRate) : "↓ —     ↑ —");
        toggle.setText(up || health != ConnectionHealth.State.OFF ? "Отключить" : "Подключить");
        toggle.setEnabled(!busy && stateKnown && (up || !profileInvalid || health != ConnectionHealth.State.OFF));
        toggle.setAlpha(toggle.isEnabled() ? 1f : .45f);
        profile.setText((phone ? "Сервер • " : "") + (profileInvalid
                ? "Профиль недоступен. Обратись к администратору."
                : hasProfile ? (publicKey == null ? "Профиль сохранён на устройстве" : "Амстердам • персональный профиль")
                : "Нет сохранённого профиля"));
        activationKey.setVisibility(publicKey == null || up ? View.GONE : View.VISIBLE);
        activationKey.setText(publicKey == null ? "" : "Ключ активации (открытый) • показать / копировать");
        if (developerButton != null) {
            developerButton.setEnabled(!busy && stateKnown && !up && health == ConnectionHealth.State.OFF);
            developerButton.setAlpha(developerButton.isEnabled() ? 1f : .45f);
        }
    }
    @Override protected void onResume() { super.onResume(); vpn.foreground(true); handler.removeCallbacks(ticker); handler.post(ticker); }
    @Override protected void onPause() { vpn.foreground(false); handler.removeCallbacks(ticker); super.onPause(); }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == VPN_PERMISSION) {
            busy = false;
            if (result == RESULT_OK) connect();
            else { note.setText("Разрешение VPN не предоставлено."); refresh(); }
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
            }, "Профиль принят. Можно подключаться.");
        }
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private GradientDrawable rounded(int c, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(c); d.setCornerRadius(dp(radius)); return d; }
    private TextView text(LinearLayout parent, String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(tv ? size * 1.12f : size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        parent.addView(t, new LinearLayout.LayoutParams(-1, -2)); return t;
    }
    private Button button(LinearLayout parent, String label, int color, int fg) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setTextSize(tv ? 19 : phone ? 12 : 15); b.setFocusable(true); b.setPadding(dp(phone ? 6 : 12), dp(phone ? 2 : 8), dp(phone ? 6 : 12), dp(phone ? 2 : 8)); b.setTextColor(fg);
        GradientDrawable focused = rounded(color, 16);
        focused.setStroke(dp(3), WHITE);
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, focused);
        states.addState(new int[] {}, rounded(color, 16));
        b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33ffffff), states, null));
        b.setMinimumHeight(0); b.setMinHeight(dp(tv ? 60 : phone ? 44 : 52)); parent.addView(b, new LinearLayout.LayoutParams(-1, -2)); return b;
    }
    private void gap(LinearLayout p, int n) { View v = new View(this); p.addView(v, new LinearLayout.LayoutParams(1, dp(n))); }
}
