package cat.narezany.margyt;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * The bottom bar as one rounded capsule: icons in a row, and the tab you are
 * on opened out into a pill with its name beside the icon.
 *
 * TikTok's bar is not replaced. Its tabs stay where they are and go on doing
 * everything they do -- the double tap that refreshes the feed, the hold that
 * switches accounts, the hold the mod adds to the inbox. What changes is what
 * is seen: the bar draws this over itself, its own tabs are clipped down to
 * nothing, and the strip of colour it lay on is put away for as long as the
 * capsule is worn, so the capsule floats on whatever is behind the bar. And
 * because a tab that is open is wider than one that is not, each of
 * TikTok's tabs is moved and stretched, out of sight, to lie under the place
 * its icon is drawn, so a touch lands on the tab it looks like it lands on.
 *
 * Nothing here is known by a name of TikTok's. The bar is the row of equal,
 * clickable groups at the bottom of the screen with one of them selected; a
 * tab's name, its number and its dot are read off the views TikTok puts in
 * it, in whatever language they are in. The first tab is home, the last is
 * the profile, the one before it the inbox and the one in the middle with no
 * name is the button that makes a video. A tab that is none of those keeps
 * the icon TikTok gave it.
 */
final class NavBar {

    private NavBar() {}

    static final String KEY = "nav_capsule";
    /** Whether the bar stays in sight, dimmed like the rest, while the screen saver is on. */
    static final String KEY_KEEP = "nav_keep_dimmed";
    /** How long a touch where the bar was brings it back for. */
    private static final long PEEK = 5000L;

    static boolean isKept() {
        SharedPreferences prefs = prefs();
        return prefs != null && prefs.getBoolean(KEY_KEEP, false);
    }

