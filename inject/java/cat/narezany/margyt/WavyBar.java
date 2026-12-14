package cat.narezany.margyt;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Method;

final class WavyBar extends View {

    private final View bar;

    private final View track;
    private final View fill;
    private final Paint played = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rest = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wave = new Path();
    private Method read;

    private boolean scrubOnly;

    WavyBar(Context context, View bar, boolean scrubOnly) {
        this(context, bar, null, null);
        this.scrubOnly = scrubOnly;
        if (scrubOnly) synchronized (scrubbers) {
            scrubbers.put(this, Boolean.TRUE);
        }
    }

    WavyBar(Context context, View bar, View track, View fill) {
        super(context);
        this.bar = bar;
        this.track = track;
        this.fill = fill;
        float line = dp(3.5f);
        played.setStyle(Paint.Style.STROKE);
        played.setStrokeCap(Paint.Cap.ROUND);
        played.setStrokeJoin(Paint.Join.ROUND);
        played.setStrokeWidth(line);
        rest.setStyle(Paint.Style.STROKE);
        rest.setStrokeCap(Paint.Cap.ROUND);
        rest.setStrokeWidth(line);
        rest.setColor(0x66FFFFFF);
        setWillNotDraw(false);
        if (track != null) synchronized (lineWaves) {
            lineWaves.put(this, Boolean.TRUE);
        }

    }

    private boolean overSeekBar() {
        return track == null;
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float scrub;
    private float finger;
    private float waveAmp = 1f;
    private float wavePhase = 0f;
    private float smoothShown = -1f;
    private float lastShown = -1f;
    private long lastMovedAt = 0L;
    private long lastDrawAt = 0L;

    private View host() {
        return overSeekBar() ? bar : MD3Progress.seekBar(this);
    }

    private float hostProgress(View host) {
        if (host == null) return -1f;
        try {
            if (read == null || !read.getDeclaringClass().isInstance(host)) read = host.getClass().getMethod("getMProgress");
            Object value = read.invoke(host);
            if (!(value instanceof Number)) return -1f;
            float f = ((Number) value).floatValue() / 100f;
            return (Float.isNaN(f) || Float.isInfinite(f)) ? -1f : Math.max(0f, Math.min(1f, f));
        } catch (Throwable error) {
            return -1f;
        }
    }

    private float progress() {
        float played = PlayerTools.progress();
        if (played >= 0f) return played;
        View host = host();
        if (host == null) return 0f;
        try {
            if (read == null || !read.getDeclaringClass().isInstance(host)) read = host.getClass().getMethod("getMProgress");
            Object value = read.invoke(host);
            float percent = value instanceof Number ? ((Number) value).floatValue() : 0f;
            if (Float.isNaN(percent) || Float.isInfinite(percent)) return 0f;
            return Math.max(0f, Math.min(1f, percent / 100f));
        } catch (Throwable error) {
            return 0f;
        }
    }

    private static final java.util.WeakHashMap<WavyBar, Boolean> lineWaves = new java.util.WeakHashMap<WavyBar, Boolean>();

    private boolean lineWaveShown() {
        int height = getResources().getDisplayMetrics().heightPixels;
        int[] at = new int[2];
        synchronized (lineWaves) {
            for (WavyBar other : lineWaves.keySet()) {
                if (other.getRootView() != getRootView() || !other.isShown() || other.getWidth() == 0) continue;
                other.getLocationOnScreen(at);
                if (at[1] > 0 && at[1] < height) return true;
            }
        }
        return false;
    }

    private static final java.util.WeakHashMap<WavyBar, Boolean> scrubbers = new java.util.WeakHashMap<WavyBar, Boolean>();

    private int startSeq = -1;
    private float start;

    private float moved() {
        float at = hostProgress(bar);
        if (at < 0f) return -1f;
        if (startSeq != MD3Progress.fingerSeq) {
            startSeq = MD3Progress.fingerSeq;
            start = at;
        }
        return Math.abs(at - start);
    }

    private boolean followsFinger() {
        float mine = moved();
        if (mine < 0.002f) return false;
        synchronized (scrubbers) {
            for (WavyBar other : scrubbers.keySet()) {
                if (other == this || other.getRootView() != getRootView() || !other.bar.isAttachedToWindow()
                        || other.bar.getWidth() == 0) continue;
                float theirs = other.moved();
                if (theirs > mine || (theirs == mine && System.identityHashCode(other) < System.identityHashCode(this))) return false;
            }
        }
        return true;
    }

    private boolean lineWaveBack() {
        int height = getResources().getDisplayMetrics().heightPixels;
        int[] at = new int[2];
        synchronized (lineWaves) {
            for (WavyBar other : lineWaves.keySet()) {
                if (other.getRootView() != getRootView() || !other.isShown() || other.getWidth() == 0) continue;
                other.getLocationOnScreen(at);
                if (at[1] <= 0 || at[1] >= height) continue;
                float alpha = 1f;
                for (Object v = other; v instanceof View && alpha > 0.5f; v = ((View) v).getParent()) alpha *= ((View) v).getAlpha();
                if (alpha > 0.5f) return true;
            }
        }
        return false;
    }

    private float lineY() {
        if (!overSeekBar()) return getHeight() / 2f;
        int[] mine = new int[2];
        int[] theirs = new int[2];
        getLocationOnScreen(mine);
        bar.getLocationOnScreen(theirs);
        return theirs[1] - mine[1] + bar.getHeight() / 2f;
    }

    /**
     * The wave lies over whatever it is put in, and takes no room of its own: a view's own measure
     * gives it all the room there is when its parent is only as big as what is in it, and the parent,
     * and TikTok's tag bar with it, would then grow to fill the screen.
     */
    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        scrub = 0f;
        finger = 0f;
        smoothShown = -1f;
        lastShown = -1f;
        lastMovedAt = 0L;
        lastDrawAt = 0L;
        startSeq = -1;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = View.MeasureSpec.getMode(widthSpec) == View.MeasureSpec.EXACTLY ? View.MeasureSpec.getSize(widthSpec) : 0;
        int height = View.MeasureSpec.getMode(heightSpec) == View.MeasureSpec.EXACTLY ? View.MeasureSpec.getSize(heightSpec) : 0;
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!MD3Progress.on() || !bar.isAttachedToWindow()) {

            bar.setAlpha(1f);
            if (track != null) track.setAlpha(1f);
            if (fill != null) fill.setAlpha(1f);
            if (!MD3Progress.on()) {
                MD3Progress.showSeekBars();
                MD3Progress.unlift();
            }
            final ViewGroup parent = (ViewGroup) getParent();
            if (parent != null) post(new Runnable() {
                @Override
                public void run() {
                    parent.removeView(WavyBar.this);
                    MD3Progress.forget(bar);
                }
            });
            return;
        }

