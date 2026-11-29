package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.View;

/** A line with a thumb, for the remote: Left and Right move it one step, with no OK press needed. */
public final class LineSlider extends View {
    interface OnChange { void onChange(int value); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private int min, max = 100, step = 1, value;
    private OnChange listener;

    LineSlider(Context c) {
        this(c, null);
    }

    public LineSlider(Context c, AttributeSet a) {
        super(c, a);
        density = getResources().getDisplayMetrics().density;
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
    }

    void set(int min, int max, int step, int value, OnChange listener) {
        this.min = min;
        this.max = max;
        this.step = step;
        this.listener = listener;
        setValue(value);
    }

    void setValue(int v) {
        value = Math.max(min, Math.min(max, v));
        invalidate();
    }

    private void move(int to) {
        int clamped = Math.max(min, Math.min(max, to));
        if (clamped == value) return;
        value = clamped;
        invalidate();
        if (listener != null) listener.onChange(value);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // Both ends swallow the key, so focus never jumps off the line sideways.
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            move(value - step);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            move(value + step);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onFocusChanged(boolean gain, int direction, Rect previous) {
        super.onFocusChanged(gain, direction, previous);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float x0 = 14 * density, x1 = getWidth() - x0, y = getHeight() / 2f;
        float at = x0 + (x1 - x0) * (max == min ? 0f : (value - min) / (float) (max - min));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(4 * density);
        paint.setColor(0x40FFFFFF);
        c.drawLine(x0, y, x1, y, paint);
        int stops = (max - min) / step;
        if (stops <= 8) {
            for (int i = 0; i <= stops; i++) c.drawCircle(x0 + (x1 - x0) * i / stops, y, 4 * density, paint);
        }
        paint.setColor(0xE6FFFFFF);
        c.drawLine(x0, y, at, y, paint);
        if (isFocused()) {
            paint.setColor(0x4DFFFFFF);
            c.drawCircle(at, y, 14 * density, paint);
        }
        paint.setColor(0xFFFFFFFF);
        c.drawCircle(at, y, (isFocused() ? 9 : 7) * density, paint);
    }
}
