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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;

public final class MainActivity extends Activity {
    private static final int BG = 0xff0c151c, CARD = 0xff172832, GREEN = 0xff89d2b2, WHITE = 0xffedf5f5, MUTED = 0xffa3b8c2;
    private static final int PICK_PROFILE = 100, VPN_PERMISSION = 101;
    private RadarVpn vpn;
    private TextView status, profile, note, dot, activationKey, traffic, deviceStatus;
    private View cornerDot;
    private boolean tv, wide;
    private int margin;
    private String deviceType, deviceModel;
    private Button toggle, importButton, clearButton, personalButton;
    private String publicKey;
    private boolean busy, up, hasProfile, stateKnown, refreshing;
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
        wide = configuration.screenWidthDp >= 720;
        margin = tv ? 36 : 20;
        deviceType = tv ? "Android TV" : configuration.smallestScreenWidthDp >= 600 ? "Планшет Android" : "Android";
        deviceModel = (Build.MANUFACTURER + " " + Build.MODEL).trim();
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        screen.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(margin), dp(tv ? 24 : 20), dp(margin), dp(24));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        cornerDot = new View(this);
        FrameLayout.LayoutParams dotParams = new FrameLayout.LayoutParams(4, 4, Gravity.TOP | Gravity.RIGHT);
        dotParams.topMargin = dp(12);
        dotParams.rightMargin = dp(12);
        screen.addView(cornerDot, dotParams);
        cornerDot.setVisibility(View.INVISIBLE);
        cornerDot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setContentView(screen);
        screen.setOnApplyWindowInsetsListener((v, insets) -> {
            root.setPadding(dp(margin) + insets.getSystemWindowInsetLeft(), dp(tv ? 24 : 20) + insets.getSystemWindowInsetTop(),
                         dp(margin) + insets.getSystemWindowInsetRight(), dp(24) + insets.getSystemWindowInsetBottom());
            dotParams.topMargin = dp(12) + insets.getSystemWindowInsetTop();
            dotParams.rightMargin = dp(12) + insets.getSystemWindowInsetRight();
            cornerDot.setLayoutParams(dotParams);
            return insets;
        });
        text(root, "VPN Radar", tv ? 32 : 29, WHITE, true);
        text(root, deviceType + "  •  WireGuard", 14, MUTED, false);
        gap(root, 18);
        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.addView(columns, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout state = new LinearLayout(this);
        state.setOrientation(LinearLayout.VERTICAL);
        state.setGravity(Gravity.CENTER_HORIZONTAL);
        state.setPadding(dp(20), dp(tv ? 26 : 20), dp(20), dp(20));
        state.setBackground(rounded(CARD, 24));
        columns.addView(state, wide ? new LinearLayout.LayoutParams(0, -2, 1f) : new LinearLayout.LayoutParams(-1, -2));
        dot = text(state, "○", tv ? 90 : 60, MUTED, true);
        dot.setGravity(Gravity.CENTER);
        status = text(state, "Проверка…", 24, WHITE, true);
        status.setGravity(Gravity.CENTER);
        gap(state, 8);
        traffic = text(state, "↓ —     ↑ —", 16, MUTED, false);
        traffic.setGravity(Gravity.CENTER);
        gap(state, 14);
        toggle = button(state, "Подключить", GREEN, BG);
        toggle.setOnClickListener(v -> {
            if (busy || !stateKnown) return;
            if (up || vpn.health != ConnectionHealth.State.OFF) job(() -> vpn.disconnect(), "Туннель выключен.");
            else {
                Intent request = VpnService.prepare(this);
                if (request != null) {
                    busy = true;
                    showCorner(ConnectionHealth.State.CONNECTING);
                    render();
                    startActivityForResult(request, VPN_PERMISSION);
                } else connect();
            }
        });
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rightParams = wide ? new LinearLayout.LayoutParams(0, -2, 1.15f) : new LinearLayout.LayoutParams(-1, -2);
        if (wide) rightParams.leftMargin = dp(20); else rightParams.topMargin = dp(18);
        columns.addView(right, rightParams);
        text(right, "Сервер", 18, WHITE, true);
        profile = text(right, "Загрузка профиля…", 15, MUTED, false);
        gap(right, 12);
        personalButton = button(right, "Настроить Амстердам", GREEN, BG);
        personalButton.setOnClickListener(v -> job(() -> {
            if (vpn.isUp() || vpn.store.load() != null)
                throw new IllegalStateException("Profile already exists");
            vpn.store.savePersonal(PersonalProfiles.create());
        }, "Профиль создан. Передай открытый ключ администратору для активации."));
        activationKey = text(right, "", 16, WHITE, false);
        activationKey.setVisibility(View.GONE);
        gap(right, 10);
        importButton = button(right, "Импорт конфигурации .conf", CARD, WHITE);
        importButton.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            busy = true; render();
            startActivityForResult(i, PICK_PROFILE);
        });
        gap(right, 10);
        clearButton = button(right, "Удалить профиль", CARD, MUTED);
        clearButton.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Удалить профиль?").setMessage("Для подключения понадобится повторная активация или новый конфигурационный файл.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Удалить", (d,w) -> job(() -> {
                if (vpn.isUp()) vpn.disconnect();
                vpn.store.clear();
            }, "Профиль удалён.")).show());
        gap(right, 20);
        note = text(right, "Настрой Амстердам и передай открытый ключ для активации или импортируй готовый .conf.", 14, MUTED, false);
        gap(right, 16);
        Button devices = button(right, "Мои устройства", CARD, WHITE);
        devices.setOnClickListener(v -> showDevices());
        deviceStatus = text(right, deviceModel + " • текущее устройство", 13, MUTED, false);
        gap(root, 14);
        text(root, "VPN Radar 0.1.3 • тестовая версия", 12, MUTED, false);
        render();
    }

    private void showDevices() {
        String[] plans = new String[4];
        for (int i = 0; i < plans.length; i++) {
            int slots = i + 2;
            plans[i] = String.format(Locale.US, "%d устройств • до %d телеф. • %.2f CAD/мес.",
                    slots, DevicePlans.phoneLimit(slots), DevicePlans.monthlyCents(slots) / 100.0);
        }
        new AlertDialog.Builder(this)
                .setTitle("Мои устройства")
                .setMessage(deviceModel + "\n" + deviceType + " • это устройство\n"
                    + (up ? "Туннель запущен" : "VPN выключен")
                    + "\n\nСписок аккаунта пока не синхронизирован. Два места включены в базовый тариф.")
                .setPositiveButton("Добавить устройство", (d,w) ->
                    new AlertDialog.Builder(this).setTitle("Тарифы • предварительный просмотр")
                        .setItems(plans, (dialog,index) -> new AlertDialog.Builder(this)
                            .setTitle(plans[index])
                            .setMessage("Дополнительные места: +35% от базы; пятое +50%. Оплата, регистрация и удалённое отключение пока не подключены.")
                            .setPositiveButton("Закрыть", null).show())
                        .setNegativeButton("Назад", null).show())
                .setNegativeButton("Закрыть", null).show();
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
                up = a; hasProfile = p; stateKnown = k; publicKey = key;
                render();
                if (bad) {
                    profile.setText("Профиль недоступен. Удали его или импортируй заново.");
                    personalButton.setEnabled(false);
                    personalButton.setAlpha(.45f);
                }
            });
        });
    }
    private void render() {
        ConnectionHealth.State health = vpn.health;
        status.setText(!stateKnown ? "Проверка состояния" :
            health == ConnectionHealth.State.CONNECTED ? "VPN подключён" :
            health == ConnectionHealth.State.CONNECTING ? "Подключение…" :
            health == ConnectionHealth.State.LOST ? "Связь не подтверждена" : "VPN выключен");
        if (!busy) showCorner(health);
        dot.setText(health == ConnectionHealth.State.CONNECTED ? "◉" : "○");
        dot.setTextColor(health == ConnectionHealth.State.CONNECTED ? GREEN : health == ConnectionHealth.State.LOST ? 0xffb16f72 : MUTED);
        traffic.setText(up ? "↓ " + rate(vpn.rxRate) + "     ↑ " + rate(vpn.txRate) : "↓ —     ↑ —");
        toggle.setText(up || health != ConnectionHealth.State.OFF ? "Отключить" : "Подключить");
        toggle.setEnabled(!busy && stateKnown && (up || hasProfile || health != ConnectionHealth.State.OFF));
        toggle.setAlpha(toggle.isEnabled() ? 1f : .45f);
        profile.setText(hasProfile ? (publicKey == null ? "Профиль сохранён на устройстве" : "Амстердам • персональный профиль") : "Нет сохранённого профиля");
        personalButton.setEnabled(!busy && stateKnown && !up && health == ConnectionHealth.State.OFF && !hasProfile);
        personalButton.setAlpha(personalButton.isEnabled() ? 1f : .45f);
        activationKey.setVisibility(publicKey == null ? View.GONE : View.VISIBLE);
        activationKey.setText(publicKey == null ? "" : "Ключ активации (открытый):\n" + publicKey + "\nПередай этот ключ один раз. Подключение возможно после регистрации на сервере.");
        importButton.setEnabled(!busy && stateKnown && !up && health == ConnectionHealth.State.OFF);
        importButton.setAlpha(importButton.isEnabled() ? 1f : .45f);
        clearButton.setEnabled(!busy && stateKnown && !up && health == ConnectionHealth.State.OFF);
        clearButton.setAlpha(clearButton.isEnabled() ? 1f : .45f);
    }
    @Override protected void onResume() { super.onResume(); vpn.foreground(true); handler.removeCallbacks(ticker); handler.post(ticker); }
    @Override protected void onPause() { vpn.foreground(false); handler.removeCallbacks(ticker); super.onPause(); }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == VPN_PERMISSION) {
            busy = false;
            if (result == RESULT_OK) connect();
            else { note.setText("Разрешение VPN не предоставлено."); refresh(); }
        } else if (request == PICK_PROFILE) {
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
        Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setTextSize(tv ? 19 : 15); b.setFocusable(true); b.setPadding(dp(12), dp(8), dp(12), dp(8)); b.setTextColor(fg);
        GradientDrawable focused = rounded(color, 16);
        focused.setStroke(dp(3), WHITE);
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, focused);
        states.addState(new int[] {}, rounded(color, 16));
        b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33ffffff), states, null));
        b.setMinHeight(dp(tv ? 60 : 52)); parent.addView(b, new LinearLayout.LayoutParams(-1, -2)); return b;
    }
    private void gap(LinearLayout p, int n) { View v = new View(this); p.addView(v, new LinearLayout.LayoutParams(1, dp(n))); }
}
