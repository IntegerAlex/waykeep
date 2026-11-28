package com.waykeep.app.diagnostics;

import java.util.List;

/**
 * Summarises GPS fix decisions from a finished recording journal.
 *
 * <p>Pure JVM so the wording rule is testable: a single rejected fix is normal, repeated
 * rejections or no accepted fixes mean the distance may be understated. No guarantee is made.</p>
 */
public final class GpsConfidence {

    private static final int REJECTED_FIX_TOLERANCE = 2;

    private GpsConfidence() {
    }

    public record Result(int accepted, int rejected, boolean weak) {
    }

    public static Result analyze(List<String> lines) {
        int accepted = 0;
        int rejected = 0;
        for (String line : lines) {
            if (line == null || !line.contains("\"event\":\"gps_fix\"")) {
                continue;
            }
            if (line.contains("\"decision\":\"accepted\"")) {
                accepted++;
            } else if (line.contains("\"decision\":\"rejected\"")) {
                rejected++;
            }
        }
        return new Result(accepted, rejected, accepted == 0 || rejected > REJECTED_FIX_TOLERANCE);
    }
}
