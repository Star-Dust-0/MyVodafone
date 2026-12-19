package io.github.stardust.myvodafone;

import java.util.ArrayList;
import java.util.List;

import io.github.stardust.myvodafone.data.Account;
import io.github.stardust.myvodafone.data.UsageBucket;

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
        List<UsageBucket> buckets = new ArrayList<>();
        buckets.add(new UsageBucket("FLEX", "فليكسات", "فليكس", 2849, 2850, 1, "20 يناير 2027", 26));
        buckets.add(new UsageBucket("MI", "الإنترنت", "ميجابايت", 15360, 20480, 5120, "20 يناير 2027", 26));
        buckets.add(new UsageBucket("VOICE", "الدقائق", "دقيقة", 420, 500, 80, "20 يناير 2027", 26));
        return new Account("حساب تجريبي", "01X XXX XXXX", "فليكس 70", "5.0", "جنيه", buckets,
                System.currentTimeMillis());
    }
}
