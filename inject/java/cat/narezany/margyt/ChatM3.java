package cat.narezany.margyt;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

/**
 * A direct message chat in Material 3 Expressive's shapes.
 *
 * The chat is not a screen of its own that comes up through `onResume`: it is put into the one the
 * feed is in. So the screen is watched, a few times a second, for the page of a chat, and the views
 * of TikTok's own are rearranged where they stand: the bar at the top is rebuilt out of them in one
 * row, the call, the favourite and the menu are TikTok's buttons that are clicked from there, and a
 * piece that is not where it was is left alone.
 *
 * Colours are Material 3's roles, as `ProfileM3` has them for the page the chat is on.
 */
public final class ChatM3 {

    private ChatM3() {}

    static final String KEY = "chat_m3";
    private static final int BAR = 0x7e0c0340, SKIN = 0x7e0c0341, CARD = 0x7e0c0342, DONE = 0x7e0c0343,
            HOLD = 0x7e0c0344, WATCH = 0x7e0c0345;

    static boolean isEnabled() {
        if (Version.LITE) return false;
        SharedPreferences prefs = prefs();
        return prefs != null && prefs.getBoolean(KEY, false);
    }

    static void setEnabled(boolean on) {
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY, on).apply();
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

    // ------------------------------------------------------------------ watching

    private static final java.util.WeakHashMap<View, Boolean> WATCHED = new java.util.WeakHashMap<View, Boolean>();

