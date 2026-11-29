package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

/** A settings row with an on/off switch drawn at its end; OK toggles it through the row's click listener. */
public final class SwitchRow extends TextView {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean on;

    SwitchRow(Context c) {
        this(c, null);
    }

    public SwitchRow(Context c, AttributeSet a) {
        super(c, a);
    }

    void setOn(boolean on) {
        this.on = on;
        invalidate();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(true);
        info.setChecked(on);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float d = getResources().getDisplayMetrics().density;
        float w = 50 * d, h = 28 * d, x = getWidth() - 18 * d - w, y = (getHeight() - h) / 2f;
        rect.set(x, y, x + w, y + h);
        paint.setColor(on ? 0xFF34C759 : 0x47FFFFFF);
        c.drawRoundRect(rect, h / 2, h / 2, paint);
        paint.setColor(0xFFFFFFFF);
        c.drawCircle(on ? x + w - h / 2 : x + h / 2, y + h / 2, h / 2 - 2.5f * d, paint);
    }
}
