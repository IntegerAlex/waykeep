package com.waykeep.app.share;

import android.content.Context;
import android.graphics.Bitmap;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

/**
 * Temporary visual check: renders the share card with a full five-stat row. Not committed.
 */
@RunWith(AndroidJUnit4.class)
public class ShareCardRenderCheckTest {

    @Test
    public void renderAllBackgrounds() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        List<TrackShareImageGenerator.StatCard> cards = List.of(
                new TrackShareImageGenerator.StatCard("12.4 km", "Distance"),
                new TrackShareImageGenerator.StatCard("1h 04m", "Moving time"),
                new TrackShareImageGenerator.StatCard("6:12 min/km", "Pace"),
                new TrackShareImageGenerator.StatCard("386 m", "Elevation gain"),
                new TrackShareImageGenerator.StatCard("142 bpm", "Avg heart rate"));

        for (TrackShareImageGenerator.Background background : List.of(
                TrackShareImageGenerator.Background.DARK,
                TrackShareImageGenerator.Background.LIGHT,
                TrackShareImageGenerator.Background.TRANSPARENT)) {
            Bitmap bitmap = TrackShareImageGenerator.renderStats(context, "Morning Run",
                    ShareHeader.timestamp(java.time.OffsetDateTime.parse("2026-12-16T07:23:00+05:30")),
                    cards, background, 1080, 1350);
            File out = new File(context.getFilesDir(), "onerow-card-" + background.name().toLowerCase() + ".png");
            try (FileOutputStream stream = new FileOutputStream(out)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
            }
            bitmap.recycle();
            System.out.println("WROTE " + out.getAbsolutePath());
        }
    }
}
