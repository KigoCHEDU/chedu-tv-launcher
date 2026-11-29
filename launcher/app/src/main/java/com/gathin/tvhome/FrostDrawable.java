package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

/** A view's background in the launcher's glass ({@link Frost}). */
final class FrostDrawable extends Drawable {
    private final Frost frost;
    private final View host;
    private final int kind;
    private final float radius;
    private final RectF rect = new RectF();
    private final int[] at = new int[2];

    FrostDrawable(Frost frost, View host, int kind, float radius) {
        this.frost = frost;
        this.host = host;
        this.kind = kind;
        this.radius = radius;
    }

    @Override
    public void draw(Canvas c) {
        rect.set(getBounds());
        host.getLocationOnScreen(at);
        frost.draw(c, rect, Math.min(radius, rect.height() / 2), at[0], at[1], kind,
                host.getResources().getDisplayMetrics().density);
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
