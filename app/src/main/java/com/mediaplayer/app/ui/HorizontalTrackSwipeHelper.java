package com.mediaplayer.app.ui;

import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public final class HorizontalTrackSwipeHelper {

    public interface Callback {
        void onSwipeLeftNext();
        void onSwipeRightPrev();
        void onTap();
    }

    private HorizontalTrackSwipeHelper() {
    }

    @SuppressLint("ClickableViewAccessibility")
    public static void attach(@NonNull View targetView, @NonNull Callback callback) {
        final int touchSlop = ViewConfiguration.get(targetView.getContext()).getScaledTouchSlop();
        final float density = targetView.getResources().getDisplayMetrics().density;
        final float triggerDistancePx = 72f * density;
        final float triggerVelocityPx = 650f * density;

        targetView.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private boolean isDraggingHorizontally;
            @Nullable
            private VelocityTracker velocityTracker;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getRawX();
                        downY = event.getRawY();
                        isDraggingHorizontally = false;
                        if (velocityTracker != null) {
                            velocityTracker.recycle();
                        }
                        velocityTracker = VelocityTracker.obtain();
                        velocityTracker.addMovement(event);
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        if (velocityTracker != null) {
                            velocityTracker.addMovement(event);
                        }
                        float dx = event.getRawX() - downX;
                        float dy = event.getRawY() - downY;

                        if (!isDraggingHorizontally) {
                            if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                                isDraggingHorizontally = true;
                                ViewParent parent = v.getParent();
                                if (parent != null) {
                                    parent.requestDisallowInterceptTouchEvent(true);
                                }
                            } else if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx)) {
                                // Let vertical scroll / BottomSheet drag handle it
                                return false;
                            }
                        }

                        if (isDraggingHorizontally) {
                            float clamped = Math.max(-180f * density, Math.min(180f * density, dx * 0.65f));
                            v.setTranslationX(clamped);
                            v.setAlpha(Math.max(0.55f, 1f - Math.abs(clamped) / (260f * density)));
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        float totalDx = event.getRawX() - downX;
                        float velX = 0f;
                        if (velocityTracker != null) {
                            velocityTracker.addMovement(event);
                            velocityTracker.computeCurrentVelocity(1000);
                            velX = velocityTracker.getXVelocity();
                            velocityTracker.recycle();
                            velocityTracker = null;
                        }

                        if (isDraggingHorizontally && event.getActionMasked() == MotionEvent.ACTION_UP) {
                            if (totalDx < -triggerDistancePx || velX < -triggerVelocityPx) {
                                animateSwitch(v, -120f * density, callback::onSwipeLeftNext);
                            } else if (totalDx > triggerDistancePx || velX > triggerVelocityPx) {
                                animateSwitch(v, 120f * density, callback::onSwipeRightPrev);
                            } else {
                                resetPosition(v);
                            }
                        } else if (!isDraggingHorizontally && event.getActionMasked() == MotionEvent.ACTION_UP) {
                            if (Math.hypot(totalDx, event.getRawY() - downY) <= touchSlop * 1.5f) {
                                callback.onTap();
                            }
                            resetPosition(v);
                        } else {
                            resetPosition(v);
                        }
                        isDraggingHorizontally = false;
                        return true;
                }
                return false;
            }
        });
    }

    private static void animateSwitch(View v, float outOffset, Runnable action) {
        v.animate()
                .translationX(outOffset)
                .alpha(0.25f)
                .setDuration(110L)
                .withEndAction(() -> {
                    action.run();
                    v.setTranslationX(-outOffset * 0.6f);
                    v.animate()
                            .translationX(0f)
                            .alpha(1f)
                            .setDuration(160L)
                            .start();
                })
                .start();
    }

    private static void resetPosition(View v) {
        v.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(140L)
                .start();
    }
}

