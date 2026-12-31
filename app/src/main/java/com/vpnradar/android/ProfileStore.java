package com.vpnradar.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;

final class ProfileStore {
    private static final String ALIAS = "vpn_radar_profile_v1";
    private final SharedPreferences prefs;
    ProfileStore(Context context) {
        prefs = context.getSharedPreferences("encrypted_profile", Context.MODE_PRIVATE);
    }
    private SecretKey key(boolean create) throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        SecretKey existing = (SecretKey) ks.getKey(ALIAS, null);
        if (existing != null || !create) return existing;
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build());
        return kg.generateKey();
    }
    boolean isPersonal() { return prefs.getBoolean("personal", false); }
    void save(String profile) throws Exception { save(profile, false); }
    void savePersonal(String profile) throws Exception { save(profile, true); }
    private void save(String profile, boolean personal) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] cipherText = cipher.doFinal(profile.getBytes(StandardCharsets.UTF_8));
        if (!prefs.edit().putString("iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
            .putString("data", Base64.encodeToString(cipherText, Base64.NO_WRAP)).putBoolean("personal", personal).commit())
            throw new IllegalStateException("Profile save failed");
    }
    String load() throws Exception {
        String data = prefs.getString("data", null);
        if (data == null) return null;
        SecretKey k = key(false);
        if (k == null) throw new IllegalStateException("Profile key unavailable");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(128,
            Base64.decode(prefs.getString("iv", ""), Base64.DEFAULT)));
        return new String(cipher.doFinal(Base64.decode(data, Base64.DEFAULT)), StandardCharsets.UTF_8);
    }
    String enrollmentToken(String publicKey) throws Exception {
        String data = prefs.getString("enrollment_data", null);
        if (data != null) {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128,
                Base64.decode(prefs.getString("enrollment_iv", ""), Base64.DEFAULT)));
            org.json.JSONObject value = new org.json.JSONObject(new String(c.doFinal(
                Base64.decode(data, Base64.DEFAULT)), StandardCharsets.UTF_8));
            if (publicKey.equals(value.getString("key"))) return value.getString("token");
        }
        byte[] random = new byte[32];
        new java.security.SecureRandom().nextBytes(random);
        String token = Base64.encodeToString(random, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] encrypted = c.doFinal(new org.json.JSONObject().put("key",publicKey)
            .put("token",token).toString().getBytes(StandardCharsets.UTF_8));
        if (!prefs.edit().putString("enrollment_data",Base64.encodeToString(encrypted,Base64.NO_WRAP))
            .putString("enrollment_iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP)).commit())
            throw new IllegalStateException("Enrollment token save failed");
        return token;
    }
    void resetEnrollmentToken() {
        if (!prefs.edit().remove("enrollment_data").remove("enrollment_iv").commit())
            throw new IllegalStateException("Enrollment reset failed");
    }
    void clear() throws Exception {
        if (!prefs.edit().clear().commit()) throw new IllegalStateException("Profile delete failed");
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        ks.deleteEntry(ALIAS);
    }
}

