package com.buddyapps.receipttracker;

import android.app.AlertDialog;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.List;
import java.util.Locale;

/** Settings: theme, base currency, local-storage info and sample/delete data actions. */
class SettingsScreen {
    private final MainActivity act;

    SettingsScreen(MainActivity act) {
        this.act = act;
    }

    View build() {
        final MainActivity ctx = act;
        final String base = act.db.getBaseCurrency();
        final int expenseCount = act.db.countActiveExpenses();
        final int categoryCount = act.db.categories().size();
        long receiptBytes = 0;
        int receiptFiles = 0;
        File[] files = act.receiptsDir().listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isFile()) {
                    receiptFiles++;
                    receiptBytes += f.length();
                }
            }
        }

        LinearLayout page = Ui.column(ctx);
        page.setBackgroundColor(Theme.P.surface);

        LinearLayout header = Ui.row(ctx);
        header.setPadding(Ui.dp(ctx, 20), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 6));
        LinearLayout titles = Ui.column(ctx);
        titles.addView(Ui.text(ctx, "Settings", 22, Theme.P.onSurface, Theme.bold()));
        TextView subtitle = Ui.text(ctx, "Local-only \u00B7 works without a connection", 13, Theme.P.onSurfaceVariant, Theme.regular());
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(ctx, 3);
        titles.addView(subtitle, sp);
        header.addView(titles, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        page.addView(header);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        LinearLayout content = Ui.column(ctx);
        content.setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 6), Ui.dp(ctx, 16), Ui.dp(ctx, 28));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(scroll, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---------------------------------------------------------- Appearance
        LinearLayout appearance = Ui.outlinedCard(ctx, Theme.P.surface, 28, 20);
        content.addView(appearance, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        appearance.addView(cardHeader(ctx, "contrast", "Appearance",
                "Follow your device setting or pick a theme for this app.", true));
        LinearLayout segmented = Ui.row(ctx);
        segmented.setBackground(Ui.roundStroke(ctx, Theme.P.high, 22, Theme.alpha(Theme.P.outlineVariant, 0.5f), 1));
        segmented.setPadding(Ui.dp(ctx, 3), Ui.dp(ctx, 3), Ui.dp(ctx, 3), Ui.dp(ctx, 3));
        LinearLayout.LayoutParams segP = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        segP.topMargin = Ui.dp(ctx, 16);
        appearance.addView(segmented, segP);

        String[] themeValues = {"system", "light", "dark"};
        String[] themeLabels = {"System", "Light", "Dark"};
        String[] themeIcons = {"brightness_auto", "light_mode", "dark_mode"};
        for (int i = 0; i < themeValues.length; i++) {
            final String value = themeValues[i];
            boolean selected = value.equals(Theme.themePref);
            LinearLayout seg = Ui.row(ctx);
            seg.setGravity(Gravity.CENTER);
            seg.setPadding(Ui.dp(ctx, 4), Ui.dp(ctx, 9), Ui.dp(ctx, 4), Ui.dp(ctx, 9));
            seg.setMinimumHeight(Ui.dp(ctx, 42));
            int fg = selected ? Theme.P.onSecondaryContainer : Theme.P.onSurfaceVariant;
            if (selected) seg.setBackground(Ui.clickable(ctx, Theme.P.secondaryContainer, 20));
            else seg.setBackground(Ui.clickable(ctx, 0x00000000, 20));
            TextView ic = Ui.icon(ctx, themeIcons[i], 16, fg);
            LinearLayout.LayoutParams icp = Ui.lp(Ui.dp(ctx, 18), Ui.dp(ctx, 18));
            icp.rightMargin = Ui.dp(ctx, 5);
            seg.addView(ic, icp);
            TextView lb = Ui.text(ctx, themeLabels[i], 13, fg, selected ? Theme.bold() : Theme.medium());
            lb.setSingleLine(true);
            seg.addView(lb);
            seg.setSelected(selected);
            seg.setContentDescription(themeLabels[i] + (selected ? ", selected" : ""));
            seg.setOnClickListener(v -> {
                if (value.equals(Theme.themePref)) return;
                Theme.saveTheme(ctx, value);
                Theme.init(ctx);
                act.recreateOnSettings();
            });
            LinearLayout.LayoutParams itemP = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            segmented.addView(seg, itemP);
        }

        // ---------------------------------------------------------- Base currency
        LinearLayout currencyCard = Ui.outlinedCard(ctx, Theme.P.surface, 28, 20);
        LinearLayout.LayoutParams cp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.topMargin = Ui.dp(ctx, 14);
        content.addView(currencyCard, cp);
        currencyCard.addView(cardHeader(ctx, "payments", "Base currency",
                "Dashboard totals are shown in this currency. Receipts in another currency use the exchange rate you enter when saving.", true));

        LinearLayout picker = Ui.row(ctx);
        picker.setBackground(Ui.clickableStroke(ctx, Theme.P.highest, 14, Theme.P.outlineVariant, 1));
        picker.setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 0), Ui.dp(ctx, 8), Ui.dp(ctx, 0));
        picker.setMinimumHeight(Ui.dp(ctx, 50));
        TextView pickerValue = Ui.text(ctx, currencyLabel(base), 15, Theme.P.onSurface, Theme.regular());
        pickerValue.setSingleLine(true);
        pickerValue.setEllipsize(TextUtils.TruncateAt.END);
        picker.addView(pickerValue, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        picker.addView(Ui.icon(ctx, "arrow_drop_down", 22, Theme.P.onSurfaceVariant));
        picker.setOnClickListener(v -> pickBaseCurrency());
        LinearLayout.LayoutParams pp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.topMargin = Ui.dp(ctx, 16);
        currencyCard.addView(picker, pp);

        Money.Currency info = Money.info(base);
        TextView helper = Ui.text(ctx, info.symbol + " " + info.code + " \u00B7 " + info.decimals + " decimal "
                + (info.decimals == 1 ? "place" : "places"), 12, Theme.P.onSurfaceVariant, Theme.regular());
        LinearLayout.LayoutParams hp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.topMargin = Ui.dp(ctx, 8);
        hp.leftMargin = Ui.dp(ctx, 2);
        currencyCard.addView(helper, hp);

        LinearLayout note = Ui.row(ctx);
        note.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams np = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = Ui.dp(ctx, 12);
        currencyCard.addView(note, np);
        TextView noteIcon = Ui.icon(ctx, "info", 16, Theme.P.onSurfaceVariant);
        LinearLayout.LayoutParams nip = Ui.lp(Ui.dp(ctx, 18), Ui.dp(ctx, 18));
        nip.rightMargin = Ui.dp(ctx, 8);
        nip.topMargin = Ui.dp(ctx, 1);
        note.addView(noteIcon, nip);
        TextView noteText = Ui.text(ctx, "Changing the base currency clears saved exchange-rate snapshots. Expenses already in the new currency become 1:1; re-enter rates for other foreign-currency expenses.", 12, Theme.P.onSurfaceVariant, Theme.regular());
        noteText.setLineSpacing(Ui.dp(ctx, 2), 1f);
        note.addView(noteText, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // ---------------------------------------------------------- Local data
        LinearLayout localCard = Ui.card(ctx, Theme.P.container, 28, 20);
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(ctx, 14);
        content.addView(localCard, lp);
        localCard.addView(cardHeader(ctx, "storage", "Local data",
                "Everything is stored on this device. No account, no cloud, no tracking.", false));

        LinearLayout table = Ui.column(ctx);
        table.setBackground(Ui.round(ctx, Theme.P.surface, 18));
        LinearLayout.LayoutParams tp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Ui.dp(ctx, 16);
        localCard.addView(table, tp);
        addInfoRow(ctx, table, "Storage", "SQLite \u00B7 private app storage", true);
        addInfoRow(ctx, table, "Expenses", String.valueOf(expenseCount), true);
        addInfoRow(ctx, table, "Categories", String.valueOf(categoryCount), true);
        addInfoRow(ctx, table, "Receipt images", receiptFiles + " \u00B7 " + formatBytes(receiptBytes), true);
        addInfoRow(ctx, table, "Access", "Single user \u00B7 no sign-in", false);

        // ---------------------------------------------------------- Manage data
        LinearLayout manageCard = Ui.outlinedCard(ctx, Theme.P.surface, 28, 20);
        LinearLayout.LayoutParams mp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mp.topMargin = Ui.dp(ctx, 14);
        content.addView(manageCard, mp);
        manageCard.addView(cardHeader(ctx, "folder", "Manage data",
                "Start fresh or bring back the sample dataset to explore the app. Your categories, theme and base currency are kept.", true));

        LinearLayout seedBtn = Ui.button(ctx, "auto_awesome", "Load sample expenses", Ui.STYLE_TONAL, v -> confirmSeed());
        LinearLayout.LayoutParams sbp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbp.topMargin = Ui.dp(ctx, 16);
        manageCard.addView(seedBtn, sbp);

        LinearLayout deleteBtn = Ui.button(ctx, "delete_sweep", "Delete all expenses", Ui.STYLE_DANGER, v -> {
            if (act.db.countActiveExpenses() == 0) return;
            confirmDeleteAll();
        });
        LinearLayout.LayoutParams dbp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dbp.topMargin = Ui.dp(ctx, 8);
        if (expenseCount == 0) deleteBtn.setAlpha(0.45f);
        manageCard.addView(deleteBtn, dbp);

        if (expenseCount == 0) {
            TextView none = Ui.text(ctx, "There are no expenses to delete right now.", 12, Theme.P.onSurfaceVariant, Theme.regular());
            LinearLayout.LayoutParams nop = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nop.topMargin = Ui.dp(ctx, 8);
            nop.leftMargin = Ui.dp(ctx, 2);
            manageCard.addView(none, nop);
        }

        // ---------------------------------------------------------- About / footer
        LinearLayout foot = Ui.row(ctx);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams fp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fp.topMargin = Ui.dp(ctx, 20);
        content.addView(foot, fp);
        foot.addView(Ui.icon(ctx, "cloud_off", 15, Theme.P.onSurfaceVariant));
        TextView footText = Ui.text(ctx, "Receipt Tracker 2.0 \u00B7 standalone, offline app", 12, Theme.P.onSurfaceVariant, Theme.regular());
        LinearLayout.LayoutParams ftp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ftp.leftMargin = Ui.dp(ctx, 6);
        foot.addView(footText, ftp);

        return page;
    }

    private View cardHeader(MainActivity ctx, String iconName, String title, String subtitle, boolean primaryTone) {
        LinearLayout row = Ui.row(ctx);
        row.setGravity(Gravity.TOP);
        TextView tile = Ui.icon(ctx, iconName, 22, primaryTone ? Theme.P.onPrimaryContainer : Theme.P.onSurfaceVariant);
        tile.setBackground(Ui.circle(ctx, primaryTone ? Theme.P.primaryContainer : Theme.P.surface));
        row.addView(tile, Ui.lp(Ui.dp(ctx, 40), Ui.dp(ctx, 40)));

        LinearLayout titles = Ui.column(ctx);
        titles.addView(Ui.text(ctx, title, 16, Theme.P.onSurface, Theme.medium()));
        TextView sub = Ui.text(ctx, subtitle, 13, Theme.P.onSurfaceVariant, Theme.regular());
        sub.setLineSpacing(Ui.dp(ctx, 2), 1f);
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(ctx, 3);
        titles.addView(sub, sp);
        LinearLayout.LayoutParams tp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = Ui.dp(ctx, 12);
        row.addView(titles, tp);
        return row;
    }

    private void addInfoRow(MainActivity ctx, LinearLayout table, String label, String value, boolean divider) {
        LinearLayout row = Ui.row(ctx);
        row.setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 12), Ui.dp(ctx, 14), Ui.dp(ctx, 12));
        TextView l = Ui.text(ctx, label, 14, Theme.P.onSurfaceVariant, Theme.regular());
        row.addView(l, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = Ui.text(ctx, value, 14, Theme.P.onSurface, Theme.medium());
        v.setGravity(Gravity.END);
        LinearLayout.LayoutParams vp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vp.leftMargin = Ui.dp(ctx, 12);
        row.addView(v, vp);
        table.addView(row, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (divider) {
            View line = new View(ctx);
            line.setBackgroundColor(Theme.alpha(Theme.P.outlineVariant, 0.6f));
            LinearLayout.LayoutParams lineP = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(ctx, 1)));
            lineP.leftMargin = Ui.dp(ctx, 14);
            lineP.rightMargin = Ui.dp(ctx, 14);
            table.addView(line, lineP);
        }
    }

    private String currencyLabel(String code) {
        Money.Currency c = Money.info(code);
        return c.code + " \u2014 " + c.name;
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb);
        return String.format(Locale.US, "%.1f MB", kb / 1024.0);
    }

    private void pickBaseCurrency() {
        final MainActivity ctx = act;
        final List<String> codes = Money.codes();
        final String[] labels = Money.labels();
        final String current = act.db.getBaseCurrency();
        int checked = codes.indexOf(current);
        if (checked < 0) checked = 0;
        new AlertDialog.Builder(ctx)
                .setTitle("Base currency")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    String next = codes.get(which);
                    d.dismiss();
                    if (next.equals(current)) return;
                    confirmBaseCurrency(next);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmBaseCurrency(final String next) {
        final MainActivity ctx = act;
        new AlertDialog.Builder(ctx)
                .setTitle("Change base currency to " + next + "?")
                .setMessage("Saved exchange-rate snapshots will be cleared. Expenses already in " + next
                        + " become 1:1 with the new base currency; expenses in other currencies are kept but marked as not converted until you re-enter a rate.")
                .setPositiveButton("Change", (d, w) -> {
                    act.db.updateBaseCurrency(next);
                    act.toast("Base currency set to " + next + ".");
                    act.showTab(MainActivity.TAB_SETTINGS);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmSeed() {
        final MainActivity ctx = act;
        new AlertDialog.Builder(ctx)
                .setTitle("Replace expenses with sample data?")
                .setMessage("Every current expense and attached receipt image on this device will be deleted and replaced with the built-in sample expenses (24 this month, 13 last month). This cannot be undone.")
                .setPositiveButton("Load sample data", (d, w) -> {
                    act.db.loadDemoData();
                    act.deleteAllReceiptFiles();
                    act.toast("Sample expenses loaded. Previous expenses were replaced.");
                    act.showTab(MainActivity.TAB_SETTINGS);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteAll() {
        final MainActivity ctx = act;
        new AlertDialog.Builder(ctx)
                .setTitle("Delete all expenses?")
                .setMessage("Every expense, receipt image and saved merchant rule on this device will be permanently deleted. Categories, your theme and base currency are kept. This cannot be undone.")
                .setPositiveButton("Delete everything", (d, w) -> {
                    act.db.deleteAllExpenses();
                    act.db.clearMerchantRules();
                    act.deleteAllReceiptFiles();
                    act.toast("All expenses and receipt images were deleted.");
                    act.showTab(MainActivity.TAB_SETTINGS);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
