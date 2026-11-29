package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;

/**
 * An app's tile redrawn for the tinted, clear and dark icon styles: the same artwork at the same size, filling the
 * tile, with its colour taken out. Clear turns the flat colour the artwork sits on into glass, dark turns it to
 * graphite, tinted to a dark shade of the app's colour; words and marks are kept apart from it, so they stay readable.
 */
final class StyledArt {
    static final int W = 320, H = 180;

    private StyledArt() {
    }

    /** @param glass how frosted the launcher's glass is, 0 to 100: a clear tile's plate follows it. */
    static Bitmap make(Drawable live, String label, String style, int accent, int glass) {
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        boolean wide = live != null && AppAdapter.isBannerShaped(live.getIntrinsicWidth(), live.getIntrinsicHeight());
        if (live != null) {
            // A private copy: changing the bounds of the drawable a tile shows would blank the tile.
            Drawable d = live.getConstantState() != null ? live.getConstantState().newDrawable().mutate() : live;
            Rect saved = new Rect(d.getBounds());
            if (wide) {
                d.setBounds(0, 0, W, H);
            } else {
                int s = 96;
                d.setBounds((W - s) / 2, 18, (W + s) / 2, 18 + s);
            }
            d.draw(c);
            d.setBounds(saved);
        }
        int[] px = new int[W * H];
        out.getPixels(px, 0, W, 0, 0, W, H);
        recolour(px, wide ? flatBackground(px) : 0, style, accent, glass, wide);
        out.setPixels(px, 0, W, 0, 0, W, H);
        if (wide) return out;
        // An icon and a name on the tile's own card, as the original style shows an app that has no banner.
        Bitmap tile = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas t = new Canvas(tile);
        t.drawColor("clear".equals(style) ? plateAlpha(glass) << 24 | 0x2C2C30
                : "dark".equals(style) ? 0xFF1C1C1E : 0xFF000000 | shade(accent, 0f));
        t.drawBitmap(out, 0, 0, null);
        out.recycle();
        TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        text.setColor("tinted".equals(style) ? 0xFF000000 | shade(accent, 0.9f) : Color.WHITE);
        text.setTextSize(30);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        CharSequence name = TextUtils.ellipsize(label == null ? "" : label, text, W - 32, TextUtils.TruncateAt.END);
        t.drawText(name.toString(), W / 2f, 156, text);
        return tile;
    }

    /** The colour around the artwork's edge when the edge is one opaque colour, else 0. */
    static int flatBackground(int[] px) {
        int first = px[W * 2 + 2];
        if (first >>> 24 < 250) return 0;
        int same = 0, total = 0;
        for (int x = 2; x < W - 2; x += 6) {
            if (distance(px[W * 2 + x], first) < 40) same++;
            if (distance(px[W * (H - 3) + x], first) < 40) same++;
            total += 2;
        }
        for (int y = 2; y < H - 2; y += 6) {
            if (distance(px[W * y + 2], first) < 40) same++;
            if (distance(px[W * y + W - 3], first) < 40) same++;
            total += 2;
        }
        return same >= total * 0.85f ? first : 0;
    }

    /** The largest difference of any colour channel. */
    static int distance(int a, int b) {
        int r = Math.abs((a >> 16 & 255) - (b >> 16 & 255));
        int g = Math.abs((a >> 8 & 255) - (b >> 8 & 255));
        return Math.max(r, Math.max(g, Math.abs((a & 255) - (b & 255))));
    }

    static float luminance(int p) {
        return (0.2126f * (p >> 16 & 255) + 0.7152f * (p >> 8 & 255) + 0.0722f * (p & 255)) / 255f;
    }

    /** A clear tile's plate: barely there on clear glass, a solid sheet on frosted. */
    static int plateAlpha(int glass) {
        return Math.round(255 * (0.30f + 0.50f * glass / 100f));
    }

    static void recolour(int[] px, int background, String style, int accent, int glass, boolean wide) {
        boolean plate = background != 0, light = plate && luminance(background) > 0.5f;
        float base = plate ? luminance(background) : 0f;
        for (int i = 0; i < px.length; i++) {
            int p = px[i], a = p >>> 24;
            if (a == 0) continue;
            float lum = luminance(p);
            // How much of a mark this pixel is: 0 on the plate, 1 well away from its colour.
            float mark = plate ? Math.max(0f, Math.min(1f, (distance(p, background) - 12) / 60f)) : 1f;
            if (plate) {
                // A red logo and the grey of its plate can be equally bright: hold them apart.
                lum = base + (lum - base) * 1.4f;
                lum = light ? Math.min(lum, base - 0.5f * mark) : Math.max(lum, base + 0.5f * mark);
                lum = Math.max(0f, Math.min(1f, lum));
            }
            if ("clear".equals(style)) {
                int grey = Math.round(255 * lum);
                float solid = !plate ? (wide ? 0.82f : 1f) : mark + (1f - mark) * plateAlpha(glass) / 255f;
                px[i] = Math.round(a * solid) << 24 | grey << 16 | grey << 8 | grey;
                continue;
            }
            // Dark and tinted: the plate goes dark whatever it was, and the marks light.
            float v = plate ? Math.max(0f, Math.min(1f, Math.abs(lum - base) / Math.max(0.35f, light ? base : 1f - base)))
                    : lum;
            if ("tinted".equals(style)) {
                px[i] = a << 24 | shade(accent, plate || !wide ? v : v * 0.85f);
            } else {
                int grey = Math.round(plate || !wide ? 28 + 212 * v : 150 * v + 10);
                px[i] = a << 24 | grey << 16 | grey << 8 | Math.min(255, grey + 3);
            }
        }
    }

    /** From a dark shade of the app's colour (0) to a light one (1), as rgb without alpha. */
    static int shade(int accent, float t) {
        return channel(accent >> 16 & 255, t) << 16 | channel(accent >> 8 & 255, t) << 8 | channel(accent & 255, t);
    }

    private static int channel(int c, float t) {
        float dark = c * 0.28f + 8, bright = c + (255 - c) * 0.55f;
        return Math.max(0, Math.min(255, Math.round(dark + (bright - dark) * Math.max(0f, Math.min(1f, t)))));
    }

    /** The fine line round a restyled tile. */
    static int rim(String style) {
        return "clear".equals(style) ? 0x80FFFFFF : 0x40FFFFFF;
    }
}
