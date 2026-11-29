package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.View;

/**
 * A glass row of options for the remote: Left and Right move the choice. With compact set only the current option
 * shows, between two arrows, for a long list.
 */
public final class SegmentView extends View {
    interface OnChange { void onChange(int index); }

    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private String[] options = {};
    private int index;
    private boolean compact;
    private OnChange listener;

    SegmentView(Context c) {
        this(c, null);
    }

    public SegmentView(Context c, AttributeSet a) {
        super(c, a);
        density = getResources().getDisplayMetrics().density;
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xFFFFFFFF);
        text.setTextSize(16 * density);
    }

    void set(String[] options, int index, boolean compact, OnChange listener) {
        this.options = options;
        this.compact = compact;
        this.listener = listener;
        setIndex(index);
    }

    void setIndex(int i) {
        index = Math.max(0, Math.min(options.length - 1, i));
        invalidate();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        boolean left = keyCode == KeyEvent.KEYCODE_DPAD_LEFT, right = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (!left && !right) return super.onKeyDown(keyCode, event);
        int to = Math.max(0, Math.min(options.length - 1, index + (right ? 1 : -1)));
        if (to != index) {
            index = to;
            invalidate();
            if (listener != null) listener.onChange(index);
        }
        return true;
    }

    @Override
    protected void onFocusChanged(boolean gain, int direction, Rect previous) {
        super.onFocusChanged(gain, direction, previous);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (options.length == 0) return;
        float h = getHeight(), r = 14 * density, base = h / 2f - (text.ascent() + text.descent()) / 2f;
        rect.set(density, density, getWidth() - density, h - density);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x1FFFFFFF);
        c.drawRoundRect(rect, r, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth((isFocused() ? 2 : 1) * density);
        paint.setColor(isFocused() ? 0xE6FFFFFF : 0x42FFFFFF);
        c.drawRoundRect(rect, r, r, paint);
        if (compact) {
            text.setAlpha(index > 0 ? 255 : 70);
            c.drawText("‹", 22 * density, base, text);
            text.setAlpha(index < options.length - 1 ? 255 : 70);
            c.drawText("›", getWidth() - 22 * density, base, text);
            text.setAlpha(255);
            c.drawText(TextUtils.ellipsize(options[index], text, getWidth() - 90 * density,
                    TextUtils.TruncateAt.END).toString(), getWidth() / 2f, base, text);
            return;
        }
        float w = getWidth() / (float) options.length;
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < options.length; i++) {
            if (i == index) {
                rect.set(i * w + 5 * density, 5 * density, (i + 1) * w - 5 * density, h - 5 * density);
                paint.setColor(isFocused() ? 0xE6FFFFFF : 0x59FFFFFF);
                c.drawRoundRect(rect, 10 * density, 10 * density, paint);
            }
            text.setColor(i == index && isFocused() ? 0xFF111114 : 0xFFFFFFFF);
            c.drawText(TextUtils.ellipsize(options[i], text, w - 16 * density,
                    TextUtils.TruncateAt.END).toString(), (i + 0.5f) * w, base, text);
        }
        text.setColor(0xFFFFFFFF);
    }
}
