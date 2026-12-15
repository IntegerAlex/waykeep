package com.waykeep.app.settings;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SensorsSettingsFragmentTest {

    private static final String NONE = "NONE";

    @Test
    public void emptySentinelIsNotPaired() {
        assertFalse(SensorsSettingsFragment.isPaired(NONE, NONE));
    }

    @Test
    public void missingValueIsNotPaired() {
        assertFalse(SensorsSettingsFragment.isPaired(null, NONE));
        assertFalse(SensorsSettingsFragment.isPaired("", NONE));
    }

    @Test
    public void deviceValueIsPaired() {
        assertTrue(SensorsSettingsFragment.isPaired("AA:BB:CC:DD:EE:FF", NONE));
        assertTrue(SensorsSettingsFragment.isPaired("INTERNAL", NONE));
    }
}
