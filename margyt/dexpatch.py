"""Rewriting the calls that ask the phone where it is.

Without root there is no Xposed, and without Xposed there is nothing to hook at
runtime -- so the calls are redirected in the bytecode instead. Each one becomes
a static call into the mod:

    invoke-virtual {v0}, Landroid/telephony/TelephonyManager;->getSimCountryIso()Ljava/lang/String;
    invoke-static  {v0}, Lcat/narezany/margyt/Region;->getSimCountryIso(Landroid/telephony/TelephonyManager;)Ljava/lang/String;

The instruction format (35c), the register count and the return type all match,
so nothing around the call has to be renumbered: the receiver just becomes the
first argument.

Targets are found by signature, never by offset or by file name, so a new
TikTok release does not move them. Of the apk's fifty-two dex files, the four
or five that mention telephony at all are the only ones taken apart; the rest
are copied across untouched, which is the difference between a build that takes
minutes and one that takes hours.
"""

from __future__ import annotations

import glob
import os
import re
import struct
import subprocess
from typing import Dict, List, Optional, Tuple

TELEPHONY = "Landroid/telephony/TelephonyManager;"
REGION = "Lcat/narezany/margyt/Region;"
ACCENT = "Lcat/narezany/margyt/Accent;"
DOWNLOAD = "Lcat/narezany/margyt/Download;"
FEED = "Lcat/narezany/margyt/Feed;"

# TikTok's own models. Every name here is a real one, read out of the apk's
# method and field tables rather than guessed, and each is answered by a static
# of ours with the receiver moved into the first argument -- the same 35c
# instruction, the same register count, the same return type.
VIDEO = "Lcom/ss/android/ugc/aweme/feed/model/Video;"
ACL = "Lcom/ss/android/ugc/aweme/feed/model/ACLCommonShare;"
AWEME = "Lcom/ss/android/ugc/aweme/feed/model/Aweme;"
USER = "Lcom/ss/android/ugc/aweme/profile/model/User;"
PROFILE_USER = "Lcom/ss/android/ugc/profile/platform/base/data/UserProfileInfo;"
VIDEO_CONTROL = "Lcom/ss/android/ugc/aweme/feed/model/VideoControl;"
FEED_ITEM_LIST = "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;"
PHOTO_IMAGE = "Lcom/ss/android/ugc/aweme/feed/model/PhotoModeImageUrlModel;"
ACCOUNT_SERVICE = "Lcom/ss/android/ugc/aweme/IAccountUserService;"
ACCOUNT = "Lcat/narezany/margyt/Account;"
COMMENTS = "Lcat/narezany/margyt/Comments;"
RAIL = "Lcat/narezany/margyt/FeedRail;"
RAIL_CLASSES = (
    "Lcom/ss/android/ugc/aweme/feed/assem/digg/VideoDiggAssem;",
    "Lcom/ss/android/ugc/aweme/feed/assem/videocomment/VideoCommentAssem;",
    "Lcom/ss/android/ugc/aweme/feed/favorite/VideoFavoriteAssem;",
    "Lcom/ss/android/ugc/aweme/feed/assem/share/VideoShareAssem;",
)
PLAYER_CONTROLLER="Lcom/ss/android/ugc/aweme/feed/controller/PlayerController;"
REPOST_CLASS="Lcom/ss/android/ugc/aweme/upvote/detail/videorepost/VideoRepostAssem;"
AVATAR_CLASS="Lcom/ss/android/ugc/aweme/feed/assem/avatar/FeedAvatarDefaultAssem;"
PROFILE_CONTAINER="Lcom/ss/android/ugc/profile/platform/base/component/BaseContainerComponent;"
MESSAGE_CLASSES=("Lcom/ss/android/ugc/aweme/im/sdk/chat/messagelist/skeleton/cell/IMSkeletonLayoutReusedUISlotAssem;","Lcom/ss/android/ugc/aweme/im/sdk/chat/messagelist/skeleton/cell/SkeletonLayoutReusedUISlotAssem;")
TUX_SHEET_CLASS="Lcom/bytedance/tux/sheet/sheet/TuxSheet;"
IM_BUBBLE_UTILS_CLASS="Lcom/ss/android/ugc/aweme/im/ui/gradient/IMMessageBubbleUtils;"
APPLOG_UTILS_CLASS="Lcom/ss/android/common/lib/AppLogNewUtils;"
APPLOG_SS_CLASS="Lcom/ss/android/common/applog/AppLog;"
APPLOG_BD_CLASS="Lcom/bytedance/applog/AppLog;"
IES_APPLOGGER_CLASS="Lcom/bytedance/ies/common/IESAppLogger;"
APM_MONITOR_TOOL_CLASS="Lcom/bytedance/apm/agent/monitor/MonitorTool;"
APM_AGENT_IMPL_CLASS="Lcom/bytedance/apm/impl/ApmAgentServiceImpl;"
APPLOG_COLLECTOR_CLASS="Lcom/bytedance/applog/collector/Collector;"
SCREENSHOT_SERVICE_CLASS="Lcom/ss/android/ugc/aweme/screenshot/ScreenShotService;"
SCREENSHOT_TASK_CLASS="Lcom/ss/android/ugc/aweme/legoImpl/task/ScreenShotTask;"
SCREENSHOT_FEEDBACK_TASK_CLASS="Lcom/ss/android/ugc/aweme/legoImpl/task/ScreenShotFeedbackTask;"
SCREENSHOT_SHARE_TASK_CLASS="Lcom/ss/android/ugc/aweme/im/sharepanel/impl/screenshotshare/InternalShareScreenshotTask;"
SCREENSHOT_FEEDBACK_SERVICE_CLASS="Lcom/ss/android/ugc/aweme/feedback/screenshot/ScreenShotFeedbackService;"
SCREENSHOT_MONITOR_CORO_CLASS="LX/0V42;"
SCREENSHOT_IMG_OBSERVER_CLASS="LX/0V4B;"
SCREENSHOT_VID_OBSERVER_CLASS="LX/0V49;"
SCREENSHOT_ALT_OBSERVER_CLASS="LX/1JAL;"
TELEMETRY_CLASSES=(
    APPLOG_UTILS_CLASS,APPLOG_SS_CLASS,APPLOG_BD_CLASS,IES_APPLOGGER_CLASS,
    APM_MONITOR_TOOL_CLASS,APM_AGENT_IMPL_CLASS,APPLOG_COLLECTOR_CLASS,
    SCREENSHOT_SERVICE_CLASS,SCREENSHOT_TASK_CLASS,SCREENSHOT_FEEDBACK_TASK_CLASS,
    SCREENSHOT_SHARE_TASK_CLASS,SCREENSHOT_FEEDBACK_SERVICE_CLASS,
    SCREENSHOT_MONITOR_CORO_CLASS,SCREENSHOT_IMG_OBSERVER_CLASS,
    SCREENSHOT_VID_OBSERVER_CLASS,SCREENSHOT_ALT_OBSERVER_CLASS,
)
PUSH_GUIDE="Lcom/ss/android/ugc/aweme/unifiedauth/push/UniAuthGuidePopupServiceImpl;"
FRIENDS_RESPONSE="Lcom/ss/android/ugc/aweme/relation/model/FriendsListResponse;"
COMMENT_IMAGE = "Lcom/ss/android/ugc/aweme/comment/model/CommentImageStruct;"
COMMENT = "Lcom/ss/android/ugc/aweme/comment/model/Comment;"
COMMENT_STICKER = "Lcom/ss/android/ugc/aweme/comment/model/CommentStickerStruct;"
WATERMARK = "Lcat/narezany/margyt/Watermark;"
FLAGS = "Lcat/narezany/margyt/Flags;"
SOUND = "Lcat/narezany/margyt/Sound;"
BADGE = "Lcat/narezany/margyt/Badge;"
AVATARS = "Lcat/narezany/margyt/Avatars;"
STICKERS = "Lcat/narezany/margyt/Stickers;"
STREAKS = "Lcat/narezany/margyt/Streaks;"
STREAK_DATA = "Lcom/ss/android/ugc/aweme/im/streak/api/StreakData;"
STREAK_SERVICE = "Lcom/ss/android/ugc/aweme/im/streak/api/IStreakService;"
STICKER_ITEM = "Lcom/ss/android/ugc/aweme/im/common/model/StickerItem;"
STICKER_IMAGE = "Lcom/ss/android/ugc/aweme/im/common/model/StickerImage;"
STICKER_BASE = "Lcom/ss/android/ugc/aweme/im/common/model/StickerBase;"
STICKER_CLICK = "Lcom/ss/android/ugc/aweme/im/messagelist/api/ability/MessageListStickerClickAbility;"
STICKER_TEMPLATE = "Lcom/ss/android/ugc/aweme/im/message/template/card/StickerTemplate;"
TEXT_VIEW = "Landroid/widget/TextView;"
# TikTok writes almost everything with its own text view, and a call is
# compiled against the type it is written on -- so a rule that names
# TextView never matches one of these. The mod takes them as TextView all
# the same, which is what they are.
TUX_TEXT = "Lcom/bytedance/tux/input/TuxTextView;"
CHAR_SEQUENCE = "Ljava/lang/CharSequence;"
SEEKBAR = "Lcat/narezany/margyt/Seekbar;"
FONTS = "Lcat/narezany/margyt/Fonts;"
RATE = "Lcat/narezany/margyt/Rate;"
TYPEFACE = "Landroid/graphics/Typeface;"
PAINT_CLASS = "Landroid/graphics/Paint;"
MUSIC = "Lcom/ss/android/ugc/aweme/music/model/Music;"

# A method whose name is real on a class whose name is not. Matching the owner
# would mean writing down an obfuscated name that changes every release, so the
# owner is left open and the receiver arrives as a plain Object -- which is why
# the mod calls the original back by reflection rather than directly.
WILD_SOURCES: List[Tuple[str, str, str, str]] = [
    ("setSeekBarShowType", "(I)V", "(Ljava/lang/Object;I)V", SEEKBAR),
]

# A sticker touched in a conversation.
#
# The interface is MessageListStickerClickAbility and the type it is handed is
# StickerTemplate, both real names -- but a call site names whatever static
# type it is holding, which is the class implementing the interface, so the
# owner is left open. What is written down instead is each method's exact
# shape, obfuscated parameter types and all: those move between releases, and a
# release that moves them leaves the rules matching nothing, which is a feature
# that does not appear rather than an app that breaks.
#
# Everything but the sticker itself arrives as Object -- a reference is a
# reference as far as the verifier is concerned -- which is what keeps a fifth
# obfuscated name out of the mod's own source.
# 47.2.41: the two taps are RQ1 and rP, the sheet is DD2 and now starts from the
# picture itself, the rounded corner is vQ1. What 46.9.42 called Yt1 has no
# counterpart any more.
_TAP = "Landroid/view/View;LX/1AUi;LX/0RoP;" + STICKER_TEMPLATE
_SHEET = ("Lcom/bytedance/lighten/loader/SmartImageView;"
          "Landroidx/fragment/app/FragmentManager;LX/0RoP;" + STICKER_TEMPLATE)
_CORNER = "Lcom/ss/android/ugc/aweme/views/RoundingCornerLayout;" + STICKER_TEMPLATE
_ANY = "Ljava/lang/Object;"

WILD_SOURCES += [
    ("RQ1", "(%s)V" % _TAP, "(%s%s)V" % (_ANY * 4, STICKER_TEMPLATE), STICKERS),
    ("rP", "(%s)V" % _TAP, "(%s%s)V" % (_ANY * 4, STICKER_TEMPLATE), STICKERS),
    ("DD2", "(%s)V" % _SHEET, "(%s%s)V" % (_ANY * 4, STICKER_TEMPLATE), STICKERS),
    ("vQ1", "(%s)V" % _CORNER, "(%s%s)V" % (_ANY * 2, STICKER_TEMPLATE), STICKERS),
]

# TikTok's A/B facade. The class name is real; the method names are what the
# obfuscator made of them in 46.9.42, one per type, each taking the flag's name
# and what to answer when the server said nothing. A release that renames them
# leaves the rules matching nothing, which turns the overrides off and breaks
# no part of the app.
SETTINGS_MANAGER = "Lcom/bytedance/ies/abmock/SettingsManager;"
AB_READERS: List[Tuple[str, str, str]] = [
    ("LIZ", "Ljava/lang/String;Z", "Z"),
    ("LJ", "Ljava/lang/String;I", "I"),
    ("LJFF", "Ljava/lang/String;J", "J"),
    ("LJI", "Ljava/lang/String;Ljava/lang/String;", "Ljava/lang/String;"),
    ("LIZJ", "Ljava/lang/String;F", "F"),
    ("LIZIZ", "Ljava/lang/String;D", "D"),
]
CANVAS = "Landroid/graphics/Canvas;"

# Rules that apply inside one class and nowhere else, found by a string the
# class carries rather than by its name.
#
# The stamp on a saved picture is assembled on the phone -- text and a logo
# drawn into a bitmap of their own -- and then put on the picture with a single
# Canvas.drawBitmap. Redirecting every drawBitmap in the apk would be absurd;
# redirecting the one in the class that builds the label is a rewrite of a
# single instruction. The class is X.0Hnc in 46.9.42 and will be something else
# in 46.10, but the marker in its template stays.
#
# anchor, owner, method, its descriptor, ours, the class ours lives in
# A static TikTok's obfuscation renamed but could not disguise: what it takes
# is the framework's own types and the app's own models, and no other method in
# the apk takes that. The build finds the one class that declares it, writes
# the name down for the mod to hand the call back through, and rewrites every
# call to it. Nothing obfuscated is written here, and a release that shuffles
# the names is simply found again on the next build.
#
# label, the descriptor to look for, what the mod calls it, where that lives
COMMENT_TAP = ("(Landroid/view/View;%s ZLjava/lang/String;Ljava/util/Map;"
               "Ljava/lang/String;)V" % COMMENT_STICKER).replace("; Z", ";Z")

DISCOVERED_STATICS: List[Tuple[str, str, str, str]] = [
    # a sticker in a comment, tapped. In a conversation the tap goes through an
    # interface the mod can name; here it goes to a static on a class with no
    # name worth writing down -- but it takes the view that was touched and the
    # sticker that was in it, and nothing else in the apk takes that pair.
    ("comment sticker tapped", COMMENT_TAP, "stickerTapped", COMMENTS),
]

STICKER_ITEM_D = "Lcom/ss/android/ugc/aweme/im/common/model/StickerItem;"
FUNCTION0 = "Lkotlin/jvm/functions/Function0;"

#: the sheet that opens on a comment's sticker -- Share, Save, Use. Found the
#: same way, by what it takes: a sticker and the view it was touched in. The
#: receiver comes through as an Object and the call is handed back by
#: reflection, so the class it lives on is never written down here either.
COMMENT_SHEET = ("(Ljava/lang/String;%s Landroid/view/View;ZLjava/lang/String;"
                 "Ljava/util/Map;%s %s %s)V"
                 % (STICKER_ITEM_D, FUNCTION0, FUNCTION0, FUNCTION0)).replace(" ", "")

DISCOVERED_VIRTUALS: List[Tuple[str, str, str, str]] = []

# filled in by the build: label -> (owner, the name it carries this release)
FOUND: Dict[str, Tuple[str, str]] = {}


VIEW = "Landroid/view/View;"
LONG_CLICK = "Landroid/view/View$OnLongClickListener;"

ANCHORED_SOURCES: List[Tuple[str, str, str, str, str, str]] = [
    # A sticker in a comment already answers a long press -- TikTok sets its
    # own listener on it. So the mod does not add a gesture, it wraps the one
    # that is there: the press still does what it did, and the offer to save
    # appears beside it.
    #
    # The class is anchored by a line TikTok logs while binding a sticker,
    # which no other class in the apk carries. Anchoring matters here more than
    # anywhere: `setOnLongClickListener` is the framework's, and rewriting
    # every call to it would mean wrapping several thousand unrelated views.
    ("bindSticker: ", VIEW, "setOnLongClickListener",
     "(%s)V" % LONG_CLICK, "(%s%s)V" % (VIEW, LONG_CLICK), COMMENTS),
    # TikTok 47.0.42 has one long-press listener on the comment-row base
    # cell.  The class descriptor is a stable dex string and restricts this
    # rewrite to that row; other long presses (video, profiles, stickers) are
    # deliberately not touched.
    ("Lcom/ss/android/ugc/aweme/commentv2/commentlist/powercell/BaseCommentCell;",
     VIEW, "setOnLongClickListener", "(%s)V" % LONG_CLICK,
     "(%s%s)V" % (VIEW, LONG_CLICK), COMMENTS),
    ("[tiktok_logo]", CANVAS, "drawBitmap",
     "(Landroid/graphics/Bitmap;FFLandroid/graphics/Paint;)V",
     "(%sLandroid/graphics/Bitmap;FFLandroid/graphics/Paint;)V" % CANVAS, WATERMARK),
]

# Most anchors are ordinary text literals.  A class descriptor is also an
# ordinary dex string, though, so it can occur in synthetic listener classes
# that merely *refer* to the cell.  This one must mean the smali declaration
# itself, never a const-class or method parameter elsewhere.
CLASS_ANCHORED_SOURCES = {
    "Lcom/ss/android/ugc/aweme/commentv2/commentlist/powercell/BaseCommentCell;",
}

# TikTok 47.2.41's feed touch listener. The callback below is inserted only in
# this one method after the multi-touch early return; no global touch dispatch
# is rewritten.
#: the release every hook below was written against; any other one is built
#: leniently, skipping what does not match
SUPPORTED_TIKTOK = "48.2.3"
SPEED_TOUCH_CLASS = "LY/ATListenerS400S0100000_41_I1;"
SPEED_EDGE_CLASS = "LX/0B00;"
SPEED_EDGE_METHOD = ".method public final onTouch(Landroid/view/View;Landroid/view/MotionEvent;)Z"
SPEED_TOUCH_METHOD = (
    ".method public static final onTouch$1(LY/ATListenerS400S0100000_41_I1;"
    "Landroid/view/View;Landroid/view/MotionEvent;)Z"
)
SPEED_TOUCH_TARGET = (
    "Lcat/narezany/margyt/SpeedGesture;->onTouch(Ljava/lang/Object;"
    "Landroid/view/View;Landroid/view/MotionEvent;)Z"
)
SPEED_TOUCH_HOOK = """\
    invoke-static {p0, p1, p2}, Lcat/narezany/margyt/SpeedGesture;->onTouch(Ljava/lang/Object;Landroid/view/View;Landroid/view/MotionEvent;)Z
    move-result v0
    if-eqz v0, :margyt_speed_touch_continue
    const/4 v0, 0x1
    return v0
:margyt_speed_touch_continue
"""
STRING = "Ljava/lang/String;"
URL_MODEL = "Lcom/ss/android/ugc/aweme/base/model/UrlModel;"
BOXED_BOOLEAN = "Ljava/lang/Boolean;"
LIST = "Ljava/util/List;"

# owner, method, its descriptor, ours, the class ours lives in
SUBSCRIPTIONS = "Landroid/telephony/SubscriptionManager;"

