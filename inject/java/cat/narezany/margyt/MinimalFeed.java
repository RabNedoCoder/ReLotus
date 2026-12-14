package cat.narezany.margyt;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * Minimalist feed mode: hides the entire right-side rail (avatar, like, comment, favorite, share,
 * music cover), top feed bar, and normal bottom navigation bar on the feed, replacing them with a
 * compact Monet-themed bottom capsule (Back button + Like, Comments, Share, Author avatar).
 *
 * Tapping the Back button reveals the normal bottom navigation bar and switches to the user's
 * Profile tab; returning to the Home/Feed tab brings back the minimal capsule.
 */
final class MinimalFeed {

    private MinimalFeed() {}

    static final String KEY = "minimal_feed";

    private static final int OVERLAY_TAG = 0x4D696E01;
    private static final int HIDDEN_TAG = 0x4D696E02;
    private static final int HIDDEN_NAV_TAG = 0x4D696E03;

    // Clean Material Symbols rounded paths (960x960, top at -960)
    private static final String BACK_PATH =
            "M560-240 320-480l240-240 56 56-184 184 184 184-56 56Z";
    private static final String HEART_OFF =
            "M480-120l-58-52q-101-91-167-157T150-447.5Q111-500 95.5-544T80-634q0-94 63-157t157-63q52 0 99 22t81 62q34-40 81-62t99-22q94 0 157 63t63 157q0 46-15.5 90T810-447.5Q771-395 705-329T538-172l-58 52Zm0-108q96-86 158-147.5t98-107q36-45.5 50-81t14-70.5q0-60-40-100t-100-40q-47 0-87 26.5T518-680h-76q-15-41-55-67.5T300-774q-60 0-100 40t-40 100q0 35 14 70.5t50 81q36 45.5 98 107T480-228Z";
    private static final String HEART_ON =
            "M480-120l-58-52q-101-91-167-157T150-447.5Q111-500 95.5-544T80-634q0-94 63-157t157-63q52 0 99 22t81 62q34-40 81-62t99-22q94 0 157 63t63 157q0 46-15.5 90T810-447.5Q771-395 705-329T538-172l-58 52Z";
    // Clean rounded speech-bubble comment icon (chat_bubble outline)
    private static final String COMMENT_PATH =
            "M80-80v-720q0-33 23.5-56.5T160-880h640q33 0 56.5 23.5T880-800v480q0 33-23.5 56.5T800-240H240L80-80Zm126-240h594v-480H160v525l46-45Zm-46 0v-480 480Z";
    private static final String SHARE_PATH =
            "M680-80q-50 0-85-35t-35-85q0-6 3-28L282-392q-16 15-37 23.5t-45 8.5q-50 0-85-35t-35-85q0-50 35-85t85-35q24 0 45 8.5t37 23.5l281-164q-2-7-2.5-13.5T560-760q0-50 35-85t85-35q50 0 85 35t35 85q0 50-35 85t-85 35q-24 0-45-8.5T598-672L317-508q2 7 2.5 13.5t.5 14.5q0 8-.5 14.5T317-452l281 164q16-15 37-23.5t45-8.5q50 0 85 35t35 85q0 50-35 85t-85 35Z";
    private static final String PERSON_PATH =
            "M480-480q-66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47ZM160-160v-112q0-34 17.5-62.5T224-378q62-31 126-46.5T480-440q66 0 130 15.5T736-378q29 15 46.5 43.5T800-272v112H160Z";

    private static volatile Boolean cachedEnabled;

    private static SharedPreferences prefs() {
        Context ctx = Margy.context();
        return ctx == null ? null : ctx.getSharedPreferences(Margy.PREFS, Context.MODE_PRIVATE);
    }

    static boolean isEnabled() {
        if (Version.LITE) return false;
        Boolean c = cachedEnabled;
        if (c != null) return c;
        SharedPreferences p = prefs();
        boolean v = p != null && p.getBoolean(KEY, false);
        cachedEnabled = v;
        return v;
    }

    static void setEnabled(boolean on) {
        cachedEnabled = on;
        SharedPreferences p = prefs();
        if (p != null) p.edit().putBoolean(KEY, on).apply();
        FeedHide.reloadSettings();
        synchronized (ATTACHED) {
            for (Controller ctrl : ATTACHED.values()) {
                if (ctrl != null) ctrl.refreshSoon();
            }
        }
    }

