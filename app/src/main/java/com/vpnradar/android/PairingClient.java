package com.vpnradar.android;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** HTTPS-only short-code issuance; never sends a private key or uses a code as auth. */
final class PairingClient {
    static final class Code {
        final String value;
        final long expires;
        Code(String value, long expires) { this.value = value; this.expires = expires; }
    }
    static Code request(String endpoint, String publicKey) throws Exception {
        JSONObject j = post(endpoint, new JSONObject().put("public_key",publicKey));
        return parseCode(j);
    }
    static JSONObject enroll(String endpoint, String publicKey, String kind, String token) throws Exception {
        URL url = new URL(endpoint);
        if (!"/v2/enroll".equals(url.getPath())) throw new IllegalArgumentException("Expected v2 endpoint");
        return post(endpoint, new JSONObject().put("public_key",publicKey).put("kind",kind).put("token",token));
    }
    private static JSONObject post(String endpoint, JSONObject request) throws Exception {
        URL url = new URL(endpoint);
        if (!"https".equals(url.getProtocol()) || url.getUserInfo() != null
                || url.getQuery() != null || url.getRef() != null)
            throw new IllegalArgumentException("Invalid pairing HTTPS endpoint");
        HttpsURLConnection c = (HttpsURLConnection) url.openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setInstanceFollowRedirects(false);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Accept", "application/json");
        byte[] body = request.toString().getBytes(StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(body.length);
        try {
            try (java.io.OutputStream out = c.getOutputStream()) { out.write(body); }
            if (c.getResponseCode() != 200) throw new IllegalStateException("Pairing rejected");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream input = c.getInputStream()) {
                byte[] buffer = new byte[1024];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    if (bytes.size() + n > 4096) throw new IllegalStateException("Response too large");
                    bytes.write(buffer, 0, n);
                }
            }
            return new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
        } finally { c.disconnect(); }
    }
    static Code parseCode(JSONObject j) throws Exception {
            String code = j.getString("code");
            long expires = j.getLong("expires");
            long now = System.currentTimeMillis() / 1000L;
            if (!code.matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}") || expires <= now || expires > now + 660)
                throw new IllegalStateException("Invalid or expired code");
            return new Code(code, expires);
    }
}