MODEL_SOURCES: List[Tuple[str, str, str, str, str]] = [
    # How many SIMs the system says are in the phone. Answering the six
    # questions about the card is not enough on a phone with no card in it:
    # the app asks how many there are first, gets nothing, and never asks the
    # rest. These say one, which is what a phone with a card says.
    (TELEPHONY, "getPhoneCount", "()I", "(%s)I" % TELEPHONY, REGION),
    (TELEPHONY, "getActiveModemCount", "()I", "(%s)I" % TELEPHONY, REGION),
    (TELEPHONY, "getPhoneType", "()I", "(%s)I" % TELEPHONY, REGION),
    (SUBSCRIPTIONS, "getActiveSubscriptionInfoCount", "()I",
     "(%s)I" % SUBSCRIPTIONS, REGION),
    # the save button's address: stamped, and the clean one beside it
    (VIDEO, "getDownloadAddr", "()%s" % URL_MODEL, "(%s)%s" % (VIDEO, URL_MODEL), DOWNLOAD),
    # what the post says may be done with it, which TikTok reads before it
    # offers a download at all
    (ACL, "getCode", "()I", "(%s)I" % ACL, DOWNLOAD),
    (ACL, "getShowType", "()I", "(%s)I" % ACL, DOWNLOAD),
    (ACL, "getTranscode", "()I", "(%s)I" % ACL, DOWNLOAD),
    # the ban on saving, on the post and on the account that made it
    (AWEME, "isPreventDownload", "()Z", "(%s)Z" % AWEME, DOWNLOAD),
    (USER, "isPreventDownload", "()Z", "(%s)Z" % USER, DOWNLOAD),
    # the page of the feed, before anything has looked at it
    (FEED_ITEM_LIST, "getItems", "()%s" % LIST, "(%s)%s" % (FEED_ITEM_LIST, LIST), FEED),
    # who is signed in. The mod does not ask -- there is no unobfuscated way to
    # reach the service -- so it listens instead: the app asks often enough,
    # and the answer goes past on its way back.
    (ACCOUNT_SERVICE, "getCurUser", "()%s" % USER,
     "(%s)%s" % (ACCOUNT_SERVICE, USER), ACCOUNT),
    (ACCOUNT_SERVICE, "getCurUserId", "()%s" % STRING,
     "(%s)%s" % (ACCOUNT_SERVICE, STRING), ACCOUNT),
    (ACCOUNT_SERVICE, "getCurSecUserId", "()%s" % STRING,
     "(%s)%s" % (ACCOUNT_SERVICE, STRING), ACCOUNT),
    # which sticker a comment is carrying, read as the comment is bound: the
    # view gets its long press wrapped a moment later, and this is what says
    # what that view is showing
    (COMMENT, "getStickerStruct", "()%s" % COMMENT_STICKER,
     "(Ljava/lang/Object;)%s" % COMMENT_STICKER, COMMENTS),
    (COMMENT_IMAGE, "getCropUrl", "()%s" % URL_MODEL,
     "(%s)%s" % (COMMENT_IMAGE, URL_MODEL), COMMENTS),
    (COMMENT_IMAGE, "getOriginUrl", "()%s" % URL_MODEL,
     "(%s)%s" % (COMMENT_IMAGE, URL_MODEL), COMMENTS),
    # a name, and every place that writes one. The mark rides out on the name
    # and becomes a picture on the way into the view that shows it
    (USER, "getNickname", "()Ljava/lang/String;",
     "(%s)Ljava/lang/String;" % USER, BADGE),
    ("Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMUser;", "getDisplayName", "()Ljava/lang/String;",
     "(Ljava/lang/Object;)Ljava/lang/String;", BADGE),
    ("Lcom/ss/android/ugc/aweme/im/common/model/BaseContact;", "getNickName", "()Ljava/lang/String;",
     "(Ljava/lang/Object;)Ljava/lang/String;", BADGE),
    ("Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMContact;", "getDisplayName", "()Ljava/lang/String;",
     "(Ljava/lang/Object;)Ljava/lang/String;", BADGE),
    ("Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMUser;", "getNickName", "()Ljava/lang/String;",
     "(Ljava/lang/Object;)Ljava/lang/String;", BADGE),
    # and the model a profile switches to once it has finished loading, which
    # is why a badge used to appear while the profile loaded and then go away
    (PROFILE_USER, "getNickname", "()Ljava/lang/String;",
     "(%s)Ljava/lang/String;" % PROFILE_USER, BADGE),

    # the avatar, at the sizes the app actually asks for: the mod does not need
    # to know whose profile is open, only which picture was last wanted
    (USER, "getAvatarLarger", "()%s" % URL_MODEL, "(%s)%s" % (USER, URL_MODEL), AVATARS),
    (USER, "getAvatar300", "()%s" % URL_MODEL, "(%s)%s" % (USER, URL_MODEL), AVATARS),
    (USER, "getAvatarMedium", "()%s" % URL_MODEL, "(%s)%s" % (USER, URL_MODEL), AVATARS),
    (USER, "getAvatarThumb", "()%s" % URL_MODEL, "(%s)%s" % (USER, URL_MODEL), AVATARS),
    # the typeface, wherever TikTok chooses one for itself. Most views never
    # do -- they inherit it -- and those are reached on the way text goes in,
    # which the mod is already standing in for the badges
    (TEXT_VIEW, "setTypeface", "(%s)V" % TYPEFACE,
     "(%s%s)V" % (TEXT_VIEW, TYPEFACE), FONTS),
    (TEXT_VIEW, "setTypeface", "(%sI)V" % TYPEFACE,
     "(%s%sI)V" % (TEXT_VIEW, TYPEFACE), FONTS),
    (TUX_TEXT, "setTypeface", "(%s)V" % TYPEFACE,
     "(%s%s)V" % (TEXT_VIEW, TYPEFACE), FONTS),
    (TUX_TEXT, "setTypeface", "(%sI)V" % TYPEFACE,
     "(%s%sI)V" % (TEXT_VIEW, TYPEFACE), FONTS),
    (PAINT_CLASS, "setTypeface", "(%s)%s" % (TYPEFACE, TYPEFACE),
     "(%s%s)%s" % (PAINT_CLASS, TYPEFACE, TYPEFACE), FONTS),

    # the frame rate TikTok asks the system for, which is how a 120 Hz phone
    # ends up running the feed at 60. A window can only prefer a rate, and an
    # app that keeps asking for another one wins unless it asks through here.
    ("Landroid/view/Surface;", "setFrameRate", "(FI)V",
     "(Landroid/view/Surface;FI)V", RATE),
    ("Landroid/view/Surface;", "setFrameRate", "(FII)V",
     "(Landroid/view/Surface;FII)V", RATE),

    (TEXT_VIEW, "setText", "(%s)V" % CHAR_SEQUENCE,
     "(%s%s)V" % (TEXT_VIEW, CHAR_SEQUENCE), BADGE),
    (TUX_TEXT, "setText", "(%s)V" % CHAR_SEQUENCE,
     "(%s%s)V" % (TEXT_VIEW, CHAR_SEQUENCE), BADGE),
    (TUX_TEXT, "setText", "(%sLandroid/widget/TextView$BufferType;)V" % CHAR_SEQUENCE,
     "(%s%sLandroid/widget/TextView$BufferType;)V" % (TEXT_VIEW, CHAR_SEQUENCE), BADGE),
    (TEXT_VIEW, "setText", "(%sLandroid/widget/TextView$BufferType;)V" % CHAR_SEQUENCE,
     "(%s%sLandroid/widget/TextView$BufferType;)V" % (TEXT_VIEW, CHAR_SEQUENCE), BADGE),


    # Which conversations have a streak going. `StreakData` holds the answer
    # and every one of its fields is named plainly, but nothing in the app ever
    # reads those fields, so there is nothing to listen to there. What the app
    # does do, constantly, is ask its own streak service about a conversation --
    # and `IStreakService` is a real name with real signatures. So the mod
    # listens to the questions instead of the answers: every conversation the
    # app asks about is one the mod can then ask about itself.
    #
    # The two method names are 47.2.41's, not the app's forever. They are the
    # one version-shaped thing in the streak feature, they live here rather
    # than in the Java, and the build counts what each of them matched. The
    # eight that 46.9.42 called J, a0, h0, w, X, Y, l0 and O are gone from the
    # interface and from here.
    (STREAK_SERVICE, ("LJIJJLI", "streakOf"), "(%sZ)%s" % (STRING, STREAK_DATA),
     "(%s%sZ)%s" % (STREAK_SERVICE, STRING, STREAK_DATA), STREAKS),
    (STREAK_SERVICE, ("LJJJI", "showsStreak"), "(%sZ)Z" % STRING,
     "(%s%sZ)Z" % (STREAK_SERVICE, STRING), STREAKS),

    # a sound pulled for copyright: the video stays and these four mute it
    (MUSIC, "available", "()Z", "(%s)Z" % MUSIC, SOUND),
    (MUSIC, "getMusicStatus", "()I", "(%s)I" % MUSIC, SOUND),
    (MUSIC, "isMuteShare", "()Z", "(%s)Z" % MUSIC, SOUND),
    (MUSIC, "getMuteType", "()I", "(%s)I" % MUSIC, SOUND),
]

# Statics of TikTok's own, which is how the flags are actually read: there is
# no receiver, so the instruction keeps its shape and only the class it lands
# in changes -- and the mod calls the original back by the same static.
MODEL_STATICS: List[Tuple[str, str, str, str, str]] = [
    (SETTINGS_MANAGER, (name, "flag"), "(%s)%s" % (args, kind),
     "(%s)%s" % (args, kind), FLAGS)
    for name, args, kind in AB_READERS
]

# 47.2.41 no longer has the legacy 0QeW profile-date gates. Caption
# renderers get a date from the exact post they are binding, without changing
# descriptions read for sharing, storage or comment bodies.
DATES = "Lcat/narezany/margyt/Dates;"
ANCHORED_SOURCES.append(("LX/05td;", "Landroid/widget/ImageView;", "setImageDrawable",
    "(Landroid/graphics/drawable/Drawable;)V",
    "(Landroid/widget/ImageView;Landroid/graphics/drawable/Drawable;)V", "Lcat/narezany/margyt/Heart;"))
CLASS_ANCHORED_SOURCES.add("LX/05td;")

# The image loader's three drawables that cut a picture round: the one that
# fills a path with a bitmap, the one that lays a colour over the corners, and
# the one that is a colour and nothing else. Each adds a circle to a path --
# once for the picture and once for its border -- and each of those is handed
# to the mod, which adds the shape that was chosen.
BRIGHTNESS = "Lcat/narezany/margyt/Brightness;"
# TikTok asks a window for a brightness of its own -- the camera asks for all
# of it -- and every such request is a call to change the window. They all go
# by the mod, which takes the brightness off and passes the rest on.
MODEL_SOURCES.append(("Landroid/view/Window;", "setAttributes",
                      "(Landroid/view/WindowManager$LayoutParams;)V",
                      "(Landroid/view/Window;Landroid/view/WindowManager$LayoutParams;)V", BRIGHTNESS))
WINDOW_LABEL = "Window->setAttributes"

# The player's own answer to "is HDR switched off", which TikTok keeps for an
# accessibility setting. The class has a real name, so this holds from one
# release to the next.
PLAYER_CONFIG = "Lcom/ss/android/ugc/aweme/video/simplayer/PlayerConfigImpl;"
HDR_LABEL = "native hdr switch"
HDR_QUESTION = "%s->flat()Z" % BRIGHTNESS

AVATAR_SHAPE = "Lcat/narezany/margyt/AvatarShape;"
ROUND_DRAWABLES = ("LX/09qG;", "LX/09Nr;", "LX/09F4;")
for anchor in ROUND_DRAWABLES:
    ANCHORED_SOURCES.append((anchor, "Landroid/graphics/Path;", "addCircle",
        "(FFFLandroid/graphics/Path$Direction;)V",
        "(Landroid/graphics/Path;FFFLandroid/graphics/Path$Direction;)V", AVATAR_SHAPE))
    CLASS_ANCHORED_SOURCES.add(anchor)

# A story ring is neither a picture nor anything cut out of a path: it is a
# view laid over the avatar that strokes an arc round an oval -- whole for one
# story, in pieces for several or while one loads. That view's arcs go to the
# mod, which strokes the avatar's shape instead.
STORY_RING = "LX/09Tm;"
ANCHORED_SOURCES.append((STORY_RING, "Landroid/graphics/Canvas;", "drawArc",
    "(Landroid/graphics/RectF;FFZLandroid/graphics/Paint;)V",
    "(Landroid/graphics/Canvas;Landroid/graphics/RectF;FFZLandroid/graphics/Paint;)V", AVATAR_SHAPE))
CLASS_ANCHORED_SOURCES.add(STORY_RING)
# The same ring round the avatar beside a video is another view altogether:
# the box the avatar is in strokes the arcs itself.
FEED_RING = "LX/0LCq;"
STORY_RINGS = (STORY_RING, FEED_RING)
ANCHORED_SOURCES.append((FEED_RING, "Landroid/graphics/Canvas;", "drawArc",
    "(Landroid/graphics/RectF;FFZLandroid/graphics/Paint;)V",
    "(Landroid/graphics/Canvas;Landroid/graphics/RectF;FFZLandroid/graphics/Paint;)V", AVATAR_SHAPE))
CLASS_ANCHORED_SOURCES.add(FEED_RING)
# The ring round the avatar of somebody who is live: a view that draws two
# circles, the coloured ring and the gap inside it, with nothing cut out of a
# path. It is on the profile, beside a video and in a push, and is the same
# class everywhere (the one that cuts the LIVE badge out of it extends it).
LIVE_RING = "LX/08pU;"
ANCHORED_SOURCES.append((LIVE_RING, "Landroid/graphics/Canvas;", "drawCircle",
    "(FFFLandroid/graphics/Paint;)V",
    "(Landroid/graphics/Canvas;FFFLandroid/graphics/Paint;)V", AVATAR_SHAPE))
CLASS_ANCHORED_SOURCES.add(LIVE_RING)
ANCHORED_SOURCES.append(("Lcom/ss/android/ugc/aweme/commentv2/commentlist/powercell/BaseCommentCell;",
    VIEW,"findViewById","(I)Landroid/view/View;","(Landroid/view/View;I)Landroid/view/View;",COMMENTS))
for method in ("setIconRes", "setTintColor"):
    ANCHORED_SOURCES.append(("LX/05td;", "Lcom/bytedance/tux/icon/TuxIconView;", method,
        "(I)V", "(Lcom/bytedance/tux/icon/TuxIconView;I)V", "Lcat/narezany/margyt/Heart;"))

DATE_CAPTIONS = (
    "Lcom/ss/android/ugc/aweme/feed/assem/desc/VideoDescVM;",
    "Lcom/ss/android/ugc/aweme/feed/assem/desc/VideoDescAssem;",
    "Lcom/ss/android/ugc/aweme/feed/assem/desc/LandscapeVideoDescVM;",
    "Lcom/ss/android/ugc/aweme/search/arch/v2/protocol/card/components/mediaplayer/components/desc/ui/SearchMediaTextDescAssem;",
)
for anchor in DATE_CAPTIONS:
    ANCHORED_SOURCES.append((anchor, AWEME, "getDesc", "()Ljava/lang/String;",
                             "(Ljava/lang/Object;)Ljava/lang/String;", DATES))
    CLASS_ANCHORED_SOURCES.add(anchor)

# The same verified readers can be invoked through the concrete implementation.
MODEL_SOURCES += [("Lcom/ss/android/ugc/aweme/im/streak/impl/StreakService;",name,original,replacement,target)
    for owner,name,original,replacement,target in list(MODEL_SOURCES)
    if owner==STREAK_SERVICE and isinstance(name,tuple) and name[0] in ("LJIJJLI","LJJJI")]
MODEL_SOURCES.append(("Landroid/app/Dialog;","show","()V","(Landroid/app/Dialog;)V","Lcat/narezany/margyt/DownloadChoice;"))

MODEL_SOURCES.append((VIEW,"setVisibility","(I)V","(Landroid/view/View;I)V",RAIL))

# and which subscription the system calls the default, which is -1 when there
# is no card at all -- code that asks usually gives up on the spot
MODEL_STATICS += [
    (SUBSCRIPTIONS, "getDefaultDataSubscriptionId", "()I", "()I", REGION),
    (SUBSCRIPTIONS, "getDefaultVoiceSubscriptionId", "()I", "()I", REGION),
    (SUBSCRIPTIONS, "getDefaultSmsSubscriptionId", "()I", "()I", REGION),
    (SUBSCRIPTIONS, "getActiveDataSubscriptionId", "()I", "()I", REGION),
]

# owner, field, its type, ours, the class ours lives in. A field rather than a
# getter, so the read is an instruction of a different shape and becomes two.
FIELD_SOURCES: List[Tuple[str, str, str, str, str]] = [
    (FEED_ITEM_LIST, "items", LIST, "rawItems", FEED),
    ("Lcom/ss/android/ugc/aweme/search/pages/result/topsearch/core/model/SearchMixFeedList;", "mItems", LIST, "searchItems", FEED),
    (VIDEO_CONTROL, "allowDownload", BOXED_BOOLEAN, "allowDownload", DOWNLOAD),
    # TikTok Lite reads a name off the account itself, with no getter between
    (USER, "nickname", STRING, "nickname", BADGE),
    # a slideshow is not a video and never goes near getDownloadAddr: its
    # images carry the stamp themselves, with the clean one beside them
    # every sticker the app touches, so the settings have something to offer as
    # the one to send. `currentImage()` reads like the right place and is not:
    # five call sites in the whole apk, none of them on the way to a screen.
    # This field is read in a couple of hundred, which is what drawing one
    # actually looks like.
    (STICKER_ITEM, "stickerBase", STICKER_BASE, "stickerBase", STREAKS),
    (PHOTO_IMAGE, "ownerWatermarkImage", URL_MODEL, "ownerWatermarkImage", DOWNLOAD),
    (PHOTO_IMAGE, "userWatermarkImage", URL_MODEL, "userWatermarkImage", DOWNLOAD),
]

# The pink TikTok is built around. Most of the places it is drawn hold it as a
# plain constant in the bytecode, so each of those becomes a call into the mod
# and the colour turns into something a person can change. The build counts
# what it found and stops if the answer is none: a colour picker that changes
# nothing is worse than no colour picker.
TIKTOK_PINK = 0xFFFE2C55