    private static final WeakHashMap<View, Controller> ATTACHED = new WeakHashMap<>();

    static void attach(Activity activity) {
        if (activity == null) return;
        String lower = activity.getClass().getName().toLowerCase(Locale.US);
        if (!lower.contains("mainactivity") && !lower.endsWith(".main")) return;
        try {
            View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (decor == null || ATTACHED.containsKey(decor)) return;
            Controller ctrl = new Controller(activity, decor);
            ATTACHED.put(decor, ctrl);
            decor.getViewTreeObserver().addOnPreDrawListener(ctrl);
        } catch (Throwable error) {
            Diary.detail("minimal feed: attach: " + error);
        }
    }

    private static final class Controller implements ViewTreeObserver.OnPreDrawListener {
        private final WeakReference<Activity> host;
        private final WeakReference<View> decorRef;
        private WeakReference<ViewGroup> navBarRef = new WeakReference<>(null);
        private final List<WeakReference<View>> hiddenRailViews = new ArrayList<>();
        private WeakReference<View> lastLikeSlot = new WeakReference<>(null);
        private WeakReference<View> lastAuthorView = new WeakReference<>(null);

        private int captionHostId = -1;
        private int followColId = -1;
        private int coverBtnId = -1;

        private LinearLayout barRoot;
        private ImageView backBtn;
        private LinearLayout pill;
        private ImageView likeBtn;
        private ImageView commentBtn;
        private ImageView shareBtn;
        private FrameLayout avatarSlot;
        private ImageView avatarImg;

        private boolean navExpanded = false;
        private boolean wasOnFeed = true;
        private int lastThemeSig = 0;
        private boolean lastLikedState = false;
        private boolean avatarFallbackShown = false;
        private int lastBottomMargin = -1;
        private long lastTick = 0L;

        Controller(Activity activity, View decor) {
            this.host = new WeakReference<>(activity);
            this.decorRef = new WeakReference<>(decor);
        }

        private void resolveIds(Context ctx) {
            if (captionHostId != -1) return;
            String pack = ctx.getPackageName();
            captionHostId = ctx.getResources().getIdentifier("bqx", "id", pack);
            followColId = ctx.getResources().getIdentifier("i_a", "id", pack);
            coverBtnId = ctx.getResources().getIdentifier("pnm", "id", pack);
        }

        void refreshSoon() {
            lastTick = 0L;
            View decor = decorRef.get();
            if (decor != null) {
                decor.post(() -> {
                    if (!isEnabled()) restoreAll();
                    decor.invalidate();
                });
            }
        }

        private void enforceHiddenRail() {
            for (int i = hiddenRailViews.size() - 1; i >= 0; i--) {
                View v = hiddenRailViews.get(i).get();
                if (v == null) {
                    hiddenRailViews.remove(i);
                } else if (Boolean.TRUE.equals(v.getTag(HIDDEN_TAG))) {
                    if (v.getAlpha() != 0f) v.setAlpha(0f);
                    if (v.getTranslationX() < 3000f) v.setTranslationX(4000f);
                }
            }
        }

        @Override
        public boolean onPreDraw() {
            Activity act = host.get();
            View decor = decorRef.get();
            if (act == null || decor == null || act.isFinishing() || act.isDestroyed()) {
                if (decor != null) {
                    ViewTreeObserver vto = decor.getViewTreeObserver();
                    if (vto != null && vto.isAlive()) vto.removeOnPreDrawListener(this);
                }
                return true;
            }
            // Enforce zero-flicker nav bar & right rail hiding every frame (prevents flash on 2x speed hold / restyle)
            if (isEnabled() && wasOnFeed) {
                if (!navExpanded) hideNavBar(navBarRef.get());
                enforceHiddenRail();
            }
            long now = SystemClock.uptimeMillis();
            if (now - lastTick < 120L) return true;
            lastTick = now;

            try {
                if (!isEnabled()) {
                    restoreAll();
                    return true;
                }
                resolveIds(act);

                ViewGroup navBar = getNavBar(decor);
                View activeLikeCheck = FeedRail.activeSlot(0);
                View activePageCheck = findActivePage(activeLikeCheck);
                boolean pageVisible = isPageOnScreen(activePageCheck, decor);
                boolean onFeed = isHomeSelected(navBar) && pageVisible && !isOverlayScreenOpen(decor);

                if (onFeed && !wasOnFeed) {
                    navExpanded = false;
                }
                wasOnFeed = onFeed;

                View activeLike = FeedRail.activeSlot(0);
                if (onFeed && navExpanded && activeLike != null) {
                    View prev = lastLikeSlot.get();
                    if (prev != null && prev != activeLike) {
                        navExpanded = false;
                    }
                }
                if (activeLike != null) {
                    lastLikeSlot = new WeakReference<>(activeLike);
                }

                if (!onFeed) {
                    restoreNavBar(navBar);
                    restoreHiddenRail();
                    hideOverlay();
                    return true;
                }

                // Hide ALL right-side rail items (avatar, like, comment, fav, share, music cover)
                View page = findActivePage(activeLike);
                hideRightRail(page);

                if (navExpanded) {
                    restoreNavBar(navBar);
                    hideOverlay();
                } else {
                    hideNavBar(navBar);
                    ensureOverlay(act, decor);
                    updateOverlay(decor, activeLike, page);
                }
            } catch (Throwable error) {
                Diary.detail("minimal feed: tick: " + error);
            }
            return true;
        }

