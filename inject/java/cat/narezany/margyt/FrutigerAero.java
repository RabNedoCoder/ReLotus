package cat.narezany.margyt;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Procedural Frutiger Aero visual style for LotusTok.
 *
 * Renders authentic early-2000s glossy glass panels, curved upper specular
 * highlights, aqua caustic rim glows, double glass bevels, spherical glass orbs
 * for toggles, and vibrant sky/aurora/bubble backdrops — entirely on Android's
 * {@link Canvas} with zero PNG assets or resource-table edits.
 *
 * Adapts to both light and dark themes and harmonises with {@link Accent#colour()}.
 */
public final class FrutigerAero {

    private FrutigerAero() {}

    public static final String KEY = "frutiger_aero";
    public static final String KEY_GLOSS = "frutiger_aero_gloss";
    public static final String KEY_BACKDROP = "frutiger_aero_backdrop";
    public static final String KEY_BUBBLES = "frutiger_aero_bubbles";
    public static final String KEY_ICONS = "frutiger_aero_icons";

    /** Backdrop styles: Aqua Sky, Emerald Aurora, Deep Ocean, or Glass-only (no backdrop). */
    public static final int BACKDROP_SKY = 0;
    public static final int BACKDROP_AURORA = 1;
    public static final int BACKDROP_OCEAN = 2;
    public static final int BACKDROP_NONE = 3;

    /** Signature Frutiger Aero sky-aqua accent and aurora highlights. */
    public static final int SKY_ACCENT = 0xFF00A8E8;
    public static final int AQUA_GLOW = 0xFF5CE1FF;
    public static final int LIME_AURORA = 0xFF66E878;

    private static volatile Boolean enabled;
    private static volatile Integer glossLevel;
    private static volatile Integer backdropMode;
    private static volatile Boolean bubblesOn;
    private static volatile Boolean iconsOn;

    private static final class Scratch {
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path gloss = new Path();
        final RectF oval = new RectF();

        Scratch() {
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
        }
    }

    private static final ThreadLocal<Scratch> SCRATCH = new ThreadLocal<Scratch>() {
        @Override
        protected Scratch initialValue() {
            return new Scratch();
        }
    };

    // -------------------------------------------------------------- state

    public static boolean isEnabled() {
        if (Version.LITE) return false;
        Boolean cached = enabled;
        if (cached != null) return cached.booleanValue();
        SharedPreferences prefs = prefs();
        boolean value = prefs != null && prefs.getBoolean(KEY, false);
        enabled = Boolean.valueOf(value);
        return value;
    }

    public static void setEnabled(boolean on) {
        if (Version.LITE) on = false;
        enabled = Boolean.valueOf(on);
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY, on).apply();
    }

    /** Gloss & specular highlight intensity (25..100, default 85). */
    public static int glossStrength() {
        Integer cached = glossLevel;
        if (cached != null) return cached.intValue();
        SharedPreferences prefs = prefs();
        int value = prefs == null ? 85 : prefs.getInt(KEY_GLOSS, 85);
        value = Math.max(25, Math.min(100, value));
        glossLevel = Integer.valueOf(value);
        return value;
    }

    public static void setGlossStrength(int percent) {
        int value = Math.max(25, Math.min(100, percent));
        glossLevel = Integer.valueOf(value);
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putInt(KEY_GLOSS, value).apply();
    }

    public static float glossFactor() {
        return glossStrength() / 85f;
    }

    public static int backdropStyle() {
        Integer cached = backdropMode;
        if (cached != null) return cached.intValue();
        SharedPreferences prefs = prefs();
        int value = prefs == null ? BACKDROP_SKY : prefs.getInt(KEY_BACKDROP, BACKDROP_SKY);
        if (value < BACKDROP_SKY || value > BACKDROP_NONE) value = BACKDROP_SKY;
        backdropMode = Integer.valueOf(value);
        return value;
    }

    public static void setBackdropStyle(int style) {
        if (style < BACKDROP_SKY || style > BACKDROP_NONE) style = BACKDROP_SKY;
        backdropMode = Integer.valueOf(style);
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putInt(KEY_BACKDROP, style).apply();
    }

    public static boolean bubblesEnabled() {
        Boolean cached = bubblesOn;
        if (cached != null) return cached.booleanValue();
        SharedPreferences prefs = prefs();
        boolean value = prefs == null || prefs.getBoolean(KEY_BUBBLES, true);
        bubblesOn = Boolean.valueOf(value);
        return value;
    }

    public static void setBubblesEnabled(boolean on) {
        bubblesOn = Boolean.valueOf(on);
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY_BUBBLES, on).apply();
    }

    public static boolean iconsEnabled() {
        if (Version.LITE) return false;
        Boolean cached = iconsOn;
        if (cached != null) return cached.booleanValue();
        SharedPreferences prefs = prefs();
        boolean value = prefs == null || prefs.getBoolean(KEY_ICONS, true);
        iconsOn = Boolean.valueOf(value);
        return value;
    }

    public static void setIconsEnabled(boolean on) {
        iconsOn = Boolean.valueOf(on);
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY_ICONS, on).apply();
    }

    /** Clears all cached flags so tests or reloads re-read SharedPreferences. */
    static void forget() {
        enabled = null;
        glossLevel = null;
        backdropMode = null;
        bubblesOn = null;
        iconsOn = null;
    }

    /**
     * One-tap Frutiger Aero preset: enables the style, 3D glossy icons, soap
     * bubbles backdrop, sky-aqua accent, glossy Aero navigation bar, and the
     * feed/profile/inbox styling so Frutiger Aero appears everywhere at once.
     */
    public static final int PALETTE_VISTA = 0;
    public static final int PALETTE_EMERALD = 1;
    public static final int PALETTE_AQUA = 2;

    /** Applies one of the canonical Frutiger Aero colour palettes across accent, theme, and backdrop. */
    public static void applyCanonicalPalette(int palette) {
        if (Version.LITE) return;
        setEnabled(true);
        setBubblesEnabled(true);
        setIconsEnabled(true);
        NavBar.setEnabled(true);
        NavBar.setStyle(NavBar.AERO);
        int accent, bg, backdrop;
        if (palette == PALETTE_EMERALD) {
            accent = 0xFF00C896;
            bg = 0xFF062B2E;
            backdrop = BACKDROP_AURORA;
        } else if (palette == PALETTE_AQUA) {
            accent = 0xFF1296FF;
            bg = 0xFF071F3A;
            backdrop = BACKDROP_OCEAN;
        } else {
            accent = SKY_ACCENT;
            bg = 0xFF06243D;
            backdrop = BACKDROP_SKY;
        }
        setBackdropStyle(backdrop);
        Accent.set(accent);
        try {
            Themes.setMaterial(false);
            Themes.setBackground(bg);
            Themes.setText(0xFFFFFFFF);
            Themes.setStrength(85);
            Themes.setEnabled(true);
        } catch (Throwable ignored) {
            // Optional in isolated unit tests that stub only Accent & NavBar.
        }
    }

    public static void applyPreset() {
        if (Version.LITE) return;
        setGlossStrength(90);
        applyCanonicalPalette(PALETTE_VISTA);
    }

    private static SharedPreferences prefs() {
        Context context = Margy.context();
        if (context == null) return null;
        try {
            return context.getSharedPreferences(Margy.PREFS, Context.MODE_PRIVATE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // -------------------------------------------------------------- colour

    public static boolean isDark(int colour) {
        int luma = (Color.red(colour) * 299 + Color.green(colour) * 587 + Color.blue(colour) * 114) / 1000;
        return luma < 140;
    }

    public static int withAlpha(int colour, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return (colour & 0x00FFFFFF) | (clamped << 24);
    }

    public static int blend(int from, int to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int a = Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }

    /** Harmonises the active accent toward Frutiger Aero's luminous aqua range. */
    public static int aeroTint(int accent) {
        int opaque = accent | 0xFF000000;
        return blend(opaque, AQUA_GLOW, 0.35f);
    }

    // -------------------------------------------------------------- glass

    /**
     * Draws a full Frutiger Aero glossy glass surface inside {@code clipPath}.
     */
    public static void drawGlassPanel(Canvas canvas, Path clipPath, RectF bounds,
            int baseColour, int accent, boolean dark, float strength) {
        if (canvas == null || clipPath == null || bounds == null || bounds.isEmpty()) return;
        float s = Math.max(0f, Math.min(1f, strength));
        if (s <= 0.01f) return;

        Scratch sc = SCRATCH.get();
        int tint = aeroTint(accent);
        int topTone = dark
                ? blend(baseColour | 0xFF000000, tint, 0.28f)
                : blend(0xFFFFFFFF, tint, 0.18f);
        int midTone = dark
                ? blend(baseColour | 0xFF000000, 0xFF062036, 0.44f)
                : blend(baseColour | 0xFF000000, 0xFFE3F7FF, 0.46f);
        int botTone = dark
                ? blend(midTone, tint, 0.36f)
                : blend(midTone, tint, 0.24f);

        int baseAlpha = Math.round((dark ? 202 : 216) * s);
        sc.fill.setShader(new LinearGradient(
                bounds.left, bounds.top, bounds.left, bounds.bottom,
                new int[] {
                        withAlpha(topTone, baseAlpha),
                        withAlpha(midTone, Math.min(255, baseAlpha + 18)),
                        withAlpha(botTone, baseAlpha)
                },
                new float[] {0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawPath(clipPath, sc.fill);
        sc.fill.setShader(null);

        drawGlassOverlay(canvas, clipPath, bounds, accent, dark, s);
    }

    /**
     * Convenience overload for {@link Expressive.Tile} so tiles need not depend
     * directly on {@link Accent} or {@link Paint#getColor()}.
     */
    public static void drawTileGlassOverlay(Canvas canvas, Path clipPath, RectF bounds, int baseColour) {
        drawGlassOverlay(canvas, clipPath, bounds, Accent.colour(), isDark(baseColour), 0.85f);
    }

    /**
     * Layers Frutiger Aero's signature curved upper specular gloss, lower aqua
     * caustic rim glow, and double glass bevel on top of an already-drawn surface.
     */
    public static void drawGlassOverlay(Canvas canvas, Path clipPath, RectF bounds,
            int accent, boolean dark, float strength) {
        if (canvas == null || clipPath == null || bounds == null || bounds.isEmpty()) return;
        float s = Math.max(0f, Math.min(1.25f, strength * glossFactor()));
        if (s <= 0.01f) return;

        float w = bounds.width();
        float h = bounds.height();
        if (w < 4f || h < 4f) return;

        Scratch sc = SCRATCH.get();
        int tint = aeroTint(accent);
        float strokeUnit = Math.max(1f, Math.min(2.2f, Math.min(w, h) * 0.025f));

        int save = canvas.save();
        try {
            canvas.clipPath(clipPath);

            // 1. Subtle vertical glass depth tint.
            int topWash = withAlpha(dark ? blend(0xFFFFFFFF, tint, 0.42f) : 0xFFFFFFFF,
                    Math.round((dark ? 32 : 58) * s));
            int midWash = withAlpha(tint, Math.round((dark ? 12 : 14) * s));
            int botWash = withAlpha(tint, Math.round((dark ? 42 : 30) * s));
            sc.fill.setShader(new LinearGradient(
                    bounds.left, bounds.top, bounds.left, bounds.bottom,
                    new int[] {topWash, midWash, botWash},
                    new float[] {0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, sc.fill);

            // 2. Signature Frutiger Aero curved upper specular gloss.
            float glossBottom = bounds.top + h * 0.50f;
            float arcDepth = Math.min(h * 0.20f, 14f);
            sc.gloss.rewind();
            sc.gloss.moveTo(bounds.left - w * 0.08f, bounds.top);
            sc.gloss.lineTo(bounds.right + w * 0.08f, bounds.top);
            sc.gloss.lineTo(bounds.right + w * 0.08f, glossBottom - arcDepth);
            sc.gloss.quadTo(bounds.centerX(), glossBottom + arcDepth,
                    bounds.left - w * 0.08f, glossBottom - arcDepth);
            sc.gloss.close();

            int glossTop = withAlpha(0xFFFFFFFF, Math.min(240, Math.round((dark ? 92 : 160) * s)));
            int glossMid = withAlpha(0xFFFFFFFF, Math.min(180, Math.round((dark ? 28 : 56) * s)));
            int glossEnd = withAlpha(0xFFFFFFFF, Math.round((dark ? 5 : 10) * s));
            sc.fill.setShader(new LinearGradient(
                    bounds.left, bounds.top, bounds.left, glossBottom + arcDepth,
                    new int[] {glossTop, glossMid, glossEnd},
                    new float[] {0f, 0.62f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawPath(sc.gloss, sc.fill);

            // 3. Soft lower caustic glow.
            float glowRadius = Math.max(w * 0.55f, h * 0.85f);
            sc.fill.setShader(new RadialGradient(
                    bounds.centerX(), bounds.bottom + h * 0.15f, glowRadius,
                    new int[] {
                            withAlpha(tint, Math.min(200, Math.round((dark ? 70 : 52) * s))),
                            withAlpha(tint, 0)
                    },
                    new float[] {0f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(bounds.left, bounds.top + h * 0.45f, bounds.right, bounds.bottom, sc.fill);
            sc.fill.setShader(null);

            // 4. Inner luminous glass rim.
            sc.stroke.setStrokeWidth(strokeUnit * 1.4f);
            sc.stroke.setShader(new LinearGradient(
                    bounds.left, bounds.top, bounds.left, bounds.bottom,
                    new int[] {
                            withAlpha(0xFFFFFFFF, Math.min(235, Math.round((dark ? 124 : 196) * s))),
                            withAlpha(tint, Math.min(180, Math.round((dark ? 60 : 72) * s))),
                            withAlpha(0xFFFFFFFF, Math.min(200, Math.round((dark ? 86 : 140) * s)))
                    },
                    new float[] {0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawPath(clipPath, sc.stroke);
            sc.stroke.setShader(null);
        } finally {
            canvas.restoreToCount(save);
        }

        // 5. Crisp outer glass bevel edge.
        sc.stroke.setStrokeWidth(strokeUnit * 0.85f);
        sc.stroke.setColor(withAlpha(dark ? blend(tint, 0xFFFFFFFF, 0.45f) : blend(tint, 0xFF0A4F78, 0.35f),
                Math.min(220, Math.round((dark ? 96 : 104) * s))));
        canvas.drawPath(clipPath, sc.stroke);
    }

    /**
     * Draws a glossy spherical Frutiger Aero orb (used for {@link M3Switch}
     * active indicator and glowing aqua droplets).
     */
    public static void drawGlassOrb(Canvas canvas, float cx, float cy, float radius,
            int accent, float progress) {
        if (canvas == null || radius <= 1f || progress <= 0.01f) return;
        float p = Math.max(0f, Math.min(1f, progress));
        Scratch sc = SCRATCH.get();

        int core = blend(accent | 0xFF000000, 0xFFFFFFFF, 0.44f);
        int mid = accent | 0xFF000000;
        int rim = blend(mid, 0xFF042A44, 0.48f);

        sc.fill.setShader(new RadialGradient(
                cx - radius * 0.24f, cy - radius * 0.28f, radius * 1.32f,
                new int[] {
                        withAlpha(core, Math.round(255 * p)),
                        withAlpha(mid, Math.round(255 * p)),
                        withAlpha(rim, Math.round(255 * p))
                },
                new float[] {0f, 0.58f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, sc.fill);

        sc.oval.set(cx - radius * 0.66f, cy - radius * 0.82f,
                cx + radius * 0.66f, cy - radius * 0.04f);
        sc.fill.setShader(new LinearGradient(
                cx, sc.oval.top, cx, sc.oval.bottom,
                new int[] {
                        withAlpha(0xFFFFFFFF, Math.round(225 * p)),
                        withAlpha(0xFFFFFFFF, Math.round(18 * p))
                },
                null, Shader.TileMode.CLAMP));
        canvas.drawOval(sc.oval, sc.fill);

        sc.oval.set(cx - radius * 0.52f, cy + radius * 0.30f,
                cx + radius * 0.52f, cy + radius * 0.80f);
        sc.fill.setShader(new RadialGradient(
                cx, cy + radius * 0.65f, radius * 0.58f,
                new int[] {
                        withAlpha(AQUA_GLOW, Math.round(165 * p)),
                        withAlpha(AQUA_GLOW, 0)
                },
                null, Shader.TileMode.CLAMP));
        canvas.drawOval(sc.oval, sc.fill);
        sc.fill.setShader(null);

        sc.stroke.setStrokeWidth(Math.max(1f, radius * 0.09f));
        sc.stroke.setColor(withAlpha(0xFFFFFFFF, Math.round(168 * p)));
        canvas.drawCircle(cx, cy, radius - sc.stroke.getStrokeWidth() * 0.5f, sc.stroke);
    }

    // -------------------------------------------------------------- reusable glass drawable

    /** A rounded glossy glass drawable usable anywhere a GradientDrawable card was used. */
    public static GlassBoxDrawable glassDrawable(int baseColour, float radius) {
        return new GlassBoxDrawable(baseColour, new float[] {
                radius, radius, radius, radius, radius, radius, radius, radius
        });
    }

    public static GlassBoxDrawable glassDrawable(int baseColour, float[] radii) {
        return new GlassBoxDrawable(baseColour, radii);
    }

    public static final class GlassBoxDrawable extends Drawable {
        private int baseColour;
        private final float[] radii;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF box = new RectF();

        GlassBoxDrawable(int baseColour, float[] radii) {
            this.baseColour = baseColour;
            this.radii = radii.clone();
            paint.setColor(baseColour);
        }

        public void setBaseColor(int colour) {
            if (this.baseColour == colour) return;
            this.baseColour = colour;
            paint.setColor(colour);
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) return;
            box.set(bounds);
            path.rewind();
            path.addRoundRect(box, radii, Path.Direction.CW);
            if (isEnabled()) {
                drawGlassPanel(canvas, path, box, baseColour, Accent.colour(), isDark(baseColour), 0.92f);
            } else {
                canvas.drawPath(path, paint);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // -------------------------------------------------------------- backdrop

    /**
     * Vibrant Frutiger Aero sky/aurora/ocean backdrop drawable with sweeping
     * light waves, sunbeams, and crisp glossy soap bubbles.
     */
    public static Drawable backdropDrawable(int pageColour, int accent, boolean dark) {
        return new Backdrop(pageColour, accent, dark, backdropStyle(), bubblesEnabled());
    }

    public static Drawable backdropDrawable(int pageColour, int accent, boolean dark, boolean showBubbles) {
        return new Backdrop(pageColour, accent, dark, backdropStyle(), showBubbles);
    }

    private static final class Backdrop extends Drawable {
        private final int pageColour;
        private final int accent;
        private final boolean dark;
        private final int style;
        private final boolean bubbles;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path ribbon = new Path();
        private final RectF oval = new RectF();

        Backdrop(int pageColour, int accent, boolean dark, int style, boolean bubbles) {
            this.pageColour = pageColour | 0xFF000000;
            this.accent = accent | 0xFF000000;
            this.dark = dark;
            this.style = style;
            this.bubbles = bubbles;
            stroke.setStyle(Paint.Style.STROKE);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) return;
            float w = bounds.width();
            float h = bounds.height();

            if (style == BACKDROP_NONE) {
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(pageColour);
                canvas.drawRect(bounds, paint);
                return;
            }

            int tint = aeroTint(accent);
            int top, mid, bot, waveA, waveB;
            if (style == BACKDROP_AURORA) {
                top = dark ? 0xFF062C3D : 0xFF8BE8FF;
                mid = dark ? 0xFF073B3A : 0xFFBEFFE6;
                bot = dark ? 0xFF093622 : 0xFF9DF7A8;
                waveA = LIME_AURORA;
                waveB = AQUA_GLOW;
            } else if (style == BACKDROP_OCEAN) {
                top = dark ? 0xFF051C3D : 0xFF7FD4FF;
                mid = dark ? 0xFF07335C : 0xFFB8ECFF;
                bot = dark ? 0xFF04223B : 0xFF72D6F5;
                waveA = SKY_ACCENT;
                waveB = AQUA_GLOW;
            } else {
                // BACKDROP_SKY — classic Vista / Frutiger Aero sky-to-turquoise-to-meadow
                top = dark ? 0xFF07345A : 0xFF69CFFF;
                mid = dark ? 0xFF09425E : 0xFFC7F3FF;
                bot = dark ? 0xFF0B3F33 : 0xFF9AF0AE;
                waveA = AQUA_GLOW;
                waveB = LIME_AURORA;
            }

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0f, 0f, 0f, h,
                    new int[] {top, mid, bot},
                    new float[] {0f, 0.56f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, paint);

            // Soft sunbeam glow from upper-right corner.
            paint.setShader(new RadialGradient(w * 0.88f, h * 0.06f, w * 0.95f,
                    new int[] {
                            withAlpha(0xFFFFFFFF, dark ? 52 : 155),
                            withAlpha(waveA, dark ? 34 : 68),
                            withAlpha(waveA, 0)
                    },
                    new float[] {0f, 0.42f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, paint);

            // Sweeping translucent Frutiger Aero aurora wave 1 (upper).
            ribbon.rewind();
            ribbon.moveTo(0f, h * 0.14f);
            ribbon.cubicTo(w * 0.28f, h * 0.02f, w * 0.66f, h * 0.25f, w, h * 0.10f);
            ribbon.lineTo(w, h * 0.28f);
            ribbon.cubicTo(w * 0.62f, h * 0.40f, w * 0.30f, h * 0.18f, 0f, h * 0.31f);
            ribbon.close();
            paint.setShader(new LinearGradient(0f, h * 0.02f, w, h * 0.38f,
                    new int[] {
                            withAlpha(waveA, dark ? 64 : 96),
                            withAlpha(0xFFFFFFFF, dark ? 44 : 135),
                            withAlpha(waveB, dark ? 52 : 84)
                    },
                    new float[] {0f, 0.50f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawPath(ribbon, paint);

            // Sweeping translucent Frutiger Aero wave 2 (lower emerald/aqua hill curve).
            ribbon.rewind();
            ribbon.moveTo(0f, h * 0.72f);
            ribbon.cubicTo(w * 0.34f, h * 0.60f, w * 0.70f, h * 0.80f, w, h * 0.66f);
            ribbon.lineTo(w, h);
            ribbon.lineTo(0f, h);
            ribbon.close();
            paint.setShader(new LinearGradient(0f, h * 0.60f, 0f, h,
                    new int[] {
                            withAlpha(waveB, dark ? 58 : 112),
                            withAlpha(tint, dark ? 34 : 74)
                    },
                    null, Shader.TileMode.CLAMP));
            canvas.drawPath(ribbon, paint);

            if (bubbles) {
                // Crisp glossy Frutiger Aero soap bubbles (iridescent rim + curved specular crescent).
                drawBubble(canvas, w * 0.82f, h * 0.16f, w * 0.15f, waveA);
                drawBubble(canvas, w * 0.68f, h * 0.24f, w * 0.065f, 0xFFFFFFFF);
                drawBubble(canvas, w * 0.17f, h * 0.40f, w * 0.11f, waveB);
                drawBubble(canvas, w * 0.28f, h * 0.48f, w * 0.05f, waveA);
                drawBubble(canvas, w * 0.80f, h * 0.68f, w * 0.17f, AQUA_GLOW);
                drawBubble(canvas, w * 0.22f, h * 0.82f, w * 0.095f, LIME_AURORA);
                drawBubble(canvas, w * 0.62f, h * 0.86f, w * 0.055f, 0xFFFFFFFF);
            }
            paint.setShader(null);
        }

        private void drawBubble(Canvas canvas, float cx, float cy, float r, int tint) {
            if (r < 4f) return;
            // Hollow glossy soap-bubble body (transparent center, luminous rim).
            paint.setShader(new RadialGradient(cx, cy, r,
                    new int[] {
                            withAlpha(tint, 0),
                            withAlpha(tint, dark ? 16 : 24),
                            withAlpha(tint, dark ? 72 : 96),
                            withAlpha(0xFFFFFFFF, dark ? 105 : 155)
                    },
                    new float[] {0f, 0.58f, 0.86f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, paint);

            // Crisp curved white specular crescent at upper-left.
            oval.set(cx - r * 0.62f, cy - r * 0.72f, cx + r * 0.28f, cy - r * 0.08f);
            paint.setShader(new LinearGradient(oval.left, oval.top, oval.right, oval.bottom,
                    new int[] {withAlpha(0xFFFFFFFF, dark ? 155 : 215), withAlpha(0xFFFFFFFF, 0)},
                    null, Shader.TileMode.CLAMP));
            canvas.drawOval(oval, paint);

            // Lower aqua caustic reflection inside bubble.
            oval.set(cx - r * 0.36f, cy + r * 0.36f, cx + r * 0.56f, cy + r * 0.76f);
            paint.setShader(new RadialGradient(cx + r * 0.1f, cy + r * 0.6f, r * 0.45f,
                    new int[] {withAlpha(AQUA_GLOW, dark ? 95 : 125), withAlpha(AQUA_GLOW, 0)},
                    null, Shader.TileMode.CLAMP));
            canvas.drawOval(oval, paint);
            paint.setShader(null);

            // Thin iridescent outer ring.
            stroke.setStrokeWidth(Math.max(1f, r * 0.032f));
            stroke.setColor(withAlpha(0xFFFFFFFF, dark ? 88 : 135));
            canvas.drawCircle(cx, cy, r, stroke);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /**
     * Translucent Frutiger Aero ambient overlay (top aquatic sheen + soft aurora light ribbons +
     * glossy floating soap bubbles) for screens rendered by Jetpack Compose where the background
     * surface is opaque, keeping foreground text 100% crisp and touch events unaffected.
     */
    public static Drawable atmosphereOverlayDrawable(int accent, boolean dark) {
        return new AtmosphereOverlayDrawable(accent, dark);
    }

    private static final class AtmosphereOverlayDrawable extends Drawable {
        private final int accent;
        private final boolean dark;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wave = new Path();
        private final RectF oval = new RectF();

        AtmosphereOverlayDrawable(int accent, boolean dark) {
            this.accent = accent;
            this.dark = dark;
            stroke.setStyle(Paint.Style.STROKE);
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;
            float w = b.width();
            float h = b.height();
            float g = glossFactor();
            if (g <= 0.02f) return;

            int tint = aeroTint(accent);

            // Top aquatic horizon sheen
            paint.setShader(new LinearGradient(b.left, b.top, b.left, b.top + h * 0.24f,
                    new int[] {
                            withAlpha(tint, Math.round((dark ? 72 : 58) * g)),
                            withAlpha(AQUA_GLOW, Math.round((dark ? 28 : 22) * g)),
                            withAlpha(tint, 0)
                    },
                    new float[] {0f, 0.48f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(b.left, b.top, b.right, b.top + h * 0.24f, paint);

            // Soft diagonal aurora light ribbon
            wave.rewind();
            wave.moveTo(b.left, b.top + h * 0.34f);
            wave.cubicTo(b.left + w * 0.32f, b.top + h * 0.20f,
                    b.left + w * 0.68f, b.top + h * 0.44f,
                    b.right, b.top + h * 0.28f);
            wave.lineTo(b.right, b.top + h * 0.46f);
            wave.cubicTo(b.left + w * 0.68f, b.top + h * 0.60f,
                    b.left + w * 0.32f, b.top + h * 0.36f,
                    b.left, b.top + h * 0.50f);
            wave.close();
            paint.setShader(new LinearGradient(b.left, b.top + h * 0.22f, b.right, b.top + h * 0.54f,
                    new int[] {
                            withAlpha(LIME_AURORA, Math.round((dark ? 32 : 26) * g)),
                            withAlpha(AQUA_GLOW, Math.round((dark ? 44 : 34) * g)),
                            withAlpha(tint, 0)
                    },
                    new float[] {0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawPath(wave, paint);

            // Bottom subtle aqua lift
            paint.setShader(new LinearGradient(b.left, b.bottom - h * 0.16f, b.left, b.bottom,
                    new int[] {withAlpha(AQUA_GLOW, 0), withAlpha(AQUA_GLOW, Math.round((dark ? 42 : 30) * g))},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRect(b.left, b.bottom - h * 0.16f, b.right, b.bottom, paint);
            paint.setShader(null);

            if (bubblesEnabled()) {
                drawSubtleBubble(canvas, b.left + w * 0.86f, b.top + h * 0.14f, Math.min(w, h) * 0.12f, g);
                drawSubtleBubble(canvas, b.left + w * 0.12f, b.top + h * 0.42f, Math.min(w, h) * 0.085f, g);
                drawSubtleBubble(canvas, b.left + w * 0.84f, b.top + h * 0.68f, Math.min(w, h) * 0.105f, g);
                drawSubtleBubble(canvas, b.left + w * 0.22f, b.top + h * 0.85f, Math.min(w, h) * 0.065f, g);
            }
        }

        private void drawSubtleBubble(Canvas canvas, float cx, float cy, float r, float g) {
            paint.setShader(new RadialGradient(cx - r * 0.28f, cy - r * 0.28f, r,
                    new int[] {
                            withAlpha(0xFFFFFFFF, Math.round(32 * g)),
                            withAlpha(AQUA_GLOW, Math.round(14 * g)),
                            withAlpha(0xFFFFFFFF, Math.round(52 * g))
                    },
                    new float[] {0f, 0.68f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, paint);

            oval.set(cx - r * 0.58f, cy - r * 0.68f, cx + r * 0.24f, cy - r * 0.10f);
            paint.setShader(new LinearGradient(oval.left, oval.top, oval.right, oval.bottom,
                    new int[] {withAlpha(0xFFFFFFFF, Math.round(96 * g)), withAlpha(0xFFFFFFFF, 0)},
                    null, Shader.TileMode.CLAMP));
            canvas.drawOval(oval, paint);
            paint.setShader(null);

            stroke.setStrokeWidth(Math.max(1f, r * 0.028f));
            stroke.setColor(withAlpha(0xFFFFFFFF, Math.round(64 * g)));
            canvas.drawCircle(cx, cy, r, stroke);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
