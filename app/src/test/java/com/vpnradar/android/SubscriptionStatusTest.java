package com.vpnradar.android;
import org.junit.Test;
import static org.junit.Assert.*;

public class SubscriptionStatusTest {
    @Test public void unknownAndNoneNeverClaimAnExpiry() {
        assertEquals(SubscriptionStatus.Kind.UNKNOWN, SubscriptionStatus.unknown().stateAt(1000));
        assertEquals(SubscriptionStatus.Kind.NONE, SubscriptionStatus.none().stateAt(1000));
        assertEquals(0, SubscriptionStatus.unknown().endEpochMillis());
    }
    @Test public void paidAndTrialExpireAtTheBoundary() {
        SubscriptionStatus paid = SubscriptionStatus.paidUntil(2000);
        SubscriptionStatus trial = SubscriptionStatus.trialUntil(2000);
        assertEquals(SubscriptionStatus.Kind.PAID, paid.stateAt(1999));
        assertEquals(SubscriptionStatus.Kind.TRIAL, trial.stateAt(1999));
        assertEquals(SubscriptionStatus.Kind.EXPIRED, paid.stateAt(2000));
        assertEquals(SubscriptionStatus.Kind.EXPIRED, trial.stateAt(2001));
        assertEquals(2000, trial.endEpochMillis());
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsMissingExpiry() {
        SubscriptionStatus.paidUntil(0);
    }
}
