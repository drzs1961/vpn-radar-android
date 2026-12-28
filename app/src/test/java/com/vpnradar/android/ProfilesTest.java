package com.vpnradar.android;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import static org.junit.Assert.*;

public class ProfilesTest {
    @Test public void acceptsSampleConfig() throws Exception {
        // Synthetic test-only keys. Never deploy these to a server.
        String cfg = "[Interface]\nPrivateKey = AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=\nAddress = 10.77.0.2/32\n"
            + "[Peer]\nPublicKey = AgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI=\nEndpoint = 192.0.2.1:51820\nAllowedIPs = 0.0.0.0/0, ::/0\n";
        assertEquals(1, Profiles.parse(cfg).getPeers().size());
    }
    @Test public void rejectsEmpty() {
        assertThrows(IllegalArgumentException.class, () -> Profiles.parse(""));
    }
    @Test public void rejectsTooLarge() {
        assertThrows(java.io.IOException.class, () -> Profiles.read(new ByteArrayInputStream(new byte[Profiles.MAX_BYTES+1])));
    }
    @Test public void readsUtf8() throws Exception {
        assertEquals("тест", Profiles.read(new ByteArrayInputStream("тест".getBytes(java.nio.charset.StandardCharsets.UTF_8))));
    }
    @Test public void rejectsInvalidConfig() {
        assertThrows(Exception.class, () -> Profiles.parse("[Interface]\nPrivateKey = bad"));
    }
}
