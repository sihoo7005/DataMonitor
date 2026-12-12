package com.drnoob.datamonitor.ui.fragments;

import org.junit.Test;
import static org.junit.Assert.*;

public class OverviewScaleTest {
    private static final long MIB = 1024L * 1024;
    private static final long GIB = 1024L * MIB;

    @Test public void fitsWeeklyPeak() {
        for (long peak : new long[]{0, 12*MIB, 2*GIB, 10*GIB, 20*GIB, 100*GIB}) {
            long step = OverviewScale.step(peak);
            long ceiling = 5 * step;
            assertTrue(ceiling >= peak);
            assertTrue(step >= MIB);
            assertEquals(100f, OverviewScale.percent(ceiling, ceiling), 0.001f);
            assertEquals(50f, OverviewScale.percent(ceiling / 2, ceiling), 0.001f);
            assertEquals(0f, OverviewScale.percent(0, ceiling), 0.001f);
        }
    }
}
