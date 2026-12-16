package ru.btcticker;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.os.Build;
import java.math.BigDecimal;
import java.text.DateFormat;
import java.util.Date;

final class Ticker {
    static final int PERIODIC = 6101, NOW = 6102;
    static final String CHANNEL = "btc_spot_ticker";
    static final int NOTICE = 1;
    static final long INTERVAL = 15 * 60 * 1000L;
    static final long STALE = 45 * 60 * 1000L;
    static final String ENABLED = "enabled", AMOUNT = "amount", LAST = "last", SRC = "source", FAIL = "failed";
    private Ticker() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("ticker", Context.MODE_PRIVATE); }
    static NotificationManager manager(Context c) { return c.getSystemService(NotificationManager.class); }
    static void ensureChannel(Context c) {
        NotificationChannel chan = new NotificationChannel(CHANNEL, "Цена BTC/USD", NotificationManager.IMPORTANCE_DEFAULT);
        chan.setDescription("Курс BTC без звука и вибрации");
        chan.setSound(null, null);
        chan.enableVibration(false);
        chan.setShowBadge(false);
        manager(c).createNotificationChannel(chan);
    }
    static boolean permitted(Context c) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        NotificationChannel chan = manager(c).getNotificationChannel(CHANNEL);
        return manager(c).areNotificationsEnabled() && chan != null && chan.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }
    static boolean enable(Context c) {
        ensureChannel(c);
        if (!permitted(c)) return false;
        prefs(c).edit().putBoolean(ENABLED, true).apply();
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js.getPendingJob(PERIODIC) == null) {
            int result = js.schedule(new JobInfo.Builder(PERIODIC, new ComponentName(c, PriceJob.class))
                    .setPeriodic(INTERVAL).setPersisted(true)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
            if (result != JobScheduler.RESULT_SUCCESS) {
                disable(c);
                return false;
            }
        }
        post(c);
        return true;
    }
    static void refresh(Context c) {
        if (!prefs(c).getBoolean(ENABLED, false)) return;
        c.getSystemService(JobScheduler.class).schedule(
                new JobInfo.Builder(NOW, new ComponentName(c, PriceJob.class))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
    }
    static void disable(Context c) {
        prefs(c).edit().putBoolean(ENABLED, false).apply();
        JobScheduler js = c.getSystemService(JobScheduler.class);
        js.cancel(PERIODIC);
        js.cancel(NOW);
        manager(c).cancel(NOTICE);
    }
    static String foot(Context c) {
        SharedPreferences p = prefs(c);
        long last = p.getLong(LAST, 0);
        if (last == 0) return p.getBoolean(FAIL, false) ? "Не удалось получить цену. Проверь интернет." : "Ожидаю первую котировку…";
        String time = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(last));
        String day = DateFormat.getDateInstance(DateFormat.SHORT).format(new Date(last));
        boolean stale = System.currentTimeMillis() - last >= STALE;
        return p.getString(SRC, "") + " · " + day + ", " + time
            + (stale ? " · устарело" : p.getBoolean(FAIL, false) ? " · нет свежих данных" : "");
    }
    static void post(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean(ENABLED, false) || !permitted(c)) return;
        String raw = p.getString(AMOUNT, null);
        BigDecimal v = raw == null ? null : new BigDecimal(raw);
        String title = v == null ? "BTC/USD" : "BTC/USD  " + Quote.full(v);
        boolean fresh = System.currentTimeMillis() - p.getLong(LAST, 0) < STALE;
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(c, CHANNEL).setContentTitle(title)
                .setContentText(foot(c)).setContentIntent(open).setOngoing(true)
                .setOnlyAlertOnce(true).setShowWhen(false).setVisibility(Notification.VISIBILITY_PRIVATE);
        if (v == null || !fresh) b.setSmallIcon(R.drawable.ic_btc);
        else b.setSmallIcon(priceIcon(Quote.compact(v)));
        manager(c).notify(NOTICE, b.build());
    }
    private static Icon priceIcon(String s) {
        Bitmap pixels = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(pixels);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        paint.setColor(Color.WHITE);
        paint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        paint.setTextSize(66);
        float width = paint.measureText(s);
        if (width > 88) paint.setTextScaleX(88 / width);
        paint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics f = paint.getFontMetrics();
        canvas.drawText(s, 48, 48 - (f.ascent + f.descent) / 2, paint);
        return Icon.createWithBitmap(pixels);
    }
}
