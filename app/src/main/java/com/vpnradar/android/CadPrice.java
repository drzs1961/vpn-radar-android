package com.vpnradar.android;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class CadPrice {
    private CadPrice() {}
    static BigDecimal convert(int cadCents, BigDecimal rate, int fractionDigits) {
        if (cadCents < 0 || rate == null || rate.signum() <= 0 || fractionDigits < 0 || fractionDigits > 4)
            throw new IllegalArgumentException("Invalid price or currency rate");
        return BigDecimal.valueOf(cadCents, 2).multiply(rate).setScale(fractionDigits, RoundingMode.HALF_UP);
    }
}
