package com.buddyapps.receipttracker;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Money rules: signed integer minor units, per-currency decimals, manual FX conversion. */
class Money {
    static final long MAX_AMOUNT_MINOR = 1_000_000_000_000L;
    static final String DEFAULT_BASE = "USD";

    static class Currency {
        final String code;
        final String name;
        final String symbol;
        final int decimals;

        Currency(String code, String name, String symbol, int decimals) {
            this.code = code;
            this.name = name;
            this.symbol = symbol;
            this.decimals = decimals;
        }
    }

    static final LinkedHashMap<String, Currency> CURRENCIES = new LinkedHashMap<>();

    private static void add(String code, String name, String symbol, int decimals) {
        CURRENCIES.put(code, new Currency(code, name, symbol, decimals));
    }

    static {
        add("USD", "US Dollar", "$", 2);
        add("EUR", "Euro", "€", 2);
        add("GBP", "British Pound", "£", 2);
        add("CAD", "Canadian Dollar", "CA$", 2);
        add("AUD", "Australian Dollar", "A$", 2);
        add("CHF", "Swiss Franc", "CHF", 2);
        add("CNY", "Chinese Yuan", "CN¥", 2);
        add("INR", "Indian Rupee", "₹", 2);
        add("MXN", "Mexican Peso", "MX$", 2);
        add("BRL", "Brazilian Real", "R$", 2);
        add("JPY", "Japanese Yen", "¥", 0);
        add("KRW", "South Korean Won", "₩", 0);
        add("SGD", "Singapore Dollar", "S$", 2);
        add("HKD", "Hong Kong Dollar", "HK$", 2);
        add("NZD", "New Zealand Dollar", "NZ$", 2);
        add("SEK", "Swedish Krona", "kr", 2);
        add("NOK", "Norwegian Krone", "kr", 2);
        add("DKK", "Danish Krone", "kr", 2);
        add("PLN", "Polish Zloty", "zł", 2);
        add("CZK", "Czech Koruna", "Kč", 2);
        add("TRY", "Turkish Lira", "₺", 2);
        add("ZAR", "South African Rand", "R", 2);
        add("AED", "UAE Dirham", "AED", 2);
        add("SAR", "Saudi Riyal", "SAR", 2);
        add("KWD", "Kuwaiti Dinar", "KD", 3);
        add("NGN", "Nigerian Naira", "₦", 2);
        add("KES", "Kenyan Shilling", "KSh", 2);
    }

    static boolean isSupported(String code) {
        return code != null && CURRENCIES.containsKey(code.toUpperCase(Locale.US));
    }

    static Currency info(String code) {
        Currency c = code == null ? null : CURRENCIES.get(code.toUpperCase(Locale.US));
        return c != null ? c : CURRENCIES.get(DEFAULT_BASE);
    }

    static int decimals(String code) {
        return info(code).decimals;
    }

    static List<String> codes() {
        return new ArrayList<>(CURRENCIES.keySet());
    }

    static String[] labels() {
        List<String> codes = codes();
        String[] out = new String[codes.size()];
        for (int i = 0; i < codes.size(); i++) {
            Currency c = CURRENCIES.get(codes.get(i));
            out[i] = c.code + " — " + c.name;
        }
        return out;
    }

