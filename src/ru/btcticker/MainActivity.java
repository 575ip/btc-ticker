package ru.btcticker;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.math.BigDecimal;

public final class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 51;
    private static final int ACCENT = 0xffFFBE68, INK = 0xffEDF3FC, BODY = 0xffAEBBCE, BG = 0xff10151D, CARD = 0xff1D2634;
    private TextView price, updated, state;
    private Button toggle, refresh;
    private SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener observer = (p, key) -> render();
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Ticker.ensureChannel(this);
        prefs = Ticker.prefs(this);
        getWindow().getDecorView().setBackgroundColor(BG);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        scroll.setOnApplyWindowInsetsListener((v, wi) -> {
            v.setPadding(0, wi.getSystemWindowInsetTop(), 0, wi.getSystemWindowInsetBottom());
            return wi.consumeSystemWindowInsets();
        });
        LinearLayout root = column();
        root.setPadding(dp(24), dp(28), dp(24), dp(26));
        scroll.addView(root);
        setContentView(scroll);

        root.addView(label("₿   BTC В СТРОКЕ", 14, ACCENT, true));
        gap(root, 12);
        root.addView(label("Курс биткоина", 30, INK, true));
        gap(root, 8);
        root.addView(label("Индикатор BTC/USD для строки состояния Android", 16, BODY, false));
        gap(root, 22);

        LinearLayout panel = column();
        panel.setBackground(fill(CARD, 20));
        panel.setPadding(dp(18), dp(18), dp(18), dp(18));
        root.addView(panel, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(label("BTC / USD", 14, ACCENT, true));
        gap(panel, 6);
        price = label("—", 36, INK, true);
        panel.addView(price);
        updated = label("", 14, BODY, false);
        panel.addView(updated);
        gap(root, 18);

        toggle = button("Включить индикатор", ACCENT, BG);
        toggle.setOnClickListener(v -> {
            if (prefs.getBoolean(Ticker.ENABLED, false)) {
                Ticker.disable(this);
                render();
            } else turnOn();
        });
        root.addView(toggle);
        gap(root, 9);
        refresh = button("Обновить сейчас", CARD, INK);
        refresh.setOnClickListener(v -> {
            if (!Ticker.permitted(this)) {
                openNotificationSettings();
                return;
            }
            Ticker.refresh(this);
            Toast.makeText(this, "Запрос отправлен Android", Toast.LENGTH_SHORT).show();
        });
        root.addView(refresh);
        gap(root, 16);

        state = label("", 15, INK, true);
        root.addView(state);
        gap(root, 10);
        root.addView(label("В верхней строке курс округлён: 96k ≈ 96 000 USD. Точная цена и время обновления видны в шторке. Android планирует фоновые обновления примерно раз в 15 минут; экономия батареи может их задержать.", 15, BODY, false));
        gap(root, 14);
        root.addView(label("На некоторых версиях HyperOS система может уменьшать, заменять или скрывать значок. В этом случае проверь показ значков в строке состояния и открой шторку для полной цены.", 15, BODY, false));
        gap(root, 12);
        Button settings = button("Настройки уведомлений", CARD, INK);
        settings.setOnClickListener(v -> openNotificationSettings());
        root.addView(settings);
        render();
    }
    private void turnOn() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
            return;
        }
        if (!Ticker.permitted(this)) {
            openNotificationSettings();
            return;
        }
        startTicker();
    }
    private void startTicker() {
        if (Ticker.enable(this)) Ticker.refresh(this);
        else Toast.makeText(this, "Не удалось запланировать обновление", Toast.LENGTH_LONG).show();
        render();
    }
    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != REQUEST_NOTIFICATIONS) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startTicker();
        else if (!shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) openNotificationSettings();
        else render();
    }
    private void openNotificationSettings() {
        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }
    private void render() {
        if (price == null || state == null) return;
        boolean on = prefs.getBoolean(Ticker.ENABLED, false);
        String raw = prefs.getString(Ticker.AMOUNT, null);
        price.setText(raw == null ? "—" : Quote.full(new BigDecimal(raw)));
        updated.setText(!on && raw == null ? "Обновление выключено" : Ticker.foot(this));
        toggle.setText(on ? "Выключить индикатор" : "Включить индикатор");
        refresh.setEnabled(on);
        refresh.setAlpha(on ? 1f : .45f);
        state.setText(on && Ticker.permitted(this) ? "Индикатор включён"
                : on ? "Уведомления отключены в Android" : "Индикатор выключен");
    }
    @Override protected void onStart() {
        super.onStart();
        prefs.registerOnSharedPreferenceChangeListener(observer);
        if (prefs.getBoolean(Ticker.ENABLED, false) && Ticker.permitted(this)) {
            Ticker.enable(this);
            if (System.currentTimeMillis() - prefs.getLong(Ticker.LAST, 0) >= Ticker.INTERVAL) Ticker.refresh(this);
        }
        render();
    }
    @Override protected void onStop() {
        prefs.unregisterOnSharedPreferenceChangeListener(observer);
        super.onStop();
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private TextView label(String words, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(words); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private GradientDrawable fill(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private Button button(String text, int color, int ink) {
        Button b = new Button(this);
        b.setAllCaps(false); b.setText(text); b.setTextSize(15); b.setTextColor(ink);
        b.setGravity(Gravity.CENTER); b.setPadding(dp(16), 0, dp(16), 0);
        b.setMinHeight(dp(50)); b.setMinimumHeight(dp(50));
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33FFFFFF), fill(color, 14), null));
        b.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return b;
    }
    private void gap(LinearLayout l, int dp) { l.addView(new View(this), new LinearLayout.LayoutParams(1, dp(dp))); }
}
