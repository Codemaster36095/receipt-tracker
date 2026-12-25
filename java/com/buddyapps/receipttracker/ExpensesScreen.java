package com.buddyapps.receipttracker;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Searchable, filterable expense explorer with CSV/PDF export for the current result set. */
class ExpensesScreen {
    private final MainActivity act;

    String q = "";
    String month = null;
    String from = null;
    String to = null;
    Long categoryId = null;
    boolean uncategorized = false;
    String paymentMethod = null;
    String source = null;
    String sort = "date_desc";
    int limit = 50;

    private EditText searchInput;
    private LinearLayout listContainer;
    private TextView summaryView;
    private LinearLayout loadMoreHolder;

    ExpensesScreen(MainActivity act) {
        this.act = act;
    }

    void resetForQuery(String query) {
        clearFilters();
        q = query == null ? "" : query.trim();
    }

    void resetForMonth(String value) {
        clearFilters();
        month = value;
    }

    void clearFilters() {
        q = "";
        month = null;
        from = null;
        to = null;
        categoryId = null;
        uncategorized = false;
        paymentMethod = null;
        source = null;
        sort = "date_desc";
        limit = 50;
    }

    private boolean hasActiveFilters() {
        return month != null || from != null || to != null || categoryId != null || uncategorized
                || paymentMethod != null || source != null || !"date_desc".equals(sort);
    }

    private boolean hasAnyFilterIncludingSearch() {
        return hasActiveFilters() || (q != null && !q.isEmpty());
    }

    private Db.Filter currentFilter(int lim, int off) {
        Db.Filter f = new Db.Filter();
        f.q = q == null || q.trim().isEmpty() ? null : q.trim();
        f.month = month;
        f.from = from;
        f.to = to;
        f.categoryId = categoryId;
        f.uncategorized = uncategorized;
        f.paymentMethod = paymentMethod;
        f.source = source;
        f.sort = sort;
        f.limit = lim;
        f.offset = off;
        return f;
    }

    private String describeFilters() {
        StringBuilder sb = new StringBuilder();
        if (month != null) sb.append(Dates.formatMonthLabel(month));
        else if (from != null || to != null) sb.append(from == null ? "\u2026" : from).append(" to ").append(to == null ? "\u2026" : to);
        else sb.append("All time");
        if (uncategorized) sb.append(" \u00B7 Uncategorized");
        else if (categoryId != null) {
            Category c = act.db.categoryById(categoryId);
            if (c != null) sb.append(" \u00B7 ").append(c.name);
        }
        if (paymentMethod != null) sb.append(" \u00B7 ").append(Exporter.paymentMethodLabel(paymentMethod));
        if (source != null) sb.append(" \u00B7 ").append("ocr".equals(source) ? "Scanned" : "Manual");
        if (q != null && !q.trim().isEmpty()) sb.append(" \u00B7 Search: \"").append(q.trim()).append("\"");
        return sb.toString();
    }

