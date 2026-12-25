package com.buddyapps.receipttracker;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Date;
import java.util.Locale;

/**
 * Last-resort diagnostics: saves any uncaught exception and shows the stack trace
 * inside the app (with a copy button), using plain framework views only.
 */
final class CrashGuard {
    static final String PREFS = "rt_crash";
    static final String KEY = "last_crash";
    private static String versionLabel = "Receipt Tracker";

    private CrashGuard() {
    }

    /** Register a process-wide handler that saves the trace before the system kills the app. */
    static void install(final Context context) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            versionLabel = context.getApplicationInfo().loadLabel(context.getPackageManager()) + " "
                    + info.versionName + " (versionCode " + code + ")";
        } catch (Throwable ignored) {
            // Keep the generic label.
        }
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            save(context.getApplicationContext(), describe(error, null));
            if (previous != null) {
                previous.uncaughtException(thread, error);
            } else {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        });
    }

    static String describe(Throwable error, String note) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println(versionLabel);
        pw.println("Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + "), "
                + Build.MANUFACTURER + " " + Build.MODEL);
        pw.println("Time: " + String.format(Locale.US, "%1$tF %1$tT", new Date()));
        if (note != null && !note.isEmpty()) pw.println(note);
        pw.println();
        error.printStackTrace(pw);
        pw.flush();
        String text = sw.toString();
        int limit = 24000;
        if (text.length() > limit) text = text.substring(0, limit) + "\n… (truncated)";
        return text;
    }

    static void save(Context context, String text) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY, text)
                    .putLong("at", System.currentTimeMillis())
                    .commit();
        } catch (Throwable ignored) {
            // Diagnostics must never make things worse.
        }
    }

    /** Save the trace and replace the screen with a readable, copyable error report. */
    static void report(Activity activity, String title, Throwable error) {
        String trace = describe(error, null);
        save(activity.getApplicationContext(), trace);
        show(activity, title, trace);
    }

    static void show(final Activity activity, String title, final String trace) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    activity.getWindow().setDecorFitsSystemWindows(true);
                } catch (Throwable ignored) {
                    // Cosmetic only.
                }
            }
            float density = activity.getResources().getDisplayMetrics().density;
            int dp = (int) (1f * density + 0.5f);
            int pad = 20 * dp;

            LinearLayout column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setBackgroundColor(0xFFFEF7FF);
            column.setPadding(pad, pad + 28 * dp, pad, pad);
            column.setFitsSystemWindows(true);

            TextView heading = new TextView(activity);
            heading.setText(title);
            heading.setTextSize(20);
            heading.setTextColor(0xFF1D1B20);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            column.addView(heading);

            TextView help = new TextView(activity);
            help.setText("Receipt Tracker saved the technical details below. Tap \"Copy details\" and paste them in the Buddy chat so the problem can be fixed, then tap Continue.");
            help.setTextSize(13);
            help.setTextColor(0xFF49454F);
            LinearLayout.LayoutParams helpP = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            helpP.topMargin = 8 * dp;
            column.addView(help, helpP);

            ScrollView scroll = new ScrollView(activity);
            scroll.setBackgroundColor(0xFFF3EDF7);
            scroll.setPadding(12 * dp, 12 * dp, 12 * dp, 12 * dp);
            LinearLayout.LayoutParams scrollP = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            scrollP.topMargin = 14 * dp;
            column.addView(scroll, scrollP);

            final TextView details = new TextView(activity);
            details.setText(trace);
            details.setTextSize(11);
            details.setTextColor(0xFF1D1B20);
            details.setTypeface(Typeface.MONOSPACE);
            details.setTextIsSelectable(true);
            details.setHorizontallyScrolling(true);
            scroll.addView(details, new ScrollView.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout buttons = new LinearLayout(activity);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(Gravity.END);
            LinearLayout.LayoutParams buttonsP = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            buttonsP.topMargin = 14 * dp;
            column.addView(buttons, buttonsP);

            Button copy = new Button(activity);
            copy.setText("Copy details");
            copy.setAllCaps(false);
            copy.setOnClickListener(v -> {
                try {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Receipt Tracker error", trace));
                    Toast.makeText(activity, "Details copied", Toast.LENGTH_SHORT).show();
                } catch (Throwable t) {
                    Toast.makeText(activity, "Could not copy", Toast.LENGTH_SHORT).show();
                }
            });
            buttons.addView(copy);

            Button go = new Button(activity);
            go.setText("Continue");
            go.setAllCaps(false);
            LinearLayout.LayoutParams goP = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            goP.leftMargin = 10 * dp;
            go.setOnClickListener(v -> {
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).commit();
                activity.recreate();
            });
            buttons.addView(go, goP);

            activity.setContentView(column);
        } catch (Throwable ignored) {
            // If even the crash screen cannot be built, fall back to the system dialog.
            if (errorFallback(activity, title, trace)) return;
        }
    }

    private static boolean errorFallback(Activity activity, String title, String trace) {
        try {
            new android.app.AlertDialog.Builder(activity)
                    .setTitle(title)
                    .setMessage(trace)
                    .setPositiveButton("OK", null)
                    .show();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
