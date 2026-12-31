package com.vpnradar.android;

final class DevicePlans {
    static final int BASE_CENTS = 299;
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
        // Round only the final total, half up, in integer cents.
        int percent = 100 + 35 * Math.min(2, slots - 2) + (slots == 5 ? 50 : 0);
        return (BASE_CENTS * percent + 50) / 100;
    }
    static boolean canAdd(int slots, int devices, int phones, boolean phone) {
        return devices >= 0 && phones >= 0 && phones <= devices && devices < slots
                && phones + (phone ? 1 : 0) <= phoneLimit(slots);
    }
}
