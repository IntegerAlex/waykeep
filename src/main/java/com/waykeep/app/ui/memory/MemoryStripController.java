package com.waykeep.app.ui.memory;

import android.animation.ValueAnimator;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.ImageView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.waykeep.app.R;
import com.waykeep.app.data.RunMemoryStore;
import com.waykeep.app.data.models.RunMemory;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.util.FileUtils;

/**
 * Wires the shared "How was it?" strip: five moods plus optional photos.
 * Every change is written through immediately — the memory exists the moment the
 * runner taps, not after some save button. Each photo pick appends; long-press
 * removes the most recently added one. The photo slot shows the latest photo and
 * a count when there is more than one.
 *
 * <p>The selected mood shows its animated emoji on API 28+ and a static frame
 * elsewhere; the others stay static so the strip is calm and cheap.
 */
public class MemoryStripController {

    /** Indexed by mood (RunMemory.MOOD_MIN..MOOD_MAX). */
    private static final int[] STATIC_MOODS = {
            R.drawable.mood_rough_static,
            R.drawable.mood_meh_static,
            R.drawable.mood_okay_static,
            R.drawable.mood_good_static,
            R.drawable.mood_great_static,
    };

    private static final int[] ANIMATED_MOODS = {
            R.drawable.mood_rough,
            R.drawable.mood_meh,
            R.drawable.mood_okay,
            R.drawable.mood_good,
            R.drawable.mood_great,
    };

    private final AppCompatActivity activity;
    private final RunMemoryStore store;
    private final Track.Id trackId;
    private final View[] moodViews;
    private final ImageView[] moodFaces;

    /** Decoded once per mood, reused when the runner re-selects it. */
    private final Drawable[] animatedMoods = new Drawable[ANIMATED_MOODS.length];

    @Nullable
    private Integer selectedMood;
    @NonNull
    private final List<String> savedPhotoNames = new ArrayList<>();
    @Nullable
    private final Runnable onSaved;
    @Nullable
    private View strip;

    public MemoryStripController(@NonNull AppCompatActivity activity, @NonNull View strip,
                                 @NonNull Track.Id trackId, @Nullable Runnable onSaved) {
        this(activity, strip, trackId, onSaved, null);
    }

