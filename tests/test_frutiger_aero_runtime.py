"""Verify Frutiger Aero visual style wiring, colour math, state guards, and Canvas rendering."""
import pathlib
import re
import shutil
import subprocess
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / "inject" / "java" / "cat" / "narezany" / "margyt"

ANDROID_STUBS = {
    "android/content/Context.java": (
        "package android.content;"
        "public class Context {"
        "  public SharedPreferences prefs = new SharedPreferences();"
        "  public SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }"
        "  public static final int MODE_PRIVATE = 0;"
        "}"
    ),
    "android/content/SharedPreferences.java": (
        "package android.content; import java.util.*;"
        "public class SharedPreferences {"
        "  public final Map<String, Object> data = new HashMap<String, Object>();"
        "  public boolean getBoolean(String k, boolean d) { Object v = data.get(k); return v instanceof Boolean ? (Boolean) v : d; }"
        "  public int getInt(String k, int d) { Object v = data.get(k); return v instanceof Integer ? (Integer) v : d; }"
        "  public Editor edit() { return new Editor(this); }"
        "  public static class Editor {"
        "    final SharedPreferences host;"
        "    Editor(SharedPreferences h) { host = h; }"
        "    public Editor putBoolean(String k, boolean v) { host.data.put(k, v); return this; }"
        "    public Editor putInt(String k, int v) { host.data.put(k, v); return this; }"
        "    public void apply() {}"
        "  }"
        "}"
    ),
    "android/graphics/Color.java": (
        "package android.graphics;"
        "public class Color {"
        "  public static int alpha(int c) { return c >>> 24; }"
        "  public static int red(int c) { return (c >> 16) & 255; }"
        "  public static int green(int c) { return (c >> 8) & 255; }"
        "  public static int blue(int c) { return c & 255; }"
        "  public static int argb(int a, int r, int g, int b) { return (a << 24) | (r << 16) | (g << 8) | b; }"
        "}"
    ),
    "android/graphics/ColorFilter.java": "package android.graphics; public class ColorFilter {}",
    "android/graphics/PixelFormat.java": "package android.graphics; public class PixelFormat { public static final int OPAQUE = -1, TRANSLUCENT = -3; }",
    "android/graphics/Shader.java": "package android.graphics; public class Shader { public enum TileMode { CLAMP, REPEAT, MIRROR } }",
    "android/graphics/LinearGradient.java": (
        "package android.graphics;"
        "public class LinearGradient extends Shader {"
        "  public LinearGradient(float x0, float y0, float x1, float y1, int[] colors, float[] pos, TileMode tile) {}"
        "}"
    ),
    "android/graphics/RadialGradient.java": (
        "package android.graphics;"
        "public class RadialGradient extends Shader {"
        "  public RadialGradient(float cx, float cy, float r, int[] colors, float[] stops, TileMode tile) {}"
        "}"
    ),
    "android/graphics/Paint.java": (
        "package android.graphics;"
        "public class Paint {"
        "  public static final int ANTI_ALIAS_FLAG = 1;"
        "  public enum Style { FILL, STROKE }"
        "  public float strokeWidth = 1f; public int colour;"
        "  public Paint(int f) {}"
        "  public void setStyle(Style s) {}"
        "  public void setShader(Shader s) {}"
        "  public void setColor(int c) { colour = c; }"
        "  public void setAlpha(int a) {}"
        "  public void setColorFilter(ColorFilter f) {}"
        "  public enum Join { ROUND } public enum Cap { ROUND } public void setStrokeJoin(Join j) {} public void setStrokeCap(Cap c) {} public void setStrokeWidth(float w) { strokeWidth = w; }"
        "  public float getStrokeWidth() { return strokeWidth; }"
        "}"
    ),
    "android/graphics/Rect.java": (
        "package android.graphics;"
        "public class Rect {"
        "  public int left, top, right, bottom;"
        "  public Rect() {}"
        "  public Rect(int l, int t, int r, int b) { left = l; top = t; right = r; bottom = b; }"
        "  public boolean isEmpty() { return left >= right || top >= bottom; }"
        "  public int width() { return right - left; }"
        "  public int height() { return bottom - top; } public float exactCenterX() { return (left + right) / 2f; } public float exactCenterY() { return (top + bottom) / 2f; }"
        "}"
    ),
    "android/graphics/RectF.java": (
        "package android.graphics;"
        "public class RectF {"
        "  public float left, top, right, bottom;"
        "  public RectF() {}"
        "  public RectF(float l, float t, float r, float b) { set(l, t, r, b); }"
        "  public void set(float l, float t, float r, float b) { left = l; top = t; right = r; bottom = b; } public void set(Rect r) { set(r.left, r.top, r.right, r.bottom); }"
        "  public boolean isEmpty() { return left >= right || top >= bottom; }"
        "  public float width() { return right - left; }"
        "  public float height() { return bottom - top; }"
        "  public float centerX() { return (left + right) / 2f; }"
        "}"
    ),
    "android/graphics/Path.java": (
        "package android.graphics;"
        "public class Path {"
        "  public enum Direction { CW, CCW }"
        "  public void rewind() {}"
        "  public void moveTo(float x, float y) {}"
        "  public void lineTo(float x, float y) {}"
        "  public void quadTo(float x1, float y1, float x2, float y2) {}"
        "  public void cubicTo(float x1, float y1, float x2, float y2, float x3, float y3) {}"
        "  public void addRoundRect(RectF r, float rx, float ry, Direction d) {} public void addRoundRect(RectF r, float[] rad, Direction d) {} public void addCircle(float x, float y, float r, Direction d) {} public void addOval(RectF r, Direction d) {} public void addPath(Path p) {}"
        "  public void close() {}"
        "}"
    ),
    "android/graphics/Canvas.java": (
        "package android.graphics;"
        "public class Canvas {"
        "  public int paths, rects, circles, ovals, clips;"
        "  public int save() { return 1; }"
        "  public void restoreToCount(int n) {}"
        "  public boolean clipPath(Path p) { clips++; return true; }"
        "  public void drawPath(Path p, Paint q) { paths++; }"
        "  public void drawRect(Rect r, Paint q) { rects++; }"
        "  public void drawRect(RectF r, Paint q) { rects++; }"
        "  public void drawRect(float l, float t, float r, float b, Paint q) { rects++; }"
        "  public void drawCircle(float cx, float cy, float r, Paint q) { circles++; }"
        "  public void drawOval(RectF r, Paint q) { ovals++; } public void drawLine(float x0, float y0, float x1, float y1, Paint q) {}"
        "}"
    ),
    "android/graphics/drawable/Drawable.java": (
        "package android.graphics.drawable;"
        "public abstract class Drawable {"
        "  private android.graphics.Rect bounds = new android.graphics.Rect();"
        "  public void setBounds(int l, int t, int r, int b) { bounds = new android.graphics.Rect(l, t, r, b); }"
        "  public android.graphics.Rect getBounds() { return bounds; }"
        "  public void invalidateSelf() {}"
        "  public abstract void draw(android.graphics.Canvas c);"
        "  public abstract void setAlpha(int a);"
        "  public abstract void setColorFilter(android.graphics.ColorFilter f);"
        "  public abstract int getOpacity();"
        "}"
    ),
    "cat/narezany/margyt/Margy.java": (
        "package cat.narezany.margyt;"
        "final class Margy {"
        "  static final String PREFS = \"margyt\";"
        "  static android.content.Context ctx = new android.content.Context();"
        "  static android.content.Context context() { return ctx; }"
        "}"
    ),
    "cat/narezany/margyt/Version.java": (
        "package cat.narezany.margyt;"
        "final class Version { static boolean LITE = false; }"
    ),
    "cat/narezany/margyt/Accent.java": (
        "package cat.narezany.margyt;"
        "final class Accent {"
        "  static int current = 0xFF00A8E8;"
        "  static int colour() { return current; }"
        "  static void set(int c) { current = c; }"
        "}"
    ),
    "cat/narezany/margyt/Md3.java": ("package cat.narezany.margyt; final class Md3 { static final String KEY_FEED=\"f\",KEY_ICONS=\"i\",KEY_PROFILE=\"p\",KEY_INBOX=\"x\"; static void set(String k, boolean on) {} }"),
    "cat/narezany/margyt/Themes.java": ("package cat.narezany.margyt; final class Themes { static void setMaterial(boolean b){} static void setBackground(int c){} static void setText(int c){} static void setStrength(int s){} static void setEnabled(boolean b){} }"),
    "cat/narezany/margyt/NavBar.java": (
        "package cat.narezany.margyt;"
        "final class NavBar {"
        "  static final int CAPSULE = 0, FLOATING = 1, GLASS = 2, AERO = 3;"
        "  static boolean enabled; static int style;"
        "  static void setEnabled(boolean on) { enabled = on; }"
        "  static void setStyle(int s) { style = s; }"
        "}"
    ),
}

