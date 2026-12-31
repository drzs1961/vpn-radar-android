package com.vpnradar.android;
import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
public class CadPriceTest {
    @Test public void allPlansConvertFromCad() {
        assertEquals(new BigDecimal("299.40"), CadPrice.convert(DevicePlans.monthlyCents(2), new BigDecimal("60"), 2));
        assertEquals(new BigDecimal("404.40"), CadPrice.convert(DevicePlans.monthlyCents(3), new BigDecimal("60"), 2));
        assertEquals(new BigDecimal("508.80"), CadPrice.convert(DevicePlans.monthlyCents(4), new BigDecimal("60"), 2));
        assertEquals(new BigDecimal("658.80"), CadPrice.convert(DevicePlans.monthlyCents(5), new BigDecimal("60"), 2));
    }
    @Test public void currencyDecimals() {
        assertEquals(new BigDecimal("749"), CadPrice.convert(499, new BigDecimal("150"), 0));
        assertEquals(new BigDecimal("4.990"), CadPrice.convert(499, BigDecimal.ONE, 3));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsZeroRate() { CadPrice.convert(499, BigDecimal.ZERO, 2); }
}