    static void setKept(boolean kept) {
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY_KEEP, kept).apply();
    }

    private static final int HOME = 0, FRIENDS = 1, CREATE = 2, INBOX = 3, PROFILE = 4, OTHER = 5;
    private static final String[] FRIEND_WORDS = {"друзья", "friends", "друзі"};

    // Google's Material Symbols, the rounded set, as they are published: a square of 960 with its top at -960.
    private static final String HOME_ON = "M160-200v-360q0-19 8.5-36t23.5-28l240-180q21-16 48-16t48 16l240 180q15 11 23.5 28t8.5 36v360q0 33-23"
            + ".5 56.5T720-120H600q-17 0-28.5-11.5T560-160v-200q0-17-11.5-28.5T520-400h-80q-17 0-28.5 11.5T400-360v"
            + "200q0 17-11.5 28.5T360-120H240q-33 0-56.5-23.5T160-200Z";
    private static final String HOME_OFF = "M240-200h120v-200q0-17 11.5-28.5T400-440h160q17 0 28.5 11.5T600-400v200h120v-360L480-740 240-560v360"
            + "Zm-80 0v-360q0-19 8.5-36t23.5-28l240-180q21-16 48-16t48 16l240 180q15 11 23.5 28t8.5 36v360q0 33-23."
            + "5 56.5T720-120H560q-17 0-28.5-11.5T520-160v-200h-80v200q0 17-11.5 28.5T400-120H240q-33 0-56.5-23.5T1"
            + "60-200Zm320-270Z";
    private static final String FRIENDS_ON = "M40-272q0-34 17.5-62.5T104-378q62-31 126-46.5T360-440q66 0 130 15.5T616-378q29 15 46.5 43.5T680-272v"
            + "32q0 33-23.5 56.5T600-160H120q-33 0-56.5-23.5T40-240v-32Zm698 112q11-18 16.5-38.5T760-240v-40q0-44-2"
            + "4.5-84.5T666-434q51 6 96 20.5t84 35.5q36 20 55 44.5t19 53.5v40q0 33-23.5 56.5T840-160H738ZM360-480q-"
            + "66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47Zm400-160q0 66-47 113t-"
            + "113 47q-11 0-28-2.5t-28-5.5q27-32 41.5-71t14.5-81q0-42-14.5-81T544-792q14-5 28-6.5t28-1.5q66 0 113 4"
            + "7t47 113Z";
    private static final String FRIENDS_OFF = "M40-272q0-34 17.5-62.5T104-378q62-31 126-46.5T360-440q66 0 130 15.5T616-378q29 15 46.5 43.5T680-272v"
            + "32q0 33-23.5 56.5T600-160H120q-33 0-56.5-23.5T40-240v-32Zm800 112H738q11-18 16.5-38.5T760-240v-40q0-"
            + "44-24.5-84.5T666-434q51 6 96 20.5t84 35.5q36 20 55 44.5t19 53.5v40q0 33-23.5 56.5T840-160ZM360-480q-"
            + "66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47Zm400-160q0 66-47 113t-"
            + "113 47q-11 0-28-2.5t-28-5.5q27-32 41.5-71t14.5-81q0-42-14.5-81T544-792q14-5 28-6.5t28-1.5q66 0 113 4"
            + "7t47 113ZM120-240h480v-32q0-11-5.5-20T580-306q-54-27-109-40.5T360-360q-56 0-111 13.5T140-306q-9 5-14"
            + ".5 14t-5.5 20v32Zm240-320q33 0 56.5-23.5T440-640q0-33-23.5-56.5T360-720q-33 0-56.5 23.5T280-640q0 33"
            + " 23.5 56.5T360-560Zm0 320Zm0-400Z";
    private static final String INBOX_ON = "M160-160q-33 0-56.5-23.5T80-240v-480q0-33 23.5-56.5T160-800h640q33 0 56.5 23.5T880-720v480q0 33-23.5"
            + " 56.5T800-160H160Zm320-287q5 0 10.5-1.5T501-453l283-177q8-5 12-12.5t4-16.5q0-20-17-30t-35 1L480-520 "
            + "212-688q-18-11-35-.5T160-659q0 10 4 17.5t12 11.5l283 177q5 3 10.5 4.5T480-447Z";
    private static final String INBOX_OFF = "M160-160q-33 0-56.5-23.5T80-240v-480q0-33 23.5-56.5T160-800h640q33 0 56.5 23.5T880-720v480q0 33-23.5"
            + " 56.5T800-160H160Zm640-480L501-453q-5 3-10.5 4.5T480-447q-5 0-10.5-1.5T459-453L160-640v400h640v-400Z"
            + "M480-520l320-200H160l320 200ZM160-640v10-59 1-32 32-.5 58.5-10 400-400Z";
    private static final String PROFILE_ON = "M480-480q-66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47ZM160-240v-32"
            + "q0-34 17.5-62.5T224-378q62-31 126-46.5T480-440q66 0 130 15.5T736-378q29 15 46.5 43.5T800-272v32q0 33"
            + "-23.5 56.5T720-160H240q-33 0-56.5-23.5T160-240Z";
    private static final String PROFILE_OFF = "M480-480q-66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47ZM160-240v-32"
            + "q0-34 17.5-62.5T224-378q62-31 126-46.5T480-440q66 0 130 15.5T736-378q29 15 46.5 43.5T800-272v32q0 33"
            + "-23.5 56.5T720-160H240q-33 0-56.5-23.5T160-240Zm80 0h480v-32q0-11-5.5-20T700-306q-54-27-109-40.5T480"
            + "-360q-56 0-111 13.5T260-306q-9 5-14.5 14t-5.5 20v32Zm240-320q33 0 56.5-23.5T560-640q0-33-23.5-56.5T4"
            + "80-720q-33 0-56.5 23.5T400-640q0 33 23.5 56.5T480-560Zm0-80Zm0 400Z";
    /** The icon of each kind of tab, open and not. */
    private static final String[][] OUTLINES = {
            {HOME_OFF, HOME_ON}, {FRIENDS_OFF, FRIENDS_ON}, null, {INBOX_OFF, INBOX_ON}, {PROFILE_OFF, PROFILE_ON}, null};
    private static final Path[][] DRAWN = new Path[OUTLINES.length][2];

    /** How long a tab takes to open, in milliseconds. */
    private static final long OPENING = 350L;
    /** How often the colour under the bar is looked at again. */
    private static final long LOOK_AGAIN = 200L;
    /** How long the capsule takes to go from the colours of one page to those of the next. */
    private static final long FADE = 320L;
    private static final int TRIES = 20;
    private static final long BETWEEN = 600L;

    // -------------------------------------------------------------- the switch

    static boolean isEnabled() {
        if (Version.LITE) return false;
        SharedPreferences prefs = prefs();
        return prefs == null || prefs.getBoolean(KEY, false);
    }

    static void setEnabled(boolean on) {
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY, on).apply();
    }

    /** The name of the open tab is written beside its icon, or only the icon is shown. */
    static final String KEY_NAMES = "nav_tab_names";
    private static volatile Boolean names;

    static boolean namesShown() {
        Boolean known = names;
        if (known != null) return known.booleanValue();
        SharedPreferences prefs = prefs();
        boolean value = prefs == null || prefs.getBoolean(KEY_NAMES, true);
        names = Boolean.valueOf(value);
        return value;
    }

    static void setNamesShown(boolean on) {
        names = Boolean.valueOf(on);
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY_NAMES, on).apply();
    }

    /** How the bar looks: connected, floating, a translucent glass lens, or Frutiger Aero glass. */
    static final String KEY_STYLE = "nav_style";
    static final int CAPSULE = 0, FLOATING = 1, GLASS = 2, AERO = 3, CLASSIC = 4;
    private static volatile int chosen = -1;

    static int style() {
        int known = chosen;
        if (known >= 0) return known;
        SharedPreferences prefs = prefs();
        if (prefs == null) return CAPSULE;
        int value = prefs.getInt(KEY_STYLE, CAPSULE);
        if (value != FLOATING && value != GLASS && value != AERO && value != CLASSIC) value = CAPSULE;
        if (value == GLASS && android.os.Build.VERSION.SDK_INT < 31) value = FLOATING;
        chosen = value;
        return value;
    }

    static void setStyle(int style) {
        if (style != FLOATING && style != GLASS && style != AERO && style != CLASSIC) style = CAPSULE;
        if (style == GLASS && android.os.Build.VERSION.SDK_INT < 31) style = FLOATING;
        chosen = style;
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putInt(KEY_STYLE, style).apply();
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

    /** Whether this is a bar the capsule is on, and so one whose background is not to be put back. */
    static boolean wears(View view) {
        Capsule capsule = BARS.get(view);
        return capsule != null && capsule.worn;
    }


    /** A chrome holder can be larger than the tab row itself. */
    static boolean inside(View ancestor) {
        for (java.util.Map.Entry<View, Capsule> entry : BARS.entrySet()) {
            if (!entry.getValue().worn) continue;
            View view = entry.getKey();
            for (int depth = 0; view != null && depth < 20; depth++) {
                if (view == ancestor) return true;
                android.view.ViewParent parent = view.getParent();
                view = parent instanceof View ? (View) parent : null;
            }
        }
        return false;
    }

    // ----------------------------------------------------------- finding the bar

    private static final WeakHashMap<View, Capsule> BARS = new WeakHashMap<View, Capsule>();
    private static WeakReference<ViewTreeObserver> watched = new WeakReference<ViewTreeObserver>(null);
    private static WeakReference<View> screen = new WeakReference<View>(null);
    private static long looked;

    private static final ViewTreeObserver.OnPreDrawListener EVERY_FRAME = () -> {
        long probe = Probe.start();
        try {
            boolean on = isEnabled(), any = false;
            for (java.util.Map.Entry<View, Capsule> entry : BARS.entrySet()) {
                View bar = entry.getKey();
                if (bar == null || !bar.isAttachedToWindow()) continue;
                any = true;
                if (on) entry.getValue().settle((ViewGroup) bar);
                else entry.getValue().leave((ViewGroup) bar);
            }
            // TikTok builds the bar again now and then without the screen changing
            View root = screen.get();
            long now = SystemClock.uptimeMillis();
            if (on && !any && root != null && now - looked > 2000L) {
                looked = now;
                look(root, TRIES);
            }
        } catch (Throwable ignored) {
            // a bar taken apart in the middle of a frame is looked at again on the next
        }
        Probe.stop(Probe.NAV_FRAME, probe);
        return true;
    };

    /** A screen came up. The bar is put together after it, so it is looked for more than once. */
    static void attach(Activity activity) {
        try {
            if (isEnabled()) look(activity.getWindow().getDecorView(), 0);
        } catch (Throwable error) {
            Diary.detail("nav bar: " + error);
        }
    }

    private static void look(final View root, final int attempt) {
        try {
            ViewGroup bar = find(root, root, 0);
            if (bar != null) {
                if (!BARS.containsKey(bar)) {
                    BARS.put(bar, new Capsule(bar.getResources().getDisplayMetrics().density));
                    Diary.detail("nav bar: " + bar.getChildCount() + " tabs");
                }
                screen = new WeakReference<View>(root);
                ViewTreeObserver next = root.getViewTreeObserver(), old = watched.get();
                if (next != old && next.isAlive()) {
                    if (old != null && old.isAlive()) old.removeOnPreDrawListener(EVERY_FRAME);
                    next.addOnPreDrawListener(EVERY_FRAME);
                    watched = new WeakReference<ViewTreeObserver>(next);
                }
                bar.invalidate();
            } else if (attempt < TRIES) {
                // No asking whether the window is up: on a cold start it is not
                // yet when the screen says it has come, and a wait posted to a
                // view is kept until it is.
                root.postDelayed(() -> look(root, attempt + 1), BETWEEN);
            }
        } catch (Throwable error) {
            Diary.detail("nav bar: " + error);
        }
    }

    private static ViewGroup find(View view, View root, int depth) {
        if (!(view instanceof ViewGroup) || depth > 30 || view.getVisibility() != View.VISIBLE) return null;
        ViewGroup group = (ViewGroup) view;
        if (isBar(group, root)) return group;
        for (int i = 0; i < group.getChildCount(); i++) {
            ViewGroup found = find(group.getChildAt(i), root, depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    /** A row of equal clickable groups across the bottom of the screen, one of them selected. */
    private static boolean isBar(ViewGroup group, View root) {
        int wide = group.getWidth(), tall = group.getHeight();
        if (tall <= 0 || wide < root.getWidth() * 0.9f || tall > root.getHeight() * 0.15f) return false;
        int[] at = new int[2], origin = new int[2];
        group.getLocationOnScreen(at);
        root.getLocationOnScreen(origin);
        if (at[1] - origin[1] < root.getHeight() * 0.8f) return false;
        int tabs = 0, named = 0, selected = 0, width = -1;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (!(child instanceof ViewGroup) || !child.isClickable()) return false;
            if (width < 0) width = child.getWidth();
            else if (Math.abs(child.getWidth() - width) > 2) return false;
            tabs++;
            if (name((ViewGroup) child) != null) named++;
            if (child.isSelected()) selected++;
        }
        return tabs >= 3 && tabs <= 6 && named >= 2 && selected == 1 && width > 0;
    }

    // ------------------------------------------------------- reading a tab

    /** What a tab is called: the first text in it that is not a number. */
    private static String name(ViewGroup tab) {
        for (int i = 0; i < tab.getChildCount(); i++) {
            View child = tab.getChildAt(i);
            if (!(child instanceof TextView)) continue;
            CharSequence text = ((TextView) child).getText();
            if (text == null || text.length() == 0 || text.length() > 24) continue;
            if (TabCount.of(text) == 0) return text.toString();
        }
        return null;
    }

    private static TextView nameView(ViewGroup tab) {
        for (int i = 0; i < tab.getChildCount(); i++) {
            View child = tab.getChildAt(i);
            if (!(child instanceof TextView)) continue;
            CharSequence text = ((TextView) child).getText();
            if (text != null && text.length() > 0 && TabCount.of(text) == 0) return (TextView) child;
        }
        return null;
    }

    /** The number on a tab, while it is one that is being shown. */
    private static String count(ViewGroup tab) {
        for (int i = 0; i < tab.getChildCount(); i++) {
            View child = tab.getChildAt(i);
            if (!(child instanceof TextView) || child.getVisibility() != View.VISIBLE) continue;
            if (child.getAlpha() < 0.05f || child.getWidth() == 0) continue;
            CharSequence text = ((TextView) child).getText();
            if (TabCount.of(text) > 0) return text.toString().trim();
        }
        return null;
    }

    /** The small dot TikTok puts on a tab for something new that has no number. */
    private static boolean dot(ViewGroup tab, float unit) {
        for (int i = 1; i < tab.getChildCount(); i++) {
            View child = tab.getChildAt(i);
            if (!(child instanceof ImageView) || child.getVisibility() != View.VISIBLE) continue;
            if (child.getAlpha() < 0.05f) continue;
            if (child.getWidth() > 0 && child.getWidth() <= 16 * unit && child.getHeight() <= 16 * unit) return true;
        }
        return false;
    }

    private static int kind(ViewGroup tab, int index, int count) {
        String name = name(tab);
        if (name == null && count % 2 == 1 && index == count / 2) return CREATE;
        if (index == 0) return HOME;
        if (index == count - 1) return PROFILE;
        if (index == count - 2 && count >= 4) return INBOX;
        if (name != null) {
            String said = name.trim().toLowerCase(Locale.ROOT);
            for (String word : FRIEND_WORDS) if (word.equals(said)) return FRIENDS;
        }
        return OTHER;
    }

    private static volatile Bitmap portrait;
    private static volatile String portraitOf;
    private static String asked;
    private static long askedAt;

    /**
     * The signed-in person's avatar, small. TikTok's own address for it, which
     * the mod remembers from the profile; fetched once, away from the main
     * thread, and again when the address changes. Null until it is here.
     */
    private static Bitmap face(final View bar) {
        final String address = Account.profileAvatar();
        if (address == null || !address.startsWith("https://")) return null;
        if (address.equals(portraitOf)) return portrait;
        long now = SystemClock.uptimeMillis();
        if (address.equals(asked) && now - askedAt < 60000L) return portrait;
        asked = address;
        askedAt = now;
        Net.away("nav avatar", () -> {
            try {
                byte[] raw = Net.bytes(address);
                if (raw == null) return;
                android.graphics.BitmapFactory.Options how = new android.graphics.BitmapFactory.Options();
                how.inJustDecodeBounds = true;
                android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length, how);
                how.inSampleSize = 1;
                while (Math.max(how.outWidth, how.outHeight) / how.inSampleSize > 256) how.inSampleSize *= 2;
                how.inJustDecodeBounds = false;
                Bitmap decoded = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length, how);
                if (decoded == null) return;
                portrait = decoded;
                portraitOf = address;
                bar.postInvalidate();
            } catch (Throwable error) {
                Diary.detail("nav bar: avatar: " + error);
            }
        });
        return portrait;
    }

    private static Path outline(int kind, boolean open) {
        if (OUTLINES[kind] == null) return null;
        Path known = DRAWN[kind][open ? 1 : 0];
        if (known != null) return known;
        final Path path = new Path();
        NavPlan.trace(OUTLINES[kind][open ? 1 : 0], new NavPlan.Pen() {
            @Override public void move(float x, float y) { path.moveTo(x, y); }
            @Override public void line(float x, float y) { path.lineTo(x, y); }
            @Override public void curve(float x1, float y1, float x2, float y2, float x, float y) {
                path.cubicTo(x1, y1, x2, y2, x, y);
            }
            @Override public void close() { path.close(); }
        });
        DRAWN[kind][open ? 1 : 0] = path;
        return path;
    }

    // ----------------------------------------------------------- one tab, drawn

    private static final class Tab {
        ViewGroup view;
        int kind;
        String name;
        float nameWide;
        String count;
        boolean dot;
        /** How far open it is, nought to one, and where that is heading. */
        float open, from, to;
        long since;
        /** How faint the screen saver has made it. */
        float shown = 1f;
        float left, right;
        /** Whether a finger is down on it: the state layer is drawn while it is. */
        boolean pressed;
    }

    // ----------------------------------------------------------- the capsule

    private static final class Capsule extends Drawable {
        private final float unit;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final RectF box = new RectF(), body = new RectF();
        private WeakReference<View> glassHost = new WeakReference<View>(null);
        private LiveGlass liveGlass, dropGlass;
        private boolean glassFailed;
        private float dropX = Float.NaN;
        private long dropAt;
        /** The round button apart from the capsule, and everything the bar reaches. */
        private final RectF fab = new RectF(), reach = new RectF();
        private int mode = CAPSULE;
        /** The height TikTok gave the bar, while the floating bar has made it taller. */
        private int heightWas = Integer.MIN_VALUE;
        private final android.graphics.Rect NOTHING = new android.graphics.Rect(-2, -2, -1, -1);
        private final PathInterpolator ease = new PathInterpolator(0.2f, 0f, 0f, 1f);
        private Tab[] tabs = new Tab[0];
        private boolean worn;
        private int ground = Color.BLACK, accent;
        private static final int IDLE = 0, PILL = 1, LIT = 2, QUIET = 3, PRIMARY = 4;
        /** What the capsule is drawn in now, what it was drawn in when the page changed, and what it is going to. */
        private final int[] shown = new int[5], was = new int[5], going = new int[5];
        private long fadeSince;
        private boolean coloured;
        private Drawable sampledFrom;
        private long sampledAt;
        /** Until when the bar is back in sight after a touch where it was. */
        private long peekUntil;
        private boolean listening;
        /** How far out of sight the screen saver has put the bar, nought to one, and where that is heading. */
        private float away, awayFrom, awayTo;
        private long awaySince;
        /** The background TikTok gave the bar, kept while the capsule is worn. */
        private Drawable own;
        private boolean ownKept;
        /** TikTok's thin rule that sits just above the bar, put away while the capsule is worn. */
        private final java.util.ArrayList<View> rules = new java.util.ArrayList<>();
        private Bitmap face;
        private android.graphics.BitmapShader faceShader;
        private final Paint facePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final android.graphics.Matrix faceFit = new android.graphics.Matrix();
        private Bitmap pixel;
        private Canvas pixelCanvas;
        private int wide, tall;
        /** The phone's font size setting, as it was last read: type is in sp, so it follows it. */
        private float font = 1f;

        private float sp(float size) {
            return size * unit * font;
        }

        /** A badge is a fixed 16dp tall, so what is written in it grows less than the rest. */
        private float spSmall(float size) {
            return size * unit * Math.min(font, 1.3f);
        }

        Capsule(float unit) {
            this.unit = unit;
            line.setStyle(Paint.Style.STROKE);
            words.setTextSize(sp(14f));
            small.setTextSize(spSmall(11f));
            small.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            small.setTextAlign(Paint.Align.CENTER);
        }

        /** Before every frame: what TikTok's bar says now, and whether that is what is drawn. */
        private long readAt;
        private boolean animates = true;
        private static final long READ_EVERY = 250L;

        void settle(ViewGroup bar) {
            glassHost = new WeakReference<View>(bar);
            long now = SystemClock.uptimeMillis();
            boolean changed = gather(bar);
            boolean moving = false;
            boolean read = changed || now - readAt >= READ_EVERY;
            if (style() != mode) {
                mode = style();
                changed = true;
                read = true;
            }
            if (read) {
                readAt = now;
                animates = Motion.enabled(bar.getContext());
                float scale = bar.getResources().getConfiguration().fontScale;
                if (scale > 0f && scale != font) {
                    font = scale;
                    words.setTextSize(sp(14f));
                    small.setTextSize(spSmall(11f));
                    // every name is measured again, at its new size
                    for (Tab tab : tabs) tab.name = null;
                    changed = true;
                }
            }
            boolean animated = animates;
            for (Tab tab : tabs) {
                boolean down = tab.view.isPressed();
                if (down != tab.pressed) {
                    tab.pressed = down;
                    changed = true;
                }
                // while a finger is down there is a frame after each one, so that lifting it is seen
                if (down) moving = true;
                float target = tab.view.isSelected() ? 1f : 0f;
                if (target != tab.to) {
                    tab.from = tab.open;
                    tab.to = target;
                    tab.since = now;
                }
                if (tab.open != tab.to) {
                    float passed = animated && worn ? (now - tab.since) / (float) OPENING : 1f;
                    tab.open = passed >= 1f ? tab.to
                            : tab.from + (tab.to - tab.from) * ease.getInterpolation(Math.max(0f, passed));
                    changed = true;
                    if (tab.open != tab.to) moving = true;
                }
                // What a tab says is read four times a second rather than on
                // every frame: each reading walks the tab and makes a string or
                // two, and at 120 frames a second that was thousands of them a
                // second for words that change a few times a day.
                if (!read) {
                    float shown = Math.max(0f, Math.min(1f, tab.view.getAlpha()));
                    if (Math.abs(shown - tab.shown) > 0.004f) {
                        tab.shown = shown;
                        changed = true;
                    }
                    continue;
                }
                String name = name(tab.view);
                if (name == null && tab.kind != CREATE) {
                    CharSequence said = tab.view.getContentDescription();
                    if (said != null && said.length() > 0 && said.length() <= 24) name = said.toString();
                }
                if (name == null ? tab.name != null : !name.equals(tab.name)) {
                    tab.name = name;
                    TextView from = nameView(tab.view);
                    words.setTypeface(from != null && from.getTypeface() != null ? from.getTypeface()
                            : Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    tab.nameWide = name == null ? 0f : words.measureText(name);
                    changed = true;
                }
                String count = count(tab.view);
                if (count == null ? tab.count != null : !count.equals(tab.count)) {
                    tab.count = count;
                    changed = true;
                }
                boolean dot = count == null && dot(tab.view, unit);
                if (dot != tab.dot) {
                    tab.dot = dot;
                    changed = true;
                }
                float shown = Math.max(0f, Math.min(1f, tab.view.getAlpha()));
                if (Math.abs(shown - tab.shown) > 0.004f) {
                    tab.shown = shown;
                    changed = true;
                }
            }
            // With the screen saver's eye shut the bar is not dimmed like the
            // rest: it goes altogether, and cannot be touched where it was.
            boolean dimmed = false;
            for (Tab tab : tabs) if (tab.shown < 0.99f) dimmed = true;
            // ...unless it is kept, or the place it was has just been touched
            float out = dimmed && Dim.isEnabled() && !isKept() && now >= peekUntil ? 1f : 0f;
            if (!listening) {
                listening = true;
                bar.setOnTouchListener((touched, event) -> {
                    // its tabs are off the screen while it is away, so a touch
                    // where it was comes here: it brings the bar back for a while
                    if (awayTo < 1f || event.getActionMasked() != android.view.MotionEvent.ACTION_DOWN) return false;
                    peekUntil = SystemClock.uptimeMillis() + PEEK;
                    touched.invalidate();
                    touched.postDelayed(touched::invalidate, PEEK + 50L);
                    return true;
                });
            }
            if (out != awayTo) {
                awayFrom = away;
                awayTo = out;
                awaySince = now;
            }
            if (away != awayTo) {
                float passed = animated && worn ? (now - awaySince) / 200f : 1f;
                away = passed >= 1f ? awayTo : awayFrom + (awayTo - awayFrom) * Math.max(0f, passed);
                changed = true;
                if (away != awayTo) moving = true;
            }
            // whatever TikTok or the theme has painted behind the tabs since the last frame is put away
            Drawable painted = bar.getBackground();
            if (painted != null) {
                own = painted;
                ownKept = true;
                bar.setBackground(null);
                changed = true;
            }
            Bitmap picture = face(bar);
            if (picture != face) {
                face = picture;
                faceShader = picture == null ? null : new android.graphics.BitmapShader(picture,
                        android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
                changed = true;
            }
            int under = under(bar, now), tint = Accent.colour();
            if (under != ground || tint != accent) {
                ground = under;
                accent = tint;
                changed = true;
            }
            // The colours follow the page the bar lies on, but not in one step: a light page and a dark one
            // are not a cut from one to the other, the capsule goes over to the new colours as it is looked at.
            int[] wanted = palette();
            if (!coloured) {
                coloured = true;
                System.arraycopy(wanted, 0, shown, 0, wanted.length);
                System.arraycopy(wanted, 0, going, 0, wanted.length);
            } else if (!java.util.Arrays.equals(wanted, going)) {
                System.arraycopy(shown, 0, was, 0, shown.length);
                System.arraycopy(wanted, 0, going, 0, wanted.length);
                fadeSince = now;
            }
            if (!java.util.Arrays.equals(shown, going)) {
                float passed = animated && worn ? (now - fadeSince) / (float) FADE : 1f;
                for (int k = 0; k < shown.length; k++) {
                    shown[k] = passed >= 1f ? going[k] : mix(was[k], going[k], ease.getInterpolation(Math.max(0f, passed)));
                }
                changed = true;
                if (passed < 1f) moving = true;
            }
            if (bar.getWidth() != wide || bar.getHeight() != tall) {
                wide = bar.getWidth();
                tall = bar.getHeight();
                setBounds(0, 0, wide, tall);
                changed = true;
            }
            if (!worn) {
                bar.getOverlay().add(this);
                worn = true;
                changed = true;
            }
            stretch(bar);
            rule(bar);
            clear(bar);
            if (changed) arrange(bar);
            place();
            if (changed || moving) bar.invalidate();
        }

        /** What was painted behind the bar by the views around it, put away so the page shows through. */
        private final java.util.ArrayList<View> bared = new java.util.ArrayList<>();
        private final java.util.ArrayList<Drawable> baredWas = new java.util.ArrayList<>();
        private final java.util.WeakHashMap<View, Integer> hiddenInboxSpacers = new java.util.WeakHashMap<>();
        private long spacerScanAt;

        /**
         * The floating bar lies on the page, so a plain strip the page paints under it (the bar's holder, or
         * a view as wide as the bar lying where it does) is taken away, and given back with the bar.
         */
        private void clear(ViewGroup bar) {
            if (mode == CAPSULE || mode == CLASSIC) {
                unclear();
                return;
            }
            if (mode == GLASS || mode == AERO) mergeContent(bar);
            else restoreSpacers();
            android.view.ViewParent parent = bar.getParent();
            if (!(parent instanceof ViewGroup)) return;
            ViewGroup holder = (ViewGroup) parent;
            // the holder, and every view above it that lies no higher than the bar does
            for (android.view.ViewParent up = holder; up instanceof ViewGroup; up = up.getParent()) {
                ViewGroup level = (ViewGroup) up;
                if (level.getParent() == null || level.getHeight() > 160 * unit) break;
                take(level);
            }
            for (int i = 0; i < holder.getChildCount(); i++) {
                View child = holder.getChildAt(i);
                if (child == bar || child.getVisibility() != View.VISIBLE) continue;
                if (child.getWidth() < bar.getWidth() * 0.9f || child.getHeight() > 220 * unit) continue;
                if (child.getBottom() < bar.getTop() - 2 * unit || child.getTop() > bar.getBottom()) continue;
                take(child);
            }
            // the filler TikTok lays under the bar, over the strip the gesture line is in: a view as wide as
            // the screen, lower than the bar's bottom, in any of the holders the bar lies in
            int[] at = new int[2], other = new int[2];
            bar.getLocationInWindow(at);
            int floor = at[1] + bar.getHeight();
            for (android.view.ViewParent up = bar.getParent(); up instanceof ViewGroup; up = up.getParent()) {
                ViewGroup level = (ViewGroup) up;
                for (int i = 0; i < level.getChildCount(); i++) {
                    View child = level.getChildAt(i);
                    if (child.getVisibility() != View.VISIBLE || child.getWidth() < bar.getWidth() * 0.9f
                            || child.getHeight() > 160 * unit || child.getBackground() == null) continue;
                    child.getLocationInWindow(other);
                    if (other[1] <= floor && other[1] + child.getHeight() >= at[1] - 2 * unit) take(child);
                }
            }
        }

        private void take(View view) {
            Drawable paint = view.getBackground();
            if (paint == null) return;
            int known = bared.indexOf(view);
            if (known >= 0) baredWas.set(known, paint);
            else { bared.add(view); baredWas.add(paint); }
            view.setBackground(null);
        }

        private void unclear() {
            restoreSpacers();
            for (int i = 0; i < bared.size(); i++) {
                if (bared.get(i).getBackground() == null) bared.get(i).setBackground(baredWas.get(i));
            }
            bared.clear();
            baredWas.clear();
        }

        /** The inbox list can fill its reserved row without moving feed controls. */
        private void mergeContent(ViewGroup bar) {
            long now = SystemClock.uptimeMillis();
            if (now - spacerScanAt < 250L) return;
            spacerScanAt = now;
            android.view.ViewParent parent = bar.getParent();
            if (!(parent instanceof ViewGroup)) return;
            ViewGroup holder = (ViewGroup) parent;
            int[] at = new int[2];
            bar.getLocationInWindow(at);
            // On this TikTok build the inbox fragment's explicit bottom spacer is `cha`.
            // Look inside the active page, since it is several levels below the bar's holder.
            for (String name : new String[] {"cha"}) {
                int spacerId = bar.getResources().getIdentifier(name, "id", bar.getContext().getPackageName());
                if (spacerId == 0) continue;
                for (int i = 0; i < holder.getChildCount(); i++) {
                    View page = holder.getChildAt(i);
                    if (page == bar) continue;
                    View spacer = page.findViewById(spacerId);
                    if (spacer != null && clearSpacerCandidate(spacer, bar.getWidth(), bar.getHeight(), at[1]))
                        return;
                }
            }
        }

        private boolean clearSpacerCandidate(View view, int width, int height, int top) {
            if (view.getVisibility() != View.VISIBLE || view.getWidth() < width * 0.9f
                    || Math.abs(view.getHeight() - height) > 2) return false;
            int[] at = new int[2];
            view.getLocationInWindow(at);
            if (Math.abs(at[1] - top) > 2) return false;
            if (!hiddenInboxSpacers.containsKey(view)) hiddenInboxSpacers.put(view, view.getVisibility());
            view.setVisibility(View.GONE);
            return true;
        }

        private void restoreSpacers() {
            for (java.util.Map.Entry<View, Integer> entry : hiddenInboxSpacers.entrySet())
                entry.getKey().setVisibility(entry.getValue());
            hiddenInboxSpacers.clear();
        }

        /** The mod's bar was switched off: TikTok's is given back as it was. */
        /**
         * Puts away the thin rule TikTok draws just above the bar: a view
         * a few pixels tall, as wide as the bar, whose bottom edge meets its top.
         * Whatever was put away and no longer matches is given back.
         */
        private void rule(ViewGroup bar) {
            java.util.ArrayList<View> found = new java.util.ArrayList<>();
            android.view.ViewParent parent = bar.getParent();
            if (parent instanceof ViewGroup) {
                ViewGroup holder = (ViewGroup) parent;
                for (int i = 0; i < holder.getChildCount(); i++) {
                    View child = holder.getChildAt(i);
                    if (child == bar || child.getVisibility() != View.VISIBLE) continue;
                    int height = child.getHeight();
                    if (height <= 0 || height > 3 * unit || child.getWidth() < bar.getWidth() * 0.8f) continue;
                    if (child.getTop() > bar.getTop() + 40 * unit || child.getBottom() < bar.getTop() - 6 * unit) continue;
                    found.add(child);
                }
            }
            for (View old : rules) if (!found.contains(old)) old.setAlpha(1f);
            for (View now : found) now.setAlpha(0f);
            rules.clear();
            rules.addAll(found);
        }

        /**
         * The floating bar is taller than TikTok's: the round button and the capsule need more than the
         * 49dp it has. The feed lies behind the bar, not above it, so growing the bar upward moves nothing
         * else, and the tabs, which are the bar's height, are then touched where the button is drawn.
         */
        private void stretch(ViewGroup bar) {
            android.view.ViewGroup.LayoutParams params = bar.getLayoutParams();
            if (params == null) return;
            int want = Math.round(60f * unit);
            if (mode == FLOATING && worn) {
                if (params.height >= 0 && params.height != want) {
                    if (heightWas == Integer.MIN_VALUE) heightWas = params.height;
                    params.height = want;
                    bar.setLayoutParams(params);
                }
            } else if (heightWas != Integer.MIN_VALUE) {
                params.height = heightWas;
                heightWas = Integer.MIN_VALUE;
                bar.setLayoutParams(params);
            }
        }

        void leave(ViewGroup bar) {
            if (!worn) return;
            worn = false;
            unclear();
            stretch(bar);
            for (View old : rules) old.setAlpha(1f);
            rules.clear();
            bar.getOverlay().remove(this);
            for (Tab tab : tabs) release(tab.view);
            tabs = new Tab[0];
            if (listening) bar.setOnTouchListener(null);
            listening = false;
            if (ownKept && bar.getBackground() == null) bar.setBackground(own);
            own = null;
            ownKept = false;
            sampledFrom = null;
            bar.invalidate();
        }

        private void release(View tab) {
            tab.setTranslationX(0f);
            tab.setScaleX(1f);
            tab.setClipBounds(null);
        }

        /** The tabs TikTok has in the bar at the moment. True when they are not the ones known. */
        private boolean gather(ViewGroup bar) {
            int count = 0;
            boolean same = true;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View child = bar.getChildAt(i);
                if (child.getVisibility() != View.VISIBLE || !(child instanceof ViewGroup)) continue;
                if (count >= tabs.length || tabs[count].view != child) same = false;
                count++;
            }
            if (same && count == tabs.length) return false;
            for (Tab old : tabs) release(old.view);
            Tab[] next = new Tab[count];
            int at = 0;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View child = bar.getChildAt(i);
                if (child.getVisibility() != View.VISIBLE || !(child instanceof ViewGroup)) continue;
                Tab tab = new Tab();
                tab.view = (ViewGroup) child;
                tab.kind = kind(tab.view, at, count);
                tab.open = tab.from = tab.to = child.isSelected() ? 1f : 0f;
                next[at++] = tab;
            }
            tabs = next;
            return true;
        }

        /**
         * The colour the capsule's own colours are mixed from: whatever is
         * painted under the bar on the page now showing, so that a light
         * page has a light capsule and a dark one a dark, and the black strip
         * TikTok keeps under a video has a dark one whatever the theme.
         *
         * It used to be the colour TikTok gave the bar, and then the colour
         * of the bar's own ancestors; but the bar is not part of the page it
         * is seen over, and both were dark on a light profile.
         */
        private int under(View bar, long now) {
            if (now - sampledAt < LOOK_AGAIN) return ground;
            sampledAt = now;
            return Md3.under(bar) | 0xFF000000;
        }

        /** The colours of the capsule on the page it lies on: Material 3's roles, taken from the page and the accent. */
        private int[] palette() {
            int ink = Md3.ink(ground);
            int[] out = new int[5];
            // there is no container: the buttons lie straight on the page, one tone up from it
            out[IDLE] = mix(ground, ink, 0.08f);
            out[PILL] = mix(ground, accent | 0xFF000000, 0.34f);
            // the name and the icon of the open tab are 4.5:1 on its indicator, whatever the accent is
            out[LIT] = readable(mix(accent | 0xFF000000, ink, 0.40f), out[PILL], ink, 4.5f);
            out[QUIET] = readable(mix(out[IDLE], ink, 0.80f), out[IDLE], ink, 4.5f);
            out[PRIMARY] = accent | 0xFF000000;
            return out;
        }

        private final Path blob = new Path();
        private final float[] radii = new float[8];

        /**
         * The corners of the button at `at` in a connected group (Material 3 Expressive): the two ends of the
         * group are fully round on the outside, every other corner is small, and the button that is chosen is
         * round all the way round. A button that is pressed squares off to the small corner, the shape morph.
         */
        private void corners(int at, float open, boolean pressed, float height) {
            float full = height / 2f, small = 8f * unit;
            float inner = small + (full - small) * open;
            float left = at == 0 ? full : inner, right = at == tabs.length - 1 ? full : inner;
            if (pressed) {
                left = Math.min(left, small);
                right = Math.min(right, small);
            }
            radii[0] = radii[1] = radii[6] = radii[7] = left;
            radii[2] = radii[3] = radii[4] = radii[5] = right;
        }

        private void shape(Canvas canvas, RectF area, Paint paint) {
            blob.rewind();
            blob.addRoundRect(area, radii, Path.Direction.CW);
            canvas.drawPath(blob, paint);
        }

        /** Where everything goes along the bar, for how far open each tab is now. */
        private void arrange(ViewGroup bar) {
            if (tabs.length == 0) return;
            float top = tabs[0].view.getTop(), bottom = tabs[0].view.getBottom();
            if (bottom <= top) {
                top = 0f;
                bottom = tall;
            }
            // the floating toolbar is 64dp tall where the bar has the room, and keeps 12dp from the sides
            if (mode == GLASS || mode == AERO) {
                arrangeGlass(top, bottom);
                return;
            }
            if (mode == FLOATING) {
                arrangeBar(top, bottom);
                return;
            }
            if (mode == CLASSIC) {
                arrangeClassic(top, bottom);
                return;
            }
            float room = Math.min(bottom - top - 6f * unit, 64f * unit);
            float middle = (top + bottom) / 2f;
            body.set(12f * unit, middle - room / 2f, wide - 12f * unit, middle + room / 2f);
            reach.set(body.left - unit, body.top - 8f * unit, body.right + unit, body.bottom + unit);
            float inside = 4f * unit, left = body.left + inside, right = body.right - inside;
            int centre = tabs.length / 2;
            if (tabs.length % 2 == 1 && tabs[centre].kind == CREATE) {
                // The button in the middle stays in the middle. A name that
                // opens takes its room from the tabs on its own side only.
                float half = Math.min(32f * unit, (right - left) / tabs.length / 2f);
                tabs[centre].left = body.centerX() - half;
                tabs[centre].right = body.centerX() + half;
                share(0, centre, left, tabs[centre].left);
                share(centre + 1, tabs.length, tabs[centre].right, right);
            } else {
                share(0, tabs.length, left, right);
            }
        }

        /** Classic Material 3 NavigationBar: full-width solid container with equal-width columns. */
        private void arrangeClassic(float top, float bottom) {
            fab.setEmpty();
            body.set(0f, top, wide, Math.max(bottom, tall));
            reach.set(0f, top, wide, Math.max(bottom, tall));
            float col = wide / tabs.length;
            for (int i = 0; i < tabs.length; i++) {
                tabs[i].left = col * i;
                tabs[i].right = col * (i + 1);
            }
            // Match the system navigation bar & bottom filler strip to Monet surfaceContainer seamlessly
            try {
                View host = glassHost.get();
                if (host != null) {
                    ProfileM3.Roles r = ProfileM3.rolesFor(Themes.isDark() ? 0xFF000000 : 0xFFFFFFFF);
                    int barCol = r.container;
                    host.setBackgroundColor(barCol);
                    int[] at = new int[2], other = new int[2];
                    host.getLocationInWindow(at);
                    int floor = at[1] + host.getHeight();
                    for (android.view.ViewParent up = host.getParent(); up instanceof ViewGroup; up = up.getParent()) {
                        ViewGroup level = (ViewGroup) up;
                        if (level.getHeight() <= Math.round(160f * unit)) {
                            level.setBackgroundColor(barCol);
                        }
                        for (int i = 0; i < level.getChildCount(); i++) {
                            View child = level.getChildAt(i);
                            if (child == host || child.getVisibility() != View.VISIBLE
                                    || child.getWidth() < wide * 0.9f || child.getHeight() > Math.round(160f * unit)) continue;
                            child.getLocationInWindow(other);
                            if (other[1] >= at[1] - Math.round(2f * unit) && other[1] <= floor + Math.round(64f * unit)) {
                                child.setBackgroundColor(barCol);
                            }
                        }
                    }
                    Context ctx = host.getContext();
                    if (ctx instanceof android.app.Activity) {
                        android.view.Window w = ((android.app.Activity) ctx).getWindow();
                        if (w != null) w.setNavigationBarColor(barCol);
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        /** The iOS tab bar is one floating lens with five equal touch areas. */
        private void arrangeGlass(float top, float bottom) {
            fab.setEmpty();
            float height = Math.max(42f * unit, Math.min(48f * unit, bottom - top - 2f * unit));
            float middle = (top + bottom) / 2f;
            body.set(16f * unit, middle - height / 2f, wide - 16f * unit, middle + height / 2f);
            reach.set(body.left - 2f * unit, body.top - 12f * unit, body.right + 2f * unit, body.bottom + 12f * unit);
            float left = body.left + 4f * unit;
            float column = (body.width() - 8f * unit) / tabs.length;
            for (int i = 0; i < tabs.length; i++) {
                tabs[i].left = left + column * i;
                tabs[i].right = left + column * (i + 1);
            }
        }

        /**
         * The floating bar: a capsule of the tabs and, apart from it, a large round-cornered button that
         * makes a video. With no such button the capsule takes the width.
         */
        private void arrangeBar(float top, float bottom) {
            int count = tabs.length;
            fab.setEmpty();
            boolean round = false;
            for (Tab tab : tabs) if (tab.kind == CREATE) round = true;
            float free = bottom - top - 12f * unit;
            float height = Math.max(40f * unit, Math.min(48f * unit, free));
            float size = round ? Math.max(height, Math.min(48f * unit, free)) : 0f;
            float base = bottom, margin = 16f * unit;
            float fabLeft = wide - margin - size;
            body.set(margin, base - height, round ? fabLeft - 16f * unit : wide - margin, base);
            if (round) fab.set(fabLeft, base - size, wide - margin, base);
            float inner = 4f * unit;
            int columns = count - (round ? 1 : 0);
            float column = columns <= 0 ? 0f : (body.width() - 2f * inner) / columns;
            int at = 0;
            for (Tab tab : tabs) {
                if (round && tab.kind == CREATE) {
                    tab.left = fab.left;
                    tab.right = fab.right;
                } else {
                    tab.left = body.left + inner + at * column;
                    tab.right = tab.left + column;
                    at++;
                }
            }
            reach.set(body.left - 2f * unit, (round ? Math.min(body.top, fab.top) : body.top) - 4f * unit,
                    (round ? fab.right : body.right) + 2f * unit, base + 4f * unit);
        }

        private void allCorners(float radius) {
            for (int k = 0; k < radii.length; k++) radii[k] = radius;
        }

        /** The tabs from one to another, side by side between two places on the bar. */
        private void share(int from, int to, float left, float right) {
            float[] open = new float[to - from], extra = new float[to - from];
            for (int i = from; i < to; i++) {
                open[i - from] = tabs[i].open;
                extra[i - from] = tabs[i].name == null || tabs[i].kind == CREATE ? 0f
                        : (namesShown() ? tabs[i].nameWide + 8f * unit : 0f) + badge(tabs[i]);
            }
            // 48dp: Material 3's smallest touch target
            float[] edges = NavPlan.edges(right - left, open, extra, 48f * unit);
            for (int i = from; i < to; i++) {
                tabs[i].left = left + edges[i - from];
                tabs[i].right = left + edges[i - from + 1];
            }
        }

        /** Each of TikTok's tabs goes under the place its icon is drawn, so that is where it is touched. */
        private void place() {
            // with a round button apart from the capsule, the capsule's own last tab is the one before it
            int last = tabs.length - 1;
            if (mode != CAPSULE && !fab.isEmpty()) while (last > 0 && tabs[last].kind == CREATE) last--;
            for (int i = 0; i < tabs.length; i++) {
                Tab tab = tabs[i];
                View view = tab.view;
                if (view.getWidth() <= 0) continue;
                // the margins of the bar belong to the tabs at its ends
                float left = i == 0 ? 0f : tab.left, right = i == tabs.length - 1 ? wide : tab.right;
                if (mode != CAPSULE && mode != CLASSIC) {
                    left = i == 0 ? body.left : tab.left;
                    right = i == last && tab.kind != CREATE ? body.right : tab.right;
                }
                float shift = (left + right) / 2f - (view.getLeft() + view.getWidth() / 2f);
                // a bar that is out of sight has its tabs off the side of the screen, where no finger is
                if (awayTo >= 1f) shift += wide * 3f;
                float stretch = (right - left) / view.getWidth();
                if (Math.abs(view.getPivotX() - view.getWidth() / 2f) > 0.5f) view.setPivotX(view.getWidth() / 2f);
                if (Math.abs(view.getTranslationX() - shift) > 0.5f) view.setTranslationX(shift);
                if (Math.abs(view.getScaleX() - stretch) > 0.002f) view.setScaleX(stretch);
                // still there and still touched, and not drawn
                if (view.getClipBounds() == null) view.setClipBounds(NOTHING);
            }
        }

        @Override
        public void draw(Canvas canvas) {
            if (tabs.length == 0 || body.isEmpty() || away >= 1f) return;
            int veil = away > 0f ? canvas.saveLayerAlpha(reach.left, reach.top, reach.right, reach.bottom,
                    Math.round(255f * (1f - away))) : -1;
            if (mode == GLASS || mode == AERO) {
                drawIos(canvas);
                if (veil >= 0) canvas.restoreToCount(veil);
                return;
            }
            if (mode == CLASSIC) {
                drawClassic(canvas);
                if (veil >= 0) canvas.restoreToCount(veil);
                return;
            }
            int idle = shown[IDLE], pill = shown[PILL], lit = shown[LIT], quiet = shown[QUIET], primary = shown[PRIMARY];

            // the buttons are 48dp tall, as many as fit of the 8dp it would like round them
            float lift = Math.max(4f * unit, Math.min(8f * unit, (body.height() - 48f * unit) / 2f));

            float middle = body.centerY(), icon = 24f * unit, gap = 6f * unit;
            // what the buttons lie in: the capsule bar has nothing, the floating one a capsule of its own
            if (mode != CAPSULE) {
                fill.setColor(idle);
                float r = body.height() / 2f;
                canvas.drawRoundRect(body, r, r, fill);
                if (FrutigerAero.isEnabled()) {
                    blob.rewind();
                    blob.addRoundRect(body, r, r, Path.Direction.CW);
                    FrutigerAero.drawGlassOverlay(canvas, blob, body, accent, FrutigerAero.isDark(idle), 0.9f);
                }
            }
            for (int at = 0; at < tabs.length; at++) {
                Tab tab = tabs[at];
                int saved = -1;
                if (tab.shown < 0.99f) {
                    saved = canvas.saveLayerAlpha(tab.left, reach.top, tab.right, reach.bottom,
                            Math.round(tab.shown * 255f));
                }
                float centre = (tab.left + tab.right) / 2f;
                if (tab.kind == CREATE && mode != CAPSULE) {
                    // the large button apart from the capsule
                    allCorners(fab.width() * 0.35f);
                    create(canvas, fab, primary, tab.pressed, fab.width() * 0.125f);
                } else if (tab.kind == CREATE && mode == CAPSULE) {
                    // a filled button of the same group: the same height and corners as the others
                    float height = body.height() - 2f * lift;
                    corners(at, 0f, tab.pressed, height);
                    box.set(tab.left + unit, body.top + lift, tab.right - unit, body.bottom - lift);
                    create(canvas, box, primary, tab.pressed);
                } else {
                    // a name too long for its tab is set a little smaller before it is cut short
                    boolean names = namesShown() && mode == CAPSULE;
                    float badge = mode == CAPSULE ? badge(tab) : 0f;
                    float room = Math.max(0f, tab.right - tab.left - 2f * 8f * unit - icon - gap - badge);
                    float shrink = tab.name == null || tab.nameWide <= room ? 1f : Math.max(0.82f, room / tab.nameWide);
                    float text = tab.name == null || !names ? 0f : Math.min(tab.nameWide * shrink, room);
                    float between = text > 0f ? gap : 0f;
                    if (mode == CAPSULE) {
                        // a connected button group: every tab is a button, 2dp from the next. The one chosen
                        // is fully round; the others have the group's small corners, and a button that is
                        // pressed squares off to the smallest, which is the shape morph of Material 3 Expressive
                        float half = (tab.right - tab.left) / 2f - unit;
                        float height = body.height() - 2f * lift;
                        corners(at, tab.open, tab.pressed, height);
                        box.set(centre - half, body.top + lift, centre + half, body.bottom - lift);
                        fill.setColor(mix(idle, pill, tab.open));
                        shape(canvas, box, fill);
                    } else {
                        // floating styles: a round indicator follows the open tab
                        float high = Math.min(48f * unit, body.height() - 8f * unit);
                        float half = Math.min((tab.right - tab.left) / 2f - 2f * unit, 32f * unit);
                        box.set(centre - half, middle - high / 2f, centre + half, middle + high / 2f);
                        allCorners(high / 2f);
                        if (tab.open > 0.01f) {
                            fill.setColor(pill);
                            fill.setAlpha(Math.round(255f * tab.open));
                            shape(canvas, box, fill);
                            fill.setAlpha(255);
                        }
                    }
                    if (tab.pressed) {
                        // Material 3's state layer: the colour of what is on it, a tenth of it
                        fill.setColor(mix(quiet, lit, tab.open));
                        fill.setAlpha(26);
                        shape(canvas, box, fill);
                        fill.setAlpha(255);
                    }
                    float content = icon + tab.open * (between + text + badge);
                    float start = centre - content / 2f;
                    int colour = mix(quiet, lit, tab.open);
                    emblem(canvas, tab, start, middle - icon / 2f, icon, colour);
                    if (tab.name != null && tab.open > 0.05f && text > 0f) {
                        int clip = canvas.save();
                        canvas.clipRect(start + icon, body.top, Math.min(start + icon + gap + text, tab.right), body.bottom);
                        words.setTextSize(sp(14f) * shrink);
                        words.setColor(colour);
                        words.setAlpha(Math.round(255f * tab.open));
                        Paint.FontMetrics metrics = words.getFontMetrics();
                        canvas.drawText(tab.name, start + icon + gap,
                                middle - (metrics.ascent + metrics.descent) / 2f, words);
                        words.setTextSize(sp(14f));
                        canvas.restoreToCount(clip);
                    }
                    if (tab.count != null) {
                        // on the corner of the icon while the tab is shut, and after its name once
                        // it is open, where it is not over the first letters of it
                        float spread = mode == CAPSULE ? tab.open : 0f;
                        float high = 16f * unit;
                        float shutLeft = start + icon - 9f * unit, shutUp = Math.max(body.top + unit, middle - icon / 2f - 5f * unit);
                        float openLeft = start + icon + between + text + 4f * unit, openUp = middle - high / 2f;
                        number(canvas, tab.count, shutLeft + (openLeft - shutLeft) * spread,
                                shutUp + (openUp - shutUp) * spread, mix(idle, pill, tab.open));
                    }
                    else if (tab.dot) spot(canvas, start + icon - 2f * unit, middle - icon / 2f + 3f * unit, idle);
                }
                if (saved >= 0) canvas.restoreToCount(saved);
            }
            if (veil >= 0) canvas.restoreToCount(veil);
        }

        /**
         * Classic Material 3 NavigationBar: full-width solid surfaceContainer bar, 64x32dp
         * secondaryContainer active indicator pill behind the icon, icon on top + label below.
         */
        private void drawClassic(Canvas canvas) {
            ProfileM3.Roles r = ProfileM3.rolesFor(Themes.isDark() ? 0xFF000000 : 0xFFFFFFFF);
            int barBg = r.container;
            int activePill = r.high;
            int activeIcon = r.onSecondary;
            int activeLabel = r.ink;
            int inactiveCol = r.variant;

            // Solid full-width bar extending to the bottom edge
            fill.setColor(barBg);
            canvas.drawRect(0f, body.top, wide, body.bottom, fill);

            float pillH = Math.min(32f * unit, Math.max(26f * unit, body.height() * 0.50f));
            float icon = 24f * unit;
            float labelSize = sp(12f);
            float gap = 4f * unit;

            for (Tab tab : tabs) {
                int saved = tab.shown < 0.99f ? canvas.saveLayerAlpha(tab.left, body.top, tab.right, body.bottom,
                        Math.round(tab.shown * 255f)) : -1;
                float centre = (tab.left + tab.right) / 2f;
                float colW = tab.right - tab.left;
                float pillW = Math.min(64f * unit, colW - 8f * unit);

                boolean named = tab.kind != CREATE && tab.name != null && !tab.name.isEmpty();
                float blockH = pillH + gap + labelSize;
                float topY = body.centerY() - blockH / 2f;
                float pillCY = topY + pillH / 2f;

                if (tab.kind == CREATE) {
                    // Clean tonal MD3 '+' button aligned with the other tabs (no loud orange blob)
                    float cw = Math.min(52f * unit, colW - 10f * unit);
                    box.set(centre - cw / 2f, body.centerY() - pillH / 2f, centre + cw / 2f, body.centerY() + pillH / 2f);
                    fill.setColor(tab.pressed ? r.secondary : activePill);
                    canvas.drawRoundRect(box, pillH / 2f, pillH / 2f, fill);
                    float arm = 7.5f * unit;
                    line.setColor(activeIcon);
                    line.setStrokeWidth(2.4f * unit);
                    line.setStrokeCap(Paint.Cap.ROUND);
                    canvas.drawLine(centre - arm, body.centerY(), centre + arm, body.centerY(), line);
                    canvas.drawLine(centre, body.centerY() - arm, centre, body.centerY() + arm, line);
                    line.setStrokeCap(Paint.Cap.BUTT);
                } else {
                    if (tab.open > 0.01f) {
                        float halfW = (pillW * (0.45f + 0.55f * tab.open)) / 2f;
                        box.set(centre - halfW, pillCY - pillH / 2f, centre + halfW, pillCY + pillH / 2f);
                        fill.setColor(activePill);
                        fill.setAlpha(Math.round(255f * tab.open));
                        canvas.drawRoundRect(box, pillH / 2f, pillH / 2f, fill);
                        fill.setAlpha(255);
                    }
                    if (tab.pressed) {
                        box.set(centre - pillW / 2f, pillCY - pillH / 2f, centre + pillW / 2f, pillCY + pillH / 2f);
                        fill.setColor(mix(inactiveCol, activeIcon, tab.open));
                        fill.setAlpha(26);
                        canvas.drawRoundRect(box, pillH / 2f, pillH / 2f, fill);
                        fill.setAlpha(255);
                    }
                    int iconCol = mix(inactiveCol, activeIcon, tab.open);
                    emblem(canvas, tab, centre - icon / 2f, pillCY - icon / 2f, icon, iconCol);

                    if (named) {
                        words.setTextSize(labelSize);
                        words.setFakeBoldText(tab.open > 0.5f);
                        words.setColor(mix(inactiveCol, activeLabel, tab.open));
                        words.setAlpha(255);
                        String name = tab.name;
                        float room = colW - 6f * unit;
                        if (words.measureText(name) > room) {
                            int keep = words.breakText(name, true, room - words.measureText("…"), null);
                            name = name.substring(0, Math.max(0, keep)) + "…";
                        }
                        Paint.FontMetrics metrics = words.getFontMetrics();
                        canvas.drawText(name, centre - words.measureText(name) / 2f,
                                topY + pillH + gap - metrics.ascent, words);
                        words.setFakeBoldText(false);
                        words.setTextSize(sp(14f));
                    }

                    if (tab.count != null) {
                        number(canvas, tab.count, centre + icon / 2f - 5f * unit,
                                pillCY - icon / 2f - 4f * unit, mix(barBg, activePill, tab.open));
                    } else if (tab.dot) {
                        spot(canvas, centre + icon / 2f - 2f * unit, pillCY - icon / 2f + 2f * unit, barBg);
                    }
                }
                if (saved >= 0) canvas.restoreToCount(saved);
            }
        }

        /** Live glass behind the whole iOS bar, with a refracting lens over the selected tab. */
        private void drawIos(Canvas canvas) {
            View host = glassHost.get();
            if (host == null) return;
            Tab chosen = null;
            for (Tab tab : tabs) if (tab.view.isSelected() && tab.kind != CREATE) { chosen = tab; break; }
            if (chosen != null) {
                float goal = (chosen.left + chosen.right) / 2f;
                long now = SystemClock.uptimeMillis();
                float dt = dropAt == 0 ? 16f : Math.min(64f, now - dropAt);
                dropAt = now;
                if (Float.isNaN(dropX)) dropX = goal;
                else dropX += (goal - dropX) * (1f - (float) Math.exp(-dt / 90f));
                if (Math.abs(goal - dropX) > 0.5f) host.postInvalidateOnAnimation();
                else dropX = goal;
            }
            drawIosBar(canvas, host);
        }

        private void drawIosBar(Canvas canvas, View host) {
            float radius = body.height() / 2f;
            boolean aero = mode == AERO || FrutigerAero.isEnabled();
            boolean drawn = false;
            if (!aero) {
                if (liveGlass == null && LiveGlass.available() && !glassFailed) liveGlass = new LiveGlass();
                if (liveGlass != null) {
                    int save = canvas.save();
                    try {
                        canvas.translate(body.left, body.top);
                        drawn = liveGlass.draw(canvas, host, body.left, body.top, body.width(), body.height(),
                                radius, radius, (ground & 0xFFFFFF) | 0x2E000000, true);
                    } catch (Throwable error) {
                        glassFailed = true;
                        liveGlass = null;
                        Diary.detail("iOS nav glass: " + error);
                    } finally { canvas.restoreToCount(save); }
                }
            }
            if (!drawn) {
                if (aero) {
                    blob.rewind();
                    blob.addRoundRect(body, radius, radius, Path.Direction.CW);
                    FrutigerAero.drawGlassPanel(canvas, blob, body, ground, accent, FrutigerAero.isDark(ground), 1f);
                } else {
                    fill.setColor((ground & 0xFFFFFF) | 0xB0000000);
                    canvas.drawRoundRect(body, radius, radius, fill);
                }
            }
            if (!Float.isNaN(dropX)) {
                float half = (body.width() - 8f * unit) / tabs.length / 2f - 2f * unit;
                box.set(dropX - half, body.top + 4f * unit, dropX + half, body.bottom - 4f * unit);
                float dropR = box.height() / 2f;
                boolean lens = false;
                if (!aero) {
                    if (dropGlass == null && LiveGlass.available() && !glassFailed) dropGlass = new LiveGlass();
                    if (dropGlass != null) {
                        int save = canvas.save();
                        try {
                            canvas.translate(box.left, box.top);
                            lens = dropGlass.draw(canvas, host, box.left, box.top, box.width(), box.height(),
                                    dropR, dropR,
                                    (accent & 0xFFFFFF) | 0x22000000, true);
                        } catch (Throwable error) {
                            glassFailed = true;
                            dropGlass = null;
                            Diary.detail("iOS nav lens: " + error);
                        } finally { canvas.restoreToCount(save); }
                    }
                }
                if (!lens) {
                    if (aero) {
                        blob.rewind();
                        blob.addRoundRect(box, dropR, dropR, Path.Direction.CW);
                        int dropBase = FrutigerAero.blend(accent, 0xFF00243D, 0.52f);
                        FrutigerAero.drawGlassPanel(canvas, blob, box, dropBase, accent, true, 0.88f);
                    } else {
                        fill.setColor((accent & 0xFFFFFF) | 0x26000000);
                        canvas.drawRoundRect(box, dropR, dropR, fill);
                    }
                } else if (aero) {
                    blob.rewind();
                    blob.addRoundRect(box, dropR, dropR, Path.Direction.CW);
                    FrutigerAero.drawGlassOverlay(canvas, blob, box, accent, false, 0.9f);
                }
            }
            float icon = 23f * unit, label = sp(10.5f);
            int quiet = Md3.ink(ground), lit = NavBar.readable(accent, ground, quiet, 4.5f);
            for (Tab tab : tabs) {
                int saved = tab.shown < 0.99f ? canvas.saveLayerAlpha(tab.left, body.top, tab.right, body.bottom,
                        Math.round(tab.shown * 255f)) : -1;
                float centre = (tab.left + tab.right) / 2f;
                if (tab.kind == CREATE) {
                    if (FrutigerAero.isEnabled() && FrutigerAero.iconsEnabled()) {
                        float orbSize = 30f * unit;
                        AeroIcons.drawNavIcon(canvas, AeroIcons.NAV_CREATE, true,
                                centre - orbSize / 2f, body.centerY() - orbSize / 2f, orbSize);
                    } else {
                        float arm = 8f * unit;
                        line.setColor(quiet);
                        line.setStrokeWidth(2.6f * unit);
                        line.setStrokeCap(Paint.Cap.ROUND);
                        canvas.drawLine(centre - arm, body.centerY(), centre + arm, body.centerY(), line);
                        canvas.drawLine(centre, body.centerY() - arm, centre, body.centerY() + arm, line);
                        line.setStrokeCap(Paint.Cap.BUTT);
                    }
                } else {
                    boolean named = tab.name != null && !tab.name.isEmpty();
                    float iconTop = named ? body.centerY() - (icon + label + 2f * unit) / 2f
                            : body.centerY() - icon / 2f;
                    int colour = tab.view.isSelected() ? (aero ? 0xFFFFFFFF : lit) : quiet;
                    emblem(canvas, tab, centre - icon / 2f, iconTop, icon, colour);
                    if (named) {
                        words.setTextSize(label);
                        words.setColor(colour);
                        words.setAlpha(255);
                        String name = tab.name;
                        float room = tab.right - tab.left - 4f * unit;
                        if (words.measureText(name) > room) {
                            int keep = words.breakText(name, true, room - words.measureText("…"), null);
                            name = name.substring(0, Math.max(0, keep)) + "…";
                        }
                        Paint.FontMetrics metrics = words.getFontMetrics();
                        canvas.drawText(name, centre - words.measureText(name) / 2f,
                                iconTop + icon + 2f * unit - metrics.ascent, words);
                        words.setTextSize(sp(14f));
                    }
                    if (tab.count != null) number(canvas, tab.count, centre + icon / 2f - 6f * unit,
                            iconTop - 4f * unit, ground);
                    else if (tab.dot) spot(canvas, centre + icon / 2f - 2f * unit, iconTop + 3f * unit, ground);
                }
                if (saved >= 0) canvas.restoreToCount(saved);
            }
        }

        /** The icon of a tab: one of the mod's, or TikTok's own for a tab the mod has none for. */
        private void emblem(Canvas canvas, Tab tab, float left, float top, float size, int colour) {
            if (FrutigerAero.isEnabled() && FrutigerAero.iconsEnabled()
                    && (tab.kind != PROFILE || faceShader == null)) {
                int aeroKind = tab.kind == HOME ? AeroIcons.NAV_HOME
                        : tab.kind == FRIENDS ? AeroIcons.NAV_FRIENDS
                        : tab.kind == CREATE ? AeroIcons.NAV_CREATE
                        : tab.kind == INBOX ? AeroIcons.NAV_INBOX
                        : tab.kind == PROFILE ? AeroIcons.NAV_PROFILE : -1;
                if (aeroKind >= 0) {
                    AeroIcons.drawNavIcon(canvas, aeroKind, tab.view.isSelected() || tab.open > 0.5f, left, top, size);
                    return;
                }
            }
            Path path = outline(tab.kind, tab.open > 0.5f);
            int saved = canvas.save();
            if (tab.kind == PROFILE && faceShader != null) {
                // the person whose profile it is, in the shape their avatars are in
                float half = size * 0.56f;
                Path shape = AvatarShape.chosenUnit();
                canvas.translate(left + size / 2f, top + size / 2f);
                if (tab.open > 0.01f) {
                    canvas.save();
                    canvas.scale(half + 2f * unit * tab.open, half + 2f * unit * tab.open);
                    fill.setColor(colour);
                    canvas.drawPath(shape, fill);
                    canvas.restore();
                }
                canvas.scale(half, half);
                float side = Math.min(face.getWidth(), face.getHeight());
                faceFit.setTranslate(-face.getWidth() / 2f, -face.getHeight() / 2f);
                faceFit.postScale(2f / side, 2f / side);
                faceShader.setLocalMatrix(faceFit);
                facePaint.setShader(faceShader);
                canvas.drawPath(shape, facePaint);
            } else if (path != null) {
                canvas.translate(left, top);
                canvas.scale(size / 960f, size / 960f);
                canvas.translate(0f, 960f);
                fill.setColor(colour);
                canvas.drawPath(path, fill);
            } else if (tab.view.getChildCount() > 0) {
                View own = tab.view.getChildAt(0);
                if (own.getWidth() > 0 && own.getHeight() > 0) {
                    float scale = size * 1.25f / own.getHeight();
                    canvas.translate(left + size / 2f - own.getWidth() * scale / 2f,
                            top + size / 2f - own.getHeight() * scale / 2f);
                    canvas.scale(scale, scale);
                    try {
                        own.draw(canvas);
                    } catch (Throwable ignored) {
                        // a view that will not draw anywhere but its own place leaves a gap, not a crash
                    }
                }
            }
            canvas.restoreToCount(saved);
        }

        /** The button that makes a video: a filled button of the group, in the accent, with a plus on it. */
        private void create(Canvas canvas, RectF area, int primary, boolean pressed) {
            create(canvas, area, primary, pressed, 6.5f * unit);
        }

        private void create(Canvas canvas, RectF area, int primary, boolean pressed, float arm) {
            float centre = area.centerX(), middle = area.centerY();
            // the plus is as readable on the accent as white or near-black can make it
            int on = contrast(0xFFFFFFFF, primary) >= contrast(0xFF161823, primary) ? 0xFFFFFFFF : 0xFF161823;
            fill.setColor(primary);
            shape(canvas, area, fill);
            if (pressed) {
                fill.setColor(on);
                fill.setAlpha(26);
                shape(canvas, area, fill);
                fill.setAlpha(255);
            }
            line.setStrokeWidth(arm * 0.37f);
            line.setColor(on);
            line.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(centre - arm, middle, centre + arm, middle, line);
            canvas.drawLine(centre, middle - arm, centre, middle + arm, line);
            line.setStrokeCap(Paint.Cap.BUTT);
        }

        /** The number of unread things, on the corner of an icon. */
        /** The room a tab's number takes beside its name: nothing for a tab with no number. */
        private float badge(Tab tab) {
            return tab.count == null ? 0f : Math.max(16f * unit, small.measureText(tab.count) + 8f * unit) + 4f * unit;
        }

        private void number(Canvas canvas, String count, float left, float up, int around) {
            float high = 16f * unit, across = Math.max(high, small.measureText(count) + 8f * unit);
            box.set(left - 1.5f * unit, up - 1.5f * unit, left + across + 1.5f * unit, up + high + 1.5f * unit);
            fill.setColor(around);
            canvas.drawRoundRect(box, box.height() / 2f, box.height() / 2f, fill);
            box.set(left, up, left + across, up + high);
            fill.setColor(alert());
            canvas.drawRoundRect(box, high / 2f, high / 2f, fill);
            small.setColor(0xFFFFFFFF);
            Paint.FontMetrics metrics = small.getFontMetrics();
            canvas.drawText(count, box.centerX(), box.centerY() - (metrics.ascent + metrics.descent) / 2f, small);
        }

        /** Material 3's error red, the same on a dark page and on a light one: what a badge is filled with (white is 4.6:1 on it). */
        private int alert() {
            return 0xFFD93025;
        }

        private void spot(Canvas canvas, float x, float y, int around) {
            fill.setColor(around);
            canvas.drawCircle(x, y, 4.5f * unit, fill);
            fill.setColor(alert());
            canvas.drawCircle(x, y, 3f * unit, fill);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static float luminance(int colour) {
        float[] channel = {Color.red(colour) / 255f, Color.green(colour) / 255f, Color.blue(colour) / 255f};
        for (int i = 0; i < 3; i++) {
            channel[i] = channel[i] <= 0.03928f ? channel[i] / 12.92f : (float) Math.pow((channel[i] + 0.055f) / 1.055f, 2.4f);
        }
        return 0.2126f * channel[0] + 0.7152f * channel[1] + 0.0722f * channel[2];
    }

    /** How well one colour reads on another, from 1 to 21 (WCAG). */
    static float contrast(int one, int other) {
        float a = luminance(one), b = luminance(other);
        return (Math.max(a, b) + 0.05f) / (Math.min(a, b) + 0.05f);
    }

    /** A colour moved toward another, a tenth at a time, until it reads on what it lies on at least as well as is asked. */
    static int readable(int colour, int on, int toward, float least) {
        for (int step = 0; step < 10 && contrast(colour, on) < least; step++) colour = mix(colour, toward, 0.1f);
        return colour;
    }

    static float bright(int colour) {
        return (0.299f * Color.red(colour) + 0.587f * Color.green(colour) + 0.114f * Color.blue(colour)) / 255f;
    }

    static int mix(int from, int to, float how) {
        if (how <= 0f) return from;
        if (how >= 1f) return to;
        return Color.argb(255,
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * how),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * how),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * how));
    }
}
