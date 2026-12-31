package com.vpnradar.android;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;

final class CadRates {
    private static final String ENDPOINT = "https://open.er-api.com/v6/latest/CAD";
    private static final long DAY = 86400L;
    private static final long MAX_AGE = 7L * DAY;
    private final SharedPreferences prefs;
    CadRates(Context context) { prefs = context.getSharedPreferences("cad_fx_v1", Context.MODE_PRIVATE); }
    static final class Quote {
        final BigDecimal rate;
        final long updated, next;
        Quote(BigDecimal rate, long updated, long next) {
            this.rate = rate; this.updated = updated; this.next = next;
        }
        boolean isFresh() { return System.currentTimeMillis() / 1000L < next; }
    }
    Quote cached(String currency) {
        try { return parse(prefs.getString("response", ""), currency); }
        catch (Exception e) { return null; }
    }
    private static Quote parse(String body, String currency) throws Exception {
        JSONObject data = new JSONObject(body);
        if (!"success".equals(data.getString("result")) || !"CAD".equals(data.getString("base_code")))
            throw new IllegalArgumentException("Unexpected FX response");
        long updated = data.getLong("time_last_update_unix");
        long next = data.getLong("time_next_update_unix");
        long now = System.currentTimeMillis() / 1000L;
        if (updated <= 0 || updated > now + 3600 || now - updated > MAX_AGE || next <= updated || next > updated + 2 * DAY)
            throw new IllegalArgumentException("Invalid FX date");
        BigDecimal rate = new BigDecimal(data.getJSONObject("rates").getString(currency));
        if (rate.signum() <= 0 || rate.compareTo(new BigDecimal("1000000000")) > 0)
            throw new IllegalArgumentException("Invalid FX rate");
        return new Quote(rate, updated, next);
    }
    Quote get(String currency) {
        Quote previous = cached(currency);
        if (previous != null && previous.isFresh()) return previous;
        long now = System.currentTimeMillis() / 1000L;
        long attempt = prefs.getLong("attempt", 0);
        if (attempt <= now && now - attempt < 3600) return previous;
        prefs.edit().putLong("attempt", now).apply();
        HttpsURLConnection connection = null;
        try {
            connection = (HttpsURLConnection) new URL(ENDPOINT).openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");
            if (connection.getResponseCode() != 200) return previous;
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[4096];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    if (bytes.size() + n > 65536) return previous;
                    bytes.write(buffer, 0, n);
                }
            }
            String body = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
            Quote quote = parse(body, currency);
            prefs.edit().putString("response", body).apply();
            return quote;
        } catch (Exception e) { return previous; }
        finally { if (connection != null) connection.disconnect(); }
    }
}
