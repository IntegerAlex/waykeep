package com.waykeep.app.share;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

/**
 * Checks the share-card shrink-to-fit math: text shrinks before it is chopped.
 */
public class TrackShareImageGeneratorSizeTest {

    @Test
    public void fittingTextKeepsItsSize() {
        assertEquals(52f, TrackShareImageGenerator.fittedSize(52f, 100f, 300f, 32f), 0f);
    }

    @Test
    public void overflowingTextShrinksJustEnough() {
        // Linear text: width scales with size, so the fitted size is floor(52 * 300 / 390).
        float fitted = TrackShareImageGenerator.fittedSize(52f, 390f, 300f, 32f);
        assertEquals(40f, fitted, 0f);
        assertTrue(fitted * 390f / 52f <= 300f);
    }

    @Test
    public void shrinkNeverGoesBelowTheFloor() {
        assertEquals(32f, TrackShareImageGenerator.fittedSize(52f, 4000f, 300f, 32f), 0f);
    }

    @Test
    public void paceUnitIsShortenedBeforeItIsDropped() {
        assertEquals(List.of("6:10 min/km", "6:10 min", "6:10"),
                TrackShareImageGenerator.statValueCandidates("6:10 min/km"));
    }

    @Test
    public void speedUnitIsNeverShortenedToADistance() {
        // "12.3 km" would read as a distance, so speed drops the unit instead.
        assertEquals(List.of("12.3 km/h", "12.3"),
                TrackShareImageGenerator.statValueCandidates("12.3 km/h"));
    }

    @Test
    public void unitlessValueHasNoShorterCandidates() {
        assertEquals(List.of("00:16:16"),
                TrackShareImageGenerator.statValueCandidates("00:16:16"));
    }
}
