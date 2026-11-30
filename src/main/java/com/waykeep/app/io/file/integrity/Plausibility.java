package com.waykeep.app.io.file.integrity;

import java.util.List;

/**
 * Waykeep's own heuristic verdict for a track. It is embedded in the signed manifest so a peer
 * can see it was not edited after export. This is evidence, not proof that an activity happened.
 */
public record Plausibility(String verdict, List<String> reasons) {
}
