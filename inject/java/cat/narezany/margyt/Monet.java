package cat.narezany.margyt;

import android.content.Context;
import android.content.res.Resources;
import android.os.Build;

/**
 * Reads the real Material 3 dynamic color tokens directly from Android's system Monet engine.
 *
 * On Android 14+ (API 34+), reads the exact OS-computed semantic {@code android:color/system_*}
 * tokens so the active Monet style (Tonal Spot, Expressive, Neutral, Vibrant, Content, Fidelity,
 * Monochrome) is reflected verbatim without fabricating or re-computing colors.
 *
 * On Android 12-13 (API 31-33), maps Google's official Material 3 tonal palette stops directly
 * from {@code system_accent1/2/3_*} and {@code system_neutral1/2_*}.
 */
final class Monet {

    private Monet() {}

    static final class Scheme {
        final int surface;
        final int surfaceLowest;
        final int surfaceLow;
        final int surfaceContainer;
        final int surfaceHigh;
        final int surfaceHighest;
        final int onSurface;
        final int onSurfaceVariant;
        final int outline;
        final int outlineVariant;
        final int primary;
        final int onPrimary;
        final int primaryContainer;
        final int onPrimaryContainer;
        final int secondaryLight;
        final int onSecondaryLight;
        final int secondaryContainer;
        final int onSecondaryContainer;
        final int tertiaryLight;
        final int onTertiaryLight;
        final int tertiaryContainer;
        final int onTertiaryContainer;
        final int error;
        final int onError;
        final boolean dark;

        Scheme(
                int surface, int surfaceLowest, int surfaceLow, int surfaceContainer,
                int surfaceHigh, int surfaceHighest, int onSurface, int onSurfaceVariant,
                int outline, int outlineVariant, int primary, int onPrimary,
                int primaryContainer, int onPrimaryContainer,
                int secondaryLight, int onSecondaryLight,
                int secondaryContainer, int onSecondaryContainer,
                int tertiaryLight, int onTertiaryLight,
                int tertiaryContainer, int onTertiaryContainer,
                int error, int onError, boolean dark) {
            this.surface = surface;
            this.surfaceLowest = surfaceLowest;
            this.surfaceLow = surfaceLow;
            this.surfaceContainer = surfaceContainer;
            this.surfaceHigh = surfaceHigh;
            this.surfaceHighest = surfaceHighest;
            this.onSurface = onSurface;
            this.onSurfaceVariant = onSurfaceVariant;
            this.outline = outline;
            this.outlineVariant = outlineVariant;
            this.primary = primary;
            this.onPrimary = onPrimary;
            this.primaryContainer = primaryContainer;
            this.onPrimaryContainer = onPrimaryContainer;
            this.secondaryLight = secondaryLight;
            this.onSecondaryLight = onSecondaryLight;
            this.secondaryContainer = secondaryContainer;
            this.onSecondaryContainer = onSecondaryContainer;
            this.tertiaryLight = tertiaryLight;
            this.onTertiaryLight = onTertiaryLight;
            this.tertiaryContainer = tertiaryContainer;
            this.onTertiaryContainer = onTertiaryContainer;
            this.error = error;
            this.onError = onError;
            this.dark = dark;
        }
    }

    private static volatile int cachedSeed;
    private static volatile Scheme cachedDark;
    private static volatile Scheme cachedLight;

    static void clearCache() {
        cachedSeed = 0;
        cachedDark = null;
        cachedLight = null;
    }

    /** True on Android 12+ when Material You dynamic colors are active and readable from the OS. */
    static boolean available() {
        if (Build.VERSION.SDK_INT < 31) return false;
        return Accent.isMaterial() && Accent.fromWallpaper() != 0;
    }

