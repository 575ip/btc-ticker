package ru.btcticker;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public final class PriceJob extends JobService {
    private static final ExecutorService IO = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SparseArray<JobParameters> current = new SparseArray<>();
    @Override public boolean onStartJob(JobParameters p) {
        if (!Ticker.prefs(this).getBoolean(Ticker.ENABLED, false) || !Ticker.permitted(this)) return false;
        current.put(p.getJobId(), p);
        IO.execute(() -> {
            Quote q;
            try { q = coinbase(); }
            catch (Exception first) {
                try { q = kraken(); }
                catch (Exception second) { q = null; }
            }
            final Quote result = q;
            main.post(() -> finish(p, result));
        });
        return true;
    }
    private void finish(JobParameters p, Quote q) {
        int id = p.getJobId();
        if (current.get(id) != p) return;
        current.remove(id);
        SharedPreferences state = Ticker.prefs(this);
        if (state.getBoolean(Ticker.ENABLED, false)) {
            SharedPreferences.Editor edit = state.edit().putBoolean(Ticker.FAIL, q == null);
            if (q != null) edit.putString(Ticker.AMOUNT, q.amount.toPlainString())
                .putString(Ticker.SRC, q.source).putLong(Ticker.LAST, System.currentTimeMillis());
            edit.apply();
            Ticker.post(this);
        }
        jobFinished(p, false);
    }
    @Override public boolean onStopJob(JobParameters p) {
        if (current.get(p.getJobId()) == p) current.remove(p.getJobId());
        return Ticker.prefs(this).getBoolean(Ticker.ENABLED, false);
    }
    static Quote coinbase() throws Exception {
        JSONObject data = get("https://api.coinbase.com/v2/prices/BTC-USD/spot").getJSONObject("data");
        if (!"USD".equals(data.getString("currency")) || !"BTC".equals(data.getString("base"))) throw new IllegalStateException("Unexpected currency");
        return new Quote(new BigDecimal(data.getString("amount")), "Coinbase");
    }
    static Quote kraken() throws Exception {
        JSONObject payload = get("https://api.kraken.com/0/public/Ticker?pair=XBTUSD");
        if (payload.getJSONArray("error").length() != 0) throw new IllegalStateException("Kraken returned an error");
        JSONObject pairs = payload.getJSONObject("result");
        Iterator<String> keys = pairs.keys();
        if (!keys.hasNext()) throw new IllegalStateException("Missing BTC quote");
        String pair = keys.next();
        if (!"XXBTZUSD".equals(pair) && !"XBTUSD".equals(pair) && !"BTCUSD".equals(pair)) throw new IllegalStateException("Unexpected currency");
        return new Quote(new BigDecimal(pairs.getJSONObject(pair).getJSONArray("c").getString(0)), "Kraken");
    }
    private static JSONObject get(String address) throws Exception {
        HttpsURLConnection http = (HttpsURLConnection) new URL(address).openConnection();
        http.setConnectTimeout(6000);
        http.setReadTimeout(6000);
        http.setInstanceFollowRedirects(false);
        http.setRequestProperty("Accept", "application/json");
        try {
            if (http.getResponseCode() != 200) throw new IllegalStateException("Unavailable quote");
            try (InputStream input = http.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] buf = new byte[2048];
                int n;
                while ((n = input.read(buf)) != -1) {
                    if (bytes.size() + n > 65536) throw new IllegalStateException("Response too large");
                    bytes.write(buf, 0, n);
                }
                return new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally { http.disconnect(); }
    }
}
