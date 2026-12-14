package com.waykeep.app.ui.insights;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WeekProfileViewTest {

    @Test
    public void emptyWeekScalesToOne() {
        assertEquals(1, WeekProfileView.chartMax(new double[7], 0), 0.001);
    }

    @Test
    public void tallestDayWinsWithHeadroom() {
        assertEquals(10 * 1.15,
                WeekProfileView.chartMax(new double[]{0, 0, 10, 0, 0, 0, 0}, 0), 0.001);
    }

    @Test
    public void goalPaceIsIncludedEvenWithoutActivity() {
        assertEquals(20_000.0 / 7 * 1.15, WeekProfileView.chartMax(new double[7], 20_000), 0.001);
    }

    @Test
    public void invalidValuesAreSanitized() {
        assertEquals(1,
                WeekProfileView.chartMax(new double[]{Double.NaN, -5, 0, 0, 0, 0, 0}, Double.NaN),
                0.001);
    }
}