    /**
     * @param launchPhotoPicker required when the strip is shown after onCreate (dialogs) —
     *        registerForActivityResult may not be called once STARTED. The host launches
     *        its pre-registered picker and calls {@link #onPhotoPicked(Uri)} with the result.
     */
    public MemoryStripController(@NonNull AppCompatActivity activity, @NonNull View strip,
                                 @NonNull Track.Id trackId, @Nullable Runnable onSaved,
                                 @Nullable Runnable launchPhotoPicker) {
        this.activity = activity;
        this.store = new RunMemoryStore(activity);
        this.trackId = trackId;
        this.onSaved = onSaved;
        this.strip = strip;

        moodViews = new View[]{
                strip.findViewById(R.id.memory_mood_0),
                strip.findViewById(R.id.memory_mood_1),
                strip.findViewById(R.id.memory_mood_2),
                strip.findViewById(R.id.memory_mood_3),
                strip.findViewById(R.id.memory_mood_4),
        };
        moodFaces = new ImageView[]{
                strip.findViewById(R.id.memory_mood_0_face),
                strip.findViewById(R.id.memory_mood_1_face),
                strip.findViewById(R.id.memory_mood_2_face),
                strip.findViewById(R.id.memory_mood_3_face),
                strip.findViewById(R.id.memory_mood_4_face),
        };

        RunMemory existing = store.get(trackId);
        if (existing != null) {
            selectedMood = existing.mood();
            savedPhotoNames.addAll(existing.photoNames());
            showPhotoPreview();
        }
        paintMoods();

        if (launchPhotoPicker != null) {
            strip.findViewById(R.id.memory_photo).setOnClickListener(v -> launchPhotoPicker.run());
        } else {
            ActivityResultLauncher<PickVisualMediaRequest> photoPicker =
                    activity.registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                        if (uri != null) {
                            onPhotoPicked(uri);
                        }
                    });
            strip.findViewById(R.id.memory_photo).setOnClickListener(v ->
                    photoPicker.launch(new PickVisualMediaRequest.Builder()
                            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                            .build()));
        }
        // Long-press removes the most recently added photo.
        strip.findViewById(R.id.memory_photo).setOnLongClickListener(v -> {
            if (!savedPhotoNames.isEmpty()) {
                File last = new File(FileUtils.getPhotoDir(activity, trackId),
                        savedPhotoNames.remove(savedPhotoNames.size() - 1));
                last.delete();
                showPhotoPreview();
                writeThrough();
            }
            return true;
        });

        for (int mood = RunMemory.MOOD_MIN; mood <= RunMemory.MOOD_MAX; mood++) {
            int captured = mood;
            moodViews[mood].setOnClickListener(v -> {
                // Tap the selected mood again to clear it.
                selectedMood = selectedMood != null && selectedMood == captured ? RunMemory.MOOD_UNSET : captured;
                paintMoods();
                writeThrough();
            });
        }
    }

    /** Entry point for a host-provided photo picker result. */
    public void onPhotoPicked(@Nullable Uri uri) {
        if (uri != null && strip != null) {
            attachPhoto(uri);
        }
    }

    private void paintMoods() {
        for (int mood = RunMemory.MOOD_MIN; mood <= RunMemory.MOOD_MAX; mood++) {
            boolean selected = selectedMood != null && selectedMood == mood;
            moodViews[mood].setSelected(selected);
            showMood(mood, selected);
        }
    }

    /**
     * Selected mood plays its animated emoji where the platform can decode it;
     * everything else shows the static first frame. Only one face ever animates.
     */
    private void showMood(int mood, boolean selected) {
        ImageView face = moodFaces[mood];
        if (!shouldAnimate(selected, Build.VERSION.SDK_INT, ValueAnimator.areAnimatorsEnabled())) {
            // The AnimatedImageDrawable check must stay behind the API guard: on 26/27
            // the class does not resolve and instanceof would throw NoClassDefFoundError.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                stopAnimation(face.getDrawable());
            }
            face.setImageResource(STATIC_MOODS[mood]);
            return;
        }
        showAnimated(face, mood);
    }

    /** Pure gate so the API-level and reduced-motion branches are unit tested. */
    static boolean shouldAnimate(boolean selected, int sdkInt, boolean animatorsEnabled) {
        return selected
                && sdkInt >= Build.VERSION_CODES.P
                && animatorsEnabled;
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private static void stopAnimation(@Nullable Drawable drawable) {
        if (drawable instanceof AnimatedImageDrawable) {
            ((AnimatedImageDrawable) drawable).stop();
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private void showAnimated(@NonNull ImageView face, int mood) {
        stopAnimation(face.getDrawable());
        Drawable animated = animatedMoods[mood];
        if (animated == null) {
            animated = decodeAnimated(mood);
            animatedMoods[mood] = animated;
        }
        if (animated instanceof AnimatedImageDrawable) {
            face.setImageDrawable(animated);
            ((AnimatedImageDrawable) animated).start();
        } else {
            face.setImageResource(STATIC_MOODS[mood]);
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @Nullable
    private Drawable decodeAnimated(int mood) {
        try {
            ImageDecoder.Source source = ImageDecoder.createSource(activity.getResources(), ANIMATED_MOODS[mood]);
            return ImageDecoder.decodeDrawable(source);
        } catch (IOException e) {
            return null;
        }
    }

    private void attachPhoto(@NonNull Uri uri) {
        try {
            File dir = FileUtils.getPhotoDir(activity, trackId);
            String newName = "memory-" + UUID.randomUUID() + ".jpg";
            File out = new File(dir, newName);
            if (copyScaled(uri, out)) {
                savedPhotoNames.add(newName);
                showPhotoPreview();
                writeThrough();
            }
        } catch (IOException | RuntimeException e) {
            android.widget.Toast.makeText(activity, R.string.memory_photo_failed, android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    /** Long-edge capped at 1600px so backups stay small. */
    private boolean copyScaled(Uri uri, File target) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return false;
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sample > 1600 * 2) {
            sample *= 2;
        }
        BitmapFactory.Options scaled = new BitmapFactory.Options();
        scaled.inSampleSize = sample;
        android.graphics.Bitmap bitmap;
        try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(in, null, scaled);
        }
        if (bitmap == null) {
            return false;
        }
        try (FileOutputStream out = new FileOutputStream(target)) {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out);
        }
        bitmap.recycle();
        return true;
    }

    /** Latest photo in the slot; a count label when there is more than one. */
    private void showPhotoPreview() {
        if (strip == null) {
            return;
        }
        ImageView preview = strip.findViewById(R.id.memory_photo);
        if (savedPhotoNames.isEmpty()) {
            preview.setImageResource(R.drawable.ic_add_a_photo_24dp);
            int pad = pad();
            preview.setPadding(pad, pad, pad, pad);
            preview.setContentDescription(activity.getString(R.string.memory_add_photo));
            return;
        }
        File file = new File(FileUtils.getPhotoDir(activity, trackId),
                savedPhotoNames.get(savedPhotoNames.size() - 1));
        if (file.isFile()) {
            preview.setImageURI(Uri.fromFile(file));
            preview.setPadding(0, 0, 0, 0);
        } else {
            preview.setImageResource(R.drawable.ic_add_a_photo_24dp);
            int pad = pad();
            preview.setPadding(pad, pad, pad, pad);
        }
        if (savedPhotoNames.size() > 1) {
            preview.setContentDescription(activity.getString(R.string.memory_photo_count,
                    savedPhotoNames.size()));
        } else {
            preview.setContentDescription(activity.getString(R.string.memory_add_photo));
        }
    }

    private int pad() {
        return Math.round(12 * activity.getResources().getDisplayMetrics().density);
    }

    private void writeThrough() {
        Integer mood = selectedMood;
        if ((mood == null || mood == RunMemory.MOOD_UNSET) && savedPhotoNames.isEmpty()) {
            store.delete(trackId);
        } else {
            store.save(new RunMemory(trackId, mood == null ? RunMemory.MOOD_UNSET : mood,
                    List.copyOf(savedPhotoNames)));
        }
        if (onSaved != null) {
            onSaved.run();
        }
    }
}