        if (overSeekBar() && !scrubOnly) {

            if (bar.getVisibility() != View.VISIBLE || bar.getWidth() == 0 || lineWaveShown()) {
                lastDrawAt = 0L;
                postInvalidateDelayed(100L);
                return;
            }
        }
        if (!MD3Progress.labelled(bar) && bar.getAlpha() != 0f) bar.setAlpha(0f);
        MD3Progress.hideSeekBars();
        if (!scrubOnly && MD3Progress.fingerDown && MD3Progress.scrubbing(getRootView())) {
            postInvalidateOnAnimation();
            return;
        }
        float mid = lineY();

        if (!scrubOnly) {
            int[] at = new int[2];
            getLocationOnScreen(at);
            MD3Progress.lift(getRootView(), at[1] + mid - dp(5f));
        }

        ProfileM3.Roles roles = ProfileM3.rolesFor(0xFF000000);
        int activeColor = roles.primary;
        int trackColor = (roles.secondary & 0x00FFFFFF) | 0xE6000000;
        played.setColor(activeColor);
        rest.setColor(trackColor);

        float left = dp(6);
        float right = getWidth() - dp(6);
        if (right <= left) {
            postInvalidateDelayed(100L);
            return;
        }
        float shown = progress();
        if (Float.isNaN(shown) || Float.isInfinite(shown)) shown = 0f;
        View seek = host();
        float dragged = scrubOnly && seek != null ? hostProgress(seek) : -1f;
        boolean scrubbing = scrubOnly && dragged >= 0f && MD3Progress.fingerDown && followsFinger()
                && MD3Progress.scrubbing(getRootView());
        if (scrubbing) {
            finger = dragged;
            shown = dragged;
        } else if (scrub > 0.02f) {
            shown = finger;
        }
        scrub += ((scrubbing ? 1f : 0f) - scrub) * (scrubbing ? 0.25f : 0.5f);
        if (scrub < 0.01f) scrub = 0f;
        if (!scrubbing && scrub == 0f) finger = shown;
        if (scrubOnly && !scrubbing && scrub == 0f) {
            lastDrawAt = 0L;
            smoothShown = -1f;
            lastShown = -1f;
            if (MD3Progress.fingerDown) postInvalidateOnAnimation();
            else postInvalidateDelayed(60L);
            return;
        }

