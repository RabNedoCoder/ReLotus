package cat.narezany.margyt;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * Procedural 3D glossy Frutiger Aero icons rendered directly on {@link Canvas}.
 *
 * Inspired by classic Windows Vista / Windows Live Messenger / Aqua gel icons:
 * translucent jewel body with 3D spherical volume gradient, deep glass rim,
 * sharp curved upper white specular highlight, and soft lower caustic glow.
 */
public final class AeroIcons {

    private AeroIcons() {}

    // Feed icon indices (matching Md3.GLYPHS order)
    public static final int FEED_LIKE = 0;
    public static final int FEED_COMMENT = 1;
    public static final int FEED_SAVE = 2;
    public static final int FEED_SHARE = 3;

    // Nav icon indices (matching NavBar.HOME/FRIENDS/CREATE/INBOX/PROFILE)
    public static final int NAV_HOME = 0;
    public static final int NAV_FRIENDS = 1;
    public static final int NAV_CREATE = 2;
    public static final int NAV_INBOX = 3;
    public static final int NAV_PROFILE = 4;

    private static final class Scratch {
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path shape = new Path();
        final Path gloss = new Path();
        final RectF box = new RectF();
        final RectF sub = new RectF();

        Scratch() {
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setStrokeCap(Paint.Cap.ROUND);
        }
    }

    private static final ThreadLocal<Scratch> SCRATCH = new ThreadLocal<Scratch>() {
        @Override
        protected Scratch initialValue() {
            return new Scratch();
        }
    };

    // -------------------------------------------------------------- feed rail

    /**
     * Draws a 3D glossy Frutiger Aero feed action icon (like, comment, save, share).
     * {@code active} is true when TikTok has coloured the icon (liked heart, saved bookmark).
     */
    public static void drawFeedIcon(Canvas canvas, int which, boolean active, Rect bounds) {
        if (canvas == null || bounds == null || bounds.isEmpty()) return;
        // Lottie bounds for Like/Bookmark include extra burst padding; scale down cleanly
        // so icons never overflow onto the counter text below.
        float scale = (which == FEED_SAVE) ? 0.66f
                : (which == FEED_LIKE) ? 0.74f
                : 0.86f;
        float side = Math.min(bounds.width(), bounds.height()) * scale;
        float cx = bounds.exactCenterX();
        float cy = bounds.exactCenterY();
        drawFeedIconAt(canvas, which, active, cx, cy, side);
    }

    public static void drawFeedIconAt(Canvas canvas, int which, boolean active,
            float cx, float cy, float size) {
        if (canvas == null || size <= 2f) return;
        float r = size / 2f;
        switch (which) {
            case FEED_LIKE:
                drawGlossyHeart(canvas, cx, cy, r, active);
                break;
            case FEED_COMMENT:
                drawGlossyComment(canvas, cx, cy, r);
                break;
            case FEED_SAVE:
                drawGlossyBookmark(canvas, cx, cy, r, active);
                break;
            case FEED_SHARE:
                drawGlossyShare(canvas, cx, cy, r);
                break;
            default:
                break;
        }
    }

    // -------------------------------------------------------------- nav bar

    /**
     * Draws a 3D glossy Frutiger Aero bottom navigation icon.
     */
    public static void drawNavIcon(Canvas canvas, int kind, boolean selected,
            float left, float top, float size) {
        if (canvas == null || size <= 2f) return;
        float cx = left + size / 2f;
        float cy = top + size / 2f;
        float r = size / 2f;
        switch (kind) {
            case NAV_HOME:
                drawGlossyHouse(canvas, cx, cy, r, selected);
                break;
            case NAV_FRIENDS:
                drawGlossyFriends(canvas, cx, cy, r, selected);
                break;
            case NAV_CREATE:
                drawGlossyPlusOrb(canvas, cx, cy, r);
                break;
            case NAV_INBOX:
                drawGlossyInbox(canvas, cx, cy, r, selected);
                break;
            case NAV_PROFILE:
                drawGlossyPerson(canvas, cx, cy, r, selected);
                break;
            default:
                break;
        }
    }

    // -------------------------------------------------------------- core gel renderer