# Colours that arrive through the framework rather than as a constant. Same
# rewrite as the telephony calls: the receiver becomes the first argument.
#
# Reading a colour is only half of it. One that was never read -- computed,
# blended, carried in from somewhere the mod cannot see -- still has to be
# applied to something before it reaches the screen, and the places it can be
# applied are few and have real names. Those are the second half of the list,
# and they are what reaches the parts a resource table never could.
COLOUR_SOURCES: List[Tuple[str, str, str]] = [
    ("Landroid/content/res/Resources;", "getColor",
     "(I)I", "(Landroid/content/res/Resources;I)I"),
    ("Landroid/content/res/Resources;", "getColor",
     "(ILandroid/content/res/Resources$Theme;)I",
     "(Landroid/content/res/Resources;ILandroid/content/res/Resources$Theme;)I"),
    ("Landroid/content/res/TypedArray;", "getColor",
     "(II)I", "(Landroid/content/res/TypedArray;II)I"),
    ("Landroid/content/Context;", "getColor",
     "(I)I", "(Landroid/content/Context;I)I"),

    # A background written in a layout is not a colour by the time the app sees
    # it -- the framework has already wrapped it in a ColorDrawable, and every
    # rule above looks straight past it. This is the way most of TikTok's
    # screens get their background, which is why the comments, the inbox and a
    # conversation kept TikTok's own while everything else moved.
    ("Landroid/content/res/TypedArray;", "getDrawable",
     "(I)Landroid/graphics/drawable/Drawable;",
     "(Landroid/content/res/TypedArray;I)Landroid/graphics/drawable/Drawable;"),
    ("Landroid/view/View;", "setBackgroundResource",
     "(I)V", "(Landroid/view/View;I)V"),

    # where a picture is asked for by number. Nearly all of them are pictures
    # and go straight back out; a background that is one flat colour comes the
    # same way, and that is the one the theme moves
    ("Landroid/content/Context;", "getDrawable",
     "(I)Landroid/graphics/drawable/Drawable;",
     "(Landroid/content/Context;I)Landroid/graphics/drawable/Drawable;"),
    ("Landroid/content/res/Resources;", "getDrawable",
     "(I)Landroid/graphics/drawable/Drawable;",
     "(Landroid/content/res/Resources;I)Landroid/graphics/drawable/Drawable;"),
    ("Landroid/content/res/Resources;", "getDrawable",
     "(ILandroid/content/res/Resources$Theme;)Landroid/graphics/drawable/Drawable;",
     "(Landroid/content/res/Resources;ILandroid/content/res/Resources$Theme;)"
     "Landroid/graphics/drawable/Drawable;"),
    ("Landroid/widget/ImageView;", "setImageResource",
     "(I)V", "(Landroid/widget/ImageView;I)V"),
    ("Landroid/widget/ImageView;", "setImageTintList",
     "(Landroid/content/res/ColorStateList;)V",
     "(Landroid/widget/ImageView;Landroid/content/res/ColorStateList;)V"),

    # A Lottie animation -- the heart, the loading spinners -- is a json file
    # rather than a picture, read as a stream. Which makes it the one thing in
    # a texture pack somebody can edit in a text editor.
    ("Landroid/content/res/Resources;", "openRawResource",
     "(I)Ljava/io/InputStream;",
     "(Landroid/content/res/Resources;I)Ljava/io/InputStream;"),
    ("Landroid/content/res/Resources;", "openRawResource",
     "(ILandroid/util/TypedValue;)Ljava/io/InputStream;",
     "(Landroid/content/res/Resources;ILandroid/util/TypedValue;)Ljava/io/InputStream;"),
    ("Landroid/content/res/AssetManager;", "open",
     "(Ljava/lang/String;)Ljava/io/InputStream;",
     "(Landroid/content/res/AssetManager;Ljava/lang/String;)Ljava/io/InputStream;"),
    ("Landroid/content/res/AssetManager;", "open",
     "(Ljava/lang/String;I)Ljava/io/InputStream;",
     "(Landroid/content/res/AssetManager;Ljava/lang/String;I)Ljava/io/InputStream;"),

    # how far down a view is turned. TikTok fades its own overlay in and out
    # all the time -- when a video pauses, when a panel opens -- and every one
    # of those put back the brightness the mod had taken off
    ("Landroid/view/View;", "setAlpha", "(F)V", "(Landroid/view/View;F)V"),

    # a colour that comes with a state to go with it: enabled, pressed, chosen
    ("Landroid/content/res/Resources;", "getColorStateList",
     "(I)Landroid/content/res/ColorStateList;",
     "(Landroid/content/res/Resources;I)Landroid/content/res/ColorStateList;"),
    ("Landroid/content/res/TypedArray;", "getColorStateList",
     "(I)Landroid/content/res/ColorStateList;",
     "(Landroid/content/res/TypedArray;I)Landroid/content/res/ColorStateList;"),

    # where a colour is put to use: the brush, the shape, the tint, the text
    ("Landroid/view/Window;", "setStatusBarColor",
     "(I)V", "(Landroid/view/Window;I)V"),
    ("Landroid/view/Window;", "setNavigationBarColor",
     "(I)V", "(Landroid/view/Window;I)V"),
    ("Landroid/widget/TextView;", "setHintTextColor",
     "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Landroid/graphics/drawable/Drawable;", "setTint",
     "(I)V", "(Landroid/graphics/drawable/Drawable;I)V"),
    ("Landroid/graphics/drawable/GradientDrawable;", "setColors",
     "([I)V", "(Landroid/graphics/drawable/GradientDrawable;[I)V"),
    ("Landroid/graphics/Paint;", "setColor",
     "(I)V", "(Landroid/graphics/Paint;I)V"),
    ("Landroid/text/TextPaint;", "setColor",
     "(I)V", "(Landroid/graphics/Paint;I)V"),
    ("Landroid/graphics/drawable/GradientDrawable;", "setColor",
     "(I)V", "(Landroid/graphics/drawable/GradientDrawable;I)V"),
    ("Landroid/widget/ImageView;", "setColorFilter",
     "(I)V", "(Landroid/widget/ImageView;I)V"),
    ("Landroid/widget/ImageView;", "setColorFilter",
     "(ILandroid/graphics/PorterDuff$Mode;)V",
     "(Landroid/widget/ImageView;ILandroid/graphics/PorterDuff$Mode;)V"),
    ("Landroid/widget/TextView;", "setTextColor",
     "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setTextColor",
     "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setHintTextColor",
     "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Landroid/view/View;", "setBackgroundColor",
     "(I)V", "(Landroid/view/View;I)V"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setTextColorRes", "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setTextColor", "(I)V", "(Landroid/widget/TextView;I)V"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setTextColor", "(Landroid/content/res/ColorStateList;)V", "(Landroid/widget/TextView;Landroid/content/res/ColorStateList;)V"),
    ("Lcom/bytedance/tux/icon/TuxIconView;", "setTintColorRes", "(I)V", "(Lcom/bytedance/tux/icon/TuxIconView;I)V"),
    ("Lcom/bytedance/tux/icon/TuxIconView;", "setTintColor", "(I)V", "(Lcom/bytedance/tux/icon/TuxIconView;I)V"),
    # TikTok's own icon view, and a real name at that
    ("Lcom/bytedance/tux/icon/TuxIconView;", "setColor",
     "(I)V", "(Lcom/bytedance/tux/icon/TuxIconView;I)V"),
]

