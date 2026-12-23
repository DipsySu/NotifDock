package io.github.dipsysu.notifdock;

import java.util.Objects;

public final class RulesTest {
    private static int failures;

    private static void same(Object expected, Object actual, String what) {
        if (Objects.equals(expected, actual)) return;
        failures++;
        System.err.println("FAIL " + what + ": expected " + expected + ", got " + actual);
    }

    public static void main(String[] args) {
        int on = Rules.ONGOING;
        same("a.b", Rules.target("a.b", 1, "c", on, false, false), "ongoing app");
        same("a.b", Rules.target("a.b", 1, "c", Rules.FOREGROUND_SERVICE, false, false), "foreground service");
        same(null, Rules.target("a.b", 1, "c", 0, false, false), "ordinary notification");
        same(null, Rules.target("a.b", 1, "c", on, false, true), "media or call");
        same(null, Rules.target("a.b", 0, "c", on | Rules.GROUP_SUMMARY, true, false), "summary with children");
        same("a.b", Rules.target("a.b", 0, "c", on | Rules.GROUP_SUMMARY, false, false), "lone summary");
        same(null, Rules.target("android", 0, "lsposed_status",
                on | Rules.GROUP_SUMMARY | Rules.AUTOGROUP_SUMMARY, false, false), "autogroup summary");
        same(Contract.USB, Rules.target("com.android.systemui", 10004, "INS", on, false, false), "ColorOS USB debugging");
        same(Contract.USB, Rules.target("com.android.systemui", 10005, "INS", on, false, false), "ColorOS USB mode");
        same(null, Rules.target("com.android.systemui", 7, "INS", on, false, false), "other SystemUI notice");
        same(Contract.USB, Rules.target("android", 32, "USB", on, false, false), "AOSP USB");
        same(Contract.LSPOSED, Rules.target("android", 2000, "lsposed_status", on, false, false), "LSPosed status");
        same(null, Rules.target("android", 2001, "lsposed_module_updated", on, false, false), "LSPosed update");
        same(null, Rules.target("android", 5, null, on, false, false), "no channel");

        // Find X9 Pro: 3.5 density, about 560 px between clock and settings button, 137 px tall.
        for (int n = 1; n <= 30; n++) {
            int[] g = Rules.grid(n, 560, 137, 3.5f);
            int rows = (Math.min(n, 2 * g[2]) + g[2] - 1) / g[2];
            if (g[2] * g[0] + (g[2] - 1) * g[1] > 560 && n >= g[2]) same("fits", "too wide", "grid width " + n);
            if (rows * g[0] + (rows - 1) * 14 > 137) same("fits", "too tall", "grid height " + n);
        }
        same(null, Rules.grid(1, 20, 137, 3.5f), "no width");
        same(null, Rules.grid(1, -50, 137, 3.5f), "negative width");
        if (failures > 0) System.exit(1);
        System.out.println("RulesTest passed");
    }
}