DRIVER = """
package cat.narezany.margyt;
import android.graphics.*;
import android.graphics.drawable.Drawable;
public class FrutigerAeroDriver {
    public static void main(String[] args) {
        FrutigerAero.forget();
        if (FrutigerAero.isEnabled()) throw new AssertionError("should default off");
        FrutigerAero.setEnabled(true);
        if (!FrutigerAero.isEnabled()) throw new AssertionError("should toggle on");

        Version.LITE = true;
        if (FrutigerAero.isEnabled()) throw new AssertionError("LITE must stay off");
        Version.LITE = false;

        FrutigerAero.applyPreset();
        if (!FrutigerAero.isEnabled() || Accent.colour() != FrutigerAero.SKY_ACCENT
                || !NavBar.enabled || NavBar.style != NavBar.AERO) {
            throw new AssertionError("applyPreset mismatch");
        }

        if (!FrutigerAero.isDark(0xFF0E1621)) throw new AssertionError("dark colour detection");
        if (FrutigerAero.isDark(0xFFEAF7FF)) throw new AssertionError("light colour detection");
        if ((FrutigerAero.withAlpha(0xFF112233, 0x80) >>> 24) != 0x80) throw new AssertionError("alpha");

        Canvas cv = new Canvas();
        Path path = new Path();
        RectF rect = new RectF(0, 0, 200, 64);
        FrutigerAero.drawGlassPanel(cv, path, rect, 0xFF102438, FrutigerAero.SKY_ACCENT, true, 1f);
        if (cv.paths < 3 || cv.clips < 1) throw new AssertionError("panel did not draw");

        FrutigerAero.drawGlassOrb(cv, 24f, 24f, 12f, FrutigerAero.SKY_ACCENT, 1f);
        if (cv.circles < 2 || cv.ovals < 2) throw new AssertionError("orb did not draw");

        Drawable bg = FrutigerAero.backdropDrawable(0xFF101820, FrutigerAero.SKY_ACCENT, true);
        bg.setBounds(0, 0, 360, 800);
        bg.draw(cv);
        if (cv.rects < 2) throw new AssertionError("backdrop did not draw");
        for (int i = 0; i < 4; i++) AeroIcons.drawFeedIconAt(cv, i, i == 0, 24f, 24f, 32f);
        for (int i = 0; i < 5; i++) AeroIcons.drawNavIcon(cv, i, i == 0, 0f, 0f, 24f);
        FrutigerAero.setGlossStrength(100); if (FrutigerAero.glossStrength() != 100) throw new AssertionError("gloss");
        FrutigerAero.setBackdropStyle(FrutigerAero.BACKDROP_AURORA); if (FrutigerAero.backdropStyle() != FrutigerAero.BACKDROP_AURORA) throw new AssertionError("backdrop");
    }
}
"""


