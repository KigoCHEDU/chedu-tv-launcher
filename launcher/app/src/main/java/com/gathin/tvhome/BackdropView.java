package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;

/**
 * Everything behind Home in one picture: the app's artwork, its glow and the shade that keeps text readable, put together
 * off the UI thread. At rest it is a single layer to draw, where those used to be three full-screen layers blended on
 * every frame; only while one picture fades into the next are there two.
 */
final class BackdropView extends View {
    private static final int FADE_MS = 220;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect full = new Rect();
    private final boolean opaque;
    private Bitmap current, previous;
    private long fadeStart;
    /** A slow drift, drawn at 20 frames a second and stopped after a while: enough to live, little to draw. */
    private static final int DRIFT_FRAME_MS = 50, DRIFT_MS = 60_000, DRIFT_CYCLE_MS = 24_000;
    private static final float DRIFT_ZOOM = 0.07f;
    private long driftStart;
    private boolean drifting;

    BackdropView(Context c, boolean opaque) {
        super(c);
        this.opaque = opaque;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void show(Bitmap next, boolean fade) {
        if (next == current) return;
        previous = fade ? current : null;
        current = next;
        drifting = false;
        fadeStart = SystemClock.uptimeMillis();
        invalidate();
    }

    /** Starts or stops the drift; a new picture starts still. */
    void drift(boolean on) {
        if (drifting == on) return;
        drifting = on;
        driftStart = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (current == null) return;
        full.set(0, 0, getWidth(), getHeight());
        if (drifting) {
            long at = SystemClock.uptimeMillis() - driftStart;
            // In, across and back out again, so it ends as still as it began.
            float swing = (1f - (float) Math.cos(2 * Math.PI * at / DRIFT_CYCLE_MS)) / 2f, zoom = 1f + DRIFT_ZOOM * swing;
            c.translate(-getWidth() * (zoom - 1f) * 0.75f, -getHeight() * (zoom - 1f) * 0.3f);
            c.scale(zoom, zoom);
            if (at < DRIFT_MS + DRIFT_CYCLE_MS / 2) postInvalidateDelayed(DRIFT_FRAME_MS);
        }
        float t = previous == null ? 1f : Math.min(1f, (SystemClock.uptimeMillis() - fadeStart) / (float) FADE_MS);
        if (t < 1f) {
            paint.setAlpha(opaque ? 255 : Math.round(255 * (1f - t)));
            c.drawBitmap(previous, null, full, paint);
        } else {
            previous = null;
        }
        paint.setAlpha(Math.round(255 * t));
        c.drawBitmap(current, null, full, paint);
        if (t < 1f) postInvalidateOnAnimation();
    }
}
