package com.vpnradar.android;

import com.wireguard.config.Config;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

final class Profiles {
    static final int MAX_BYTES = 65536;
    static String read(InputStream input) throws IOException {
        if (input == null) throw new IOException("Missing profile");
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = stream.read(buffer)) != -1) {
                if (output.size() + n > MAX_BYTES) throw new IOException("Profile too large");
                output.write(buffer, 0, n);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
    static Config parse(String text) throws Exception {
        if (text == null || text.trim().isEmpty()) throw new IllegalArgumentException("Empty profile");
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("Profile too large");
        Config config = Config.parse(new ByteArrayInputStream(bytes));
        if (config.getPeers().isEmpty() || config.getInterface().getAddresses().isEmpty())
            throw new IllegalArgumentException("Missing peers or interface address");
        if (config.getPeers().stream().noneMatch(peer -> peer.getEndpoint().isPresent()))
            throw new IllegalArgumentException("Missing endpoint");
        return config;
    }
}
