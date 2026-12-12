package cat.narezany.margyt;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * A Material 3 switch, drawn here.
 *
 * The platform's own Switch is the one from 2014 and looks it. Material's is a
 * library this build cannot add -- adding one means adding resources, and
 * adding resources means rewriting a 25 MB resource table -- so the shape is
 * drawn instead: a 52 by 32 track, a small thumb that grows as it slides, and a
 * plain thumb without extra symbols.
 */
public final class M3Switch extends View {

    /** Kept public so a screen that has to change its structure can wait for the motion. */
    public static final long ANIMATION_DURATION_MS = 300L;

    public interface OnChanged {
        void onChanged(boolean checked);
    }

    private static final int TRACK_WIDTH = 52;
    private static final int TRACK_HEIGHT = 32;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    // The palette follows the card the switch sits on, not the wallpaper, the
    // system theme or the TikTok accent (some devices feed a white accent back
    // in). On a dark card "on" is a white track; on a light card it is a black
    // one, because a white track on a white card cannot be told from nothing.
    private boolean lightSurface;
    private int trackOff, trackOn, thumbOff, thumbOn, outlineOff;

    {
        palette(false);
    }

    private void palette(boolean light) {
        lightSurface = light;
        ProfileM3.Roles r = ProfileM3.rolesFor(light ? 0xFFFFFFFF : 0xFF000000);
        trackOn = r.primary;
        thumbOn = r.onPrimary;
        trackOff = r.surfaceHighest;
        outlineOff = r.outline;
        thumbOff = r.outline;
    }

    private boolean checked;
    private float position;  // 0 off, 1 on
    private OnChanged listener;
    private ValueAnimator animator;
    private boolean interruptingAnimation;

    public M3Switch(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
    }

    public void colours(int accent, int off, int surface) {
        ProfileM3.Roles r = ProfileM3.rolesFor(surface);
        lightSurface = !r.dark;
        trackOn = r.primary;
        thumbOn = r.onPrimary;
        trackOff = r.surfaceHighest;
        outlineOff = r.outline;
        thumbOff = r.outline;
        invalidate();
    }

    public void setChecked(boolean value) {
        setChecked(value, false);
    }

    public void setChecked(boolean value, boolean animate) {
        if (checked == value && (position == (value ? 1f : 0f))) return;
        if (animator != null) {
            // Keep the interpolated position. Snapping to the old or new end
            // point here is visible when someone taps the row twice quickly.
            interruptingAnimation = true;
            animator.cancel();
            animator = null;
            interruptingAnimation = false;
        }
        checked = value;
        if (!animate || !Motion.enabled(getContext())) {
            position = value ? 1f : 0f;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(position, value ? 1f : 0f);
        animator.setDuration(ANIMATION_DURATION_MS);
        animator.setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f));
        animator.addUpdateListener(a -> {
            position = (Float) a.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (!interruptingAnimation && animation == animator) {
                    position = checked ? 1f : 0f;
                    animator = null;
                    invalidate();
                }
            }
        });
        animator.start();
    }

    public boolean isChecked() {
        return checked;
    }

    public void setOnChanged(OnChanged listener) {
        this.listener = listener;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                setPressed(true);
                return true;
            case MotionEvent.ACTION_CANCEL:
                setPressed(false);
                return true;
            case MotionEvent.ACTION_UP:
                boolean inside = event.getX() >= 0 && event.getX() < getWidth()
                        && event.getY() >= 0 && event.getY() < getHeight();
                setPressed(false);
                if (inside) performClick();
                return true;
            default:
                return true;
        }
    }

    /**
     * The one place the switch changes, so everything that can press it works.
     *
     * TalkBack and a keyboard call this and never touch the screen; the toggle
     * used to live in the touch handler, where neither of them could reach it.
     */
    @Override
    public boolean performClick() {
        if (!isEnabled()) return false;
        setChecked(!checked, true);
        if (listener != null) listener.onChanged(checked);
        super.performClick();
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.CheckBox");
        info.setCheckable(true);
        info.setChecked(checked);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(dp(TRACK_WIDTH), dp(TRACK_HEIGHT));
    }

    private final android.graphics.Path tick = new android.graphics.Path();
    private final android.graphics.Path tickPart = new android.graphics.Path();
    private final android.graphics.PathMeasure measure = new android.graphics.PathMeasure();

    private final android.graphics.Path blob = new android.graphics.Path();

    /**
     * The shape the disc turns into: eight soft lobes, a Material 3 Expressive
     * "sunny" cookie. `amount` 0 is a circle, 1 the full shape; `turn` is degrees.
     */
    private void cookie(float cx, float cy, float radius, float amount, float turn) {
        final int lobes = 8, steps = 128;
        float depth = 0.09f * amount;
        double start = Math.toRadians(turn) - Math.PI / 2.0;
        blob.reset();
        for (int i = 0; i < steps; i++) {
            double t = Math.PI * 2.0 * i / steps;
            double reach = radius * (1.0 - depth * (1.0 - Math.cos(lobes * (t - start))));
            float x = (float) (cx + reach * Math.cos(t)), y = (float) (cy + reach * Math.sin(t));
            if (i == 0) blob.moveTo(x, y);
            else blob.lineTo(x, y);
        }
        blob.close();
    }

    /** Authentic Material 3 52x32 switch using real Monet roles (or glossy Aero pill when Frutiger Aero is enabled). */
    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float unit = getResources().getDisplayMetrics().density;
        float t = position * position * (3f - 2f * position);
        if (FrutigerAero.isEnabled()) {
            box.set(unit, unit, w - unit, h - unit);
            float r = box.height() / 2f;
            blob.reset();
            blob.addRoundRect(box, r, r, android.graphics.Path.Direction.CW);
            int trackCol = blend(0xFF0A243A, FrutigerAero.SKY_ACCENT, t);
            FrutigerAero.drawGlassPanel(canvas, blob, box, trackCol, Accent.colour(), t < 0.5f, 0.95f);
            float thumbR = (9.5f + 2.5f * t) * unit;
            float x = (15f + (37f - 15f) * t) * unit;
            int orbCol = t > 0.5f ? FrutigerAero.AQUA_GLOW : 0xFFB8DCED;
            FrutigerAero.drawGlassOrb(canvas, x, h / 2f, thumbR, orbCol, 1f);
            return;
        }
        // Track: blends surfaceContainerHighest (off) -> primary (on)
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(trackOff | 0xFF000000, trackOn | 0xFF000000, t));
        paint.setAlpha(255);
        canvas.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, paint);
        // Off-state 2dp outline stroke
        if (t < 0.99f) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f * unit);
            paint.setColor(outlineOff | 0xFF000000);
            paint.setAlpha(Math.round(255f * (1f - t)));
            canvas.drawRoundRect(unit, unit, w - unit, h - unit, h / 2f - unit, h / 2f - unit, paint);
        }
        // Thumb: 16dp (radius 8dp) off -> 24dp (radius 12dp) on
        float radius = (8f + 4f * t) * unit;
        float x = (16f + (36f - 16f) * t) * unit;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(thumbOff | 0xFF000000, thumbOn | 0xFF000000, t));
        paint.setAlpha(255);
        canvas.drawCircle(x, h / 2f, radius, paint);
    }

    private static int withAlpha(int colour, int alpha) {
        return (colour & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    private static int blend(int from, int to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        return Color.argb(
                Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t),
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
