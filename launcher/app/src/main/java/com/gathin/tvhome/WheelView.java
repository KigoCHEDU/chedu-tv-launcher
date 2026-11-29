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

import java.util.Collections;
import java.util.List;

/**
 * A date-picker style wheel for the remote, on a page of its own: Up and Down roll it and report each option, OK picks
 * the one in the middle.
 */
public final class WheelView extends View {
    interface OnRoll { void onRoll(int index); }

    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private List<String> items = Collections.emptyList();
    private int index;
    /** Where the wheel is drawn; it eases to index. */
    private float shown;
    private float from;
    private long rollStart;
    private String[] fitted = {};
    private int fittedWidth;
    private boolean smooth = true;
    private OnRoll onRoll, onPick;

    WheelView(Context c) {
        this(c, null);
    }

    public WheelView(Context c, AttributeSet a) {
        super(c, a);
        density = getResources().getDisplayMetrics().density;
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        text.setTextAlign(Paint.Align.CENTER);
        setOnClickListener(v -> {
            if (onPick != null && !items.isEmpty()) onPick.onRoll(index);
        });
    }

    void set(List<String> items, int index, OnRoll onRoll, OnRoll onPick) {
        this.items = items;
        this.index = items.isEmpty() ? 0 : Math.max(0, Math.min(items.size() - 1, index));
        this.shown = this.index;
        this.from = this.index;
        this.fittedWidth = 0;
        this.onRoll = onRoll;
        this.onPick = onPick;
        invalidate();
    }

    void setSmooth(boolean smooth) {
        this.smooth = smooth;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        boolean up = keyCode == KeyEvent.KEYCODE_DPAD_UP, down = keyCode == KeyEvent.KEYCODE_DPAD_DOWN;
        int to = index + (down ? 1 : -1);
        if (up || down) {
            if (to < 0 || to >= items.size()) return true;
            index = to;
            from = shown;
            rollStart = android.os.SystemClock.uptimeMillis();
            if (!smooth) shown = index;
            invalidate();
            if (onRoll != null) onRoll.onRoll(index);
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
        float row = 46 * density, mid = getHeight() / 2f, reach = Math.max(1f, mid / row);
        rect.set(density, mid - row / 2, getWidth() - density, mid + row / 2);
        band.setStyle(Paint.Style.FILL);
        band.setColor(isFocused() ? 0x52FFFFFF : 0x24FFFFFF);
        c.drawRoundRect(rect, 12 * density, 12 * density, band);
        band.setStyle(Paint.Style.STROKE);
        band.setStrokeWidth(isFocused() ? 2 * density : density);
        band.setColor(isFocused() ? 0xE6FFFFFF : 0x52FFFFFF);
        c.drawRoundRect(rect, 12 * density, 12 * density, band);
        // By the clock, not by the frame, so it takes the same time on a slow TV as on a fast one.
        float t = Math.min(1f, (android.os.SystemClock.uptimeMillis() - rollStart) / 150f);
        shown = from + (index - from) * (1f - (1f - t) * (1f - t));
        if (t < 1f) postInvalidateOnAnimation();
        if (fittedWidth != getWidth()) {
            fittedWidth = getWidth();
            fitted = new String[items.size()];
            text.setTextSize(22 * density);
            for (int i = 0; i < fitted.length; i++) {
                fitted[i] = TextUtils.ellipsize(items.get(i), text, getWidth() - 24 * density, TextUtils.TruncateAt.END).toString();
            }
        }
        for (int i = 0; i < items.size(); i++) {
            float off = i - shown;
            if (Math.abs(off) > reach) continue;
            float away = Math.min(1f, Math.abs(off) / (reach + 0.2f));
            text.setTextSize((22 - 6 * away) * density);
            text.setColor(Math.round(255 * (1f - 0.75f * away)) << 24 | 0xFFFFFF);
            float y = mid + off * row * (1f - 0.12f * away) - (text.ascent() + text.descent()) / 2f;
            c.drawText(fitted[i], getWidth() / 2f, y, text);
        }
    }
}