# Typed colour-state setters and outlines previously bypassed the accent.
for _owner, _name, _descriptor, _receiver in (
    ("Landroid/graphics/drawable/Drawable;", "setTintList", "(Landroid/content/res/ColorStateList;)V", "Landroid/graphics/drawable/Drawable;"),
    ("Landroid/view/View;", "setBackgroundTintList", "(Landroid/content/res/ColorStateList;)V", "Landroid/view/View;"),
    ("Landroid/graphics/drawable/GradientDrawable;", "setColor", "(Landroid/content/res/ColorStateList;)V", "Landroid/graphics/drawable/GradientDrawable;"),
    ("Landroid/graphics/drawable/GradientDrawable;", "setStroke", "(II)V", "Landroid/graphics/drawable/GradientDrawable;"),
    ("Landroid/graphics/drawable/GradientDrawable;", "setStroke", "(ILandroid/content/res/ColorStateList;)V", "Landroid/graphics/drawable/GradientDrawable;"),
    ("Landroid/widget/TextView;", "setTextColor", "(Landroid/content/res/ColorStateList;)V", "Landroid/widget/TextView;"),
    ("Landroid/widget/TextView;", "setHintTextColor", "(Landroid/content/res/ColorStateList;)V", "Landroid/widget/TextView;"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setTextColor", "(Landroid/content/res/ColorStateList;)V", "Landroid/widget/TextView;"),
    ("Lcom/bytedance/tux/input/TuxTextView;", "setHintTextColor", "(Landroid/content/res/ColorStateList;)V", "Landroid/widget/TextView;"),
):
    COLOUR_SOURCES.append((_owner,_name,_descriptor,"("+_receiver+_descriptor[1:]))

# A static of the framework's own: no receiver, so the call keeps its shape
# exactly and only the class it lands in changes.
COLOUR_STATICS: List[Tuple[str, str, str]] = [
    ("Landroid/content/res/ColorStateList;", "valueOf",
     "(I)Landroid/content/res/ColorStateList;"),
]

# method name -> (descriptor as TikTok calls it, descriptor of the static that
# replaces it -- the same, with the receiver moved into the arguments)
TARGETS: List[Tuple[str, str, str]] = [
    ("getSimCountryIso", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getNetworkCountryIso", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getSimOperator", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getNetworkOperator", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getSimOperatorName", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getNetworkOperatorName", "()Ljava/lang/String;", "(%s)Ljava/lang/String;" % TELEPHONY),
    ("getSimState", "()I", "(%s)I" % TELEPHONY),
    ("getSimState", "(I)I", "(%sI)I" % TELEPHONY),
    ("hasIccCard", "()Z", "(%s)Z" % TELEPHONY),
    ("isNetworkRoaming", "()Z", "(%s)Z" % TELEPHONY),
    ("getSimCarrierId", "()I", "(%s)I" % TELEPHONY),
]


# Methods that have to answer no, whatever they would have worked out.
#
# TikTok signs in with Google two ways: through Play Services, and through the
# browser with AppAuth and a custom-scheme redirect. It asks the first one
# whether it is available and only falls back to the second when it is not.
#
# For anything built here the Play Services way cannot work at all: Google
# checks the package name against the certificate's SHA-1, and the certificate
# is no longer TikTok's. Left alone it fails with a developer error and no way
# forward. So the provider that speaks to Play Services reports itself
# unavailable, and the app takes its own fallback -- the browser, which checks
# nothing but who receives the redirect.
#
# The class name is a real one, not an obfuscated one, which is what makes this
# safe to anchor on.
FORCED_FALSE: List[Tuple[str, str]] = [
    ("com/bytedance/lobby/google/GoogleAuth", "isAvailable()Z"),
]


def rules() -> List[Tuple[str, "re.Pattern[str]", str]]:
    out = []
    for name, original, replacement in TARGETS:
        pattern = re.compile(
            r"invoke-virtual(/range)? (\{[^}]*\}), %s->%s%s"
            % (re.escape(TELEPHONY), name, re.escape(original))
        )
        target = r"invoke-static\1 \2, %s->%s%s" % (REGION, name, replacement)
        out.append((name + original, pattern, target))
    return out


def accent_rules() -> List[Tuple[str, "re.Pattern[str]", str]]:
    """The pink, wherever the bytecode spells it out or asks for it."""
    out = []
    literal = "-0x%x" % ((1 << 32) - TIKTOK_PINK) if TIKTOK_PINK > 0x7FFFFFFF \
        else "0x%x" % TIKTOK_PINK
    # const vX, -0x1d3ab  ->  a call, and the answer in the same register
    out.append((
        "the pink itself",
        re.compile(r"^(\s*)const ([vp]\d+), %s$" % re.escape(literal), re.MULTILINE),
        r"\1invoke-static {}, %s->accent()I\n\n\1move-result \2" % ACCENT,
    ))
    for owner, name, original, replacement in COLOUR_SOURCES:
        out.append((
            "%s->%s%s" % (owner.split("/")[-1][:-1], name, original),
            re.compile(r"invoke-virtual(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), name, re.escape(original))),
            r"invoke-static\1 \2, %s->%s%s" % (ACCENT, name, replacement),
        ))
    for owner, name, signature in COLOUR_STATICS:
        out.append((
            "%s->%s" % (owner.split("/")[-1][:-1], name),
            re.compile(r"invoke-static(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), name, re.escape(signature))),
            r"invoke-static\1 \2, %s->%s%s" % (ACCENT, name, signature),
        ))
    # TikTok 47.2.41 does not open these animations through the framework
    # AssetManager call sites above. The feed's DiggAnimationView hands the
    # filename directly to its Lottie view, which then parses the asset on a
    # background executor. Route that one call through Accent so its JSON is
    # recoloured before the composition is cached. The marker strings below
    # make sure only the dex that owns the like-animation code is disassembled.
    out.append((
        "feed Lottie setAnimation",
        re.compile(r"invoke-virtual(/range)? (\{[^}]*\}), "
                   r"LX/01de;->setAnimation\(Ljava/lang/String;\)V"),
        r"invoke-static\1 \2, %s->setAnimation(Ljava/lang/Object;Ljava/lang/String;)V"
        % ACCENT,
    ))
    return out


# Resource text, hints and native text styles must also apply the chosen font.
for _font_owner in (TEXT_VIEW,TUX_TEXT,"Landroid/widget/EditText;","Landroid/widget/Button;"):
    for _font_name,_font_sig in (
        ("setText","(I)V"),("setHint","(I)V"),("setHint","(Ljava/lang/CharSequence;)V"),
        ("setTextAppearance","(I)V"),("setTextAppearance","(Landroid/content/Context;I)V"),
    ):
        MODEL_SOURCES.append((_font_owner,_font_name,_font_sig,"("+TEXT_VIEW+_font_sig[1:],FONTS))


MODEL_SOURCES += [
    (FRIENDS_RESPONSE,"getUserList","()Ljava/util/List;","(Ljava/lang/Object;)Ljava/util/List;","Lcat/narezany/margyt/PinnedFriends;"),
    ("Landroid/app/NotificationManager;","notify","(ILandroid/app/Notification;)V","(Landroid/app/NotificationManager;ILandroid/app/Notification;)V","Lcat/narezany/margyt/ModNotifications;"),
    ("Landroid/app/NotificationManager;","notify","(Ljava/lang/String;ILandroid/app/Notification;)V","(Landroid/app/NotificationManager;Ljava/lang/String;ILandroid/app/Notification;)V","Lcat/narezany/margyt/ModNotifications;"),
]

def model_rules() -> List[Tuple[str, "re.Pattern[str]", str]]:
    """Calls on TikTok's own models, answered by the mod instead."""
    out = []
    for owner, name, original, replacement, target in MODEL_SOURCES:
        # a pair when what the mod calls it differs from what TikTok does:
        # the app's obfuscated name on the way in, a readable one on the way out
        theirs, ours = name if isinstance(name, tuple) else (name, name)
        out.append((
            "%s->%s" % (owner.rsplit("/", 1)[-1][:-1], theirs),
            # an interface call is the same 35c instruction under another
            # mnemonic, and a service reached through one is still a receiver
            re.compile(r"invoke-(?:virtual|interface)(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), theirs, re.escape(original))),
            r"invoke-static\1 \2, %s->%s%s" % (target, ours, replacement),
        ))
    for owner, name, original, replacement, target in MODEL_STATICS:
        theirs, ours = name if isinstance(name, tuple) else (name, name)
        out.append((
            "%s->%s" % (owner.rsplit("/", 1)[-1][:-1], theirs),
            re.compile(r"invoke-static(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), theirs, re.escape(original))),
            r"invoke-static\1 \2, %s->%s%s" % (target, ours, replacement),
        ))
    for label, descriptor, ours, target in DISCOVERED_VIRTUALS:
        found = FOUND.get(label)
        if found is None:
            continue
        owner, theirs = found
        # the receiver is already the first register of an invoke-virtual, so
        # the instruction keeps its registers and only its kind changes; the
        # mod takes that receiver as a plain Object and hands the call back
        out.append((
            label,
            re.compile(r"invoke-virtual(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), re.escape(theirs), re.escape(descriptor))),
            r"invoke-static\1 \2, %s->%s%s"
            % (target, ours, "(Ljava/lang/Object;" + descriptor[1:]),
        ))
    for label, descriptor, ours, target in DISCOVERED_STATICS:
        found = FOUND.get(label)
        if found is None:
            continue
        owner, theirs = found
        out.append((
            label,
            re.compile(r"invoke-static(/range)? (\{[^}]*\}), %s->%s%s"
                       % (re.escape(owner), re.escape(theirs), re.escape(descriptor))),
            r"invoke-static\1 \2, %s->%s%s" % (target, ours, descriptor),
        ))
    for name, original, replacement, target in WILD_SOURCES:
        out.append((
            "%s (any owner)" % name,
            re.compile(r"invoke-(?:virtual|interface)(/range)? (\{[^}]*\}), L[^;]+;->%s%s"
                       % (name, re.escape(original))),
            r"invoke-static\1 \2, %s->%s%s" % (target, name, replacement),
        ))
    for owner, field, kind, name, target in FIELD_SOURCES:
        # iget-object vA, vB, Owner->field:Type
        #   -> invoke-static {vB}, Ours->name(Owner)Type ; move-result-object vA
        #
        # Which iget it is depends on what is being read: a long or a double is
        # two registers wide and has instructions of its own, and reading one
        # with the wrong instruction is not something the assembler forgives.
        if kind in ("J", "D"):
            read, took = "iget-wide", "move-result-wide"
        elif kind in ("Z", "B", "S", "C", "I", "F"):
            read, took = "iget", "move-result"
        else:
            read, took = "iget-object", "move-result-object"
        out.append((
            "%s.%s" % (owner.rsplit("/", 1)[-1][:-1], field),
            re.compile(r"^(\s*)%s ([vp]\d+), ([vp]\d+), %s->%s:%s$"
                       % (read, re.escape(owner), re.escape(field), re.escape(kind)),
                       re.MULTILINE),
            r"\1invoke-static {\3}, %s->%s(%s)%s\n\n\1%s \2"
            % (target, name, owner, kind, took),
        ))
    return out


def rewrite_models(root: str) -> Dict[str, int]:
    """Rewrite every call on TikTok's models, counting them by signature."""
    counts: Dict[str, int] = {}
    prepared = model_rules()
    # there are a couple of hundred of these and each is a regex that stops at
    # every call in the file before it finds out the owner is wrong; asking
    # first whether the file spells the owner at all is what makes this pass
    # take a second rather than most of the build
    needles = [_required(pattern) for _label, pattern, _target in prepared]
    owners = tuple(set([owner for owner, _n, _o, _r, _t in MODEL_SOURCES]
                       + [owner for owner, _n, _o, _r, _t in MODEL_STATICS]
                       + [owner for owner, _f, _k, _n, _t in FIELD_SOURCES]
                       # a rule with no owner of its own is recognised by the
                       # method it is looking for, or its file is never opened
                       + [name for name, _o, _r, _t in WILD_SOURCES]
                       # and one whose owner was found rather than written down
                       # is recognised by the owner that was found
                       + [FOUND[label][0]
                          for label, _d, _o, _t in DISCOVERED_STATICS + DISCOVERED_VIRTUALS
                          if label in FOUND]))
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".smali"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            if not any(owner in text for owner in owners):
                continue
            before = text
            for (label, pattern, target), needle in zip(prepared, needles):
                if needle and needle not in text:
                    continue
                text, hits = pattern.subn(target, text)
                if hits:
                    counts[label] = counts.get(label, 0) + hits
            if text != before:
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)
    return counts


# This native helper exclusively formats comment clipboard payloads, including
# the normal Copy action and saved comments. Match callers, not generic clips.
ANCHORED_SOURCES.append(("LX/1Bcy;","LX/1Bcy;","LIZ",
    "(Ljava/lang/String;Ljava/lang/String;Ljava/util/List;)Landroid/content/ClipData;",
    "(Ljava/lang/String;Ljava/lang/String;Ljava/util/List;)Landroid/content/ClipData;",
    "Lcat/narezany/margyt/CommentClipboard;"))

def anchored_rules() -> List[Tuple[str, str, "re.Pattern[str]", str]]:
    """Rules and the marker the class they belong in has to carry."""
    out = []
    for anchor, owner, name, original, replacement, target in ANCHORED_SOURCES:
        out.append((
            anchor,
            "%s->%s (in the class marked %s)" % (owner.rsplit("/", 1)[-1][:-1], name, anchor),
            re.compile(r"invoke-%s(/range)? (\{[^}]*\}), %s->%s%s"
                       % ("static" if owner=="LX/1Bcy;" else "virtual", re.escape(owner), name, re.escape(original))),
            r"invoke-static\1 \2, %s->%s%s" % (target, name, replacement),
        ))
    return out


def rewrite_anchored(root: str) -> Dict[str, int]:
    """Rewrite calls inside the one class that carries the marker."""
    counts: Dict[str, int] = {}
    prepared = anchored_rules()
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".smali"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            before = text
            declaration=text.split("\n",1)[0]
            if FEED_ITEM_LIST in declaration:
                def native_ad_getter(match):
                    body=match.group(0)
                    if "Feed;->withoutAds" in body:return body
                    body,hits=re.subn(r"(?m)^    return-object ([vp]\d+)",lambda m:"    invoke-static/range {"+m.group(1)+" .. "+m.group(1)+"}, "+FEED+"->withoutAds(Ljava/util/List;)Ljava/util/List;\n    move-result-object "+m.group(1)+"\n"+m.group(0),body)
                    if hits:counts["native feed ad getter"]=hits
                    return body
                text=re.sub(r"(?ms)^\.method public getItems\(\)Ljava/util/List;.*?^\.end method",native_ad_getter,text)
                def native_ad_setter(match):
                    body=match.group(0)
                    if "Feed;->withoutAds" in body:return body
                    hook="\n    invoke-static/range {p1 .. p1}, "+FEED+"->withoutAds(Ljava/util/List;)Ljava/util/List;\n    move-result-object p1\n"
                    body,hits=re.subn(r"(?m)^    \.registers [0-9]+",lambda m:m.group(0)+hook,body,count=1)
                    if hits:counts["native feed ad ingress"]=hits
                    return body
                text=re.sub(r"(?ms)^\.method public setItems\(Ljava/util/List;\)V.*?^\.end method",native_ad_setter,text)
            if "Lcom/ss/android/ugc/aweme/comment/longpresspanel/ui/CommentLongPressFragment;" in declaration:
                def native_comment_items(match):
                    body=match.group(0)
                    if "Comments;->nativeItems" in body:return body
                    hook="\n    invoke-static {p0, p1}, "+COMMENTS+"->nativeItems(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;\n    move-result-object p1\n"
                    body,hits=re.subn(r"(?m)^    \.registers [0-9]+",lambda m:m.group(0)+hook,body,count=1)
                    if hits:counts["native comment selection item"]=hits
                    return body
                text=re.sub(r"(?ms)^\.method public final oX\(Ljava/util/List;\)V.*?^\.end method",native_comment_items,text)
            if "Lcom/ss/android/ugc/aweme/offlinemode/ui/sheet/OfflineModeSheetPageAssem;" in declaration:
                def offline_legacy(match):
                    body=match.group(0)
                    hook="    invoke-static/range {p0 .. p0}, Lcat/narezany/margyt/OfflineChoices;->legacy(Ljava/lang/Object;)V\n"
                    if hook.strip() not in body:
                        body=re.sub(r"(?m)^    return-void",hook+"    return-void",body)
                        counts["native offline legacy menu"]=counts.get("native offline legacy menu",0)+1
                    return body
                text=re.sub(r"(?ms)^\.method public final onAssemPostCreate\(\)V.*?^\.end method",offline_legacy,text)
            comment_owner = next((owner for owner in (
                "Lcom/ss/android/ugc/aweme/comment/commentlist/api/CommentApi;",
                "LX/0Jqx;",
                "Lcom/ss/android/ugc/aweme/commentv2/commentlist/CommentApiV2;",
                "Lcom/ss/android/ugc/aweme/commentv2/commentlist/CommentApiV2SplitJson;"
            ) if owner in declaration), None)
            if comment_owner:
                def offline_native_response(match):
                    body=match.group(0)
                    if "OfflineComments;->native" in body:return body
                    task=comment_owner.endswith("/CommentApi;")
                    static=task or comment_owner=="LX/0Jqx;"
                    register="p0" if static else "p1"
                    method="nativeTask" if task else "nativeObservable"
                    result="LX/010Q;" if task else "LX/03D3;"
                    hook=(f"    invoke-static/range {{{register} .. {register}}}, Lcat/narezany/margyt/OfflineComments;->{method}(Ljava/lang/String;)Ljava/lang/Object;\n"
                          "    move-result-object v0\n    if-eqz v0, :margyt_comments_online\n"
                          f"    check-cast v0, {result}\n    return-object v0\n    :margyt_comments_online\n")
                    # Preserve method/parameter annotations; insert at the first instruction.
                    body,hits=re.subn(r"(?m)^(    (?:move|const|invoke|sget|iget|new|return|if|check)[\w/-]*(?: |$))",lambda m:hook+m.group(0),body,count=1)
                    if hits:counts["native offline comments response"]=counts.get("native offline comments response",0)+1
                    return body
                if comment_owner == "LX/0Jqx;":
                    signature = r"(?ms)^\.method public static LIZ\(.*?^\.end method"
                elif comment_owner.endswith("/CommentApi;"):
                    signature = r"(?ms)^\.method public static LIZIZ\(.*?^\.end method"
                else:
                    signature = r"(?ms)^\.method public fetchCommentListV2\(.*?^\.end method"
                text=re.sub(signature,offline_native_response,text)
            if "LX/1Nam;" in declaration:
                def offline_saved(match):
                    body=match.group(0)
                    if "OfflineComments;->cached" not in body:
                        body=re.sub(r"(?m)^    \.registers \d+",lambda m:m.group(0)+"\n    invoke-static/range {p0 .. p1}, Lcat/narezany/margyt/OfflineComments;->cached(Ljava/lang/Object;Ljava/lang/String;)V",body,count=1)
                        counts["native offline comments cache"]=counts.get("native offline comments cache",0)+1
                    return body
                text=re.sub(r"(?ms)^\.method public static LIZ\(Lcom/ss/android/ugc/aweme/feed/model/Aweme;Ljava/lang/String;\)V.*?^\.end method",offline_saved,text)
            if "Lcom/ss/android/ugc/aweme/offlinemode/ui/OfflineModeContentComponent;" in declaration:
                def offline_content(match):
                    body=match.group(0)
                    if "OfflineComments;->content" not in body:
                        body=re.sub(r"(?m)^    \.registers \d+",lambda m:m.group(0)+"\n    invoke-static/range {p0 .. p0}, Lcat/narezany/margyt/OfflineComments;->content(Ljava/lang/Object;)V",body,count=1)
                        counts["native offline comments current video"]=counts.get("native offline comments current video",0)+1
                    return body
                text=re.sub(r"(?ms)^\.method public final onParentViewCreated\(\)V.*?^\.end method",offline_content,text)
                def offline_closed(match):
                    body=match.group(0)
                    if "OfflineComments;->closed" not in body:
                        body=re.sub(r"(?m)^    return-void","    invoke-static/range {p0 .. p0}, Lcat/narezany/margyt/OfflineComments;->closed(Ljava/lang/Object;)V\n    return-void",body)
                    return body
                text=re.sub(r"(?ms)^\.method public final onDestroy\(\)V.*?^\.end method",offline_closed,text)
            if "Lcom/ss/android/ugc/aweme/offlinemode/ui/bottom/OfflineModeDetailBottomComponent;" in declaration:
                def offline_bottom(match):
                    body=match.group(0)
                    if "OfflineComments;->bottom" not in body and "    return-object v4" in body:
                        body=body.replace("    return-object v4","    invoke-static {v4}, Lcat/narezany/margyt/OfflineComments;->bottom(Landroid/view/View;)Landroid/view/View;\n    move-result-object v4\n    return-object v4")
                        counts["native offline comments viewer"]=counts.get("native offline comments viewer",0)+1
                    return body
                text=re.sub(r"(?ms)^\.method public final sg1\(Landroid/view/ViewGroup;\)Landroid/view/View;.*?^\.end method",offline_bottom,text)
            if "Lcom/ss/android/ugc/aweme/offlinemode/viewmodel/OfflineModeManagerVM;" in declaration:
                def offline_valid(match):
                    body=match.group(0)
                    needle="invoke-interface {v1, v0}, Ljava/util/List;->contains(Ljava/lang/Object;)Z"
                    if needle in body:
                        body=body.replace(needle,"invoke-static {v1, v0}, Lcat/narezany/margyt/OfflineChoices;->validCount(Ljava/util/List;Ljava/lang/Object;)Z")
                        counts["native offline custom persistence"]=counts.get("native offline custom persistence",0)+1
                    return body
                text=re.sub(r"(?ms)^\.method public final Ma3\(\)Z.*?^\.end method",offline_valid,text)
            if "LX/09oo;" in declaration:
                def offline_native_count(match):
                    body=match.group(0)
                    needle="invoke-interface {v1, v0}, Ljava/util/List;->contains(Ljava/lang/Object;)Z"
                    if needle in body:
                        body=body.replace(needle,"invoke-static {v1, v0}, Lcat/narezany/margyt/OfflineChoices;->validCount(Ljava/util/List;Ljava/lang/Object;)Z",1)
                        counts["native offline count accepted"]=counts.get("native offline count accepted",0)+1
                    return body
                text=re.sub(r"(?ms)^\.method public static LIZ\(\)I.*?^\.end method",offline_native_count,text)
            if "Lkotlin/jvm/internal/AwS520S0100000_38_I1;" in declaration:
                def offline_list(match):
                    body=match.group(0)
                    hook="\n    invoke-static {v1}, Lcat/narezany/margyt/OfflineChoices;->counts(Ljava/util/List;)Ljava/util/List;\n    move-result-object v1"
                    needle=re.search(r"invoke-static \{\}, LX/09ov;->LJFF\(\)Ljava/util/List;(?:(?:\s*\.line \d+)*)\s*move-result-object v1",body)
                    if "OfflineChoices;->counts" not in body and needle:
                        body=body[:needle.end()]+hook+body[needle.end():]
                        counts["native offline choices"]=counts.get("native offline choices",0)+1
                    return body
                text=re.sub(r"(?ms)^\.method public static final invoke\$776\(Lkotlin/jvm/internal/AwS520S0100000_38_I1;\)Ljava/lang/Object;.*?^\.end method",offline_list,text)
            if "LX/1NZx;" in declaration:
                def offline_row(match):
                    body=match.group(0)
                    if "OfflineChoices;->row" not in body:
                        body=body.replace("    return-object v10","    invoke-static {v3, v10}, Lcat/narezany/margyt/OfflineChoices;->row(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;\n    move-result-object v10\n    check-cast v10, LX/1E8R;\n    return-object v10")
                        counts["native offline row"]=counts.get("native offline row",0)+1
                    return body
                text=re.sub(r"(?ms)^\.method public final LJ\(\)LX/1E8R;.*?^\.end method",offline_row,text)
            def add_exit(pattern,hook,label):
                nonlocal text
                def patch(match):
                    body=match.group(0)
                    if hook.strip() in body:return body
                    changed,hits=re.subn(r"(?m)^([ \t]*)return-void",lambda m:hook+m.group(0),body)
                    if hits:counts[label]=counts.get(label,0)+1
                    return changed
                text=re.sub(pattern,patch,text)
            if "Lcom/ss/android/ugc/aweme/feed/assem/share/VideoShareAssem;" in declaration:
                def capture_share(match):
                    body=match.group(0)
                    if "VideoActions;->captureShare" in body:return body
                    body=re.sub(r"(?m)^    \.registers \d+",lambda m:m.group(0)+"\n    invoke-static/range {p0 .. p0}, Lcat/narezany/margyt/VideoActions;->captureShare(Ljava/lang/Object;)V",body,count=1)
                    counts["native share capture"]=counts.get("native share capture",0)+1
                    return body
                text=re.sub(r"(?ms)^\.method public final onClick\(Landroid/view/View;\)V.*?^\.end method",capture_share,text)
            if REPOST_CLASS in declaration:
                add_exit(r"(?ms)^\.method public final (?:onViewCreated\(Landroid/view/View;\)|s4\(Ljava/lang/Object;\))V.*?^\.end method","    invoke-static/range {p0 .. p0}, Lcat/narezany/margyt/Repost;->bind(Ljava/lang/Object;)V\n","native repost")
            if AVATAR_CLASS in declaration:
                add_exit(r"(?ms)^\.method public final (?:onViewCreated\(Landroid/view/View;\)|s4\(Ljava/lang/Object;\))V.*?^\.end method","    invoke-static/range {p0 .. p0}, Lcat/narezany/margyt/Repost;->anchor(Ljava/lang/Object;)V\n","native repost avatar")
            if PROFILE_CONTAINER in declaration:
                add_exit(r"(?ms)^\.method public onViewCreated\(Landroid/view/View;\)V.*?^\.end method","    invoke-static/range {p0 .. p1}, Lcat/narezany/margyt/ProfileLayout;->bind(Ljava/lang/Object;Landroid/view/View;)V\n","native profile layout")
            if any(owner in declaration for owner in MESSAGE_CLASSES):
                def message_bind(match):
                    body=match.group(0)
                    if "MessageTimes;->bind" in body:return body
                    body=re.sub(r"(?m)^    \.registers \d+",lambda m:m.group(0)+"\n    invoke-static/range {p0 .. p0}, Lcat/narezany/margyt/MessageTimes;->before(Ljava/lang/Object;)V",body,count=1)
                    body=re.sub(r"(?m)^    return-void","    invoke-static/range {p0 .. p1}, Lcat/narezany/margyt/MessageTimes;->bind(Ljava/lang/Object;Ljava/lang/Object;)V\n    return-void",body)
                    counts["native message timestamps"]=counts.get("native message timestamps",0)+1
                    return body
                message_pattern=(r"(?ms)^\.method public du\(LX/0Ll6;\)V.*?^\.end method" if MESSAGE_CLASSES[0] in declaration else r"(?ms)^\.method public final d2\(Ljava/lang/Object;\)V.*?^\.end method")
                text=re.sub(message_pattern,message_bind,text)
            if TUX_SHEET_CLASS in declaration:
                add_exit(r"(?ms)^\.method public final onActivityCreated\(Landroid/os/Bundle;\)V.*?^\.end method","    invoke-static/range {p0 .. p0}, Lcat/narezany/margyt/TikTokSettingsM3;->onTuxSheet(Ljava/lang/Object;)V\n","native tux sheet")
            if IM_BUBBLE_UTILS_CLASS in declaration:
                if "ChatM3;->onBubbleView" not in text:
                    text, hits = re.subn(
                        r"(?m)^([ \t]*invoke-virtual \{([vp]\d+), [vp]\d+\}, Landroid/view/View;->setBackground\(Landroid/graphics/drawable/Drawable;\)V)",
                        r"\1\n    invoke-static/range {\2 .. \2}, Lcat/narezany/margyt/ChatM3;->onBubbleView(Landroid/view/View;)V",
                        text,
                    )
                    if hits:
                        counts["native im bubble"] = counts.get("native im bubble", 0) + hits
                if "ChatM3;->ownsBubbles()Z" not in text:
                    def kill_agsl(match):
                        body = match.group(0)
                        hook = (
                            "\n    invoke-static {}, Lcat/narezany/margyt/ChatM3;->ownsBubbles()Z"
                            "\n    move-result v0"
                            "\n    if-eqz v0, :margyt_agsl_pass"
                            "\n    invoke-static/range {p1 .. p1}, Lcat/narezany/margyt/ChatM3;->onBubbleView(Landroid/view/View;)V"
                            "\n    return-void"
                            "\n    :margyt_agsl_pass"
                        )
                        changed, h = re.subn(r"(?m)^    \.registers \d+", lambda m: m.group(0) + hook, body, count=1)
                        if h:
                            counts["native im bubble agsl off"] = counts.get("native im bubble agsl off", 0) + 1
                        return changed
                    text = re.sub(r"(?ms)^\.method public final LIZIZ\(Landroid/view/View;DDII\)V.*?^\.end method", kill_agsl, text)
            def block_void_method(pattern, label):
                nonlocal text
                def patch_tele(match):
                    body = match.group(0)
                    if "Telemetry;->block()Z" in body:
                        return body
                    def inject_guard(rm):
                        n = int(rm.group(1))
                        new_n = n + 1 if n < 16 else n
                        return (
                            f"    .registers {new_n}\n"
                            "    invoke-static {}, Lcat/narezany/margyt/Telemetry;->block()Z\n"
                            "    move-result v0\n"
                            "    if-eqz v0, :margyt_tele_pass\n"
                            "    return-void\n"
                            "    :margyt_tele_pass"
                        )
                    changed, hits = re.subn(r"(?m)^    \.registers (\d+)", inject_guard, body, count=1)
                    if hits:
                        counts[label] = counts.get(label, 0) + 1
                    return changed
                text = re.sub(pattern, patch_tele, text)
            def block_bool_false_method(pattern, label):
                nonlocal text
                def patch_tele_bool(match):
                    body = match.group(0)
                    if "Telemetry;->block()Z" in body:
                        return body
                    def inject_guard(rm):
                        n = int(rm.group(1))
                        new_n = n + 1 if n < 16 else n
                        return (
                            f"    .registers {new_n}\n"
                            "    invoke-static {}, Lcat/narezany/margyt/Telemetry;->block()Z\n"
                            "    move-result v0\n"
                            "    if-eqz v0, :margyt_tele_pass\n"
                            "    const/4 v0, 0x0\n"
                            "    return v0\n"
                            "    :margyt_tele_pass"
                        )
                    changed, hits = re.subn(r"(?m)^    \.registers (\d+)", inject_guard, body, count=1)
                    if hits:
                        counts[label] = counts.get(label, 0) + 1
                    return changed
                text = re.sub(pattern, patch_tele_bool, text)
            if APPLOG_UTILS_CLASS in declaration:
                block_void_method(r"(?ms)^\.method public static (?:onEventV3|LJ|LJFF|LJI)\([^\n]*\)V.*?^\.end method", "telemetry applog")
            if APPLOG_SS_CLASS in declaration:
                block_void_method(r"(?ms)^\.method public static (?:onEvent|onEventInternal|recordMiscLog|com_ss_android_common_applog_AppLog__onEvent\$___twin___|com_ss_android_common_applog_AppLog_[^\n]*_onEvent)\([^\n]*\)V.*?^\.end method", "telemetry ss applog")
            if APPLOG_BD_CLASS in declaration:
                block_void_method(r"(?ms)^\.method public static (?:onEvent|onEventV3|onEventV3WithView|onInternalEventV3|onMiscEvent|monitorCount|monitorError)\([^\n]*\)V.*?^\.end method", "telemetry bd applog")
            if IES_APPLOGGER_CLASS in declaration:
                block_void_method(r"(?ms)^\.method public appLogOnEvent\([^\n]*\)V.*?^\.end method", "telemetry ies applogger")
            if APM_MONITOR_TOOL_CLASS in declaration:
                block_void_method(r"(?ms)^\.method public static (?:monitor\w+|reportTraceTime)\([^\n]*\)V.*?^\.end method", "telemetry apm monitor")
            if APM_AGENT_IMPL_CLASS in declaration:
                block_void_method(r"(?ms)^\.method public (?:monitor\w+|reportLegacyMonitorLog)\([^\n]*\)V.*?^\.end method", "telemetry apm agent")
            if APPLOG_COLLECTOR_CLASS in declaration:
                block_void_method(r"(?ms)^\.method public (?:static LIZ|final onReceive)\([^\n]*\)V.*?^\.end method", "telemetry collector")
            if SCREENSHOT_SERVICE_CLASS in declaration:
                block_void_method(r"(?ms)^\.method public final (?:LIZ|LIZJ|LIZLLL)\([^\n]*\)V.*?^\.end method", "telemetry screenshot service")
            if any(c in declaration for c in (SCREENSHOT_TASK_CLASS, SCREENSHOT_FEEDBACK_TASK_CLASS, SCREENSHOT_SHARE_TASK_CLASS)):
                block_void_method(r"(?ms)^\.method public final run\(Landroid/content/Context;\)V.*?^\.end method", "telemetry screenshot tasks")
            if SCREENSHOT_FEEDBACK_SERVICE_CLASS in declaration:
                block_void_method(r"(?ms)^\.method public (?:init|startUploadScreenShotFeedback|sendShareFeedbackEvent)\([^\n]*\)V.*?^\.end method", "telemetry screenshot feedback")
                block_bool_false_method(r"(?ms)^\.method public (?:onShot|isFeedbackEnable|tryShowScreenShotFloatingView)\([^\n]*\)Z.*?^\.end method", "telemetry screenshot feedback")
            if any(c in declaration for c in (SCREENSHOT_IMG_OBSERVER_CLASS, SCREENSHOT_VID_OBSERVER_CLASS)):
                block_void_method(r"(?ms)^\.method public final declared-synchronized LIZIZ\(\)V.*?^\.end method", "telemetry screenshot observer")
            if SCREENSHOT_ALT_OBSERVER_CLASS in declaration:
                block_void_method(r"(?ms)^\.method public final LIZIZ\(Landroid/app/Activity;\)V.*?^\.end method", "telemetry screenshot observer")
            if SCREENSHOT_MONITOR_CORO_CLASS in declaration:
                def patch_coro(match):
                    body = match.group(0)
                    if "Telemetry;->block()Z" in body:
                        return body
                    def inject_guard(rm):
                        n = int(rm.group(1))
                        new_n = n + 1 if n < 16 else n
                        return (
                            f"    .registers {new_n}\n"
                            "    invoke-static {}, Lcat/narezany/margyt/Telemetry;->block()Z\n"
                            "    move-result v0\n"
                            "    if-eqz v0, :margyt_tele_pass\n"
                            "    sget-object v0, Lkotlin/Unit;->LIZ:Lkotlin/Unit;\n"
                            "    return-object v0\n"
                            "    :margyt_tele_pass"
                        )
                    changed, hits = re.subn(r"(?m)^    \.registers (\d+)", inject_guard, body, count=1)
                    if hits:
                        counts["telemetry screenshot observer"] = counts.get("telemetry screenshot observer", 0) + 1
                    return changed
                text = re.sub(r"(?ms)^\.method public final invokeSuspend\(Ljava/lang/Object;\)Ljava/lang/Object;.*?^\.end method", patch_coro, text)
            if "registerScreenCaptureCallback(" in text:
                text, reg_hits = re.subn(
                    r"invoke-virtual \{([^}]+)\}, Landroid/app/Activity;->registerScreenCaptureCallback\(Ljava/util/concurrent/Executor;Landroid/app/Activity\$ScreenCaptureCallback;\)V",
                    r"invoke-static {\1}, Lcat/narezany/margyt/Telemetry;->onRegisterScreenCaptureCallback(Landroid/app/Activity;Ljava/util/concurrent/Executor;Ljava/lang/Object;)V",
                    text,
                )
                if reg_hits:
                    counts["telemetry screen capture callback"] = counts.get("telemetry screen capture callback", 0) + reg_hits
            if "unregisterScreenCaptureCallback(" in text:
                text, unreg_hits = re.subn(
                    r"invoke-virtual \{([^}]+)\}, Landroid/app/Activity;->unregisterScreenCaptureCallback\(Landroid/app/Activity\$ScreenCaptureCallback;\)V",
                    r"invoke-static {\1}, Lcat/narezany/margyt/Telemetry;->onUnregisterScreenCaptureCallback(Landroid/app/Activity;Ljava/lang/Object;)V",
                    text,
                )
                if unreg_hits:
                    counts["telemetry screen capture callback"] = counts.get("telemetry screen capture callback", 0) + unreg_hits
            if PUSH_GUIDE in declaration:
                def push_guide(match):
                    body=match.group(0)
                    if "ModNotifications;->noPrompts" in body:return body
                    hook="\n    invoke-static {}, Lcat/narezany/margyt/ModNotifications;->noPrompts()Z\n    move-result v0\n    if-eqz v0, :margyt_notification_guide\n    const/4 v0, 0x0\n    return v0\n    :margyt_notification_guide"
                    body=re.sub(r"(?m)^    \.registers \d+",lambda m:m.group(0)+hook,body,count=1)
                    counts["native notification guide"]=counts.get("native notification guide",0)+1
                    return body
                text=re.sub(r"(?ms)^\.method public final LIZ\(\)Z.*?^\.end method",push_guide,text)
            if PLAYER_CONTROLLER in declaration:
                def resumed_player(match):
                    body=match.group(0)
                    if "PlayerTools;->resumed" in body:return body
                    changed,hits=re.subn(r"(?m)^([ \t]*)return-void",lambda m:"    invoke-static/range {p0 .. p1}, Lcat/narezany/margyt/PlayerTools;->resumed(Ljava/lang/Object;Ljava/lang/String;)V\n"+m.group(0),body)
                    if hits:counts["native player resume"]=counts.get("native player resume",0)+1
                    return changed
                text=re.sub(r"(?ms)^\.method public final onResumePlay\(Ljava/lang/String;\)V.*?^\.end method",resumed_player,text)
            if any(owner in declaration for owner in RAIL_CLASSES):
                def rail_slot(match):
                    body=match.group(0)
                    if "FeedRail;->bindNative" in body:return body
                    hook="    invoke-static/range {p0 .. p0}, "+RAIL+"->bindNative(Ljava/lang/Object;)V\n"
                    changed,hits=re.subn(r"(?m)^([ \t]*)return-void",lambda m:hook+m.group(0),body)
                    if hits:counts["native right-area slots"]=counts.get("native right-area slots",0)+1
                    return changed
                text=re.sub(r"(?ms)^\.method public final (?:onViewCreated\(Landroid/view/View;\)|s4\(Ljava/lang/Object;\))V.*?^\.end method",rail_slot,text)
            for anchor, label, pattern, target in prepared:
                if anchor not in text:
                    continue
                if anchor in CLASS_ANCHORED_SOURCES:
                    declaration = text.split("\n", 1)[0]
                    if anchor not in declaration:
                        continue
                text, hits = pattern.subn(target, text)
                if hits:
                    counts[label] = counts.get(label, 0) + hits
            if "LX/0dQx;" in text.split("\n",1)[0]:
                def repost_texture(match):
                    body=match.group(0)
                    if "Repost;->textureChanged" in body:return body
                    body,hits=re.subn(r"(?m)^([ \t]*return-void)","    invoke-static/range {p0 .. p0}, Lcat/narezany/margyt/Repost;->textureChanged(Landroid/view/View;)V\n"+r"\1",body)
                    if hits:counts["native repost texture state"]=counts.get("native repost texture state",0)+hits
                    return body
                text=re.sub(r"(?ms)^\.method public final (?:LJ|LJFF)\(\)V.*?^\.end method",repost_texture,text)
            if "LX/0oYe;" in text.split("\n",1)[0]:
                def selected_dislike(match):
                    body=match.group(0)
                    if "Accent;->dislike" in body:return body
                    body,hits=re.subn(r"(?m)^([ \t]*return-void)","    invoke-static/range {p0 .. p0}, Lcat/narezany/margyt/Accent;->dislike(Ljava/lang/Object;)V\n"+r"\1",body)
                    if hits:counts["selected dislike accent"]=counts.get("selected dislike accent",0)+hits
                    return body
                text=re.sub(r"(?ms)^\.method public final LJIIIZ\(Ljava/lang/Boolean;\)V.*?^\.end method",selected_dislike,text)
            if "Lcom/ss/android/ugc/aweme/commentv2/commentlist/powercell/BaseCommentCell;" in text.split("\n",1)[0]:
                def bind_comment_body(match):
                    body=match.group(0)
                    if "Comments;->bindCell" in body:return body
                    body,hits=re.subn(r"(?m)^([ \t]*return-void)","    invoke-static/range {p0 .. p0}, "+COMMENTS+"->bindCell(Ljava/lang/Object;)V\n"+r"\1",body)
                    if hits:counts["native comment body actions"]=counts.get("native comment body actions",0)+hits
                    return body
                text=re.sub(r"(?ms)^\.method public bridge synthetic onBindItemView\([^\n]*\n.*?^\.end method",bind_comment_body,text)
                def native_comment_actions(match):
                    method=match.group(0)
                    if "CommentActionMenuVM;->Ta3" not in method or "Comments;->openNativeActions" in method:return method
                    hook=("\n    invoke-static/range {p0 .. p0}, "+COMMENTS+"->openNativeActions(Ljava/lang/Object;)Z\n"
                          "    move-result v0\n    if-eqz v0, :margyt_native_comment_menu\n    return-void\n    :margyt_native_comment_menu\n")
                    result,hits=re.subn(r"(?m)^(    \.registers [0-9]+)",lambda m:m.group(0)+hook,method,count=1)
                    if hits:counts["native comment text actions"]=counts.get("native comment text actions",0)+hits
                    return result
                text=re.sub(r"(?ms)^\.method public w8\(Ljava/lang/Float;\)V.*?^\.end method",native_comment_actions,text)
                pattern = (r"(?m)^([ \t]*iget-object ([vp]\d+), [vp]\d+, "
                    r"Landroidx/recyclerview/widget/RecyclerView\$ViewHolder;->itemView:Landroid/view/View;)"
                    r"(?!\n[ \t]*invoke-static/range \{\2 \.\. \2\}, Lcat/narezany/margyt/Comments;->mark)")
                text,hits=re.subn(pattern,lambda m:m.group(1)+"\n    invoke-static/range {"+m.group(2)+" .. "+m.group(2)+"}, "
                    +COMMENTS+"->mark(Landroid/view/View;)V",text)
                if hits:counts["native comment cell protection"]=counts.get("native comment cell protection",0)+hits
            if "Lcom/ss/android/ugc/aweme/feed/assem/videoauthorinfo/VideoAuthorInfoRelationAssem;" in text.split("\n",1)[0]:
                def author_date(match):
                    method=match.group(0)
                    if "Dates;->bindAuthor" in method:return method
                    changed,hits=re.subn(r"(?m)^([ \t]*return-void)","    invoke-static/range {p0 .. p0}, "+DATES+"->bindAuthor(Ljava/lang/Object;)V\n"+r"\1",method)
                    if hits:counts["native author date slot"]=counts.get("native author date slot",0)+hits
                    return changed
                text=re.sub(r"(?ms)^\.method public final (?:onViewCreated\(Landroid/view/View;\)V|s4\(Ljava/lang/Object;\)V).*?^\.end method",author_date,text)
            if "Lcom/ss/android/ugc/aweme/feed/assem/desc/VideoDescAssem;" in text.split("\n",1)[0]:
                def selected_date(match):
                    method=match.group(0)
                    if "onHolderSelected: awemeId=" not in method or "Dates;->bindPost" in method:return method
                    registers=re.search(r"\.registers (\d+)",method)
                    if not registers or int(registers.group(1))>16:return method
                    aid=re.search(r"invoke-virtual \{([vp]\d+)\}, Lcom/ss/android/ugc/aweme/feed/model/Aweme;->getAid\(\)Ljava/lang/String;",method)
                    if not aid:return method
                    register=aid.group(1)
                    pattern=r"(?m)^([ \t]*if-eqz "+register+r", :[^\n]+)"
                    def bind(m):return "    invoke-static {p0, "+register+"}, "+DATES+"->bindPost(Ljava/lang/Object;Ljava/lang/Object;)V\n"+m.group(1)
                    changed,hits=re.subn(pattern,bind,method,count=1)
                    if hits:counts["visible publication date"]=counts.get("visible publication date",0)+hits
                    return changed
                text=re.sub(r"(?ms)^\.method public final j4\(ILcom/ss/android/ugc/aweme/feed/model/Aweme;\)V.*?^\.end method",selected_date,text)
            if text != before:
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)
    return counts



#: TikTok's own "swipe down while holding to keep the speed". It is an
#: experiment, on for some accounts; the mod answers for it, and says yes.
#: The class every experiment is read through, and what it is in a dex.
FLAG_READER = "LX/03BJ;"
#: What each of its methods hands back, and the mod's answer of that type.
FLAG_ANSWERS = {
    "Z": ("forcedBoolean", "Ljava/lang/Boolean;", "booleanValue()Z", ""),
    "I": ("forcedInt", "Ljava/lang/Integer;", "intValue()I", ""),
    "J": ("forcedLong", "Ljava/lang/Long;", "longValue()J", "-wide"),
    "F": ("forcedFloat", "Ljava/lang/Float;", "floatValue()F", ""),
    "D": ("forcedDouble", "Ljava/lang/Double;", "doubleValue()D", "-wide"),
    "Ljava/lang/String;": ("forcedString", "Ljava/lang/String;", None, "-object"),
}
FLAG_LABEL = "native flag reader"


def _parameters(descriptor: str) -> List[str]:
    """`IJLjava/lang/String;Z` as the types it is made of."""
    out = []
    at = 0
    while at < len(descriptor):
        start = at
        while descriptor[at] == "[":
            at += 1
        at = descriptor.index(";", at) + 1 if descriptor[at] == "L" else at + 1
        out.append(descriptor[start:at])
    return out


def defines(dex: bytes, descriptor: str) -> bool:
    """Whether a dex is where a class lives, rather than one of the many that name it."""
    wanted = descriptor.encode()
    if wanted not in dex or len(dex) < 112:
        return False
    string_ids_off = struct.unpack_from("<I", dex, 60)[0]
    type_ids_off = struct.unpack_from("<I", dex, 68)[0]
    class_defs_size, class_defs_off = struct.unpack_from("<2I", dex, 96)
    for i in range(class_defs_size):
        index = struct.unpack_from("<I", dex, class_defs_off + 32 * i)[0]
        string = struct.unpack_from("<I", dex, type_ids_off + 4 * index)[0]
        at = struct.unpack_from("<I", dex, string_ids_off + 4 * string)[0]
        length, at = _uleb(dex, at)
        if length == len(wanted) and dex[at:at + length] == wanted:
            return True
    return False


def rewrite_flag_reader(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    """Have TikTok's experiment reader ask the mod before it answers.

    A flag used to be answered where it was asked: three call sites found by
    the key they spelled, and a fourth for the speed lock. That is a patch a
    flag, and there are twenty thousand flags. The reader itself has one
    method a type, each taking the key, and every one of them now begins by
    asking the mod -- so which flags are answered is a table in the mod and
    nothing here has to know their names.

    The question goes at the very top, where the method's own registers hold
    nothing yet and two of them can be borrowed. A method that takes no key,
    or hands back an object the mod could not build, is left as it was.
    """
    counts: Dict[str, int] = {}
    if dex is not None and not defines(dex, FLAG_READER):
        return counts
    for directory, _, files in os.walk(root):
        for name in files:
            # baksmali on Windows tells apart names that differ only by case
            # with a number, so the file may be 09tK.1.smali
            if not re.fullmatch(r"03BJ(?:\.\d+)?\.smali", name):
                continue
            path = os.path.join(directory, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            if not text.startswith(".class") or FLAG_READER not in text.split("\n", 1)[0]:
                continue

            def ask(match):
                head, descriptor, returned, registers, body = match.groups()
                answer = FLAG_ANSWERS.get(returned)
                types = _parameters(descriptor)
                if answer is None or "Ljava/lang/String;" not in types or " static " in head:
                    return match.group(0)
                if FLAGS + "->forced" in body:
                    counts[FLAG_LABEL] = counts.get(FLAG_LABEL, 0) + 1
                    return match.group(0)
                # p0 is the reader; a long or a double takes two registers
                key = 1
                for kind in types[:types.index("Ljava/lang/String;")]:
                    key += 2 if kind in ("J", "D") else 1
                taken = 1 + sum(2 if kind in ("J", "D") else 1 for kind in types)
                method, boxed, unbox, wide = answer
                need = 2 if wide == "-wide" else 1
                if int(registers) - taken < need:
                    raise RuntimeError("TikTok's experiment reader has no register to spare in %s" % head)
                lines = ["    invoke-static/range {p%d .. p%d}, %s->%s(Ljava/lang/String;)%s"
                         % (key, key, FLAGS, method, boxed),
                         "    move-result-object v0",
                         "    if-eqz v0, :margyt_flag"]
                if unbox:
                    lines += ["    invoke-virtual {v0}, %s->%s" % (boxed, unbox),
                              "    move-result%s v0" % wide]
                lines += ["    return%s v0" % wide, "    :margyt_flag"]
                counts[FLAG_LABEL] = counts.get(FLAG_LABEL, 0) + 1
                # after whatever describes the method and before what it does
                rows = body.split("\n")
                inside = False
                at = 0
                for at, row in enumerate(rows):
                    word = row.strip()
                    if inside:
                        inside = not word.startswith(".end annotation")
                    elif word.startswith(".annotation"):
                        inside = True
                    elif word and not word.startswith((".prologue", ".param", ".end param")):
                        break
                rows[at:at] = ["\n\n".join(lines) + "\n"]
                return "%s(%s)%s\n    .registers %s\n%s" % (head, descriptor, returned, registers,
                                                             "\n".join(rows))

            changed = re.sub(
                r"(?ms)^(\.method [^\n(]*)\(([^)\n]*)\)(\S+)\n    \.registers (\d+)\n(.*?^\.end method)",
                ask, text)
            if changed != text:
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(changed)
    return counts


def rewrite_hdr_switch(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    """Have TikTok's player ask the mod whether HDR is switched off.

    `isForceHdrOff` is what the player reads before it chooses which rendition
    of a video to play: true, and the HDR ones are left out. It answers from a
    setting of TikTok's own; it now asks the mod first and says yes when the
    mod does, and goes on to its own answer otherwise.
    """
    counts: Dict[str, int] = {}
    if dex is not None and not defines(dex, PLAYER_CONFIG):
        return counts
    path = os.path.join(root, *PLAYER_CONFIG[1:-1].split("/")) + ".smali"
    if not os.path.exists(path):
        return counts
    with open(path, encoding="utf-8") as handle:
        text = handle.read()
    match = re.search(r"(?ms)^\.method public isForceHdrOff\(\)Z\n    \.registers (\d+)\n(.*?)^\.end method", text)
    if match is None:
        return counts
    counts[HDR_LABEL] = 1
    if HDR_QUESTION in match.group(2):
        return counts
    if int(match.group(1)) < 2:
        raise RuntimeError("TikTok's HDR switch has no register to spare")
    rows = match.group(2).split("\n")
    at = 0
    for at, row in enumerate(rows):
        word = row.strip()
        if word and not word.startswith((".prologue", ".param", ".end param", ".annotation", ".end annotation")):
            break
    rows[at:at] = ["    invoke-static {}, %s\n\n    move-result v0\n\n    if-eqz v0, :margyt_hdr\n\n"
                   "    const/4 v0, 0x1\n\n    return v0\n\n    :margyt_hdr\n" % HDR_QUESTION]
    text = text[:match.start(2)] + "\n".join(rows) + text[match.end(2):]
    with open(path, "w", encoding="utf-8") as handle:
        handle.write(text)
    return counts


# When a message arrives while the app is open, the code that shows the banner
# for it asks for a string an apk installed by hand does not have, and the app
# closes: nine crash reports in ten, in every version. In those two classes
# the string is asked for through the mod, which gives nothing back where
# there is nothing.
SAFELY = "Lcat/narezany/margyt/Safely;"
for anchor in ("LX/0IE3;", "LX/0IER;"):
    ANCHORED_SOURCES.append((anchor, "Landroid/content/Context;", "getString",
        "(I)Ljava/lang/String;", "(Landroid/content/Context;I)Ljava/lang/String;", SAFELY))
    CLASS_ANCHORED_SOURCES.add(anchor)

# Every screen of TikTok's starts another through this one class, which is
# androidx and has kept its name. The start is shown to the mod first: with
# another icon chosen, the entry TikTok starts by name is switched off.
STARTER = "Landroidx/activity/ComponentActivity;"
START_LABEL = "native start"
START_ROUTE = "Lcat/narezany/margyt/Launcher;->route(Landroid/content/Intent;)V"


def rewrite_starts(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    """Show the mod every screen TikTok is about to start."""
    counts: Dict[str, int] = {}
    if dex is not None and not defines(dex, STARTER):
        return counts
    path = os.path.join(root, *STARTER[1:-1].split("/")) + ".smali"
    if not os.path.exists(path):
        return counts
    with open(path, encoding="utf-8") as handle:
        text = handle.read()

    def shown(match):
        head, body = match.group(1), match.group(2)
        counts[START_LABEL] = counts.get(START_LABEL, 0) + 1
        if START_ROUTE in body:
            return match.group(0)
        rows = body.split("\n")
        inside = False
        at = 0
        for at, row in enumerate(rows):
            word = row.strip()
            if inside:
                inside = not word.startswith(".end annotation")
            elif word.startswith(".annotation"):
                inside = True
            elif word and not word.startswith((".registers", ".prologue", ".param", ".end param")):
                break
        rows[at:at] = ["    invoke-static {p1}, %s\n" % START_ROUTE]
        return head + "\n".join(rows)

    changed = re.sub(
        r"(?ms)^(\.method public startActivityForResult\(Landroid/content/Intent;I(?:Landroid/os/Bundle;)?\)V\n)(.*?^\.end method)",
        shown, text)
    if changed != text:
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(changed)
    return counts


LITE_MENU = "Lcat/narezany/margyt/LiteMenu;"
LITE_MENU_LABEL = "native menu row"
LITE_MENU_SHEET = '"MoreActionDialog"'
# The row TikTok Lite puts last in the sheet behind the three lines of the
# profile: made, given an icon, given a title, given what a tap does, added.
LITE_MENU_ROW = re.compile(
    r"    new-instance (?P<row>[vp]\d+), (?P<kind>L[^;]+;)\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    invoke-direct \{(?P=row)\}, (?P=kind)-><init>\(\)V\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    const [vp]\d+, (?P<icon>0x[0-9a-f]+)\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    invoke-virtual \{(?P=row), [vp]\d+\}, (?P<pictured>L[^;]+;->\w+\(I\)V)\n"
    r"(?P<between>.*?)"
    r"    iput-object [vp]\d+, (?P=row), (?P<titled>L[^;]+;->\w+:Ljava/lang/String;)\n"
    r"(?P<after>.*?)"
    r"    invoke-virtual \{(?P=row), [vp]\d+\}, (?P<tapped>L[^;]+;->\w+\(Lkotlin/jvm/functions/Function1;\)V)\n",
    re.S)
LITE_MENU_LIST = re.compile(
    r"    new-instance (?P<list>v\d+), Ljava/util/ArrayList;\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    invoke-direct \{(?P=list)\}, Ljava/util/ArrayList;-><init>\(\)V\n")


def opens_the_menu(dex: bytes) -> bool:
    return LITE_MENU_SHEET.strip('"').encode() in dex


def rewrite_lite_menu(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    """Put a row for the mod first in the sheet TikTok Lite opens from the profile.

    Lite's settings are a web page, so there is no list of theirs to add a row
    to. What it does have is the sheet behind the three lines: with nothing to
    offer but the settings it skips the sheet and opens them, and with one
    thing more it shows both. The mod's row is that one thing more. It is made
    the way theirs is made, by the same calls, read off the row they make for
    the settings, so it looks like theirs and needs nothing known in advance
    but the name the sheet is shown under.
    """
    counts: Dict[str, int] = {}
    if dex is not None and not opens_the_menu(dex):
        return counts
    for folder, _folders, files in os.walk(root):
        for name in files:
            if not name.endswith(".smali"):
                continue
            path = os.path.join(folder, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            if LITE_MENU_SHEET not in text:
                continue
            at = text.find(LITE_MENU_SHEET)
            start = text.rfind("\n.method ", 0, at)
            end = text.find("\n.end method", at)
            if start < 0 or end < 0:
                continue
            body = text[start:end]
            if LITE_MENU in body:
                counts[LITE_MENU_LABEL] = counts.get(LITE_MENU_LABEL, 0) + 1
                continue
            made = LITE_MENU_LIST.search(body)
            rows = [row for row in LITE_MENU_ROW.finditer(body)
                    if len(row.group("between")) < 600 and len(row.group("after")) < 600]
            if not made or not rows or made.start() > rows[0].start():
                continue
            row = rows[-1]
            # nothing has been put in v0 or v1 that is read later: the list was
            # made a moment ago and is the first thing the function does
            if made.group("list") in ("v0", "v1") or body.find("move-result", 0, made.start()) >= 0:
                continue
            ours = (
                "\n    new-instance v0, {kind}\n\n"
                "    invoke-direct {{v0}}, {kind}-><init>()V\n\n"
                "    const v1, {icon}\n\n"
                "    invoke-virtual {{v0, v1}}, {pictured}\n\n"
                "    invoke-static {{}}, {mod}->title()Ljava/lang/String;\n\n"
                "    move-result-object v1\n\n"
                "    iput-object v1, v0, {titled}\n\n"
                "    invoke-static {{}}, {mod}->tapped()Ljava/lang/Object;\n\n"
                "    move-result-object v1\n\n"
                "    check-cast v1, Lkotlin/jvm/functions/Function1;\n\n"
                "    invoke-virtual {{v0, v1}}, {tapped}\n\n"
                "    invoke-virtual {{{list}, v0}}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z\n"
            ).format(kind=row.group("kind"), icon=row.group("icon"), pictured=row.group("pictured"),
                     titled=row.group("titled"), tapped=row.group("tapped"), mod=LITE_MENU,
                     list=made.group("list"))
            body = body[:made.end()] + ours + body[made.end():]
            text = text[:start] + body + text[end:]
            with open(path, "w", encoding="utf-8") as handle:
                handle.write(text)
            counts[LITE_MENU_LABEL] = counts.get(LITE_MENU_LABEL, 0) + 1
    return counts


LITE_NET = "Lcat/narezany/margyt/LiteNet;"
LITE_NET_LABEL = "native request drop"
URL_DISPATCHER = "Lcom/bytedance/frameworks/baselib/network/http/ok3/impl/urldispatcher/URLDispatcher;"
LITE_NET_ASK = "%s->drops()Z" % LITE_NET
# Where a rule gives its verdict that a request is not to be sent: it wipes
# the address the request was going to, and answers "drop".
LITE_NET_DROP = re.compile(
    r"(?P<wipe>    const-string (?P<held>v\d+), \"\"\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    invoke-virtual \{[vp]\d+, [vp]\d+, (?P=held)\}, Ljava/util/ArrayList;->set\(ILjava/lang/Object;\)Ljava/lang/Object;\n"
    r"(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    sget-object (?P=held), (?P<kind>L[^;]+;)->DISPATCH_DROP:(?P=kind)\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
    r"    return-object (?P=held)\n)")


def rewrite_lite_drops(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    """Have a rule ask the mod before it has a request dropped.

    The rules a request is dispatched by come from the server, and one thing
    a rule can say is that the request is not to be sent. It says so by
    wiping the address and answering "drop". Before it does either it asks;
    told no, it answers that it has nothing to say about this request, and
    the address is as it was.
    """
    counts: Dict[str, int] = {}
    if dex is not None and not defines(dex, URL_DISPATCHER):
        return counts
    for folder, _folders, files in os.walk(root):
        for name in files:
            if not name.endswith(".smali"):
                continue
            path = os.path.join(folder, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            if "DISPATCH_DROP" not in text:
                continue
            if LITE_NET_ASK in text:
                counts[LITE_NET_LABEL] = counts.get(LITE_NET_LABEL, 0) + text.count(LITE_NET_ASK)
                continue

            def asked(match):
                at = counts.get(LITE_NET_LABEL, 0)
                counts[LITE_NET_LABEL] = at + 1
                held, kind = match.group("held"), match.group("kind")
                return ("    invoke-static {}, %s\n\n" % LITE_NET_ASK
                        + "    move-result %s\n\n" % held
                        + "    if-nez %s, :margyt_drop_%d\n\n" % (held, at)
                        + "    sget-object %s, %s->DISPATCH_NONE:%s\n\n" % (held, kind, kind)
                        + "    return-object %s\n\n" % held
                        + "    :margyt_drop_%d\n" % at
                        + match.group("wipe"))

            changed = LITE_NET_DROP.sub(asked, text)
            if changed != text:
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(changed)
    return counts


SETTINGS_CELL = "Lcat/narezany/margyt/SettingsCell;"
SETTINGS_LABEL = "native settings row"
# The function that draws the "Display" row of TikTok's settings, and the one
# that draws the rows of the first group. Both are obfuscated, so this is for
# 47.2 and is looked for again in whatever comes after it.
SETTINGS_ROWS = "LX/1E9F;"
SETTINGS_GROUP = "LX/1E9b;"
SETTINGS_ROW_METHOD = ".method public static final LIZ(LX/0tz0;ZZLX/009b;I)V"
SETTINGS_FIRST_ROW = ("    invoke-static/range {v9 .. v14}, LX/1E9F;->LIZIZ(ZZLcom/ss/android/ugc/aweme/setting/ui/"
                      "rvmpcompose/group/top/cell/ManagePostsVM;LX/009b;II)V\n")


def _class_file(root: str, descriptor: str) -> Optional[str]:
    # baksmali on Windows numbers a file whose name collides with another
    # only by case, so the class may be 0MUp.1.smali -- and the plain name may
    # be another class's file, since Windows does not tell the two apart. So
    # every candidate is checked by the class it declares, not by its name
    base = os.path.join(root, *descriptor[1:-1].split("/"))
    directory, name = os.path.split(base)
    candidates = [base + ".smali"] + glob.glob(glob.escape(directory) + os.sep + glob.escape(name) + ".*.smali")
    for path in candidates:
        if not os.path.exists(path):
            continue
        with open(path, encoding="utf-8") as handle:
            if handle.readline().rstrip("\n").endswith(" " + descriptor):
                return path
    return None


def rewrite_settings_row(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    """Put the MargyT row into TikTok's settings list, as one of its rows.

    The screen is Compose: a row is a function, and the only way to have a row
    of our own drawn like the others is to have their function draw it. So the
    function for the Display row is copied under the name `margyt`. The copy
    asks the mod for its title instead of reading TikTok's string, wears the
    mod's own icon (the four petals), and when Compose wants it drawn again is drawn again by
    the mod rather than by the class that would draw Display. And the first
    group, where it draws its first row, asks the mod to draw the copy first;
    the answer is whether the row after it is still the first of the group,
    kept in a register nothing reads until the row has been drawn.
    """
    counts: Dict[str, int] = {}
    if dex is None or defines(dex, SETTINGS_ROWS):
        path = _class_file(root, SETTINGS_ROWS)
        if path:
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            if ".method public static final margyt(LX/0tz0;ZZLX/009b;I)V" in text:
                counts[SETTINGS_LABEL] = counts.get(SETTINGS_LABEL, 0) + 1
            else:
                start = text.find(SETTINGS_ROW_METHOD)
                end = text.find(".end method", start) if start >= 0 else -1
                if end >= 0:
                    body = text[start:end + len(".end method")]
                    copy = body.replace(SETTINGS_ROW_METHOD,
                                        ".method public static final margyt(LX/0tz0;ZZLX/009b;I)V", 1)
                    copy, titled = re.subn(
                        r"    const v0, 0x[0-9a-f]+\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*"
                        r"    invoke-static \{v0, v6\}, LX/01Eh;->LIZIZ\(ILX/009b;\)Ljava/lang/String;",
                        "    invoke-static {}, %s->title()Ljava/lang/String;" % SETTINGS_CELL, copy)
                    copy, pictured = re.subn(r"sget-object v0, LX/0sx9;->E1:LX/0Bxv;",
                                             "invoke-static {}, %s->icon()Ljava/lang/Object;\n\n"
                                             "    move-result-object v0\n\n"
                                             "    check-cast v0, LX/0Bxv;" % SETTINGS_CELL, copy)
                    copy, again = re.subn(
                        r"    new-instance v0, Lkotlin/jvm/internal/AwS2S0121000_33_I1;\n.*?"
                        r"invoke-direct/range \{v6 \.\. v11\}, Lkotlin/jvm/internal/AwS2S0121000_33_I1;-><init>\(LX/0tz0;ZZII\)V",
                        "    invoke-static {v5, v4, v3, v2}, %s->again(Ljava/lang/Object;ZZI)Ljava/lang/Object;\n\n"
                        "    move-result-object v0\n\n"
                        "    check-cast v0, Lkotlin/jvm/functions/Function2;" % SETTINGS_CELL, copy, flags=re.S)
                    if titled == 1 and pictured == 1 and again == 1:
                        text = text[:end + len(".end method")] + "\n\n" + copy + text[end + len(".end method"):]
                        with open(path, "w", encoding="utf-8") as handle:
                            handle.write(text)
                        counts[SETTINGS_LABEL] = counts.get(SETTINGS_LABEL, 0) + 1
    if dex is None or defines(dex, SETTINGS_GROUP):
        path = _class_file(root, SETTINGS_GROUP)
        if path:
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            asks = "%s->draw(ZLjava/lang/Object;)Z" % SETTINGS_CELL
            if asks in text:
                counts[SETTINGS_LABEL] = counts.get(SETTINGS_LABEL, 0) + 1
            elif text.count(SETTINGS_FIRST_ROW) == 1:
                text = text.replace(SETTINGS_FIRST_ROW,
                                    "    move v1, v9\n\n"
                                    "    invoke-static {v9, v6}, %s\n\n"
                                    "    move-result v9\n\n" % asks
                                    + SETTINGS_FIRST_ROW
                                    + "\n    move v9, v1\n")
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)
                counts[SETTINGS_LABEL] = counts.get(SETTINGS_LABEL, 0) + 1
    return counts



SETTINGS_M3_CLASS = "Lcat/narezany/margyt/TikTokSettingsM3;"
SETTINGS_M3_LABEL = "native compose settings m3"
SETTINGS_CELL_BODY = "LX/0swG;"
SETTINGS_CELL_HOST = "LX/0swF;"
SETTINGS_PRESS_INDICATION = "LX/0t5B;"


def rewrite_compose_settings_m3(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    """Upgrade TikTok's Jetpack Compose Settings screen (SettingContainerActivity) to MD3 Expressive:
    - 22dp outer / 6dp inner segmented card corners + 1.5dp outer vertical gap (3dp between rows)
    - Monet surfaceContainer card background
    - 38dp pastel circular icon badges with deep dark icon ink
    - Monet primary section headers
    """
    counts: Dict[str, int] = {}
    if dex is None or defines(dex, SETTINGS_CELL_BODY):
        path = _class_file(root, SETTINGS_CELL_BODY)
        if path:
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            patched = 0
            # 1) MD3 Expressive segmented corners (22dp outer / 6dp inner)
            corner_target = "    invoke-static {v8, v8, v7, v7, v0}, LX/0stQ;->LIZIZ(FFFFLX/009b;)LX/0t5B;\n"
            if "composeCornerDp(F)F" in text:
                patched += 1
            elif text.count(corner_target) == 1:
                text = text.replace(
                    corner_target,
                    "    invoke-static {v8}, %s->composeCornerDp(F)F\n\n"
                    "    move-result v8\n\n"
                    "    invoke-static {v7}, %s->composeCornerDp(F)F\n\n"
                    "    move-result v7\n\n" % (SETTINGS_M3_CLASS, SETTINGS_M3_CLASS)
                    + corner_target,
                    1,
                )
                patched += 1

            # 2) Monet surfaceContainer card color + 1.5dp outer vertical gap BEFORE clickable/toggleable & background()
            if "composeCardOuterModifier(" in text:
                patched += 1
            else:
                m_color = re.search(
                    r"    invoke-interface \{v4, v0\}, LX/0swH;->LJIIL\(LX/009b;\)J\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*    move-result-wide v4\n",
                    text,
                )
                m_outer = re.search(
                    r"    invoke-static \{v9, v1, v13\}, LX/01JW;->LIZIZ\(LX/00AG;ZLkotlin/jvm/functions/Function1;\)LX/00AG;\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*    move-result-object v1\n",
                    text,
                )
                if m_color and m_outer:
                    text = text.replace(
                        m_color.group(0),
                        m_color.group(0)
                        + "\n    invoke-static {v4, v5}, %s->composeCardColor(J)J\n\n"
                        "    move-result-wide v4\n" % SETTINGS_M3_CLASS,
                        1,
                    )
                    m_outer = re.search(
                        r"    invoke-static \{v9, v1, v13\}, LX/01JW;->LIZIZ\(LX/00AG;ZLkotlin/jvm/functions/Function1;\)LX/00AG;\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*    move-result-object v1\n",
                        text,
                    )
                    if m_outer:
                        text = text.replace(
                            m_outer.group(0),
                            m_outer.group(0)
                            + "\n    invoke-static {v1}, %s->composeCardOuterModifier(Ljava/lang/Object;)Ljava/lang/Object;\n\n"
                            "    move-result-object v1\n\n"
                            "    check-cast v1, LX/00AG;\n" % SETTINGS_M3_CLASS,
                            1,
                        )
                        patched += 1

            # 3) 38dp pastel circular icon badge + deep dark ink
            icon_target = "    invoke-static/range {v23 .. v30}, LX/0siX;->LIZ(LX/00Vo;Ljava/lang/String;LX/00AG;JLX/009b;II)V\n"
            if "composeIconModifier(" in text:
                patched += 1
            elif text.count(icon_target) == 1:
                text = text.replace(
                    icon_target,
                    "    move-object/from16 v8, v25\n\n"
                    "    move-object/from16 v11, v43\n\n"
                    "    invoke-static {v8, v11}, %s->composeIconModifier(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;\n\n"
                    "    move-result-object v8\n\n"
                    "    check-cast v8, LX/00AG;\n\n"
                    "    move-object/from16 v25, v8\n\n"
                    "    invoke-static {v15, v11}, %s->composeIconTint(Ljava/lang/Object;Ljava/lang/Object;)J\n\n"
                    "    move-result-wide v26\n\n" % (SETTINGS_M3_CLASS, SETTINGS_M3_CLASS)
                    + icon_target,
                    1,
                )
                patched += 1

            # 4) Vertically center the 38dp icon badge with the row text (Alignment.Top -> Alignment.CenterVertically)
            align_old = "    sget-object v7, LX/014h;->LJIIJ:LX/01sx;\n"
            align_new = "    sget-object v7, LX/014h;->LJIIJJI:LX/01sx;\n"
            if align_old in text:
                text = text.replace(align_old, align_new, 1)
                patched += 1
            elif align_new in text:
                patched += 1

            # 5) Hide TikTok's 0.5dp bottom divider line (LX/1Mc0;->Z2:J) inside modular Compose cards
            div_old = "    if-eqz v20, :cond_705\n\n    .line 33556184\n    .line 33556185\n    const-wide/high16 v4, 0x3fe0000000000000L\n"
            div_re = re.search(
                r"    if-eqz v20, :cond_705\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*    const-wide/high16 v4, 0x3fe0000000000000L",
                text,
            )
            if "    goto :cond_705\n" in text:
                patched += 1
            elif div_re:
                text = text.replace(
                    "    if-eqz v20, :cond_705\n",
                    "    goto :cond_705\n",
                    1,
                )
                patched += 1

            if patched > 0:
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)
                counts[SETTINGS_M3_LABEL] = counts.get(SETTINGS_M3_LABEL, 0) + patched

    if dex is None or defines(dex, SETTINGS_PRESS_INDICATION):
        path = _class_file(root, SETTINGS_PRESS_INDICATION)
        if path:
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            if "composePressColor(J)J" in text:
                counts[SETTINGS_M3_LABEL] = counts.get(SETTINGS_M3_LABEL, 0) + 1
            else:
                press_anchor = "    iput-wide p1, p0, LX/0t5B;->LIZ:J\n"
                if text.count(press_anchor) == 1:
                    text = text.replace(
                        press_anchor,
                        "    invoke-static {p1, p2}, %s->composePressColor(J)J\n\n"
                        "    move-result-wide p1\n\n" % SETTINGS_M3_CLASS
                        + press_anchor,
                        1,
                    )
                    with open(path, "w", encoding="utf-8") as handle:
                        handle.write(text)
                    counts[SETTINGS_M3_LABEL] = counts.get(SETTINGS_M3_LABEL, 0) + 1

    if dex is None or defines(dex, SETTINGS_CELL_HOST):
        path = _class_file(root, SETTINGS_CELL_HOST)
        if path:
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            hdr_patched = 0
            # LJI() section header color (:goto_6d, v9/v10)
            m_hdr1 = re.search(
                r"(    iget-wide v9, v3, LX/0Br2;->P4:J\n(?:[ \t]*\n|[ \t]*\.line \d+\n)*    :goto_6d\n)",
                text,
            )
            if m_hdr1:
                if "invoke-static {v9, v10}, %s->composeHeaderColor(J)J" % SETTINGS_M3_CLASS not in text:
                    text = text.replace(
                        m_hdr1.group(0),
                        m_hdr1.group(0)
                        + "\n    invoke-static {v9, v10}, %s->composeHeaderColor(J)J\n\n"
                        "    move-result-wide v9\n" % SETTINGS_M3_CLASS,
                        1,
                    )
                hdr_patched += 1
            # LJ() section header color (:goto_17a, v14/v15 — used by SettingContainerActivity)
            m_hdr2 = re.search(
                r"(    iget-wide v14, v1, LX/0Br2;->P4:J\n(?:[ \t]*\n|[ \t]*\.line \d+\n|    const/4 v4, 0x0\n)*    :goto_17a\n)",
                text,
            )
            if m_hdr2:
                if "invoke-static {v14, v15}, %s->composeHeaderColor(J)J" % SETTINGS_M3_CLASS not in text:
                    text = text.replace(
                        m_hdr2.group(0),
                        m_hdr2.group(0)
                        + "\n    invoke-static {v14, v15}, %s->composeHeaderColor(J)J\n\n"
                        "    move-result-wide v14\n" % SETTINGS_M3_CLASS,
                        1,
                    )
                hdr_patched += 1
            if hdr_patched > 0:
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)
                counts[SETTINGS_M3_LABEL] = counts.get(SETTINGS_M3_LABEL, 0) + hdr_patched
    return counts


def carries_an_anchor(dex: bytes) -> bool:
    return (any(anchor.encode() in dex for anchor, *_rest in ANCHORED_SOURCES)
            or FEED_ITEM_LIST.encode() in dex
            or b"Lcom/ss/android/ugc/aweme/comment/longpresspanel/ui/CommentLongPressFragment;" in dex
            or b"LX/1NZx;" in dex or b"Lkotlin/jvm/internal/AwS520S0100000_38_I1;" in dex
            or b"Lcom/ss/android/ugc/aweme/offlinemode/viewmodel/OfflineModeManagerVM;" in dex
            or b"Lcom/ss/android/ugc/aweme/comment/commentlist/api/CommentApi;" in dex
            or b"Lcom/ss/android/ugc/aweme/commentv2/commentlist/CommentApiV2;" in dex
            or b"Lcom/ss/android/ugc/aweme/commentv2/commentlist/CommentApiV2SplitJson;" in dex
            or b"LX/0Jqx;" in dex
            or b"LX/09oo;" in dex
            or b"Lcom/ss/android/ugc/aweme/comment/commentlist/api/CommentApi;" in dex
            or b"Lcom/ss/android/ugc/aweme/commentv2/commentlist/CommentApiV2;" in dex
            or b"Lcom/ss/android/ugc/aweme/commentv2/commentlist/CommentApiV2SplitJson;" in dex
            or b"LX/1Nam;" in dex or b"Lcom/ss/android/ugc/aweme/offlinemode/ui/OfflineModeContentComponent;" in dex
            or b"Lcom/ss/android/ugc/aweme/offlinemode/ui/bottom/OfflineModeDetailBottomComponent;" in dex
            or b"Lcom/ss/android/ugc/aweme/offlinemode/ui/sheet/OfflineModeSheetPageAssem;" in dex
            or b"audio_comment_publish" in dex or b"profile_bg_in_allow_list" in dex
            or defines(dex, FLAG_READER)
            or b"Lcom/ss/android/ugc/aweme/feed/assem/videoauthorinfo/VideoAuthorInfoRelationAssem;" in dex
            or any(owner.encode() in dex for owner in RAIL_CLASSES)
            or PLAYER_CONTROLLER.encode() in dex
            or any(owner.encode() in dex for owner in (REPOST_CLASS,AVATAR_CLASS,PROFILE_CONTAINER,PUSH_GUIDE,TUX_SHEET_CLASS,IM_BUBBLE_UTILS_CLASS)+MESSAGE_CLASSES+TELEMETRY_CLASSES)
            or b"registerScreenCaptureCallback" in dex or b"unregisterScreenCaptureCallback" in dex
            or SPEED_TOUCH_CLASS.encode() in dex or SPEED_EDGE_CLASS.encode() in dex)


def rewrite_speed_touch(root: str) -> Dict[str, int]:
    """Hear the touch that may start TikTok's hold-to-speed-up, for the rate the mod sets."""
    counts: Dict[str, int] = {}
    found_class = False
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".smali"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            if not text.startswith(".class "):
                continue
            declaration = text.split("\n", 1)[0]
            edge = SPEED_EDGE_CLASS in declaration
            if not edge and SPEED_TOUCH_CLASS not in declaration:
                continue
            label = "hold speed, edge touch" if edge else "hold speed, feed touch"
            found_class = True
            start = text.find(SPEED_EDGE_METHOD if edge else SPEED_TOUCH_METHOD)
            if start < 0:
                if os.environ.get("MARGYT_LENIENT"):
                    continue
                raise RuntimeError("TikTok feed touch callback has changed")
            end = text.find(".end method", start)
            if end < 0:
                raise RuntimeError("TikTok feed touch callback is incomplete")
            method = text[start:end]
            if SPEED_TOUCH_TARGET in method:
                counts[label] = 1
                continue
            anchor = "    :cond_9\n" if edge else "    :cond_27\n"
            if method.count(anchor) != 1:
                if os.environ.get("MARGYT_LENIENT"):
                    continue
                raise RuntimeError("TikTok feed touch callback anchor has changed")
            replacement = method.replace(anchor, anchor + SPEED_TOUCH_HOOK, 1)
            text = text[:start] + replacement + text[end:]
            with open(path, "w", encoding="utf-8") as handle:
                handle.write(text)
            counts[label] = 1
    return counts


LOADING = "Lcat/narezany/margyt/Loading;"
LOADING_DRAW = re.compile(
    r"\.method public (?:final )?onDraw\(Landroid/graphics/Canvas;\)V\n"
    r"[ \t]*\.registers (\d+)\n(?:[ \t]*\n)*(?:[ \t]*\.prologue\n)?")
LOADING_HOOK = """\
    invoke-static/range {p0 .. p1}, %s->draw(Landroid/view/View;Landroid/graphics/Canvas;)Z

    move-result v0

    if-eqz v0, :margyt_loading_native

    return-void

    :margyt_loading_native
""" % LOADING


def draws_the_loader(dex: bytes) -> bool:
    return b"setProgressBarInfo" in dex


def rewrite_loading(root: str) -> Dict[str, int]:
    """Give the two circles that mean "loading" to the mod to draw.

    The views that draw them have no names left, so they are known by what
    they are: a plain View, with a `setProgressBarInfo` of its own and a
    PorterDuffXfermode for where the circles cross. There are two, an old one
    and its Tux replacement, and both are still used.

    One call goes at the very top of `onDraw`, before the method has put
    anything in a register, so the register its answer lands in is free by
    definition. If the mod drew, the method ends there; if not it runs on as
    though nothing had been added.
    """
    counts: Dict[str, int] = {}
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".smali"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            if "setProgressBarInfo(I)V" not in text:
                continue
            if ("\n.super Landroid/view/View;\n" not in text
                    or "Landroid/graphics/PorterDuffXfermode;" not in text
                    or not re.search(r"(?m)^\.method [^\n]*setProgressBarInfo\(I\)V$", text)):
                continue
            if LOADING in text:
                counts["native loading indicator"] = counts.get("native loading indicator", 0) + 1
                continue
            found = LOADING_DRAW.search(text)
            # the receiver and the canvas are two, and the answer needs a third
            if found is None or int(found.group(1)) < 3:
                continue
            text = text[:found.end()] + LOADING_HOOK + text[found.end():]
            with open(path, "w", encoding="utf-8") as handle:
                handle.write(text)
            counts["native loading indicator"] = counts.get("native loading indicator", 0) + 1
    return counts


CORNERS = "Lcat/narezany/margyt/Corners;"
CARD_CELL = "com/ss/android/ugc/aweme/base/widget/FixedRatioFrameLayout"
CARD_HOOK = "    invoke-static/range {p0 .. p0}, %s->cell(Landroid/view/View;)V\n\n" % CORNERS


def holds_a_card(dex: bytes) -> bool:
    return ("L%s;" % CARD_CELL).encode() in dex


def rewrite_cards(root: str) -> Dict[str, int]:
    """Send every video card through the mod as it is built, to have its corners rounded.

    The cell a cover sits in kept its name, so there is no looking for it: it
    is one file, and each of its constructors gets a call before it returns.
    """
    counts: Dict[str, int] = {}
    path = os.path.join(root, *CARD_CELL.split("/")) + ".smali"
    if not os.path.isfile(path):
        return counts
    with open(path, encoding="utf-8") as handle:
        text = handle.read()
    if not text.startswith(".class") or ("L%s;" % CARD_CELL) not in text.split("\n", 1)[0]:
        return counts

    def build(match):
        body = match.group(0)
        if CORNERS in body:
            counts["native card corners"] = counts.get("native card corners", 0) + 1
            return body
        changed, hits = re.subn(r"(?m)^[ \t]*return-void", lambda m: CARD_HOOK + m.group(0), body)
        if hits:
            counts["native card corners"] = counts.get("native card corners", 0) + 1
        return changed

    changed = re.sub(r"(?ms)^\.method public constructor <init>\(.*?^\.end method", build, text)
    if changed != text:
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(changed)
    return counts


def touches_a_model(dex: bytes) -> bool:
    """Whether a dex names one of TikTok's models and something we want on it."""
    for owner, name, _original, _replacement, _target in MODEL_SOURCES + MODEL_STATICS:
        theirs = name[0] if isinstance(name, tuple) else name
        if owner.encode() in dex and theirs.encode() in dex:
            return True
    for owner, field, _kind, _name, _target in FIELD_SOURCES:
        if owner.encode() in dex and field.encode() in dex:
            return True
    for name, _original, _replacement, _target in WILD_SOURCES:
        if name.encode() in dex:
            return True
    for label, _descriptor, _ours, _target in DISCOVERED_STATICS + DISCOVERED_VIRTUALS:
        found = FOUND.get(label)
        if found and found[0].encode() in dex and found[1].encode() in dex:
            return True
    return False


def reads_a_colour(dex: bytes) -> bool:
    """Whether a dex asks the framework for a colour.

    Most of TikTok's pink is not a constant at all: it is a colour resource,
    fetched by id, from code spread across most of the apk. Reaching it means
    opening every dex that asks -- which is most of them, and the reason a
    build takes a quarter of an hour rather than two minutes.
    """
    for owner, name, _original, _replacement in COLOUR_SOURCES:
        if owner.encode() in dex and name.encode() in dex:
            return True
    for owner, name, _signature in COLOUR_STATICS:
        if owner.encode() in dex and name.encode() in dex:
            return True
    return False


def holds_the_pink(dex: bytes) -> bool:
    """Whether a dex has the pink as a constant in an instruction.

    The four bytes of the colour turn up in string data and in tables too, and
    taking a dex apart costs half a minute -- so this looks for the instruction
    itself: opcode 0x14, `const vAA, #+BBBBBBBB`, the register, then the value.
    """
    needle = struct.pack("<I", TIKTOK_PINK)
    at = dex.find(needle)
    while at != -1:
        if at >= 2 and dex[at - 2] == 0x14:
            return True
        at = dex.find(needle, at + 1)
    return False


def _required(pattern) -> str:
    """The longest plain text every match of a rule has to contain, or "".

    Read off the rule itself rather than written down beside it: a regex is a
    sequence, each piece of the sequence has to be matched in turn, and the
    pieces that are plain characters are in every match exactly as written.
    A run of them is therefore something the file must spell.
    """
    try:
        from re import _parser as parser
    except ImportError:  # before 3.11
        import sre_parse as parser
    if pattern.flags & re.IGNORECASE:
        return ""
    best = run = ""
    try:
        pieces = list(parser.parse(pattern.pattern, pattern.flags))
    except Exception:
        return ""
    for kind, value in pieces + [(None, None)]:
        if str(kind) == "LITERAL":
            run += chr(value)
            continue
        if len(run) > len(best):
            best = run
        run = ""
    return best


def _literal_of(pattern) -> str:
    """The plain text a rule cannot match without, or "" if there is none.

    Every rule looks for one method or one constant, so a file that does not
    spell it cannot match -- and checking that is a substring search, where
    running the rule is a regex over the whole file.
    """
    source = pattern.pattern
    for head in (r"(\{[^}]*\}), ", r"^(\s*)const ([vp]\d+), "):
        at = source.find(head)
        if at != -1:
            tail = source[at + len(head):]
            if tail.endswith("$"):
                tail = tail[:-1]
            return re.sub(r"\\(.)", r"\1", tail)
    return ""


def rewrite_accent(root: str) -> Dict[str, int]:
    """Rewrite everywhere the pink is written down, counting as it goes."""
    counts: Dict[str, int] = {}
    prepared = accent_rules()
    markers = [_literal_of(pattern) for _label, pattern, _target in prepared]
    feed_animation = "LX/01de;->setAnimation(Ljava/lang/String;)V"
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".smali"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            before = text
            for (label, pattern, target), marker in zip(prepared, markers):
                if marker and marker not in text:
                    continue
                if label == "feed Lottie setAnimation" and feed_animation not in text:
                    continue
                text, hits = pattern.subn(target, text)
                if hits:
                    counts[label] = counts.get(label, 0) + hits
            if text != before:
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)
    return counts


def force_false(root: str) -> Dict[str, int]:
    """Rewrite the methods in FORCED_FALSE to `return false`, body and all."""
    counts: Dict[str, int] = {}
    for class_name, signature in FORCED_FALSE:
        path = os.path.join(root, *class_name.split("/")) + ".smali"
        if not os.path.exists(path):
            continue
        with open(path, encoding="utf-8") as handle:
            text = handle.read()
        pattern = re.compile(
            r"^\.method ([^\n]*%s)\n.*?^\.end method$" % re.escape(signature),
            re.MULTILINE | re.DOTALL,
        )
        match = pattern.search(text)
        if match is None:
            raise RuntimeError(
                "%s is in the apk but has no %s to rewrite -- the fallback this "
                "depends on has moved, and Google sign-in would be dead on arrival"
                % (class_name, signature)
            )
        stub = ".method %s\n    .registers 1\n\n    const/4 v0, 0x0\n\n    return v0\n.end method" % (
            match.group(1),
        )
        text = text[: match.start()] + stub + text[match.end():]
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(text)
        counts["%s->%s" % (class_name.rsplit("/", 1)[-1], signature)] = 1
    return counts


def interesting(dex: bytes, literals: Optional[Dict[str, str]] = None) -> bool:
    """A quick look at the raw dex before spending a minute on it.

    Every method a dex calls and every string it holds is in its string table,
    so a dex that never spells `TelephonyManager` cannot be calling one of
    these, and one that never spells an authority cannot be looking it up.
    """
    for old in (literals or {}):
        if old.encode() in dex:
            return True
    if (b"tt_feed_like_tap_tux_lottie.json" in dex
            or b"tt_feed_like_tap_quick_tux_lottie.json" in dex
            or b"feed_fill_like/feed_fill_like_add_lottie.json" in dex):
        return True
    if (holds_the_pink(dex) or reads_a_colour(dex) or touches_a_model(dex)
            or carries_an_anchor(dex) or draws_the_loader(dex) or holds_a_card(dex)):
        return True
    for class_name, _signature in FORCED_FALSE:
        if ("L%s;" % class_name).encode() in dex:
            return True
    if (defines(dex, PLAYER_CONFIG) or defines(dex, SETTINGS_ROWS) or defines(dex, SETTINGS_GROUP)
            or defines(dex, SETTINGS_CELL_BODY) or defines(dex, SETTINGS_CELL_HOST) or defines(dex, SETTINGS_PRESS_INDICATION)
            or defines(dex, STARTER) or defines(dex, IMAGE_LOADER)):
        return True
    if opens_the_menu(dex) or defines(dex, URL_DISPATCHER):
        return True
    if TELEPHONY.encode() not in dex:
        return False
    return any(name.encode() in dex for name, _o, _r in TARGETS)


def rewrite_literals(root: str, literals: Dict[str, str]) -> Dict[str, int]:
    """Swap whole string constants, for the authorities the manifest renamed.

    A provider authority renamed in the manifest and not in the code is an app
    that cannot find its own provider -- so if any of these strings turn out to
    be in the bytecode after all, they move with it.
    """
    counts: Dict[str, int] = {}
    if not literals:
        return counts
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".smali"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            before = text
            for old, new in literals.items():
                needle = '"%s"' % old
                hits = text.count(needle)
                if hits:
                    text = text.replace(needle, '"%s"' % new)
                    counts[old] = counts.get(old, 0) + hits
            if text != before:
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)
    return counts


def rewrite_smali(root: str) -> Dict[str, int]:
    """Rewrite every call site under `root`, counting them by signature."""
    counts: Dict[str, int] = {}
    prepared = rules()
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".smali"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            if TELEPHONY not in text:
                continue
            before = text
            for label, pattern, target in prepared:
                text, hits = pattern.subn(target, text)
                if hits:
                    counts[label] = counts.get(label, 0) + hits
            if text != before:
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)
    return counts


class Smali:
    """baksmali and smali, from the one jar the build downloads."""

    def __init__(self, jar: str, api: int, jobs: int = 0, heap: str = "4g"):
        self.jar = jar
        self.api = api
        self.jobs = jobs or int(os.environ.get("MARGYT_JOBS") or 0) or (os.cpu_count() or 2)
        self.heap = os.environ.get("MARGYT_HEAP") or heap

    def _run(self, main: str, args: List[str]) -> None:
        command = ["java", "-Xmx" + self.heap, "-cp", self.jar, main] + args
        result = subprocess.run(command, capture_output=True, text=True)
        if result.returncode != 0:
            raise RuntimeError(
                "%s failed:\n%s\n%s" % (main.split(".")[-2], result.stdout, result.stderr)
            )

    def disassemble(self, dex_path: str, out_dir: str) -> None:
        self._run(
            "com.android.tools.smali.baksmali.Main",
            ["d", "-a", str(self.api), "-j", str(self.jobs), "-o", out_dir, dex_path],
        )

    def assemble(self, smali_dir: str, dex_path: str) -> None:
        self._run(
            "com.android.tools.smali.smali.Main",
            ["a", "-a", str(self.api), "-j", str(self.jobs), "-o", dex_path, smali_dir],
        )


def dex_format(dex: bytes) -> str:
    """The three digits after `dex\n`: 035, 038, 039 ..."""
    return dex[4:7].decode("ascii", "replace")


# --------------------------------------------------------- the landing sites
#
# Every rewrite above turns a call into the app's own code into a call into
# ours, and smali will assemble a call to a method that does not exist without
# a word: a dex may reference anything, and the runtime only goes looking when
# the instruction is reached. So a missing method is not a build failure, it is
# a NoSuchMethodError on whichever screen first draws that colour -- which is
# how `Accent.getColor(Context, int)`, rewritten at 33 dex files' worth of call
# sites and never written in Java, shipped once.


# ---- frames on avatars

FRAMES = "Lcat/narezany/margyt/Frames;"
IMAGE_LOADER = "Lcom/bytedance/lighten/loader/FrescoImageLoaderImpl;"
IMAGE_DISPLAY = ".method public display(LX/1FSL;)V"
FRAME_LABEL = "native avatar frame"
FRAME_HOOK = "    invoke-static {p1}, %s->display(Ljava/lang/Object;)V\n" % FRAMES

# A contact in the messages has its avatar on a model of its own, read through these owners.
for owner in ("Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMUser;",
              "Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMContact;",
              "Lcom/ss/android/ugc/aweme/im/common/model/BaseContact;"):
    MODEL_SOURCES.append((owner, ("getAvatarThumb", "contact"), "()%s" % URL_MODEL,
                          "(Ljava/lang/Object;)%s" % URL_MODEL, FRAMES))


def rewrite_frames(root: str, dex: Optional[bytes] = None) -> Dict[str, int]:
    """Show the mod every picture the image loader is about to put in a view."""
    if dex is not None and not defines(dex, IMAGE_LOADER):
        return {}
    path = _class_file(root, IMAGE_LOADER)
    if not path or not os.path.isfile(path):
        return {}
    with open(path, encoding="utf-8") as handle:
        text = handle.read()
    at = text.find(IMAGE_DISPLAY)
    if at < 0 or FRAMES in text:
        return {}
    registers = re.compile(r"(?m)^    \.(registers|locals) \d+\n")
    found = registers.search(text, at)
    if not found:
        return {}
    changed = text[:found.end()] + "\n" + FRAME_HOOK + text[found.end():]
    with open(path, "w", encoding="utf-8") as handle:
        handle.write(changed)
    return {FRAME_LABEL: 1}


def rewrite_targets() -> List[str]:
    """Every static the rewrites point at, as `Lowner;->name(descriptor)`."""
    out = ["%s->accent()I" % ACCENT]
    out.append("%s->display(Ljava/lang/Object;)V" % FRAMES)
    out.append("%s->setAnimation(Ljava/lang/Object;Ljava/lang/String;)V" % ACCENT)
    for name, _original, replacement in TARGETS:
        out.append("%s->%s%s" % (REGION, name, replacement))
    for _owner, name, _original, replacement in COLOUR_SOURCES:
        out.append("%s->%s%s" % (ACCENT, name, replacement))
    for _owner, name, signature in COLOUR_STATICS:
        out.append("%s->%s%s" % (ACCENT, name, signature))
    for _owner, name, _original, replacement, target in MODEL_SOURCES + MODEL_STATICS:
        _theirs, ours = name if isinstance(name, tuple) else (name, name)
        out.append("%s->%s%s" % (target, ours, replacement))
    for owner, _field, kind, name, target in FIELD_SOURCES:
        out.append("%s->%s(%s)%s" % (target, name, owner, kind))
    for _anchor, _owner, name, _original, replacement, target in ANCHORED_SOURCES:
        out.append("%s->%s%s" % (target, name, replacement))
    out.append("Lcat/narezany/margyt/VideoActions;->captureShare(Ljava/lang/Object;)V")
    out.extend(["Lcat/narezany/margyt/OfflineComments;->closed(Ljava/lang/Object;)V", "Lcat/narezany/margyt/OfflineComments;->nativeTask(Ljava/lang/String;)Ljava/lang/Object;", "Lcat/narezany/margyt/OfflineComments;->nativeObservable(Ljava/lang/String;)Ljava/lang/Object;"])
    out.extend(["Lcat/narezany/margyt/OfflineComments;->closed(Ljava/lang/Object;)V", "Lcat/narezany/margyt/OfflineComments;->nativeTask(Ljava/lang/String;)Ljava/lang/Object;", "Lcat/narezany/margyt/OfflineComments;->nativeObservable(Ljava/lang/String;)Ljava/lang/Object;"])
    out.extend(["Lcat/narezany/margyt/OfflineChoices;->counts(Ljava/util/List;)Ljava/util/List;", "Lcat/narezany/margyt/OfflineChoices;->row(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", "Lcat/narezany/margyt/OfflineChoices;->validCount(Ljava/util/List;Ljava/lang/Object;)Z", "Lcat/narezany/margyt/OfflineChoices;->legacy(Ljava/lang/Object;)V", "Lcat/narezany/margyt/OfflineComments;->cached(Ljava/lang/Object;Ljava/lang/String;)V", "Lcat/narezany/margyt/OfflineComments;->content(Ljava/lang/Object;)V", "Lcat/narezany/margyt/OfflineComments;->bottom(Landroid/view/View;)Landroid/view/View;"])
    out.append(SPEED_TOUCH_TARGET)
    out.extend(["%s->title()Ljava/lang/String;" % LITE_MENU, "%s->tapped()Ljava/lang/Object;" % LITE_MENU])
    out.append(LITE_NET_ASK)
    out.append(COMMENTS+"->mark(Landroid/view/View;)V")
    out.append(COMMENTS+"->openNativeActions(Ljava/lang/Object;)Z")
    out.append(COMMENTS+"->nativeItems(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;")
    out.append(FEED+"->withoutAds(Ljava/util/List;)Ljava/util/List;")
    out.append("Lcat/narezany/margyt/Repost;->textureChanged(Landroid/view/View;)V")
    out.append("Lcat/narezany/margyt/Accent;->dislike(Ljava/lang/Object;)V")
    out.append(COMMENTS+"->bindCell(Ljava/lang/Object;)V")
    out.append(RAIL+"->bindNative(Ljava/lang/Object;)V")
    out.append("Lcat/narezany/margyt/PlayerTools;->resumed(Ljava/lang/Object;Ljava/lang/String;)V")
    out.extend(["Lcat/narezany/margyt/Repost;->bind(Ljava/lang/Object;)V","Lcat/narezany/margyt/Repost;->anchor(Ljava/lang/Object;)V","Lcat/narezany/margyt/ProfileLayout;->bind(Ljava/lang/Object;Landroid/view/View;)V","Lcat/narezany/margyt/MessageTimes;->before(Ljava/lang/Object;)V","Lcat/narezany/margyt/MessageTimes;->bind(Ljava/lang/Object;Ljava/lang/Object;)V","Lcat/narezany/margyt/ModNotifications;->noPrompts()Z","Lcat/narezany/margyt/TikTokSettingsM3;->onTuxSheet(Ljava/lang/Object;)V","Lcat/narezany/margyt/TikTokSettingsM3;->composePressColor(J)J","Lcat/narezany/margyt/ChatM3;->onBubbleView(Landroid/view/View;)V"])
    out.extend("%s->%s(Ljava/lang/String;)%s" % (FLAGS, method, boxed)
               for method, boxed, _unbox, _wide in FLAG_ANSWERS.values())
    out.append(HDR_QUESTION)
    out.append(START_ROUTE)
    out.extend(["%s->title()Ljava/lang/String;" % SETTINGS_CELL,
                "%s->icon()Ljava/lang/Object;" % SETTINGS_CELL,
                "%s->again(Ljava/lang/Object;ZZI)Ljava/lang/Object;" % SETTINGS_CELL,
                "%s->draw(ZLjava/lang/Object;)Z" % SETTINGS_CELL])
    out.append(CORNERS + "->cell(Landroid/view/View;)V")
    out.append(LOADING + "->draw(Landroid/view/View;Landroid/graphics/Canvas;)Z")
    out.append(DATES+"->bindAuthor(Ljava/lang/Object;)V")
    out.append(DATES+"->bindPost(Ljava/lang/Object;Ljava/lang/Object;)V")
    for name, _original, replacement, target in WILD_SOURCES:
        out.append("%s->%s%s" % (target, name, replacement))
    for label, descriptor, ours, target in DISCOVERED_STATICS:
        if label in FOUND:
            out.append("%s->%s%s" % (target, ours, descriptor))
    for label, descriptor, ours, target in DISCOVERED_VIRTUALS:
        if label in FOUND:
            out.append("%s->%s%s"
                       % (target, ours, "(Ljava/lang/Object;" + descriptor[1:]))
    return out


def _uleb(data: bytes, at: int) -> Tuple[int, int]:
    value = shift = 0
    while True:
        byte = data[at]
        at += 1
        value |= (byte & 0x7F) << shift
        shift += 7
        if not byte & 0x80:
            return value, at


def defined_methods(dex: bytes) -> set:
    """The methods a dex actually defines, as `Lowner;->name(descriptor)`.

    Referenced methods are not enough: the whole point of the check is that a
    reference to a method nobody wrote is exactly what the build has to catch.
    So this walks the class definitions rather than the method table.
    """
    string_ids_off = struct.unpack_from("<I", dex, 60)[0]
    type_ids_off = struct.unpack_from("<I", dex, 68)[0]
    proto_ids_off = struct.unpack_from("<I", dex, 76)[0]
    method_ids_off = struct.unpack_from("<I", dex, 92)[0]
    class_defs_size, class_defs_off = struct.unpack_from("<2I", dex, 96)

    def string(index: int) -> str:
        at = struct.unpack_from("<I", dex, string_ids_off + 4 * index)[0]
        length, at = _uleb(dex, at)
        return dex[at:at + length].decode("utf-8", "replace")

    def type_name(index: int) -> str:
        return string(struct.unpack_from("<I", dex, type_ids_off + 4 * index)[0])

    def descriptor(index: int) -> str:
        _shorty, return_type, parameters = struct.unpack_from(
            "<3I", dex, proto_ids_off + 12 * index)
        arguments = ""
        if parameters:
            count = struct.unpack_from("<I", dex, parameters)[0]
            arguments = "".join(
                type_name(struct.unpack_from("<H", dex, parameters + 4 + 2 * i)[0])
                for i in range(count)
            )
        return "(%s)%s" % (arguments, type_name(return_type))

    def signature(index: int) -> str:
        owner, proto, name = struct.unpack_from("<HHI", dex, method_ids_off + 8 * index)
        return "%s->%s%s" % (type_name(owner), string(name), descriptor(proto))

    out = set()
    for i in range(class_defs_size):
        data_off = struct.unpack_from("<I", dex, class_defs_off + 32 * i + 24)[0]
        if not data_off:
            continue
        counts = []
        at = data_off
        for _ in range(4):  # static fields, instance fields, direct, virtual
            value, at = _uleb(dex, at)
            counts.append(value)
        for _ in range(counts[0] + counts[1]):
            _diff, at = _uleb(dex, at)
            _flags, at = _uleb(dex, at)
        for methods in (counts[2], counts[3]):
            index = 0
            for step in range(methods):
                diff, at = _uleb(dex, at)
                _flags, at = _uleb(dex, at)
                _code, at = _uleb(dex, at)
                index = diff if step == 0 else index + diff
                out.add(signature(index))
    return out


def find_statics(dexes: Dict[str, bytes]) -> Dict[str, Tuple[str, str]]:
    """Find each wanted static by its signature, across the whole apk.

    A descriptor is matched, not a name, so what comes back is whatever the
    obfuscator called it this release. Anything that matches in more than one
    class is dropped rather than guessed at: a rule that lands in the wrong
    place is worse than one that does not land at all.
    """
    wanted = {descriptor: label for label, descriptor, _ours, _target
              in DISCOVERED_STATICS + DISCOVERED_VIRTUALS}
    seen: Dict[str, set] = {label: set() for label in wanted.values()}

    for dex in dexes.values():
        for owner, name, descriptor in _static_methods(dex):
            label = wanted.get(descriptor)
            if label is not None:
                seen[label].add((owner, name))

    out: Dict[str, Tuple[str, str]] = {}
    for label, found in seen.items():
        if len(found) == 1:
            out[label] = next(iter(found))
    return out


def _static_methods(dex: bytes):
    """Every method the dex names, as (owner, name, descriptor)."""
    strings = struct.unpack_from("<I", dex, 60)[0]
    types = struct.unpack_from("<I", dex, 68)[0]
    protos = struct.unpack_from("<I", dex, 76)[0]
    count, methods = struct.unpack_from("<2I", dex, 88)

    def text(index: int) -> str:
        at = struct.unpack_from("<I", dex, strings + 4 * index)[0]
        size, at = _uleb(dex, at)
        return dex[at:at + size].decode("utf-8", "replace")

    def kind(index: int) -> str:
        return text(struct.unpack_from("<I", dex, types + 4 * index)[0])

    def shape(index: int) -> str:
        _shorty, ret, params = struct.unpack_from("<3I", dex, protos + 12 * index)
        taken = ""
        if params:
            how_many = struct.unpack_from("<I", dex, params)[0]
            taken = "".join(kind(struct.unpack_from("<H", dex, params + 4 + 2 * i)[0])
                            for i in range(how_many))
        return "(%s)%s" % (taken, kind(ret))

    for i in range(count):
        owner, proto, name = struct.unpack_from("<HHI", dex, methods + 8 * i)
        yield kind(owner), text(name), shape(proto)


def missing_targets(dex: bytes) -> List[str]:
    """Which of the rewrites' landing sites the mod's own dex does not define."""
    defined = defined_methods(dex)
    return [target for target in rewrite_targets() if target not in defined]


def rewrite_everything(root: str, literals: Optional[Dict[str, str]] = None,
                       dex: Optional[bytes] = None) -> Dict[str, int]:
    """Every rule there is, over a dex that has been taken apart.

    In this order and no other, and in one place so that the build and
    anything that checks the build cannot run them differently. Given the dex
    itself as well, a pass that could not find anything in it is not sent to
    read ten thousand files to learn that.
    """
    counts = rewrite_smali(root)
    counts.update(rewrite_literals(root, literals or {}))
    counts.update(force_false(root))
    counts.update(rewrite_models(root))
    counts.update(rewrite_flag_reader(root, dex))
    counts.update(rewrite_hdr_switch(root, dex))
    counts.update(rewrite_settings_row(root, dex))
    counts.update(rewrite_compose_settings_m3(root, dex))
    counts.update(rewrite_starts(root, dex))
    counts.update(rewrite_lite_menu(root, dex))
    counts.update(rewrite_lite_drops(root, dex))
    # Class-specific heart hooks must claim the feed heart's Tux tint calls
    # before the generic accent pass rewrites every TuxIconView tint. The
    # latter would otherwise swallow the exact native heart hook and leave
    # the build gate reporting a missing heart-tint patch.
    counts.update(rewrite_anchored(root))
    counts.update(rewrite_accent(root))
    counts.update(rewrite_speed_touch(root))
    if dex is None or draws_the_loader(dex):
        counts.update(rewrite_loading(root))
    counts.update(rewrite_cards(root))
    counts.update(rewrite_frames(root, dex))
    if dex is None or b"setPrimaryClip" in dex:
        counts.update(rewrite_clipboard(root))
    return counts


CLIP_CALL = re.compile(r"invoke-virtual(/range)? (\{[^}]*\}), Landroid/content/ClipboardManager;->setPrimaryClip\(Landroid/content/ClipData;\)V")
CLIP_HOOK = r"invoke-static\1 \2, Lcat/narezany/margyt/ShareLinks;->setPrimaryClip(Landroid/content/ClipboardManager;Landroid/content/ClipData;)V"


def rewrite_clipboard(root: str) -> Dict[str, int]:
    """Every link TikTok copies goes past ShareLinks, which takes the tracking off it."""
    counts: Dict[str, int] = {}
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".smali"):
                continue
            path = os.path.join(dirpath, name)
            with open(path, encoding="utf-8") as handle:
                text = handle.read()
            if "ClipboardManager;->setPrimaryClip" not in text:
                continue
            text, hits = CLIP_CALL.subn(CLIP_HOOK, text)
            if hits:
                counts["clipboard links"] = counts.get("clipboard links", 0) + hits
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)
    return counts


def next_dex_name(names: List[str]) -> str:
    """The name a new dex has to take to be loaded: the next in the run.

    The runtime loads classes.dex, then classes2.dex, and stops at the first
    number that is missing -- so an extra dex is only read if it continues the
    sequence.
    """
    used = set()
    for name in names:
        match = re.fullmatch(r"classes(\d*)\.dex", name)
        if match:
            used.add(int(match.group(1) or "1"))
    number = 2
    while number in used:
        number += 1
    return "classes%d.dex" % number