    static void attach(final Activity activity) {
        try {
            final View decor = activity.getWindow().getDecorView();
            if (WATCHED.put(decor, Boolean.TRUE) != null) return;
            decor.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                long last;
                int chatId = -1;

                @Override
                public boolean onPreDraw() {
                    long now = SystemClock.uptimeMillis();
                    if (now - last < 200L) return true;
                    last = now;
                    try {
                        if (!isEnabled() && !Themes.isEnabled() && !TikTokSettingsM3.isEnabled()) return true;
                        if (chatId < 0) {
                            chatId = decor.getResources().getIdentifier("dy_", "id", decor.getContext().getPackageName());
                        }
                        if (chatId == 0) return true;
                        View chat = decor.findViewById(chatId);
                        if (chat == null || !chat.isShown()) return true;
                        apply(chat);
                    } catch (Throwable error) {
                        Diary.detail("chat m3: " + error);
                    }
                    return true;
                }
            });
        } catch (Throwable error) {
            Diary.detail("chat m3: " + error);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static int id(View view, String name) {
        return view.getResources().getIdentifier(name, "id", view.getContext().getPackageName());
    }

    private static View find(View scope, String name) {
        int want = id(scope, name);
        return want == 0 ? null : scope.findViewById(want);
    }

    private static View findRecycler(View view, int depth) {
        if (view == null || depth > 8) return null;
        if (view.getClass().getName().endsWith("RecyclerView") && view.getHeight() > 200) return view;
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                View hit = findRecycler(g.getChildAt(i), depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static int dp(float unit, float value) {
        return Math.round(value * unit);
    }

    private static void size(View view, int width, int height) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp != null && (lp.width != width || lp.height != height)) {
            lp.width = width;
            lp.height = height;
            view.setLayoutParams(lp);
        }
    }

    private static void margins(View view, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (!(lp instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
        if (m.leftMargin != left || m.topMargin != top || m.rightMargin != right || m.bottomMargin != bottom) {
            m.setMargins(left, top, right, bottom);
            view.setLayoutParams(m);
        }
    }

    private static void centerVertically(View view) {
        if (view == null) return;
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams llp = (LinearLayout.LayoutParams) lp;
            if (llp.gravity != Gravity.CENTER_VERTICAL) {
                llp.gravity = Gravity.CENTER_VERTICAL;
                view.setLayoutParams(llp);
            }
        } else if (lp instanceof android.widget.FrameLayout.LayoutParams) {
            android.widget.FrameLayout.LayoutParams flp = (android.widget.FrameLayout.LayoutParams) lp;
            if ((flp.gravity & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.CENTER_VERTICAL) {
                flp.gravity = (flp.gravity & ~Gravity.VERTICAL_GRAVITY_MASK) | Gravity.CENTER_VERTICAL;
                view.setLayoutParams(flp);
            }
        }
    }

    private static void pad(View view, int left, int top, int right, int bottom) {
        if (view.getPaddingLeft() != left || view.getPaddingTop() != top
                || view.getPaddingRight() != right || view.getPaddingBottom() != bottom) {
            view.setPadding(left, top, right, bottom);
        }
    }

    private static void gone(View view) {
        if (view != null && view.getVisibility() != View.GONE) view.setVisibility(View.GONE);
    }

    private static void write(TextView text, float sp, int colour, int weight, float spacingDp) {
        if (text == null) return;
        float density = text.getResources().getDisplayMetrics().density;
        float want = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sp,
                text.getResources().getDisplayMetrics());
        if (Math.abs(text.getTextSize() - want) > 0.5f) text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp);
        if (colour != 0 && text.getCurrentTextColor() != colour) text.setTextColor(colour);
        if (weight > 0) {
            Object kept = text.getTag(HOLD);
            if (!Integer.valueOf(weight).equals(kept)) {
                text.setTag(HOLD, Integer.valueOf(weight));
                text.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
            }
        }
        float spacing = spacingDp * density / want;
        if (Math.abs(text.getLetterSpacing() - spacing) > 0.0005f) text.setLetterSpacing(spacing);
    }

    private static void tint(View view, int colour) {
        if (view == null || isStreakFlameView(view)) return;
        long now = SystemClock.uptimeMillis();
        Object known = view.getTag(SKIN), at = view.getTag(SKIN + 100);
        if (Integer.valueOf(colour).equals(known) && at instanceof Long && now - (Long) at < 1000L) return;
        view.setTag(SKIN, Integer.valueOf(colour));
        view.setTag(SKIN + 100, Long.valueOf(now));
        try {
            view.getClass().getMethod("setTintColor", int.class).invoke(view, colour);
        } catch (Throwable noMethod) {
            if (view instanceof ImageView) ((ImageView) view).setColorFilter(colour, PorterDuff.Mode.SRC_IN);
        }
    }

    /**
     * Every picture in the tree is painted in one colour, and a glyph set as a compound drawable
     * of a text view as well: the camera's glyph is not always where its button keeps its children.
     */
    private static Drawable fill(int colour, float[] radii) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(colour);
        shape.setCornerRadii(radii);
        return shape;
    }

    private static float[] corners(float unit, float topLeft, float topRight, float bottomRight, float bottomLeft) {
        return new float[]{topLeft * unit, topLeft * unit, topRight * unit, topRight * unit,
                bottomRight * unit, bottomRight * unit, bottomLeft * unit, bottomLeft * unit};
    }

    private static Drawable pressed(int on, Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf((on & 0x00FFFFFF) | 0x2A000000), content, null);
    }

    /** Set a background again only when what it is made of has changed. */
    private static void dress(View view, int key, Drawable look) {
        if (!Integer.valueOf(key).equals(view.getTag(CARD))) {
            view.setTag(CARD, Integer.valueOf(key));
            view.setBackground(look);
        }
    }

    // ------------------------------------------------------------------ icons of Material Symbols

    private static final String CALL = "M795-120q-116 0-236.5-56T335-335Q232-438 176-558.5T120-795q0-19.29 12.86-32.14Q145.71-840 165-840h140q14 0 24 10t14 25l26.93 125.64Q372-665 369.5-653.5t-10.73 19.73L259-533q26 44 55 82t64 72q37 38 78 69.5t86 55.5l95-98q10-11 23.15-15 13.15-4 25.85-2l119 26q15 4 25 16.04 10 12.05 10 26.96v135q0 19.29-12.86 32.14Q814.29-120 795-120ZM229-588l81-82-23-110H180q2 42 13.5 88.5T229-588Zm369 363q41 19 89 31t93 14v-107l-103-21-79 83ZM229-588Zm369 363Z";
    private static final String MORE = "M479.86-160Q460-160 446-174.14t-14-34Q432-228 446.14-242t34-14Q500-256 514-241.86t14 34Q528-188 513.86-174t-34 14Zm0-272Q460-432 446-446.14t-14-34Q432-500 446.14-514t34-14Q500-528 514-513.86t14 34Q528-460 513.86-446t-34 14Zm0-272Q460-704 446-718.14t-14-34Q432-772 446.14-786t34-14Q500-800 514-785.86t14 34Q528-732 513.86-718t-34 14Z";
    private static final String PERSON = "M372-523q-42-42-42-108t42-108q42-42 108-42t108 42q42 42 42 108t-42 108q-42 42-108 42t-108-42ZM160-220v-34q0-38 19-65t49-41q67-30 128.5-45T480-420q62 0 123 15.5T731-360q31 14 50 41t19 65v34q0 25-17.5 42.5T740-160H220q-25 0-42.5-17.5T160-220Zm60 0h520v-34q0-16-9.5-30.5T707-306q-64-31-117-42.5T480-360q-57 0-111 11.5T252-306q-14 7-23 21.5t-9 30.5v34Zm324.5-346.5Q570-592 570-631t-25.5-64.5Q519-721 480-721t-64.5 25.5Q390-670 390-631t25.5 64.5Q441-541 480-541t64.5-25.5ZM480-631Zm0 411Z";

    /** A Material Symbols icon, drawn from its path at the size and colour asked. */
    private static final class Glyph extends Drawable {
        private final Path path = new Path();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;

        Glyph(String data, int size, int colour) {
            this.size = size;
            paint.setColor(colour);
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
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** The box a message is written in: a round-ended bar as far as `edge`, and nothing after it, where the microphone is. */
    private static final class FieldBack extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float edge = -1f, radius;
        private final android.graphics.RectF box = new android.graphics.RectF();

        void set(int colour, float radius, float edge) {
            if (paint.getColor() != colour || this.radius != radius || this.edge != edge) {
                paint.setColor(colour);
                this.radius = radius;
                this.edge = edge;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            float right = edge < 0f ? getBounds().right : Math.min(edge, getBounds().right);
            box.set(getBounds().left, getBounds().top, right, getBounds().bottom);
            canvas.drawRoundRect(box, radius, radius, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ------------------------------------------------------------------ the shape that is a microphone and a send button

    /**
     * The clover of the microphone that turns into the round button of sending, and back, in about
     * 250 ms, with the overshoot of a spring. Drawn as a path of the radius going round, so it is
     * smooth at any size.
     */
    private static final class Morph extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private float turn;        // 0: clover, 1: circle
        private float target;
        private ValueAnimator running;

        Morph(int colour) {
            paint.setColor(colour);
        }

        void colour(int colour) {
            if (paint.getColor() != colour) {
                paint.setColor(colour);
                invalidateSelf();
            }
        }

        void to(float next) {
            if (next == target) return;
            target = next;
            if (running != null) running.cancel();
            running = ValueAnimator.ofFloat(turn, next);
            running.setDuration(250L);
            running.setInterpolator(new OvershootInterpolator(2.2f));
            running.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    turn = (Float) animation.getAnimatedValue();
                    invalidateSelf();
                }
            });
            running.start();
        }

        @Override
        public void draw(Canvas canvas) {
            int w = getBounds().width(), h = getBounds().height();
            if (w <= 0 || h <= 0) return;
            path.rewind();
            // four petals, 13 per cent deep, turned an eighth of the way, into a circle
            float depth = 0.13f * (1f - turn);
            for (int i = 0; i <= 240; i++) {
                double t = i * 2 * Math.PI / 240;
                double r = 0.5 * (1 + depth * Math.cos(4 * (t + Math.PI / 4))) / (1 + 0.13);
                // the circle reaches as far as the clover's petals do: the radius grows to meet it
                r = r + (0.5 - 0.5 / 1.13) * turn;
                float x = (float) (w * (0.5 + r * Math.cos(t))) + getBounds().left;
                float y = (float) (h * (0.5 + r * Math.sin(t))) + getBounds().top;
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            path.close();
            canvas.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ------------------------------------------------------------------ the whole page

    static void apply(View chat) {
        float unit = chat.getResources().getDisplayMetrics().density;
        ProfileM3.Roles r = ProfileM3.roles(chat);
        if (isEnabled()) {
            try { header(chat, r, unit); } catch (Throwable error) { Diary.detail("chat m3: header: " + error); }
            try { hero(chat, r, unit); } catch (Throwable error) { Diary.detail("chat m3: hero: " + error); }
            try { hint(chat, r, unit); } catch (Throwable error) { Diary.detail("chat m3: hint: " + error); }
            try { chips(chat, r, unit); } catch (Throwable error) { Diary.detail("chat m3: chips: " + error); }
            try { input(chat, r, unit); } catch (Throwable error) { Diary.detail("chat m3: input: " + error); }
        }
        try { protectStreakFlames(chat, r, unit); } catch (Throwable error) { Diary.detail("chat m3: streaks: " + error); }
        try { messages(chat, r, unit); } catch (Throwable error) { Diary.detail("chat m3: messages: " + error); }
        try { fixChatPillContrast(chat, r, unit); } catch (Throwable error) { Diary.detail("chat m3: pill contrast: " + error); }
        try { recolorSendButton(chat, r, unit); } catch (Throwable error) { Diary.detail("chat m3: send: " + error); }
    }

    // ------------------------------------------------------------------ the bar at the top

    /** 80dp: the way back, the person, and the group of the call and the menu. TikTok's own bar is put away. */
    private static void header(View chat, final ProfileM3.Roles r, float unit) {
        View holder = find(chat, "dyq");
        if (!(holder instanceof ViewGroup) || ((ViewGroup) holder).getChildCount() == 0) return;
        View inner = ((ViewGroup) holder).getChildAt(0);
        if (!(inner instanceof LinearLayout)) return;
        LinearLayout row = (LinearLayout) inner;
        LinearLayout bar = null;
        for (int i = 0; i < row.getChildCount(); i++) {
            if (Boolean.TRUE.equals(row.getChildAt(i).getTag(BAR))) bar = (LinearLayout) row.getChildAt(i);
        }
        final View back = holder.findViewById(id(chat, "n9k"));
        final View who = holder.findViewById(id(chat, "dva"));
        final View actions = holder.findViewById(id(chat, "uql"));
        if (bar == null) {
            if (back == null || who == null || actions == null) return;
            ViewGroup old = (ViewGroup) back.getParent();
            bar = new LinearLayout(chat.getContext());
            bar.setTag(BAR, Boolean.TRUE);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            old.removeView(back);
            ((ViewGroup) who.getParent()).removeView(who);
            ((ViewGroup) actions.getParent()).removeView(actions);
            row.addView(bar, 0, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(unit, 80f)));
            bar.addView(back, new LinearLayout.LayoutParams(dp(unit, 48f), dp(unit, 48f)));
            LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(0, dp(unit, 56f), 1f);
            middle.leftMargin = dp(unit, 10f);
            bar.addView(who, middle);
            bar.addView(actions, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(unit, 56f)));
            // TikTok's bar, still there for its views to be found by, and not seen
            ViewGroup oldBar = old;
            oldBar.setVisibility(View.GONE);
        }
        pad(bar, dp(unit, 12f), 0, dp(unit, 12f), 0);
        size(bar, ViewGroup.LayoutParams.MATCH_PARENT, dp(unit, 80f));

        // the way back: a disc of 48dp on the container, the arrow centered inside it
        if (back != null) {
            size(back, dp(unit, 48f), dp(unit, 48f));
            pad(back, 0, 0, 0, 0);
            if (back instanceof LinearLayout) ((LinearLayout) back).setGravity(Gravity.CENTER);
            dress(back, r.container, fill(r.container, corners(unit, 24f, 24f, 24f, 24f)));
            View arrow = back instanceof ViewGroup && ((ViewGroup) back).getChildCount() > 0 ? ((ViewGroup) back).getChildAt(0) : null;
            if (arrow instanceof ViewGroup) {
                pad(arrow, 0, 0, 0, 0);
                margins(arrow, 0, 0, 0, 0);
                if (arrow instanceof LinearLayout) ((LinearLayout) arrow).setGravity(Gravity.CENTER);
                ((ViewGroup) arrow).setClipChildren(false);
                if (((ViewGroup) arrow).getChildCount() > 0) {
                    View icon = ((ViewGroup) arrow).getChildAt(0);
                    pad(icon, 0, 0, 0, 0);
                    margins(icon, 0, 0, 0, 0);
                    ViewGroup.LayoutParams ilp = icon.getLayoutParams();
                    if (ilp instanceof android.widget.FrameLayout.LayoutParams) {
                        ((android.widget.FrameLayout.LayoutParams) ilp).gravity = Gravity.CENTER;
                        icon.setLayoutParams(ilp);
                    } else if (ilp instanceof LinearLayout.LayoutParams) {
                        ((LinearLayout.LayoutParams) ilp).gravity = Gravity.CENTER;
                        icon.setLayoutParams(ilp);
                    } else if (ilp instanceof android.widget.RelativeLayout.LayoutParams) {
                        android.widget.RelativeLayout.LayoutParams rlp = (android.widget.RelativeLayout.LayoutParams) ilp;
                        rlp.removeRule(android.widget.RelativeLayout.ALIGN_PARENT_START);
                        rlp.removeRule(android.widget.RelativeLayout.ALIGN_PARENT_LEFT);
                        rlp.addRule(android.widget.RelativeLayout.CENTER_IN_PARENT);
                        icon.setLayoutParams(rlp);
                    }
                    if (back.getWidth() > 0 && icon.getWidth() > 0) {
                        int[] bLoc = new int[2], iLoc = new int[2];
                        back.getLocationOnScreen(bLoc);
                        icon.getLocationOnScreen(iLoc);
                        float dx = (bLoc[0] + back.getWidth() / 2f) - (iLoc[0] + icon.getWidth() / 2f);
                        float dy = (bLoc[1] + back.getHeight() / 2f) - (iLoc[1] + icon.getHeight() / 2f);
                        if (Math.abs(dx) > 1f && Math.abs(dx) < back.getWidth() * 0.45f) {
                            icon.setTranslationX(icon.getTranslationX() + dx);
                        }
                        if (Math.abs(dy) > 1f && Math.abs(dy) < back.getHeight() * 0.45f) {
                            icon.setTranslationY(icon.getTranslationY() + dy);
                        }
                    }
                    tint(icon, r.ink);
                }
                ViewGroup.LayoutParams alp = arrow.getLayoutParams();
                if (alp != null && (alp.width != ViewGroup.LayoutParams.MATCH_PARENT || alp.height != ViewGroup.LayoutParams.MATCH_PARENT)) {
                    alp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    alp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    arrow.setLayoutParams(alp);
                }
            }
        }

        // the person: a picture of 46dp in the cookie, with no ring and no dot, the name over the status
        if (who != null) {
            View avatar = who.findViewById(id(chat, "lxd"));
            final View name = who.findViewById(id(chat, "yyi"));
            if (avatar != null) {
                size(avatar, dp(unit, 46f), dp(unit, 46f));
                View photo = findAvatarPhoto(avatar, 0);
                if (photo == null && avatar instanceof ViewGroup && ((ViewGroup) avatar).getChildCount() > 0) {
                    photo = ((ViewGroup) avatar).getChildAt(0);
                }
                if (photo != null) {
                    if (photo.getVisibility() != View.VISIBLE) photo.setVisibility(View.VISIBLE);
                    size(photo, dp(unit, 46f), dp(unit, 46f));
                    ProfileM3.avatarShape(photo);
                }
                if (avatar instanceof ViewGroup) {
                    ViewGroup parts = (ViewGroup) avatar;
                    for (int i = 0; i < parts.getChildCount(); i++) {
                        View part = parts.getChildAt(i);
                        if (part == photo || isAncestorOf(part, photo)) {
                            if (part.getVisibility() != View.VISIBLE) part.setVisibility(View.VISIBLE);
                            size(part, dp(unit, 46f), dp(unit, 46f));
                        } else {
                            gone(part);
                        }
                    }
                }
                if (avatar.getTag(DONE) == null) {
                    avatar.setTag(DONE, Boolean.TRUE);
                    avatar.setClickable(true);
                    avatar.setOnClickListener(v -> {
                        if (name != null) name.performClick();
                    });
                }
            }
            View title = who.findViewById(id(chat, "ihm"));
            if (title instanceof TextView) write((TextView) title, 17f, r.ink, 700, 0f);
            if (title != null) margins(title, dp(unit, 10f), 0, 0, 0);
            View status = who.findViewById(id(chat, "vn5"));
            if (status instanceof ViewGroup) {
                margins(status, dp(unit, 10f), 0, 0, 0);
                ViewGroup switcher = (ViewGroup) status;
                for (int i = 0; i < switcher.getChildCount(); i++) {
                    if (switcher.getChildAt(i) instanceof TextView) write((TextView) switcher.getChildAt(i), 12f, r.variant, 0, 0f);
                }
            }
        }

        // the call and the menu, joined: 48 by 56dp each, 2dp apart, the ends of the group round
        if (actions instanceof ViewGroup && ((ViewGroup) actions).getChildCount() > 0
                && ((ViewGroup) actions).getChildAt(0) instanceof LinearLayout) {
            LinearLayout strip = (LinearLayout) ((ViewGroup) actions).getChildAt(0);
            pad(strip, 0, 0, 0, 0);
            final View call = strip.findViewById(id(chat, "kns")), star = strip.findViewById(id(chat, "kmm")),
                    more = strip.findViewById(id(chat, "kik"));
            gone(call);
            gone(star);
            gone(more);
            gone(strip.findViewById(id(chat, "zcu")));
            ImageView first = null, second = null;
            for (int i = 0; i < strip.getChildCount(); i++) {
                View one = strip.getChildAt(i);
                if (Boolean.TRUE.equals(one.getTag(BAR))) {
                    if (first == null) first = (ImageView) one;
                    else second = (ImageView) one;
                }
            }
            if (first == null) {
                first = new ImageView(chat.getContext());
                first.setTag(BAR, Boolean.TRUE);
                first.setScaleType(ImageView.ScaleType.CENTER);
                first.setContentDescription(Local.of("Звонок"));
                LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(dp(unit, 48f), dp(unit, 56f));
                a.rightMargin = dp(unit, 2f);
                strip.addView(first, a);
                first.setOnClickListener(v -> {
                    if (call != null) call.performClick();
                });
                second = new ImageView(chat.getContext());
                second.setTag(BAR, Boolean.TRUE);
                second.setScaleType(ImageView.ScaleType.CENTER);
                second.setContentDescription(Local.of("Ещё"));
                strip.addView(second, new LinearLayout.LayoutParams(dp(unit, 48f), dp(unit, 56f)));
                second.setOnClickListener(v -> {
                    // the favourite lives in this menu now, beside what TikTok's own menu holds
                    PopupMenu menu = new PopupMenu(v.getContext(), v);
                    menu.getMenu().add(0, 1, 0, Local.of("В избранное"));
                    menu.getMenu().add(0, 2, 1, Local.of("Ещё"));
                    menu.setOnMenuItemClickListener(item -> {
                        View target = item.getItemId() == 1 ? star : more;
                        if (target != null) target.performClick();
                        return true;
                    });
                    menu.show();
                });
            }
            int key = r.secondary ^ (r.onSecondary * 31);
            if (!Integer.valueOf(key).equals(first.getTag(CARD))) {
                first.setTag(CARD, Integer.valueOf(key));
                first.setImageDrawable(new Glyph(CALL, dp(unit, 24f), r.onSecondary));
                first.setBackground(pressed(r.onSecondary, fill(r.secondary, corners(unit, 28f, 8f, 8f, 28f))));
                second.setImageDrawable(new Glyph(MORE, dp(unit, 24f), r.onSecondary));
                second.setBackground(pressed(r.onSecondary, fill(r.secondary, corners(unit, 8f, 28f, 28f, 8f))));
            }
        }
    }

    private static View findAvatarPhoto(View v, int depth) {
        if (v == null || depth > 4) return null;
        if (v instanceof ImageView) {
            String cn = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
            if (!cn.contains("ring") && !cn.contains("badge") && !cn.contains("dot") && !cn.contains("status")) {
                if (((ImageView) v).getDrawable() != null || cn.contains("avatar") || cn.contains("drawee") || cn.contains("smartimage")) {
                    return v;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View hit = findAvatarPhoto(g.getChildAt(i), depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static boolean isAncestorOf(View ancestor, View target) {
        if (ancestor == null || target == null) return false;
        android.view.ViewParent p = target.getParent();
        while (p instanceof View) {
            if (p == ancestor) return true;
            p = p.getParent();
        }
        return false;
    }

    // ------------------------------------------------------------------ an empty chat

    private static void hero(View chat, ProfileM3.Roles r, float unit) {
        View photo = find(chat, "t3o"), name = find(chat, "t74"), counts = find(chat, "t82"), card = find(chat, "t8v");
        if (photo == null || name == null || !(card instanceof LinearLayout)) return;
        // 168dp, in the cookie, with no ring and no line round it
        size(photo, dp(unit, 168f), dp(unit, 168f));
        margins(photo, 0, dp(unit, 56f), 0, 0);
        ProfileM3.avatarShape(photo);
        photo.setBackground(null);
        if (name instanceof TextView) {
            write((TextView) name, 36f, r.ink, 800, -1f);
            margins(name, 0, dp(unit, 18f), 0, 0);
        }
        if (!(counts instanceof LinearLayout) || ((LinearLayout) counts).getChildCount() == 0) return;
        LinearLayout line = (LinearLayout) counts;
        margins(line, 0, dp(unit, 18f), 0, 0);
        TextView original = null;
        LinearLayout cards = null;
        for (int i = 0; i < line.getChildCount(); i++) {
            View one = line.getChildAt(i);
            if (Boolean.TRUE.equals(one.getTag(BAR))) cards = (LinearLayout) one;
            else if (one instanceof TextView) original = (TextView) one;
        }
        if (original != null) {
            gone(original);
            String said = String.valueOf(original.getText());
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d[\\d\\s\\u00a0.,]*\\S?)\\s+([^\\d·]+?)\\s*·\\s*(\\d[\\d\\s\\u00a0.,]*\\S?)\\s+(.+)").matcher(said.trim());
            if (m.matches()) {
                if (cards == null) {
                    cards = new LinearLayout(chat.getContext());
                    cards.setTag(BAR, Boolean.TRUE);
                    cards.setOrientation(LinearLayout.HORIZONTAL);
                    cards.setGravity(Gravity.CENTER);
                    line.addView(cards, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                }
                String key = said + r.high;
                if (!key.equals(cards.getTag(DONE))) {
                    cards.setTag(DONE, key);
                    cards.removeAllViews();
                    cards.addView(card(chat, m.group(1).trim(), caption(m.group(2)), r, unit, false));
                    cards.addView(card(chat, m.group(3).trim(), caption(m.group(4)), r, unit, true));
                }
            }
        }
        // the button that opens the profile: 48dp, the container of the secondary colour
        LinearLayout button = null;
        LinearLayout holder = (LinearLayout) card;
        for (int i = 0; i < holder.getChildCount(); i++) {
            if (Boolean.TRUE.equals(holder.getChildAt(i).getTag(BAR))) button = (LinearLayout) holder.getChildAt(i);
        }
        if (button == null) {
            final LinearLayout opener = (LinearLayout) card;
            button = new LinearLayout(chat.getContext());
            button.setTag(BAR, Boolean.TRUE);
            button.setOrientation(LinearLayout.HORIZONTAL);
            button.setGravity(Gravity.CENTER);
            button.setClickable(true);
            ImageView person = new ImageView(chat.getContext());
            person.setScaleType(ImageView.ScaleType.CENTER);
            button.addView(person, new LinearLayout.LayoutParams(dp(unit, 20f), dp(unit, 20f)));
            TextView label = new TextView(chat.getContext());
            label.setText(Local.of("Профиль"));
            label.setSingleLine(true);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            l.leftMargin = dp(unit, 8f);
            button.addView(label, l);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(unit, 48f));
            p.topMargin = dp(unit, 18f);
            p.gravity = Gravity.CENTER_HORIZONTAL;
            opener.addView(button, p);
            button.setOnClickListener(v -> opener.performClick());
        }
        int key = r.secondary ^ (r.onSecondary * 31);
        pad(button, dp(unit, 24f), 0, dp(unit, 24f), 0);
        if (!Integer.valueOf(key).equals(button.getTag(CARD))) {
            button.setTag(CARD, Integer.valueOf(key));
            button.setBackground(pressed(r.onSecondary, fill(r.secondary, corners(unit, 24f, 24f, 24f, 24f))));
            ((ImageView) button.getChildAt(0)).setImageDrawable(new Glyph(PERSON, dp(unit, 20f), r.onSecondary));
            TextView label = (TextView) button.getChildAt(1);
            label.setTextColor(r.onSecondary);
            label.setTextSize(15f);
            label.setTypeface(Typeface.create(Typeface.DEFAULT, 700, false));
        }
    }

    /** "подписчика(-ов)" is written for any number; the card says it the short way. */
    private static String caption(String said) {
        String text = said.trim().replaceAll("\\(-[^)]*\\)", "").trim();
        if (text.startsWith("подписчика")) return "подписчиков";
        return text;
    }

    private static View card(View chat, String number, String caption, ProfileM3.Roles r, float unit, boolean second) {
        LinearLayout one = new LinearLayout(chat.getContext());
        one.setOrientation(LinearLayout.VERTICAL);
        one.setPadding(dp(unit, 18f), dp(unit, 10f), dp(unit, 18f), dp(unit, 10f));
        one.setBackground(fill(r.high, corners(unit, 20f, 20f, 20f, 20f)));
        TextView n = new TextView(chat.getContext());
        n.setText(number);
        n.setTextSize(20f);
        n.setTextColor(r.ink);
        n.setTypeface(Typeface.create(Typeface.DEFAULT, 700, false));
        n.setIncludeFontPadding(false);
        one.addView(n);
        TextView c = new TextView(chat.getContext());
        c.setText(caption);
        c.setTextSize(12f);
        c.setTextColor(r.variant);
        c.setIncludeFontPadding(false);
        one.addView(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (second) lp.leftMargin = dp(unit, 8f);
        one.setLayoutParams(lp);
        return one;
    }

    // ------------------------------------------------------------------ the greeting, while nothing has been said

    private static void hint(View chat, ProfileM3.Roles r, float unit) {
        View block = find(chat, "xd3");
        if (!(block instanceof LinearLayout)) return;
        LinearLayout stack = (LinearLayout) block;
        View words = find(stack, "xd4"), close = find(stack, "eb4"), text = find(stack, "xd6");
        View sticker = find(stack, "xd5");
        gone(close);
        if (words instanceof LinearLayout) {
            words.setBackground(null);
            pad(words, 0, 0, 0, 0);
            ((LinearLayout) words).setGravity(Gravity.CENTER);
            ViewGroup.LayoutParams lp = words.getLayoutParams();
            if (lp instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) lp;
                if (l.width != ViewGroup.LayoutParams.MATCH_PARENT || l.topMargin != dp(unit, 10f)) {
                    l.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    l.topMargin = dp(unit, 10f);
                    words.setLayoutParams(l);
                }
            }
            // under the picture and not over it
            if (stack.indexOfChild(words) == 0 && stack.getChildCount() > 1) {
                stack.removeView(words);
                stack.addView(words);
            }
        }
        if (text instanceof TextView) {
            View title = find(chat, "ihm");
            String nick = title instanceof TextView ? String.valueOf(((TextView) title).getText()).trim() : "";
            String want = Local.of("Поздоровайтесь с ") + nick;
            TextView t = (TextView) text;
            if (!want.contentEquals(t.getText())) t.setText(want);
            write(t, 14f, r.variant, 0, 0f);
            t.setGravity(Gravity.CENTER);
            ViewGroup.LayoutParams lp = t.getLayoutParams();
            if (lp != null && lp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                t.setLayoutParams(lp);
            }
        }
        // the wave, 96dp, in the sunny, on the container of the tertiary colour
        if (sticker != null) {
            size(sticker, dp(unit, 96f), dp(unit, 96f));
            dress(sticker, r.tertiaryContainer, new android.graphics.drawable.ColorDrawable(r.tertiaryContainer));
            if (sticker.getOutlineProvider() != ProfileM3.SUNNY) {
                sticker.setOutlineProvider(ProfileM3.SUNNY);
                sticker.setClipToOutline(true);
            }
            if (sticker instanceof ViewGroup) {
                for (int i = 0; i < ((ViewGroup) sticker).getChildCount(); i++) {
                    size(((ViewGroup) sticker).getChildAt(i), dp(unit, 96f), dp(unit, 96f));
                }
            }
        }
    }

    // ------------------------------------------------------------------ quick actions

    private static void chips(View chat, ProfileM3.Roles r, float unit) {
        View list = find(chat, "a3n");
        if (!(list instanceof ViewGroup)) return;
        ViewGroup row = (ViewGroup) list;
        size(row, ViewGroup.LayoutParams.MATCH_PARENT, dp(unit, 66f));
        pad(row, dp(unit, 12f), 0, dp(unit, 12f), 0);
        for (int i = 0; i < row.getChildCount(); i++) {
            View chip = row.getChildAt(i);
            if (!(chip instanceof LinearLayout)) continue;
            LinearLayout box = (LinearLayout) chip;
            View label = find(box, "a3y"), icon = find(box, "a3a");
            boolean round = label == null || label.getVisibility() == View.GONE;
            ViewGroup.LayoutParams lp = box.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                int width = round ? dp(unit, 44f) : ViewGroup.LayoutParams.WRAP_CONTENT;
                if (m.height != dp(unit, 44f) || m.width != width || m.rightMargin != dp(unit, 8f)
                        || m.topMargin != dp(unit, 6f) || m.bottomMargin != dp(unit, 16f) || m.leftMargin != 0) {
                    m.height = dp(unit, 44f);
                    m.width = width;
                    m.setMargins(0, dp(unit, 6f), dp(unit, 8f), dp(unit, 16f));
                    box.setLayoutParams(m);
                }
            }
            box.setGravity(Gravity.CENTER);
            int key = round ? r.secondary ^ 1 : r.container;
            dress(box, key, round ? fill(r.secondary, corners(unit, 22f, 22f, 22f, 22f))
                    : fill(r.container, corners(unit, 14f, 14f, 14f, 14f)));
            for (int k = 0; k < box.getChildCount(); k++) {
                View part = box.getChildAt(k);
                if (part instanceof android.widget.Space) {
                    ViewGroup.LayoutParams sp = part.getLayoutParams();
                    boolean middle = part == find(box, "x0u");
                    int want = round ? 0 : (middle ? dp(unit, 8f) : dp(unit, 14f));
                    if (sp != null && sp.width != want) {
                        sp.width = want;
                        part.setLayoutParams(sp);
                    }
                }
            }
            if (icon instanceof ImageView && !isStreakFlameView(icon)) {
                int px = round ? dp(unit, 22f) : dp(unit, 20f);
                size(icon, px, px);
                margins(icon, 0, 0, 0, 0);
                int iconInk = round ? r.onSecondary : NavBar.readable(r.primary, r.container, r.ink, 3.0f);
                ((ImageView) icon).setColorFilter(iconInk, PorterDuff.Mode.SRC_IN);
            }
            if (label instanceof TextView) write((TextView) label, 14f, r.ink, 600, 0f);
        }
    }

    // ------------------------------------------------------------------ the box a message is written in

    private static void input(View chat, final ProfileM3.Roles r, float unit) {
        View slot = find(chat, "zn");
        if (!(slot instanceof ViewGroup)) return;
        ViewGroup zone = (ViewGroup) slot;
        View cameraBox = zone.findViewById(id(chat, "n9k"));
        View camera = zone.findViewById(id(chat, "dhg"));
        View field = zone.findViewById(id(chat, "lf9"));
        View mic = zone.findViewById(id(chat, "lfm"));
        View edit = zone.findViewById(id(chat, "lf_"));

        EditText typedNow = edit instanceof ViewGroup && ((ViewGroup) edit).getChildCount() > 0
                && ((ViewGroup) edit).getChildAt(0) instanceof EditText ? (EditText) ((ViewGroup) edit).getChildAt(0) : null;
        boolean hasTextNow = typedNow != null && typedNow.getText().length() > 0;
        boolean cameraVisible = camera != null && camera.getVisibility() == View.VISIBLE && !hasTextNow;
        // the camera: 48dp disc when visible; collapse cameraBox completely when hidden so no empty gap stays on the left
        if (cameraBox != null) {
            if (cameraVisible) {
                if (cameraBox.getVisibility() != View.VISIBLE) cameraBox.setVisibility(View.VISIBLE);
                size(cameraBox, dp(unit, 48f), dp(unit, 48f));
                margins(cameraBox, dp(unit, 12f), 0, 0, dp(unit, 2f));
            } else {
                gone(cameraBox);
                margins(cameraBox, 0, 0, 0, 0);
            }
        }
        if (camera != null) {
            size(camera, dp(unit, 48f), dp(unit, 48f));
            dress(camera, r.secondary, pressed(r.onSecondary, fill(r.secondary, corners(unit, 24f, 24f, 24f, 24f))));
            View icon = camera instanceof ViewGroup && ((ViewGroup) camera).getChildCount() > 0 ? ((ViewGroup) camera).getChildAt(0) : null;
            if (icon != null) {
                pad(icon, dp(unit, 16f), dp(unit, 16f), dp(unit, 16f), dp(unit, 16f));
                tint(icon, r.onSecondary);
            }
        }

        // the field: 48dp, a round end on each side, the high container; the icons on its right
        if (field != null) {
            ViewGroup.LayoutParams lp = field.getLayoutParams();
            if (lp != null && lp.height != dp(unit, 48f)) {
                lp.height = dp(unit, 48f);
                field.setLayoutParams(lp);
            }
            margins(field, dp(unit, cameraVisible ? 8f : 12f), 0, dp(unit, 12f), dp(unit, 2f));
            FieldBack back;
            if (field.getBackground() instanceof FieldBack) {
                back = (FieldBack) field.getBackground();
            } else {
                back = new FieldBack();
                field.setBackground(back);
            }
            View icons0 = field.findViewById(id(chat, "lfc"));
            View sticker0 = icons0 == null ? null : icons0.findViewById(id(chat, "lff"));
            float edge = icons0 != null && sticker0 != null && sticker0.getRight() > 0
                    ? icons0.getLeft() + sticker0.getRight() + dp(unit, 4f) : -1f;
            back.set(r.high, 24f * unit, edge);
            if (icons0 != null) {
                margins(icons0, 0, 0, 0, 0);
                if (icons0 instanceof LinearLayout) ((LinearLayout) icons0).setGravity(Gravity.CENTER_VERTICAL);
            }
            EditText typed = edit instanceof ViewGroup && ((ViewGroup) edit).getChildCount() > 0
                    && ((ViewGroup) edit).getChildAt(0) instanceof EditText ? (EditText) ((ViewGroup) edit).getChildAt(0) : null;
            if (typed != null) {
                write(typed, 16f, r.ink, 0, 0f);
                typed.setHintTextColor(r.variant);
                pad(typed, dp(unit, 20f), typed.getPaddingTop(), typed.getPaddingRight(), typed.getPaddingBottom());
                if (typed.getTag(WATCH) == null) {
                    typed.setTag(WATCH, Boolean.TRUE);
                    typed.addTextChangedListener(new TextWatcher() {
                        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                        @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                        @Override public void afterTextChanged(Editable s) {
                            // the microphone's shape follows the words: the next apply sets it, and this moves it now
                            Object morph = typed.getTag(DONE);
                            if (morph instanceof Morph) ((Morph) morph).to(s.length() > 0 ? 1f : 0f);
                        }
                    });
                }
                Object known = typed.getTag(DONE);
                if (!(known instanceof Morph) && mic != null && mic.getBackground() instanceof Morph) {
                    typed.setTag(DONE, mic.getBackground());
                }
            }
            View icons = field.findViewById(id(chat, "lfc"));
            if (icons instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) icons;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View one = group.getChildAt(i);
                    if (one instanceof ImageView) tint(one, r.variant);
                    else if (one != mic && one instanceof ViewGroup && ((ViewGroup) one).getChildCount() > 0
                            && ((ViewGroup) one).getChildAt(0) instanceof ImageView) {
                        tint(((ViewGroup) one).getChildAt(0), r.variant);
                    }
                }
            }
        }

        // `lfm` is the sticker/emoji button (NOT the send button): keep it 40dp tonal/transparent so it never overflows or turns peach
        if (mic != null && field != null) {
            EditText typed = edit instanceof ViewGroup && ((ViewGroup) edit).getChildCount() > 0
                    && ((ViewGroup) edit).getChildAt(0) instanceof EditText ? (EditText) ((ViewGroup) edit).getChildAt(0) : null;
            boolean hasText = typed != null && typed.getText().length() > 0;
            int btnSide = dp(unit, 42f);
            size(mic, btnSide, btnSide);
            margins(mic, dp(unit, 4f), 0, dp(unit, 2f), 0);
            centerVertically(mic);
            int btnBg = hasText ? android.graphics.Color.TRANSPARENT : r.high;
            int btnInk = hasText ? r.ink : r.ink;
            Drawable micLook = hasText
                    ? pressed(btnInk, new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
                    : pressed(btnInk, fill(btnBg, corners(unit, 21f, 21f, 21f, 21f)));
            dress(mic, btnBg ^ (hasText ? 17 : 19), micLook);
            for (View one : new View[]{find(mic, "cvv")}) {
                if (one != null) size(one, btnSide, btnSide);
            }
            if (mic instanceof ViewGroup) {
                for (int i = 0; i < ((ViewGroup) mic).getChildCount(); i++) {
                    View part = ((ViewGroup) mic).getChildAt(i);
                    size(part, btnSide, btnSide);
                    tintAllSized(part, btnInk, btnSide, dp(unit, 8f));
                }
            }
        }

        // TikTok's own buttons of the row (the stickers, the plus, the send) are cut down to the same
        // 48dp: the whole row is one height then, and does not push into the messages above it
        shrink(zone, dp(unit, 48f), 0, cameraBox, camera, field, mic);
    }

    /**
     * Square buttons larger than `size` are cut down to it. The parts of the row that are already
     * drawn by the mod are left as they are, and so is everything that is not a square button.
     */
    private static void shrink(ViewGroup group, int size, int depth, View... skip) {
        if (depth > 4) return;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE) continue;
            boolean known = false;
            for (View one : skip) if (one == child) known = true;
            if (known) continue;
            int side = child.getWidth();
            if (side > size && side == child.getHeight()) {
                size(child, size, size);
                if (child instanceof ViewGroup) {
                    ViewGroup box = (ViewGroup) child;
                    for (int j = 0; j < box.getChildCount(); j++) {
                        View inner = box.getChildAt(j);
                        int inside = inner.getWidth();
                        if (inside > size && inside == inner.getHeight()) size(inner, size, size);
                    }
                }
            }
            if (child instanceof ViewGroup) shrink((ViewGroup) child, size, depth + 1, skip);
        }
    }

    private static void tintAllSized(View view, int colour, int sidePx, int padPx) {
        if (view instanceof ImageView) {
            size(view, sidePx, sidePx);
            pad(view, padPx, padPx, padPx, padPx);
            tint(view, colour);
        } else if (view instanceof ViewGroup || view.getClass().getSimpleName().length() > 0) {
            size(view, sidePx, sidePx);
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) tintAllSized(g.getChildAt(i), colour, sidePx, padPx);
        }
    }

    private static void tintAll(View view, int colour, float unit) {
        if (view instanceof ImageView) {
            size(view, dp(unit, 48f), dp(unit, 48f));
            pad(view, dp(unit, 14f), dp(unit, 14f), dp(unit, 14f), dp(unit, 14f));
            tint(view, colour);
        } else if (view instanceof ViewGroup || view.getClass().getSimpleName().length() > 0) {
            size(view, dp(unit, 48f), dp(unit, 48f));
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) tintAll(g.getChildAt(i), colour, unit);
        }
    }

    // ------------------------------------------------------------------ message bubbles & grouping

    private static final int BUBBLE_TAG = 0x7e0c0347;
    private static final int SEND_TAG = 0x7e0c0348;
    private static final int BUBBLE_BG_TAG = 0x7e0c0349;
    private static final int NATIVE_BUBBLE_TAG = 0x7e0c034a;

    // Exact message bubble Views captured directly from IMMessageBubbleUtils.setBackground bytecode hook
    private static final java.util.WeakHashMap<View, Boolean> BUBBLES = new java.util.WeakHashMap<>();

    /** Called from bytecode-hooked IMMessageBubbleUtils.LIZIZ to disable TikTok's AGSL purple-blue RuntimeShader. */
    public static boolean ownsBubbles() {
        return isEnabled() || Themes.isEnabled() || TikTokSettingsM3.isEnabled();
    }

    /** Called directly from bytecode-hooked IMMessageBubbleUtils right after setBackground(). */
    public static void onBubbleView(final View bubble) {
        if (bubble == null || bubble.getBackground() == null) return;
        try {
            if (!isEnabled() && !Themes.isEnabled() && !TikTokSettingsM3.isEnabled()) return;
            bubble.setTag(NATIVE_BUBBLE_TAG, Boolean.TRUE);
            synchronized (BUBBLES) {
                BUBBLES.put(bubble, Boolean.TRUE);
            }
            if (bubble.getWidth() > 0 && bubble.isAttachedToWindow()) {
                styleAllCapturedBubbles(bubble);
            } else {
                bubble.post(() -> {
                    try {
                        if (bubble.isAttachedToWindow()) styleAllCapturedBubbles(bubble);
                    } catch (Throwable ignored) {
                    }
                });
            }
        } catch (Throwable error) {
            Diary.detail("chat m3: onBubbleView: " + error);
        }
    }

    static void styleFromMessageTimes() {
        try {
            if (!isEnabled() && !Themes.isEnabled() && !TikTokSettingsM3.isEnabled()) return;
            styleAllCapturedBubbles(null);
        } catch (Throwable error) {
            Diary.detail("chat m3: bubbles: " + error);
        }
    }

    private static void messages(View chat, ProfileM3.Roles r, float unit) {
        View rv = findRecycler(chat, 0);
        if (rv instanceof ViewGroup) {
            int screenW = chat.getResources().getDisplayMetrics().widthPixels;
            discoverBubbles((ViewGroup) rv, unit, screenW, 0);
        }
        styleAllCapturedBubbles(chat);
    }

    /**
     * Walks visible items inside the chat RecyclerView so text message bubbles are ALWAYS styled
     * even when TikTok creates them outside IMMessageBubbleUtils.setBackground().
     */
    private static void discoverBubbles(View v, float unit, int screenW, int depth) {
        if (v == null || depth > 9 || v.getVisibility() != View.VISIBLE) return;
        int w = v.getWidth(), h = v.getHeight();
        if (depth >= 2 && w >= dp(unit, 28f) && w <= Math.round(screenW * 0.84f)
                && h >= dp(unit, 28f) && h <= dp(unit, 560f)) {
            Drawable bg = v.getBackground();
            if (bg != null && !(bg instanceof android.graphics.drawable.ColorDrawable
                    && android.graphics.Color.alpha(((android.graphics.drawable.ColorDrawable) bg).getColor()) == 0)) {
                TextView primaryText = findPrimaryMessageText(v, unit, 0);
                if (primaryText != null && !isReplyPreview(v, primaryText, unit) && !isActionPill(v, primaryText, unit)) {
                    synchronized (BUBBLES) {
                        BUBBLES.put(v, Boolean.TRUE);
                    }
                    return;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                discoverBubbles(g.getChildAt(i), unit, screenW, depth + 1);
            }
        }
    }

    private static TextView findPrimaryMessageText(View v, float unit, int depth) {
        if (v == null || depth > 3 || v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            CharSequence cs = tv.getText();
            if (cs == null) return null;
            String s = cs.toString().trim();
            if (s.length() == 0) return null;
            // Skip pure timestamps like 19:52:51 or 19:52
            if (s.matches("^\\d{1,2}:\\d{2}(:\\d{2})?$")) return null;
            float sp = tv.getTextSize() / unit;
            if (sp >= 13.5f) return tv;
            return null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView hit = findPrimaryMessageText(g.getChildAt(i), unit, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static boolean isReplyPreview(View container, TextView tv, float unit) {
        // Reply quote pills sit above a message and have smaller muted text or "name: text" with <= 13.5sp
        String cn = container.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (cn.contains("reply") || cn.contains("quote") || cn.contains("reaction")) return true;
        float sp = tv.getTextSize() / unit;
        return sp < 14.0f && container.getHeight() <= dp(unit, 36f);
    }

    private static void styleAllCapturedBubbles(View sampleHint) {
        java.util.List<View> list = new java.util.ArrayList<>();
        synchronized (BUBBLES) {
            for (View v : BUBBLES.keySet()) {
                if (v != null && v.isAttachedToWindow() && v.getVisibility() == View.VISIBLE
                        && v.getWidth() > 0 && v.getHeight() > 0) {
                    list.add(v);
                }
            }
        }
        int count = list.size();
        if (count == 0) return;

        View ref = sampleHint != null ? sampleHint : list.get(0);
        float unit = ref.getResources().getDisplayMetrics().density;
        int screenW = ref.getResources().getDisplayMetrics().widthPixels;
        ProfileM3.Roles r = ProfileM3.roles(ref);

        // Compute screen Y & outgoing/incoming side for every captured bubble
        Integer[] order = new Integer[count];
        final int[] tops = new int[count];
        final int[] bottoms = new int[count];
        final boolean[] incoming = new boolean[count];
        int[] loc = new int[2];
        for (int i = 0; i < count; i++) {
            order[i] = i;
            View v = list.get(i);
            v.getLocationOnScreen(loc);
            tops[i] = loc[1];
            bottoms[i] = loc[1] + v.getHeight();
            int centerX = loc[0] + v.getWidth() / 2;
            incoming[i] = centerX < (screenW / 2);
        }
        java.util.Arrays.sort(order, (a, b) -> Integer.compare(tops[a], tops[b]));

        // Max gap accounts for MessageTimes's 20dp timestamp padding below each bubble
        int maxGap = dp(unit, 64f);
        // Warm Monet primaryContainer/onPrimaryContainer for outgoing bubbles (matches M3 chat & avoids neon glare)
        int outFill = r.primaryContainer;
        int outInk = readableInkFor(r.onPrimaryContainer, outFill, r);
        int inFill = r.high;
        int inInk = readableInkFor(r.ink, inFill, r);

        for (int idx = 0; idx < count; idx++) {
            int cur = order[idx];
            View bubble = list.get(cur);
            boolean isIn = incoming[cur];

            // IMMessageBubbleUtils puts the background on a leaf View sibling inside InterceptingConstraintLayout!
            // Walk up to 3 parent levels to find the TextView sibling, and NEVER skip a real IMMessageBubbleUtils bubble.
            boolean isNativeBubble = Boolean.TRUE.equals(bubble.getTag(NATIVE_BUBBLE_TAG));
            View textScope = null;
            View probe = bubble;
            for (int up = 0; up <= 3 && probe != null; up++) {
                if (hasAnyText(probe, 0)) {
                    textScope = probe;
                    break;
                }
                probe = probe.getParent() instanceof View ? (View) probe.getParent() : null;
            }
            if (textScope == null && !isNativeBubble) continue;

            boolean samePrev = false;
            if (idx > 0) {
                int prev = order[idx - 1];
                if (incoming[prev] == isIn && (tops[cur] - bottoms[prev]) <= maxGap) {
                    samePrev = true;
                }
            }
            boolean sameNext = false;
            if (idx + 1 < count) {
                int next = order[idx + 1];
                if (incoming[next] == isIn && (tops[next] - bottoms[cur]) <= maxGap) {
                    sameNext = true;
                }
            }

            float big = 20f;
            float small = 5f;
            float tl, tr, br, bl;
            if (!isIn) {
                tl = big;
                bl = big;
                tr = samePrev ? small : big;
                br = sameNext ? small : big;
            } else {
                tr = big;
                br = big;
                tl = samePrev ? small : big;
                bl = sameNext ? small : big;
            }

            int fillCol = isIn ? inFill : outFill;
            int inkCol = isIn ? inInk : outInk;
            int key = fillCol ^ (inkCol * 31) ^ (samePrev ? 1 : 0) ^ (sameNext ? 2 : 0)
                    ^ (isIn ? 4 : 8);

            Object prevBg = bubble.getTag(BUBBLE_BG_TAG);
            if (!Integer.valueOf(key).equals(bubble.getTag(BUBBLE_TAG)) || bubble.getBackground() != prevBg) {
                Drawable bg = fill(fillCol, corners(unit, tl, tr, br, bl));
                bubble.setTag(BUBBLE_TAG, Integer.valueOf(key));
                bubble.setTag(BUBBLE_BG_TAG, bg);
                bubble.setBackgroundTintList(null);
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    try { bubble.setRenderEffect(null); } catch (Throwable ignored) {}
                }
                bubble.setBackground(bg);
            }
            if (textScope != null) tintBubbleTexts(textScope, inkCol, unit, 0);
        }
    }

    private static boolean hasAnyText(View v, int depth) {
        if (v == null || depth > 4 || v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            return cs != null && cs.toString().trim().length() > 0;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasAnyText(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static void tintBubbleTexts(View v, int ink, float unit, int depth) {
        if (v == null || depth > 5 || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            CharSequence cs = tv.getText();
            if (cs != null && cs.toString().trim().matches("^\\d{1,2}:\\d{2}(:\\d{2})?$")) return;
            float sp = tv.getTextSize() / unit;
            if (sp < 13.0f) return;
            if (tv.getCurrentTextColor() != ink) {
                tv.setTextColor(ink);
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                tintBubbleTexts(g.getChildAt(i), ink, unit, depth + 1);
            }
        }
    }

    /**
     * Replaces TikTok's hardcoded blue-purple gradient ONLY on the single rightmost Send button
     * (never on the sticker/emoji button to its left!).
     */
    private static void recolorSendButton(View chat, ProfileM3.Roles r, float unit) {
        View slot = find(chat, "zn");
        if (!(slot instanceof ViewGroup)) return;
        ViewGroup zone = (ViewGroup) slot;
        EditText typed = findEditText(zone, 0);
        boolean hasText = typed != null && typed.getText() != null && typed.getText().length() > 0;
        if (!hasText) return;

        int chatW = chat.getWidth();
        if (chatW <= 0) return;
        int[] chatLoc = new int[2];
        chat.getLocationOnScreen(chatLoc);
        int rightThreshold = chatLoc[0] + Math.round(chatW * 0.78f);

        View stickerBtn = zone.findViewById(id(chat, "lfm"));
        View[] best = new View[1];
        int[] bestRight = new int[] {Integer.MIN_VALUE};
        findRightmostSend(zone, stickerBtn, unit, rightThreshold, 0, best, bestRight);
        View sendBtn = best[0];
        if (sendBtn == null) return;

        int sendSide = dp(unit, 36f);
        size(sendBtn, sendSide, sendSide);
        margins(sendBtn, dp(unit, 4f), 0, dp(unit, 6f), 0);
        pad(sendBtn, dp(unit, 8f), dp(unit, 8f), dp(unit, 8f), dp(unit, 8f));
        centerVertically(sendBtn);
        int key = r.primary ^ (r.onPrimary * 31);
        if (!Integer.valueOf(key).equals(sendBtn.getTag(SEND_TAG))) {
            sendBtn.setTag(SEND_TAG, Integer.valueOf(key));
            sendBtn.setBackgroundTintList(null);
            sendBtn.setBackground(fill(r.primary, corners(unit, 18f, 18f, 18f, 18f)));
        }
        tintSendGlyphs(sendBtn, readableInkFor(r.onPrimary, r.primary, r), 0);
    }

    private static EditText findEditText(View v, int depth) {
        if (v == null || depth > 6) return null;
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                EditText hit = findEditText(g.getChildAt(i), depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static void findRightmostSend(View v, View skipSticker, float unit, int rightThreshold, int depth,
                                          View[] best, int[] bestRight) {
        if (v == null || v == skipSticker || depth > 6 || v.getVisibility() != View.VISIBLE) return;
        int w = v.getWidth(), h = v.getHeight();
        if (w >= dp(unit, 30f) && w <= dp(unit, 56f) && Math.abs(w - h) <= dp(unit, 8f)) {
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            int rightEdge = loc[0] + w;
            if (loc[0] >= rightThreshold && v.getBackground() != null && !(v.getBackground() instanceof Morph)) {
                if (rightEdge > bestRight[0]) {
                    bestRight[0] = rightEdge;
                    best[0] = v;
                }
                return;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findRightmostSend(g.getChildAt(i), skipSticker, unit, rightThreshold, depth + 1, best, bestRight);
            }
        }
    }

    private static void tintSendGlyphs(View v, int ink, int depth) {
        if (v == null || depth > 3) return;
        if (v instanceof ImageView) {
            tint(v, ink);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                tintSendGlyphs(g.getChildAt(i), ink, depth + 1);
            }
        }
    }

    // ------------------------------------------------------------------ pill contrast & streak flame protection

    private static String entryName(View v) {
        if (v == null || v.getId() == View.NO_ID) return "";
        try {
            return v.getResources().getResourceEntryName(v.getId());
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean hasImageChild(View v, int depth) {
        if (v == null || depth > 2 || v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof ImageView) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasImageChild(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    /**
     * Compact inline action/reply pills (e.g. "[smiley] Ответить" next to a media message) must
     * never be misclassified as outgoing text bubbles by discoverBubbles().
     */
    private static boolean isActionPill(View container, TextView tv, float unit) {
        if (Boolean.TRUE.equals(container.getTag(NATIVE_BUBBLE_TAG))) return false;
        String meta = (container.getClass().getName() + " " + entryName(container) + " " + entryName(tv))
                .toLowerCase(java.util.Locale.ROOT);
        if (meta.contains("reply") || meta.contains("react") || meta.contains("quote")
                || meta.contains("quick") || meta.contains("chip") || meta.contains("pill")
                || meta.contains("action") || meta.contains("button") || meta.contains("btn")) {
            return true;
        }
        CharSequence cs = tv.getText();
        int len = cs == null ? 0 : cs.toString().trim().length();
        return container.getHeight() <= dp(unit, 48f) && len > 0 && len <= 28
                && tv.getLineCount() <= 1 && hasImageChild(container, 0);
    }

    private static int readableInkFor(int preferred, int bg, ProfileM3.Roles r) {
        int opaqueBg = bg | 0xFF000000;
        int pref = preferred | 0xFF000000;
        if (NavBar.contrast(pref, opaqueBg) >= 4.5f) return pref;
        boolean darkBg = NavBar.bright(opaqueBg) < 0.5f;
        int fallback = darkBg ? 0xFFF5F5F7 : 0xFF161823;
        if (r != null) {
            int ink = r.ink | 0xFF000000;
            if (NavBar.contrast(ink, opaqueBg) >= 4.5f) return ink;
            int onSec = r.onSecondary | 0xFF000000;
            if (NavBar.contrast(onSec, opaqueBg) >= 4.5f) return onSec;
        }
        return fallback;
    }

    private static int extractDrawableColor(Drawable d, int depth) {
        if (d == null || depth > 4) return 0;
        if (d instanceof android.graphics.drawable.ColorDrawable) {
            int c = ((android.graphics.drawable.ColorDrawable) d).getColor();
            return android.graphics.Color.alpha(c) >= 128 ? c : 0;
        }
        if (d instanceof GradientDrawable && android.os.Build.VERSION.SDK_INT >= 24) {
            ColorStateList fill = ((GradientDrawable) d).getColor();
            if (fill != null) {
                int c = fill.getDefaultColor();
                if (android.graphics.Color.alpha(c) >= 128) return c;
            }
            int[] cols = ((GradientDrawable) d).getColors();
            if (cols != null && cols.length > 0 && android.graphics.Color.alpha(cols[0]) >= 128) {
                return cols[0];
            }
        }
        if (d instanceof android.graphics.drawable.DrawableWrapper && android.os.Build.VERSION.SDK_INT >= 23) {
            return extractDrawableColor(((android.graphics.drawable.DrawableWrapper) d).getDrawable(), depth + 1);
        }
        if (d instanceof android.graphics.drawable.LayerDrawable) {
            android.graphics.drawable.LayerDrawable ld = (android.graphics.drawable.LayerDrawable) d;
            for (int i = ld.getNumberOfLayers() - 1; i >= 0; i--) {
                int c = extractDrawableColor(ld.getDrawable(i), depth + 1);
                if (c != 0) return c;
            }
        }
        if (d instanceof android.graphics.drawable.DrawableContainer) {
            return extractDrawableColor(d.getCurrent(), depth + 1);
        }
        return 0;
    }

    private static int resolvePillBackground(View tv, int screenW) {
        View cur = tv;
        for (int up = 0; up <= 3 && cur != null; up++) {
            if (cur.getClass().getName().endsWith("RecyclerView")) break;
            if (up > 0 && cur.getWidth() > Math.round(screenW * 0.85f)) break;
            int c = extractDrawableColor(cur.getBackground(), 0);
            if (c != 0) return c;
            android.view.ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return 0;
    }

    private static boolean hasCompactBackground(View tv, float unit, int screenW) {
        View cur = tv;
        for (int up = 0; up <= 2 && cur != null; up++) {
            if (cur.getClass().getName().endsWith("RecyclerView")) break;
            if (cur.getWidth() > 0 && cur.getWidth() <= Math.round(screenW * 0.85f)
                    && cur.getHeight() > 0 && cur.getHeight() <= dp(unit, 56f)
                    && cur.getBackground() != null) {
                return true;
            }
            android.view.ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    private static boolean isInsideCapturedBubble(View tv) {
        View cur = tv;
        synchronized (BUBBLES) {
            for (int up = 0; up <= 3 && cur != null; up++) {
                if (BUBBLES.containsKey(cur)) return true;
                android.view.ViewParent p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
        }
        return false;
    }

    /**
     * Ensures pill/chip/reply button labels in DM chat (e.g. "Ответить" next to media messages)
     * always have readable high-contrast text matching their pill background in Light & Dark Monet.
     */
    private static void fixChatPillContrast(View chat, ProfileM3.Roles r, float unit) {
        int screenW = chat.getResources().getDisplayMetrics().widthPixels;
        View rv = findRecycler(chat, 0);
        if (rv != null) walkPillContrast(rv, r, unit, screenW, 0);
        View quickBar = find(chat, "a3n");
        if (quickBar != null) walkPillContrast(quickBar, r, unit, screenW, 0);
    }

    private static void walkPillContrast(View v, ProfileM3.Roles r, float unit, int screenW, int depth) {
        if (v == null || depth > 10 || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView && !(v instanceof EditText)) {
            TextView tv = (TextView) v;
            CharSequence cs = tv.getText();
            if (cs == null) return;
            String s = cs.toString().trim();
            if (s.length() == 0 || s.matches("^\\d{1,2}:\\d{2}(:\\d{2})?$")) return;
            if (tv.getTextSize() / unit < 10.5f) return;
            if (isInsideCapturedBubble(tv)) return;
            int tc = tv.getCurrentTextColor();
            if ((tc >>> 24) < 128) return;
            int pillBg = resolvePillBackground(tv, screenW);
            if (pillBg != 0) {
                int opaqueBg = pillBg | 0xFF000000;
                int opaqueTc = tc | 0xFF000000;
                if (NavBar.contrast(opaqueTc, opaqueBg) < 4.5f) {
                    tv.setTextColor(readableInkFor(r.ink, opaqueBg, r));
                }
            } else if (r.dark && NavBar.bright(tc | 0xFF000000) < 0.38f && hasCompactBackground(tv, unit, screenW)) {
                tv.setTextColor(readableInkFor(r.ink, r.high, r));
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                walkPillContrast(g.getChildAt(i), r, unit, screenW, depth + 1);
            }
        }
    }

    private static boolean hasStreakName(View v) {
        if (v == null) return false;
        String cn = v.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        if (cn.contains("streak") || cn.contains("flame") || cn.contains("fire") || cn.contains("lottie")) return true;
        String id = entryName(v).toLowerCase(java.util.Locale.ROOT);
        if (id.contains("streak") || id.contains("flame") || id.contains("fire")) return true;
        CharSequence desc = v.getContentDescription();
        if (desc != null) {
            String d = desc.toString().toLowerCase(java.util.Locale.ROOT);
            if (d.contains("streak") || d.contains("flame") || d.contains("fire")) return true;
        }
        return false;
    }

    private static boolean hasNumericStreakSibling(View v) {
        android.view.ViewParent p = v.getParent();
        if (!(p instanceof ViewGroup)) return false;
        ViewGroup g = (ViewGroup) p;
        for (int i = 0; i < g.getChildCount(); i++) {
            View sib = g.getChildAt(i);
            if (sib != v && sib instanceof TextView && sib.getVisibility() == View.VISIBLE) {
                CharSequence cs = ((TextView) sib).getText();
                if (cs != null && cs.toString().trim().matches("^\\d{1,5}\\+?$")) return true;
            }
        }
        return false;
    }

    private static boolean isStreakFlameView(View v) {
        if (v == null) return false;
        if (hasStreakName(v)) return true;
        android.view.ViewParent p = v.getParent();
        if (p instanceof View && !(v instanceof TextView) && hasStreakName((View) p)) return true;
        if (v instanceof ImageView && hasNumericStreakSibling(v)) {
            float unit = v.getResources().getDisplayMetrics().density;
            int maxPx = dp(unit, 36f);
            if (v.getWidth() <= maxPx && v.getHeight() <= maxPx) return true;
        }
        return false;
    }

    private static void clearDrawableTint(Drawable d) {
        if (d == null) return;
        try {
            d.clearColorFilter();
            if (android.os.Build.VERSION.SDK_INT >= 21) d.setTintList(null);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Prevents streak flame icons next to the username in the DM chat header from being tinted or
     * recolored while ensuring the streak count number stays readable.
     */
    private static void protectStreakFlames(View chat, ProfileM3.Roles r, float unit) {
        View holder = find(chat, "dyq");
        if (holder == null) return;
        View avatar = holder.findViewById(id(chat, "lxd"));
        walkStreakFlames(holder, avatar, r, unit, 0);
    }

    private static void walkStreakFlames(View v, View avatar, ProfileM3.Roles r, float unit, int depth) {
        if (v == null || v == avatar || depth > 8 || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof ImageView && isStreakFlameView(v)) {
            ImageView iv = (ImageView) v;
            iv.clearColorFilter();
            if (android.os.Build.VERSION.SDK_INT >= 21) iv.setImageTintList(null);
            clearDrawableTint(iv.getDrawable());
            return;
        }
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            CharSequence cs = tv.getText();
            String s = cs == null ? "" : cs.toString().trim();
            boolean isStreakText = s.matches("^\\d{1,5}\\+?$") || hasStreakName(tv)
                    || (tv.getParent() instanceof View && hasStreakName((View) tv.getParent()));
            if (isStreakText) {
                for (Drawable d : tv.getCompoundDrawablesRelative()) clearDrawableTint(d);
                for (Drawable d : tv.getCompoundDrawables()) clearDrawableTint(d);
                if (s.matches("^\\d{1,5}\\+?$") && NavBar.contrast(tv.getCurrentTextColor() | 0xFF000000, r.ground) < 4.5f) {
                    tv.setTextColor(readableInkFor(r.ink, r.ground, r));
                }
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                walkStreakFlames(g.getChildAt(i), avatar, r, unit, depth + 1);
            }
        }
    }
}