    /**
     * Renders any silhouette {@code path} inside {@code bounds} in signature
     * 3D Frutiger Aero translucent gel style (like Windows Live Messenger icons):
     * radial 3D volume, curved upper white gloss, lower caustic glow, and jewel rim.
     */
    private static void renderGelShape(Canvas canvas, Path path, RectF bounds,
            int coreLight, int bodyMid, int edgeDeep, int rimStroke) {
        Scratch sc = SCRATCH.get();
        float w = bounds.width();
        float h = bounds.height();
        if (w <= 1f || h <= 1f) return;

        // 1. 3D spherical volume fill.
        sc.fill.setShader(new RadialGradient(
                bounds.centerX() - w * 0.10f, bounds.top + h * 0.28f,
                Math.max(w, h) * 0.85f,
                new int[] {coreLight, bodyMid, edgeDeep},
                new float[] {0f, 0.56f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawPath(path, sc.fill);

        int save = canvas.save();
        try {
            canvas.clipPath(path);

            // 2. Curved upper specular glass dome highlight.
            sc.sub.set(bounds.left + w * 0.10f, bounds.top + h * 0.04f,
                    bounds.right - w * 0.10f, bounds.top + h * 0.56f);
            sc.fill.setShader(new LinearGradient(
                    bounds.centerX(), sc.sub.top, bounds.centerX(), sc.sub.bottom,
                    new int[] {0xEAFFFFFF, 0x66FFFFFF, 0x05FFFFFF},
                    new float[] {0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawOval(sc.sub, sc.fill);

            // 3. Bottom reflected caustic bounce light.
            sc.fill.setShader(new RadialGradient(
                    bounds.centerX(), bounds.bottom - h * 0.05f, Math.max(w, h) * 0.46f,
                    new int[] {FrutigerAero.withAlpha(coreLight, 175), FrutigerAero.withAlpha(coreLight, 0)},
                    new float[] {0f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(bounds.left, bounds.top + h * 0.52f, bounds.right, bounds.bottom, sc.fill);
            sc.fill.setShader(null);
        } finally {
            canvas.restoreToCount(save);
        }

        // 4. Crisp glossy outer rim outline.
        sc.stroke.setShader(null);
        sc.stroke.setStrokeWidth(Math.max(1.1f, Math.min(w, h) * 0.065f));
        sc.stroke.setColor(rimStroke);
        canvas.drawPath(path, sc.stroke);
    }

    // -------------------------------------------------------------- individual icons

    /** Iconic Frutiger Aero glossy MSN-style human silhouette (head orb + shoulder dome). */
    private static void drawGlossyPerson(Canvas canvas, float cx, float cy, float r, boolean active) {
        Scratch sc = SCRATCH.get();
        int light = active ? 0xFFE6FFFF : 0xFFD2F8FF;
        int mid = active ? 0xFF00C8F8 : 0xFF19B5E6;
        int deep = active ? 0xFF006D96 : 0xFF075978;
        int rim = active ? 0xFF66EEFF : 0xFF0A7C9E;

        // Shoulders dome (lower body)
        float bodyTop = cy - r * 0.06f;
        float bodyBot = cy + r * 0.92f;
        float bodyW = r * 0.86f;
        sc.shape.rewind();
        sc.shape.moveTo(cx - bodyW, bodyBot - r * 0.24f);
        sc.shape.cubicTo(cx - bodyW, bodyTop + r * 0.05f,
                cx - bodyW * 0.55f, bodyTop, cx, bodyTop);
        sc.shape.cubicTo(cx + bodyW * 0.55f, bodyTop,
                cx + bodyW, bodyTop + r * 0.05f, cx + bodyW, bodyBot - r * 0.24f);
        sc.shape.quadTo(cx, bodyBot + r * 0.08f, cx - bodyW, bodyBot - r * 0.24f);
        sc.shape.close();
        sc.box.set(cx - bodyW, bodyTop, cx + bodyW, bodyBot);
        renderGelShape(canvas, sc.shape, sc.box, light, mid, deep, rim);

        // Head glossy glass orb
        float headR = r * 0.44f;
        float headCy = cy - r * 0.44f;
        sc.shape.rewind();
        sc.shape.addCircle(cx, headCy, headR, Path.Direction.CW);
        sc.box.set(cx - headR, headCy - headR, cx + headR, headCy + headR);
        renderGelShape(canvas, sc.shape, sc.box, light, mid, deep, rim);
    }

    /** Two overlapping Frutiger Aero MSN-style buddies (aqua + emerald-lime). */
    private static void drawGlossyFriends(Canvas canvas, float cx, float cy, float r, boolean active) {
        // Back buddy (emerald-lime Frutiger Aero green)
        int save = canvas.save();
        drawGlossyPersonTinted(canvas, cx + r * 0.28f, cy - r * 0.04f, r * 0.78f,
                0xFFE4FFD8, 0xFF3FD854, 0xFF0B7A2C, 0xFF7BFF90);
        canvas.restoreToCount(save);
        // Front buddy (signature cyan/aqua)
        drawGlossyPerson(canvas, cx - r * 0.16f, cy + r * 0.06f, r * 0.88f, active);
    }

    private static void drawGlossyPersonTinted(Canvas canvas, float cx, float cy, float r,
            int light, int mid, int deep, int rim) {
        Scratch sc = SCRATCH.get();
        float bodyTop = cy - r * 0.06f;
        float bodyBot = cy + r * 0.92f;
        float bodyW = r * 0.86f;
        sc.shape.rewind();
        sc.shape.moveTo(cx - bodyW, bodyBot - r * 0.24f);
        sc.shape.cubicTo(cx - bodyW, bodyTop + r * 0.05f,
                cx - bodyW * 0.55f, bodyTop, cx, bodyTop);
        sc.shape.cubicTo(cx + bodyW * 0.55f, bodyTop,
                cx + bodyW, bodyTop + r * 0.05f, cx + bodyW, bodyBot - r * 0.24f);
        sc.shape.quadTo(cx, bodyBot + r * 0.08f, cx - bodyW, bodyBot - r * 0.24f);
        sc.shape.close();
        sc.box.set(cx - bodyW, bodyTop, cx + bodyW, bodyBot);
        renderGelShape(canvas, sc.shape, sc.box, light, mid, deep, rim);

        float headR = r * 0.44f;
        float headCy = cy - r * 0.44f;
        sc.shape.rewind();
        sc.shape.addCircle(cx, headCy, headR, Path.Direction.CW);
        sc.box.set(cx - headR, headCy - headR, cx + headR, headCy + headR);
        renderGelShape(canvas, sc.shape, sc.box, light, mid, deep, rim);
    }

    /** Glossy 3D ruby-rose (liked) or crystal-aqua (unliked) Frutiger Aero heart. */
    private static void drawGlossyHeart(Canvas canvas, float cx, float cy, float r, boolean liked) {
        Scratch sc = SCRATCH.get();
        float w = r * 0.94f;
        float h = r * 0.90f;
        float top = cy - h * 0.88f;
        float bot = cy + h * 0.92f;
        sc.shape.rewind();
        sc.shape.moveTo(cx, bot);
        sc.shape.cubicTo(cx - w * 1.18f, cy + h * 0.22f,
                cx - w * 1.06f, top - h * 0.12f,
                cx, cy - h * 0.36f);
        sc.shape.cubicTo(cx + w * 1.06f, top - h * 0.12f,
                cx + w * 1.18f, cy + h * 0.22f,
                cx, bot);
        sc.shape.close();
        sc.box.set(cx - w, top, cx + w, bot);

        if (liked) {
            renderGelShape(canvas, sc.shape, sc.box,
                    0xFFFFC2D4, 0xFFFF245B, 0xFF9C002B, 0xFFFF7AA0);
        } else {
            renderGelShape(canvas, sc.shape, sc.box,
                    0xFFFFFFFF, 0xFFE6F4FA, 0xFF9AC0D8, 0xE6FFFFFF);
        }
    }

    /** Glossy 3D sky-aqua speech bubble drawn as a single seamless contour with 3 glowing dots. */
    private static void drawGlossyComment(Canvas canvas, float cx, float cy, float r) {
        Scratch sc = SCRATCH.get();
        float rx = r * 0.90f;
        float ry = r * 0.74f;
        float midY = cy - r * 0.08f;
        float top = midY - ry;
        float bot = midY + ry;
        float tailY = cy + r * 0.88f;

        // Single closed contour: smooth ellipse flowing directly into a curved bottom-left tail
        sc.shape.rewind();
        sc.shape.moveTo(cx, top);
        sc.shape.cubicTo(cx + rx * 0.60f, top, cx + rx, midY - ry * 0.55f, cx + rx, midY);
        sc.shape.cubicTo(cx + rx, midY + ry * 0.58f, cx + rx * 0.56f, bot, cx, bot);
        sc.shape.cubicTo(cx - rx * 0.14f, bot, cx - rx * 0.24f, bot - ry * 0.04f, cx - rx * 0.32f, bot - ry * 0.08f);
        sc.shape.quadTo(cx - rx * 0.56f, tailY, cx - rx * 0.78f, tailY);
        sc.shape.quadTo(cx - rx * 0.66f, bot - ry * 0.16f, cx - rx * 0.70f, bot - ry * 0.28f);
        sc.shape.cubicTo(cx - rx * 0.92f, midY + ry * 0.36f, cx - rx, midY + ry * 0.18f, cx - rx, midY);
        sc.shape.cubicTo(cx - rx, midY - ry * 0.55f, cx - rx * 0.60f, top, cx, top);
        sc.shape.close();

        sc.box.set(cx - rx, top, cx + rx, tailY);
        renderGelShape(canvas, sc.shape, sc.box,
                0xFFEAFBFF, 0xFF28C8FF, 0xFF0064A6, 0xCC99F2FF);

        // 3 crisp glowing white dots inside bubble
        sc.fill.setShader(null);
        sc.fill.setColor(0xF5FFFFFF);
        float dotR = Math.max(1.5f, r * 0.125f);
        canvas.drawCircle(cx - rx * 0.38f, midY + ry * 0.04f, dotR, sc.fill);
        canvas.drawCircle(cx, midY + ry * 0.04f, dotR, sc.fill);
        canvas.drawCircle(cx + rx * 0.38f, midY + ry * 0.04f, dotR, sc.fill);
    }

    /** Glossy 3D sunburst-gold (saved) or crystal-gold/aqua bookmark ribbon. */
    private static void drawGlossyBookmark(Canvas canvas, float cx, float cy, float r, boolean saved) {
        Scratch sc = SCRATCH.get();
        float w = r * 0.68f;
        float top = cy - r * 0.86f;
        float bot = cy + r * 0.88f;
        float rad = r * 0.24f;

        sc.shape.rewind();
        sc.shape.moveTo(cx - w + rad, top);
        sc.shape.lineTo(cx + w - rad, top);
        sc.shape.quadTo(cx + w, top, cx + w, top + rad);
        sc.shape.lineTo(cx + w, bot);
        sc.shape.lineTo(cx, bot - r * 0.42f);
        sc.shape.lineTo(cx - w, bot);
        sc.shape.lineTo(cx - w, top + rad);
        sc.shape.quadTo(cx - w, top, cx - w + rad, top);
        sc.shape.close();
        sc.box.set(cx - w, top, cx + w, bot);

        if (saved) {
            renderGelShape(canvas, sc.shape, sc.box,
                    0xFFFFF7B8, 0xFFFFB800, 0xFFB85E00, 0xFFFFE57F);
        } else {
            renderGelShape(canvas, sc.shape, sc.box,
                    0xFFFFFFFF, 0xFFE6F4FA, 0xFF9AC0D8, 0xE6FFFFFF);
        }
    }

    /** Glossy 3D emerald-lime Frutiger Aero curved share arrow. */
    private static void drawGlossyShare(Canvas canvas, float cx, float cy, float r) {
        Scratch sc = SCRATCH.get();
        float w = r * 0.94f;
        float h = r * 0.84f;

        sc.shape.rewind();
        sc.shape.moveTo(cx + w * 0.96f, cy - h * 0.16f);
        sc.shape.lineTo(cx + w * 0.16f, cy - h * 0.92f);
        sc.shape.lineTo(cx + w * 0.16f, cy - h * 0.44f);
        sc.shape.cubicTo(cx - w * 0.56f, cy - h * 0.42f,
                cx - w * 0.94f, cy + h * 0.04f,
                cx - w * 0.94f, cy + h * 0.88f);
        sc.shape.cubicTo(cx - w * 0.62f, cy + h * 0.34f,
                cx - w * 0.24f, cy + h * 0.14f,
                cx + w * 0.16f, cy + h * 0.16f);
        sc.shape.lineTo(cx + w * 0.16f, cy + h * 0.62f);
        sc.shape.close();
        sc.box.set(cx - w, cy - h, cx + w, cy + h);

        renderGelShape(canvas, sc.shape, sc.box,
                0xFFE4FFD8, 0xFF39D957, 0xFF0A7D2E, 0xCC8EFFA2);
    }

    /** Glossy 3D sky-blue glass house for Home tab. */
    private static void drawGlossyHouse(Canvas canvas, float cx, float cy, float r, boolean active) {
        Scratch sc = SCRATCH.get();
        float w = r * 0.90f;
        float h = r * 0.86f;
        sc.shape.rewind();
        sc.shape.moveTo(cx, cy - h * 0.94f);
        sc.shape.lineTo(cx + w * 0.96f, cy - h * 0.06f);
        sc.shape.lineTo(cx + w * 0.66f, cy - h * 0.06f);
        sc.shape.lineTo(cx + w * 0.66f, cy + h * 0.86f);
        sc.shape.lineTo(cx + w * 0.20f, cy + h * 0.86f);
        sc.shape.lineTo(cx + w * 0.20f, cy + h * 0.28f);
        sc.shape.lineTo(cx - w * 0.20f, cy + h * 0.28f);
        sc.shape.lineTo(cx - w * 0.20f, cy + h * 0.86f);
        sc.shape.lineTo(cx - w * 0.66f, cy + h * 0.86f);
        sc.shape.lineTo(cx - w * 0.66f, cy - h * 0.06f);
        sc.shape.lineTo(cx - w * 0.96f, cy - h * 0.06f);
        sc.shape.close();
        sc.box.set(cx - w, cy - h, cx + w, cy + h);

        int light = active ? 0xFFEAFBFF : 0xFFD8F4FF;
        int mid = active ? 0xFF1EC8FF : 0xFF38A9E0;
        int deep = active ? 0xFF0064A8 : 0xFF0D4E78;
        int rim = active ? 0xFF8CF0FF : 0x9980D8FF;
        renderGelShape(canvas, sc.shape, sc.box, light, mid, deep, rim);
    }

    /** Glossy 3D crystal aqua-lime orb with glowing '+' for Create tab. */
    private static void drawGlossyPlusOrb(Canvas canvas, float cx, float cy, float r) {
        Scratch sc = SCRATCH.get();
        float orbR = r * 0.95f;
        sc.shape.rewind();
        sc.shape.addCircle(cx, cy, orbR, Path.Direction.CW);
        sc.box.set(cx - orbR, cy - orbR, cx + orbR, cy + orbR);
        renderGelShape(canvas, sc.shape, sc.box,
                0xFFE8FFF2, 0xFF00C9B7, 0xFF006C84, 0xCC80FFF0);

        float arm = orbR * 0.48f;
        sc.stroke.setShader(null);
        sc.stroke.setStrokeWidth(Math.max(2f, orbR * 0.22f));
        sc.stroke.setColor(0xFFFFFFFF);
        canvas.drawLine(cx - arm, cy, cx + arm, cy, sc.stroke);
        canvas.drawLine(cx, cy - arm, cx, cy + arm, sc.stroke);
    }

    /** Glossy 3D dual overlapping Frutiger Aero chat bubbles (emerald + sky-aqua) for Inbox tab. */
    private static void drawGlossyInbox(Canvas canvas, float cx, float cy, float r, boolean active) {
        Scratch sc = SCRATCH.get();

        // Back bubble (emerald-lime Frutiger Aero bubble, upper-right)
        float bx = cx + r * 0.22f;
        float by = cy - r * 0.20f;
        float brx = r * 0.66f;
        float bry = r * 0.52f;
        float bTop = by - bry;
        float bBot = by + bry;
        float bTailY = by + bry * 1.28f;
        sc.shape.rewind();
        sc.shape.moveTo(bx, bTop);
        sc.shape.cubicTo(bx + brx * 0.60f, bTop, bx + brx, by - bry * 0.55f, bx + brx, by);
        sc.shape.cubicTo(bx + brx, by + bry * 0.42f, bx + brx * 0.86f, bBot - bry * 0.18f, bx + brx * 0.68f, bBot - bry * 0.22f);
        sc.shape.quadTo(bx + brx * 0.72f, bBot - bry * 0.02f, bx + brx * 0.84f, bTailY);
        sc.shape.quadTo(bx + brx * 0.52f, bTailY - bry * 0.06f, bx + brx * 0.30f, bBot - bry * 0.04f);
        sc.shape.cubicTo(bx + brx * 0.14f, bBot, bx - brx * 0.58f, bBot, bx - brx, by);
        sc.shape.cubicTo(bx - brx, by - bry * 0.55f, bx - brx * 0.60f, bTop, bx, bTop);
        sc.shape.close();
        sc.box.set(bx - brx, bTop, bx + brx, bTailY);
        renderGelShape(canvas, sc.shape, sc.box,
                0xFFE6FFDC, active ? 0xFF3FE058 : 0xFF32B84A, 0xFF0A732A, 0xCC8EFFA2);

        // Front bubble (signature glossy sky-aqua speech bubble with 3 glowing dots, lower-left)
        float fx = cx - r * 0.14f;
        float fy = cy + r * 0.08f;
        float frx = r * 0.76f;
        float fry = r * 0.60f;
        float fTop = fy - fry;
        float fBot = fy + fry;
        float fTailY = fy + fry * 1.28f;
        sc.shape.rewind();
        sc.shape.moveTo(fx, fTop);
        sc.shape.cubicTo(fx + frx * 0.60f, fTop, fx + frx, fy - fry * 0.55f, fx + frx, fy);
        sc.shape.cubicTo(fx + frx, fy + fry * 0.58f, fx + frx * 0.56f, fBot, fx, fBot);
        sc.shape.cubicTo(fx - frx * 0.14f, fBot, fx - frx * 0.24f, fBot - fry * 0.04f, fx - frx * 0.32f, fBot - fry * 0.08f);
        sc.shape.quadTo(fx - frx * 0.56f, fTailY, fx - frx * 0.78f, fTailY);
        sc.shape.quadTo(fx - frx * 0.66f, fBot - fry * 0.16f, fx - frx * 0.70f, fBot - fry * 0.28f);
        sc.shape.cubicTo(fx - frx * 0.92f, fy + fry * 0.36f, fx - frx, fy + fry * 0.18f, fx - frx, fy);
        sc.shape.cubicTo(fx - frx, fy - fry * 0.55f, fx - frx * 0.60f, fTop, fx, fTop);
        sc.shape.close();
        sc.box.set(fx - frx, fTop, fx + frx, fTailY);
        int light = active ? 0xFFEAFBFF : 0xFFD8F4FF;
        int mid = active ? 0xFF1EC8FF : 0xFF32ACE3;
        int deep = active ? 0xFF0060A6 : 0xFF0A4D78;
        int rim = active ? 0xFF8CF0FF : 0xBB80D8FF;
        renderGelShape(canvas, sc.shape, sc.box, light, mid, deep, rim);

        // 3 glowing white dots inside front bubble
        sc.fill.setShader(null);
        sc.fill.setColor(0xF5FFFFFF);
        float dotR = Math.max(1.3f, r * 0.105f);
        canvas.drawCircle(fx - frx * 0.38f, fy + fry * 0.04f, dotR, sc.fill);
        canvas.drawCircle(fx, fy + fry * 0.04f, dotR, sc.fill);
        canvas.drawCircle(fx + frx * 0.38f, fy + fry * 0.04f, dotR, sc.fill);
    }
}
