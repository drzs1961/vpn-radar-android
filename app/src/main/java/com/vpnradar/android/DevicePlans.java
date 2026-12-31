package com.vpnradar.android;

final class DevicePlans {
    static final int BASE_CENTS = 299;
    static final int RU_BASE_RUBLES = 149;
    static final int MAX_SLOTS = 5;
    static int phoneLimit(int slots) {
        switch (slots) {
            case 2: case 3: return 1;
            case 4: return 2;
            case 5: return 3;
            default: throw new IllegalArgumentException("Unsupported plan");
        }
    }
    static int monthlyCents(int slots) {
        phoneLimit(slots);
        return priced(BASE_CENTS, slots);
    }
    static int monthlyRubles(int slots) {
        return priced(RU_BASE_RUBLES, slots);
    }
    private static int priced(int base, int slots) {
        phoneLimit(slots);
        int percent = 100 + 35 * Math.min(2, slots - 2) + (slots == 5 ? 50 : 0);
        return (base * percent + 50) / 100;
    }
    static int annualPrice(int monthly) {
        if (monthly < 0) throw new IllegalArgumentException("Invalid price");
        return annualAmount(java.math.BigDecimal.valueOf(monthly)).setScale(0, java.math.RoundingMode.HALF_UP).intValueExact();
    }
    static java.math.BigDecimal annualAmount(java.math.BigDecimal monthly) {
        return monthly.multiply(java.math.BigDecimal.valueOf(12)).multiply(new java.math.BigDecimal("0.85"));
    }
    static boolean canAdd(int slots, int devices, int phones, boolean phone) {
        return devices >= 0 && phones >= 0 && phones <= devices && devices < slots
                && phones + (phone ? 1 : 0) <= phoneLimit(slots);
    }
}

