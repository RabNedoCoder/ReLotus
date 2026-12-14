package cat.narezany.margyt;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.Checkable;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Material 3 styling for TikTok's own settings screens, sub-pages (such as Display / "Показать"
 * switches), the Profile side drawer, and video long-press / share bottom sheets.
 *
 * Also owns the shared pastel-badge palette and toggle ("Цветные круглые значки") used across
 * both LotusTok's own settings and TikTok's settings/drawer.
 */
public final class TikTokSettingsM3 {

    private TikTokSettingsM3() {}

    static final String KEY_SETTINGS_M3 = "md3_tiktok_settings";
    static final String KEY_COLORFUL_ICONS = "md3_colorful_icons";

    private static final int WATCH_TAG = 0x4D617310;
    private static final int ROW_TAG = 0x4D617311;
    private static final int ICON_TAG = 0x4D617312;
    private static final int SWITCH_TAG = 0x4D617313;
    private static final int SHEET_TAG = 0x4D617314;
    private static final int SURFACE_TAG = 0x4D617315;

    // Pastel circle fills + deep saturated dark icon inks
    private static final int[][] PASTEL_PAIRS = {
            {0xFFB8DCFF, 0xFF003258}, // Sky blue
            {0xFFF6DCA8, 0xFF452B00}, // Warm amber
            {0xFFFFD8B8, 0xFF4F2500}, // Soft peach
            {0xFFB6F0C0, 0xFF003919}, // Mint green
            {0xFFFFC2D4, 0xFF5C112B}, // Soft rose
            {0xFFC5D0FF, 0xFF13266B}, // Periwinkle
            {0xFFB4ECFA, 0xFF003642}, // Aqua cyan
            {0xFFE4C4FF, 0xFF3E1263}, // Soft lavender
    };

    private static SharedPreferences prefs() {
        Context ctx = Margy.context();
        return ctx == null ? null : ctx.getSharedPreferences(Margy.PREFS, Context.MODE_PRIVATE);
    }

    static boolean isEnabled() {
        SharedPreferences p = prefs();
        return p == null || p.getBoolean(KEY_SETTINGS_M3, true);
    }

    static void setEnabled(boolean on) {
        SharedPreferences p = prefs();
        if (p != null) p.edit().putBoolean(KEY_SETTINGS_M3, on).apply();
    }

    static boolean colorfulIcons() {
        SharedPreferences p = prefs();
        return p == null || p.getBoolean(KEY_COLORFUL_ICONS, true);
    }

    static void setColorfulIcons(boolean on) {
        SharedPreferences p = prefs();
        if (p != null) p.edit().putBoolean(KEY_COLORFUL_ICONS, on).apply();
    }

    /**
     * Returns [shapeFill, iconInk]: always a soft light pastel shape with a deep saturated
     * dark icon inside.
     */
    static int[] badgeColors(ProfileM3.Roles r, int index) {
        int slot = Math.abs(index);
        if (colorfulIcons()) {
            if (slot == 0) {
                return monetPastelPair(r, 0);
            }
            return PASTEL_PAIRS[(slot - 1) % PASTEL_PAIRS.length];
        }
        return monetPastelPair(r, slot % 3);
    }

    /** Pure Monet light-pastel shape + deep dark saturated icon for primary / secondary / tertiary. */
    static int[] monetPastelPair(ProfileM3.Roles r, int which) {
        if (r.dark) {
            if (which == 0) return new int[] {r.primary, r.onPrimary};
            if (which == 1) return new int[] {r.secondaryLight, r.onSecondaryLight};
            return new int[] {r.tertiaryLight, r.onTertiaryLight};
        }
        if (which == 0) return new int[] {r.primaryContainer, r.onPrimaryContainer};
        if (which == 1) return new int[] {r.secondary, r.onSecondary};
        return new int[] {r.tertiaryContainer, r.onTertiaryContainer};
    }

    // ------------------------------------------------------------- watching TikTok screens

    private static final int MODE_MAIN = 0;
    private static final int MODE_SETTINGS = 1;
    private static final int MODE_SHEETS_ONLY = 2;
    private static final int MODE_AUTO_SETTINGS = 3;

    static void watch(Activity activity) {
        if (activity == null || !isEnabled()) return;
        String name = activity.getClass().getName();
        if (name.startsWith("cat.narezany.margyt.")) return;
        String lower = name.toLowerCase(Locale.US);
        // Never touch camera, record, live player, or splash
        if (lower.contains("record") || lower.contains("camera") || lower.contains("liveplay")
                || lower.contains("splash") || lower.contains("enlargeavatar")) {
            return;
        }
        boolean isMain = lower.contains("mainactivity") || lower.endsWith(".main");
        boolean isNonSettingsAppScreen = lower.contains("chatroom") || lower.contains("conversation")
                || lower.contains("chatdetail") || lower.contains("imchat")
                || lower.contains("inbox") || lower.contains("notice")
                || lower.contains("notificationdetail") || lower.contains("notificationactivity")
                || lower.contains("musnewnotification") || lower.contains("bulletin")
                || lower.contains("newactivity") || lower.contains("activitylist")
                || lower.contains("notification") || lower.contains("follower")
                || lower.contains("following") || lower.contains("fans")
                || lower.contains("detailactivity") || lower.contains("feedactivity")
                || lower.contains("userprofile") || lower.contains("searchactivity")
                || lower.contains("story") || lower.contains("publish") || lower.contains("gallery")
                || lower.contains("album") || lower.contains("login") || lower.contains("signup")
                || lower.contains("qrcode") || lower.contains("scan")
                || lower.contains("sparkactivity") || lower.contains("crossplatform");
        boolean isExplicitSettings = !isMain && (lower.contains("setting")
                || lower.contains("privacy")
                || lower.contains("tpsc")
                || lower.contains("display")
                || lower.contains("dark")
                || lower.contains("theme")
                || lower.contains("security")
                || lower.contains("accessibility")
                || lower.contains("playback")
                || lower.contains("language")
                || lower.contains("translate")
                || lower.contains("caption")
                || lower.contains("wellbeing")
                || lower.contains("compliance")
                || lower.contains("preference")
                || lower.contains("family")
                || lower.contains("commentsafety")
                || lower.contains("commentfilter")
                || lower.contains("pushsetting")
                || lower.contains("notificationsetting")
                || lower.contains("accountmanage")
                || lower.contains("offline"));

        int mode;
        if (isMain) {
            mode = MODE_MAIN;
        } else if (isExplicitSettings) {
            mode = MODE_SETTINGS;
        } else if (isNonSettingsAppScreen) {
            mode = MODE_SHEETS_ONLY;
        } else {
            // Generic host/container activities (e.g. PowerActivity, HostActivity, FragmentActivity)
            // get styled as settings ONLY if their actual view tree looks like a settings screen.
            mode = MODE_AUTO_SETTINGS;
        }

        View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
        if (decor == null || decor.getTag(WATCH_TAG) != null) return;
        decor.setTag(WATCH_TAG, Boolean.TRUE);
        Watcher watcher = new Watcher(activity, mode);
        decor.getViewTreeObserver().addOnGlobalLayoutListener(watcher);
        decor.getViewTreeObserver().addOnWindowFocusChangeListener(hasFocus -> {
            if (!hasFocus && isEnabled()) {
                watcher.styleSheetsSoon();
            }
        });
    }

    private static final class Watcher implements ViewTreeObserver.OnGlobalLayoutListener {
        private final WeakReference<Activity> host;
        private final int mode;
        private long lastRun;

        Watcher(Activity activity, int mode) {
            this.host = new WeakReference<>(activity);
            this.mode = mode;
        }

        @Override
        public void onGlobalLayout() {
            if (!isEnabled()) return;
            long now = SystemClock.uptimeMillis();
            if (now - lastRun < 140L) return;
            lastRun = now;
            Activity activity = host.get();
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
            try {
                View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
                if (decor == null) return;
                ProfileM3.Roles r = ProfileM3.rolesFor(Themes.isDark() ? 0xFF000000 : 0xFFFFFFFF);
                View content = decor.findViewById(android.R.id.content);
                if (!(content instanceof ViewGroup)) return;

                if (mode == MODE_SETTINGS) {
                    applySettingsWindow(activity, r);
                    styleSettingsTree((ViewGroup) content, r, 0);
                    styleOpenSheets(decor, r);
                } else if (mode == MODE_AUTO_SETTINGS) {
                    float unit = content.getResources().getDisplayMetrics().density;
                    if (looksLikeSettingsScreen((ViewGroup) content, unit)) {
                        applySettingsWindow(activity, r);
                        styleSettingsTree((ViewGroup) content, r, 0);
                    }
                    styleOpenSheets(decor, r);
                } else if (mode == MODE_MAIN) {
                    // MainActivity: style Profile side drawer, Clear Display pills, and open sheets/dropdowns
                    findAndStyleDrawers((ViewGroup) content, r, 0);
                    styleClearDisplayPills((ViewGroup) content, r);
                    styleOpenSheets(decor, r);
                } else {
                    styleOpenSheets(decor, r);
                }
            } catch (Throwable ignored) {
            }
        }

        void styleSheetsSoon() {
            Activity activity = host.get();
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
            View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (decor == null) return;
            Runnable run = () -> {
                try {
                    if (!shouldStyleSheets()) return;
                    ProfileM3.Roles r = ProfileM3.rolesFor(Themes.isDark() ? 0xFF000000 : 0xFFFFFFFF);
                    styleOpenSheets(decor, r);
                } catch (Throwable ignored) {
                }
            };
            run.run();
            decor.postDelayed(run, 100L);
            decor.postDelayed(run, 280L);
        }
    }

