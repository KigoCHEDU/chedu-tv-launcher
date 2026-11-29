package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.BitmapShader;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Launcher settings' live previews: a dock row at its real size, one app tile, or the whole home screen in small. */
public final class HomePreview extends View {
    static final int ROW = 0, ICON = 1, SCREEN = 2;

    private static final java.util.concurrent.ExecutorService ART = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "preview-art");
        t.setDaemon(true);
        return t;
    });

    /** An app the previews draw. */
    static final class App {
        final String label;
        final Drawable art;
        final int accent;
        private final Map<String, BitmapShader> styled = new HashMap<>();
        private final java.util.Set<String> making = new java.util.HashSet<>();

        App(String label, Drawable art, int accent) {
            this.label = label;
            this.art = art;
            this.accent = accent;
        }

        /** This app's tile in a style, or null until it has been drawn off the UI thread. */
        BitmapShader in(String style, int glass, View asking) {
            // Only a clear tile follows the glass; keep one picture of it, not one per step of the slider.
            String key = "clear".equals(style) ? "clear" + glass : style;
            BitmapShader ready = styled.get(key);
            if (ready != null || !making.add(key)) return ready != null ? ready : any(style);
            ART.execute(() -> {
                Bitmap b = "default".equals(style) ? plain() : StyledArt.make(art, label, style, accent, glass);
                asking.post(() -> {
                    making.remove(key);
                    if ("clear".equals(style)) styled.keySet().removeIf(k -> k.startsWith("clear"));
                    styled.put(key, new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                    asking.invalidate();
                });
            });
            return any(style);
        }

        /** While a clear tile is redrawn for another glass, the one it replaces. */
        private BitmapShader any(String style) {
            for (Map.Entry<String, BitmapShader> e : styled.entrySet()) if (e.getKey().startsWith(style)) return e.getValue();
            return null;
        }

        /** The artwork as Home shows it: a wide banner fills the tile, anything else sits on a dark card with its name. */
        private Bitmap plain() {
            if (art != null && AppAdapter.isBannerShaped(art.getIntrinsicWidth(), art.getIntrinsicHeight())) {
                Bitmap b = Bitmap.createBitmap(StyledArt.W, StyledArt.H, Bitmap.Config.ARGB_8888);
                Drawable d = art.getConstantState() != null ? art.getConstantState().newDrawable().mutate() : art;
                d.setBounds(0, 0, StyledArt.W, StyledArt.H);
                d.draw(new Canvas(b));
                return b;
            }
            Bitmap b = Bitmap.createBitmap(StyledArt.W, StyledArt.H, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.drawColor(0xFF1C1C1E);
            if (art != null) {
                Drawable d = art.getConstantState() != null ? art.getConstantState().newDrawable().mutate() : art;
                d.setBounds(112, 18, 208, 114);
                d.draw(c);
            }
            TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            t.setColor(0xFFFFFFFF);
            t.setTextSize(30);
            t.setTextAlign(Paint.Align.CENTER);
            c.drawText(TextUtils.ellipsize(label, t, StyledArt.W - 32, TextUtils.TruncateAt.END).toString(), 160, 156, t);
            return b;
        }
    }

    /** What every preview on the screen shows; the activity changes it and invalidates them. */
    static final class Model {
        List<App> apps = new ArrayList<>();
        int sample, columns = 6, rows, fill;
        String style = "default", position = "bottom";
        boolean names, fixed = true;
        /** The background as settings show it, shaded, and its blur for the glass. */
        Bitmap backdrop, blurred;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private final Frost frost = new Frost();
    private Bitmap frosted, shownBackdrop;
    private BitmapShader backdropShader;
    private final Matrix matrix = new Matrix();
    private int frostW, frostH;
    private Model model;
    private int mode;

    HomePreview(Context c) {
        this(c, null);
    }

    public HomePreview(Context c, AttributeSet a) {
        super(c, a);
        density = getResources().getDisplayMetrics().density;
    }

    void set(Model model, int mode) {
        this.model = model;
        this.mode = mode;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        // The whole screen keeps the TV's shape.
        if (mode == SCREEN) {
            int w = Math.min(getMeasuredWidth(), getMeasuredHeight() * 16 / 9);
            setMeasuredDimension(w, w * 9 / 16);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        if (model == null || model.apps.isEmpty()) return;
        drawBackdrop(c);
        if (mode == ROW) drawRow(c, 0, 0, getWidth(), getHeight(), density);
        else if (mode == ICON) drawSample(c);
        else drawScreen(c);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density);
        paint.setColor(0x52FFFFFF);
        rect.set(density / 2, density / 2, getWidth() - density / 2, getHeight() - density / 2);
        c.drawRoundRect(rect, 14 * density, 14 * density, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawBackdrop(Canvas c) {
        if (frosted != model.blurred || frostW != getWidth() || frostH != getHeight()) {
            frosted = model.blurred;
            frostW = getWidth();
            frostH = getHeight();
            frost.setBackground(frosted, frostW, frostH);
        }
        if (shownBackdrop != model.backdrop) {
            shownBackdrop = model.backdrop;
            backdropShader = shownBackdrop == null ? null : new BitmapShader(shownBackdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        }
        rect.set(0, 0, getWidth(), getHeight());
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF101014);
        if (backdropShader != null) {
            float s = Math.max(getWidth() / (float) shownBackdrop.getWidth(), getHeight() / (float) shownBackdrop.getHeight());
            matrix.setScale(s, s);
            matrix.postTranslate((getWidth() - shownBackdrop.getWidth() * s) / 2, (getHeight() - shownBackdrop.getHeight() * s) / 2);
            backdropShader.setLocalMatrix(matrix);
            paint.setShader(backdropShader);
        }
        c.drawRoundRect(rect, 14 * density, 14 * density, paint);
        paint.setShader(null);
    }

    /** One dock row at scale k (px per dp), centred in the box, with its band. */
    private void drawRow(Canvas c, float x, float y, float w, float h, float k) {
        float side = 28 * k, cell = (w - 2 * side) / model.columns;
        float tw = Math.min(180 * k, (cell - 12 * k) / 1.1f), th = tw * 101 / 180;
        float top = y + (h - th) / 2f - (model.names ? 9 * k : 0);
        band(c, x + side - 14 * k, top - 14 * k, x + w - side + 14 * k, top + th + (model.names ? 32 : 14) * k, k);
        for (int i = 0; i < model.columns; i++) {
            tile(c, i, x + side + cell * i + (cell - tw) / 2, top, tw, th, k, model.names);
        }
    }

    private void drawSample(Canvas c) {
        float th = getHeight() - 36 * density, tw = th * 16 / 9;
        tile(c, model.sample, (getWidth() - tw) / 2, 18 * density, tw, th, density, false);
    }

    private void drawScreen(Canvas c) {
        float k = getWidth() / 960f, w = getWidth(), h = getHeight();
        paint.setColor(0xFFFFFFFF);
        text.setColor(0xFFFFFFFF);
        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(34 * k);
        c.drawText("8:48", 56 * k, 62 * k, text);
        text.setTextSize(13 * k);
        c.drawText("SATURDAY 21 NOVEMBER", 184 * k, 60 * k, text);
        paint.setColor(0x66FFFFFF);
        for (int i = 0; i < 3; i++) c.drawCircle(w - (73 + 42 * i) * k, 49 * k, 17 * k, paint);
        text.setTextSize(60 * k);
        String name = model.apps.get(0).label;
        boolean vertical = "left".equals(model.position) || "right".equals(model.position);
        if (vertical) {
            float top = 90 * k, area = h - top - 26 * k, cell = area / model.columns;
            float th = Math.min(84 * k, (cell - 8 * k) / 1.1f), tw = th * 180 / 101, strip = tw + 44 * k;
            float x = "left".equals(model.position) ? 56 * k : w - 56 * k - strip;
            band(c, x, top - 6 * k, x + strip, h - 20 * k, k);
            for (int i = 0; i < model.columns; i++) {
                tile(c, i, x + 22 * k, top + cell * i + (cell - th) / 2, tw, th, k, false);
            }
            c.drawText(name, "left".equals(model.position) ? x + strip + 40 * k : 68 * k, h - 80 * k, text);
            return;
        }
        float cell = (w - 112 * k) / model.columns;
        float th = Math.min(180 * k, (cell - 12 * k) / 1.1f) * 101 / 180;
        float box = th + (model.names ? 60 : 44) * k;
        if ("top".equals(model.position)) {
            drawRow(c, 28 * k, 84 * k, w - 56 * k, box, k);
            c.drawText(name, 68 * k, 84 * k + box + 90 * k, text);
            return;
        }
        int rows = model.fixed ? 0 : model.rows;
        float item = th + 45 * k, dockTop = h - 12 * k - box - rows * item;
        dockTop = Math.max(dockTop, 160 * k);
        c.drawText(name, 68 * k, dockTop - 30 * k, text);
        drawRow(c, 28 * k, dockTop, w - 56 * k, box, k);
        float tw = th * 180 / 101;
        for (int r = 0; r < rows; r++) {
            for (int i = 0; i < model.columns; i++) {
                tile(c, model.columns * (r + 1) + i, 56 * k + cell * i + (cell - tw) / 2,
                        dockTop + box + 10 * k + r * item, tw, th, k, model.names);
            }
        }
    }

    private void band(Canvas c, float l, float t, float r, float b, float k) {
        rect.set(l, t, r, b);
        frost.setLevel(model.fill);
        frost.draw(c, rect, 26 * k, 0, 0, Frost.DOCK, k);
    }

    private void tile(Canvas c, int i, float x, float y, float w, float h, float k, boolean named) {
        App app = model.apps.get(Math.floorMod(i, model.apps.size()));
        float r = w * 0.07f + 2 * k;
        rect.set(x, y, x + w, y + h);
        BitmapShader art = app.in(model.style, model.fill, this);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(art == null ? 0x40FFFFFF : 0xFFFFFFFF);
        if (art != null) {
            matrix.setScale(w / StyledArt.W, h / StyledArt.H);
            matrix.postTranslate(x, y);
            art.setLocalMatrix(matrix);
            paint.setShader(art);
        }
        c.drawRoundRect(rect, r, r, paint);
        paint.setShader(null);
        if (!"default".equals(model.style)) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, k));
            paint.setColor(StyledArt.rim(model.style));
            c.drawRoundRect(rect, r, r, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        if (!named) return;
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xE6FFFFFF);
        text.setTextSize(13 * k);
        c.drawText(TextUtils.ellipsize(app.label, text, w, TextUtils.TruncateAt.END).toString(), x + w / 2, y + h + 18 * k, text);
        text.setTextAlign(Paint.Align.LEFT);
    }
}
