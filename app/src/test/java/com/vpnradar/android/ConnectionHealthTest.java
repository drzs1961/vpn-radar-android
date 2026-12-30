package com.vpnradar.android;
import org.junit.Test;
import static org.junit.Assert.*;
public class ConnectionHealthTest {
    @Test public void states() {
        assertEquals(ConnectionHealth.State.OFF, ConnectionHealth.assess(false,false,false,0,false));
        assertEquals(ConnectionHealth.State.CONNECTING, ConnectionHealth.assess(true,true,false,1000,false));
        assertEquals(ConnectionHealth.State.CONNECTED, ConnectionHealth.assess(true,true,true,1000,false));
        assertEquals(ConnectionHealth.State.LOST, ConnectionHealth.assess(true,false,false,1000,true));
        assertEquals(ConnectionHealth.State.LOST, ConnectionHealth.assess(true,true,false,40000,false));
        assertEquals(ConnectionHealth.State.LOST, ConnectionHealth.assess(true,true,false,1000,true));
    }
    @Test public void retryRequiresUserIntentConsentNetworkForegroundAndDeadline() {
        assertTrue(ConnectionHealth.canRetry(true,true,true,true,2000,2000));
        assertFalse(ConnectionHealth.canRetry(false,true,true,true,2000,2000));
        assertFalse(ConnectionHealth.canRetry(true,false,true,true,2000,2000));
        assertFalse(ConnectionHealth.canRetry(true,true,false,true,2000,2000));
        assertFalse(ConnectionHealth.canRetry(true,true,true,false,2000,2000));
        assertFalse(ConnectionHealth.canRetry(true,true,true,true,1999,2000));
    }
    @Test public void diagnosticReasons() {
        assertEquals(ConnectionHealth.Reason.PERMISSION_REQUIRED, ConnectionHealth.retryReason(false,true,true));
        assertEquals(ConnectionHealth.Reason.NO_NETWORK, ConnectionHealth.retryReason(true,false,true));
        assertEquals(ConnectionHealth.Reason.WAITING_FOR_FOREGROUND, ConnectionHealth.retryReason(true,true,false));
        assertEquals(ConnectionHealth.Reason.RETRY_PENDING, ConnectionHealth.retryReason(true,true,true));
        assertEquals(ConnectionHealth.Reason.PEER_VERIFIED, ConnectionHealth.peerReason(true,true,ConnectionHealth.State.CONNECTED));
        assertEquals(ConnectionHealth.Reason.NO_NETWORK, ConnectionHealth.peerReason(false,true,ConnectionHealth.State.LOST));
        assertEquals(ConnectionHealth.Reason.PEER_UNCONFIRMED, ConnectionHealth.peerReason(true,false,ConnectionHealth.State.LOST));
    }
    @Test public void retryIsBounded() {
        assertEquals(2000L,ConnectionHealth.retryDelay(0));
        assertEquals(4000L,ConnectionHealth.retryDelay(1));
        assertEquals(60000L,ConnectionHealth.retryDelay(100));
    }
}