        private void restoreAll() {
            restoreNavBar(navBarRef.get());
            restoreHiddenRail();
            hideOverlay();
            navExpanded = false;
        }

        private View findActivePage(View activeSlot) {
            View anchor = activeSlot;
            if (anchor == null) anchor = FeedRail.activeSlot(1);
            if (anchor == null) anchor = FeedRail.activeSlot(3);
            if (anchor == null || captionHostId == 0) return null;
            Object up = anchor.getParent();
            for (int i = 0; i < 12 && up instanceof View; i++) {
                View cand = (View) up;
                if (cand.findViewById(captionHostId) != null) return cand;
                up = cand.getParent();
            }
            return null;
        }

        private void hideRightRail(View page) {
            // Hide all 4 FeedRail slots (Like, Comment, Favorite, Share)
            for (int k = 0; k < 4; k++) {
                markInvisible(FeedRail.activeSlot(k));
            }
            // Also hide the author avatar column ("i_a") and music cover ("pnm") on the active page
            if (page != null) {
                if (followColId != 0) markInvisible(page.findViewById(followColId));
                if (coverBtnId != 0) markInvisible(page.findViewById(coverBtnId));
            }
            // Also hide FeedRail's registered active avatar view if separate
            markInvisible(FeedRail.activeAvatar());
        }

        private void markInvisible(View v) {
            if (v == null) return;
            if (!Boolean.TRUE.equals(v.getTag(HIDDEN_TAG))) {
                v.setTag(HIDDEN_TAG, Boolean.TRUE);
                hiddenRailViews.add(new WeakReference<>(v));
            }
            // Keep View.VISIBLE so TikTok's isShown() click guards still pass; hide via alpha + offscreen shift
            if (v.getAlpha() != 0f) v.setAlpha(0f);
            if (v.getTranslationX() < 3000f) v.setTranslationX(4000f);
        }

        private void restoreHiddenRail() {
            for (WeakReference<View> ref : hiddenRailViews) {
                View v = ref.get();
                if (v != null && Boolean.TRUE.equals(v.getTag(HIDDEN_TAG))) {
                    v.setTag(HIDDEN_TAG, null);
                    v.setAlpha(1f);
                    v.setTranslationX(0f);
                }
            }
            hiddenRailViews.clear();
        }

        private ViewGroup getNavBar(View decor) {
            ViewGroup cached = navBarRef.get();
            if (cached != null && cached.isAttachedToWindow()) return cached;
            ViewGroup found = findBottomBar(decor, decor, 0);
            if (found != null) navBarRef = new WeakReference<>(found);
            return found;
        }

        private void hideNavBar(ViewGroup bar) {
            if (bar == null) return;
            View target = bar;
            if (bar.getParent() instanceof ViewGroup) {
                ViewGroup p = (ViewGroup) bar.getParent();
                if (p.getHeight() > 0 && p.getHeight() <= bar.getHeight() + Math.round(48f * bar.getResources().getDisplayMetrics().density)) {
                    target = p;
                }
            }
            if (target.getVisibility() != View.GONE || target.getAlpha() != 0f) {
                target.setTag(HIDDEN_NAV_TAG, Boolean.TRUE);
                target.setVisibility(View.GONE);
                target.setAlpha(0f);
            }
            if (bar != target && (bar.getVisibility() != View.GONE || bar.getAlpha() != 0f)) {
                bar.setTag(HIDDEN_NAV_TAG, Boolean.TRUE);
                bar.setVisibility(View.GONE);
                bar.setAlpha(0f);
            }
        }

