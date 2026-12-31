package com.vpnradar.android;
import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
public class CadPriceTest {
    @Test public void allPlansConvertFromCad() {
        assertEquals(new BigDecimal("179.40"), CadPrice.convert(DevicePlans.monthlyCents(2), new BigDecimal("60"), 2));
        assertEquals(new BigDecimal("242.40"), CadPrice.convert(DevicePlans.monthlyCents(3), new BigDecimal("60"), 2));
        assertEquals(new BigDecimal("304.80"), CadPrice.convert(DevicePlans.monthlyCents(4), new BigDecimal("60"), 2));
        assertEquals(new BigDecimal("394.80"), CadPrice.convert(DevicePlans.monthlyCents(5), new BigDecimal("60"), 2));
    }
    @Test public void fixedRussianPrices() {
        assertEquals(149, DevicePlans.monthlyRubles(2));
        assertEquals(201, DevicePlans.monthlyRubles(3));
        assertEquals(253, DevicePlans.monthlyRubles(4));
        assertEquals(328, DevicePlans.monthlyRubles(5));
        assertEquals(1520, DevicePlans.annualPrice(DevicePlans.monthlyRubles(2)));
        assertEquals(3346, DevicePlans.annualPrice(DevicePlans.monthlyRubles(5)));
    }
    @Test public void annualDiscount() {
        assertEquals(new BigDecimal("30.50"), DevicePlans.annualAmount(new BigDecimal("2.99")).setScale(2, java.math.RoundingMode.HALF_UP));
        assertEquals(2050, DevicePlans.annualPrice(201));
        assertEquals(2581, DevicePlans.annualPrice(253));
    }
    @Test public void currencyDecimals() {
        assertEquals(new BigDecimal("749"), CadPrice.convert(499, new BigDecimal("150"), 0));
        assertEquals(new BigDecimal("4.990"), CadPrice.convert(499, BigDecimal.ONE, 3));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsZeroRate() { CadPrice.convert(499, BigDecimal.ZERO, 2); }
}

