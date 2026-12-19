package io.github.stardust.myvodafone;

import io.github.stardust.myvodafone.data.Account;

/**
 * Debug-only fixtures: lets the screens be exercised on an emulator without a real account.
 * This file is in the debug source set, so none of it exists in a release build.
 */
public final class DemoData {
    private DemoData() {
    }

    public static boolean enabled() {
        return true;
    }

    public static Account account() {
        return new Account("حساب تجريبي", "01X XXX XXXX", "فليكس 70", "فليكس", 2849, 2850,
                "20 يناير 2027", 26, "5.0", "جنيه");
    }
}
