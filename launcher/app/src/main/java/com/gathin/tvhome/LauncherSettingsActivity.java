package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.Space;
import java.util.ArrayDeque;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Remote-friendly settings owned by the launcher: categories, the options in each, and one screen per option with its
 * live preview. Every choice is kept in a draft, written by Save or by leaving with the Home button; Back asks first.
 */
public final class LauncherSettingsActivity extends Activity {
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // locale
    }

    static final String EXTRA_REORDER = "com.gathin.tvhome.extra.REORDER_FROM_SETTINGS";
    private static final int PICK_PICTURE_REQUEST = 41, PREVIEW_PERMISSION = 42;
    private static final String[] CLOCK_FORMATS = {"system", "12", "24"};
    private static final String PICKED = "picked-";
    /** The background wheel's options, in order. */
    private static final int APP_ART = 0, PREVIEW = 1, WALLPAPERS = 2, PICTURES = 3, IMAGES = 4, DRIVE = 5;
    /** A draft entry that takes the choice away again. */
    private static final Object REMOVE = new Object();

    private SharedPreferences choices;
    private final Map<String, Object> draft = new HashMap<>();
    private final HomePreview.Model model = new HomePreview.Model();
    private final List<HomePreview> previews = new ArrayList<>();
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private String clockFormat;
    private boolean animations, advancedEffects;
    private int source;
    /** Which picture decode is the latest; an older one that finishes late is dropped. */
    private volatile int decodeId;
    /** The pictures in the wallpaper folder, read once; null until then. */
    private List<File> allPictures;
    private Runnable backdropRequest;
    private String backdropShown;
    /** The last few backgrounds made, with their blur, so rolling back to one is immediate. */
    private final Map<String, Bitmap[]> backdrops = new java.util.LinkedHashMap<String, Bitmap[]>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Bitmap[]> eldest) {
            return size() > 4;
        }
    };
    private ImageView backdropView;
    private volatile Drawable appArtwork;
    private Config config;

    // Pages: the categories, each category's options, then one page per option.
    private static final int ROOT = 0, APPS = 1, DOCK = 2, LOOK = 3, MOTION = 4, HOME = 5, ICON_SIZE = 10, ICON_STYLE = 11, NAMES = 12,
            LOCATION = 20, SCROLLING = 21, ROWS = 22, BACKGROUND = 30, GLASS = 31, CLOCK = 32, TV_WALLPAPERS = 33, TV_PICTURES = 34;
    private final ArrayDeque<Integer> path = new ArrayDeque<>();
    /** The row each menu was left on, so Back returns to it. */
    private final Map<Integer, Integer> lastRow = new HashMap<>();
    private final Frost frost = new Frost();
    private LinearLayout page;
    /** Updates the open page after a choice. */
    private Runnable onRefresh;
    private float density;
    private TextView backdropHint;
    /** Where the background wheel was left, and the background being looked at but not chosen: "app" or a file's name. */
    private int wheelAt = -1;
    private String preview;
    /** A page or dialog opened from here is coming up: that is not leaving. */
    private boolean openingPage;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_launcher_settings);
        density = getResources().getDisplayMetrics().density;
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        config = Config.load(this);
        backdropView = findViewById(R.id.settingsBackdrop);
        page = findViewById(R.id.settingsPage);
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        getWindow().setBackgroundDrawable(null);   // the page's own background covers it
        bind(config);
        path.push(ROOT);
        show();
        // Reading every app's artwork and the wallpaper folder takes most of a second on a TV: not before the page shows.
        decoder.execute(() -> {
            final List<File> files = scanPictures();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                allPictures = files;
                if (path.peek() == TV_WALLPAPERS || path.peek() == TV_PICTURES) show();
                showBackdrop();
            });
            final List<HomePreview.App> apps = loadApps(config);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                model.apps.addAll(apps);
                showBackdrop();
                if (path.peek() >= ICON_SIZE && path.peek() < BACKGROUND || path.peek() == GLASS) show();
            });
        });
    }

    @Override
    protected void onDestroy() {
        decoder.shutdownNow();
        super.onDestroy();
    }

    /** Up one page; from the categories, out, asking first when there are choices that were not saved. */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (path.size() > 1) {
            path.pop();
            preview = null;   // looked at, not chosen
            show();
            showBackdrop();
            return;
        }
        if (draft.isEmpty()) {
            super.onBackPressed();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.save_question)
                .setPositiveButton(R.string.save_yes, (d, w) -> save())
                .setNegativeButton(R.string.save_no, (d, w) -> finish())
                .setNeutralButton(android.R.string.cancel, null)
                .show();
    }

    /** Takes the values shown from a configuration: the one saved, or the theme's own after Follow theme. */
    private void bind(Config config) {
        model.columns = Math.max(4, Math.min(8, config.columns));
        model.rows = Math.max(0, Math.min(3, config.rowsBelowDock));
        model.fill = config.dockFill;
        model.style = config.tileStyle;
        model.names = config.alwaysShowNames;
        model.fixed = config.singleRow;
        model.position = config.dockPosition;
        clockFormat = config.clockFormat;
        animations = config.animations;
        advancedEffects = config.animations && config.advancedEffects;
        String wallpaper = text(Config.WALLPAPER_CHOICE_KEY, null);
        source = "preview".equals(text(Config.BACKDROP_KEY, "app")) ? PREVIEW
                : !"wallpaper".equals(text(Config.BACKDROP_KEY, "app")) ? APP_ART
                : wallpaper != null && wallpaper.startsWith(PICKED) ? PICTURES : WALLPAPERS;
        frost.setLevel(model.fill);
    }

    // ---- pages -----------------------------------------------------------------------------------

    private void show() {
        int id = path.peek();
        page.removeAllViews();
        previews.clear();
        onRefresh = null;
        backdropHint = null;
        TextView title = new TextView(this);
        title.setText(title(id));
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(32);
        page.addView(title, size(MATCH, WRAP, 0));
        if (id < ICON_SIZE) list(id);
        else option(id);
        refresh();
    }

    private void open(int id) {
        View focus = getCurrentFocus();
        if (focus != null) lastRow.put(path.peek(), page.indexOfChild(focus));
        path.push(id);
        show();
    }

    private String title(int id) {
        switch (id) {
            case APPS: return getString(R.string.cat_apps);
            case DOCK: return getString(R.string.dock_mode_label);
            case LOOK: return getString(R.string.cat_appearance);
            case MOTION: return getString(R.string.cat_motion);
            case HOME: return getString(R.string.cat_home);
            case ICON_SIZE: return getString(R.string.opt_icon_size);
            case ICON_STYLE: return getString(R.string.tile_style_label);
            case NAMES: return getString(R.string.names_label);
            case LOCATION: return getString(R.string.dock_location_label);
            case SCROLLING: return getString(R.string.opt_scrolling);
            case ROWS: return getString(R.string.rows_below_dock_label);
            case BACKGROUND: return getString(R.string.backdrop_label);
            case GLASS: return getString(R.string.opt_glass);
            case TV_WALLPAPERS: return getString(R.string.wp_tv_wallpapers);
            case TV_PICTURES: return getString(R.string.wp_pictures);
            case CLOCK: return getString(R.string.dream_name);
            default: return getString(R.string.launcher_settings);
        }
    }

    /** A menu: categories, or the options of one. */
    private void list(int id) {
        if (id == ROOT) {
            menu(APPS, getString(R.string.cat_apps_sum));
            menu(DOCK, getString(R.string.cat_dock_sum));
            menu(LOOK, getString(R.string.cat_appearance_sum));
            menu(MOTION, getString(R.string.cat_motion_sum));
            menu(HOME, getString(R.string.cat_home_sum));
        } else if (id == APPS) {
            menu(ICON_SIZE, getString(R.string.per_row, model.columns));
            menu(ICON_STYLE, styleName());
            menu(NAMES, getString(model.names ? R.string.on : R.string.off));
        } else if (id == DOCK) {
            menu(LOCATION, positionName());
            menu(SCROLLING, getString(model.fixed ? R.string.dock_mode_fixed : R.string.dock_mode_scroll));
            menu(ROWS, String.valueOf(model.rows));
            menu(GLASS, getString(R.string.percent, model.fill));
        } else if (id == LOOK) {
            menu(BACKGROUND, backgroundName());
            menu(GLASS, getString(R.string.percent, model.fill));
            menu(CLOCK, clockNames()[Math.max(0, Arrays.asList(CLOCK_FORMATS).indexOf(clockFormat))]);
        } else if (id == MOTION) {
            motionRows();
        } else {
            homeRows();
        }
        Space gap = new Space(this);
        page.addView(gap, size(MATCH, 6, 0));
        TextView save = row(getString(R.string.save_settings), null);
        save.setGravity(Gravity.CENTER);
        save.setTypeface(save.getTypeface(), Typeface.BOLD);
        save.setOnClickListener(v -> save());
        Integer at = lastRow.get(id);
        View focus = at != null && at >= 0 && at < page.getChildCount() ? page.getChildAt(at) : page.getChildAt(1);
        focus.requestFocus();
    }

    private void motionRows() {
        SwitchRow anim = switchRow(), extra = switchRow();
        anim.setOnClickListener(v -> {
            animations = !animations;
            if (!animations) advancedEffects = false;
            draft.put("advanced_effects", advancedEffects);
            put("animations", animations);
        });
        extra.setOnClickListener(v -> {
            if (advancedEffects) {
                setAdvanced(false);
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle(R.string.advanced_effects)
                    .setMessage(R.string.advanced_effects_warning)
                    .setPositiveButton(R.string.enable, (dialog, which) -> setAdvanced(true))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });
        note(R.string.advanced_effects_warning);
        onRefresh = () -> {
            anim.setText(getString(R.string.animations_state, getString(animations ? R.string.on : R.string.off)));
            anim.setOn(animations);
            extra.setText(getString(R.string.advanced_effects_state, getString(advancedEffects ? R.string.on : R.string.off)));
            extra.setOn(advancedEffects);
            extra.setEnabled(animations);
            extra.setAlpha(animations ? 1f : 0.5f);
        };
    }

    private void homeRows() {
        if (config.launcherSettingsButton) row(getString(R.string.reorder), null).setOnClickListener(v -> {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_REORDER, true));
            finish();
        });
        if (config.openOnStartChoice) {
            TextView start = row("", null);
            start.setOnClickListener(v -> showOpenOnStartPicker());
            onRefresh = () -> start.setText(getString(R.string.open_on_start_state, openOnStartLabel()));
        }
        row(getString(R.string.home_settings), null).setOnClickListener(v -> open(new Intent(this, HomeSettingsActivity.class)));
        note(R.string.home_settings_help);
        row(getString(R.string.tv_settings), null).setOnClickListener(v -> open(SystemSettings.intent(this, Settings.ACTION_SETTINGS)));
        row(getString(R.string.follow_theme), null).setOnClickListener(v -> {
            if (hasOnTvChoices()) followTheme();
        });
        note(R.string.follow_theme_hint);
    }

    /** One option filling the screen: its control on top, its preview below. */
    private void option(int id) {
        if (id == ICON_SIZE) {
            TextView value = value();
            slider(4, 8, 1, model.columns, v -> {
                model.columns = v;
                put("columns", v);
            });
            preview(HomePreview.ROW);
            onRefresh = () -> value.setText(getString(R.string.per_row, model.columns));
        } else if (id == ICON_STYLE) {
            segment(strings(R.string.tile_style_default, R.string.tile_style_tinted, R.string.tile_style_clear,
                    R.string.tile_style_dark), Math.max(0, Arrays.asList(Config.TILE_STYLES).indexOf(model.style)), false, i -> {
                model.style = Config.TILE_STYLES[i];
                put(Config.TILE_STYLE_KEY, model.style);
            });
            String[] names = new String[Math.max(1, model.apps.size())];
            names[0] = "";
            for (int i = 0; i < model.apps.size(); i++) names[i] = model.apps.get(i).label;
            segment(names, model.sample, true, i -> {
                model.sample = i;
                refresh();
            });
            preview(HomePreview.ICON);
        } else if (id == NAMES) {
            SwitchRow names = switchRow();
            names.setText(R.string.names_label);
            names.setOnClickListener(v -> {
                model.names = !model.names;
                put(Config.NAMES_KEY, model.names);
            });
            preview(HomePreview.ROW);
            onRefresh = () -> names.setOn(model.names);
        } else if (id == LOCATION) {
            segment(strings(R.string.dock_bottom, R.string.dock_top, R.string.dock_left, R.string.dock_right),
                    Arrays.asList(Config.DOCK_POSITIONS).indexOf(model.position), false, i -> {
                model.position = Config.DOCK_POSITIONS[i];
                if (i != 0 && !model.fixed) {
                    model.fixed = true;
                    draft.put(Config.FIXED_DOCK_KEY, true);
                }
                put(Config.DOCK_POSITION_KEY, model.position);
            });
            preview(HomePreview.SCREEN);
        } else if (id == SCROLLING) {
            segment(strings(R.string.dock_mode_fixed, R.string.dock_mode_scroll), model.fixed ? 0 : 1, false, i -> {
                model.fixed = i == 0;
                if (!model.fixed && !"bottom".equals(model.position)) {
                    model.position = "bottom";
                    draft.put(Config.DOCK_POSITION_KEY, "bottom");
                }
                put(Config.FIXED_DOCK_KEY, model.fixed);
            });
            note(R.string.scroll_hint_bottom);
            preview(HomePreview.SCREEN);
        } else if (id == ROWS) {
            TextView value = value();
            slider(0, 3, 1, model.rows, v -> {
                model.rows = v;
                put(Config.ROWS_BELOW_DOCK_KEY, v);
            });
            if (model.fixed) note(R.string.rows_hint_fixed);
            preview(HomePreview.SCREEN);
            onRefresh = () -> value.setText(String.valueOf(model.rows));
        } else if (id == GLASS) {
            TextView value = value();
            slider(0, 100, 10, model.fill, v -> {
                model.fill = v;
                frost.setLevel(v);
                put(Config.DOCK_FILL_KEY, v);
            });
            preview(HomePreview.ROW);
            onRefresh = () -> {
                value.setText(getString(model.fill == 0 ? R.string.glass_clear : model.fill == 100 ? R.string.glass_frosted
                        : R.string.glass_between, model.fill));
            };
        } else if (id == CLOCK) {
            segment(clockNames(), Math.max(0, Arrays.asList(CLOCK_FORMATS).indexOf(clockFormat)), false, i -> {
                clockFormat = CLOCK_FORMATS[i];
                put(Config.CLOCK_FORMAT_KEY, clockFormat);
            });
            TextView time = new TextView(this);
            time.setTextColor(0xFFFFFFFF);
            time.setTextSize(96);
            time.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = size(MATCH, 0, 0);
            lp.weight = 1;
            page.addView(time, lp);
            onRefresh = () -> {
                boolean day = "24".equals(clockFormat)
                        || "system".equals(clockFormat) && android.text.format.DateFormat.is24HourFormat(this);
                time.setText(android.text.format.DateFormat.format(day ? "HH:mm" : "h:mm a", new java.util.Date()));
            };
        } else if (id == BACKGROUND) {
            background();
            return;
        } else {
            pictureWheel(id);
            return;
        }
        View focus = page.getChildAt(1);
        for (int i = 1; i < page.getChildCount(); i++) {
            if (page.getChildAt(i).isFocusable()) {
                focus = page.getChildAt(i);
                break;
            }
        }
        focus.requestFocus();
    }

    private String backgroundName() {
        String file = text(Config.WALLPAPER_CHOICE_KEY, null);
        if (source == PREVIEW) return getString(R.string.backdrop_preview);
        return source == APP_ART || file == null ? getString(R.string.backdrop_app) : file.startsWith(PICKED)
                ? getString(R.string.wp_pictures) : title(file, 0);
    }

    /** Where the background comes from. Rolling only shows it; OK takes it, or opens the pictures of that kind. */
    private void background() {
        String[] names = strings(R.string.backdrop_app, R.string.backdrop_preview, R.string.wp_tv_wallpapers, R.string.wp_pictures,
                R.string.wp_google_images, R.string.wp_google_drive);
        names[source] = getString(R.string.wp_chosen, names[source]);
        names[WALLPAPERS] += "  \u203A";
        names[PICTURES] += "  \u203A";
        wheel(Arrays.asList(names), wheelAt < 0 ? source : wheelAt, this::rollSource, this::openSource);
        hintFor(wheelAt < 0 ? source : wheelAt);
    }

    /** The pictures of one kind: rolling shows each behind the page, OK takes it. */
    private void pictureWheel(int id) {
        final boolean picked = id == TV_PICTURES;
        final List<File> images = pictures(picked ? PICTURES : WALLPAPERS);
        final List<String> names = new ArrayList<>();
        if (picked) names.add(getString(R.string.wp_choose));
        final int first = names.size();
        String chosen = source == APP_ART || source == PREVIEW ? null : text(Config.WALLPAPER_CHOICE_KEY, null);
        int at = 0;
        for (int i = 0; i < images.size(); i++) {
            String file = images.get(i).getName(), name = title(file, i);
            if (file.equals(chosen)) at = first + i;
            names.add(file.equals(chosen) ? getString(R.string.wp_chosen, name) : name);
        }
        if (names.isEmpty()) {
            note(allPictures == null ? R.string.wp_loading : R.string.wp_empty_hint);
            return;
        }
        final WheelView.OnRoll look = i -> {
            preview = i < first ? null : images.get(i - first).getName();
            showBackdrop();
        };
        wheel(names, at, look, i -> {
            if (i < first) {
                pickPicture();
                return;
            }
            source = picked ? PICTURES : WALLPAPERS;
            preview = null;
            draft.put(Config.BACKDROP_KEY, "wallpaper");
            put(Config.WALLPAPER_CHOICE_KEY, images.get(i - first).getName());
            path.pop();
            show();
            showBackdrop();
        });
        backdropHint.setText(R.string.wheel_hint);
        look.onRoll(at);
    }

    private void wheel(List<String> names, int at, WheelView.OnRoll roll, WheelView.OnRoll pick) {
        WheelView w = new WheelView(this);
        w.setSmooth(animations);
        w.set(names, at, roll, pick);
        LinearLayout.LayoutParams lp = size(MATCH, 0, 10);
        lp.weight = 1;
        page.addView(w, lp);
        backdropHint = note(R.string.wheel_hint);
        backdropHint.setGravity(Gravity.CENTER);
        w.requestFocus();
    }

    private void hintFor(int at) {
        backdropHint.setText(at == APP_ART ? R.string.wheel_hint : at == PREVIEW ? R.string.preview_hint : at == IMAGES || at == DRIVE ? R.string.wp_web_short : R.string.wp_open_hint);
    }

    private String[] clockNames() {
        return strings(R.string.clock_format_system, R.string.clock_format_12, R.string.clock_format_24);
    }

    private String styleName() {
        return strings(R.string.tile_style_default, R.string.tile_style_tinted, R.string.tile_style_clear,
                R.string.tile_style_dark)[Math.max(0, Arrays.asList(Config.TILE_STYLES).indexOf(model.style))];
    }

    private String positionName() {
        return strings(R.string.dock_bottom, R.string.dock_top, R.string.dock_left,
                R.string.dock_right)[Math.max(0, Arrays.asList(Config.DOCK_POSITIONS).indexOf(model.position))];
    }

    // ---- building blocks -------------------------------------------------------------------------

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private int dp(float v) {
        return Math.round(v * density);
    }

    /** Width, height and the space above, in dp (MATCH and WRAP as they are). */
    private LinearLayout.LayoutParams size(int w, int h, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w > 0 ? dp(w) : w, h > 0 ? dp(h) : h);
        lp.topMargin = dp(top);
        return lp;
    }

    /** A glass row: white-rimmed and brighter while focused. */
    private void glass(TextView v) {
        GradientDrawable on = new GradientDrawable();
        on.setColor(0xE6FFFFFF);
        on.setCornerRadius(16 * density);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, on);
        states.addState(new int[]{}, new FrostDrawable(frost, v, Frost.PANEL, 16 * density));
        v.setBackground(states);
        v.setPaddingRelative(dp(20), 0, dp(20), 0);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{0xFF111114, 0xFFFFFFFF}));
        v.setTextSize(19);
        v.setFocusable(true);
        v.setClickable(true);
        v.setDefaultFocusHighlightEnabled(false);
    }

    private TextView row(String title, String value) {
        TextView v = value == null ? new TextView(this) : new MenuRow(this, value);
        glass(v);
        v.setText(title);
        page.addView(v, size(MATCH, 56, page.getChildCount() == 1 ? 22 : 10));
        return v;
    }

    private void menu(int id, String value) {
        row(title(id), value).setOnClickListener(v -> open(id));
    }

    private SwitchRow switchRow() {
        SwitchRow v = new SwitchRow(this);
        glass(v);
        page.addView(v, size(MATCH, 56, page.getChildCount() == 1 ? 22 : 10));
        return v;
    }

    private TextView note(int text) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextColor(0xCCFFFFFF);
        v.setTextSize(14);
        page.addView(v, size(MATCH, WRAP, 8));
        return v;
    }

    private TextView value() {
        TextView v = new TextView(this);
        v.setTextColor(0xFFFFFFFF);
        v.setTextSize(20);
        v.setGravity(Gravity.CENTER);
        page.addView(v, size(MATCH, WRAP, 12));
        return v;
    }

    private void slider(int min, int max, int step, int value, LineSlider.OnChange change) {
        LineSlider v = new LineSlider(this);
        v.set(min, max, step, value, change);
        page.addView(v, size(MATCH, 48, 4));
    }

    private void segment(String[] options, int index, boolean compact, SegmentView.OnChange change) {
        SegmentView v = new SegmentView(this);
        v.set(options, index, compact, change);
        page.addView(v, size(MATCH, 52, 16));
    }

    /** The live preview takes whatever height the controls leave. */
    private void preview(int mode) {
        HomePreview p = new HomePreview(this);
        p.set(model, mode);
        LinearLayout.LayoutParams lp = size(MATCH, 0, 16);
        lp.weight = 1;
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(p, lp);
        previews.add(p);
    }

    private String[] strings(int... ids) {
        String[] out = new String[ids.length];
        for (int i = 0; i < ids.length; i++) out[i] = getString(ids[i]);
        return out;
    }

    /** The dock's apps, then the rest by name: what the previews draw. */
    private List<HomePreview.App> loadApps(Config config) {
        List<HomePreview.App> apps = new ArrayList<>();
        PackageManager pm = getPackageManager();
        List<ResolveInfo> found = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || config.hiddenApps.contains(pkg) || seen.contains(pkg)) continue;
            seen.add(pkg);
            found.add(r);
        }
        Map<ResolveInfo, String> labels = new HashMap<>();
        for (ResolveInfo r : found) labels.put(r, String.valueOf(r.loadLabel(pm)));
        Collections.sort(found, (a, b) -> {
            int da = config.dockApps.indexOf(a.activityInfo.packageName), db = config.dockApps.indexOf(b.activityInfo.packageName);
            if (da != db) return Integer.compare(da < 0 ? 999 : da, db < 0 ? 999 : db);
            return labels.get(a).compareToIgnoreCase(labels.get(b));
        });
        for (ResolveInfo r : found.subList(0, Math.min(24, found.size()))) {
            Drawable banner = null;
            try {
                banner = pm.getActivityBanner(new ComponentName(r.activityInfo.packageName, r.activityInfo.name));
                if (banner == null) banner = pm.getApplicationBanner(r.activityInfo.packageName);
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
            }
            Drawable icon = r.loadIcon(pm);
            boolean wide = banner != null && AppAdapter.isBannerShaped(banner.getIntrinsicWidth(), banner.getIntrinsicHeight());
            apps.add(new HomePreview.App(labels.get(r), wide ? banner : icon, AppAdapter.dominantColor(icon)));
            if (appArtwork == null && wide) appArtwork = banner;
        }
        return apps;
    }

    // ---- background ------------------------------------------------------------------------------

    private void rollSource(int to) {
        wheelAt = to;
        hintFor(to);
        String chosen = text(Config.WALLPAPER_CHOICE_KEY, null);
        if (to == APP_ART || to == PREVIEW) {
            preview = "app";
        } else if (to == WALLPAPERS || to == PICTURES) {
            List<File> images = pictures(to);
            boolean mine = chosen != null && WallpaperRotation.find(images, chosen) != null;
            preview = images.isEmpty() ? null : mine ? chosen : images.get(0).getName();
        } else {
            preview = null;
        }
        showBackdrop();
    }

    private void openSource(int at) {
        wheelAt = at;
        if (at == APP_ART || at == PREVIEW) {
            source = at;
            preview = null;
            put(Config.BACKDROP_KEY, at == PREVIEW ? "preview" : "app");
            // Without it every app shows its artwork; the pictures need the TV's preview listings.
            if (at == PREVIEW && !AppPreviews.allowed(this)) {
                openingPage = true;
                requestPermissions(new String[]{AppPreviews.PERMISSION}, PREVIEW_PERMISSION);
            }
            path.pop();
            wheelAt = -1;
            show();
            showBackdrop();
        } else if (at == WALLPAPERS) {
            open(TV_WALLPAPERS);
        } else if (at == PICTURES) {
            if (pictures(PICTURES).isEmpty()) pickPicture();
            else open(TV_PICTURES);
        } else {
            openWeb(at == IMAGES ? "https://images.google.com" : "https://drive.google.com");
        }
    }

    /** The launcher's own collection, or only the pictures picked on this TV. */
    private List<File> pictures(int from) {
        List<File> images = new ArrayList<>();
        if (allPictures != null) for (File f : allPictures) if (f.getName().startsWith(PICKED) == (from == PICTURES)) images.add(f);
        return images;
    }

    private List<File> scanPictures() {
        File dir = Config.dir(this);
        List<File> images = new ArrayList<>(WallpaperRotation.images(dir == null ? null : new File(dir, "wallpapers")));
        // A theme with a single wallpaper.jpg offers that picture too (Config maps the choice back to it).
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile() && single.length() > 0) images.add(0, single);
        return images;
    }

    /** "04-emerald-lake.jpg" as "Emerald lake"; a picked picture by its number. */
    private String title(String file, int index) {
        if (file.startsWith(PICKED)) return getString(R.string.wp_picture_number, index + 1);
        String name = file.replaceAll("\\.[A-Za-z]+$", "").replaceAll("^\\d+[-_ ]+", "").replace('-', ' ').replace('_', ' ').trim();
        return name.isEmpty() ? file : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private void showBackdrop() {
        final int id = ++decodeId;
        if (backdropRequest != null) backdropView.removeCallbacks(backdropRequest);
        final String chosen = preview != null ? preview : text(Config.WALLPAPER_CHOICE_KEY, null);
        final boolean app = preview != null ? "app".equals(preview)
                : !"wallpaper".equals(text(Config.BACKDROP_KEY, "app")) || chosen == null;
        final File file = app || allPictures == null ? null : WallpaperRotation.find(allPictures, chosen);
        final Drawable art = app ? appArtwork : null;
        if (file == null && art == null) return;
        final String key = app ? "app" : chosen;
        Bitmap[] ready = backdrops.get(key);
        if (ready != null) {
            setBackdrop(key, ready);
            return;
        }
        // Rolling past a picture does not make it, only stopping on it.
        backdropRequest = () -> decoder.execute(() -> {
            if (id != decodeId) return;
            final Bitmap[] made = makeBackdrop(file, art);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                backdrops.put(key, made);
                if (id == decodeId) setBackdrop(key, made);
            });
        });
        backdropView.postDelayed(backdropRequest, backdropShown == null ? 0 : 110);
    }

    /** The background at half the TV's size with the settings' shade in it, so it is one opaque layer; and its blur. */
    private Bitmap[] makeBackdrop(File file, Drawable art) {
        Bitmap out = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFF08080A);
        if (art != null) {
            Frost.drawInto(c, art, true, 1f);
        } else {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), o);
            o.inJustDecodeBounds = false;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            for (o.inSampleSize = 1; o.outWidth / (o.inSampleSize * 2) >= 960; ) o.inSampleSize *= 2;
            Bitmap b = BitmapFactory.decodeFile(file.getPath(), o);
            if (b != null) {
                Frost.drawInto(c, new BitmapDrawable(getResources(), b), true, 1f);
                b.recycle();
            }
        }
        c.drawColor(0x80000000);
        out.setHasAlpha(false);
        Bitmap blur = Frost.of(out);
        out.prepareToDraw();
        return new Bitmap[]{out, blur};
    }

    private void setBackdrop(String key, Bitmap[] made) {
        if (key.equals(backdropShown)) return;
        backdropShown = key;
        model.backdrop = made[0];
        model.blurred = made[1];
        backdropView.setImageBitmap(made[0]);
        ((View) backdropView.getParent()).setBackground(null);
        frost.setBackground(made[1], getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        repaint();
    }

    private void repaint() {
        for (int i = 0; i < page.getChildCount(); i++) page.getChildAt(i).invalidate();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == PREVIEW_PERMISSION && !AppPreviews.allowed(this)) {
            Toast.makeText(this, R.string.preview_denied, Toast.LENGTH_LONG).show();
        }
    }

    private void pickPicture() {
        Intent pick = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try {
            openingPage = true;
            startActivityForResult(pick, PICK_PICTURE_REQUEST);
        } catch (ActivityNotFoundException | SecurityException e) {
            openingPage = false;
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }

    private void openWeb(String url) {
        open(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    }

    /** Copies the picked picture into the wallpapers collection, at most TV size, and shows it. */
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_PICTURE_REQUEST || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        decoder.execute(() -> {
            String name = importPicture(uri);
            final List<File> files = scanPictures();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (name == null) {
                    Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
                    return;
                }
                allPictures = files;
                put(Config.BACKDROP_KEY, "wallpaper");
                source = PICTURES;
                preview = null;
                put(Config.WALLPAPER_CHOICE_KEY, name);
                show();
                showBackdrop();
            });
        });
    }

    /** The collection skips files over 10 MB, so a camera photo is scaled down rather than copied. */
    private String importPicture(Uri uri) {
        File dir = Config.dir(this);
        if (dir == null) return null;
        File folder = new File(dir, "wallpapers");
        if (!folder.isDirectory() && !folder.mkdirs()) return null;
        File out = new File(folder, PICKED + System.currentTimeMillis() + ".jpg");
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            o.inJustDecodeBounds = false;
            for (o.inSampleSize = 1; o.outWidth / (o.inSampleSize * 2) >= 1920; ) o.inSampleSize *= 2;
            Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                b = BitmapFactory.decodeStream(in, null, o);
            }
            if (b == null) return null;
            try (OutputStream os = new FileOutputStream(out)) {
                b.compress(Bitmap.CompressFormat.JPEG, 90, os);
            }
            return out.getName();
        } catch (IOException | RuntimeException e) {
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            return null;
        }
    }

    // ---- other rows ------------------------------------------------------------------------------

    /** Off, then every app with a TV entry point by name. Read on the next boot. */
    private void showOpenOnStartPicker() {
        PackageManager pm = getPackageManager();
        List<String[]> apps = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(tv, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean seen = false;
            for (String[] a : apps) seen |= a[1].equals(pkg);
            if (!seen) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(apps, (a, b) -> a[0].compareToIgnoreCase(b[0]));
        String[] labels = new String[apps.size() + 1];
        labels[0] = getString(R.string.off);
        String current = text(OpenOnStart.KEY, "");
        int checked = 0;
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i)[0];
            if (apps.get(i)[1].equals(current)) checked = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.open_on_start_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    put(OpenOnStart.KEY, which == 0 ? REMOVE : apps.get(which - 1)[1]);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** The picked app's name, its package when it is gone, or Off. */
    private String openOnStartLabel() {
        String pkg = text(OpenOnStart.KEY, "");
        if (pkg.isEmpty()) return getString(R.string.off);
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private void setAdvanced(boolean enabled) {
        advancedEffects = enabled;
        put("advanced_effects", enabled);
    }

    /** Every choice made on this screen; Follow theme takes them all away. */
    private static final String[] ON_TV = {"columns", Config.ROWS_BELOW_DOCK_KEY, "animations", "advanced_effects",
            Config.WALLPAPER_CHOICE_KEY, Config.DOCK_OPACITY_KEY, Config.CLOCK_FORMAT_KEY, Config.TILE_STYLE_KEY,
            Config.NAMES_KEY, Config.FIXED_DOCK_KEY, Config.BACKDROP_KEY, Config.DOCK_POSITION_KEY, Config.DOCK_FILL_KEY,
            OpenOnStart.KEY};

    private void followTheme() {
        for (String key : ON_TV) draft.put(key, REMOVE);
        // The theme's own values, read as if the choices were already gone, then put straight back until Save.
        Map<String, ?> all = choices.getAll();
        SharedPreferences.Editor e = choices.edit();
        for (String key : ON_TV) e.remove(key);
        e.commit();
        Config theme = Config.load(this);
        SharedPreferences.Editor back = choices.edit();
        for (String key : ON_TV) write(back, key, all.get(key));
        back.commit();
        bind(theme);
        showBackdrop();
        show();
    }

    // ---- draft -----------------------------------------------------------------------------------

    private void put(String key, Object value) {
        draft.put(key, value);
        refresh();
    }

    /** A text choice as drafted, else as saved. */
    private String text(String key, String fallback) {
        Object v = draft.get(key);
        if (v == REMOVE) return fallback;
        return v != null ? (String) v : choices.getString(key, fallback);
    }

    private boolean hasOnTvChoices() {
        for (String key : ON_TV) {
            Object v = draft.get(key);
            if (v != REMOVE && (v != null || choices.contains(key))) return true;
        }
        return false;
    }

    private static void write(SharedPreferences.Editor e, String key, Object v) {
        if (v == REMOVE) e.remove(key);
        else if (v instanceof Boolean) e.putBoolean(key, (Boolean) v);
        else if (v instanceof Integer) e.putInt(key, (Integer) v);
        else if (v instanceof String) e.putString(key, (String) v);
    }

    /** Home rebuilds when it next resumes because the change count moved, however these settings are left. */
    private void commit() {
        Object start = draft.get(OpenOnStart.KEY);
        if (start instanceof String) OpenOnStart.skipThisBoot(this);
        SharedPreferences.Editor e = choices.edit();
        for (Map.Entry<String, Object> d : draft.entrySet()) write(e, d.getKey(), d.getValue());
        e.putLong(Config.SETTINGS_REVISION_KEY, choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1);
        e.commit();
        draft.clear();
        setResult(RESULT_OK);
        Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show();
    }

    private void save() {
        commit();
        finish();
    }

    /** The Home button: keep the choices. Runs before Home resumes, which then rebuilds with them. */
    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (!openingPage && !isFinishing() && !draft.isEmpty()) commit();
    }

    @Override
    protected void onResume() {
        super.onResume();
        openingPage = false;
    }

    private void refresh() {
        if (onRefresh != null) onRefresh.run();
        // Only what shows the choice: a control redraws itself, and the rows only when the glass they are made of changed.
        for (HomePreview p : previews) p.invalidate();
        if (path.peek() != null && path.peek() == GLASS) repaint();
    }

    private void open(Intent intent) {
        try {
            openingPage = true;
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            openingPage = false;
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }
}
