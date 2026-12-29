package com.vpnradar.android;
import org.junit.Test;
import static org.junit.Assert.*;
public class DevicePlansTest {
    @Test public void pricesAndQuotas() {
        assertArrayEquals(new int[]{499,674,848,1098}, new int[]{
            DevicePlans.monthlyCents(2), DevicePlans.monthlyCents(3),
            DevicePlans.monthlyCents(4), DevicePlans.monthlyCents(5)});
        assertArrayEquals(new int[]{1,1,2,3},new int[]{
            DevicePlans.phoneLimit(2), DevicePlans.phoneLimit(3), DevicePlans.phoneLimit(4), DevicePlans.phoneLimit(5)});
        assertFalse(DevicePlans.canAdd(3,1,1,true));
        assertTrue(DevicePlans.canAdd(3,1,1,false));
        assertTrue(DevicePlans.canAdd(5,4,2,true));
        assertFalse(DevicePlans.canAdd(5,5,2,false));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsUnknownPlan() { DevicePlans.monthlyCents(6); }
}
