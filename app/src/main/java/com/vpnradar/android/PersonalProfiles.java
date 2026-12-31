package com.vpnradar.android;

import com.wireguard.crypto.KeyPair;

/** Only public server parameters are shipped; every device generates its own secret locally. */
final class PersonalProfiles {
    static final String ENDPOINT = "95.142.32.211:51820";
    static final String SERVER_PUBLIC_KEY = "uq11TZUw0nEJjar1dt3xyVdrQwJAwJcHhVAIj1V1RnA=";

    static String create() throws Exception {
        KeyPair pair = new KeyPair();
        // The parallel test has a separate candidate IP; administrator must confirm availability and register its public key before connecting.
        String address = BuildConfig.PARALLEL_TEST ? "10.77.0.250/32, fd77:77:77::fa/128" : "10.77.0.2/32, fd77:77:77::2/128";
        String config = "[Interface]\nPrivateKey = " + pair.getPrivateKey().toBase64()
            + "\nAddress = " + address + "\nDNS = 1.1.1.1\n"
            + "[Peer]\nPublicKey = " + SERVER_PUBLIC_KEY
            + "\nEndpoint = " + ENDPOINT + "\nAllowedIPs = 0.0.0.0/0, ::/0\nPersistentKeepalive = 25\n";
        Profiles.parse(config);
        return config;
    }

    static String withEnrollment(String current, org.json.JSONObject response) throws Exception {
        if (!"active".equals(response.getString("state"))
            || response.getLong("entitlement_expires") <= System.currentTimeMillis()/1000L)
            throw new IllegalArgumentException("Inactive enrollment");
        org.json.JSONArray addresses = response.getJSONArray("addresses");
        if (addresses.length()!=2) throw new IllegalArgumentException("Invalid addresses");
        String v4 = addresses.getString(0), v6 = addresses.getString(1);
        // Only this isolated test address pool is accepted.
        if (!v4.matches("10\\.78\\.0\\.([2-9]|[1-9][0-9]|1[0-9]{2}|2[0-4][0-9]|25[0-4])/32")
            || !v6.matches("fd77:78::[0-9a-f]{1,2}/128"))
            throw new IllegalArgumentException("Unexpected test address");
        int host = Integer.parseInt(v4.substring(v4.lastIndexOf('.')+1,v4.indexOf('/')));
        int host6 = Integer.parseInt(v6.substring("fd77:78::".length(),v6.indexOf('/')),16);
        if (host != host6) throw new IllegalArgumentException("Address mismatch");
        String serverKey = response.getString("server_public_key");
        String endpoint = response.getString("endpoint");
        if (!serverKey.matches("[A-Za-z0-9+/]{43}=") || !endpoint.matches("[A-Za-z0-9.-]+:[0-9]{1,5}")
            || ENDPOINT.equals(endpoint) || SERVER_PUBLIC_KEY.equals(serverKey))
            throw new IllegalArgumentException("Unexpected test server");
        String privateKey = Profiles.parse(current).getInterface().getKeyPair().getPrivateKey().toBase64();
        String config = "[Interface]\nPrivateKey = " + privateKey + "\nAddress = " + v4 + ", " + v6
            + "\nDNS = 1.1.1.1\n[Peer]\nPublicKey = " + serverKey + "\nEndpoint = " + endpoint
            + "\nAllowedIPs = 0.0.0.0/0, ::/0\nPersistentKeepalive = 25\n";
        Profiles.parse(config);
        return config;
    }

    static String publicKey(String profile) throws Exception {
        return Profiles.parse(profile).getInterface().getKeyPair().getPublicKey().toBase64();
    }
}