        private void restoreNavBar(ViewGroup bar) {
            if (bar == null) return;
            if (Boolean.TRUE.equals(bar.getTag(HIDDEN_NAV_TAG))) {
                bar.setTag(HIDDEN_NAV_TAG, null);
                bar.setVisibility(View.VISIBLE);
                bar.setAlpha(1f);
            }
            if (bar.getParent() instanceof View) {
                View p = (View) bar.getParent();
                if (Boolean.TRUE.equals(p.getTag(HIDDEN_NAV_TAG))) {
                    p.setTag(HIDDEN_NAV_TAG, null);
                    p.setVisibility(View.VISIBLE);
                    p.setAlpha(1f);
                }
            }
        }

        private void clickProfileTab(ViewGroup bar) {
            if (bar == null) return;
            // Profile tab is the last visible clickable tab in the bottom bar
            View profileTab = null;
            for (int i = bar.getChildCount() - 1; i >= 0; i--) {
                View c = bar.getChildAt(i);
                if (c.getVisibility() == View.VISIBLE && c.isClickable()) {
                    profileTab = c;
                    break;
                }
            }
            if (profileTab != null) {
                final View target = profileTab;
                bar.post(() -> target.performClick());
            }
        }

        private void hideOverlay() {
            if (barRoot != null && barRoot.getVisibility() != View.GONE) {
                barRoot.setVisibility(View.GONE);
            }
        }

        private void ensureOverlay(Activity act, View decor) {
            if (barRoot != null && barRoot.isAttachedToWindow()) {
                if (barRoot.getVisibility() != View.VISIBLE) {
                    barRoot.setVisibility(View.VISIBLE);
                }
                return;
            }
            View content = decor.findViewById(android.R.id.content);
            if (!(content instanceof FrameLayout)) return;
            FrameLayout hostFrame = (FrameLayout) content;

            for (int i = hostFrame.getChildCount() - 1; i >= 0; i--) {
                if (Boolean.TRUE.equals(hostFrame.getChildAt(i).getTag(OVERLAY_TAG))) {
                    hostFrame.removeViewAt(i);
                }
            }

            Context ctx = act;
            float u = ctx.getResources().getDisplayMetrics().density;

            barRoot = new LinearLayout(ctx);
            barRoot.setTag(OVERLAY_TAG, Boolean.TRUE);
            barRoot.setOrientation(LinearLayout.HORIZONTAL);
            barRoot.setGravity(Gravity.CENTER_VERTICAL);
            barRoot.setClipChildren(false);
            barRoot.setClipToPadding(false);

            // 1) Left circular Back button (<) -> restores normal bottom nav AND switches to Profile tab
            backBtn = new ImageView(ctx);
            backBtn.setScaleType(ImageView.ScaleType.CENTER);
            backBtn.setContentDescription(Local.of("В профиль и меню вкладок"));
            backBtn.setOnClickListener(v -> {
                navExpanded = true;
                hideOverlay();
                ViewGroup nb = navBarRef.get();
                restoreNavBar(nb);
                clickProfileTab(nb);
            });
            barRoot.addView(backBtn, new LinearLayout.LayoutParams(dp(u, 44f), dp(u, 44f)));

            // 2) Right Monet pill with Like, Comments, Share, Author Avatar
            pill = new LinearLayout(ctx);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setPadding(dp(u, 8f), 0, dp(u, 8f), 0);
            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(u, 44f));
            pillLp.leftMargin = dp(u, 8f);
            barRoot.addView(pill, pillLp);

            likeBtn = makeActionIcon(ctx, u, Local.of("Нравится"), v -> clickSlot(0));
            commentBtn = makeActionIcon(ctx, u, Local.of("Комментарии"), v -> clickSlot(1));
            shareBtn = makeActionIcon(ctx, u, Local.of("Поделиться"), v -> clickSlot(3));
            pill.addView(likeBtn);
            pill.addView(commentBtn);
            pill.addView(shareBtn);

            avatarSlot = new FrameLayout(ctx);
            avatarSlot.setClickable(true);
            avatarSlot.setContentDescription(Local.of("Профиль автора"));
            avatarSlot.setOnClickListener(v -> clickAuthor());
            pill.addView(avatarSlot, new LinearLayout.LayoutParams(dp(u, 46f), dp(u, 44f)));

