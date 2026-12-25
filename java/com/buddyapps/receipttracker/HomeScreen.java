package com.buddyapps.receipttracker;

import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/** Home dashboard: monthly total, comparison with last month, category breakdown and recent expenses. */
class HomeScreen {
    private final MainActivity act;
    private String month;

    HomeScreen(MainActivity act) {
        this.act = act;
        this.month = Dates.currentMonthKey();
    }

    View build() {
        final MainActivity ctx = act;
        final String currentMonth = Dates.currentMonthKey();
        if (month == null || month.compareTo(currentMonth) > 0) month = currentMonth;

        final Db.MonthlySummary summary = act.db.monthlySummary(month);
        final String base = summary.baseCurrency;
        final String monthLabel = Dates.formatMonthLabel(month);
        final String previousMonth = Dates.addMonths(month, -1);
        final boolean canGoNext = Dates.addMonths(month, 1).compareTo(currentMonth) <= 0;
        final boolean isCurrent = month.equals(currentMonth);
        final double delta = summary.previousTotalMinor == 0 ? 0
                : ((summary.totalMinor - summary.previousTotalMinor) / (double) Math.abs(summary.previousTotalMinor)) * 100.0;
        final boolean hasDelta = summary.previousTotalMinor != 0;

        LinearLayout page = Ui.column(ctx);
        page.setBackgroundColor(Theme.P.surface);

        // ---- top app bar
        LinearLayout header = Ui.row(ctx);
        header.setPadding(Ui.dp(ctx, 20), Ui.dp(ctx, 12), Ui.dp(ctx, 10), Ui.dp(ctx, 6));
        LinearLayout titles = Ui.column(ctx);
        titles.addView(Ui.text(ctx, "Receipt Tracker", 22, Theme.P.onSurface, Theme.bold()));
        TextView subtitle = Ui.text(ctx, monthLabel + " \u00B7 " + base, 13, Theme.P.onSurfaceVariant, Theme.regular());
        LinearLayout.LayoutParams subP = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subP.topMargin = Ui.dp(ctx, 3);
        titles.addView(subtitle, subP);
        header.addView(titles, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String themeIcon = "system".equals(Theme.themePref) ? "brightness_auto" : ("light".equals(Theme.themePref) ? "light_mode" : "dark_mode");
        header.addView(Ui.iconButton(ctx, themeIcon, Theme.P.onSurfaceVariant, 0, v -> {
            Theme.cycleTheme(ctx);
            Theme.init(ctx);
            act.recreate();
        }));
        header.addView(Ui.iconButton(ctx, "manage_search", Theme.P.onSurfaceVariant, 0, v -> act.showTab(MainActivity.TAB_EXPENSES)));
        page.addView(header);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        LinearLayout content = Ui.column(ctx);
        content.setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 6), Ui.dp(ctx, 16), Ui.dp(ctx, 28));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(scroll, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- hero card
        LinearLayout hero = Ui.column(ctx);
        hero.setBackground(Ui.round(ctx, Theme.P.primary, 28));
        hero.setElevation(Ui.dp(ctx, 2));
        hero.setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 8), Ui.dp(ctx, 14), Ui.dp(ctx, 18));

        LinearLayout navRow = Ui.row(ctx);
        TextView prev = Ui.iconButton(ctx, "chevron_left", Theme.P.onPrimary, 0, v -> {
            this.month = previousMonth;
            act.render();
        });
        navRow.addView(prev);

        TextView monthView = Ui.text(ctx, monthLabel, 14, Theme.P.onPrimary, Theme.medium());
        monthView.setGravity(Gravity.CENTER);
        navRow.addView(monthView, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView next = Ui.iconButton(ctx, "chevron_right",
                canGoNext ? Theme.P.onPrimary : Theme.alpha(Theme.P.onPrimary, 0.3f), 0, v -> {
            if (!canGoNext) return;
            this.month = Dates.addMonths(this.month, 1);
            act.render();
        });
        navRow.addView(next);
        if (!isCurrent) {
            TextView today = Ui.pill(ctx, "This month", Theme.alpha(Theme.P.onPrimary, 0.18f), Theme.P.onPrimary, v -> {
                this.month = Dates.currentMonthKey();
                act.render();
            });
            LinearLayout.LayoutParams tp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.leftMargin = Ui.dp(ctx, 4);
            navRow.addView(today, tp);
        }
        hero.addView(navRow);

        TextView totalLabel = Ui.text(ctx, "Total spent", 14, Theme.alpha(Theme.P.onPrimary, 0.85f), Theme.regular());
        LinearLayout.LayoutParams tlp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.dp(ctx, 6);
        tlp.topMargin = Ui.dp(ctx, 14);
        hero.addView(totalLabel, tlp);

        TextView totalValue = Ui.text(ctx, Money.formatMoney(summary.totalMinor, base), 36, Theme.P.onPrimary, Theme.regular());
        LinearLayout.LayoutParams tvp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tvp.leftMargin = Ui.dp(ctx, 6);
        tvp.topMargin = Ui.dp(ctx, 2);
        hero.addView(totalValue, tvp);

        FlowLayout badges = new FlowLayout(ctx, 8, 8);
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.leftMargin = Ui.dp(ctx, 6);
        bp.topMargin = Ui.dp(ctx, 12);
        hero.addView(badges, bp);

        String countText = summary.expenseCount + (summary.expenseCount == 1 ? " expense" : " expenses");
        badges.addView(heroBadge(ctx, null, countText));
        if (hasDelta) {
            String deltaText = String.format(Locale.US, "%s%.1f%% vs last month", delta > 0 ? "+" : "", delta);
            badges.addView(heroBadge(ctx, delta >= 0 ? "trending_up" : "trending_down", deltaText));
        } else if (summary.previousTotalMinor == 0 && summary.totalMinor != 0) {
            badges.addView(heroBadge(ctx, null, "No spending in " + Dates.formatMonthLabel(previousMonth)));
        }

        if (summary.unconvertedCount > 0) {
            LinearLayout warn = Ui.row(ctx);
            warn.setBackground(Ui.clickable(ctx, Theme.alpha(Theme.P.onPrimary, 0.16f), 16));
            warn.setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 9), Ui.dp(ctx, 12), Ui.dp(ctx, 9));
            TextView wi = Ui.icon(ctx, "warning", 18, Theme.P.onPrimary);
            warn.addView(wi);
            TextView wt = Ui.text(ctx, summary.unconvertedCount + (summary.unconvertedCount == 1
                    ? " expense has no exchange rate and is not included"
                    : " expenses have no exchange rate and are not included"), 12, Theme.P.onPrimary, Theme.regular());
            LinearLayout.LayoutParams wtp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            wtp.leftMargin = Ui.dp(ctx, 8);
            warn.addView(wt, wtp);
            warn.setOnClickListener(v -> act.openExpensesForMonth(this.month));
            LinearLayout.LayoutParams wp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wp.leftMargin = Ui.dp(ctx, 6);
            wp.topMargin = Ui.dp(ctx, 12);
            hero.addView(warn, wp);
        }
        content.addView(hero);

        // ---- quick search
        LinearLayout searchBox = Ui.row(ctx);
        searchBox.setBackground(Ui.roundStroke(ctx, Theme.P.high, 16, Theme.alpha(Theme.P.outlineVariant, 0.6f), 1));
        searchBox.setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 2), Ui.dp(ctx, 8), Ui.dp(ctx, 2));
        LinearLayout searchInner = Ui.row(ctx);
        searchInner.addView(Ui.icon(ctx, "search", 20, Theme.P.onSurfaceVariant));
        final EditText searchInput = new EditText(ctx);
        searchInput.setHint("Search merchant or notes");
        searchInput.setSingleLine(true);
        searchInput.setTextSize(15);
        searchInput.setTextColor(Theme.P.onSurface);
        searchInput.setHintTextColor(Theme.alpha(Theme.P.onSurfaceVariant, 0.7f));
        searchInput.setTypeface(Theme.regular());
        searchInput.setBackgroundColor(0x00000000);
        searchInput.setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 8), Ui.dp(ctx, 12));
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        searchInput.setIncludeFontPadding(false);
        LinearLayout.LayoutParams sip = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sip.leftMargin = Ui.dp(ctx, 6);
        searchInner.addView(searchInput, sip);
        TextView searchBtn = Ui.text(ctx, "Search", 14, Theme.P.primary, Theme.medium());
        searchBtn.setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 10), Ui.dp(ctx, 6), Ui.dp(ctx, 10));
        searchBtn.setBackground(Ui.clickable(ctx, 0x00000000, 20));
        Runnable doSearch = () -> {
            String q = searchInput.getText().toString().trim();
            if (!q.isEmpty()) act.openExpensesWithQuery(q);
        };
        searchBtn.setOnClickListener(v -> doSearch.run());
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                doSearch.run();
                return true;
            }
            return false;
        });
        searchInner.addView(searchBtn);
        searchBox.addView(searchInner, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams sbp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbp.topMargin = Ui.dp(ctx, 16);
        content.addView(searchBox, sbp);

        // ---- empty state or dashboard sections
        if (summary.expenseCount == 0) {
            LinearLayout empty = Ui.outlinedCard(ctx, Theme.P.low, 28, 24);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams ep = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ep.topMargin = Ui.dp(ctx, 16);
            content.addView(empty, ep);

            TextView tile = Ui.icon(ctx, "receipt_long", 30, Theme.P.primary);
            tile.setBackground(Ui.circle(ctx, Theme.P.primaryContainer));
            LinearLayout.LayoutParams tilep = Ui.lp(Ui.dp(ctx, 64), Ui.dp(ctx, 64));
            empty.addView(tile, tilep);

            TextView title = Ui.text(ctx, "No expenses in " + monthLabel, 17, Theme.P.onSurface, Theme.medium());
            title.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams ttp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ttp.topMargin = Ui.dp(ctx, 14);
            empty.addView(title, ttp);

            TextView desc = Ui.text(ctx, "Add one manually or scan a receipt \u2014 everything stays on this device.", 14, Theme.P.onSurfaceVariant, Theme.regular());
            desc.setGravity(Gravity.CENTER);
            desc.setLineSpacing(Ui.dp(ctx, 2), 1f);
            LinearLayout.LayoutParams dp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dp.topMargin = Ui.dp(ctx, 6);
            empty.addView(desc, dp);

            LinearLayout addBtn = Ui.button(ctx, "add", "Add expense", Ui.STYLE_PRIMARY, v -> act.openEditor(null));
            LinearLayout.LayoutParams abp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            abp.topMargin = Ui.dp(ctx, 16);
            empty.addView(addBtn, abp);
        } else {
            // category breakdown
            LinearLayout catCard = Ui.outlinedCard(ctx, Theme.P.surface, 28, 20);
            LinearLayout.LayoutParams ccp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ccp.topMargin = Ui.dp(ctx, 16);
            content.addView(catCard, ccp);
            catCard.addView(categoryHeader(ctx, "Spending by category", "Where your money went in " + monthLabel, "Details",
                    v -> act.openExpensesForMonth(this.month)));

            for (Db.SummaryCategory sc : summary.categories) {
                LinearLayout row = Ui.row(ctx);
                LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.topMargin = Ui.dp(ctx, 14);
                catCard.addView(row, rp);

                int color = Theme.chart(sc.color);
                TextView tile = Ui.icon(ctx, sc.icon, 20, color);
                tile.setBackground(Ui.circle(ctx, Theme.alpha(color, 0.15f)));
                row.addView(tile, Ui.lp(Ui.dp(ctx, 40), Ui.dp(ctx, 40)));

                LinearLayout mid = Ui.column(ctx);
                LinearLayout.LayoutParams mp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                mp.leftMargin = Ui.dp(ctx, 12);
                row.addView(mid, mp);

                LinearLayout nameRow = Ui.row(ctx);
                nameRow.setGravity(Gravity.BOTTOM);
                TextView name = Ui.text(ctx, sc.name, 14, Theme.P.onSurface, Theme.medium());
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                nameRow.addView(name, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView count = Ui.text(ctx, String.valueOf(sc.count), 11, Theme.P.onSurfaceVariant, Theme.regular());
                LinearLayout.LayoutParams countP = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                countP.leftMargin = Ui.dp(ctx, 6);
                countP.bottomMargin = Ui.dp(ctx, 2);
                nameRow.addView(count, countP);
                TextView amount = Ui.text(ctx, Money.formatMoney(sc.totalMinor, base), 14, Theme.P.onSurface, Theme.medium());
                LinearLayout.LayoutParams amtP = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                amtP.leftMargin = Ui.dp(ctx, 10);
                nameRow.addView(amount, amtP);
                mid.addView(nameRow);

                int percent = (int) Math.round(sc.share * 100);
                LinearLayout barRow = Ui.row(ctx);
                LinearLayout.LayoutParams brp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                brp.topMargin = Ui.dp(ctx, 8);
                mid.addView(barRow, brp);

                LinearLayout track = new LinearLayout(ctx);
                track.setOrientation(LinearLayout.HORIZONTAL);
                track.setBackground(Ui.round(ctx, Theme.P.highest, 3));
                int fillWeight = Math.max(3, Math.min(100, percent));
                View fill = new View(ctx);
                fill.setBackground(Ui.round(ctx, color, 3));
                track.addView(fill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, fillWeight));
                if (fillWeight < 100) {
                    track.addView(new View(ctx), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 100 - fillWeight));
                }
                barRow.addView(track, Ui.lp(0, Ui.dp(ctx, 6), 1f));

                TextView pct = Ui.text(ctx, percent + "%", 11, Theme.P.onSurfaceVariant, Theme.medium());
                pct.setGravity(Gravity.END);
                LinearLayout.LayoutParams pctP = Ui.lp(Ui.dp(ctx, 38), ViewGroup.LayoutParams.WRAP_CONTENT);
                pctP.leftMargin = Ui.dp(ctx, 8);
                barRow.addView(pct, pctP);
            }

            // recent expenses
            LinearLayout recentCard = Ui.outlinedCard(ctx, Theme.P.surface, 28, 20);
            LinearLayout.LayoutParams rcp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rcp.topMargin = Ui.dp(ctx, 16);
            content.addView(recentCard, rcp);

            Db.Filter rf = new Db.Filter();
            rf.month = month;
            rf.limit = 6;
            rf.sort = "date_desc";
            final Db.ExpenseList recent = act.db.listExpenses(rf);
            String recentSub = recent.total > recent.items.size()
                    ? "Latest " + recent.items.size() + " of " + recent.total + " in " + monthLabel
                    : recent.total + " in " + monthLabel;
            recentCard.addView(categoryHeader(ctx, "Recent expenses", recentSub, "View all",
                    v -> act.openExpensesForMonth(this.month)));
            LinearLayout rows = Ui.column(ctx);
            LinearLayout.LayoutParams rowsP = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowsP.topMargin = Ui.dp(ctx, 8);
            recentCard.addView(rows, rowsP);
            for (Expense e : recent.items) {
                final String id = e.id;
                rows.addView(Ui.expenseRow(ctx, e, base, v -> act.openEditor(id)));
            }
        }

        // ---- footer
        LinearLayout footer = Ui.row(ctx);
        footer.setGravity(Gravity.CENTER);
        footer.addView(Ui.icon(ctx, "lock", 15, Theme.P.onSurfaceVariant));
        TextView foot = Ui.text(ctx, "Single user \u00B7 no sign-in \u00B7 nothing leaves this device", 12, Theme.P.onSurfaceVariant, Theme.regular());
        LinearLayout.LayoutParams fp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fp.leftMargin = Ui.dp(ctx, 6);
        footer.addView(foot, fp);
        LinearLayout.LayoutParams footerP = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerP.topMargin = Ui.dp(ctx, 22);
        content.addView(footer, footerP);

        return page;
    }

    private View heroBadge(MainActivity ctx, String iconName, String label) {
        LinearLayout l = Ui.row(ctx);
        l.setBackground(Ui.round(ctx, Theme.alpha(Theme.P.onPrimary, 0.16f), 14));
        l.setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 5), Ui.dp(ctx, 10), Ui.dp(ctx, 5));
        if (iconName != null) {
            TextView ic = Ui.icon(ctx, iconName, 15, Theme.P.onPrimary);
            LinearLayout.LayoutParams ip = Ui.lp(Ui.dp(ctx, 16), Ui.dp(ctx, 16));
            ip.rightMargin = Ui.dp(ctx, 4);
            l.addView(ic, ip);
        }
        l.addView(Ui.text(ctx, label, 12, Theme.P.onPrimary, Theme.medium()));
        return l;
    }

    private View categoryHeader(final MainActivity ctx, String title, String subtitle, String actionLabel, View.OnClickListener action) {
        LinearLayout row = Ui.row(ctx);
        row.setGravity(Gravity.TOP);
        LinearLayout titles = Ui.column(ctx);
        titles.addView(Ui.text(ctx, title, 16, Theme.P.onSurface, Theme.medium()));
        TextView sub = Ui.text(ctx, subtitle, 13, Theme.P.onSurfaceVariant, Theme.regular());
        LinearLayout.LayoutParams sp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(ctx, 3);
        titles.addView(sub, sp);
        row.addView(titles, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView actionView = Ui.text(ctx, actionLabel, 14, Theme.P.primary, Theme.medium());
        actionView.setPadding(Ui.dp(ctx, 8), Ui.dp(ctx, 2), Ui.dp(ctx, 6), Ui.dp(ctx, 8));
        actionView.setBackground(Ui.clickable(ctx, 0x00000000, 14));
        actionView.setOnClickListener(action);
        row.addView(actionView);
        return row;
    }
}