    private static void applySettingsWindow(Activity activity, ProfileM3.Roles r) {
        try {
            if (activity.getWindow() != null) {
                activity.getWindow().setStatusBarColor(r.ground);
                activity.getWindow().setNavigationBarColor(r.ground);
                View decor = activity.getWindow().getDecorView();
                if (decor != null) {
                    int vis = decor.getSystemUiVisibility();
                    if (Build.VERSION.SDK_INT >= 23) {
                        if (!r.dark) vis |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        else vis &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    }
                    if (Build.VERSION.SDK_INT >= 26) {
                        if (!r.dark) vis |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                        else vis &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                    decor.setSystemUiVisibility(vis);
                    Drawable dbg = decor.getBackground();
                    if (!(dbg instanceof ColorDrawable) || ((ColorDrawable) dbg).getColor() != r.ground) {
                        activity.getWindow().setBackgroundDrawable(new ColorDrawable(r.ground));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Detects whether a generic host Activity is currently displaying a TikTok settings/preferences
     * screen (switches or TuxTextCell-like rows, no large avatar/media feed list).
     */
    private static boolean isRecyclerView(View v) {
        if (v == null) return false;
        for (Class<?> c = v.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            String n = c.getName();
            if (n.endsWith(".RecyclerView") || n.contains("PowerList")) return true;
        }
        return false;
    }

    private static boolean looksLikeSettingsScreen(ViewGroup root, float unit) {
        int[] stats = new int[5]; // [0]=switches, [1]=settingsRows, [2]=largeAvatarOrMedia, [3]=editOrSurface, [4]=feedSignals
        scanSettingsScreenSignals(root, unit, 0, stats);
        if (stats[3] >= 1 || stats[4] >= 1) return false;
        if (stats[0] >= 1) return stats[2] < 4;
        if (stats[2] >= 2) return false;
        return stats[1] >= 1 && (stats[1] >= 2 || stats[2] == 0);
    }

    private static boolean isFeedSignalText(String lower) {
        return lower.equals("подписаться")
                || lower.equals("вы подписаны")
                || lower.equals("добавить в ответ")
                || lower.equals("рекомендуемые аккаунты")
                || lower.equals("новые подписчики")
                || lower.equals("ваши вероятные знакомые")
                || lower.contains("понравился ваш")
                || lower.contains("понравилось ваше")
                || lower.equals("follow")
                || lower.equals("following")
                || lower.equals("follow back")
                || lower.equals("suggested accounts")
                || lower.equals("new followers")
                || lower.contains("liked your");
    }

    private static void scanSettingsScreenSignals(View v, float unit, int depth, int[] stats) {
        if (v == null || depth > 18 || v.getVisibility() != View.VISIBLE) return;
        if (stats[2] >= 4 || stats[3] >= 1 || stats[4] >= 1) return;
        if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView) {
            stats[3]++;
            return;
        }
        if (isSwitchControl(v, unit)) {
            stats[0]++;
            return;
        }
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String lower = cs.toString().trim().toLowerCase(Locale.ROOT);
                if (!lower.isEmpty() && lower.length() <= 48 && isFeedSignalText(lower)) {
                    stats[4]++;
                    return;
                }
            }
        }
        if (v instanceof ImageView) {
            int w = v.getWidth(), h = v.getHeight();
            String cn = v.getClass().getName().toLowerCase(Locale.ROOT);
            boolean isAvatarView = cn.contains("avatar") || cn.contains("drawee")
                    || cn.contains("smartimage") || cn.contains("fresco") || cn.contains("photo");
            int minAvatarPx = Math.round((isAvatarView ? 36f : 44f) * unit);
            if (w >= minAvatarPx && h >= minAvatarPx) {
                stats[2]++;
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            boolean isRecycler = isRecyclerView(vg);
            boolean isLinear = vg instanceof LinearLayout
                    && ((LinearLayout) vg).getOrientation() == LinearLayout.VERTICAL;
            if (isRecycler || isLinear) {
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View c = vg.getChildAt(i);
                    if (c.getVisibility() == View.VISIBLE && isMenuRowItem(c, unit, false)) {
                        stats[1]++;
                    }
                }
            }
            for (int i = 0; i < vg.getChildCount(); i++) {
                scanSettingsScreenSignals(vg.getChildAt(i), unit, depth + 1, stats);
            }
        }
    }

    /** Recolors translucent neutral-gray Clear Display bottom pills (✕ and ⏸ | 1×) in Monet tones. */
    private static void styleClearDisplayPills(ViewGroup root, ProfileM3.Roles r) {
        if (root == null) return;
        float unit = root.getResources().getDisplayMetrics().density;
        int screenH = root.getResources().getDisplayMetrics().heightPixels;
        int minY = Math.round(screenH * 0.76f);
        View speedPill = findClearDisplaySpeedPill(root, unit, minY, 0);
        if (speedPill == null) return;
        int[] sLoc = new int[2];
        speedPill.getLocationOnScreen(sLoc);
        int bandY = sLoc[1];
        int pillColor = (r.surfaceHighest & 0x00FFFFFF) | 0xEB000000;
        recolorPillView(speedPill, pillColor, unit);
        recolorNearbyClearExitPills(root, unit, bandY, pillColor, 0);
    }

    private static View findClearDisplaySpeedPill(View v, float unit, int minY, int depth) {
        if (v == null || depth > 16 || v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString().trim().toLowerCase(Locale.ROOT);
                if (s.equals("1×") || s.equals("1x") || s.equals("1.0×") || s.equals("1.0x")
                        || s.equals("1.5×") || s.equals("1.5x") || s.equals("2×") || s.equals("2x")
                        || s.equals("2.0×") || s.equals("2.0x") || s.equals("0.5×") || s.equals("0.5x")) {
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    if (loc[1] >= minY) {
                        View cur = v;
                        Object p = v.getParent();
                        for (int hops = 0; hops < 3 && p instanceof ViewGroup; hops++) {
                            ViewGroup pg = (ViewGroup) p;
                            int pw = pg.getWidth(), ph = pg.getHeight();
                            if (ph >= Math.round(28f * unit) && ph <= Math.round(58f * unit)
                                    && pw >= Math.round(48f * unit) && pw <= Math.round(200f * unit)) {
                                cur = pg;
                            }
                            p = pg.getParent();
                        }
                        return cur;
                    }
                }
            }
            return null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View hit = findClearDisplaySpeedPill(g.getChildAt(i), unit, minY, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static void recolorNearbyClearExitPills(View v, float unit, int bandY, int pillColor, int depth) {
        if (v == null || depth > 16 || v.getVisibility() != View.VISIBLE) return;
        int w = v.getWidth(), h = v.getHeight();
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        if (Math.abs(loc[1] - bandY) <= Math.round(36f * unit)
                && h >= Math.round(28f * unit) && h <= Math.round(58f * unit)
                && w >= Math.round(28f * unit) && w <= Math.round(64f * unit)
                && Math.abs(w - h) <= Math.round(12f * unit)
                && v.getBackground() != null) {
            recolorPillView(v, pillColor, unit);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                recolorNearbyClearExitPills(g.getChildAt(i), unit, bandY, pillColor, depth + 1);
            }
        }
    }

    private static void recolorPillView(View v, int pillColor, float unit) {
        if (v == null) return;
        int sig = pillColor ^ 0x51C3;
        Drawable bg = v.getBackground();
        if (bg instanceof SheetCardDrawable && ((SheetCardDrawable) bg).sig == sig) return;
        float radius = Math.max(v.getHeight() / 2f, 18f * unit);
        v.setBackgroundTintList(null);
        v.setBackground(new SheetCardDrawable(pillColor, radius, sig));
    }

    // ------------------------------------------------------------- Profile side drawer

    /** Finds TikTok's Profile side drawer ("Настройки и конфиденциальность", "Баланс", etc.) inside MainActivity. */
    private static void findAndStyleDrawers(ViewGroup root, ProfileM3.Roles r, int depth) {
        if (root == null || depth > 10 || root.getVisibility() != View.VISIBLE) return;
        if (root.getTag(SettingsRow.TAG) != null) return;
        String cls = root.getClass().getName().toLowerCase(Locale.US);
        boolean looksLikeDrawer = cls.contains("drawer") || cls.contains("profilemenu") || cls.contains("sidebar");
        if (!looksLikeDrawer && isDrawerPanel(root)) {
            looksLikeDrawer = true;
        }
        if (looksLikeDrawer) {
            float unit = root.getResources().getDisplayMetrics().density;
            root.setBackgroundColor(r.ground);
            clearDrawerTopStrip(root, r, unit);
            styleListHierarchy(root, r, 0, true);
            return;
        }
        int count = root.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = root.getChildAt(i);
            if (child instanceof ViewGroup && child.getVisibility() == View.VISIBLE) {
                findAndStyleDrawers((ViewGroup) child, r, depth + 1);
            }
        }
    }

    /** Removes the lighter status-bar / header strip at the very top of the Profile side drawer. */
    private static void clearDrawerTopStrip(ViewGroup drawer, ProfileM3.Roles r, float unit) {
        int statusH = getStatusBarHeight(drawer.getContext(), unit);
        int maxStripH = statusH + Math.round(32f * unit);
        int screenW = drawer.getResources().getDisplayMetrics().widthPixels;
        int screenH = drawer.getResources().getDisplayMetrics().heightPixels;

        // 1) Walk ancestors: clear DrawerLayout's native mStatusBarBackground (drawn in onDraw, not a child View!)
        //    and find the outermost drawer panel container.
        ViewGroup outermost = drawer;
        Object up = drawer.getParent();
        for (int i = 0; i < 6 && up instanceof ViewGroup; i++) {
            ViewGroup vg = (ViewGroup) up;
            clearDrawerLayoutStatusBar(vg);
            int w = vg.getWidth(), h = vg.getHeight();
            if (w >= screenW * 0.62f && w <= screenW * 0.96f && h >= screenH * 0.65f) {
                outermost = vg;
                vg.setBackgroundColor(r.ground);
            }
            up = vg.getParent();
        }
        clearDrawerLayoutStatusBar(outermost);

        // 2) Walk all descendants of the outermost drawer panel and clear any top status-bar spacer/scrim
        clearTopStripWalk(outermost, r, statusH, maxStripH, 0);

        // 3) Clear any sibling top-strip view aligned with the drawer
        int[] dLoc = new int[2];
        outermost.getLocationOnScreen(dLoc);
        if (outermost.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) outermost.getParent();
            for (int i = 0; i < parent.getChildCount(); i++) {
                View sibling = parent.getChildAt(i);
                if (sibling == outermost || sibling.getVisibility() != View.VISIBLE) continue;
                int h = sibling.getHeight();
                int w = sibling.getWidth();
                int[] loc = new int[2];
                sibling.getLocationOnScreen(loc);
                if (h > 0 && h <= maxStripH && loc[1] <= statusH && w >= Math.round(100f * unit)
                        && loc[0] >= dLoc[0] - Math.round(24f * unit)
                        && firstLabelText(sibling, 0).isEmpty()) {
                    sibling.setBackgroundColor(Color.TRANSPARENT);
                    sibling.setBackgroundTintList(null);
                    if (sibling instanceof ImageView) ((ImageView) sibling).setImageDrawable(null);
                }
            }
        }
    }

    private static void clearDrawerLayoutStatusBar(ViewGroup vg) {
        try {
            vg.getClass().getMethod("setStatusBarBackgroundColor", int.class).invoke(vg, Color.TRANSPARENT);
        } catch (Throwable ignored) {
        }
        try {
            vg.getClass().getMethod("setStatusBarBackground", Drawable.class).invoke(vg, (Object) null);
        } catch (Throwable ignored) {
        }
    }

    private static void clearTopStripWalk(ViewGroup group, ProfileM3.Roles r, int statusH, int maxStripH, int depth) {
        if (group == null || depth > 8) return;
        int minW = Math.round(100f * group.getResources().getDisplayMetrics().density);
        for (int i = 0; i < group.getChildCount(); i++) {
            View c = group.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            int h = c.getHeight();
            int w = c.getWidth();
            int[] loc = new int[2];
            c.getLocationOnScreen(loc);
            // Any wide empty status-bar spacer / scrim bar at the top of the drawer -> match drawer ground
            if (h > 0 && h <= maxStripH && w >= minW && loc[1] <= 20) {
                if (firstLabelText(c, 0).isEmpty()) {
                    c.setBackgroundTintList(null);
                    c.setBackgroundColor(r.ground);
                    if (Build.VERSION.SDK_INT >= 23 && c.getForeground() != null) {
                        c.setForeground(null);
                    }
                    if (c instanceof ImageView) {
                        ((ImageView) c).setImageDrawable(null);
                    }
                    if (!(c instanceof ViewGroup)) continue;
                }
            }
            if (c instanceof ViewGroup) {
                clearTopStripWalk((ViewGroup) c, r, statusH, maxStripH, depth + 1);
            }
        }
    }

    private static boolean hasAnyImageView(View v, int depth) {
        if (v == null || depth > 3) return false;
        if (v instanceof ImageView) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasAnyImageView(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static int getStatusBarHeight(Context ctx, float unit) {
        try {
            int resId = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resId > 0) return ctx.getResources().getDimensionPixelSize(resId);
        } catch (Throwable ignored) {
        }
        return Math.round(32f * unit);
    }

    private static boolean isDrawerPanel(ViewGroup group) {
        int w = group.getWidth();
        int h = group.getHeight();
        if (w <= 0 || h <= 0) return false;
        int screenW = group.getResources().getDisplayMetrics().widthPixels;
        int screenH = group.getResources().getDisplayMetrics().heightPixels;
        if (w < screenW * 0.62f || w > screenW * 0.96f || h < screenH * 0.65f) return false;
        return containsSettingsAnchorText(group, 0);
    }

    private static boolean containsSettingsAnchorText(View view, int depth) {
        if (view == null || depth > 6 || view.getVisibility() != View.VISIBLE) return false;
        if (view instanceof TextView) {
            CharSequence cs = ((TextView) view).getText();
            if (cs != null) {
                String s = cs.toString().toLowerCase(Locale.ROOT);
                if (s.contains("настройки и конфиденциальность")
                        || s.contains("settings and privacy")
                        || s.contains("tiktok studio")
                        || s.contains("центр активности")
                        || s.contains("activity center")) {
                    return true;
                }
            }
            return false;
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsSettingsAnchorText(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------- Video long-press / share / filter sheets

    /** Called directly from the bytecode-hooked Dialog.show() (DownloadChoice.show) — zero hidden APIs. */
    /** Called directly from the bytecode-hooked TuxSheet.onActivityCreated(Bundle). */
    private static boolean shouldStyleSheets() {
        return isEnabled() || Themes.isEnabled();
    }

    public static void onTuxSheet(Object sheet) {
        if (sheet == null || !shouldStyleSheets()) return;
        try {
            Object dlg = sheet.getClass().getMethod("getDialog").invoke(sheet);
            if (dlg instanceof android.app.Dialog) {
                onDialogShow((android.app.Dialog) dlg);
            }
        } catch (Throwable ignored) {
        }
    }

    static void onDialogShow(final android.app.Dialog dialog) {
        if (dialog == null || !shouldStyleSheets()) return;
        try {
            if (dialog.getWindow() == null) return;
            final View decor = dialog.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            final ViewGroup winRoot = (ViewGroup) decor;
            final WeakReference<android.app.Dialog> dRef = new WeakReference<>(dialog);
            final WeakReference<ViewGroup> vRef = new WeakReference<>(winRoot);
            Runnable apply = () -> {
                android.app.Dialog d = dRef.get();
                ViewGroup vg = vRef.get();
                if (d == null || !d.isShowing() || vg == null || !vg.isAttachedToWindow()) return;
                if (!shouldStyleSheets()) return;
                try {
                    if (isVideoActionSheet(vg)) {
                        ProfileM3.Roles r = ProfileM3.rolesFor(Themes.isDark() ? 0xFF000000 : 0xFFFFFFFF);
                        styleVideoActionSheet(vg, r);
                    }
                } catch (Throwable ignored) {
                }
            };
            winRoot.post(apply);
            winRoot.postDelayed(apply, 100L);
            winRoot.postDelayed(apply, 280L);
            if (winRoot.getTag(WATCH_TAG) == null) {
                winRoot.setTag(WATCH_TAG, Boolean.TRUE);
                winRoot.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                    private long lastRun;
                    @Override
                    public void onGlobalLayout() {
                        if (!shouldStyleSheets()) return;
                        long now = SystemClock.uptimeMillis();
                        if (now - lastRun < 90L) return;
                        lastRun = now;
                        apply.run();
                    }
                });
                winRoot.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                    private long lastDraw;
                    @Override
                    public boolean onPreDraw() {
                        if (!shouldStyleSheets()) return true;
                        long now = SystemClock.uptimeMillis();
                        if (now - lastDraw < 180L) return true;
                        lastDraw = now;
                        apply.run();
                        return true;
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    private static List<View> openWindows() {
        List<View> out = new ArrayList<>();
        try {
            Class<?> global = Class.forName("android.view.WindowManagerGlobal");
            Object manager = global.getMethod("getInstance").invoke(null);
            Field views = global.getDeclaredField("mViews");
            views.setAccessible(true);
            Object held = views.get(manager);
            if (held instanceof List) {
                for (Object o : (List<?>) held) {
                    if (o instanceof View) out.add((View) o);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static boolean isOverlayWindow(View w) {
        if (w == null) return false;
        ViewGroup.LayoutParams lp = w.getLayoutParams();
        if (!(lp instanceof WindowManager.LayoutParams)) return false;
        int type = ((WindowManager.LayoutParams) lp).type;
        // Strictly ignore Activity windows (TYPE_BASE_APPLICATION = 1) and system toasts
        if (type <= WindowManager.LayoutParams.TYPE_BASE_APPLICATION) return false;
        if (type == WindowManager.LayoutParams.TYPE_TOAST) return false;
        return true;
    }

    private static void styleOpenSheets(View mainDecor, ProfileM3.Roles r) {
        List<View> wins = openWindows();
        if (wins.size() <= 1) return;
        for (int i = wins.size() - 1; i >= 0; i--) {
            View w = wins.get(i);
            if (w == null || w == mainDecor || w.getVisibility() != View.VISIBLE) continue;
            if (!(w instanceof ViewGroup)) continue;
            if (!isOverlayWindow(w)) continue;
            if (!isVideoActionSheet(w)) continue;
            styleVideoActionSheet((ViewGroup) w, r);
            if (w.getTag(WATCH_TAG) == null) {
                w.setTag(WATCH_TAG, Boolean.TRUE);
                final WeakReference<ViewGroup> ref = new WeakReference<>((ViewGroup) w);
                w.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                    private long lastSheetRun;
                    @Override
                    public void onGlobalLayout() {
                        if (!shouldStyleSheets()) return;
                        long now = SystemClock.uptimeMillis();
                        if (now - lastSheetRun < 120L) return;
                        lastSheetRun = now;
                        ViewGroup vg = ref.get();
                        if (vg == null || !vg.isAttachedToWindow()) return;
                        try {
                            ProfileM3.Roles roles = ProfileM3.rolesFor(Themes.isDark() ? 0xFF000000 : 0xFFFFFFFF);
                            styleVideoActionSheet(vg, roles);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        }
    }

    private static boolean isVideoActionSheet(View root) {
        int[] hits = new int[1];
        scanSheetKeywords(root, 0, hits);
        return hits[0] >= 2;
    }

    private static void scanSheetKeywords(View v, int depth, int[] hits) {
        if (v == null || depth > 26 || hits[0] >= 2 || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString().toLowerCase(Locale.ROOT);
                if (s.contains("поделиться") || s.contains("share")
                        || s.contains("репост") || s.contains("repost")
                        || s.contains("отправить") || s.contains("send")
                        || s.contains("другие друзья") || s.contains("more friends")
                        || s.contains("неинтересно") || s.contains("не интересно") || s.contains("not interested")
                        || s.contains("жалоба") || s.contains("report")
                        || s.contains("скорость") || s.contains("playback speed")
                        || s.contains("очистить экран") || s.contains("clear display")
                        || s.contains("автоматическая прокрутка") || s.contains("auto scroll")
                        || s.contains("почему это показано") || s.contains("скачать")
                        || s.contains("лайки и сохранения") || s.contains("упоминания")
                        || s.contains("субтитры и перевод") || s.contains("картинка в картинке")
                        || s.contains("продвижение")
                        || s.contains("кто может видеть") || s.contains("только я")
                        || s.contains("все действия") || s.contains("только вы")
                        || s.contains("who can view") || s.contains("only me")
                        || s.contains("all activity")) {
                    hits[0]++;
                }
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                scanSheetKeywords(g.getChildAt(i), depth + 1, hits);
            }
        }
    }

    private static void styleVideoActionSheet(ViewGroup winRoot, ProfileM3.Roles r) {
        float unit = winRoot.getResources().getDisplayMetrics().density;
        int screenH = winRoot.getResources().getDisplayMetrics().heightPixels;
        int screenW = winRoot.getResources().getDisplayMetrics().widthPixels;

        // Find the bottom-sheet body container and apply clean Monet ground + 28dp top corners
        ViewGroup sheetBody = findSheetBody(winRoot, screenW, screenH, 0);
        boolean isTopDropdown = false;
        if (sheetBody == null) {
            sheetBody = findTopDropdownBody(winRoot, screenW, screenH, 0);
            isTopDropdown = sheetBody != null;
        }
        if (sheetBody == null) sheetBody = winRoot;

        int sheetTop = 0;
        int[] bodyLoc = new int[2];
        sheetBody.getLocationOnScreen(bodyLoc);
        sheetTop = bodyLoc[1];

        int sig = r.ground ^ (r.container * 31) ^ (r.high * 131) ^ (isTopDropdown ? 99 : 0);
        if (!Integer.valueOf(sig).equals(sheetBody.getTag(SHEET_TAG))) {
            sheetBody.setTag(SHEET_TAG, sig);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(isTopDropdown ? r.container : r.ground);
            float cr = (isTopDropdown ? 20f : 28f) * unit;
            bg.setCornerRadii(isTopDropdown
                    ? new float[] {0f, 0f, 0f, 0f, cr, cr, cr, cr}
                    : new float[] {cr, cr, cr, cr, 0f, 0f, 0f, 0f});
            sheetBody.setBackground(bg);
        }

        // Find Y coordinate of "Поделиться" / "Share" row so we know which row is the top action icons row
        int shareRowY = findTextY(sheetBody, "поделиться", "share", 0);
        if (shareRowY <= 0) shareRowY = sheetTop + Math.round(130f * unit);

        styleSheetTree(sheetBody, r, unit, sheetTop, shareRowY, 0);
        if (!isTopDropdown) {
            replaceGraySheetRows(sheetBody, r, unit, shareRowY);
        }
        styleSwitchesInside(sheetBody, r, unit, 0);
    }

    private static final int OVERLAY_TAG = 0x7e0c0529;

    /**
     * Finds every standard icon+label action row below "Поделиться" in the bottom sheet
     * (e.g. Неинтересно, Жалоба, Очистить экран, Субтитры и перевод, Картинка в картинке)
     * and paints our own opaque Material 3 Expressive row via View.setForeground(Drawable).
     * Never mutates ViewGroup children or LayoutParams -> zero RecyclerView/ConstraintLayout crashes,
     * while 100% covering TikTok's #2C2C2C background and keeping native click handling intact.
     */
    private static void replaceGraySheetRows(ViewGroup sheetBody, ProfileM3.Roles r, float unit, int shareRowY) {
        if (sheetBody == null || Build.VERSION.SDK_INT < 23) return;
        try {
            int screenW = sheetBody.getResources().getDisplayMetrics().widthPixels;
            List<ViewGroup> rows = new ArrayList<>();
            collectActionRows(sheetBody, unit, screenW, shareRowY, 0, rows);
            if (rows.isEmpty()) return;

            java.util.Collections.sort(rows, (a, b) -> {
                int[] la = new int[2], lb = new int[2];
                a.getLocationOnScreen(la);
                b.getLocationOnScreen(lb);
                return Integer.compare(la[1], lb[1]);
            });

            int count = rows.size();
            int[] tops = new int[count];
            int[] bottoms = new int[count];
            for (int i = 0; i < count; i++) {
                int[] loc = new int[2];
                rows.get(i).getLocationOnScreen(loc);
                tops[i] = loc[1];
                bottoms[i] = loc[1] + rows.get(i).getHeight();
            }
            int groupGap = Math.round(10f * unit);
            float scaledDensity = sheetBody.getResources().getDisplayMetrics().scaledDensity;

            for (int i = 0; i < count; i++) {
                ViewGroup row = rows.get(i);
                boolean hasPrev = i > 0 && (tops[i] - bottoms[i - 1]) <= groupGap;
                boolean hasNext = i + 1 < count && (tops[i + 1] - bottoms[i]) <= groupGap;
                float big = 20f * unit;
                float small = 0f;
                float topR = hasPrev ? small : big;
                float botR = hasNext ? small : big;
                float[] radii = new float[] {topR, topR, topR, topR, botR, botR, botR, botR};

                // If this row contains a Switch or playback speed chips, only style its background (don't cover interactive controls)
                if (containsInteractiveControl(row, unit, 0)) {
                    if (row.getForeground() instanceof M3SheetRowDrawable) {
                        row.setForeground(null);
                    }
                    int sig = r.container ^ (hasPrev ? 1 : 0) ^ (hasNext ? 2 : 0) ^ 0x55;
                    if (!(row.getBackground() instanceof SheetCardDrawable) || ((SheetCardDrawable) row.getBackground()).sig != sig) {
                        GradientDrawable bg = new SheetCardDrawable(r.container, 0f, sig);
                        bg.setCornerRadii(radii);
                        row.setBackgroundTintList(null);
                        row.setBackground(bg);
                    }
                    continue;
                }

                TextView labelView = findRowLabel(row, 0);
                if (labelView == null) continue;
                CharSequence labelText = labelView.getText();
                if (labelText == null || labelText.toString().trim().length() == 0) continue;
                ImageView iconView = findRowIcon(row, unit, 0);

                int sig = r.container ^ (r.ink * 31) ^ labelText.toString().hashCode()
                        ^ (hasPrev ? 1 : 0) ^ (hasNext ? 2 : 0);

                Drawable curFg = row.getForeground();
                if (curFg instanceof M3SheetRowDrawable && ((M3SheetRowDrawable) curFg).sig == sig) {
                    continue;
                }

                Drawable iconDr = null;
                if (iconView != null && iconView.getDrawable() != null) {
                    try {
                        Drawable.ConstantState cs = iconView.getDrawable().getConstantState();
                        iconDr = cs != null ? cs.newDrawable(row.getResources()).mutate() : iconView.getDrawable();
                    } catch (Throwable ignored) {
                    }
                }
                row.setBackgroundTintList(null);
                row.setBackgroundColor(Color.TRANSPARENT);
                row.setForeground(new M3SheetRowDrawable(
                        sig, r.container, r.ink, r.primary, radii, iconDr, labelText.toString(), hasNext, unit, scaledDensity));
            }
        } catch (Throwable ignored) {
        }
    }

    private static final class M3SheetRowDrawable extends Drawable {
        final int sig;
        private final float[] radii;
        private final Drawable iconDr;
        private final String text;
        private final boolean drawDivider;
        private final float unit;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.text.TextPaint textPaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF boundsF = new RectF();
        private boolean pressed;

        M3SheetRowDrawable(int sig, int fillCol, int inkCol, int primaryCol, float[] radii, Drawable iconDr,
                           String text, boolean drawDivider, float unit, float scaledDensity) {
            this.sig = sig;
            this.radii = radii;
            this.iconDr = iconDr;
            this.text = text;
            this.drawDivider = drawDivider;
            this.unit = unit;
            fillPaint.setColor(fillCol);
            fillPaint.setStyle(Paint.Style.FILL);
            pressPaint.setColor((primaryCol & 0x00FFFFFF) | 0x2E000000);
            pressPaint.setStyle(Paint.Style.FILL);
            textPaint.setColor(inkCol);
            textPaint.setTextSize(15.5f * scaledDensity);
            textPaint.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 500, false));
            dividerPaint.setColor((inkCol & 0x00FFFFFF) | 0x16000000);
            if (this.iconDr != null) {
                this.iconDr.setColorFilter(inkCol, PorterDuff.Mode.SRC_IN);
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            boundsF.set(b);
            clipPath.rewind();
            clipPath.addRoundRect(boundsF, radii, Path.Direction.CW);
            canvas.drawPath(clipPath, fillPaint);
            if (pressed) {
                canvas.drawPath(clipPath, pressPaint);
            }

            float textLeft;
            if (iconDr != null) {
                int iconPx = Math.round(22f * unit);
                int ix = b.left + Math.round(18f * unit);
                int iy = b.top + (b.height() - iconPx) / 2;
                iconDr.setBounds(ix, iy, ix + iconPx, iy + iconPx);
                iconDr.draw(canvas);
                textLeft = b.left + Math.round(54f * unit);
            } else {
                textLeft = b.left + Math.round(18f * unit);
            }

            float availW = Math.max(0f, b.right - Math.round(18f * unit) - textLeft);
            if (availW > 0f && text != null) {
                CharSequence drawn = android.text.TextUtils.ellipsize(
                        text, textPaint, availW, android.text.TextUtils.TruncateAt.END);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                float ty = b.top + (b.height() - (fm.descent - fm.ascent)) / 2f - fm.ascent;
                canvas.drawText(drawn, 0, drawn.length(), textLeft, ty, textPaint);
            }

            if (drawDivider) {
                float y = b.bottom - 0.5f * unit;
                canvas.drawRect(b.left + Math.round(54f * unit), y, b.right - Math.round(16f * unit), b.bottom, dividerPaint);
            }
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean now = false;
            if (state != null) {
                for (int st : state) {
                    if (st == android.R.attr.state_pressed) {
                        now = true;
                        break;
                    }
                }
            }
            if (now == pressed) return false;
            pressed = now;
            invalidateSelf();
            return true;
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void collectActionRows(View v, float unit, int screenW, int shareRowY, int depth, List<ViewGroup> out) {
        if (v == null || depth > 26 || v.getVisibility() != View.VISIBLE) return;
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        String cn = g.getClass().getName().toLowerCase(Locale.ROOT);
        boolean isScrollOrList = cn.contains("recycler") || cn.contains("scroll") || cn.contains("viewpager") || cn.contains("listview");

        int w = g.getWidth(), h = g.getHeight();
        int[] loc = new int[2];
        g.getLocationOnScreen(loc);

        if (!isScrollOrList
                && loc[1] > shareRowY + Math.round(36f * unit)
                && w >= screenW * 0.72f
                && h >= Math.round(36f * unit) && h <= Math.round(88f * unit)
                && (g.isClickable() || findRowLabel(g, 0) != null)) {
            boolean hasChildRow = false;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c instanceof ViewGroup && c.getVisibility() == View.VISIBLE
                        && c.getWidth() >= screenW * 0.70f && c.getHeight() >= Math.round(36f * unit)) {
                    hasChildRow = true;
                    break;
                }
            }
            if (!hasChildRow && findRowLabel(g, 0) != null && isSimpleSheetActionRow(g, unit)) {
                out.add(g);
                return;
            }
        }
        for (int i = 0; i < g.getChildCount(); i++) {
            collectActionRows(g.getChildAt(i), unit, screenW, shareRowY, depth + 1, out);
        }
    }

    private static boolean isSimpleSheetActionRow(ViewGroup row, float unit) {
        if (!row.isClickable() && !containsInteractiveControl(row, unit, 0) && findRowIcon(row, unit, 0) == null) {
            return false;
        }
        List<TextView> texts = new ArrayList<>();
        collectVisibleTextViews(row, texts, 0);
        if (texts.size() != 1) return false;
        return !hasLargeAvatarOrButton(row, unit, 0);
    }

    private static boolean hasLargeAvatarOrButton(View v, float unit, int depth) {
        if (v == null || depth > 5 || v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof android.widget.Button && !(v instanceof Checkable)) return true;
        if (v instanceof ImageView && v.getWidth() >= Math.round(36f * unit) && v.getHeight() >= Math.round(36f * unit)) {
            return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasLargeAvatarOrButton(g.getChildAt(i), unit, depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean containsInteractiveControl(View v, float unit, int depth) {
        if (v == null || depth > 5) return false;
        if (isSwitchControl(v, unit)) return true;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString().trim().toLowerCase(Locale.ROOT);
                if (s.equals("0.5x") || s.equals("0.5×") || s.equals("1.0x") || s.equals("1.0×") || s.equals("2.0x") || s.equals("2.0×")) {
                    return true;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsInteractiveControl(g.getChildAt(i), unit, depth + 1)) return true;
            }
        }
        return false;
    }

    private static TextView findRowLabel(View v, int depth) {
        if (v == null || depth > 8) return null;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null && cs.toString().trim().length() >= 3) return (TextView) v;
            return null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView hit = findRowLabel(g.getChildAt(i), depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static ImageView findRowIcon(View v, float unit, int depth) {
        if (v == null || depth > 8) return null;
        if (v instanceof ImageView) {
            int w = v.getWidth(), h = v.getHeight();
            if (w >= Math.round(14f * unit) && w <= Math.round(40f * unit) && h >= Math.round(14f * unit)) {
                return (ImageView) v;
            }
            return null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ImageView hit = findRowIcon(g.getChildAt(i), unit, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static ViewGroup findSheetBody(ViewGroup g, int screenW, int screenH, int depth) {
        if (g == null || depth > 14) return null;
        int w = g.getWidth(), h = g.getHeight();
        int[] loc = new int[2];
        g.getLocationOnScreen(loc);
        if (w >= screenW * 0.9f && h >= screenH * 0.25f && h <= screenH * 0.85f && loc[1] >= screenH * 0.15f) {
            if (g.getBackground() != null) return g;
        }
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c instanceof ViewGroup && c.getVisibility() == View.VISIBLE) {
                ViewGroup hit = findSheetBody((ViewGroup) c, screenW, screenH, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static ViewGroup findTopDropdownBody(ViewGroup g, int screenW, int screenH, int depth) {
        if (g == null || depth > 12) return null;
        int w = g.getWidth(), h = g.getHeight();
        int[] loc = new int[2];
        g.getLocationOnScreen(loc);
        if (w >= screenW * 0.82f && h >= screenH * 0.10f && h <= screenH * 0.72f && loc[1] < screenH * 0.30f) {
            if (g.getBackground() != null) return g;
        }
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c instanceof ViewGroup && c.getVisibility() == View.VISIBLE) {
                ViewGroup hit = findTopDropdownBody((ViewGroup) c, screenW, screenH, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static int findTextY(View v, String a, String b, int depth) {
        if (v == null || depth > 22 || v.getVisibility() != View.VISIBLE) return -1;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString().toLowerCase(Locale.ROOT);
                if (s.contains(a) || s.contains(b)) {
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    return loc[1];
                }
            }
            return -1;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                int y = findTextY(g.getChildAt(i), a, b, depth + 1);
                if (y > 0) return y;
            }
        }
        return -1;
    }

    private static final class SheetCardDrawable extends GradientDrawable {
        final int sig;
        SheetCardDrawable(int color, float radius, int sig) {
            this.sig = sig;
            setColor(color);
            setCornerRadius(radius);
        }
    }

    private static boolean hasCardAncestor(View v) {
        android.view.ViewParent p = v.getParent();
        for (int hops = 0; hops < 5 && p instanceof View; hops++) {
            if (Boolean.TRUE.equals(((View) p).getTag(SHEET_TAG))) return true;
            p = p.getParent();
        }
        return false;
    }

    private static boolean recolorCardViewIfNeeded(View v, int color) {
        String cn = v.getClass().getName();
        if (!cn.contains("CardView")) return false;
        try {
            v.getClass().getMethod("setCardBackgroundColor", int.class).invoke(v, color);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void styleSheetTree(ViewGroup g, ProfileM3.Roles r, float unit, int sheetTop, int shareRowY, int depth) {
        if (g == null || depth > 26 || g.getVisibility() != View.VISIBLE) return;
        int[] loc = new int[2];
        g.getLocationOnScreen(loc);
        int w = g.getWidth(), h = g.getHeight();

        // 1) Fix monochrome circular action buttons (e.g. bottom row of Share sheet: Report, Not Interested, etc.)
        // NEVER touch friend avatars (SmartAvatarImageView/DraweeView or labeled share targets)!
        if (w >= Math.round(40f * unit) && w <= Math.round(64f * unit)
                && Math.abs(w - h) <= Math.round(8f * unit) && !hasTextView(g, 0)) {
            ImageView glyph = findOnlyImage(g, 0);
            if (glyph != null && isCircularActionGlyph(glyph, unit)) {
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(r.high);
                g.setBackground(circle);
                tintGlyph(glyph, r.ink);
                return;
            }
        }

        // 2) Replace ALL clashing dark-gray / neutral card blocks & rows inside the sheet with unified Monet surfaceContainer
        int screenW = g.getResources().getDisplayMetrics().widthPixels;
        int screenH = g.getResources().getDisplayMetrics().heightPixels;
        if (depth >= 1 && w >= screenW * 0.65f && h >= Math.round(32f * unit) && h < screenH * 0.72f) {
            boolean ancestorIsCard = hasCardAncestor(g);
            if (recolorCardViewIfNeeded(g, ancestorIsCard ? Color.TRANSPARENT : r.container)) {
                if (!ancestorIsCard) g.setTag(SHEET_TAG, Boolean.TRUE);
            }
            Drawable bg = g.getBackground();
            if (bg != null && !(bg instanceof ModularRowDrawable)) {
                boolean isTransparentColor = bg instanceof ColorDrawable && Color.alpha(((ColorDrawable) bg).getColor()) == 0;
                int cardSig = r.container ^ (ancestorIsCard ? 1 : 2);
                boolean alreadyMonet = (bg instanceof SheetCardDrawable && ((SheetCardDrawable) bg).sig == cardSig)
                        || (ancestorIsCard && isTransparentColor);
                if (!alreadyMonet && !isTransparentColor) {
                    boolean shouldRecolor = false;
                    if (bg instanceof ColorDrawable) {
                        int col = ((ColorDrawable) bg).getColor();
                        shouldRecolor = Color.alpha(col) > 80 && isNeutralSurface(col);
                    } else {
                        // Wide card or row container with GradientDrawable / StateListDrawable / RippleDrawable / ShapeDrawable
                        shouldRecolor = true;
                    }
                    if (shouldRecolor) {
                        g.setTag(ROW_TAG, cardSig);
                        g.setBackgroundTintList(null);
                        boolean isSheetTitleOnly = !g.isClickable()
                                && findRowIcon(g, unit, 0) == null
                                && !containsInteractiveControl(g, unit, 0)
                                && !hasCheckableInside(g, 0)
                                && h <= Math.round(72f * unit);
                        if (ancestorIsCard || isSheetTitleOnly) {
                            g.setBackgroundColor(Color.TRANSPARENT);
                        } else {
                            g.setBackground(new SheetCardDrawable(r.container, 20f * unit, cardSig));
                            g.setTag(SHEET_TAG, Boolean.TRUE);
                        }
                    }
                }
            }
        }

        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;

            // Style "Отправить" / "Send" pill buttons in Monet primary
            if (c instanceof TextView) {
                CharSequence cs = ((TextView) c).getText();
                if (cs != null) {
                    String s = cs.toString().trim().toLowerCase(Locale.ROOT);
                    if ((s.equals("отправить") || s.equals("send")) && c.getWidth() > 0 && c.getWidth() < screenW * 0.45f) {
                        GradientDrawable pill = new GradientDrawable();
                        pill.setColor(r.primary);
                        pill.setCornerRadius(18f * unit);
                        c.setBackground(pill);
                        ((TextView) c).setTextColor(r.onPrimary);
                        continue;
                    }
                }
            }

            // Direct small monochrome ImageView icon (skip all avatars / photos / brand icons)
            if (c instanceof ImageView) {
                if (isSmallMonochromeIcon((ImageView) c, unit)) {
                    int[] cloc = new int[2];
                    c.getLocationOnScreen(cloc);
                    if (cloc[1] > shareRowY) {
                        tintGlyph((ImageView) c, r.ink);
                    }
                }
                continue;
            }

            if (isSwitchControl(c, unit)) {
                styleSwitch(c, r, unit);
                continue;
            }
            if (c instanceof ViewGroup) {
                styleSheetTree((ViewGroup) c, r, unit, sheetTop, shareRowY, depth + 1);
            } else if (c.getWidth() >= screenW * 0.65f && c.getHeight() >= Math.round(32f * unit)) {
                Drawable cbg = c.getBackground();
                if (cbg instanceof ColorDrawable) {
                    int col = ((ColorDrawable) cbg).getColor();
                    if (Color.alpha(col) > 80 && isNeutralSurface(col)) {
                        c.setBackgroundTintList(null);
                        c.setBackgroundColor(hasCardAncestor(c) ? Color.TRANSPARENT : r.container);
                    }
                }
            }
        }
    }

    private static boolean isSmallMonochromeIcon(ImageView iv, float unit) {
        if (iv == null) return false;
        String cn = iv.getClass().getName().toLowerCase(Locale.ROOT);
        if (cn.contains("avatar") || cn.contains("drawee") || cn.contains("smartimage")
                || cn.contains("fresco") || cn.contains("lottie") || cn.contains("photo")) {
            return false;
        }
        int cw = iv.getWidth(), ch = iv.getHeight();
        int minPx = Math.round(14f * unit);
        int maxPx = Math.round(32f * unit);
        return cw >= minPx && cw <= maxPx && ch >= minPx && ch <= maxPx;
    }

    private static boolean hasTextView(View v, int depth) {
        if (v == null || depth > 3) return false;
        if (v instanceof TextView && v.getVisibility() == View.VISIBLE) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasTextView(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean isCircularActionGlyph(ImageView iv, float unit) {
        if (iv == null) return false;
        String cn = iv.getClass().getName().toLowerCase(Locale.ROOT);
        if (cn.contains("avatar") || cn.contains("drawee") || cn.contains("smartimage")
                || cn.contains("fresco") || cn.contains("lottie") || cn.contains("photo")) {
            return false;
        }
        int cw = iv.getWidth(), ch = iv.getHeight();
        int minPx = Math.round(14f * unit);
        int maxPx = Math.round(56f * unit);
        if (cw < minPx || cw > maxPx || ch < minPx || ch > maxPx) return false;
        if (cw <= Math.round(32f * unit) && ch <= Math.round(32f * unit)) return true;
        // Larger padded TuxIconView / monochrome icon inside a 40..64dp circular action button
        return cn.contains("tuxicon");
    }

    private static void tintGlyph(ImageView iv, int color) {
        try {
            iv.getClass().getMethod("setTintColor", int.class).invoke(iv, color);
        } catch (Throwable ignored) {
        }
        iv.setImageTintList(android.content.res.ColorStateList.valueOf(color));
        iv.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        Drawable d = iv.getDrawable();
        if (d != null) {
            try {
                d.mutate().setColorFilter(color, PorterDuff.Mode.SRC_IN);
            } catch (Throwable ignored) {
            }
        }
    }

    private static ImageView findOnlyImage(View v, int depth) {
        if (v == null || depth > 3) return null;
        if (v instanceof ImageView) return (ImageView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            ImageView found = null;
            for (int i = 0; i < g.getChildCount(); i++) {
                ImageView hit = findOnlyImage(g.getChildAt(i), depth + 1);
                if (hit != null) {
                    if (found != null) return null;
                    found = hit;
                }
            }
            return found;
        }
        return null;
    }

    private static boolean isNeutralSurface(int col) {
        int r = Color.red(col), g = Color.green(col), b = Color.blue(col);
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        return (max - min) < 42;
    }

    // ------------------------------------------------------------- styling settings & drawers

    private static void styleSettingsTree(ViewGroup group, ProfileM3.Roles r, int depth) {
        if (group == null || depth > 24 || group.getVisibility() != View.VISIBLE) return;
        // Never touch LotusTok's own injected SettingsRow banner
        if (group.getTag(SettingsRow.TAG) != null) return;
        float unit = group.getResources().getDisplayMetrics().density;

        if (depth <= 18 && group.getTag(ROW_TAG) == null) {
            int screenW = group.getResources().getDisplayMetrics().widthPixels;
            int screenH = group.getResources().getDisplayMetrics().heightPixels;
            boolean isRootOrFullSurface = depth <= 3
                    || (group.getWidth() >= screenW * 0.85f && group.getHeight() >= screenH * 0.35f)
                    || (isInsideNavBar(group, unit) && group.getWidth() >= screenW * 0.85f);
            if (isRootOrFullSurface) {
                Drawable bg = group.getBackground();
                if (bg instanceof ColorDrawable) {
                    int c = ((ColorDrawable) bg).getColor();
                    boolean ownedSurface = group.getTag(SURFACE_TAG) instanceof Integer;
                    if (ownedSurface) {
                        if (c != r.ground) {
                            group.setBackgroundColor(r.ground);
                            group.setTag(SURFACE_TAG, r.ground);
                        }
                    } else if (Color.alpha(c) > 200 && isNeutralSurface(c) && (NavBar.bright(c) < 0.5f) == r.dark) {
                        group.setBackgroundColor(r.ground);
                        group.setTag(SURFACE_TAG, r.ground);
                    }
                }
            }
        }

        int headerInk = NavBar.readable(r.primary, r.ground, r.ink, 4.5f);
        if (isSectionHeaderItem(group, unit)) {
            tintHeaderTexts(group, headerInk, 0);
        }
        int[] styledKinds = styleListContainerIfApplicable(group, r, unit, false);
        if (styledKinds == null && depth >= 2 && group.getTag(ROW_TAG) == null
                && !isInsideNavBar(group, unit) && !hasModularRowsInside(group, 0)) {
            int screenW = group.getResources().getDisplayMetrics().widthPixels;
            int screenH = group.getResources().getDisplayMetrics().heightPixels;
            int gw = group.getWidth(), gh = group.getHeight();
            if (gw >= screenW * 0.78f && gw < screenW * 0.99f && gh >= Math.round(56f * unit) && gh < screenH * 0.78f) {
                recolorCardViewIfNeeded(group, r.container);
                Drawable gbg = group.getBackground();
                int cardSig = r.container ^ 0x33A1;
                if (gbg instanceof SheetCardDrawable) {
                    if (((SheetCardDrawable) gbg).sig != cardSig) {
                        group.setBackgroundTintList(null);
                        group.setBackground(new SheetCardDrawable(r.container, 22f * unit, cardSig));
                    }
                } else if (gbg != null && !(gbg instanceof ModularRowDrawable)
                        && !(gbg instanceof RippleDrawable)) {
                    boolean isTransparent = gbg instanceof ColorDrawable
                            && Color.alpha(((ColorDrawable) gbg).getColor()) == 0;
                    boolean isNeutralColor = !(gbg instanceof ColorDrawable)
                            || isNeutralSurface(((ColorDrawable) gbg).getColor());
                    if (!isTransparent && isNeutralColor) {
                        group.setBackgroundTintList(null);
                        group.setBackground(new SheetCardDrawable(r.container, 22f * unit, cardSig));
                    }
                }
            }
        }

        if (styledKinds == null && depth >= 2 && !isInsideNavBar(group, unit)) {
            styleFilterChipStripIfApplicable(group, r, unit);
        }

        int count = group.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child.getTag(SettingsRow.TAG) != null) continue;
            if (styledKinds != null && i < styledKinds.length && styledKinds[i] != 0) continue;
            if (isSwitchControl(child, unit)) {
                styleSwitch(child, r, unit);
            } else if (child instanceof TextView && group.getTag(ROW_TAG) == null
                    && isStandaloneSectionHeader((TextView) child, unit)) {
                ((TextView) child).setTextColor(headerInk);
            } else if (child instanceof ViewGroup) {
                styleSettingsTree((ViewGroup) child, r, depth + 1);
            }
        }
    }

    private static void styleFilterChipStripIfApplicable(ViewGroup group, ProfileM3.Roles r, float unit) {
        int count = group.getChildCount();
        if (count < 2) return;
        boolean isHorizLinear = group instanceof LinearLayout
                && ((LinearLayout) group).getOrientation() == LinearLayout.HORIZONTAL;
        boolean isRecycler = isRecyclerView(group);
        if (!isHorizLinear && !isRecycler) return;
        int screenW = group.getResources().getDisplayMetrics().widthPixels;
        int minH = Math.round(24f * unit), maxH = Math.round(48f * unit);
        int minW = Math.round(36f * unit), maxW = Math.round(screenW * 0.65f);
        List<View> chips = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            View c = group.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            int cw = c.getWidth(), ch = c.getHeight();
            if (ch < minH || ch > maxH || cw < minW || cw > maxW) continue;
            if (c.getBackground() == null && !(c instanceof TextView)) continue;
            String txt = firstLabelText(c, 0);
            if (txt.isEmpty() || txt.length() > 28) continue;
            chips.add(c);
        }
        if (chips.size() < 2) return;
        for (View chip : chips) {
            boolean sel = chip.isSelected();
            int fill = sel ? r.secondary : r.high;
            int ink = sel ? r.onSecondary : r.ink;
            int sig = fill ^ (ink << 1) ^ 0x4C1A;
            Object prev = chip.getTag(ROW_TAG);
            if (!(prev instanceof Integer) || ((Integer) prev) != sig) {
                chip.setTag(ROW_TAG, sig);
                GradientDrawable gd = new GradientDrawable();
                gd.setColor(fill);
                gd.setCornerRadius(12f * unit);
                chip.setBackgroundTintList(null);
                chip.setBackground(gd);
            }
            tintHeaderTexts(chip, ink, 0);
        }
    }

    private static void styleListHierarchy(ViewGroup group, ProfileM3.Roles r, int depth, boolean inDrawer) {
        if (group == null || depth > 12 || group.getVisibility() != View.VISIBLE) return;
        if (group.getTag(SettingsRow.TAG) != null) return;
        float unit = group.getResources().getDisplayMetrics().density;

        // Hide thin horizontal divider lines anywhere in the drawer
        if (inDrawer) {
            int h = group.getHeight();
            int w = group.getWidth();
            if (h > 0 && h <= Math.round(3f * unit) && w > Math.round(100f * unit)) {
                group.setBackgroundColor(Color.TRANSPARENT);
                return;
            }
        }

        int[] styledKinds = styleListContainerIfApplicable(group, r, unit, inDrawer);

        int count = group.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child.getTag(SettingsRow.TAG) != null) continue;
            // Skip children already styled as leaf rows, headers, or dividers
            if (styledKinds != null && i < styledKinds.length && styledKinds[i] != 0) continue;
            if (inDrawer && child.getHeight() > 0 && child.getHeight() <= Math.round(3f * unit)
                    && child.getWidth() > Math.round(100f * unit)) {
                child.setBackgroundColor(Color.TRANSPARENT);
                continue;
            }
            if (isSwitchControl(child, unit)) {
                styleSwitch(child, r, unit);
            } else if (child instanceof ViewGroup) {
                styleListHierarchy((ViewGroup) child, r, depth + 1, inDrawer);
            }
        }
    }

    /**
     * If `group` is a vertical list (RecyclerView or vertical LinearLayout) holding menu/settings rows,
     * converts consecutive rows into modular Material 3 segmented cards, colors section headers in Monet
     * primary, hides flat dividers, styles leading icons with roomy 38dp pastel circles, and upgrades
     * all switches inside.
     *
     * Returns the per-child kind array (0=other/recurse, 1=row, 2=header, 3=divider) when applied,
     * or null if this container was not styled as a list.
     */
    private static int[] styleListContainerIfApplicable(ViewGroup group, ProfileM3.Roles r, float unit, boolean inDrawer) {
        int count = group.getChildCount();
        if (count < 1) return null;
        boolean isRecycler = isRecyclerView(group);
        boolean isLinear = group instanceof android.widget.LinearLayout
                && ((android.widget.LinearLayout) group).getOrientation() == android.widget.LinearLayout.VERTICAL;
        boolean isVerticalStack = false;
        if (!isRecycler && !isLinear && count >= 2 && !isInsideNavBar(group, unit)) {
            int prevBottom = Integer.MIN_VALUE;
            int stackedCount = 0;
            int tol = Math.round(4f * unit);
            boolean overlaps = false;
            for (int i = 0; i < count; i++) {
                View c = group.getChildAt(i);
                if (c.getVisibility() != View.VISIBLE || c.getHeight() <= 0) continue;
                if (c.getTop() < prevBottom - tol) {
                    overlaps = true;
                    break;
                }
                prevBottom = c.getBottom();
                stackedCount++;
            }
            isVerticalStack = !overlaps && stackedCount >= 2;
        }
        if (!isRecycler && !isLinear && !isVerticalStack) return null;

        int rowCount = 0;
        int[] kind = new int[count]; // 0=other, 1=row, 2=header, 3=divider
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child.getTag(SettingsRow.TAG) != null) continue;
            int h = child.getHeight();
            int w = child.getWidth();
            if (h > 0 && h <= Math.round(28f * unit) && w > Math.round(80f * unit)
                    && firstLabelText(child, 0).isEmpty()
                    && (!(child instanceof ViewGroup) || (findLeadingIcon((ViewGroup) child, unit, 0) == null && !hasSwitchInside((ViewGroup) child, unit, 0)))) {
                kind[i] = 3;
            } else if (isMenuRowItem(child, unit, inDrawer)) {
                kind[i] = 1;
                rowCount++;
            } else if (isSectionHeaderItem(child, unit)) {
                kind[i] = 2;
            }
        }
        if (rowCount < 1) return null;

        // Remove RecyclerView/PowerList ItemDecorations (outer card borders & separator lines) behind modular cards
        if (isRecycler && !inDrawer) {
            clearRecyclerItemDecorations(group);
        }
        if (isLinear && !inDrawer) {
            android.widget.LinearLayout ll = (android.widget.LinearLayout) group;
            ll.setShowDividers(android.widget.LinearLayout.SHOW_DIVIDER_NONE);
            ll.setDividerDrawable(null);
        }

        // Clear flat rounded card background on the section container (and wrapper parents) so modular rows don't sit inside a second card frame
        if (!inDrawer) {
            recolorCardViewIfNeeded(group, Color.TRANSPARENT);
            Drawable gbg = group.getBackground();
            if (gbg != null && !(gbg instanceof ModularRowDrawable) && !(gbg instanceof RippleDrawable)) {
                group.setBackgroundTintList(null);
                group.setBackgroundColor(Color.TRANSPARENT);
            }
            Object pObj = group.getParent();
            int screenW = group.getResources().getDisplayMetrics().widthPixels;
            int screenH = group.getResources().getDisplayMetrics().heightPixels;
            for (int up = 0; up < 5 && pObj instanceof ViewGroup; up++) {
                ViewGroup pg = (ViewGroup) pObj;
                if (pg.getId() == android.R.id.content || isInsideNavBar(pg, unit)) break;
                recolorCardViewIfNeeded(pg, Color.TRANSPARENT);
                Drawable pbg = pg.getBackground();
                boolean isInsetCardWrapper = pg.getWidth() > 0 && pg.getWidth() < screenW * 0.98f;
                if (pbg != null && !(pbg instanceof ModularRowDrawable) && !(pbg instanceof RippleDrawable)
                        && (isInsetCardWrapper || (!(pbg instanceof ColorDrawable) && pg.getHeight() > 0 && pg.getHeight() < screenH * 0.92f))) {
                    pg.setBackgroundTintList(null);
                    pg.setBackgroundColor(Color.TRANSPARENT);
                    if (Build.VERSION.SDK_INT >= 21) pg.setElevation(0f);
                }
                pObj = pg.getParent();
            }
        }

        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (kind[i] == 3) {
                clearDividerTree(child, 0);
                continue;
            }
            if (kind[i] == 2) {
                tintHeaderTexts(child, r.primary, 0);
                if (!inDrawer) {
                    child.setBackgroundTintList(null);
                    child.setBackgroundColor(Color.TRANSPARENT);
                    if (child instanceof ViewGroup) {
                        clearThinDividersInside((ViewGroup) child, unit, 0);
                    }
                }
                continue;
            }
            if (kind[i] == 0 && !inDrawer && child instanceof ViewGroup) {
                clearThinDividersInside((ViewGroup) child, unit, 0);
            }
            if (kind[i] == 1) {
                boolean first = true;
                for (int p = i - 1; p >= 0; p--) {
                    View prev = group.getChildAt(p);
                    if (prev.getVisibility() != View.VISIBLE) continue;
                    first = kind[p] != 1;
                    break;
                }
                boolean last = true;
                for (int n = i + 1; n < count; n++) {
                    View next = group.getChildAt(n);
                    if (next.getVisibility() != View.VISIBLE) continue;
                    last = kind[n] != 1;
                    break;
                }
                styleModularRow(child, r, first, last, unit);
                if (child instanceof ViewGroup) {
                    styleSwitchesInside((ViewGroup) child, r, unit, 0);
                }
            }
        }
        return kind;
    }

    private static boolean isMenuRowItem(View view, float unit, boolean inDrawer) {
        if (!(view instanceof ViewGroup)) return false;
        String cn = view.getClass().getName().toLowerCase(Locale.US);
        if (cn.contains("toolbar") || cn.contains("navbar") || cn.contains("actionbar")
                || cn.contains("titlebar") || cn.contains("tuxnav") || cn.contains("recycler")
                || cn.contains("scrollview")) {
            return false;
        }
        int h = view.getHeight();
        int w = view.getWidth();
        int maxH = Math.round((inDrawer ? 110f : 220f) * unit);
        if (h < Math.round(38f * unit) || h > maxH) return false;
        if (w < Math.round(160f * unit)) return false;
        ViewGroup vg = (ViewGroup) view;
        // Reject section wrapper containers that hold multiple nested rows or a section header + row
        if (vg instanceof android.widget.LinearLayout
                && ((android.widget.LinearLayout) vg).getOrientation() == android.widget.LinearLayout.VERTICAL
                && vg.getChildCount() >= 2) {
            int subRows = 0;
            boolean hasLeadingHeader = false;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View c = vg.getChildAt(i);
                if (c.getVisibility() != View.VISIBLE) continue;
                if (subRows == 0 && isSectionHeaderItem(c, unit)) {
                    hasLeadingHeader = true;
                }
                if (c instanceof ViewGroup && c.getHeight() >= Math.round(36f * unit)) {
                    if (findLeadingIcon((ViewGroup) c, unit, 0) != null
                            || hasSwitchInside((ViewGroup) c, unit, 0)
                            || (!inDrawer && hasTrailingChevron((ViewGroup) c, unit, 0))) {
                        subRows++;
                    }
                }
            }
            if (subRows >= 2 || (hasLeadingHeader && subRows >= 1)) return false;
        }
        String label = firstLabelText(vg, 0);
        if (label.isEmpty()) return false;
        if (findLeadingIcon(vg, unit, 0) != null || hasSwitchInside(vg, unit, 0)) return true;
        if (!inDrawer) {
            return vg.isClickable() || hasTrailingChevron(vg, unit, 0);
        }
        return false;
    }

    private static boolean hasTrailingChevron(ViewGroup row, float unit, int depth) {
        int[] rowLoc = new int[2];
        row.getLocationOnScreen(rowLoc);
        int minScreenX = rowLoc[0] + row.getWidth() / 2;
        return hasTrailingChevronAt(row, unit, minScreenX, 0);
    }

    private static boolean hasTrailingChevronAt(ViewGroup g, float unit, int minScreenX, int depth) {
        if (depth > 5) return false;
        int minPx = Math.round(10f * unit);
        int maxPx = Math.round(32f * unit);
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            if (c instanceof ImageView) {
                int cw = c.getWidth(), ch = c.getHeight();
                if (cw >= minPx && cw <= maxPx && ch >= minPx && ch <= maxPx) {
                    int[] loc = new int[2];
                    c.getLocationOnScreen(loc);
                    if (loc[0] >= minScreenX) return true;
                }
            } else if (c instanceof ViewGroup && hasTrailingChevronAt((ViewGroup) c, unit, minScreenX, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static void clearRecyclerItemDecorations(ViewGroup rv) {
        try {
            Method countM = rv.getClass().getMethod("getItemDecorationCount");
            Method removeM = rv.getClass().getMethod("removeItemDecorationAt", int.class);
            int n = (Integer) countM.invoke(rv);
            for (int i = n - 1; i >= 0; i--) {
                removeM.invoke(rv, i);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void clearDividerTree(View v, int depth) {
        if (v == null || depth > 4) return;
        v.setBackgroundTintList(null);
        v.setBackgroundColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 23 && v.getForeground() != null) {
            v.setForeground(null);
        }
        if (v instanceof ImageView) {
            ((ImageView) v).setImageDrawable(null);
        }
        v.setAlpha(0f);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                clearDividerTree(g.getChildAt(i), depth + 1);
            }
        }
    }

    private static void clearThinDividersInside(ViewGroup parent, float unit, int depth) {
        if (parent == null || depth > 4) return;
        int maxH = Math.round(6f * unit);
        int minW = Math.round(80f * unit);
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            if (c instanceof TextView || c instanceof Checkable) continue;
            int h = c.getHeight();
            int w = c.getWidth();
            if (h > 0 && h <= maxH && w >= minW && firstLabelText(c, 0).isEmpty()) {
                clearDividerTree(c, 0);
            } else if (c instanceof ViewGroup) {
                clearThinDividersInside((ViewGroup) c, unit, depth + 1);
            }
        }
    }

    private static boolean hasCheckableInside(View v, int depth) {
        if (v == null || depth > 4) return false;
        if (v instanceof Checkable) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasCheckableInside(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean isInsideNavBar(View view, float unit) {
        if (view == null) return false;
        View cur = view;
        for (int hops = 0; hops < 6 && cur != null; hops++) {
            String cn = cur.getClass().getName().toLowerCase(Locale.US);
            if (cn.contains("toolbar") || cn.contains("navbar") || cn.contains("actionbar")
                    || cn.contains("titlebar") || cn.contains("tuxnav")) {
                return true;
            }
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        int topGuard = Math.round(88f * unit);
        return loc[1] < topGuard;
    }

    private static boolean isStandaloneSectionHeader(TextView tv, float unit) {
        if (tv == null || isInsideNavBar(tv, unit)) return false;
        int h = tv.getHeight();
        if (h <= 0 || h > Math.round(56f * unit)) return false;
        CharSequence cs = tv.getText();
        if (cs == null) return false;
        String s = cs.toString().trim();
        if (s.isEmpty() || s.length() > 40) return false;
        float sp = tv.getTextSize() / tv.getResources().getDisplayMetrics().scaledDensity;
        if (sp < 11f || sp > 16.5f) return false;
        int screenW = tv.getResources().getDisplayMetrics().widthPixels;
        int[] loc = new int[2];
        tv.getLocationOnScreen(loc);
        if (loc[0] > screenW * 0.25f) return false;
        // Must not be inside a styled card or clickable row
        android.view.ViewParent p = tv.getParent();
        for (int hops = 0; hops < 4 && p instanceof View; hops++) {
            View pv = (View) p;
            if (pv.getTag(ROW_TAG) != null || pv.getBackground() instanceof SheetCardDrawable) return false;
            p = pv.getParent();
        }
        return true;
    }

    private static boolean isSectionHeaderItem(View view, float unit) {
        if (isInsideNavBar(view, unit)) return false;
        int h = view.getHeight();
        if (h <= 0 || h > Math.round(60f * unit)) return false;
        if (view instanceof TextView) {
            CharSequence cs = ((TextView) view).getText();
            return cs != null && cs.length() > 0;
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            if (findLeadingIcon(vg, unit, 0) != null || hasSwitchInside(vg, unit, 0)
                    || hasTrailingChevron(vg, unit, 0)) return false;
            return !firstLabelText(vg, 0).isEmpty();
        }
        return false;
    }

    private static void tintHeaderTexts(View view, int color, int depth) {
        if (view == null || depth > 3) return;
        if (view instanceof TextView) {
            ((TextView) view).setTextColor(color);
        } else if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                tintHeaderTexts(vg.getChildAt(i), color, depth + 1);
            }
        }
    }

    private static String firstLabelText(View view, int depth) {
        if (view == null || depth > 6 || view.getVisibility() != View.VISIBLE) return "";
        if (view instanceof TextView) {
            CharSequence cs = ((TextView) view).getText();
            if (cs != null) {
                String s = cs.toString().trim();
                if (!s.isEmpty()) return s;
            }
            return "";
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                String found = firstLabelText(vg.getChildAt(i), depth + 1);
                if (!found.isEmpty()) return found;
            }
        }
        return "";
    }

    private static boolean hasSwitchInside(ViewGroup g, float unit, int depth) {
        if (depth > 6) return false;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            if (isSwitchControl(c, unit)) return true;
            if (c instanceof ViewGroup && hasSwitchInside((ViewGroup) c, unit, depth + 1)) return true;
        }
        return false;
    }

    private static void styleSwitchesInside(ViewGroup g, ProfileM3.Roles r, float unit, int depth) {
        if (depth > 12) return;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            if (isSwitchControl(c, unit)) {
                styleSwitch(c, r, unit);
            } else if (c instanceof ViewGroup) {
                styleSwitchesInside((ViewGroup) c, r, unit, depth + 1);
            }
        }
    }

    /**
     * Detects both standard Android Switch/SwitchCompat AND TikTok's obfuscated TuxSwitch:
     * any Checkable / CompoundButton with pill-switch geometry (wider than tall, ~36-80dp x 18-48dp).
     */
    private static boolean isSwitchControl(View v, float unit) {
        if (!(v instanceof Checkable)) return false;
        if (v instanceof android.widget.RadioButton || v instanceof android.widget.CheckBox) return false;
        if (v instanceof android.widget.Switch) return true;
        for (Class<?> c = v.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            String n = c.getSimpleName().toLowerCase(Locale.US);
            if (n.contains("radio") || n.contains("checkbox")) return false;
            if (n.contains("switch") || n.contains("toggle")) return true;
        }
        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) return false;
        return w >= Math.round(36f * unit) && w <= Math.round(80f * unit)
                && h >= Math.round(18f * unit) && h <= Math.round(52f * unit)
                && w >= h * 1.10f;
    }

    private static void styleModularRow(View row, ProfileM3.Roles r, boolean first, boolean last, float unit) {
        float topR = (first ? 22f : 6f) * unit;
        float botR = (last ? 22f : 6f) * unit;
        int hInset = Math.round(10f * unit);
        int vInset = Math.round(1.5f * unit);

        int sig = (r.container ^ (r.ink * 7) ^ (first ? 1 : 0) ^ (last ? 2 : 0));
        Object prevTag = row.getTag(ROW_TAG);
        boolean needsBg = !(prevTag instanceof Integer) || ((Integer) prevTag) != sig
                || !(row.getBackground() instanceof ClippedModularRipple);
        if (needsBg) {
            row.setTag(ROW_TAG, sig);
            ModularRowDrawable content = new ModularRowDrawable(r.container, topR, botR, hInset, vInset);
            ModularRowDrawable mask = new ModularRowDrawable(0xFFFFFFFF, topR, botR, hInset, vInset);
            int rippleCol = (r.primary & 0x00FFFFFF) | 0x36000000;
            row.setBackgroundTintList(null);
            row.setBackground(new ClippedModularRipple(ColorStateList.valueOf(rippleCol), content, mask));
        }
        if (Build.VERSION.SDK_INT >= 23 && row.getForeground() != null
                && !(row.getForeground() instanceof M3SwitchOverlayDrawable)) {
            row.setForeground(null);
        }
        if (row instanceof ViewGroup) {
            ViewGroup rg = (ViewGroup) row;
            if (!rg.addStatesFromChildren()) {
                rg.setAddStatesFromChildren(true);
            }
            clearInnerRowPressHighlights(rg, row.getWidth(), row.getHeight(), 0);
        }

        // Style leading icon with a roomy 38dp pastel badge + deep dark saturated icon
        if (row instanceof ViewGroup) {
            ViewGroup rowGroup = (ViewGroup) row;
            View leading = findLeadingIcon(rowGroup, unit, 0);
            if (leading != null) {
                String label = firstLabelText(row, 0);
                int stableIdx = 1 + (Math.abs(label.hashCode()) % PASTEL_PAIRS.length);
                styleLeadingIcon(leading, r, stableIdx, unit);
                centerChildVertically(leading);
            }
            centerRowLabels(rowGroup, leading);
            refreshRowTextContrast(rowGroup, r);
            clearThinDividersInside(rowGroup, unit, 0);
        }
    }

    private static void refreshRowTextContrast(ViewGroup rowGroup, ProfileM3.Roles r) {
        List<TextView> labels = new ArrayList<>();
        collectVisibleTextViews(rowGroup, labels, 0);
        if (labels.isEmpty()) return;
        int subtitleInk = NavBar.readable(r.variant, r.container, r.ink, 4.5f);
        for (int i = 0; i < labels.size(); i++) {
            TextView tv = labels.get(i);
            int cur = tv.getCurrentTextColor();
            if (!isNeutralSurface(cur)) continue;
            int target = (i == 0) ? r.ink : subtitleInk;
            if (cur != target) tv.setTextColor(target);
        }
    }

    private static boolean hasModularRowsInside(ViewGroup parent, int depth) {
        if (parent == null || depth > 4) return false;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            if (c.getTag(ROW_TAG) != null || c.getBackground() instanceof ClippedModularRipple) return true;
            if (c instanceof ViewGroup && hasModularRowsInside((ViewGroup) c, depth + 1)) return true;
        }
        return false;
    }

    private static void clearInnerRowPressHighlights(ViewGroup parent, int rowWidth, int rowHeight, int depth) {
        if (parent == null || depth > 8) return;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View inner = parent.getChildAt(i);
            if (inner instanceof TextView || inner instanceof Checkable) {
                continue;
            }
            if (inner instanceof ImageView) {
                if (rowWidth > 0 && rowHeight > 0
                        && inner.getWidth() >= rowWidth * 0.75f
                        && inner.getHeight() >= rowHeight * 0.65f) {
                    ((ImageView) inner).setImageDrawable(null);
                    inner.setBackgroundTintList(null);
                    inner.setBackgroundColor(Color.TRANSPARENT);
                }
                continue;
            }
            if (rowWidth <= 0 || inner.getWidth() >= rowWidth * 0.55f) {
                Drawable ibg = inner.getBackground();
                if (ibg != null && !(ibg instanceof IconBadgeDrawable) && !(ibg instanceof ModularRowDrawable)
                        && !(ibg instanceof ClippedModularRipple)) {
                    boolean alreadyTransparent = ibg instanceof ColorDrawable
                            && Color.alpha(((ColorDrawable) ibg).getColor()) == 0;
                    if (!alreadyTransparent) {
                        inner.setBackgroundTintList(null);
                        inner.setBackgroundColor(Color.TRANSPARENT);
                    }
                }
                if (Build.VERSION.SDK_INT >= 23 && inner.getForeground() != null
                        && !(inner.getForeground() instanceof M3SwitchOverlayDrawable)) {
                    inner.setForeground(null);
                }
                if (inner.isDuplicateParentStateEnabled()) {
                    inner.setDuplicateParentStateEnabled(false);
                }
            }
            if (inner instanceof ViewGroup) {
                clearInnerRowPressHighlights((ViewGroup) inner, rowWidth, rowHeight, depth + 1);
            }
        }
    }

    private static float viewCenterYIn(View child, ViewGroup ancestor) {
        float y = child.getTop() + child.getHeight() / 2f;
        Object p = child.getParent();
        int guard = 0;
        while (p instanceof View && p != ancestor && guard++ < 8) {
            View pv = (View) p;
            y += pv.getTop();
            p = pv.getParent();
        }
        return y;
    }

    /**
     * Vertically centers single-line/title labels inside modular drawer/settings rows so expanding
     * the leading icon to a 38dp badge never leaves text pinned near the top edge of the card.
     * Uses translationY as a reliable fallback when TikTok's custom TuxTextCell onLayout overrides LayoutParams.
     */
    private static void centerRowLabels(ViewGroup row, View leading) {
        if (row == null) return;
        List<TextView> labels = new ArrayList<>();
        collectVisibleTextViews(row, labels, 0);
        int rowH = row.getHeight();
        float targetY = (leading != null && leading.getHeight() > 0)
                ? viewCenterYIn(leading, row)
                : (rowH / 2f);
        for (TextView tv : labels) {
            int horiz = tv.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK;
            if (horiz == 0) horiz = Gravity.START;
            tv.setGravity(horiz | Gravity.CENTER_VERTICAL);

            boolean stacked = false;
            View cur = tv;
            while (cur != null && cur != row) {
                Object parentObj = cur.getParent();
                if (!(parentObj instanceof ViewGroup)) break;
                ViewGroup parent = (ViewGroup) parentObj;
                if (hasVerticallyStackedTextSibling(parent, cur)) {
                    stacked = true;
                    cur = parent;
                    continue;
                }
                centerChildVertically(cur);
                cur = parent;
            }
            if (!stacked && rowH > 0 && tv.getHeight() > 0) {
                float delta = targetY - viewCenterYIn(tv, row);
                if (Math.abs(delta) > 1.5f && Math.abs(delta) < rowH * 0.45f) {
                    tv.setTranslationY(delta);
                } else {
                    tv.setTranslationY(0f);
                }
            }
        }
    }

    private static void collectVisibleTextViews(ViewGroup g, List<TextView> out, int depth) {
        if (depth > 4) return;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            if (c instanceof TextView) {
                CharSequence cs = ((TextView) c).getText();
                if (cs != null && cs.toString().trim().length() > 0) {
                    out.add((TextView) c);
                }
            } else if (c instanceof ViewGroup) {
                collectVisibleTextViews((ViewGroup) c, out, depth + 1);
            }
        }
    }

    private static boolean hasVerticallyStackedTextSibling(ViewGroup parent, View target) {
        if (parent instanceof LinearLayout
                && ((LinearLayout) parent).getOrientation() == LinearLayout.VERTICAL) {
            int visibleChildren = 0;
            for (int i = 0; i < parent.getChildCount(); i++) {
                if (parent.getChildAt(i).getVisibility() == View.VISIBLE) visibleChildren++;
            }
            if (visibleChildren > 1) return true;
        }
        int tl = target.getLeft(), tr = target.getRight();
        if (tr <= tl) return false;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View sib = parent.getChildAt(i);
            if (sib == target || sib.getVisibility() != View.VISIBLE) continue;
            if (!(sib instanceof TextView)) continue;
            CharSequence cs = ((TextView) sib).getText();
            if (cs == null || cs.toString().trim().isEmpty()) continue;
            int sl = sib.getLeft(), sr = sib.getRight();
            if (sr > tl && sl < tr) return true;
        }
        return false;
    }

    private static void centerChildVertically(View child) {
        if (child == null) return;
        ViewGroup.LayoutParams lp = child.getLayoutParams();
        if (lp == null) return;
        boolean changed = false;
        if (lp instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams llp = (LinearLayout.LayoutParams) lp;
            if ((llp.gravity & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.CENTER_VERTICAL) {
                int horiz = llp.gravity == -1 ? 0 : (llp.gravity & Gravity.HORIZONTAL_GRAVITY_MASK);
                llp.gravity = horiz | Gravity.CENTER_VERTICAL;
                changed = true;
            }
            if (llp.topMargin != llp.bottomMargin) {
                llp.topMargin = 0;
                llp.bottomMargin = 0;
                changed = true;
            }
            if (child.getParent() instanceof LinearLayout) {
                LinearLayout pl = (LinearLayout) child.getParent();
                if (pl.getOrientation() == LinearLayout.HORIZONTAL) {
                    pl.setGravity(Gravity.CENTER_VERTICAL);
                }
            }
        } else if (lp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) lp;
            if ((flp.gravity & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.CENTER_VERTICAL) {
                int horiz = flp.gravity == -1 ? Gravity.START : (flp.gravity & Gravity.HORIZONTAL_GRAVITY_MASK);
                flp.gravity = horiz | Gravity.CENTER_VERTICAL;
                changed = true;
            }
            if (flp.topMargin != flp.bottomMargin) {
                flp.topMargin = 0;
                flp.bottomMargin = 0;
                changed = true;
            }
        } else if (lp instanceof RelativeLayout.LayoutParams) {
            RelativeLayout.LayoutParams rlp = (RelativeLayout.LayoutParams) lp;
            rlp.removeRule(RelativeLayout.ALIGN_PARENT_TOP);
            rlp.removeRule(RelativeLayout.ALIGN_TOP);
            rlp.addRule(RelativeLayout.CENTER_VERTICAL);
            if (rlp.topMargin != rlp.bottomMargin) {
                rlp.topMargin = 0;
                rlp.bottomMargin = 0;
            }
            changed = true;
        } else if (lp.getClass().getName().toLowerCase(Locale.US).contains("constraintlayout")) {
            if (centerConstraintLayoutParams(lp)) {
                changed = true;
            }
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                if (mlp.topMargin != mlp.bottomMargin) {
                    mlp.topMargin = 0;
                    mlp.bottomMargin = 0;
                    changed = true;
                }
            }
        }
        if (changed) {
            child.setLayoutParams(lp);
        }
    }

    private static boolean clInit;
    private static Field clTopToTop, clBotToBot, clTopToBot, clBotToTop, clBaseToBase, clVertBias;

    private static boolean centerConstraintLayoutParams(ViewGroup.LayoutParams lp) {
        try {
            if (!clInit) {
                clInit = true;
                Class<?> c = lp.getClass();
                clTopToTop = c.getField("topToTop");
                clBotToBot = c.getField("bottomToBottom");
                clTopToBot = c.getField("topToBottom");
                clBotToTop = c.getField("bottomToTop");
                clBaseToBase = c.getField("baselineToBaseline");
                clVertBias = c.getField("verticalBias");
            }
            if (clTopToTop == null || clBotToBot == null) return false;
            boolean changed = false;
            if (clTopToTop.getInt(lp) != 0) { clTopToTop.setInt(lp, 0); changed = true; }
            if (clBotToBot.getInt(lp) != 0) { clBotToBot.setInt(lp, 0); changed = true; }
            if (clTopToBot != null && clTopToBot.getInt(lp) != -1) { clTopToBot.setInt(lp, -1); changed = true; }
            if (clBotToTop != null && clBotToTop.getInt(lp) != -1) { clBotToTop.setInt(lp, -1); changed = true; }
            if (clBaseToBase != null && clBaseToBase.getInt(lp) != -1) { clBaseToBase.setInt(lp, -1); changed = true; }
            if (clVertBias != null && Math.abs(clVertBias.getFloat(lp) - 0.5f) > 0.01f) {
                clVertBias.setFloat(lp, 0.5f);
                changed = true;
            }
            return changed;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static View findLeadingIcon(ViewGroup row, float unit, int depth) {
        int[] rowLoc = new int[2];
        row.getLocationOnScreen(rowLoc);
        int maxScreenX = rowLoc[0] + Math.min(Math.round(64f * unit), row.getWidth() / 3);
        return findLeadingIconAt(row, unit, maxScreenX, 0);
    }

    private static View findLeadingIconAt(ViewGroup g, float unit, int maxScreenX, int depth) {
        if (depth > 6) return null;
        int maxSize = Math.round(46f * unit);
        int minSize = Math.round(14f * unit);
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            if (c instanceof ImageView) {
                int w = c.getWidth(), h = c.getHeight();
                if (w >= minSize && h >= minSize && w <= maxSize && h <= maxSize) {
                    int[] loc = new int[2];
                    c.getLocationOnScreen(loc);
                    if (loc[0] <= maxScreenX) {
                        return c;
                    }
                }
            } else if (c instanceof ViewGroup) {
                View found = findLeadingIconAt((ViewGroup) c, unit, maxScreenX, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void styleLeadingIcon(View icon, ProfileM3.Roles r, int index, float unit) {
        int[] pair = badgeColors(r, index);
        int fill = pair[0];
        int ink = pair[1];
        int sig = fill ^ (ink << 1) ^ (colorfulIcons() ? 1 : 0);
        Object prev = icon.getTag(ICON_TAG);
        if (prev instanceof Integer && ((Integer) prev) == sig) return;
        icon.setTag(ICON_TAG, sig);

        // Expand tight 24dp icon views to a roomy 38dp badge with 8dp inner padding so the glyph never clips
        int badgePx = Math.round(38f * unit);
        ViewGroup.LayoutParams lp = icon.getLayoutParams();
        if (lp != null && (lp.width > 0 && lp.width < badgePx || lp.height > 0 && lp.height < badgePx)) {
            lp.width = badgePx;
            lp.height = badgePx;
            icon.setLayoutParams(lp);
        }
        int pad = Math.round(8f * unit);
        icon.setPadding(pad, pad, pad, pad);
        icon.setBackground(new IconBadgeDrawable(fill, index, colorfulIcons()));
        if (icon instanceof ImageView) {
            ImageView iv = (ImageView) icon;
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setColorFilter(ink, PorterDuff.Mode.SRC_IN);
        }
    }

    private static void styleSwitch(View sw, ProfileM3.Roles r, float unit) {
        if (Build.VERSION.SDK_INT < 23 || !(sw instanceof Checkable)) return;
        int sig = r.primary ^ r.onPrimary ^ r.surfaceHighest ^ r.outline ^ r.container;
        Object prev = sw.getTag(SWITCH_TAG);
        if (prev instanceof Integer && ((Integer) prev) == sig && sw.getForeground() instanceof M3SwitchOverlayDrawable) {
            sw.invalidate();
            return;
        }
        sw.setTag(SWITCH_TAG, sig);
        // Determine the actual card background behind the switch so the overlay blends seamlessly
        int backdrop = r.container;
        Object p = sw.getParent();
        for (int i = 0; i < 4 && p instanceof View; i++) {
            Drawable bg = ((View) p).getBackground();
            if (bg instanceof ColorDrawable && Color.alpha(((ColorDrawable) bg).getColor()) > 200) {
                backdrop = ((ColorDrawable) bg).getColor();
                break;
            }
            p = ((View) p).getParent();
        }
        sw.setForeground(new M3SwitchOverlayDrawable((Checkable) sw, backdrop, r, unit));
        sw.invalidate();
    }

    // ------------------------------------------------------------- drawables

    private static final class ModularRowDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF box = new RectF();
        private final float[] radii;
        private final int hInset, vInset;

        ModularRowDrawable(int colour, float topR, float botR, int hInset, int vInset) {
            this.hInset = hInset;
            this.vInset = vInset;
            this.radii = new float[] {topR, topR, topR, topR, botR, botR, botR, botR};
            paint.setColor(colour);
        }

        Path currentPath(Rect b) {
            box.set(b.left + hInset, b.top + vInset, b.right - hInset, b.bottom - vInset);
            path.rewind();
            if (box.width() > 0 && box.height() > 0) {
                path.addRoundRect(box, radii, Path.Direction.CW);
            }
            return path;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            Path p = currentPath(b);
            if (box.width() <= 0 || box.height() <= 0) return;
            canvas.drawPath(p, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class ClippedModularRipple extends RippleDrawable {
        private final ModularRowDrawable content;

        ClippedModularRipple(ColorStateList color, ModularRowDrawable content, Drawable mask) {
            super(color, content, mask);
            this.content = content;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            int save = canvas.save();
            canvas.clipPath(content.currentPath(b));
            super.draw(canvas);
            canvas.restoreToCount(save);
        }
    }

    private static final class IconBadgeDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final int shapeKind;
        private final boolean circle;

        IconBadgeDrawable(int fill, int index, boolean circle) {
            this.shapeKind = Math.abs(index) % Expressive.KINDS;
            this.circle = circle;
            paint.setColor(fill);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float radius = Math.min(b.width(), b.height()) / 2f;
            if (circle) {
                canvas.drawCircle(cx, cy, radius, paint);
            } else {
                Expressive.shape(path, shapeKind, cx, cy, radius, 1f, 0f);
                canvas.drawPath(path, paint);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Opaque Material 3 52x32 switch drawn as a foreground overlay over any TikTok Checkable switch
     * (obfuscated TuxSwitch, SwitchCompat, Switch), preserving 100% of native click/accessibility handling.
     */
    private static final class M3SwitchOverlayDrawable extends Drawable {
        private final WeakReference<Checkable> host;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int backdrop, trackOn, thumbOn, trackOff, outlineOff;
        private final float unit;

        M3SwitchOverlayDrawable(Checkable btn, int backdrop, ProfileM3.Roles r, float unit) {
            this.host = new WeakReference<>(btn);
            this.backdrop = backdrop;
            this.trackOn = r.primary;
            this.thumbOn = r.onPrimary;
            this.trackOff = r.surfaceHighest;
            this.outlineOff = r.outline;
            this.unit = unit;
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            invalidateSelf();
            return true;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            Checkable btn = host.get();
            boolean on = btn != null && btn.isChecked();

            // Cover TikTok's native switch cleanly with the card color
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(backdrop | 0xFF000000);
            canvas.drawRect(b, paint);

            float swW = Math.min(b.width(), 52f * unit);
            float swH = Math.min(b.height(), 32f * unit);
            float left = b.exactCenterX() - swW / 2f;
            float top = b.exactCenterY() - swH / 2f;
            float right = left + swW;
            float bottom = top + swH;
            float cy = (top + bottom) / 2f;
            float r = swH / 2f;

            paint.setStyle(Paint.Style.FILL);
            paint.setColor((on ? trackOn : trackOff) | 0xFF000000);
            canvas.drawRoundRect(left, top, right, bottom, r, r, paint);
            if (!on) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2f * unit);
                paint.setColor(outlineOff | 0xFF000000);
                canvas.drawRoundRect(left + unit, top + unit, right - unit, bottom - unit, r - unit, r - unit, paint);
            }
            float thumbR = on ? (r * 0.75f) : (r * 0.50f);
            float cx = on ? (right - r) : (left + r);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((on ? thumbOn : outlineOff) | 0xFF000000);
            canvas.drawCircle(cx, cy, thumbR, paint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    // ------------------------------------------------------------- Jetpack Compose Settings M3 hooks
    // Called from bytecode hooks in LX/0LNL; (settings cell) and LX/0LNX; (section headers).

    private static boolean composeInit;
    private static Object composeModifierCompanion;
    private static Method composePaddingM;      // LX/0LUq;->LJIIL(LX/0M8X;FFFFI)LX/0M8X
    private static Method composeWidthM;        // Landroidx/compose/foundation/layout/c;->LJIJI(LX/0M8X;F)LX/0M8X
    private static Method composeHeightM;       // Landroidx/compose/foundation/layout/c;->LJII(LX/0M8X;F)LX/0M8X
    private static Method composeRoundedShapeM; // LX/0L89;->LIZJ(FFFF)LX/0LUe
    private static Method composeBackgroundM;   // LX/0LEP;->LIZIZ(LX/0M8X;JLX/0LVX;)LX/0M8X
    private static Object composeCircleShape;   // RoundedCornerShape(19.dp)
    private static long composeColorUnspecified = 0x10L;

    private static void initComposeHooks() {
        if (composeInit) return;
        composeInit = true;
        try {
            Class<?> modCls = Class.forName("X.00AG");
            composeModifierCompanion = modCls.getField("LIZ").get(null);
            Class<?> shapeIface = Class.forName("X.01OJ");
            Class<?> padCls = Class.forName("X.008V");
            composePaddingM = padCls.getMethod("LJIIL", modCls, float.class, float.class, float.class, float.class, int.class);
            Class<?> sizeCls = Class.forName("androidx.compose.foundation.layout.v");
            composeWidthM = sizeCls.getMethod("LJIJI", modCls, float.class);
            composeHeightM = sizeCls.getMethod("LJII", modCls, float.class);
            Class<?> rcsCls = Class.forName("X.01Ix");
            composeRoundedShapeM = rcsCls.getMethod("LIZJ", float.class, float.class, float.class, float.class);
            composeCircleShape = composeRoundedShapeM.invoke(null, 19f, 19f, 19f, 19f);
            Class<?> bgCls = Class.forName("X.00gG");
            composeBackgroundM = bgCls.getMethod("LIZIZ", modCls, long.class, shapeIface);
            try {
                Class<?> colorCls = Class.forName("X.0Lfb");
                composeColorUnspecified = colorCls.getField("LJIIJJI").getLong(null);
            } catch (Throwable ignored) {
            }
        } catch (Throwable error) {
            Diary.note("compose settings M3 init failed: " + error);
        }
    }

    private static long toComposeColor(int argb) {
        return ((long) argb) << 32;
    }

    private static ProfileM3.Roles currentRoles() {
        return ProfileM3.rolesFor(Themes.isDark() ? 0xFF000000 : 0xFFFFFFFF);
    }

    private static int composeBadgeIndex(Object titleObj) {
        String s = titleObj == null ? "" : titleObj.toString();
        return 1 + (Math.abs(s.hashCode()) % PASTEL_PAIRS.length);
    }

    /** MD3 Expressive segmented corners: 22dp outer (first/last), 6dp inner. */
    public static float composeCornerDp(float orig) {
        if (!isEnabled()) return orig;
        return orig > 0.5f ? 22f : 6f;
    }

    /** Monet surfaceContainer fill for every Compose settings card. */
    public static long composeCardColor(long orig) {
        if (!isEnabled()) return orig;
        try {
            return toComposeColor(currentRoles().container);
        } catch (Throwable ignored) {
            return orig;
        }
    }

    /** Monet primary press overlay (alpha 0x36) for Compose Tux press indication (LX/0LWG). */
    public static long composePressColor(long orig) {
        if (!isEnabled()) return orig;
        try {
            ProfileM3.Roles r = currentRoles();
            return toComposeColor((r.primary & 0x00FFFFFF) | 0x36000000);
        } catch (Throwable ignored) {
            return orig;
        }
    }

    /** Adds 1.5dp top & bottom gap outside each row card background (3dp gap between rows). */
    public static Object composeCardOuterModifier(Object baseMod) {
        if (!isEnabled() || baseMod == null) return baseMod;
        try {
            initComposeHooks();
            if (composePaddingM == null) return baseMod;
            return composePaddingM.invoke(null, baseMod, 0f, 1.5f, 0f, 1.5f, 5);
        } catch (Throwable ignored) {
            return baseMod;
        }
    }

    /** Replaces small monochrome icon modifier with a 38dp pastel circular badge + 8dp inner padding. */
    public static Object composeIconModifier(Object origMod, Object titleObj) {
        if (!isEnabled()) return origMod;
        try {
            initComposeHooks();
            if (composeModifierCompanion == null || composeWidthM == null || composeHeightM == null
                    || composeBackgroundM == null || composePaddingM == null || composeCircleShape == null) {
                return origMod;
            }
            ProfileM3.Roles r = currentRoles();
            int[] pair = badgeColors(r, composeBadgeIndex(titleObj));
            long fill = toComposeColor(pair[0]);
            Object mod = composeModifierCompanion;
            mod = composeWidthM.invoke(null, mod, 38f);
            mod = composeHeightM.invoke(null, mod, 38f);
            mod = composeBackgroundM.invoke(null, mod, fill, composeCircleShape);
            mod = composePaddingM.invoke(null, mod, 8f, 8f, 8f, 8f, 0);
            return mod;
        } catch (Throwable ignored) {
            return origMod;
        }
    }

    private static boolean tuxTintInit;
    private static Method tuxSetTintM;

    private static void forcePainterOpaqueInk(Object painter, int ink) {
        if (painter == null) return;
        try {
            Drawable dr = null;
            for (Class<?> c = painter.getClass(); c != null && c != Object.class && dr == null; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Drawable.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Object v = f.get(painter);
                        if (v instanceof Drawable) {
                            dr = (Drawable) v;
                            break;
                        }
                    }
                }
            }
            if (dr == null) return;
            dr.setAlpha(255);
            if ("com.bytedance.tux.drawable.TuxIconDrawable".equals(dr.getClass().getName())) {
                if (!tuxTintInit) {
                    tuxTintInit = true;
                    try {
                        tuxSetTintM = dr.getClass().getMethod("LJFF", int.class);
                    } catch (Throwable ignored) {
                    }
                }
                if (tuxSetTintM != null) {
                    tuxSetTintM.invoke(dr, ink);
                    dr.setAlpha(255);
                    return;
                }
            }
            dr.setColorFilter(ink, PorterDuff.Mode.SRC_IN);
        } catch (Throwable ignored) {
        }
    }

    /** Deep saturated dark icon ink matching the pastel circular badge. */
    public static long composeIconTint(Object painter, Object titleObj) {
        if (!isEnabled()) {
            initComposeHooks();
            return composeColorUnspecified;
        }
        try {
            ProfileM3.Roles r = currentRoles();
            int[] pair = badgeColors(r, composeBadgeIndex(titleObj));
            forcePainterOpaqueInk(painter, pair[1]);
            return toComposeColor(pair[1]);
        } catch (Throwable ignored) {
            return composeColorUnspecified;
        }
    }

    public static long composeIconTint(Object titleObj) {
        return composeIconTint(null, titleObj);
    }

    /** Monet primary color for Compose settings section headers ("Активность", "Аккаунт", etc.). */
    public static long composeHeaderColor(long orig) {
        if (!isEnabled()) return orig;
        try {
            ProfileM3.Roles r = currentRoles();
            return toComposeColor(NavBar.readable(r.primary, r.ground, r.ink, 4.5f));
        } catch (Throwable ignored) {
            return orig;
        }
    }
}