            avatarImg = new ImageView(ctx);
            avatarImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            avatarImg.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setOval(0, 0, view.getWidth(), view.getHeight());
                }
            });
            avatarImg.setClipToOutline(true);
            avatarSlot.addView(avatarImg, new FrameLayout.LayoutParams(dp(u, 30f), dp(u, 30f), Gravity.CENTER));

            int bottomInset = getNavBarInset(decor, u);
            FrameLayout.LayoutParams rootLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            // Sit cleanly below the seekbar right above the gesture pill
            lastBottomMargin = Math.max(dp(u, 6f), bottomInset - dp(u, 2f));
            rootLp.bottomMargin = lastBottomMargin;
            hostFrame.addView(barRoot, rootLp);
            lastThemeSig = 0;
            avatarFallbackShown = false;
        }

        private void updateOverlay(View decor, View activeLike, View page) {
            if (barRoot == null) return;
            float u = decor.getResources().getDisplayMetrics().density;
            ProfileM3.Roles r = ProfileM3.rolesFor(Themes.isDark() ? 0xFF000000 : 0xFFFFFFFF);
            boolean liked = isSlotLiked(activeLike);
            int sig = r.high ^ (r.ink * 31) ^ (r.primary * 131);

            int nextBottomMargin = Math.max(dp(u, 6f), getNavBarInset(decor, u) - dp(u, 2f));
            if (nextBottomMargin != lastBottomMargin && barRoot.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                lastBottomMargin = nextBottomMargin;
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) barRoot.getLayoutParams();
                lp.bottomMargin = nextBottomMargin;
                barRoot.setLayoutParams(lp);
            }

            boolean themeChanged = sig != lastThemeSig;
            if (themeChanged) {
                lastThemeSig = sig;
                int surfaceCol = (r.high & 0x00FFFFFF) | 0xEC000000;
                backBtn.setBackground(pillDrawable(surfaceCol, r.ink, 22f * u));
                backBtn.setImageDrawable(new PathGlyph(BACK_PATH, dp(u, 21f), r.ink));

                pill.setBackground(pillDrawable(surfaceCol, r.ink, 22f * u));
                likeBtn.setBackground(iconRipple(r.ink));
                commentBtn.setBackground(iconRipple(r.ink));
                shareBtn.setBackground(iconRipple(r.ink));
                avatarSlot.setBackground(iconRipple(r.ink));
                commentBtn.setImageDrawable(new PathGlyph(COMMENT_PATH, dp(u, 20f), r.ink));
                shareBtn.setImageDrawable(new PathGlyph(SHARE_PATH, dp(u, 20f), r.ink));

                updateLikeGlyph(r, u, liked);
                lastLikedState = liked;
            } else if (liked != lastLikedState) {
                lastLikedState = liked;
                updateLikeGlyph(r, u, liked);
            }

            // Extract real author avatar from active page's followColumn ("i_a") or FeedRail.activeAvatar()
            View authorRoot = (page != null && followColId != 0) ? page.findViewById(followColId) : null;
            if (authorRoot == null) authorRoot = FeedRail.activeAvatar();
            ImageView authorImg = findBestAvatarImage(authorRoot, u, 0);
            lastAuthorView = new WeakReference<>(authorImg != null ? authorImg : authorRoot);

            Drawable avatarDrawable = authorImg != null ? authorImg.getDrawable() : null;
            if (avatarDrawable != null) {
                if (avatarImg.getDrawable() != avatarDrawable || avatarFallbackShown) {
                    avatarFallbackShown = false;
                    avatarImg.setColorFilter(null);
                    avatarImg.setBackground(null);
                    avatarImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    avatarImg.setImageDrawable(avatarDrawable);
                }
            } else if (!avatarFallbackShown || themeChanged) {
                avatarFallbackShown = true;
                GradientDrawable fb = new GradientDrawable();
                fb.setShape(GradientDrawable.OVAL);
                fb.setColor(r.secondary);
                avatarImg.setBackground(fb);
                avatarImg.setScaleType(ImageView.ScaleType.CENTER);
                avatarImg.setImageDrawable(new PathGlyph(PERSON_PATH, dp(u, 17f), r.onSecondary));
            }
        }

        private void updateLikeGlyph(ProfileM3.Roles r, float u, boolean liked) {
            if (likeBtn == null) return;
            likeBtn.setImageDrawable(new PathGlyph(
                    liked ? HEART_ON : HEART_OFF,
                    dp(u, 21f),
                    liked ? r.primary : r.ink));
        }

        private void clickSlot(int kind) {
            View slot = FeedRail.activeSlot(kind);
            if (slot == null) return;
            if (kind == 1) {
                Object comp = FeedRail.activeComponent(1);
                if (comp != null) {
                    try {
                        java.lang.reflect.Method cq = comp.getClass().getMethod(
                                "Cq", comp.getClass(), View.class, int.class, String.class, int.class);
                        cq.invoke(null, comp, slot, Integer.valueOf(1), null, Integer.valueOf(6));
                        return;
                    } catch (Throwable error) {
                        Diary.detail("minimal feed: VideoCommentAssem.Cq: " + error);
                    }
                }
            }
            boolean shifted = Boolean.TRUE.equals(slot.getTag(HIDDEN_TAG));
            if (shifted) slot.setTranslationX(0f);
            try {
                boolean handled = clickDeepest(slot);
                if (!handled) {
                    handled = slot.performClick();
                }
                if (!handled) {
                    dispatchTap(slot);
                }
            } finally {
                if (shifted) slot.setTranslationX(4000f);
            }
        }

        private void clickAuthor() {
            View av = lastAuthorView.get();
            if (av == null) return;
            View hiddenAncestor = findHiddenAncestor(av);
            if (hiddenAncestor != null) hiddenAncestor.setTranslationX(0f);
            try {
                if (!clickDeepest(av) && !av.performClick()) {
                    dispatchTap(av);
                }
            } finally {
                if (hiddenAncestor != null) hiddenAncestor.setTranslationX(4000f);
            }
        }

        private View findHiddenAncestor(View v) {
            View cur = v;
            for (int i = 0; i < 6 && cur != null; i++) {
                if (Boolean.TRUE.equals(cur.getTag(HIDDEN_TAG))) return cur;
                cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
            }
            return null;
        }
    }

    // ------------------------------------------------------------- helpers

    private static ImageView makeActionIcon(Context ctx, float u, String desc, View.OnClickListener click) {
        ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setContentDescription(desc);
        iv.setClickable(true);
        iv.setOnClickListener(click);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(u, 46f), dp(u, 44f)));
        return iv;
    }

    private static Drawable pillDrawable(int fill, int rippleInk, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(radiusPx);
        return new RippleDrawable(ColorStateList.valueOf((rippleInk & 0x00FFFFFF) | 0x26000000), gd, null);
    }

    private static Drawable iconRipple(int rippleInk) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(0xFFFFFFFF);
        return new RippleDrawable(ColorStateList.valueOf((rippleInk & 0x00FFFFFF) | 0x26000000), null, mask);
    }

    /**
     * Clicks the deepest clickable child inside a TikTok Assem slot first (where VideoCommentAssem
     * and VideoDiggAssem attach their real OnClickListeners), falling back to the outer container.
     */
    private static boolean clickDeepest(View v) {
        if (v == null) return false;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getVisibility() == View.GONE) continue;
                if (clickDeepest(c)) return true;
            }
        }
        if (v.isClickable() && v.hasOnClickListeners()) {
            return v.performClick();
        }
        return false;
    }

    private static void dispatchTap(View v) {
        if (v == null) return;
        long now = SystemClock.uptimeMillis();
        float cx = Math.max(1f, v.getWidth() / 2f);
        float cy = Math.max(1f, v.getHeight() / 2f);
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, cx, cy, 0);
        MotionEvent up = MotionEvent.obtain(now, now + 20L, MotionEvent.ACTION_UP, cx, cy, 0);
        try {
            v.dispatchTouchEvent(down);
            v.dispatchTouchEvent(up);
        } finally {
            down.recycle();
            up.recycle();
        }
    }

    /** Finds the largest ImageView with a real drawable inside TikTok's author avatar container. */
    private static ImageView findBestAvatarImage(View v, float u, int depth) {
        if (v == null || depth > 6) return null;
        ImageView best = null;
        int bestArea = 0;
        if (v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            int w = iv.getWidth(), h = iv.getHeight();
            if (iv.getDrawable() != null && w >= dp(u, 28f) && h >= dp(u, 28f)) {
                return iv;
            }
            return null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ImageView cand = findBestAvatarImage(g.getChildAt(i), u, depth + 1);
                if (cand != null) {
                    int area = cand.getWidth() * cand.getHeight();
                    if (area > bestArea) {
                        bestArea = area;
                        best = cand;
                    }
                }
            }
        }
        return best;
    }

    private static boolean isSlotLiked(View likeSlot) {
        if (likeSlot == null) return false;
        return checkLiked(likeSlot, 0);
    }

    private static boolean checkLiked(View v, int depth) {
        if (v == null || depth > 5) return false;
        if (v.isSelected()) return true;
        CharSequence desc = v.getContentDescription();
        if (desc != null) {
            String s = desc.toString().toLowerCase(Locale.ROOT);
            if (s.contains("unlike") || s.contains("liked") || s.contains("убрать лайк") || s.contains("нравится, выбрано")) {
                return true;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (checkLiked(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static ViewGroup findBottomBar(View view, View root, int depth) {
        if (!(view instanceof ViewGroup) || depth > 28) return null;
        ViewGroup group = (ViewGroup) view;
        if (isBottomBar(group, root)) return group;
        for (int i = 0; i < group.getChildCount(); i++) {
            ViewGroup found = findBottomBar(group.getChildAt(i), root, depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean isBottomBar(ViewGroup group, View root) {
        int wide = group.getWidth(), tall = group.getHeight();
        if (tall <= 0 || wide < root.getWidth() * 0.9f || tall > root.getHeight() * 0.15f) return false;
        int[] at = new int[2], origin = new int[2];
        group.getLocationOnScreen(at);
        root.getLocationOnScreen(origin);
        if (at[1] - origin[1] < root.getHeight() * 0.78f) return false;
        int tabs = 0, selected = 0, width = -1;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (!(child instanceof ViewGroup) || !child.isClickable()) return false;
            if (width < 0) width = child.getWidth();
            else if (Math.abs(child.getWidth() - width) > 4) return false;
            tabs++;
            if (child.isSelected()) selected++;
        }
        return tabs >= 3 && tabs <= 6 && selected == 1 && width > 0;
    }

    private static boolean isHomeSelected(ViewGroup navBar) {
        if (navBar == null) return false;
        for (int i = 0; i < navBar.getChildCount(); i++) {
            View child = navBar.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            return child.isSelected();
        }
        return false;
    }

    private static boolean isOverlayScreenOpen(View decor) {
        int chatId = decor.getResources().getIdentifier("dy_", "id", decor.getContext().getPackageName());
        if (chatId != 0) {
            View chat = decor.findViewById(chatId);
            if (chat != null && chat.isShown()) return true;
        }
        // Hide minimal capsule whenever Comments sheet ("Добавить комментарий") or 2x speed lock pill is on screen
        android.util.DisplayMetrics dm = decor.getResources().getDisplayMetrics();
        int screenW = dm.widthPixels;
        int screenH = dm.heightPixels;
        if (hasTopDialogWindow(decor, screenW, screenH)) return true;
        if (hasMultiColumnGrid(decor, screenW, screenH, dm.density, 0)) return true;
        return hasBottomOverlayText(decor, screenH, 0);
    }

    private static boolean hasTopDialogWindow(View mainDecor, int screenW, int screenH) {
        try {
            Class<?> global = Class.forName("android.view.WindowManagerGlobal");
            Object manager = global.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field views = global.getDeclaredField("mViews");
            views.setAccessible(true);
            Object held = views.get(manager);
            if (held instanceof java.util.List) {
                java.util.List<?> list = (java.util.List<?>) held;
                for (int i = list.size() - 1; i >= 0; i--) {
                    Object o = list.get(i);
                    if (!(o instanceof View)) continue;
                    View w = (View) o;
                    if (w == mainDecor || w.getVisibility() != View.VISIBLE || w.getAlpha() <= 0.05f) continue;
                    if (w.getWidth() >= screenW * 0.40f && w.getHeight() >= screenH * 0.30f) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isPageOnScreen(View page, View decor) {
        if (page == null) return true;
        if (!page.isShown() || page.getWidth() <= 0) return false;
        int screenW = decor.getResources().getDisplayMetrics().widthPixels;
        int[] loc = new int[2];
        page.getLocationOnScreen(loc);
        return Math.abs(loc[0]) < screenW * 0.35f;
    }

    private static boolean hasMultiColumnGrid(View v, int screenW, int screenH, float density, int depth) {
        if (v == null || depth > 14 || v.getVisibility() != View.VISIBLE) return false;
        if (Boolean.TRUE.equals(v.getTag(OVERLAY_TAG))) return false;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            int count = g.getChildCount();
            if (count >= 2 && g.getWidth() >= screenW * 0.80f && g.getHeight() >= screenH * 0.40f) {
                String cn = g.getClass().getName().toLowerCase(Locale.US);
                if (cn.contains("recycler") || cn.contains("grid")) {
                    boolean hasLeftCol = false;
                    boolean hasRightCol = false;
                    int minCardH = Math.round(60f * density);
                    for (int i = 0; i < count && i < 12; i++) {
                        View c = g.getChildAt(i);
                        if (c.getVisibility() != View.VISIBLE) continue;
                        int cw = c.getWidth();
                        int ch = c.getHeight();
                        if (cw > 0 && cw < screenW * 0.58f && ch >= minCardH) {
                            int cx = c.getLeft();
                            if (cx < screenW * 0.25f) hasLeftCol = true;
                            else if (cx > screenW * 0.35f) hasRightCol = true;
                            if (hasLeftCol && hasRightCol) return true;
                        }
                    }
                }
            }
            for (int i = 0; i < count; i++) {
                if (hasMultiColumnGrid(g.getChildAt(i), screenW, screenH, density, depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean hasBottomOverlayText(View v, int screenH, int depth) {
        if (v == null || depth > 24 || v.getVisibility() != View.VISIBLE) return false;
        if (Boolean.TRUE.equals(v.getTag(OVERLAY_TAG))) return false;
        if (v instanceof android.widget.EditText) {
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            if (loc[1] >= screenH * 0.55f && loc[1] < screenH) return true;
        }
        if (v instanceof android.widget.TextView) {
            android.widget.TextView tv = (android.widget.TextView) v;
            CharSequence txt = tv.getText();
            CharSequence hint = tv.getHint();
            if (matchesOverlayKeyword(txt) || matchesOverlayKeyword(hint)) {
                int[] loc = new int[2];
                tv.getLocationOnScreen(loc);
                if (loc[1] >= screenH * 0.30f && loc[1] < screenH) {
                    return true;
                }
            }
            return false;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasBottomOverlayText(g.getChildAt(i), screenH, depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean matchesOverlayKeyword(CharSequence cs) {
        if (cs == null || cs.length() < 6) return false;
        String s = cs.toString().toLowerCase(Locale.ROOT);
        return s.contains("добавить комментарий") || s.contains("add comment")
                || s.contains("фиксации скорости") || s.contains("скорости 2x")
                || s.contains("lock 2x") || s.contains("2x speed");
    }

    private static int getNavBarInset(View decor, float u) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                WindowInsets wi = decor.getRootWindowInsets();
                if (wi != null) {
                    int b = wi.getInsets(WindowInsets.Type.navigationBars()).bottom;
                    if (b > 0) return b;
                }
            } catch (Throwable ignored) {
            }
        }
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                WindowInsets wi = decor.getRootWindowInsets();
                if (wi != null) {
                    int b = wi.getSystemWindowInsetBottom();
                    if (b > 0 && b <= dp(u, 96f)) return b;
                }
            } catch (Throwable ignored) {
            }
        }
        return dp(u, 18f);
    }

    private static int dp(float u, float v) {
        return Math.round(v * u);
    }

    private static final class PathGlyph extends Drawable {
        private final Path path = new Path();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;

        PathGlyph(String data, int size, int color) {
            this.size = size;
            paint.setColor(color);
            NavPlan.trace(data, new NavPlan.Pen() {
                @Override public void move(float x, float y) { path.moveTo(x, y); }
                @Override public void line(float x, float y) { path.lineTo(x, y); }
                @Override public void curve(float x1, float y1, float x2, float y2, float x, float y) {
                    path.cubicTo(x1, y1, x2, y2, x, y);
                }
                @Override public void close() { path.close(); }
            });
        }

        @Override
        public void draw(Canvas canvas) {
            int saved = canvas.save();
            canvas.translate(getBounds().left, getBounds().top);
            canvas.scale(getBounds().width() / 960f, getBounds().height() / 960f);
            canvas.translate(0f, 960f);
            canvas.drawPath(path, paint);
            canvas.restoreToCount(saved);
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
