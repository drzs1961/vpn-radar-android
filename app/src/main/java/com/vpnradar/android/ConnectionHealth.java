package com.vpnradar.android;

/** State based on user intent and authenticated peer activity, not just the TUN interface. */
final class ConnectionHealth {
    enum State { OFF, CONNECTING, CONNECTED, LOST }
    enum Reason { OFF, WAITING_FOR_PEER, PEER_VERIFIED, PEER_UNCONFIRMED,
        NO_NETWORK, PERMISSION_REQUIRED, WAITING_FOR_FOREGROUND, RETRY_PENDING, BACKEND_ERROR }

    static boolean canRetry(boolean wanted, boolean consent, boolean network, boolean foreground,
                            long now, long retryAt) {
        return wanted && consent && network && foreground && now >= retryAt;
    }

    static Reason retryReason(boolean consent, boolean network, boolean foreground) {
        if (!consent) return Reason.PERMISSION_REQUIRED;
        if (!network) return Reason.NO_NETWORK;
        if (!foreground) return Reason.WAITING_FOR_FOREGROUND;
        return Reason.RETRY_PENDING;
    }

    static Reason peerReason(boolean network, boolean peer, State state) {
        if (!network) return Reason.NO_NETWORK;
        if (peer && state == State.CONNECTED) return Reason.PEER_VERIFIED;
        return state == State.CONNECTING ? Reason.WAITING_FOR_PEER : Reason.PEER_UNCONFIRMED;
    }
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
