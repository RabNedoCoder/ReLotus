package cat.narezany.margyt;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Everything known about a video, opened by tapping the date under the author.
 * Reads directly from TikTok's post object and keeps lightweight local history
 * snapshots in memory without any external server calls or telemetry.
 */
final class VideoStats {

    private VideoStats() {}

    static final String EXTRA = "margyt_video_stats";

    /** Opens the stats of a post: from the date under the author, in any feed. */
    static void open(Context context, Object post) {
        if (post == null || context == null) return;
        report(post);
        Intent intent = new Intent(context, SettingsActivity.class);
        intent.putExtra(EXTRA, read(post));
        if (!(context instanceof android.app.Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    // ---------------------------------------------------- local history

    private static final LinkedHashMap<String, ArrayList<long[]>> localHistory =
            new LinkedHashMap<String, ArrayList<long[]>>(64, 0.75f, true) {
                @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, ArrayList<long[]>> eldest) {
                    return size() > 200;
                }
            };

    /** Records a local snapshot for this video (at most once every 10 minutes or when counts change). */
    static void report(Object post) {
        try {
            String aid = NativeRead.aid(post);
            if (aid.length() == 0) return;
            Object stats = NativeRead.get(post, "getStatistics");
            long play = NativeRead.number(NativeRead.get(stats, "getPlayCount"));
            if (play <= 0) return;
            long now = System.currentTimeMillis() / 1000L;
            long digg = NativeRead.number(NativeRead.get(stats, "getDiggCount"));
            long comment = NativeRead.number(NativeRead.get(stats, "getCommentCount"));
            long share = NativeRead.number(NativeRead.get(stats, "getShareCount"));
            long collect = NativeRead.number(NativeRead.get(stats, "getCollectCount"));
            synchronized (localHistory) {
                ArrayList<long[]> list = localHistory.get(aid);
                if (list == null) {
                    list = new ArrayList<long[]>();
                    localHistory.put(aid, list);
                }
                if (!list.isEmpty()) {
                    long[] last = list.get(list.size() - 1);
                    if (now - last[0] < 600 && last[1] == play && last[2] == digg && last[3] == comment) return;
                }
                if (list.size() >= 24) list.remove(0);
                list.add(new long[] {now, play, digg, comment, share, collect});
            }
        } catch (Throwable error) {
            Diary.detail("video stats report: " + error);
        }
    }

    /** The history of a video, oldest first: {t, play, digg, comment, share, collect} each. */
    interface Got { void got(long[][] points); }

    static void history(String aid, Got then) {
        long[][] points;
        synchronized (localHistory) {
            ArrayList<long[]> list = aid == null ? null : localHistory.get(aid);
            points = list == null ? new long[0][] : list.toArray(new long[0][]);
        }
        final long[][] done = points;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> then.got(done));
    }

    // ------------------------------------------------------------ the numbers

    static final String[] COUNTS = {"play", "digg", "comment", "share", "collect", "download", "forward", "repost", "lose", "lose_comment"};
    private static final String[] GETTERS = {"getPlayCount", "getDiggCount", "getCommentCount", "getShareCount", "getCollectCount",
            "getDownloadCount", "getForwardCount", "getRepostCount", "getLoseCount", "getLoseCommentCount"};

    /** What the page shows, copied out of the post: no model object is kept alive. */
    static Bundle read(Object post) {
        Bundle out = new Bundle();
        out.putString("aid", NativeRead.aid(post));
        out.putString("desc", NativeRead.string(NativeRead.get(post, "getDesc")));
        out.putLong("created", NativeRead.number(NativeRead.get(post, "getCreateTime")));
        out.putString("region", NativeRead.string(NativeRead.get(post, "getRegion")));
        out.putString("language", NativeRead.string(NativeRead.get(post, "getDescLanguage")));
        out.putString("share_url", NativeRead.string(NativeRead.get(post, "getShareUrl")));
        out.putLong("type", NativeRead.number(NativeRead.get(post, "getAwemeType")));
        Object ad = NativeRead.get(post, "isAd");
        out.putBoolean("ad", ad instanceof Boolean && (Boolean) ad);
        Object aigc = NativeRead.get(post, "getAigcInfo");
        boolean ai = NativeRead.number(NativeRead.get(aigc, "getAIGCLabelType")) > 0;
        if (!ai && aigc != null) {
            try {
                java.lang.reflect.Field made = aigc.getClass().getDeclaredField("createByAI");
                made.setAccessible(true);
                ai = made.getBoolean(aigc);
            } catch (Throwable ignored) {
            }
        }
        out.putBoolean("ai", ai);
        Object author = NativeRead.get(post, "getAuthor");
        out.putString("author", NativeRead.string(NativeRead.get(author, "getNickname")));
        out.putString("handle", NativeRead.string(NativeRead.get(author, "getUniqueId")));
        out.putString("uid", NativeRead.uid(author));
        out.putLong("followers", NativeRead.number(NativeRead.get(author, "getFollowerCount")));
        Object stats = NativeRead.get(post, "getStatistics");
        for (int i = 0; i < COUNTS.length; i++) out.putLong(COUNTS[i], NativeRead.number(NativeRead.get(stats, GETTERS[i])));
        Object video = NativeRead.get(post, "getVideo");
        out.putLong("duration", NativeRead.number(NativeRead.get(video, "getDuration")));
        out.putLong("width", NativeRead.number(NativeRead.get(video, "getWidth")));
        out.putLong("height", NativeRead.number(NativeRead.get(video, "getHeight")));
        out.putString("ratio", NativeRead.string(NativeRead.get(video, "getRatio")));
        out.putString("format", NativeRead.string(NativeRead.get(video, "getFormat")));
        Object rates = NativeRead.get(video, "getBitRate");
        long best = 0;
        int qualities = 0;
        if (rates instanceof List) {
            for (Object rate : (List<?>) rates) {
                qualities++;
                best = Math.max(best, NativeRead.number(NativeRead.get(rate, "getBitRate")));
            }
        }
        out.putLong("bitrate", best);
        out.putInt("qualities", qualities);
        Object images = NativeRead.get(post, "getImageInfos");
        out.putInt("images", images instanceof List ? ((List<?>) images).size() : 0);
        Object music = NativeRead.get(post, "getMusic");
        out.putString("music", NativeRead.string(NativeRead.get(music, "getMusicName")).length() > 0
                ? NativeRead.string(NativeRead.get(music, "getMusicName")) : NativeRead.string(NativeRead.get(music, "getTitle")));
        out.putString("music_author", NativeRead.string(NativeRead.get(music, "getAuthorName")));
        Object challenges = NativeRead.get(post, "getChallengeList");
        ArrayList<String> tags = new ArrayList<>();
        if (challenges instanceof List) {
            for (Object one : (List<?>) challenges) {
                String name = NativeRead.string(NativeRead.get(one, "getChallengeName"));
                if (name.length() > 0) tags.add(name);
            }
        }
        java.util.regex.Matcher hash = java.util.regex.Pattern.compile("#([\\p{L}\\p{N}_]+)")
                .matcher(NativeRead.string(NativeRead.get(post, "getDesc")));
        while (hash.find()) {
            boolean known = false;
            for (String tag : tags) if (tag.equalsIgnoreCase(hash.group(1))) { known = true; break; }
            if (!known) tags.add(hash.group(1));
        }
        out.putStringArrayList("tags", tags);
        return out;
    }
}
