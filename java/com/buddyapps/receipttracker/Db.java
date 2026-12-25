package com.buddyapps.receipttracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Local SQLite storage: categories, expenses, merchant rules and settings. */
class Db extends SQLiteOpenHelper {
    private static final String NAME = "receipt_tracker.db";
    private static final int VERSION = 1;
    private static Db instance;

    static synchronized Db get(Context context) {
        if (instance == null) instance = new Db(context.getApplicationContext());
        return instance;
    }

    private Db(Context context) {
        super(context, NAME, null, VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE categories ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL UNIQUE, "
                + "icon TEXT NOT NULL DEFAULT 'category', "
                + "color TEXT NOT NULL DEFAULT 'neutral', "
                + "keywords TEXT NOT NULL DEFAULT '', "
                + "sort_order INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE expenses ("
                + "id TEXT PRIMARY KEY, "
                + "merchant TEXT NOT NULL, "
                + "purchase_date TEXT NOT NULL, "
                + "total_minor INTEGER NOT NULL, "
                + "tax_minor INTEGER, "
                + "tax_included INTEGER NOT NULL DEFAULT 0, "
                + "currency TEXT NOT NULL, "
                + "base_currency TEXT NOT NULL, "
                + "fx_rate REAL, "
                + "base_total_minor INTEGER, "
                + "category_id INTEGER REFERENCES categories(id) ON DELETE SET NULL, "
                + "payment_method TEXT, "
                + "notes TEXT, "
                + "source TEXT NOT NULL DEFAULT 'manual', "
                + "receipt_path TEXT, "
                + "created_at TEXT NOT NULL, "
                + "updated_at TEXT NOT NULL, "
                + "deleted_at TEXT)");
        db.execSQL("CREATE INDEX idx_expenses_date ON expenses(deleted_at, purchase_date)");
        db.execSQL("CREATE INDEX idx_expenses_category ON expenses(category_id)");
        db.execSQL("CREATE TABLE merchant_rules ("
                + "merchant_pattern TEXT PRIMARY KEY, "
                + "category_id INTEGER NOT NULL REFERENCES categories(id) ON DELETE CASCADE, "
                + "source TEXT NOT NULL DEFAULT 'user', "
                + "updated_at TEXT NOT NULL)");
        db.execSQL("CREATE TABLE settings ("
                + "key TEXT PRIMARY KEY, "
                + "value TEXT NOT NULL, "
                + "updated_at TEXT NOT NULL)");

        for (int i = 0; i < SeedCategories.NAMES.length; i++) {
            ContentValues v = new ContentValues();
            v.put("name", SeedCategories.NAMES[i]);
            v.put("icon", SeedCategories.ICONS[i]);
            v.put("color", SeedCategories.COLORS[i]);
            v.put("keywords", SeedCategories.KEYWORDS[i]);
            v.put("sort_order", i);
            db.insert("categories", null, v);
        }
        ContentValues s = new ContentValues();
        s.put("key", "base_currency");
        s.put("value", Money.DEFAULT_BASE);
        s.put("updated_at", Dates.nowISO());
        db.insert("settings", null, s);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // First shipped version.
    }

    // ---------------------------------------------------------------- settings

    String getBaseCurrency() {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT value FROM settings WHERE key = 'base_currency'", null);
        try {
            if (c.moveToFirst()) {
                String stored = c.getString(0);
                if (stored != null) {
                    stored = stored.trim().toUpperCase(Locale.US);
                    if (Money.isSupported(stored)) return stored;
                }
            }
        } finally {
            c.close();
        }
        return Money.DEFAULT_BASE;
    }