class FrutigerAeroTests(unittest.TestCase):
    def test_wiring_and_localizations(self):
        local = (JAVA / "Local.java").read_text(encoding="utf-8")
        expected_strings = [
            "Стиль Frutiger Aero",
            "Глянцевое стекло, блики, аква-переключатели и фон в духе Frutiger Aero",
            "Пресет Frutiger Aero",
            "Включить стиль, небесно-аква акцент и стеклянную панель",
            "Frutiger Aero",
            "В капсуле название видно у открытой вкладки. В плавающей панели видны только иконки. В iOS Liquid Glass и Frutiger Aero подписи видны всегда.",
        ]
        for text in expected_strings:
            self.assertIn(f'add("{text}"', local, f"Missing Local.java translation for: {text}")

        navbar = (JAVA / "NavBar.java").read_text(encoding="utf-8")
        self.assertRegex(navbar, r"\bAERO\s*=\s*3\b")
        self.assertIn("FrutigerAero.drawGlassPanel", navbar)
        self.assertIn("FrutigerAero.drawGlassOverlay", navbar)

        expressive = (JAVA / "Expressive.java").read_text(encoding="utf-8")
        self.assertIn("FrutigerAero.drawTileGlassOverlay", expressive)

        m3switch = (JAVA / "M3Switch.java").read_text(encoding="utf-8")
        self.assertIn("FrutigerAero.drawGlassOrb", m3switch)

        md3 = (JAVA / "Md3.java").read_text(encoding="utf-8")
        self.assertIn("FrutigerAero.drawGlassOverlay", md3)

        preview = (JAVA / "DesignPreview.java").read_text(encoding="utf-8")
        self.assertIn("F_AERO", preview)
        self.assertIn("NavBar.AERO", preview)

        settings = (JAVA / "SettingsActivity.java").read_text(encoding="utf-8")
        self.assertIn("FrutigerAero.backdropDrawable", settings)
        self.assertIn("this::showAeroSettings", settings)
        self.assertIn("NavBar.AERO", settings)

    @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "requires javac and java")
    def test_frutiger_aero_runtime(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            sources = dict(ANDROID_STUBS)
            sources["cat/narezany/margyt/FrutigerAero.java"] = (JAVA / "FrutigerAero.java").read_text(encoding="utf-8")
            sources["cat/narezany/margyt/AeroIcons.java"] = (JAVA / "AeroIcons.java").read_text(encoding="utf-8")
            sources["cat/narezany/margyt/FrutigerAeroDriver.java"] = DRIVER
            files = []
            for rel, code in sources.items():
                target = root / rel
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(code, encoding="utf-8")
                files.append(str(target))
            out = root / "out"
            out.mkdir()
            subprocess.check_call(["javac", "-source", "8", "-target", "8", "-d", str(out)] + files)
            subprocess.check_call(["java", "-cp", str(out), "cat.narezany.margyt.FrutigerAeroDriver"])


if __name__ == "__main__":
    unittest.main()
