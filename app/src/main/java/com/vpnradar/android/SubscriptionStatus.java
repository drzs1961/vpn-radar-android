package com.vpnradar.android;

/** Entitlement snapshot; only an authenticated service should supply a paid/trial entitlement. */
final class SubscriptionStatus {
    enum Kind { UNKNOWN, NONE, PAID, TRIAL, EXPIRED }
    private final Kind kind;
    private final long endEpochMillis;

    private SubscriptionStatus(Kind kind, long endEpochMillis) {
        this.kind = kind;
        this.endEpochMillis = endEpochMillis;
    }

    static SubscriptionStatus unknown() { return new SubscriptionStatus(Kind.UNKNOWN, 0); }
    static SubscriptionStatus none() { return new SubscriptionStatus(Kind.NONE, 0); }
    static SubscriptionStatus paidUntil(long end) { return expiring(Kind.PAID, end); }
    static SubscriptionStatus trialUntil(long end) { return expiring(Kind.TRIAL, end); }
    private static SubscriptionStatus expiring(Kind kind, long end) {
        if (end <= 0) throw new IllegalArgumentException("Invalid entitlement expiry");
        return new SubscriptionStatus(kind, end);
    }
    long endEpochMillis() { return endEpochMillis; }
    Kind stateAt(long now) {
        return endEpochMillis > 0 && now >= endEpochMillis ? Kind.EXPIRED : kind;
    }
}
