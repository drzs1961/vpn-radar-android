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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;

public final class MainActivity extends Activity {
    private static final int BG = 0xff10181e, CARD = 0xff1a272e, GREEN = 0xff4ee3b0, WHITE = 0xfff0f7f5, MUTED = 0xffa4b7bc;
    private static final int PICK_PROFILE = 100, VPN_PERMISSION = 101;
    private RadarVpn vpn;
    private TextView status, profile, note, dot;
    private Button toggle, importButton, clearButton;
    private boolean busy, up, hasProfile, stateKnown;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        public void run() { if (!busy) refresh(); handler.postDelayed(this, 2500); }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        vpn = RadarVpn.get(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(28));
        scroll.addView(root);
        setContentView(scroll);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(dp(24) + insets.getSystemWindowInsetLeft(), dp(28) + insets.getSystemWindowInsetTop(),
                         dp(24) + insets.getSystemWindowInsetRight(), dp(28) + insets.getSystemWindowInsetBottom());
            return insets;
        });
        text(root, "VPN Radar", 32, WHITE, true);
        text(root, "Собственный сервер • WireGuard", 15, MUTED, false);
        gap(root, 28);
        LinearLayout state = new LinearLayout(this);
        state.setOrientation(LinearLayout.VERTICAL);
        state.setGravity(Gravity.CENTER_HORIZONTAL);
        state.setPadding(dp(18), dp(26), dp(18), dp(22));
        state.setBackground(rounded(CARD, 26));
        root.addView(state, new LinearLayout.LayoutParams(-1, -2));
        dot = text(state, "○", 76, MUTED, true);
        dot.setGravity(Gravity.CENTER);
        status = text(state, "Проверка…", 24, WHITE, true);
        status.setGravity(Gravity.CENTER);
        gap(state, 16);
        toggle = button(state, "Подключить", GREEN, BG);
        toggle.setOnClickListener(v -> {
            if (busy || !stateKnown) return;
            if (up) job(() -> vpn.disconnect(), "Туннель выключен.");
            else {
                Intent request = VpnService.prepare(this);
                if (request != null) {
                    busy = true;
                    render();
                    startActivityForResult(request, VPN_PERMISSION);
                } else connect();
            }
        });
        gap(root, 24);
        text(root, "Сервер", 18, WHITE, true);
        profile = text(root, "Загрузка профиля…", 15, MUTED, false);
        gap(root, 12);
        importButton = button(root, "Импорт конфигурации .conf", CARD, WHITE);
        importButton.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            busy = true; render();
            startActivityForResult(i, PICK_PROFILE);
        });
        gap(root, 10);
        clearButton = button(root, "Удалить профиль", CARD, MUTED);
        clearButton.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Удалить профиль?").setMessage("Для подключения понадобится новый конфигурационный файл.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Удалить", (d,w) -> job(() -> {
                if (vpn.isUp()) vpn.disconnect();
                vpn.store.clear();
            }, "Профиль удалён.")).show());
        gap(root, 20);
        note = text(root, "Импортируй клиентский конфигурационный файл своего сервера.", 14, MUTED, false);
        gap(root, 24);
        text(root, "VPN Radar 0.1.0 • тестовая версия", 12, MUTED, false);
        render();
    }

    private interface Task { void run() throws Exception; }
    private void connect() { job(() -> vpn.connect(), "Туннель запущен. Доступность сервера ещё не проверена."); }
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
        if (busy) return;
        busy = true; render();
        vpn.worker.execute(() -> {
            boolean active = false, available = false, known = false, invalid = false;
            try { active = vpn.isUp(); known = true; } catch (Exception ignored) {}
            try { available = vpn.store.load() != null; } catch (Exception e) { invalid = true; }
            final boolean a = active, p = available, k = known, bad = invalid;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                up = a; hasProfile = p; stateKnown = k; busy = false;
                render();
                if (bad) profile.setText("Профиль недоступен. Импортируй заново.");
            });
        });
    }
    private void render() {
        status.setText(!stateKnown ? "Проверка состояния" : up ? "Туннель активен" : "VPN выключен");
        dot.setText(up ? "◉" : "○"); dot.setTextColor(up ? GREEN : MUTED);
        toggle.setText(up ? "Отключить" : "Подключить");
        toggle.setEnabled(!busy && stateKnown && (up || hasProfile));
        toggle.setAlpha(toggle.isEnabled() ? 1f : .45f);
        profile.setText(hasProfile ? "Профиль сохранён на устройстве" : "Нет сохранённого профиля");
        importButton.setEnabled(!busy && stateKnown && !up);
        importButton.setAlpha(importButton.isEnabled() ? 1f : .45f);
        clearButton.setEnabled(!busy && stateKnown && !up);
        clearButton.setAlpha(clearButton.isEnabled() ? 1f : .45f);
    }
    @Override protected void onResume() { super.onResume(); handler.removeCallbacks(ticker); handler.post(ticker); }
    @Override protected void onPause() { handler.removeCallbacks(ticker); super.onPause(); }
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
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        parent.addView(t, new LinearLayout.LayoutParams(-1, -2)); return t;
    }
    private Button button(LinearLayout parent, String label, int color, int fg) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setTextSize(16); b.setTextColor(fg);
        b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33ffffff), rounded(color, 16), null));
        b.setMinHeight(dp(54)); parent.addView(b, new LinearLayout.LayoutParams(-1, -2)); return b;
    }
    private void gap(LinearLayout p, int n) { View v = new View(this); p.addView(v, new LinearLayout.LayoutParams(1, dp(n))); }
}