    private void setSetting(SQLiteDatabase db, String key, String value) {
        ContentValues v = new ContentValues();
        v.put("key", key);
        v.put("value", value);
        v.put("updated_at", Dates.nowISO());
        db.insertWithOnConflict("settings", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Change the base currency and wipe FX snapshots that are no longer valid. */
    void updateBaseCurrency(String currency) {
        String next = currency.trim().toUpperCase(Locale.US);
        String previous = getBaseCurrency();
        if (previous.equals(next)) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            setSetting(db, "base_currency", next);
            db.execSQL("UPDATE expenses SET base_currency = ?, "
                            + "fx_rate = CASE WHEN currency = ? THEN 1 ELSE NULL END, "
                            + "base_total_minor = CASE WHEN currency = ? THEN total_minor ELSE NULL END, "
                            + "updated_at = ? WHERE deleted_at IS NULL",
                    new Object[]{next, next, next, Dates.nowISO()});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // -------------------------------------------------------------- categories

    List<Category> categories() {
        List<Category> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, name, icon, color, keywords FROM categories ORDER BY sort_order ASC, id ASC", null);
        try {
            while (c.moveToNext()) out.add(readCategory(c));
        } finally {
            c.close();
        }
        return out;
    }

    private static Category readCategory(Cursor c) {
        Category category = new Category();
        category.id = c.getLong(0);
        category.name = c.getString(1);
        category.icon = c.getString(2);
        category.color = c.getString(3);
        String keywords = c.getString(4);
        category.keywords = (keywords == null || keywords.isEmpty()) ? new String[0] : keywords.split("\u001F");
        return category;
    }

    Category categoryById(long id) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, name, icon, color, keywords FROM categories WHERE id = ?",
                new String[]{String.valueOf(id)});
        try {
            return c.moveToFirst() ? readCategory(c) : null;
        } finally {
            c.close();
        }
    }

    Category categoryByName(String name) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, name, icon, color, keywords FROM categories WHERE name = ?", new String[]{name});
        try {
            return c.moveToFirst() ? readCategory(c) : null;
        } finally {
            c.close();
        }
    }

    // ---------------------------------------------------------------- expenses

    private static final String EXPENSE_SELECT =
            "SELECT e.id, e.merchant, e.purchase_date, e.total_minor, e.tax_minor, e.tax_included, "
                    + "e.currency, e.base_currency, e.fx_rate, e.base_total_minor, e.category_id, "
                    + "e.payment_method, e.notes, e.source, e.receipt_path, e.created_at, e.updated_at, "
                    + "c.id, c.name, c.icon, c.color, c.keywords "
                    + "FROM expenses e LEFT JOIN categories c ON c.id = e.category_id ";

    private static Expense readExpense(Cursor c) {
        Expense e = new Expense();
        e.id = c.getString(0);
        e.merchant = c.getString(1);
        e.purchaseDate = c.getString(2);
        e.totalMinor = c.getLong(3);
        e.taxMinor = c.isNull(4) ? null : c.getLong(4);
        e.taxIncluded = c.getInt(5) == 1;
        e.currency = c.getString(6);
        e.baseCurrency = c.getString(7);
        e.fxRate = c.isNull(8) ? null : c.getDouble(8);
        e.baseTotalMinor = c.isNull(9) ? null : c.getLong(9);
        e.categoryId = c.isNull(10) ? null : c.getLong(10);
        e.paymentMethod = c.isNull(11) ? null : c.getString(11);
        e.notes = c.isNull(12) ? null : c.getString(12);
        e.source = c.getString(13);
        e.receiptPath = c.isNull(14) ? null : c.getString(14);
        e.createdAt = c.getString(15);
        e.updatedAt = c.getString(16);
        if (!c.isNull(17)) {
            Category cat = new Category();
            cat.id = c.getLong(17);
            cat.name = c.getString(18);
            cat.icon = c.getString(19);
            cat.color = c.getString(20);
            String kw = c.getString(21);
            cat.keywords = (kw == null || kw.isEmpty()) ? new String[0] : kw.split("\u001F");
            e.category = cat;
        }
        return e;
    }

    Expense getExpense(String id) {
        Cursor c = getReadableDatabase().rawQuery(
                EXPENSE_SELECT + "WHERE e.id = ? AND e.deleted_at IS NULL", new String[]{id});
        try {
            return c.moveToFirst() ? readExpense(c) : null;
        } finally {
            c.close();
        }
    }

    static class Filter {
        String q;
        String month;
        String from;
        String to;
        Long categoryId;
        boolean uncategorized;
        String currency;
        String paymentMethod;
        String source;
        String sort = "date_desc";
        int limit = 50;
        int offset = 0;
    }

    static class ExpenseList {
        List<Expense> items = new ArrayList<>();
        int total;
        long totalBaseMinor;
        String baseCurrency;
        int unconvertedCount;
    }

