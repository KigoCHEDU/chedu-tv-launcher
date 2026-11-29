package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.text.TextPaint;
import android.text.TextUtils;
import android.widget.TextView;

/** A settings menu row: its title, with the current value and an arrow at its end. */
final class MenuRow extends TextView {
    private final TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
    private final String value;

    MenuRow(Context c, String value) {
        super(c);
        this.value = value;
        setSingleLine(true);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float d = getResources().getDisplayMetrics().density, end = getWidth() - 20 * d;
        paint.setTextAlign(TextPaint.Align.RIGHT);
        paint.setColor(isFocused() ? 0xB3111114 : 0xB3FFFFFF);
        paint.setTextSize(22 * d);
        float mid = getHeight() / 2f;
        c.drawText("\u203A", end, mid - (paint.ascent() + paint.descent()) / 2, paint);
        paint.setTextSize(16 * d);
        c.drawText(TextUtils.ellipsize(value, paint, getWidth() * 0.58f, TextUtils.TruncateAt.END).toString(), end - 20 * d,
                mid - (paint.ascent() + paint.descent()) / 2, paint);
    }
}
