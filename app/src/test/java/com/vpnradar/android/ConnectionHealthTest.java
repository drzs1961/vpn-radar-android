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
    @Test public void retryIsBounded() {
        assertEquals(2000L,ConnectionHealth.retryDelay(0));
        assertEquals(4000L,ConnectionHealth.retryDelay(1));
        assertEquals(60000L,ConnectionHealth.retryDelay(100));
    }
}
