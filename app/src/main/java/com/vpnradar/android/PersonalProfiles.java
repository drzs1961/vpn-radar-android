package com.vpnradar.android;

import com.wireguard.crypto.KeyPair;

/** Only public server parameters are shipped; every device generates its own secret locally. */
final class PersonalProfiles {
    static final String ENDPOINT = "95.142.32.211:51820";
    static final String SERVER_PUBLIC_KEY = "uq11TZUw0nEJjar1dt3xyVdrQwJAwJcHhVAIj1V1RnA=";

    static String create() throws Exception {
        KeyPair pair = new KeyPair();
        String config = "[Interface]\nPrivateKey = " + pair.getPrivateKey().toBase64()
            + "\nAddress = 10.77.0.2/32, fd77:77:77::2/128\nDNS = 1.1.1.1\n"
            + "[Peer]\nPublicKey = " + SERVER_PUBLIC_KEY
            + "\nEndpoint = " + ENDPOINT + "\nAllowedIPs = 0.0.0.0/0, ::/0\nPersistentKeepalive = 25\n";
        Profiles.parse(config);
        return config;
    }

    static String publicKey(String profile) throws Exception {
        return Profiles.parse(profile).getInterface().getKeyPair().getPublicKey().toBase64();
    }
}