    View build() {
        final MainActivity ctx = act;
        LinearLayout page = Ui.column(ctx);
        page.setBackgroundColor(Theme.P.surface);

        LinearLayout header = Ui.row(ctx);
        header.setPadding(Ui.dp(ctx, 20), Ui.dp(ctx, 12), Ui.dp(ctx, 12), Ui.dp(ctx, 6));
        LinearLayout titles = Ui.column(ctx);
        titles.addView(Ui.text(ctx, "Expenses", 22, Theme.P.onSurface, Theme.bold()));
        TextView subtitle = Ui.text(ctx, "Search, filter and export \u00B7 " + act.db.countActiveExpenses() + " total", 13, Theme.P.onSurfaceVariant, Theme.regular());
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

        // ---- search field
        LinearLayout searchBox = Ui.row(ctx);
        searchBox.setBackground(Ui.roundStroke(ctx, Theme.P.high, 16, Theme.alpha(Theme.P.outlineVariant, 0.6f), 1));
        searchBox.setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 2), Ui.dp(ctx, 8), Ui.dp(ctx, 2));
        searchBox.addView(Ui.icon(ctx, "search", 20, Theme.P.onSurfaceVariant));
        searchInput = new EditText(ctx);
        searchInput.setHint("Merchant or notes");
        searchInput.setSingleLine(true);
        searchInput.setTextSize(15);
        searchInput.setTextColor(Theme.P.onSurface);
        searchInput.setHintTextColor(Theme.alpha(Theme.P.onSurfaceVariant, 0.7f));
        searchInput.setTypeface(Theme.regular());
        searchInput.setBackgroundColor(0x00000000);
        searchInput.setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 8), Ui.dp(ctx, 12));
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        searchInput.setIncludeFontPadding(false);
        searchInput.setText(q);
        LinearLayout.LayoutParams sip = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sip.leftMargin = Ui.dp(ctx, 6);
        searchBox.addView(searchInput, sip);
        if (!q.isEmpty()) {
            searchBox.addView(Ui.iconButton(ctx, "close", Theme.P.onSurfaceVariant, 0, v -> {
                q = "";
                limit = 50;
                act.render();
            }));
        }
        content.addView(searchBox);

        // ---- filter chips
        HorizontalScrollView chipScroll = new HorizontalScrollView(ctx);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = Ui.row(ctx);
        chips.setPadding(0, Ui.dp(ctx, 10), Ui.dp(ctx, 8), Ui.dp(ctx, 4));
        chipScroll.addView(chips);

        Category catFilter = uncategorized ? null : (categoryId == null ? null : act.db.categoryById(categoryId));
        String catLabel = uncategorized ? "Uncategorized" : (catFilter != null ? catFilter.name : "Category");
        chips.addView(chipWithMargin(ctx, Ui.chip(ctx, "label", catLabel, uncategorized || catFilter != null, v -> pickCategory()), 8));

        String monthLabel = month == null ? "Month" : Dates.formatMonthLabel(month);
        chips.addView(chipWithMargin(ctx, Ui.chip(ctx, "date_range", monthLabel, month != null, v -> pickMonth()), 8));

        String payLabel = paymentMethod == null ? "Payment" : Exporter.paymentMethodLabel(paymentMethod);
        chips.addView(chipWithMargin(ctx, Ui.chip(ctx, "credit_card", payLabel, paymentMethod != null, v -> pickPayment()), 8));

        String sourceLabel = source == null ? "Source" : ("ocr".equals(source) ? "Scanned" : "Manual");
        chips.addView(chipWithMargin(ctx, Ui.chip(ctx, "document_scanner", sourceLabel, source != null, v -> pickSource()), 8));

        String[] sortLabels = {"Newest first", "Oldest first", "Highest amount", "Lowest amount"};
        String[] sorts = {"date_desc", "date_asc", "amount_desc", "amount_asc"};
        String sortLabel = sortLabels[0];
        for (int i = 0; i < sorts.length; i++) if (sorts[i].equals(sort)) sortLabel = sortLabels[i];
        chips.addView(chipWithMargin(ctx, Ui.chip(ctx, "sort", sortLabel, !"date_desc".equals(sort), v -> pickSort()), 8));

        if (hasAnyFilterIncludingSearch()) {
            chips.addView(chipWithMargin(ctx, Ui.chip(ctx, "close", "Clear", false, v -> {
                clearFilters();
                act.render();
            }), 8));
        }
        content.addView(chipScroll);

        // ---- export row
        LinearLayout exportRow = Ui.row(ctx);
        LinearLayout.LayoutParams erp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        erp.topMargin = Ui.dp(ctx, 6);
        content.addView(exportRow, erp);
        LinearLayout csvBtn = Ui.button(ctx, "description", "Export CSV", Ui.STYLE_TONAL, v -> startExport(false));
        LinearLayout pdfBtn = Ui.button(ctx, "picture_as_pdf", "Export PDF", Ui.STYLE_TONAL, v -> startExport(true));
        LinearLayout.LayoutParams b1 = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1.rightMargin = Ui.dp(ctx, 5);
        LinearLayout.LayoutParams b2 = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b2.leftMargin = Ui.dp(ctx, 5);
        exportRow.addView(csvBtn, b1);
        exportRow.addView(pdfBtn, b2);

        // ---- summary line
        summaryView = Ui.text(ctx, "", 13, Theme.P.onSurfaceVariant, Theme.medium());
        LinearLayout.LayoutParams smp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        smp.topMargin = Ui.dp(ctx, 14);
        smp.leftMargin = Ui.dp(ctx, 4);
        content.addView(summaryView, smp);

        // ---- list
        listContainer = Ui.column(ctx);
        LinearLayout.LayoutParams lcp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lcp.topMargin = Ui.dp(ctx, 4);
        content.addView(listContainer, lcp);

        loadMoreHolder = Ui.column(ctx);
        content.addView(loadMoreHolder, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Live search: update results as the user types (no full rebuild, keeps focus).
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String value = s.toString().trim();
                if (!value.equals(q)) {
                    q = value;
                    limit = 50;
                    refreshResults();
                }
            }
        });

        refreshResults();
        return page;
    }

    private View chipWithMargin(MainActivity ctx, View chip, int rightDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.rightMargin = Ui.dp(ctx, rightDp);
        chip.setLayoutParams(p);
        return chip;
    }

    private void refreshResults() {
        final MainActivity ctx = act;
        if (listContainer == null) return;
        Db.ExpenseList list = act.db.listExpenses(currentFilter(limit, 0));

        StringBuilder sum = new StringBuilder();
        sum.append(list.total).append(list.total == 1 ? " expense" : " expenses");
        sum.append(" \u00B7 ").append(Money.formatMoney(list.totalBaseMinor, list.baseCurrency));
        if (list.unconvertedCount > 0) {
            sum.append(" \u00B7 ").append(list.unconvertedCount).append(" not converted");
        }
        summaryView.setText(sum.toString());

        listContainer.removeAllViews();
        loadMoreHolder.removeAllViews();

        if (list.items.isEmpty()) {
            boolean filtered = hasAnyFilterIncludingSearch();
            LinearLayout empty = Ui.outlinedCard(ctx, Theme.P.low, 24, 22);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams ep = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ep.topMargin = Ui.dp(ctx, 10);
            listContainer.addView(empty, ep);

            TextView tile = Ui.icon(ctx, filtered ? "search" : "receipt_long", 28, Theme.P.primary);
            tile.setBackground(Ui.circle(ctx, Theme.P.primaryContainer));
            empty.addView(tile, Ui.lp(Ui.dp(ctx, 56), Ui.dp(ctx, 56)));

            TextView title = Ui.text(ctx, filtered ? "No expenses match your filters" : "No expenses yet", 16, Theme.P.onSurface, Theme.medium());
            title.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams ttp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ttp.topMargin = Ui.dp(ctx, 12);
            empty.addView(title, ttp);

            TextView desc = Ui.text(ctx, filtered
                    ? "Try a different search term or clear the filters."
                    : "Add one manually or scan a receipt \u2014 everything stays on this device.", 13, Theme.P.onSurfaceVariant, Theme.regular());
            desc.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dp.topMargin = Ui.dp(ctx, 5);
            empty.addView(desc, dp);

            LinearLayout actionBtn;
            if (filtered) {
                actionBtn = Ui.button(ctx, "close", "Clear filters", Ui.STYLE_TONAL, v -> {
                    clearFilters();
                    act.render();
                });
            } else {
                actionBtn = Ui.button(ctx, "add", "Add expense", Ui.STYLE_PRIMARY, v -> act.openEditor(null));
            }
            LinearLayout.LayoutParams abp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            abp.topMargin = Ui.dp(ctx, 14);
            empty.addView(actionBtn, abp);
            return;
        }

        for (Expense e : list.items) {
            final String id = e.id;
            listContainer.addView(Ui.expenseRow(ctx, e, list.baseCurrency, v -> act.openEditor(id)));
        }
        if (list.items.size() < list.total) {
            int remaining = list.total - list.items.size();
            LinearLayout more = Ui.button(ctx, "expand_more", "Load more (" + remaining + " remaining)", Ui.STYLE_TONAL, v -> {
                limit += 50;
                refreshResults();
            });
            LinearLayout.LayoutParams mp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mp.topMargin = Ui.dp(ctx, 10);
            loadMoreHolder.addView(more, mp);
        }
    }

    private void startExport(final boolean pdf) {
        final MainActivity ctx = act;
        Db.Filter f = currentFilter(2000, 0);
        final Db.ExpenseList all = act.db.listExpenses(f);
        if (all.total == 0) {
            act.toast("There are no expenses to export.");
            return;
        }
        final String description = describeFilters();
        act.exportAsync(pdf, new ArrayList<>(all.items), all.baseCurrency, description, all.totalBaseMinor, all.unconvertedCount);
    }

    // ------------------------------------------------------------- filter dialogs

    private void pickCategory() {
        final MainActivity ctx = act;
        final List<Category> cats = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        labels.add("All categories");
        labels.add("Uncategorized");
        for (Category c : act.db.categories()) {
            if ("Uncategorized".equals(c.name)) continue;
            cats.add(c);
            labels.add(c.name);
        }
        int checked = 0;
        if (uncategorized) checked = 1;
        else if (categoryId != null) {
            for (int i = 0; i < cats.size(); i++) if (cats.get(i).id == categoryId) checked = i + 2;
        }
        new AlertDialog.Builder(ctx)
                .setTitle("Category")
                .setSingleChoiceItems(labels.toArray(new String[0]), checked, (d, which) -> {
                    if (which == 0) {
                        categoryId = null;
                        uncategorized = false;
                    } else if (which == 1) {
                        categoryId = null;
                        uncategorized = true;
                    } else {
                        uncategorized = false;
                        categoryId = cats.get(which - 2).id;
                    }
                    limit = 50;
                    d.dismiss();
                    act.render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickMonth() {
        final MainActivity ctx = act;
        final String current = Dates.currentMonthKey();
        final List<String> keys = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        labels.add("All months");
        keys.add(null);
        for (int i = 0; i < 24; i++) {
            String key = Dates.addMonths(current, -i);
            keys.add(key);
            labels.add(Dates.formatMonthLabel(key));
        }
        int checked = 0;
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i) != null && keys.get(i).equals(month)) checked = i;
        }
        new AlertDialog.Builder(ctx)
                .setTitle("Month")
                .setSingleChoiceItems(labels.toArray(new String[0]), checked, (d, which) -> {
                    month = keys.get(which);
                    from = null;
                    to = null;
                    limit = 50;
                    d.dismiss();
                    act.render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickPayment() {
        final MainActivity ctx = act;
        final String[] values = {null, "card", "cash", "bank_transfer", "mobile_wallet", "other"};
        final String[] labels = {"Any method", "Card", "Cash", "Bank transfer", "Mobile wallet", "Other"};
        int checked = 0;
        for (int i = 0; i < values.length; i++) if (values[i] != null && values[i].equals(paymentMethod)) checked = i;
        new AlertDialog.Builder(ctx)
                .setTitle("Payment method")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    paymentMethod = values[which];
                    limit = 50;
                    d.dismiss();
                    act.render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickSource() {
        final MainActivity ctx = act;
        final String[] values = {null, "ocr", "manual"};
        final String[] labels = {"Any source", "Scanned (OCR)", "Manual"};
        int checked = 0;
        for (int i = 0; i < values.length; i++) if (values[i] != null && values[i].equals(source)) checked = i;
        new AlertDialog.Builder(ctx)
                .setTitle("Source")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    source = values[which];
                    limit = 50;
                    d.dismiss();
                    act.render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickSort() {
        final MainActivity ctx = act;
        final String[] values = {"date_desc", "date_asc", "amount_desc", "amount_asc"};
        final String[] labels = {"Newest first", "Oldest first", "Highest amount", "Lowest amount"};
        int checked = 0;
        for (int i = 0; i < values.length; i++) if (values[i].equals(sort)) checked = i;
        new AlertDialog.Builder(ctx)
                .setTitle("Sort by")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    sort = values[which];
                    limit = 50;
                    d.dismiss();
                    act.render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
