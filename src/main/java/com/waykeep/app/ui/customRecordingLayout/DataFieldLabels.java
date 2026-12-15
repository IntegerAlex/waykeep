package com.waykeep.app.ui.customRecordingLayout;

/**
 * Human-readable names for the internal field keys ("average_moving_pace").
 * The keys are stable preference values, so they are never shown as-is.
 */
public final class DataFieldLabels {

    private DataFieldLabels() {
    }

    public static String labelFor(String key) {
        String[] words = key.split("_");
        StringBuilder label = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (label.length() > 0) {
                label.append(' ');
            }
            label.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return label.toString();
    }
}