    private static String likeArg(String token) {
        String escaped = token.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /** Build WHERE clause + args shared by list and aggregate queries. Returns null for an empty search. */
    private static Object[] buildWhere(Filter f, List<String> args) {
        StringBuilder sql = new StringBuilder("e.deleted_at IS NULL");
        if (f.month != null && Dates.isValidMonthKey(f.month)) {
            String[] range = Dates.monthRange(f.month);
            sql.append(" AND e.purchase_date >= ? AND e.purchase_date < ?");
            args.add(range[0]);
            args.add(range[1]);
        }
        if (f.from != null) {
            sql.append(" AND e.purchase_date >= ?");
            args.add(f.from);
        }
        if (f.to != null) {
            sql.append(" AND e.purchase_date <= ?");
            args.add(f.to);
        }
        if (f.uncategorized) {
            sql.append(" AND e.category_id IS NULL");
        } else if (f.categoryId != null) {
            sql.append(" AND e.category_id = ?");
            args.add(String.valueOf(f.categoryId));
        }
        if (f.currency != null) {
            sql.append(" AND e.currency = ?");
            args.add(f.currency);
        }
        if (f.paymentMethod != null) {
            sql.append(" AND e.payment_method = ?");
            args.add(f.paymentMethod);
        }
        if (f.source != null) {
            sql.append(" AND e.source = ?");
            args.add(f.source);
        }
        if (f.q != null && !f.q.trim().isEmpty()) {
            String[] tokens = f.q.trim().toLowerCase(Locale.US).split("\\s+");
            int used = 0;
            for (String token : tokens) {
                if (token.isEmpty()) continue;
                sql.append(" AND (e.merchant LIKE ? ESCAPE '\\' OR IFNULL(e.notes, '') LIKE ? ESCAPE '\\')");
                String arg = likeArg(token);
                args.add(arg);
                args.add(arg);
                used++;
            }
            if (used == 0) return null;
        }
        return new Object[]{sql.toString()};
    }

    ExpenseList listExpenses(Filter f) {
        ExpenseList result = new ExpenseList();
        result.baseCurrency = getBaseCurrency();
        List<String> args = new ArrayList<>();
        Object[] where = buildWhere(f, args);
        if (where == null) return result;
        String whereSql = (String) where[0];
        SQLiteDatabase db = getReadableDatabase();

        Cursor agg = db.rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(COALESCE(e.base_total_minor, 0)), 0), "
                        + "COALESCE(SUM(CASE WHEN e.base_total_minor IS NULL THEN 1 ELSE 0 END), 0) "
                        + "FROM expenses e WHERE " + whereSql,
                args.toArray(new String[0]));
        try {
            if (agg.moveToFirst()) {
                result.total = agg.getInt(0);
                result.totalBaseMinor = agg.getLong(1);
                result.unconvertedCount = agg.getInt(2);
            }
        } finally {
            agg.close();
        }

        String orderBy;
        if ("date_asc".equals(f.sort)) orderBy = "e.purchase_date ASC, e.created_at ASC, e.id ASC";
        else if ("amount_desc".equals(f.sort)) orderBy = "COALESCE(e.base_total_minor, 0) DESC, e.purchase_date DESC, e.id DESC";
        else if ("amount_asc".equals(f.sort)) orderBy = "COALESCE(e.base_total_minor, 0) ASC, e.purchase_date DESC, e.id DESC";
        else orderBy = "e.purchase_date DESC, e.created_at DESC, e.id DESC";

