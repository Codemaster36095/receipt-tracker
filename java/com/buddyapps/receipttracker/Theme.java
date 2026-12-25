package com.buddyapps.receipttracker;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;

/** Material 3 colour palette (light/dark), bundled fonts and the theme preference. */
class Theme {
    static final String PREFS = "rt_prefs";
    static final String KEY_THEME = "rt-theme";
    static final String NAME = "Receipt Tracker";

    static class Palette {
        int primary, onPrimary, primaryContainer, onPrimaryContainer;
        int secondary, onSecondary, secondaryContainer, onSecondaryContainer;
        int tertiary, onTertiary, tertiaryContainer, onTertiaryContainer;
        int error, onError, errorContainer, onErrorContainer;
        int background, onBackground, surface, onSurface, surfaceVariant, onSurfaceVariant;
        int lowest, low, container, high, highest;
        int outline, outlineVariant, inverseSurface, inverseOnSurface, inversePrimary;
        int success, successContainer, onSuccessContainer;
        int[] charts = new int[12];
        boolean dark;
    }

    static Palette P;
    static boolean dark;
    static String themePref = "system";

    private static Typeface regular, medium, bold, icons;

    static void init(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        themePref = prefs.getString(KEY_THEME, "system");
        boolean systemDark = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dark = "dark".equals(themePref) || ("system".equals(themePref) && systemDark);
        P = dark ? darkPalette() : lightPalette();

        if (regular == null) {
            try {
                regular = new Typeface.Builder(context.getAssets(), "fonts/RobotoVar.ttf")
                        .setFontVariationSettings("'wght' 400").build();
                medium = new Typeface.Builder(context.getAssets(), "fonts/RobotoVar.ttf")
                        .setFontVariationSettings("'wght' 500").build();
                bold = new Typeface.Builder(context.getAssets(), "fonts/RobotoVar.ttf")
                        .setFontVariationSettings("'wght' 700").build();
            } catch (Throwable t) {
                regular = medium = bold = Typeface.DEFAULT;
            }
            try {
                icons = Typeface.createFromAsset(context.getAssets(), "fonts/MaterialIcons-Regular.ttf");
            } catch (Throwable t) {
                icons = Typeface.DEFAULT;
            }
        }
    }

    static void saveTheme(Context context, String value) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, value).apply();
        themePref = value;
    }

    /** Cycles System -> Light -> Dark -> System; returns the new preference. */
    static String cycleTheme(Context context) {
        String next = "system".equals(themePref) ? "light" : ("light".equals(themePref) ? "dark" : "system");
        saveTheme(context, next);
        return next;
    }

    static Typeface regular() { return regular; }
    static Typeface medium() { return medium; }
    static Typeface bold() { return bold; }
    static Typeface icons() { return icons; }

    /** Solid chart colour for a category colour token ("chart-1".."chart-12" or "neutral"). */
    static int chart(String token) {
        if (token != null && token.startsWith("chart-")) {
            try {
                int index = Integer.parseInt(token.substring(6)) - 1;
                if (index >= 0 && index < 12) return P.charts[index];
            } catch (NumberFormatException ignored) {
                // fall through to neutral
            }
        }
        return P.onSurfaceVariant;
    }

    static int alpha(int color, float alpha) {
        int a = Math.round(255 * Math.max(0f, Math.min(1f, alpha)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    private static int c(String rgb) {
        return 0xFF000000 | Integer.parseInt(rgb, 16);
    }

    private static Palette lightPalette() {
        Palette p = new Palette();
        p.dark = false;
        p.primary = c("6750a4"); p.onPrimary = c("ffffff"); p.primaryContainer = c("eaddff"); p.onPrimaryContainer = c("21005d");
        p.secondary = c("625b71"); p.onSecondary = c("ffffff"); p.secondaryContainer = c("e8def8"); p.onSecondaryContainer = c("1d192b");
        p.tertiary = c("7d5260"); p.onTertiary = c("ffffff"); p.tertiaryContainer = c("ffd8e4"); p.onTertiaryContainer = c("31111d");
        p.error = c("b3261e"); p.onError = c("ffffff"); p.errorContainer = c("f9dedc"); p.onErrorContainer = c("410e0b");
        p.background = c("fef7ff"); p.onBackground = c("1d1b20"); p.surface = c("fef7ff"); p.onSurface = c("1d1b20");
        p.surfaceVariant = c("e7e0ec"); p.onSurfaceVariant = c("49454f");
        p.lowest = c("ffffff"); p.low = c("f7f2fa"); p.container = c("f3edf7"); p.high = c("ece6f0"); p.highest = c("e6e0e9");
        p.outline = c("79747e"); p.outlineVariant = c("cac4d0");
        p.inverseSurface = c("322f35"); p.inverseOnSurface = c("f5eff7"); p.inversePrimary = c("d0bcff");
        p.success = c("2e6b34"); p.successContainer = c("d5f0d8"); p.onSuccessContainer = c("0b3a14");
        String[] charts = {"6750a4", "4f46e5", "2563eb", "0e7490", "0f766e", "3f7a2c", "5f6f00", "a16207", "c2410c", "c62828", "be185d", "795548"};
        for (int i = 0; i < charts.length; i++) p.charts[i] = c(charts[i]);
        return p;
    }

    private static Palette darkPalette() {
        Palette p = new Palette();
        p.dark = true;
        p.primary = c("d0bcff"); p.onPrimary = c("381e72"); p.primaryContainer = c("4f378b"); p.onPrimaryContainer = c("eaddff");
        p.secondary = c("ccc2dc"); p.onSecondary = c("332d41"); p.secondaryContainer = c("4a4458"); p.onSecondaryContainer = c("e8def8");
        p.tertiary = c("efb8c8"); p.onTertiary = c("492532"); p.tertiaryContainer = c("633b48"); p.onTertiaryContainer = c("ffd8e4");
        p.error = c("f2b8b5"); p.onError = c("601410"); p.errorContainer = c("8c1d18"); p.onErrorContainer = c("f9dedc");
        p.background = c("141218"); p.onBackground = c("e6e0e9"); p.surface = c("141218"); p.onSurface = c("e6e0e9");
        p.surfaceVariant = c("49454f"); p.onSurfaceVariant = c("cac4d0");
        p.lowest = c("0f0d13"); p.low = c("1d1b20"); p.container = c("211f26"); p.high = c("2b2930"); p.highest = c("36343b");
        p.outline = c("938f99"); p.outlineVariant = c("49454f");
        p.inverseSurface = c("e6e0e9"); p.inverseOnSurface = c("322f35"); p.inversePrimary = c("6750a4");
        p.success = c("8fd694"); p.successContainer = c("1e4d26"); p.onSuccessContainer = c("c8f5cc");
        String[] charts = {"cfbdfe", "a5b4fc", "93c5fd", "67e8f9", "5eead4", "86efac", "d9f99d", "fcd34d", "fdba74", "fca5a5", "f9a8d4", "d7b8ac"};
        for (int i = 0; i < charts.length; i++) p.charts[i] = c(charts[i]);
        return p;
    }
}
