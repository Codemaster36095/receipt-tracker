package com.buddyapps.receipttracker;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Calendar-date helpers. Dates are plain YYYY-MM-DD strings; months are YYYY-MM. */
class Dates {
    static String pad2(int value) {
        return value < 10 ? "0" + value : String.valueOf(value);
    }

    static Calendar now() {
        return Calendar.getInstance();
    }

    static String toISO(Calendar c) {
        return c.get(Calendar.YEAR) + "-" + pad2(c.get(Calendar.MONTH) + 1) + "-" + pad2(c.get(Calendar.DAY_OF_MONTH));
    }

    static String todayISO() {
        return toISO(now());
    }

    static Calendar parseISO(String iso) {
        if (iso == null || !iso.matches("^\\d{4}-\\d{2}-\\d{2}$")) return null;
        int year = Integer.parseInt(iso.substring(0, 4));
        int month = Integer.parseInt(iso.substring(5, 7));
        int day = Integer.parseInt(iso.substring(8, 10));
        return makeDate(year, month, day);
    }

    static Calendar makeDate(int year, int month, int day) {
        if (year < 1900 || year > 2200 || month < 1 || month > 12 || day < 1 || day > 31) return null;
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day);
        if (c.get(Calendar.YEAR) != year || c.get(Calendar.MONTH) != month - 1 || c.get(Calendar.DAY_OF_MONTH) != day) {
            return null;
        }
        return c;
    }

    static boolean isValidISODate(String iso) {
        return parseISO(iso) != null;
    }

    static boolean isValidMonthKey(String key) {
        return key != null && key.matches("^\\d{4}-(0[1-9]|1[0-2])$");
    }

    static String monthKeyOf(String iso) {
        if (iso == null || iso.length() < 7) return currentMonthKey();
        return iso.substring(0, 7);
    }

    static String currentMonthKey() {
        Calendar c = now();
        return c.get(Calendar.YEAR) + "-" + pad2(c.get(Calendar.MONTH) + 1);
    }

    static String addMonths(String monthKey, int delta) {
        int year = Integer.parseInt(monthKey.substring(0, 4));
        int month = Integer.parseInt(monthKey.substring(5, 7));
        int total = year * 12 + (month - 1) + delta;
        int newYear = Math.floorDiv(total, 12);
        int newMonth = Math.floorMod(total, 12) + 1;
        return newYear + "-" + pad2(newMonth);
    }

    /** [startISO, endExclusiveISO) */
    static String[] monthRange(String monthKey) {
        String next = addMonths(monthKey, 1);
        return new String[]{monthKey + "-01", next + "-01"};
    }

    static String formatMonthLabel(String monthKey) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(Integer.parseInt(monthKey.substring(0, 4)), Integer.parseInt(monthKey.substring(5, 7)) - 1, 1);
        return new SimpleDateFormat("MMMM yyyy", Locale.US).format(c.getTime());
    }

    static String formatShortDate(String iso, String todayIso) {
        if (iso == null || iso.length() < 10) return iso == null ? "" : iso;
        Calendar d = parseISO(iso);
        if (d == null) return iso;
        Calendar today = parseISO(todayIso);
        if (today != null) {
            if (iso.equals(todayIso)) return "Today";
            Calendar yesterday = (Calendar) today.clone();
            yesterday.add(Calendar.DAY_OF_MONTH, -1);
            if (iso.equals(toISO(yesterday))) return "Yesterday";
        }
        String pattern = today != null && d.get(Calendar.YEAR) == today.get(Calendar.YEAR)
                ? "MMM d" : "MMM d, yyyy";
        return new SimpleDateFormat(pattern, Locale.US).format(d.getTime());
    }

    static String formatShortDate(String iso) {
        return formatShortDate(iso, todayISO());
    }

    static int daysInMonth(int year, int month) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, 1);
        return c.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    /** Date for a demo entry: clamps to today for the current month and to the month length. */
    static String dateForDay(Calendar today, int monthDelta, int day) {
        Calendar first = Calendar.getInstance();
        first.clear();
        first.set(today.get(Calendar.YEAR), today.get(Calendar.MONTH) + monthDelta, 1);
        int lastDay = first.getActualMaximum(Calendar.DAY_OF_MONTH);
        int maxDay = monthDelta == 0 ? Math.min(today.get(Calendar.DAY_OF_MONTH), lastDay) : lastDay;
        int actual = Math.max(1, Math.min(day, maxDay));
        first.set(Calendar.DAY_OF_MONTH, actual);
        return toISO(first);
    }

    static String nowISO() {
        return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
                .format(new java.util.Date());
    }
}