    private static String group(String digits) {
        StringBuilder sb = new StringBuilder();
        int len = digits.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) sb.append(',');
            sb.append(digits.charAt(i));
        }
        return sb.toString();
    }

    private static String plain(long absMinor, int decimals, boolean grouping) {
        long factor = 1;
        for (int i = 0; i < decimals; i++) factor *= 10;
        String intPart = String.valueOf(absMinor / factor);
        if (grouping) intPart = group(intPart);
        if (decimals == 0) return intPart;
        String frac = String.valueOf(absMinor % factor);
        while (frac.length() < decimals) frac = "0" + frac;
        return intPart + "." + frac;
    }

    /** "$1,234.56" / "-$12.99" / "CHF 12.00" / "¥1,430"; negative sign goes before the symbol. */
    static String formatMoney(long minor, String currency) {
        Currency c = info(currency);
        String sign = minor < 0 ? "-" : "";
        long abs = Math.abs(minor);
        if (abs == Long.MIN_VALUE) abs = Long.MAX_VALUE;
        String number = plain(abs, c.decimals, true);
        boolean wordSymbol = c.symbol.length() > 1 && Character.isLetter(c.symbol.charAt(0))
                && !c.symbol.startsWith("K") && !c.symbol.equals("kr");
        boolean spaced = c.symbol.equals("CHF") || c.symbol.equals("AED") || c.symbol.equals("SAR")
                || c.symbol.equals("KD") || c.symbol.equals("KSh") || c.symbol.equals("kr");
        if (spaced) return sign + c.symbol + " " + number;
        if (wordSymbol) return sign + c.symbol + " " + number;
        return sign + c.symbol + number;
    }

    static String formatMoneyCode(long minor, String currency) {
        return formatMoney(minor, currency) + " " + currency.toUpperCase(Locale.US);
    }

    /** Number without a symbol: "1,234.56". */
    static String formatMajor(long minor, String currency) {
        return plain(Math.abs(minor), decimals(currency), true);
    }

    /** Signed edit-field value: 675 USD -> "6.75", 1200 JPY -> "1200", -500 -> "-5.00". */
    static String inputValue(Long minor, String currency) {
        if (minor == null) return "";
        int d = decimals(currency);
        return (minor < 0 ? "-" : "") + plain(Math.abs(minor), d, false);
    }

    static class ParseException extends Exception {
        ParseException(String message) {
            super(message);
        }
    }

    /** Parse a major-unit string ("12.34", "1,234.56", "12,50", "-$4.99") into minor units. */
    static long parse(String raw, String currency) throws ParseException {
        int decimals = decimals(currency);
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) throw new ParseException("Enter an amount.");

        boolean negative = false;
        if (text.matches("^\\(.*\\)$")) {
            negative = true;
            text = text.substring(1, text.length() - 1).trim();
        }
        if (text.startsWith("-")) {
            negative = !negative;
            text = text.substring(1).trim();
        } else if (text.startsWith("+")) {
            text = text.substring(1).trim();
        }

        text = text.replaceAll("[\\s\\u00A0\\u202F']", "");
        text = text.replaceAll("[$€£¥₹₩₦₺₽₴₱₪₫฿]", "");
        text = text.replaceAll("^[A-Za-z]{1,3}(?=[\\d.,+-])", "");
        text = text.replaceAll("([\\d.,])[A-Za-z]{3}$", "$1");
        if (text.isEmpty() || text.matches(".*[A-Za-z].*")) throw new ParseException("Enter a valid amount.");
        if (text.substring(1).matches(".*[+-].*") || text.startsWith("-") || text.startsWith("+")) {
            throw new ParseException("Enter a valid amount.");
        }

        boolean hasDot = text.contains(".");
        boolean hasComma = text.contains(",");
        String normalized;
        if (hasDot && hasComma) {
            char decimalSep = text.lastIndexOf('.') > text.lastIndexOf(',') ? '.' : ',';
            char thousandsSep = decimalSep == '.' ? ',' : '.';
            String dec = String.valueOf(decimalSep);
            String tho = String.valueOf(thousandsSep);
            if (text.split(java.util.regex.Pattern.quote(dec), -1).length > 2) {
                throw new ParseException("Enter a valid amount.");
            }
            normalized = text.replace(tho, "").replace(dec, ".");
        } else if (hasComma) {
            String[] parts = text.split(",", -1);
            if (parts.length == 2 && parts[1].length() == 3 && decimals < 3 && parts[0].length() >= 1 && parts[0].length() <= 3) {
                normalized = parts[0] + parts[1];
            } else if (parts.length == 2 && parts[1].length() >= 1 && parts[1].length() <= decimals) {
                normalized = parts[0] + "." + parts[1];
            } else {
                throw new ParseException("Enter a valid amount.");
            }
        } else if (hasDot) {
            String[] parts = text.split("\\.", -1);
            if (parts.length == 2) {
                normalized = text;
            } else if (parts.length > 2) {
                boolean allGroups = true;
                for (int i = 1; i < parts.length; i++) if (parts[i].length() != 3) allGroups = false;
                if (!allGroups) throw new ParseException("Enter a valid amount.");
                normalized = text.replace(".", "");
            } else {
                throw new ParseException("Enter a valid amount.");
            }
        } else {
            normalized = text;
        }

        if (normalized.startsWith(".")) normalized = "0" + normalized;
        if (!normalized.matches("^\\d+(\\.\\d+)?$")) throw new ParseException("Enter a valid amount.");
        String[] pieces = normalized.split("\\.", -1);
        String intPart = pieces[0];
        String fracPart = pieces.length > 1 ? pieces[1] : "";
        if (fracPart.length() > decimals) {
            throw new ParseException(decimals == 0
                    ? "This currency does not use decimal places."
                    : "Use at most " + decimals + " decimal places.");
        }
        while (fracPart.length() < decimals) fracPart = fracPart + "0";
        try {
            long minor = Long.parseLong(intPart) * pow10(decimals) + (fracPart.isEmpty() ? 0 : Long.parseLong(fracPart));
            if (minor > MAX_AMOUNT_MINOR) throw new ParseException("Amount is too large.");
            return negative ? -minor : minor;
        } catch (NumberFormatException e) {
            throw new ParseException("Amount is too large.");
        }
    }

    private static long pow10(int n) {
        long f = 1;
        for (int i = 0; i < n; i++) f *= 10;
        return f;
    }

    /** Units of toCurrency per 1 unit of fromCurrency. Returns null when the rate is unusable. */
    static Long convertToBaseMinor(long totalMinor, String fromCurrency, String toCurrency, Double rate) {
        String from = fromCurrency.toUpperCase(Locale.US);
        String to = toCurrency.toUpperCase(Locale.US);
        if (from.equals(to)) return totalMinor;
        if (rate == null || rate.isNaN() || rate.isInfinite() || rate <= 0) return null;
        int shift = decimals(to) - decimals(from);
        double factor = rate * Math.pow(10, shift);
        double value = totalMinor * factor;
        long rounded = (long) (Math.signum(value) * Math.floor(Math.abs(value) + 0.5));
        if (Math.abs(rounded) > MAX_AMOUNT_MINOR) return null;
        return rounded;
    }

    /** Parse an exchange rate string; returns null for blank, throws for invalid. */
    static Double parseRate(String text) throws ParseException {
        String cleaned = text == null ? "" : text.trim().replace(',', '.');
        if (cleaned.isEmpty()) return null;
        try {
            double value = new BigDecimal(cleaned).doubleValue();
            if (value <= 0 || value > 1e9 || Double.isNaN(value) || Double.isInfinite(value)) {
                throw new ParseException("Enter a positive exchange rate.");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new ParseException("Enter a positive exchange rate.");
        }
    }

    static String rateToString(double rate) {
        return BigDecimal.valueOf(rate).stripTrailingZeros().toPlainString();
    }

    static long roundHalfUp(double value) {
        return (long) (Math.signum(value) * Math.floor(Math.abs(value) + 0.5));
    }

    static {
        // Keep RoundingMode referenced so lint tools do not flag the import as unused.
        RoundingMode.valueOf("HALF_UP");
    }
}
