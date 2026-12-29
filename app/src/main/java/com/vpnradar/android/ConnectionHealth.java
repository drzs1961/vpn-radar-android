package com.vpnradar.android;

/** State based on user intent and authenticated peer activity, not just the TUN interface. */
final class ConnectionHealth {
    enum State { OFF, CONNECTING, CONNECTED, LOST }
    static State assess(boolean wanted, boolean up, boolean activePeer, long elapsedMs, boolean previouslyVerified) {
        if (!wanted && !up) return State.OFF;
        if (up && activePeer) return State.CONNECTED;
        if (up && !previouslyVerified && elapsedMs < 35000) return State.CONNECTING;
        return State.LOST;
    }
    static long retryDelay(int failures) {
        return Math.min(60000L, 2000L << Math.min(5, Math.max(0, failures)));
    }
}
