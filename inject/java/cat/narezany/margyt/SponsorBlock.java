package cat.narezany.margyt;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Local SponsorBlock for Re:lotus: skips user-marked sponsor segments in videos
 * without any external server calls or telemetry, and draws marked stretches on
 * the seekbar with an undo pill when a segment is skipped.
 */
final class SponsorBlock {

    private SponsorBlock() {}

    static final String KEY_SKIP = "sb_skip", KEY_MARKS = "sb_marks", KEY_ON = "sb_on";

    private static String pick(String russian, String ukrainian, String english) {
        int lang = Text.language3();
        return lang == 1 ? ukrainian : lang == 2 ? english : russian;
    }

    /** The whole of it: on unless switched off. */
    static boolean enabled() {
        return flag(KEY_ON, true);
    }

    static boolean skipOn() {
        return flag(KEY_SKIP, true);
    }

    static boolean marksOn() {
        return flag(KEY_MARKS, true);
    }

    private static boolean flag(String key, boolean otherwise) {
        try {
            return AccountAppearance.prefs(Margy.context()).getBoolean(key, otherwise);
        } catch (Throwable ignored) {
            return otherwise;
        }
    }

    static void set(String key, boolean on) {
        try {
            AccountAppearance.prefs(Margy.context()).edit().putBoolean(key, on).apply();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ local segment storage

    private static final Map<String, long[][]> known = new LinkedHashMap<String, long[][]>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, long[][]> eldest) {
            return size() > 400;
        }
    };
    private static final Set<Long> allowed = new HashSet<Long>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService worker = Executors.newSingleThreadExecutor(quiet());
    private static volatile boolean loaded;
    private static long nextId = 1L;
    private static boolean ticking;

    private static java.util.concurrent.ThreadFactory quiet() {
        return work -> {
            Thread thread = new Thread(() -> {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                work.run();
            }, "relotus-sponsor");
            thread.setDaemon(true);
            return thread;
        };
    }

    private static java.io.File segmentsFile() {
        Context ctx = Margy.context();
        return ctx == null ? null : new java.io.File(ctx.getFilesDir(), "relotus-sb-segments.json");
    }

    private static void ensureLoaded() {
        if (loaded) return;
        synchronized (SponsorBlock.class) {
            if (loaded) return;
            loaded = true;
            try {
                java.io.File file = segmentsFile();
                if (file == null || !file.exists()) return;
                byte[] bytes = Net.read(file);
                if (bytes == null || bytes.length == 0) return;
                JSONObject root = new JSONObject(new String(bytes, "UTF-8"));
                Iterator<String> keys = root.keys();
                while (keys.hasNext()) {
                    String aid = keys.next();
                    JSONArray list = root.optJSONArray(aid);
                    if (list == null || list.length() == 0) continue;
                    long[][] parts = parse(list);
                    known.put(aid, parts);
                    for (long[] p : parts) {
                        if (p.length >= 3 && p[2] >= nextId) nextId = p[2] + 1;
                    }
                }
            } catch (Throwable error) {
                Diary.note("sponsor load: " + error);
            }
        }
    }

    private static void persist() {
        final JSONObject snapshot = new JSONObject();
        synchronized (SponsorBlock.class) {
            for (Map.Entry<String, long[][]> entry : known.entrySet()) {
                long[][] parts = entry.getValue();
                if (parts == null || parts.length == 0) continue;
                try {
                    JSONArray arr = new JSONArray();
                    for (long[] part : parts) {
                        JSONArray one = new JSONArray();
                        one.put(part[0]);
                        one.put(part[1]);
                        one.put(part.length >= 3 ? part[2] : 0L);
                        arr.put(one);
                    }
                    snapshot.put(entry.getKey(), arr);
                } catch (Throwable ignored) {
                }
            }
        }
        worker.execute(() -> {
            try {
                java.io.File file = segmentsFile();
                if (file != null) Net.save(file, snapshot.toString().getBytes("UTF-8"));
            } catch (Throwable error) {
                Diary.note("sponsor save: " + error);
            }
        });
    }

