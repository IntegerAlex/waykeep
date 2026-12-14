/*
 * Copyright 2012 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */

package com.waykeep.app.ui.util;

import android.content.Context;
import android.widget.TextView;

import androidx.annotation.NonNull;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import com.waykeep.app.R;
import com.waykeep.app.data.models.Distance;
import com.waykeep.app.data.models.DistanceFormatter;
import com.waykeep.app.settings.UnitSystem;
import com.waykeep.app.util.StringUtils;

/**
 * Utilities to display a list item.
 *
 * @author Jimmy Shih
 */
public class ListItemUtils {

    private ListItemUtils() {
    }

    public static String getTimeText(Context context, boolean isRecording, Duration totalTime) {
        String timeText;
        if (isRecording) {
            timeText = context.getString(R.string.generic_recording);
        } else {
            timeText = StringUtils.formatElapsedTime(totalTime);
        }
        return timeText;
    }

    public static String getDistanceText(Context context, UnitSystem unitSystem, boolean isRecording, Distance totalDistance) {

        if (isRecording) {
            return "";
        }

        return DistanceFormatter.Builder()
                .setUnit(unitSystem)
                .build(context)
                .formatDistance(totalDistance);
    }

    public static void setDateAndTime(Context context, TextView dateView, TextView timeView, Instant time, ZoneOffset timeZone) {
        OffsetDateTime offsetDateTime = OffsetDateTime.ofInstant(time, timeZone);
        String dateContent = StringUtils.formatDateTodayRelative(context, offsetDateTime);
        String pattern = "HH:mm";
        if (!offsetDateTime.getOffset().equals(OffsetDateTime.now().getOffset())) {
            pattern = "HH:mm x";
        }
        String timeContent = offsetDateTime.format(DateTimeFormatter.ofPattern(pattern));

        dateView.setText(dateContent);
        timeView.setText(timeContent);
    }

    /**
     * One-line "Today 07:13" for the home row's context line. Same fields as
     * {@link #setDateAndTime}, joined for a single TextView.
     */
    public static String getDateTimeText(Context context, Instant time, ZoneOffset timeZone) {
        return StringUtils.formatDateTodayRelative(context, OffsetDateTime.ofInstant(time, timeZone))
                + " " + getClockText(time, timeZone);
    }

    /**
     * "21:51" for the home row, plus the track's UTC offset only when it differs from the
     * device's current one. The offset uses {@code xxx} so half- and quarter-hour zones read
     * as times ("+05:30"), never as opaque digits ("+0530").
     */
    public static String getClockText(Instant time, ZoneOffset timeZone) {
        OffsetDateTime offsetDateTime = OffsetDateTime.ofInstant(time, timeZone);
        String pattern = offsetDateTime.getOffset().equals(OffsetDateTime.now().getOffset())
                ? "HH:mm" : "HH:mm xxx";
        return offsetDateTime.format(DateTimeFormatter.ofPattern(pattern));
    }

    /**
     * Folds the home row's context into one line: date first, then whatever else exists.
     * Pure strings, no resources, so the separator contract is unit-testable.
     */
    public static String buildContextLine(@NonNull String dateTime, @androidx.annotation.Nullable String activity, @androidx.annotation.Nullable String markerSuffix) {
        StringBuilder contextLine = new StringBuilder(dateTime);
        if (activity != null && !activity.isEmpty()) {
            contextLine.append(" · ").append(activity);
        }
        if (markerSuffix != null && !markerSuffix.isEmpty()) {
            contextLine.append(" · ").append(markerSuffix);
        }
        return contextLine.toString();
    }
}
