package com.drnoob.datamonitor.ui.fragments;

import java.text.NumberFormat;

final class OverviewScale {
    private static final long MIB = 1024L * 1024L;
    private static final long GIB = 1024L * MIB;

    private OverviewScale() {}

    static long step(long peak) {
        long step = MIB;
        while (peak / 5.0 > step && step <= Long.MAX_VALUE / 10) step *= 2;
        return step;
    }

    static float percent(long bytes, long ceiling) {
        return (float) Math.max(0, Math.min(100, 100.0 * bytes / ceiling));
    }

    static String label(long bytes) {
        if (bytes == 0) return "0";
        NumberFormat format = NumberFormat.getNumberInstance();
        format.setMaximumFractionDigits(2);
        format.setGroupingUsed(false);
        return bytes >= GIB ? format.format((double) bytes / GIB) + " GB"
                : format.format((double) bytes / MIB) + " MB";
    }
}