    private static long[][] parse(JSONArray list) {
        if (list == null) return new long[0][];
        long[][] out = new long[list.length()][];
        for (int i = 0; i < list.length(); i++) {
            JSONArray one = list.optJSONArray(i);
            if (one == null || one.length() < 2) {
                out[i] = new long[] {0, 0, 0};
            } else {
                out[i] = new long[] {one.optLong(0), one.optLong(1), one.optLong(2, nextId++)};
            }
        }
        return out;
    }

    static synchronized long[][] partsOf(String aid) {
        ensureLoaded();
        return aid == null ? null : known.get(aid);
    }

    private static void addLocalSegment(String aid, long start, long stop) {
        if (aid == null || aid.length() == 0 || stop <= start) return;
        ensureLoaded();
        synchronized (SponsorBlock.class) {
            long[][] had = known.get(aid);
            ArrayList<long[]> all = new ArrayList<long[]>();
            if (had != null) java.util.Collections.addAll(all, had);
            long id = nextId++;
            all.add(new long[] {start, stop, id});
            known.put(aid, all.toArray(new long[0][]));
            allowed.remove(id);
        }
        persist();
        wake();
    }

    private static void removeLocalSegment(String aid, long id) {
        if (aid == null || aid.length() == 0) return;
        ensureLoaded();
        synchronized (SponsorBlock.class) {
            long[][] had = known.get(aid);
            if (had == null) return;
            ArrayList<long[]> kept = new ArrayList<long[]>();
            for (long[] part : had) {
                if (part[2] != id) kept.add(part);
            }
            if (kept.isEmpty()) known.remove(aid);
            else known.put(aid, kept.toArray(new long[0][]));
        }
        persist();
    }

    private static void wake() {
        main.post(() -> {
            if (!ticking && enabled()) {
                ticking = true;
                main.post(tick);
            }
        });
    }

    /** A video began to play. */
    static void playing(String aid) {
        if (aid == null || aid.length() == 0 || !enabled()) return;
        ensureLoaded();
        long[][] parts = partsOf(aid);
        if (parts != null && parts.length > 0 && !ticking) {
            ticking = true;
            main.post(tick);
        }
    }