        long now = SystemClock.uptimeMillis();
        float dt = lastDrawAt == 0L ? 0.016f : Math.max(0.001f, Math.min(0.05f, (now - lastDrawAt) / 1000f));
        lastDrawAt = now;

        if (lastShown < 0f) {
            lastShown = shown;
            lastMovedAt = now;
        } else if (Math.abs(shown - lastShown) > 0.0001f) {
            lastShown = shown;
            lastMovedAt = now;
        }
        boolean moving = (now - lastMovedAt) < 600L;
        int pState = PlayerTools.playingState();
        boolean playing = overSeekBar() ? moving : (pState >= 0 ? pState == 1 : moving);

        if (scrubbing || smoothShown < 0f || Math.abs(shown - smoothShown) > 0.08f || shown < smoothShown - 0.02f) {
            smoothShown = shown;
        } else if (playing) {
            long dur = !overSeekBar() ? PlayerTools.durationMs() : -1L;
            if (dur > 500L) {
                smoothShown = Math.min(1f, smoothShown + (dt * 1000f) / (float) dur);
                smoothShown += (shown - smoothShown) * Math.min(1f, dt * 6f);
            } else {
                smoothShown += (shown - smoothShown) * (1f - (float) Math.exp(-dt * 14f));
            }
            smoothShown = Math.max(0f, Math.min(1f, smoothShown));
        } else {
            smoothShown += (shown - smoothShown) * Math.min(1f, dt * 16f);
        }

        float targetAmp = playing ? 1f : 0f;
        float ease = 1f - (float) Math.exp(-dt * 11f);
        waveAmp += (targetAmp - waveAmp) * ease;
        if (Math.abs(waveAmp - targetAmp) < 0.003f) waveAmp = targetAmp;

        float line = dp(3.5f) + dp(2.5f) * scrub;
        played.setStrokeWidth(line);
        rest.setStrokeWidth(line);
        float x = left + (right - left) * smoothShown;

        float end = x - (dp(4) + dp(2)) * scrub;
        float handle = dp(4) * scrub;
        float gap = dp(6) + handle + dp(2) * scrub;
        float trackStart = (end > left || scrub > 0f) ? (x + gap) : left;
        if (right - trackStart > 0) canvas.drawLine(trackStart, mid, right, mid, rest);

        if (scrub > 0f) {
            float half = dp(12) * scrub;
            Paint thumb = rest;
            int keep = thumb.getColor();
            thumb.setColor(activeColor);
            canvas.drawLine(x, mid - half, x, mid + half, thumb);
            thumb.setColor(keep);
        }

        if (end > left) {
            float length = dp(28f);
            wavePhase = (wavePhase + dt * (length / 1.55f) * waveAmp) % length;
            float amplitude = (dp(2.2f) + dp(1.4f) * scrub) * waveAmp;
            if (amplitude <= 0.08f) {
                canvas.drawLine(left, mid, end, mid, played);
            } else {
                float step = Math.max(1f, dp(1.0f));
                float omega = (float) (2.0 * Math.PI / length);
                wave.reset();
                float y0 = mid + (float) Math.sin(wavePhase * omega) * amplitude;
                wave.moveTo(left, y0);
                for (float px = left + step; px < end; px += step) {
                    float y = mid + (float) Math.sin((px - left + wavePhase) * omega) * amplitude;
                    wave.lineTo(px, y);
                }
                float yEnd = mid + (float) Math.sin((end - left + wavePhase) * omega) * amplitude;
                wave.lineTo(end, yEnd);
                canvas.drawPath(wave, played);
            }
        }
        postInvalidateOnAnimation();
    }
}
