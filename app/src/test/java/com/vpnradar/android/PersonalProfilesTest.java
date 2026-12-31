package com.vpnradar.android;

import org.junit.Test;
import com.wireguard.config.Config;
import static org.junit.Assert.*;

public class PersonalProfilesTest {
    @Test public void makesValidIndependentDeviceKeys() throws Exception {
        String first = PersonalProfiles.create();
        String second = PersonalProfiles.create();
        Config config = Profiles.parse(first);
        assertEquals(1, config.getPeers().size());
        assertEquals(2, config.getInterface().getAddresses().size());
        String key = PersonalProfiles.publicKey(first);
        assertEquals(44, key.length());
        assertNotEquals(key, PersonalProfiles.publicKey(second));
        assertEquals(key, PersonalProfiles.publicKey(first));
        assertEquals(PersonalProfiles.SERVER_PUBLIC_KEY, config.getPeers().get(0).getPublicKey().toBase64());
        assertTrue(first.contains("Endpoint = " + PersonalProfiles.ENDPOINT));
        assertTrue(first.contains(BuildConfig.PARALLEL_TEST
            ? "Address = 10.77.0.250/32, fd77:77:77::fa/128"
            : "Address = 10.77.0.2/32, fd77:77:77::2/128"));
        assertTrue(first.contains("AllowedIPs = 0.0.0.0/0, ::/0"));
        assertTrue(first.contains("PersistentKeepalive = 25"));
        assertFalse(first.contains("PrivateKey = " + key));
    }
}
