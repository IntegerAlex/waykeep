package com.waykeep.app.ui.util;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.waykeep.app.R;

/**
 * Wires a stop button as press-and-hold: holding stops the recording, and the button darkens
 * while the hold is in progress so the gesture is visible instead of hidden. The caller keeps
 * the tap action (usually the safe confirmation path).
 */
public final class HoldToStopButton {

    private HoldToStopButton() {
    }

    public static void bind(@NonNull MaterialButton button, @NonNull Runnable onConfirmed) {
        Context context = button.getContext();
        int idleColor = ContextCompat.getColor(context, R.color.red_dark);
        int holdColor = ContextCompat.getColor(context, R.color.semantic_stop_hold);
        // Finish the tint exactly when the platform long-click (and therefore the stop) fires.
        long holdingAnimationMs = ViewConfiguration.get(context).getLongPressTimeout();
        long holdingLabelDelayMs = holdingAnimationMs / 2;

        button.setText(R.string.action_hold_to_stop);
        button.setBackgroundTintList(ColorStateList.valueOf(idleColor));
        button.setOnLongClickListener(view -> {
            UiHaptics.perform(view, UiHaptics.Action.STOP);
            onConfirmed.run();
            return true;
        });

        Runnable showHolding = () -> button.setText(R.string.action_keep_holding);

        button.setOnTouchListener(new View.OnTouchListener() {
            private ValueAnimator animator;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    view.postDelayed(showHolding, holdingLabelDelayMs);
                    animator = ValueAnimator.ofFloat(0f, 1f);
                    animator.setDuration(holdingAnimationMs);
                    animator.addUpdateListener(animation -> button.setBackgroundTintList(
                            ColorStateList.valueOf(blend(idleColor, holdColor,
                                    (float) animation.getAnimatedValue()))));
                    animator.start();
                } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                        || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    view.removeCallbacks(showHolding);
                    button.setText(R.string.action_hold_to_stop);
                    if (animator != null) {
                        animator.cancel();
                        animator = null;
                    }
                    button.setBackgroundTintList(ColorStateList.valueOf(idleColor));
                }
                return false;
            }
        });
    }

    private static int blend(int from, int to, float fraction) {
        float f = Math.max(0f, Math.min(1f, fraction));
        int a = Math.round(android.graphics.Color.alpha(from)
                + (android.graphics.Color.alpha(to) - android.graphics.Color.alpha(from)) * f);
        int r = Math.round(android.graphics.Color.red(from)
                + (android.graphics.Color.red(to) - android.graphics.Color.red(from)) * f);
        int g = Math.round(android.graphics.Color.green(from)
                + (android.graphics.Color.green(to) - android.graphics.Color.green(from)) * f);
        int b = Math.round(android.graphics.Color.blue(from)
                + (android.graphics.Color.blue(to) - android.graphics.Color.blue(from)) * f);
        return android.graphics.Color.argb(a, r, g, b);
    }
}