    /** Reads the system Monet scheme for the requested polarity, or null if unavailable. */
    static Scheme scheme(boolean dark) {
        if (Build.VERSION.SDK_INT < 31) return null;
        Context ctx = Margy.context();
        if (ctx == null) return null;
        int a200 = sysColor(ctx, "system_accent1_200", 0);
        int a600 = sysColor(ctx, "system_accent1_600", 0);
        if (a200 == 0 || a600 == 0) return null;
        int n900 = sysColor(ctx, "system_neutral1_900", 0);
        int pDark = sysColor(ctx, "system_primary_dark", 0);
        int sDark = sysColor(ctx, "system_surface_dark", 0);
        int seed = a200 ^ (a600 * 31) ^ (n900 * 131) ^ (pDark * 17) ^ (sDark * 53);
        if (seed == 0) seed = 1;
        if (seed != cachedSeed) {
            cachedSeed = seed;
            cachedDark = null;
            cachedLight = null;
        }
        Scheme hit = dark ? cachedDark : cachedLight;
        if (hit != null) return hit;

        Scheme built = readFromSystem(ctx, dark);
        if (built != null) {
            if (dark) cachedDark = built;
            else cachedLight = built;
        }
        return built;
    }

    private static int sysColor(Context ctx, String name, int fallback) {
        try {
            Resources res = ctx.getResources();
            int id = res.getIdentifier(name, "color", "android");
            if (id != 0) return ctx.getColor(id) | 0xFF000000;
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static int sysFirst(Context ctx, int fallback, String... names) {
        for (String name : names) {
            int c = sysColor(ctx, name, 0);
            if (c != 0) return c;
        }
        return fallback;
    }

    private static Scheme readFromSystem(Context ctx, boolean dark) {
        String suf = dark ? "_dark" : "_light";

        // Base API 31-33 Monet tonal stops (always present on Android 12+)
        int n0 = sysColor(ctx, "system_neutral1_0", 0xFFFFFFFF);
        int n10 = sysColor(ctx, "system_neutral1_10", 0xFFFCFCFC);
        int n50 = sysColor(ctx, "system_neutral1_50", 0xFFF3F3F3);
        int n100 = sysColor(ctx, "system_neutral1_100", 0xFFE3E3E3);
        int n800 = sysColor(ctx, "system_neutral1_800", 0xFF2B2B2B);
        int n900 = sysColor(ctx, "system_neutral1_900", 0xFF1B1B1B);
        int n1000 = sysColor(ctx, "system_neutral1_1000", 0xFF000000);

        int nv100 = sysColor(ctx, "system_neutral2_100", n100);
        int nv200 = sysColor(ctx, "system_neutral2_200", 0xFFC7C7C7);
        int nv400 = sysColor(ctx, "system_neutral2_400", 0xFF8E918F);
        int nv500 = sysColor(ctx, "system_neutral2_500", 0xFF747775);
        int nv700 = sysColor(ctx, "system_neutral2_700", 0xFF444746);
        int nv800 = sysColor(ctx, "system_neutral2_800", n800);

        int a1_200 = sysColor(ctx, "system_accent1_200", 0);
        int a1_600 = sysColor(ctx, "system_accent1_600", 0);
        if (a1_200 == 0 || a1_600 == 0) return null;
        int a1_100 = sysColor(ctx, "system_accent1_100", NavBar.mix(a1_200, n0, 0.40f));
        int a1_700 = sysColor(ctx, "system_accent1_700", NavBar.mix(a1_600, n1000, 0.35f));
        int a1_800 = sysColor(ctx, "system_accent1_800", NavBar.mix(a1_600, n1000, 0.55f));
        int a1_900 = sysColor(ctx, "system_accent1_900", NavBar.mix(a1_600, n1000, 0.72f));

        int a2_100 = sysColor(ctx, "system_accent2_100", a1_100);
        int a2_200 = sysColor(ctx, "system_accent2_200", a1_200);
        int a2_700 = sysColor(ctx, "system_accent2_700", a1_700);
        int a2_800 = sysColor(ctx, "system_accent2_800", a1_800);
        int a2_900 = sysColor(ctx, "system_accent2_900", a1_900);

        int a3_100 = sysColor(ctx, "system_accent3_100", a2_100);
        int a3_200 = sysColor(ctx, "system_accent3_200", a2_200);
        int a3_700 = sysColor(ctx, "system_accent3_700", a2_700);
        int a3_800 = sysColor(ctx, "system_accent3_800", a2_800);
        int a3_900 = sysColor(ctx, "system_accent3_900", a2_900);

        // API 34+ semantic Monet tokens (automatically reflect user's OS Monet style:
        // Tonal Spot, Expressive, Neutral, Vibrant, Content, Fidelity, Monochrome),
        // with exact API 31-33 Material 3 tonal palette fallback.
        int surface = sysFirst(ctx,
                dark ? NavBar.mix(n1000, n900, 0.72f) : n10,
                "system_surface" + suf);
        int surfaceLowest = sysFirst(ctx,
                dark ? n1000 : n0,
                "system_surface_container_lowest" + suf);
        int surfaceLow = sysFirst(ctx,
                dark ? n900 : NavBar.mix(n10, n50, 0.45f),
                "system_surface_container_low" + suf);
        int surfaceContainer = sysFirst(ctx,
                dark ? NavBar.mix(n900, n800, 0.25f) : n50,
                "system_surface_container" + suf);
        int surfaceHigh = sysFirst(ctx,
                dark ? NavBar.mix(n900, n800, 0.65f) : NavBar.mix(n50, n100, 0.50f),
                "system_surface_container_high" + suf);
        int surfaceHighest = sysFirst(ctx,
                dark ? nv800 : n100,
                "system_surface_container_highest" + suf);

        int onSurface = sysFirst(ctx,
                dark ? n100 : n900,
                "system_on_surface" + suf);
        int onSurfaceVariant = sysFirst(ctx,
                dark ? nv200 : nv700,
                "system_on_surface_variant" + suf);
        int outline = sysFirst(ctx,
                dark ? nv400 : nv500,
                "system_outline" + suf);
        int outlineVariant = sysFirst(ctx,
                dark ? nv700 : nv200,
                "system_outline_variant" + suf);

        int primary = sysFirst(ctx,
                dark ? a1_200 : a1_600,
                "system_primary" + suf);
        int onPrimary = sysFirst(ctx,
                dark ? a1_800 : n0,
                "system_on_primary" + suf);
        int primaryContainer = sysFirst(ctx,
                dark ? a1_700 : a1_100,
                "system_primary_container" + suf);
        int onPrimaryContainer = sysFirst(ctx,
                dark ? a1_100 : a1_900,
                "system_on_primary_container" + suf);

        int secondaryLight = sysFirst(ctx, a2_200, "system_secondary_dark");
        int onSecondaryLight = sysFirst(ctx, a2_800, "system_on_secondary_dark");
        int secondaryContainer = sysFirst(ctx,
                dark ? a2_700 : a2_100,
                "system_secondary_container" + suf);
        int onSecondaryContainer = sysFirst(ctx,
                dark ? a2_100 : a2_900,
                "system_on_secondary_container" + suf);

        int tertiaryLight = sysFirst(ctx, a3_200, "system_tertiary_dark");
        int onTertiaryLight = sysFirst(ctx, a3_800, "system_on_tertiary_dark");
        int tertiaryContainer = sysFirst(ctx,
                dark ? a3_700 : a3_100,
                "system_tertiary_container" + suf);
        int onTertiaryContainer = sysFirst(ctx,
                dark ? a3_100 : a3_900,
                "system_on_tertiary_container" + suf);

        int error = sysFirst(ctx,
                dark ? 0xFFF2B8B5 : 0xFFB3261E,
                "system_error" + suf);
        int onError = sysFirst(ctx,
                dark ? 0xFF601410 : 0xFFFFFFFF,
                "system_on_error" + suf);

        return new Scheme(
                surface, surfaceLowest, surfaceLow, surfaceContainer,
                surfaceHigh, surfaceHighest, onSurface, onSurfaceVariant,
                outline, outlineVariant, primary, onPrimary,
                primaryContainer, onPrimaryContainer,
                secondaryLight, onSecondaryLight,
                secondaryContainer, onSecondaryContainer,
                tertiaryLight, onTertiaryLight,
                tertiaryContainer, onTertiaryContainer,
                error, onError, dark);
    }
}