        List<String> pageArgs = new ArrayList<>(args);
        pageArgs.add(String.valueOf(Math.max(1, Math.min(1000, f.limit))));
        pageArgs.add(String.valueOf(Math.max(0, f.offset)));
        Cursor c = db.rawQuery(EXPENSE_SELECT + "WHERE " + whereSql + " ORDER BY " + orderBy
                + " LIMIT ? OFFSET ?", pageArgs.toArray(new String[0]));
        try {
            while (c.moveToNext()) result.items.add(readExpense(c));
        } finally {
            c.close();
        }
        return result;
    }

    int countActiveExpenses() {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM expenses WHERE deleted_at IS NULL", null);
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    /** Derive the base-currency snapshot for an expense about to be saved. */
    private static void applySnapshot(Expense e, String baseCurrency) {
        if (e.currency.equals(baseCurrency)) {
            e.fxRate = 1.0;
            e.baseTotalMinor = e.totalMinor;
            return;
        }
        if (e.fxRate != null) {
            Long converted = Money.convertToBaseMinor(e.totalMinor, e.currency, baseCurrency, e.fxRate);
            if (converted == null) {
                throw new IllegalArgumentException("Could not convert the amount with the given exchange rate.");
            }
            e.baseTotalMinor = converted;
        } else {
            e.baseTotalMinor = null;
        }
    }

    void insertExpense(Expense e) {
        String base = getBaseCurrency();
        applySnapshot(e, base);
        e.baseCurrency = base;
        String now = Dates.nowISO();
        if (e.createdAt == null) e.createdAt = now;
        e.updatedAt = now;
        if (e.source == null) e.source = "manual";

        ContentValues v = new ContentValues();
        v.put("id", e.id);
        v.put("merchant", e.merchant);
        v.put("purchase_date", e.purchaseDate);
        v.put("total_minor", e.totalMinor);
        if (e.taxMinor == null) v.putNull("tax_minor"); else v.put("tax_minor", e.taxMinor);
        v.put("tax_included", e.taxIncluded ? 1 : 0);
        v.put("currency", e.currency);
        v.put("base_currency", e.baseCurrency);
        if (e.fxRate == null) v.putNull("fx_rate"); else v.put("fx_rate", e.fxRate);
        if (e.baseTotalMinor == null) v.putNull("base_total_minor"); else v.put("base_total_minor", e.baseTotalMinor);
        if (e.categoryId == null) v.putNull("category_id"); else v.put("category_id", e.categoryId);
        if (e.paymentMethod == null) v.putNull("payment_method"); else v.put("payment_method", e.paymentMethod);
        if (e.notes == null) v.putNull("notes"); else v.put("notes", e.notes);
        v.put("source", e.source);
        if (e.receiptPath == null) v.putNull("receipt_path"); else v.put("receipt_path", e.receiptPath);
        v.put("created_at", e.createdAt);
        v.put("updated_at", e.updatedAt);
        getWritableDatabase().insertOrThrow("expenses", null, v);
        if (e.categoryId != null) teachRule(e.merchant, e.categoryId);
    }

    void updateExpense(Expense e) {
        String base = getBaseCurrency();
        applySnapshot(e, base);
        e.baseCurrency = base;
        e.updatedAt = Dates.nowISO();
        ContentValues v = new ContentValues();
        v.put("merchant", e.merchant);
        v.put("purchase_date", e.purchaseDate);
        v.put("total_minor", e.totalMinor);
        if (e.taxMinor == null) v.putNull("tax_minor"); else v.put("tax_minor", e.taxMinor);
        v.put("tax_included", e.taxIncluded ? 1 : 0);
        v.put("currency", e.currency);
        v.put("base_currency", e.baseCurrency);
        if (e.fxRate == null) v.putNull("fx_rate"); else v.put("fx_rate", e.fxRate);
        if (e.baseTotalMinor == null) v.putNull("base_total_minor"); else v.put("base_total_minor", e.baseTotalMinor);
        if (e.categoryId == null) v.putNull("category_id"); else v.put("category_id", e.categoryId);
        if (e.paymentMethod == null) v.putNull("payment_method"); else v.put("payment_method", e.paymentMethod);
        if (e.notes == null) v.putNull("notes"); else v.put("notes", e.notes);
        if (e.receiptPath == null) v.putNull("receipt_path"); else v.put("receipt_path", e.receiptPath);
        v.put("updated_at", e.updatedAt);
        getWritableDatabase().update("expenses", v, "id = ?", new String[]{e.id});
        if (e.categoryId != null) teachRule(e.merchant, e.categoryId);
    }

    void deleteExpense(String id) {
        getWritableDatabase().delete("expenses", "id = ?", new String[]{id});
    }

    void deleteAllExpenses() {
        getWritableDatabase().delete("expenses", null, null);
    }

    void clearMerchantRules() {
        getWritableDatabase().delete("merchant_rules", null, null);
    }

    // ---------------------------------------------------- analytics / summary

    static class SummaryCategory {
        Long categoryId;
        String name;
        String icon;
        String color;
        long totalMinor;
        int count;
        double share;
    }

    static class MonthlySummary {
        String month;
        String baseCurrency;
        long totalMinor;
        long previousTotalMinor;
        int expenseCount;
        int unconvertedCount;
        List<SummaryCategory> categories = new ArrayList<>();
    }

    private static long[] monthTotals(SQLiteDatabase db, String month) {
        String[] range = Dates.monthRange(month);
        Cursor c = db.rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(COALESCE(base_total_minor, 0)), 0), "
                        + "COALESCE(SUM(CASE WHEN base_total_minor IS NULL THEN 1 ELSE 0 END), 0) "
                        + "FROM expenses WHERE deleted_at IS NULL AND purchase_date >= ? AND purchase_date < ?",
                new String[]{range[0], range[1]});
        try {
            if (c.moveToFirst()) return new long[]{c.getLong(1), c.getLong(0), c.getLong(2)};
        } finally {
            c.close();
        }
        return new long[]{0, 0, 0};
    }

    MonthlySummary monthlySummary(String month) {
        SQLiteDatabase db = getReadableDatabase();
        MonthlySummary s = new MonthlySummary();
        s.month = month;
        s.baseCurrency = getBaseCurrency();
        long[] current = monthTotals(db, month);
        long[] previous = monthTotals(db, Dates.addMonths(month, -1));
        s.totalMinor = current[0];
        s.expenseCount = (int) current[1];
        s.unconvertedCount = (int) current[2];
        s.previousTotalMinor = previous[0];

        String[] range = Dates.monthRange(month);
        Cursor c = db.rawQuery(
                "SELECT e.category_id, c.name, c.icon, c.color, COUNT(*), "
                        + "COALESCE(SUM(COALESCE(e.base_total_minor, 0)), 0) AS total "
                        + "FROM expenses e LEFT JOIN categories c ON c.id = e.category_id "
                        + "WHERE e.deleted_at IS NULL AND e.purchase_date >= ? AND e.purchase_date < ? "
                        + "GROUP BY e.category_id ORDER BY total DESC, c.name COLLATE NOCASE ASC",
                new String[]{range[0], range[1]});
        long absoluteSum = 0;
        try {
            while (c.moveToNext()) {
                SummaryCategory sc = new SummaryCategory();
                sc.categoryId = c.isNull(0) ? null : c.getLong(0);
                sc.name = c.isNull(1) ? "Uncategorized" : c.getString(1);
                sc.icon = c.isNull(2) ? "help" : c.getString(2);
                sc.color = c.isNull(3) ? "neutral" : c.getString(3);
                sc.count = c.getInt(4);
                sc.totalMinor = c.getLong(5);
                absoluteSum += Math.abs(sc.totalMinor);
                s.categories.add(sc);
            }
        } finally {
            c.close();
        }
        for (SummaryCategory sc : s.categories) {
            sc.share = absoluteSum > 0 ? Math.abs(sc.totalMinor) / (double) absoluteSum : 0;
        }
        return s;
    }

    // ----------------------------------------------------------- merchant rules

    private static String normalizeMerchant(String value) {
        if (value == null) return "";
        String n = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", " ").trim().replaceAll("\\s+", " ");
    }

    void teachRule(String merchant, Long categoryId) {
        if (categoryId == null) return;
        String normalized = normalizeMerchant(merchant);
        if (normalized.length() < 3) return;
        String pattern = normalized.substring(0, Math.min(40, normalized.length()));
        ContentValues v = new ContentValues();
        v.put("merchant_pattern", pattern);
        v.put("category_id", categoryId);
        v.put("source", "user");
        v.put("updated_at", Dates.nowISO());
        getWritableDatabase().insertWithOnConflict("merchant_rules", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Suggest a category: user-taught rules first, then seeded keywords (longest match wins). */
    Category suggestCategory(String rawMerchant) {
        String merchant = normalizeMerchant(rawMerchant);
        if (merchant.isEmpty()) return null;
        String padded = " " + merchant + " ";

        Cursor rules = getReadableDatabase().rawQuery(
                "SELECT merchant_pattern, category_id FROM merchant_rules ORDER BY length(merchant_pattern) DESC", null);
        try {
            while (rules.moveToNext()) {
                String pattern = normalizeMerchant(rules.getString(0));
                if (pattern.length() >= 2 && padded.contains(" " + pattern)) {
                    Category category = categoryById(rules.getLong(1));
                    if (category != null) return category;
                }
            }
        } finally {
            rules.close();
        }

        Category best = null;
        int bestLength = 0;
        for (Category category : categories()) {
            if ("Uncategorized".equals(category.name)) continue;
            for (String keyword : category.keywords) {
                String normalized = normalizeMerchant(keyword);
                if (normalized.isEmpty()) continue;
                boolean hit = padded.contains(" " + normalized + " ")
                        || (normalized.length() >= 5 && padded.contains(" " + normalized));
                if (hit && normalized.length() > bestLength) {
                    best = category;
                    bestLength = normalized.length();
                }
            }
        }
        return best;
    }

    // -------------------------------------------------------------- demo data

    private static class DemoEntry {
        final int day;
        final String merchant;
        final String amount;
        final String tax;
        final String categoryName;
        final String paymentMethod;
        final String notes;
        final boolean taxIncluded;
        final String currency;
        final Double fxRate;

        DemoEntry(int day, String merchant, String amount, String tax, String categoryName,
                  String paymentMethod, String notes) {
            this(day, merchant, amount, tax, categoryName, paymentMethod, notes, false, null, null);
        }

        DemoEntry(int day, String merchant, String amount, String tax, String categoryName,
                  String paymentMethod, String notes, boolean taxIncluded, String currency, Double fxRate) {
            this.day = day;
            this.merchant = merchant;
            this.amount = amount;
            this.tax = tax;
            this.categoryName = categoryName;
            this.paymentMethod = paymentMethod;
            this.notes = notes;
            this.taxIncluded = taxIncluded;
            this.currency = currency;
            this.fxRate = fxRate;
        }
    }

    private static final DemoEntry[] DEMO_CURRENT = {
            new DemoEntry(1, "Trader Joe's", "84.37", "6.12", "Groceries", "card", "Weekly groceries"),
            new DemoEntry(2, "Blue Bottle Coffee", "6.75", "0.52", "Dining", "card", null),
            new DemoEntry(3, "Uber", "18.40", "1.10", "Transport", "card", "Airport ride"),
            new DemoEntry(4, "Amazon", "39.99", "3.30", "Shopping", "card", "USB-C cables and a hub"),
            new DemoEntry(5, "Shell", "46.20", "3.85", "Fuel", "card", null),
            new DemoEntry(6, "Netflix", "15.49", "0.00", "Subscriptions", "card", "Monthly plan"),
            new DemoEntry(7, "CVS Pharmacy", "22.15", "1.80", "Health", "card", null),
            new DemoEntry(8, "Chipotle", "14.25", "0.90", "Dining", "card", null),
            new DemoEntry(9, "City Metro", "2.75", "0.00", "Transport", "mobile_wallet", "Top-up"),
            new DemoEntry(10, "IKEA", "129.00", "10.50", "Shopping", "card", "Desk lamp and shelves"),
            new DemoEntry(11, "Cinema City", "24.00", "1.80", "Entertainment", "card", "Two tickets"),
            new DemoEntry(12, "Caf\u00e9 de Flore", "18.50", "1.85", "Dining", "card", "Paris trip \u2014 entered in EUR", true, "EUR", 1.08),
            new DemoEntry(13, "Whole Foods Market", "52.80", "3.95", "Groceries", "card", null),
            new DemoEntry(14, "Delta Air Lines", "312.40", "24.10", "Travel", "card", "Flight booking"),
            new DemoEntry(15, "The Barber Shop", "32.00", "2.40", "Personal Care", "cash", null),
            new DemoEntry(16, "Amazon", "-12.99", "-1.07", "Shopping", "card", "Refund: returned USB hub"),
            new DemoEntry(17, "Local Bookstore", "27.50", "2.00", "Education", "card", null),
            new DemoEntry(18, "Spotify", "11.99", "0.00", "Subscriptions", "card", null),
            new DemoEntry(19, "Thai Basil", "38.60", "2.75", "Dining", "card", null),
            new DemoEntry(20, "Rent Payment", "1450.00", null, "Home & Utilities", "bank_transfer", "Monthly rent"),
            new DemoEntry(21, "Red Cross Donation", "25.00", "0.00", "Gifts & Donations", "card", "Annual giving"),
            new DemoEntry(22, "Starbucks", "5.85", "0.45", "Dining", "card", null),
            new DemoEntry(23, "Lyft", "12.30", "0.80", "Transport", "card", null),
            new DemoEntry(24, "Target", "41.25", "3.20", "Shopping", "card", "Household supplies"),
    };

    private static final DemoEntry[] DEMO_PREVIOUS = {
            new DemoEntry(2, "Safeway", "63.20", "4.85", "Groceries", "card", null),
            new DemoEntry(4, "McDonald's", "9.85", "0.60", "Dining", "card", null),
            new DemoEntry(6, "Chevron", "41.10", "3.30", "Fuel", "card", null),
            new DemoEntry(8, "Target", "54.30", "4.20", "Shopping", "card", "Home essentials"),
            new DemoEntry(10, "Electric Utility Co", "96.40", null, "Home & Utilities", "bank_transfer", "Electricity bill"),
            new DemoEntry(12, "AMC Theatres", "17.50", "1.30", "Entertainment", "card", null),
            new DemoEntry(14, "Marriott Hotel", "189.00", "15.60", "Travel", "card", "Weekend stay"),
            new DemoEntry(16, "Udemy", "19.99", "0.00", "Education", "card", "TypeScript course"),
            new DemoEntry(18, "Sephora", "43.75", "3.35", "Personal Care", "card", null),
            new DemoEntry(20, "Bank Monthly Fee", "4.95", "0.00", "Fees & Charges", "bank_transfer", "Account maintenance"),
            new DemoEntry(22, "Trader Joe's", "76.10", "5.45", "Groceries", "card", null),
            new DemoEntry(26, "Blue Bottle Coffee", "6.25", "0.48", "Dining", "card", null),
            new DemoEntry(28, "Avis Rent a Car", "88.00", "7.20", "Travel", "card", "Weekend rental"),
    };

    /** Replace all expenses with the built-in sample data (24 this month, 13 last month). */
    void loadDemoData() {
        SQLiteDatabase db = getWritableDatabase();
        Calendar today = Dates.now();
        db.beginTransaction();
        try {
            db.delete("expenses", null, null);
            for (DemoEntry entry : DEMO_PREVIOUS) insertDemo(db, today, -1, entry);
            for (DemoEntry entry : DEMO_CURRENT) insertDemo(db, today, 0, entry);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void insertDemo(SQLiteDatabase db, Calendar today, int monthDelta, DemoEntry entry) {
        String currency = entry.currency == null ? "USD" : entry.currency;
        try {
            Expense e = new Expense();
            e.id = Ids.ulid();
            e.merchant = entry.merchant;
            e.purchaseDate = Dates.dateForDay(today, monthDelta, entry.day);
            e.totalMinor = Money.parse(entry.amount, currency);
            e.taxMinor = entry.tax == null ? null : Money.parse(entry.tax, currency);
            e.taxIncluded = entry.taxIncluded;
            e.currency = currency;
            e.fxRate = entry.fxRate;
            e.paymentMethod = entry.paymentMethod;
            e.notes = entry.notes;
            e.source = "manual";
            Category category = categoryByName(entry.categoryName);
            e.categoryId = category == null ? null : category.id;
            String base = getBaseCurrency();
            applySnapshot(e, base);
            e.baseCurrency = base;
            String now = Dates.nowISO();
            e.createdAt = now;
            e.updatedAt = now;
            ContentValues v = new ContentValues();
            v.put("id", e.id);
            v.put("merchant", e.merchant);
            v.put("purchase_date", e.purchaseDate);
            v.put("total_minor", e.totalMinor);
            if (e.taxMinor == null) v.putNull("tax_minor"); else v.put("tax_minor", e.taxMinor);
            v.put("tax_included", e.taxIncluded ? 1 : 0);
            v.put("currency", e.currency);
            v.put("base_currency", e.baseCurrency);
            if (e.fxRate == null) v.putNull("fx_rate"); else v.put("fx_rate", e.fxRate);
            if (e.baseTotalMinor == null) v.putNull("base_total_minor"); else v.put("base_total_minor", e.baseTotalMinor);
            if (e.categoryId == null) v.putNull("category_id"); else v.put("category_id", e.categoryId);
            if (e.paymentMethod == null) v.putNull("payment_method"); else v.put("payment_method", e.paymentMethod);
            if (e.notes == null) v.putNull("notes"); else v.put("notes", e.notes);
            v.put("source", e.source);
            v.put("created_at", e.createdAt);
            v.put("updated_at", e.updatedAt);
            db.insertOrThrow("expenses", null, v);
        } catch (Money.ParseException ex) {
            throw new IllegalStateException("Invalid demo amount: " + entry.amount, ex);
        }
    }

    static String sqlEscape(Pattern unused) {
        return "";
    }
}
