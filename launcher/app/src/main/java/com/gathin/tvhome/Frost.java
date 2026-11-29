package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * The launcher's glass, from clear (0: what is behind shows through sharp) to frosted (100: it shows only as a soft
 * blur under a milky white). The blur is one 64 by 36 pixel picture of the background with the glass's tint already in
 * it, so a panel is one fill and its rim, however frosted.
 */
final class Frost {
    static final int W = 64, H = 36;
    /** What a panel is for: a dock takes the full milk, icons less, text a dark smoke so it stays readable. */
    static final int DOCK = 0, PILL = 1, PANEL = 2;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix matrix = new Matrix();
    private final BitmapShader[] glass = new BitmapShader[3];
    private int[] blur;
    private float screenW = 1, screenH = 1;
    private int level;

    void setLevel(int percent) {
        int to = Math.max(0, Math.min(100, percent));
        if (to == level) return;
        level = to;
        forget();
    }

    private void forget() {
        for (int i = 0; i < glass.length; i++) glass[i] = null;
    }

    /** The blurred background, and the size of the screen (or preview) it stands for. */
    void setBackground(Bitmap blurred, float width, float height) {
        int[] px = null;
        if (blurred != null) {
            px = new int[W * H];
            blurred.getPixels(px, 0, W, 0, 0, W, H);
        }
        blur = px;
        screenW = Math.max(1, width);
        screenH = Math.max(1, height);
        forget();
    }

    /** Draws a drawable over the whole canvas, cropped to fill it (or fitted inside), at an opacity. */
    static void drawInto(Canvas c, Drawable live, boolean crop, float alpha) {
        if (live == null || alpha <= 0f) return;
        Drawable d = live.getConstantState() != null ? live.getConstantState().newDrawable().mutate() : live;
        float iw = Math.max(1, d.getIntrinsicWidth()), ih = Math.max(1, d.getIntrinsicHeight());
        float sx = c.getWidth() / iw, sy = c.getHeight() / ih, s = crop ? Math.max(sx, sy) : Math.min(sx, sy);
        int w = Math.round(iw * s), h = Math.round(ih * s), x = (c.getWidth() - w) / 2, y = (c.getHeight() - h) / 2;
        d.setBounds(x, y, x + w, y + h);
        d.setAlpha(Math.round(255 * alpha));
        d.setFilterBitmap(true);
        d.draw(c);
    }

    /** Blurs a W by H picture in place of itself. */
    static Bitmap blurred(Bitmap b) {
        int[] px = new int[W * H];
        b.getPixels(px, 0, W, 0, 0, W, H);
        for (int pass = 0; pass < 3; pass++) {
            px = HeroArt.boxBlur(px, W, H, 2, true);
            px = HeroArt.boxBlur(px, W, H, 2, false);
        }
        b.setPixels(px, 0, W, 0, 0, W, H);
        return b;
    }

    /** A picture made W by H and blurred. */
    static Bitmap of(Bitmap picture) {
        Bitmap small = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(small);
        // Half way first: one step from a large picture would skip most of its pixels.
        Bitmap half = Bitmap.createScaledBitmap(picture, W * 4, H * 4, true);
        Bitmap quarter = Bitmap.createScaledBitmap(half, W * 2, H * 2, true);
        c.drawBitmap(quarter, null, new RectF(0, 0, W, H), new Paint(Paint.FILTER_BITMAP_FLAG));
        if (half != picture) half.recycle();
        quarter.recycle();
        return blurred(small);
    }

    /** The glass of one kind: blur, smoke and milk laid over each other once, as one premixed picture. */
    private BitmapShader glass(int kind) {
        if (glass[kind] != null) return glass[kind];
        float l = level / 100f;
        // Text over sharp artwork is hard to read, so menus keep some frost even at the clear end.
        float cover = blur == null ? 0f : Math.min(1f, (kind == PANEL ? Math.max(l, 0.35f) : l) * 1.5f);
        float smoke = kind == PANEL ? 0.42f + 0.08f * l : 0f;
        float milk = 0.10f + (kind == DOCK ? 0.46f : kind == PILL ? 0.22f : 0.13f) * l;
        int[] out = new int[W * H];
        for (int i = 0; i < out.length; i++) {
            int p = blur == null ? 0 : blur[i];
            float a = cover, r = Color.red(p) * cover, g = Color.green(p) * cover, b = Color.blue(p) * cover;
            r = 16 * smoke + r * (1 - smoke);
            g = 16 * smoke + g * (1 - smoke);
            b = 20 * smoke + b * (1 - smoke);
            a = smoke + a * (1 - smoke);
            r = 255 * milk + r * (1 - milk);
            g = 255 * milk + g * (1 - milk);
            b = 255 * milk + b * (1 - milk);
            a = milk + a * (1 - milk);
            out[i] = Color.argb(Math.round(255 * a), part(r / a), part(g / a), part(b / a));
        }
        Bitmap mixed = Bitmap.createBitmap(out, W, H, Bitmap.Config.ARGB_8888);
        return glass[kind] = new BitmapShader(mixed, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    }

    private static int part(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    /** @param screenX,screenY where the canvas's origin is on the screen, so the blur lines up with what it covers. */
    void draw(Canvas c, RectF r, float radius, float screenX, float screenY, int kind, float density) {
        BitmapShader shader = glass(kind);
        matrix.setScale(screenW / W, screenH / H);
        matrix.postTranslate(-screenX, -screenY);
        shader.setLocalMatrix(matrix);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(shader);
        c.drawRoundRect(r, radius, radius, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, density));
        paint.setColor(Math.round(255 * (0.28f + 0.32f * level / 100f)) << 24 | 0xFFFFFF);
        float in = density / 2;
        c.drawRoundRect(r.left + in, r.top + in, r.right - in, r.bottom - in, radius, radius, paint);
    }
}
