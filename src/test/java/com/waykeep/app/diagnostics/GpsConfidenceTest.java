package com.waykeep.app.diagnostics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

/** The confidence line must be factual: a normal rejected fix is not a damaged activity. */
public class GpsConfidenceTest {

    private static final String ACCEPTED = "{\"event\":\"gps_fix\",\"data\":{\"decision\":\"accepted\"}}";
    private static final String REJECTED = "{\"event\":\"gps_fix\",\"data\":{\"decision\":\"rejected\"}}";

    @Test
    public void noFixesIsWeak() {
        assertTrue(GpsConfidence.analyze(List.of()).weak());
    }

    @Test
    public void onlyAcceptedFixesAreGood() {
        GpsConfidence.Result result = GpsConfidence.analyze(List.of(ACCEPTED, ACCEPTED));
        assertEquals(2, result.accepted());
        assertEquals(0, result.rejected());
        assertFalse(result.weak());
    }

    @Test
    public void oneRejectedFixIsNormal() {
        assertFalse(GpsConfidence.analyze(List.of(ACCEPTED, REJECTED)).weak());
    }

    @Test
    public void repeatedRejectedFixesAreWeak() {
        assertTrue(GpsConfidence.analyze(List.of(ACCEPTED, REJECTED, REJECTED, REJECTED)).weak());
    }

    @Test
    public void malformedLinesAreIgnored() {
        GpsConfidence.Result result = GpsConfidence.analyze(List.of("not json", "", ACCEPTED));
        assertEquals(1, result.accepted());
        assertFalse(result.weak());
    }
}
