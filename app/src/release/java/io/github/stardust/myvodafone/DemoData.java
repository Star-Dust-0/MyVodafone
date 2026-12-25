package io.github.stardust.myvodafone;

import io.github.stardust.myvodafone.domain.model.AccountSnapshot;

/** Release builds carry no fixtures and no sample figures at all. */
public final class DemoData {
    private DemoData() {
    }

    public static boolean enabled() {
        return false;
    }

    public static AccountSnapshot account() {
        return null;
    }

    public static void useVariant(String name) {
        // Release builds have no fixtures to choose between.
    }
}