    // ------------------------------------------------------------ skipping

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            long next = -1L;
            try {
                next = look();
            } catch (Throwable ignored) {
            }
            if (next < 0) {
                ticking = false;
                return;
            }
            main.postDelayed(this, next);
        }
    };

    /** Looks where the video is; returns how soon to look again. */
    private static long look() {
        if (!enabled() || !skipOn() || Watch.here() == null) return -1;
        Object manager = PlayerTools.manager();
        String aid = PlayerTools.aid();
        long[][] parts = partsOf(aid);
        if (manager == null || parts == null || parts.length == 0) return -1;
        long position = PlayerTools.position(manager), length = PlayerTools.duration(manager);
        if (position < 0 || length <= 0) return 300L;
        for (long[] part : parts) {
            if (allowed.contains(part[2])) continue;
            if (position >= part[0] && position < part[1] - 400) {
                long to = Math.min(length - 1, part[1]);
                PlayerTools.seekTo(manager, to, length);
                undo(aid, part);
                return 600L;
            }
        }
        return 150L;
    }

    /** Undo pill shown for a few seconds over the video. */
    private static void undo(final String aid, final long[] part) {
        Activity activity = Watch.here();
        if (activity == null) return;
        final ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        View old = decor.findViewWithTag(TAG_UNDO);
        if (old != null) decor.removeView(old);

        Skin skin = Skin.remembered(activity);
        ProfileM3.Roles roles = ProfileM3.rolesFor(skin.page);
        int bg = roles.surfaceHighest | 0xFF000000;
        int fg = roles.ink | 0xFF000000;
        if (Expressive.ratio(fg, bg) < 4.5) {
            fg = roles.dark ? 0xFFFFFFFF : 0xFF161823;
        }

        final TextView pill = new TextView(activity);
        pill.setTag(TAG_UNDO);
        float unit = activity.getResources().getDisplayMetrics().density;
        pill.setText(pick("Реклама пропущена", "Рекламу пропущено", "Sponsor skipped")
                + "  ·  " + pick("Вернуть", "Повернути", "Undo"));
        pill.setTextColor(fg);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        pill.setPadding(Math.round(18 * unit), Math.round(10 * unit), Math.round(18 * unit), Math.round(10 * unit));
        GradientDrawable ground = new GradientDrawable();
        ground.setColor(bg);
        ground.setStroke(Math.max(1, Math.round(unit)), roles.outlineVariant);
        ground.setCornerRadius(24 * unit);
        pill.setBackground(ground);
        pill.setElevation(6 * unit);
        Fonts.apply(pill);
        pill.setOnClickListener(v -> {
            allowed.add(part[2]);
            Object manager = PlayerTools.manager();
            if (manager != null && aid.equals(PlayerTools.aid())) {
                PlayerTools.seekTo(manager, part[0], PlayerTools.duration(manager));
            }
            decor.removeView(pill);
        });
        FrameLayout.LayoutParams place = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        place.bottomMargin = Math.round(150 * unit);
        decor.addView(pill, place);
        pill.setAlpha(0f);
        pill.animate().alpha(1f).setDuration(180).start();
        pill.postDelayed(() -> pill.animate().alpha(0f).setDuration(240).withEndAction(() -> decor.removeView(pill)).start(), 4000);
    }

    private static final String TAG_UNDO = "relotus-sponsor-undo";

    // ------------------------------------------------------------ red on the bar

    private static final int TAG_MARKED = 0x7e0c0450;
    private static long lookedForBars;

    static void attach(Activity activity) {
        if (Version.LITE || activity == null || !activity.getClass().getName().equals("com.ss.android.ugc.aweme.main.MainActivity")) return;
        final View root = activity.getWindow().getDecorView();
        if (root.getTag(TAG_MARKED) != null) return;
        root.setTag(TAG_MARKED, Boolean.TRUE);
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - lookedForBars < 400L) return;
            lookedForBars = now;
            try {
                bars(root, 0);
            } catch (Throwable ignored) {
            }
        });
    }

    private static void bars(View view, int depth) {
        if (view == null || depth > 40) return;
        if (view instanceof SeekBar) {
            if (view.getTag(TAG_MARKED) == null) {
                view.setTag(TAG_MARKED, Boolean.TRUE);
                view.getOverlay().add(new SegmentOverlay((SeekBar) view));
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) bars(group.getChildAt(i), depth + 1);
        }
    }

    /** The marked segments of the video playing, drawn on its seekbar. */
    private static final class SegmentOverlay extends Drawable {
        private final WeakReference<SeekBar> bar;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();

        SegmentOverlay(SeekBar bar) {
            this.bar = new WeakReference<SeekBar>(bar);
            setBounds(0, 0, 20000, 20000);
            paint.setColor(0xFFFF3B3B);
        }

        @Override public void draw(Canvas canvas) {
            SeekBar seek = bar.get();
            if (seek == null || !enabled() || !marksOn() || !seek.isShown()) return;
            Object manager = PlayerTools.manager();
            long[][] parts = partsOf(PlayerTools.aid());
            if (manager == null || parts == null || parts.length == 0) return;
            long length = PlayerTools.duration(manager);
            if (length <= 0) return;
            float left = seek.getPaddingLeft(), right = seek.getWidth() - seek.getPaddingRight();
            float middle = seek.getHeight() / 2f, half = seek.getResources().getDisplayMetrics().density * 1.6f;
            for (long[] part : parts) {
                float a = left + (right - left) * Math.min(1f, part[0] / (float) length);
                float b = left + (right - left) * Math.min(1f, part[1] / (float) length);
                box.set(a, middle - half, Math.max(a + half, b), middle + half);
                canvas.drawRoundRect(box, half, half, paint);
            }
        }

        @Override public void setAlpha(int alpha) {}

        @Override public void setColorFilter(ColorFilter filter) {}

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ------------------------------------------------------------ marking

    /** A post of photos, which has no advert read out to skip. */
    static boolean photos(Object post) {
        if (post == null) return false;
        if (NativeRead.get(post, "getPhotoModeImageInfo") != null) return true;
        Object images = NativeRead.get(post, "getImageInfos");
        return images instanceof java.util.List && !((java.util.List<?>) images).isEmpty();
    }

    /** From the video's menu: mark where the advert is, or remove a saved segment. */
    static void mark(final Context context, final Object post) {
        final String aid = NativeRead.aid(post);
        if (aid.length() == 0) {
            Screen.say(Text.VIDEO_NOT_READY);
            return;
        }
        final Object manager = aid.equals(PlayerTools.aid()) ? PlayerTools.manager() : null;
        long knownLen = manager == null ? 0 : PlayerTools.duration(manager);
        if (knownLen <= 0) knownLen = NativeRead.number(NativeRead.get(NativeRead.get(post, "getVideo"), "getDuration"));
        final long length = knownLen;
        long now = manager == null ? 0 : Math.max(0, PlayerTools.position(manager));
        if (length <= 0) {
            Screen.say(Text.PLAYER_NOT_READY);
            return;
        }
        final Marker marker = new Marker(context, post, length, Math.max(0, now - 1000), Math.min(length, now + 9000));
        Panel panel = Panel.with(context, Skin.remembered(context), pick("Где реклама", "Де реклама", "Mark sponsor segment"));
        panel.text(pick(
                "Потяни красные края к началу и концу рекламы и нажми кнопку воспроизведения, чтобы послушать отрывок.",
                "Потягни червоні краї до початку й кінця реклами та натисни кнопку відтворення, щоб прослухати уривок.",
                "Drag the red handles to the start and end of the sponsor segment and press play to preview it."));
        panel.view(marker);
        long[][] parts = partsOf(aid);
        if (parts != null) {
            for (final long[] part : parts) {
                panel.item("block", pick("Удалить отрезок", "Видалити відрізок", "Remove segment"),
                        pick("с", "з", "from") + " " + time(part[0]) + " " + pick("до", "до", "to") + " " + time(part[1]),
                        () -> {
                            removeLocalSegment(aid, part[2]);
                            Screen.say(pick("Отрезок удалён", "Відрізок видалено", "Segment removed"));
                        });
            }
        }
        panel.primary(pick("Сохранить", "Зберегти", "Save"), () -> {
            addLocalSegment(aid, marker.range.start, marker.range.stop);
            Screen.say(pick("Готово, отрезок будет пропускаться", "Готово, відрізок буде пропускатися", "Saved, segment will be skipped"));
        });
        panel.quiet(Text.CLOSE, null);
        panel.show();
    }

    static String time(long ms) {
        long s = ms / 1000;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    // ------------------------------------------------------------ the video's frames

    static final class Frames {
        final java.io.File file;
        private android.media.MediaMetadataRetriever reader;
        private final ExecutorService frameWorker = Executors.newSingleThreadExecutor(quiet());
        private final android.util.LruCache<Long, android.graphics.Bitmap> kept = new android.util.LruCache<Long, android.graphics.Bitmap>(48);
        volatile boolean ready, failed;
        private final long[] wanted = {-1, -1};
        private final int width;

        Frames(Context context, final Object post, final Runnable changed) {
            String aid = NativeRead.aid(post);
            file = new java.io.File(context.getCacheDir(), "relotus-sb-" + aid + ".mp4");
            width = Math.round(context.getResources().getDisplayMetrics().density * 180);
            frameWorker.execute(() -> {
                try {
                    if (!fetchSmallest(post, file)) throw new java.io.IOException("no file");
                    android.media.MediaMetadataRetriever opened = new android.media.MediaMetadataRetriever();
                    opened.setDataSource(file.getAbsolutePath());
                    reader = opened;
                    ready = true;
                } catch (Throwable error) {
                    failed = true;
                    Diary.note("sponsor frames: " + error);
                }
                main.post(changed);
            });
        }

        android.graphics.Bitmap at(final long ms, final boolean exact, final boolean strip, final Runnable changed) {
            final long key = (ms / (exact ? 100 : 500)) * 2 + (exact ? 1 : 0);
            final int lane = strip ? 1 : 0;
            android.graphics.Bitmap knownFrame = kept.get(key);
            if (knownFrame != null || !ready) return knownFrame;
            if (wanted[lane] == key) return null;
            wanted[lane] = key;
            frameWorker.execute(() -> {
                if (wanted[lane] != key && !exact) return;
                try {
                    android.media.MediaMetadataRetriever r = reader;
                    if (r == null) return;
                    int option = exact ? android.media.MediaMetadataRetriever.OPTION_CLOSEST : android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC;
                    android.graphics.Bitmap frame = android.os.Build.VERSION.SDK_INT >= 27
                            ? r.getScaledFrameAtTime(ms * 1000L, option, width, width * 2)
                            : r.getFrameAtTime(ms * 1000L, option);
                    if (frame != null) kept.put(key, frame);
                } catch (Throwable ignored) {
                }
                if (wanted[lane] == key) wanted[lane] = -1;
                main.post(changed);
            });
            return null;
        }

        void close() {
            frameWorker.execute(() -> {
                try {
                    if (reader != null) reader.release();
                } catch (Throwable ignored) {
                }
                reader = null;
                file.delete();
            });
            frameWorker.shutdown();
        }
    }

    static boolean fetchSmallest(Object post, java.io.File into) {
        if (into.length() > 0) return true;
        Object video = NativeRead.get(post, "getVideo");
        Object smallest = DownloadQuality.video(video, NativeRead.get(video, "getPlayAddr"), 2);
        for (String address : DownloadQuality.all(smallest)) {
            if (Net.download(address, into, null)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ the marker

    static final class Marker extends android.widget.LinearLayout {
        final Frames frames;
        final Range range;
        final Preview preview;

        Marker(Context context, Object post, long length, long start, long stop) {
            super(context);
            setOrientation(VERTICAL);
            frames = new Frames(context, post, this::refresh);
            preview = new Preview(context, this);
            range = new Range(context, length, start, stop, this);
            addView(preview, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(236 * getResources().getDisplayMetrics().density)));
            addView(range, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        void refresh() {
            preview.refresh();
            range.invalidate();
        }

        void edge(long at, boolean moving, boolean isStart) {
            preview.still(at, !moving, isStart);
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            preview.release();
            frames.close();
        }
    }

    private static final class PauseDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bar = new RectF();

        PauseDrawable(int color) {
            paint.setColor(color);
        }

        @Override public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float w = b.width(), h = b.height();
            float barW = w * 0.22f, barH = h * 0.56f;
            float top = b.top + (h - barH) / 2f;
            float left1 = b.left + w * 0.24f;
            float left2 = b.left + w * 0.54f;
            float r = barW * 0.35f;
            bar.set(left1, top, left1 + barW, top + barH);
            canvas.drawRoundRect(bar, r, r, paint);
            bar.set(left2, top, left2 + barW, top + barH);
            canvas.drawRoundRect(bar, r, r, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    static final class Preview extends FrameLayout implements android.view.TextureView.SurfaceTextureListener {
        private final Marker marker;
        private final android.view.TextureView screen;
        private final ImageView picture, button;
        private final TextView caption;
        private final Drawable playGlyph, pauseGlyph;
        private android.media.MediaPlayer player;
        private boolean prepared, playing, preparing;
        private android.view.Surface surface;
        private long shown;
        private boolean shownStart = true, exact = true;
        private final android.media.AudioManager audio;
        private Object focus;

        Preview(Context context, Marker marker) {
            super(context);
            this.marker = marker;
            float d = context.getResources().getDisplayMetrics().density;
            audio = (android.media.AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            Skin skin = Skin.remembered(context);
            ProfileM3.Roles roles = ProfileM3.rolesFor(skin.page);

            FrameLayout box = new FrameLayout(context);
            GradientDrawable round = new GradientDrawable();
            round.setColor(0xFF000000);
            round.setCornerRadius(14 * d);
            box.setBackground(round);
            box.setClipToOutline(true);
            box.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
            screen = new android.view.TextureView(context);
            screen.setSurfaceTextureListener(this);
            box.addView(screen, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            picture = new ImageView(context);
            picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
            box.addView(picture, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            playGlyph = SettingsGlyph.make("play_arrow", 0xFFFFFFFF);
            pauseGlyph = new PauseDrawable(0xFFFFFFFF);
            button = new ImageView(context);
            button.setImageDrawable(playGlyph);
            int pad = Math.round(13 * d);
            button.setPadding(pad, pad, pad, pad);
            button.setContentDescription(pick("Воспроизвести", "Відтворити", "Play"));
            GradientDrawable disc = new GradientDrawable();
            disc.setShape(GradientDrawable.OVAL);
            disc.setColor(0xA6000000);
            button.setBackground(disc);
            box.addView(button, new LayoutParams(Math.round(54 * d), Math.round(54 * d), Gravity.CENTER));
            int h = Math.round(200 * d), w = Math.round(h * 9f / 16f);
            addView(box, new LayoutParams(w, h, Gravity.CENTER_HORIZONTAL | Gravity.TOP));

            caption = new TextView(context);
            caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            caption.setGravity(Gravity.CENTER);
            caption.setTextColor(roles.ink);
            Fonts.apply(caption);
            addView(caption, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
            box.setOnClickListener(v -> {
                if (playing) pause(); else play();
            });
            shown = marker == null ? 0 : -1;
        }

        void refresh() {
            if (shown < 0) shown = marker.range.start;
            if (!playing) {
                android.graphics.Bitmap frame = marker.frames.at(shown, exact, false, marker::refresh);
                if (frame == null && exact) frame = marker.frames.at(shown, false, false, marker::refresh);
                if (frame != null) picture.setImageBitmap(frame);
            }
            if (!marker.frames.ready && !marker.frames.failed) {
                caption.setText(pick("Загружаю кадры...", "Завантажую кадри...", "Loading frames..."));
            } else if (marker.frames.failed) {
                caption.setText(pick("Кадры недоступны", "Кадри недоступні", "Frames unavailable"));
            } else if (!playing) {
                caption.setText((shownStart ? pick("Начало", "Початок", "Start") : pick("Конец", "Кінець", "End")) + " · " + time(shown));
            }
            if (marker.frames.ready && player == null && surface != null) open();
        }

        void still(long at, boolean settled, boolean isStart) {
            if (playing) pause();
            shown = at;
            shownStart = isStart;
            exact = settled;
            picture.setVisibility(VISIBLE);
            refresh();
        }

        private void open() {
            if (preparing || player != null) return;
            preparing = true;
            try {
                android.media.MediaPlayer made = new android.media.MediaPlayer();
                made.setDataSource(marker.frames.file.getAbsolutePath());
                made.setSurface(surface);
                made.setOnPreparedListener(mp -> prepared = true);
                made.setOnErrorListener((mp, what, extra) -> {
                    prepared = false;
                    return true;
                });
                made.prepareAsync();
                player = made;
            } catch (Throwable error) {
                Diary.note("sponsor preview: " + error);
            }
        }

        private final Runnable watch = new Runnable() {
            @Override public void run() {
                if (!playing || player == null) return;
                long at = player.getCurrentPosition();
                caption.setText(pick("Играет", "Грає", "Playing") + " · " + time(at));
                if (at >= marker.range.stop) {
                    pause();
                    return;
                }
                postDelayed(this, 50);
            }
        };

        private void play() {
            if (!prepared || player == null) {
                Screen.say(pick("Секунду, видео ещё загружается", "Секунду, відео ще завантажується", "One second, video is still loading"));
                return;
            }
            try {
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    android.media.AudioFocusRequest asked = new android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).build();
                    audio.requestAudioFocus(asked);
                    focus = asked;
                    player.seekTo(marker.range.start, android.media.MediaPlayer.SEEK_CLOSEST);
                } else {
                    player.seekTo((int) marker.range.start);
                }
                player.start();
                playing = true;
                picture.setVisibility(INVISIBLE);
                button.setImageDrawable(pauseGlyph);
                post(watch);
            } catch (Throwable error) {
                Diary.note("sponsor play: " + error);
            }
        }

        private void pause() {
            playing = false;
            removeCallbacks(watch);
            try {
                if (player != null && player.isPlaying()) player.pause();
            } catch (Throwable ignored) {
            }
            letGo();
            button.setImageDrawable(playGlyph);
            picture.setVisibility(VISIBLE);
            refresh();
        }

        private void letGo() {
            if (focus != null && android.os.Build.VERSION.SDK_INT >= 26) audio.abandonAudioFocusRequest((android.media.AudioFocusRequest) focus);
            focus = null;
        }

        void release() {
            playing = false;
            removeCallbacks(watch);
            letGo();
            try {
                if (player != null) player.release();
            } catch (Throwable ignored) {
            }
            player = null;
        }

        @Override public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture texture, int w, int h) {
            surface = new android.view.Surface(texture);
            if (marker.frames.ready) open();
        }

        @Override public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture texture, int w, int h) {}

        @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture texture) {
            release();
            return true;
        }

        @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture texture) {}
    }

    static final class Range extends View {
        final long length;
        long start, stop;
        private final Marker marker;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final android.graphics.Rect from = new android.graphics.Rect();
        private final float d;
        private int held = -1;

        Range(Context context, long length, long start, long stop, Marker marker) {
            super(context);
            this.length = length;
            this.start = start;
            this.stop = Math.max(start + 1000, stop);
            this.marker = marker;
            d = context.getResources().getDisplayMetrics().density;
            words.setTextAlign(Paint.Align.CENTER);
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), Math.round(104 * d));
        }

        private float left() { return 16 * d; }

        private float right() { return getWidth() - 16 * d; }

        private float x(long ms) { return left() + (right() - left()) * ms / (float) length; }

        private long ms(float x) { return Math.max(0, Math.min(length, Math.round((x - left()) / (right() - left()) * length))); }

        private void picture(Canvas canvas, android.graphics.Bitmap frame, RectF into) {
            if (frame == null) {
                paint.setColor(0x33808080);
                canvas.drawRect(into, paint);
                return;
            }
            float scale = Math.max(into.width() / frame.getWidth(), into.height() / frame.getHeight());
            float w = into.width() / scale, h = into.height() / scale;
            int x0 = Math.round((frame.getWidth() - w) / 2f), y0 = Math.round((frame.getHeight() - h) / 2f);
            from.set(x0, y0, Math.round(x0 + w), Math.round(y0 + h));
            paint.setColor(0xFFFFFFFF);
            canvas.drawBitmap(frame, from, into, paint);
        }

        @Override protected void onDraw(Canvas canvas) {
            Skin skin = Skin.remembered(getContext());
            float top = 12 * d, sh = 56 * d;
            int many = Math.max(4, Math.round((right() - left()) / (34 * d)));
            float each = (right() - left()) / many;
            for (int i = 0; i < many; i++) {
                long t = (long) ((i + 0.5f) * length / many);
                picture(canvas, marker.frames.at(t, false, true, marker::refresh), new RectF(left() + i * each, top, left() + (i + 1) * each, top + sh));
            }
            paint.setColor(0x99000000);
            canvas.drawRect(left(), top, x(start), top + sh, paint);
            canvas.drawRect(x(stop), top, right(), top + sh, paint);
            paint.setColor(0xFFFF3B3B);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3 * d);
            canvas.drawRect(x(start), top + 1.5f * d, x(stop), top + sh - 1.5f * d, paint);
            paint.setStyle(Paint.Style.FILL);
            for (long edge : new long[] {start, stop}) {
                box.set(x(edge) - 7 * d, top - 4 * d, x(edge) + 7 * d, top + sh + 4 * d);
                canvas.drawRoundRect(box, 5 * d, 5 * d, paint);
                paint.setColor(0xFFFFFFFF);
                box.set(x(edge) - 1.5f * d, top + sh / 2f - 10 * d, x(edge) + 1.5f * d, top + sh / 2f + 10 * d);
                canvas.drawRoundRect(box, 1.5f * d, 1.5f * d, paint);
                paint.setColor(0xFFFF3B3B);
            }
            words.setColor(skin.muted());
            words.setTextSize(13 * d);
            canvas.drawText(pick("с", "з", "from") + " " + time(start) + " " + pick("до", "до", "to") + " " + time(stop),
                    getWidth() / 2f, top + sh + 26 * d, words);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    held = Math.abs(x - x(start)) <= Math.abs(x - x(stop)) ? 0 : 1;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    // falls through
                case MotionEvent.ACTION_MOVE:
                    long at = ms(x);
                    if (held == 0) start = Math.min(at, stop - 1000);
                    else if (held == 1) stop = Math.max(at, start + 1000);
                    marker.edge(held == 0 ? start : stop, true, held == 0);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (held >= 0) marker.edge(held == 0 ? start : stop, false, held == 0);
                    held = -1;
                    invalidate();
                    return true;
            }
            return super.onTouchEvent(event);
        }
    }
}
