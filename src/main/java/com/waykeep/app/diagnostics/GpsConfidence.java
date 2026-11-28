package com.waykeep.app.diagnostics;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Summarises GPS fix decisions from a finished recording journal.
 *
 * <p>Pure JVM so the wording rule is testable: a single rejected fix is normal, repeated
 * rejections or no accepted fixes mean the distance may be understated. No guarantee is made.</p>
 */
public final class GpsConfidence {

    private static final int REJECTED_FIX_TOLERANCE = 2;
    // GpsHandler writes accepted, poor_accuracy and invalid_location. Anything that is not
    // accepted is a fix the activity did not record, so it counts against confidence.
    private static final Pattern DECISION = Pattern.compile("\"decision\":\"([^\"]+)\"");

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
            Matcher decision = DECISION.matcher(line);
            if (!decision.find()) {
                continue;
            }
            if ("accepted".equals(decision.group(1))) {
                accepted++;
            } else {
                rejected++;
            }
        }
        return new Result(accepted, rejected, accepted == 0 || rejected > REJECTED_FIX_TOLERANCE);
    }
}
