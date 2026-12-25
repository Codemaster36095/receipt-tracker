package com.buddyapps.receipttracker;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Heuristic extraction of merchant, date, total, tax and currency from raw OCR text. */
class OcrParser {
    static class OcrFields {
        String merchant;
        String purchaseDate; // YYYY-MM-DD
        String total;        // major-unit text ready for the amount field
        String tax;
        String currency;
        boolean taxIncluded;
    }

    private static final int CI = Pattern.CASE_INSENSITIVE;
    private static final int CIU = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    private static final String CURRENCY_CODES;

    static {
        StringBuilder sb = new StringBuilder();
        for (String code : Money.codes()) {
            if (sb.length() > 0) sb.append('|');
            sb.append(code);
        }
        CURRENCY_CODES = sb.toString();
    }

    private static final Pattern CODE_AFTER_DIGITS =
            Pattern.compile("(?<=[\\d)])\\s*(" + CURRENCY_CODES + ")\\b", CI);
    private static final Pattern CODE_BEFORE_DIGITS =
            Pattern.compile("\\b(" + CURRENCY_CODES + ")\\s*[-+(]?\\d", CI);

    private static final Map<String, Integer> MONTH_NAMES = new HashMap<>();

    static {
        String[] names = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
        for (int i = 0; i < names.length; i++) MONTH_NAMES.put(names[i], i + 1);
    }

    private static final List<String> DOLLAR_CURRENCIES =
            Arrays.asList("USD", "CAD", "AUD", "MXN", "SGD", "HKD", "NZD");

    /** Guess the receipt currency from symbols/codes; falls back to the base currency. */
    static String detectCurrency(String text, String baseCurrency) {
        String base = baseCurrency.toUpperCase(Locale.US);
        if (text.matches("(?si).*HK\\$.*")) return "HKD";
        if (text.matches("(?si).*NZ\\$.*")) return "NZD";
        if (text.matches("(?si).*C\\$.*")) return "CAD";
        if (text.matches("(?si).*A\\$.*")) return "AUD";
        if (text.matches("(?si).*R\\$.*")) return "BRL";
        if (text.matches("(?si).*S\\$.*")) return "SGD";
        if (text.contains("€")) return "EUR";
        if (text.contains("£")) return "GBP";
        if (text.contains("₹")) return "INR";
        if (text.contains("₩")) return "KRW";
        if (text.contains("₺")) return "TRY";
        if (text.contains("₦")) return "NGN";
        if (text.contains("¥")) {
            return Pattern.compile("(?i)\\b(RMB|CNY|元)\\b").matcher(text).find() ? "CNY" : "JPY";
        }
        Matcher code = CODE_AFTER_DIGITS.matcher(text);
        if (!code.find()) {
            code = CODE_BEFORE_DIGITS.matcher(text);
            if (!code.find()) code = null;
        }
        if (code != null) return code.group(1).toUpperCase(Locale.US);
        if (text.contains("$")) return DOLLAR_CURRENCIES.contains(base) ? base : "USD";
        return base;
    }

    private static String makeISODate(int year, int month, int day) {
        if (year < 100) year += year >= 70 ? 1900 : 2000;
        if (month < 1 || month > 12 || day < 1 || day > 31) return null;
        String iso = String.format(Locale.US, "%04d-%02d-%02d", year, month, day);
        return Dates.isValidISODate(iso) ? iso : null;
    }

    private static boolean plausiblePurchaseDate(String iso, Calendar today) {
        Calendar tomorrow = (Calendar) today.clone();
        tomorrow.add(Calendar.DAY_OF_MONTH, 1);
        if (iso.compareTo(Dates.toISO(tomorrow)) > 0) return false;
        String oldest = (today.get(Calendar.YEAR) - 15) + "-01-01";
        return iso.compareTo(oldest) >= 0;
    }

    private static class DateCandidate {
        final int index;
        final String iso;

        DateCandidate(int index, String iso) {
            this.index = index;
            this.iso = iso;
        }
    }

    private static List<DateCandidate> collectDateCandidates(String text) {
        List<DateCandidate> candidates = new ArrayList<>();

        Pattern numeric = Pattern.compile("(?:^|[^\\d])(\\d{1,4})\\s*([/.-])\\s*(\\d{1,2})\\s*\\2\\s*(\\d{1,4})(?!\\d)");
        Matcher m = numeric.matcher(text);
        while (m.find()) {
            String first = m.group(1);
            int second = Integer.parseInt(m.group(3));
            String third = m.group(4);
            String iso = null;
            if (first.length() == 4) {
                iso = makeISODate(Integer.parseInt(first), second, Integer.parseInt(third));
            } else if (third.length() == 2 || third.length() == 4) {
                int a = Integer.parseInt(first);
                int b = second;
                int year = Integer.parseInt(third);
                int month;
                int day;
                if (a > 12 && b <= 12) {
                    day = a;
                    month = b;
                } else if (b > 12 && a <= 12) {
                    month = a;
                    day = b;
                } else {
                    // Ambiguous (e.g. 04/05/2026): prefer US month-first for receipts.
                    month = a;
                    day = b;
                }
                iso = makeISODate(year, month, day);
            }
            if (iso != null) candidates.add(new DateCandidate(m.end(), iso));
        }

        Pattern monthFirst = Pattern.compile(
                "\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(\\d{4})\\b", CI);
        m = monthFirst.matcher(text);
        while (m.find()) {
            Integer month = MONTH_NAMES.get(m.group(1).toLowerCase(Locale.US).substring(0, 3));
            if (month != null) {
                String iso = makeISODate(Integer.parseInt(m.group(3)), month, Integer.parseInt(m.group(2)));
                if (iso != null) candidates.add(new DateCandidate(m.start(), iso));
            }
        }
        Pattern dayFirst = Pattern.compile(
                "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?,?\\s+(\\d{4})\\b", CI);
        m = dayFirst.matcher(text);
        while (m.find()) {
            Integer month = MONTH_NAMES.get(m.group(2).toLowerCase(Locale.US).substring(0, 3));
            if (month != null) {
                String iso = makeISODate(Integer.parseInt(m.group(3)), month, Integer.parseInt(m.group(1)));
                if (iso != null) candidates.add(new DateCandidate(m.start(), iso));
            }
        }

        java.util.Collections.sort(candidates, (a, b) -> Integer.compare(a.index, b.index));
        return candidates;
    }

    /** Find the most plausible purchase date in the OCR text, as YYYY-MM-DD. */
    static String extractPurchaseDate(String text, Calendar today) {
        for (DateCandidate candidate : collectDateCandidates(text)) {
            if (plausiblePurchaseDate(candidate.iso, today)) return candidate.iso;
        }
        return null;
    }

    private static final Pattern MERCHANT_SKIP = Pattern.compile(
            "\\b(receipt|invoice|tax\\s+invoice|thank\\s+you|welcome|tel|phone|telephone|fax|www\\.|https?:|@|"
                    + "order\\s*(no|#|number)|cashier|server|table|store\\s*#|abn|vat\\s*(no|reg)|gst\\s*(no|reg)|"
                    + "date|time|terminal|register|auth|ref\\s*(no|#)|card\\s*#|account|member)\\b", CI);

    private static String cleanMerchantLine(String line) {
        return line.replaceAll("^[^\\p{L}\\p{N}]+", "")
                .replaceAll("[^\\p{L}\\p{N}.)'&!-]+$", "").trim();
    }

    private static boolean looksLikeMerchantLine(String line) {
        if (line.length() < 2 || line.length() > 60) return false;
        if (MERCHANT_SKIP.matcher(line).find()) return false;
        if (line.matches("^\\d.*")) return false;
        if (Pattern.compile("(?:[$€£¥₹]|\\d[.,]\\d{2})\\s*$").matcher(line).find() && line.matches(".*\\d.*")) {
            return false; // ends in an amount
        }
        if (Pattern.compile("\\b\\d{1,4}[/.-]\\d{1,2}[/.-]\\d{1,4}\\b").matcher(line).find()) return false;
        int letters = 0;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (Character.isLetter(ch)) letters++;
        }
        if (letters < 2) return false;
        int visible = line.replaceAll("\\s", "").length();
        return visible > 0 && letters / (double) visible >= 0.5;
    }

    private static final Set<String> MINOR_WORDS = new HashSet<>(
            Arrays.asList("of", "and", "the", "at", "in", "on", "for", "&", "de", "la", "le"));

    private static String smartTitleCase(String line) {
        if (!line.equals(line.toUpperCase(Locale.US))) return line;
        String[] words = line.toLowerCase(Locale.US).split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            if (i > 0 && MINOR_WORDS.contains(word)) {
                // keep lower-case minor word
            } else if (word.contains("'")) {
                StringBuilder w = new StringBuilder();
                boolean cap = true;
                for (int k = 0; k < word.length(); k++) {
                    char ch = word.charAt(k);
                    if (Character.isLetter(ch)) {
                        w.append(cap ? Character.toUpperCase(ch) : ch);
                        cap = false;
                    } else {
                        w.append(ch);
                        cap = (ch == '\'' || ch == '-');
                    }
                }
                word = w.toString();
            } else {
                for (int k = 0; k < word.length(); k++) {
                    char ch = word.charAt(k);
                    if (Character.isLetter(ch)) {
                        word = word.substring(0, k) + Character.toUpperCase(ch) + word.substring(k + 1);
                        break;
                    }
                }
            }
            if (i > 0) sb.append(' ');
            sb.append(word);
        }
        return sb.toString();
    }

    /** Heuristically pick the merchant / store name (usually the first clean line). */
    static String extractMerchant(String text) {
        String[] raw = text.split("\\r?\\n", -1);
        List<String> lines = new ArrayList<>();
        for (String line : raw) {
            String trimmed = line.replaceAll("\\s+", " ").trim();
            if (trimmed.isEmpty()) continue;
            String cleaned = cleanMerchantLine(trimmed);
            if (!cleaned.isEmpty()) lines.add(cleaned);
            if (lines.size() >= 8) break;
        }
        for (String line : lines) {
            if (!looksLikeMerchantLine(line)) continue;
            String title = smartTitleCase(line);
            return title.length() > 80 ? title.substring(0, 80) : title;
        }
        return null;
    }

    private static String fixOcrDigits(String line) {
        String out = line.replaceAll("(?<=\\d)[Oo](?=\\d|[.,])", "0")
                .replaceAll("(?<=\\d)[lI|](?=\\d|[.,])", "1")
                .replaceAll("(?<=[.,])[Oo](?=\\d|$)", "0")
                .replaceAll("(?<=[.,])[lI|](?=\\d|$)", "1");
        return out;
    }

    private static class AmountToken {
        final long minor;
        final String text;

        AmountToken(long minor, String text) {
            this.minor = minor;
            this.text = text;
        }
    }

    private static final Pattern AMOUNT_RE = Pattern.compile(
            "(-)?\\s*[($€£¥₹]?\\s*(?:(-)\\s*)?\\(?\\s*(\\d(?:[\\d.,]*\\d)?|\\.\\d{1,3})\\s*\\)?");

    /**
     * Normalise a raw amount token to a plain "1234.56" form: handles thousands separators and
     * the European style "1.234,56" / "24,90" (comma as the decimal mark).
     */
    private static String normalizeDecimal(String raw, String currency) {
        boolean hasComma = raw.indexOf(',') >= 0;
        boolean hasDot = raw.indexOf('.') >= 0;
        if (!hasComma) return raw;
        if (hasDot) {
            // Whichever separator comes last is the decimal mark.
            if (raw.lastIndexOf(',') > raw.lastIndexOf('.')) {
                return raw.replace(".", "").replace(',', '.');
            }
            return raw.replace(",", "");
        }
        int commas = 0;
        for (int i = 0; i < raw.length(); i++) if (raw.charAt(i) == ',') commas++;
        String afterLast = raw.substring(raw.lastIndexOf(',') + 1);
        boolean decimalComma;
        if (commas > 1 || afterLast.length() == 3) {
            // "1,234" (or "1,234,567") is a thousands separator, except for 3-decimal currencies.
            decimalComma = Money.decimals(currency) == 3 && commas == 1 && afterLast.length() == 3;
        } else {
            decimalComma = afterLast.length() == 1 || afterLast.length() == 2;
        }
        return decimalComma ? raw.replace(',', '.') : raw.replace(",", "");
    }

    /** Extract money-like amounts from a fragment, skipping percentages. */
    private static List<AmountToken> extractAmounts(String fragment, String currency) {
        String fixed = fixOcrDigits(fragment);
        List<AmountToken> results = new ArrayList<>();
        Matcher m = AMOUNT_RE.matcher(fixed);
        while (m.find()) {
            String token = m.group(0);
            if (!token.matches(".*\\d.*")) continue;
            String after = fixed.substring(m.end());
            if (after.matches("^\\s*%.*")) continue; // percentage, not an amount
            boolean negative = m.group(1) != null || m.group(2) != null
                    || token.matches(".*\\(\\s*[$€£¥₹]?\\s*\\d.*");
            String text = normalizeDecimal(m.group(3), currency);
            if (negative) text = "-" + text;
            if (text.indexOf('.') < 0 && text.length() > 8) continue;
            try {
                long minor = Money.parse(text, currency);
                if (Math.abs(minor) > Money.MAX_AMOUNT_MINOR) continue;
                results.add(new AmountToken(minor, text));
            } catch (Money.ParseException ignored) {
                // Ignore fragments that do not parse as an amount.
            }
        }
        return results;
    }

    /** Returns the only amount on a line when the line holds nothing but an amount (e.g. "$46.20"). */
    private static AmountToken pureAmountOnLine(String line, String currency) {
        if (line == null) return null;
        // Strip currency codes, symbols and punctuation; if letters remain it is not a bare amount.
        String stripped = line.replaceAll("(?i)\\b[A-Z]{3}\\b", " ").replace("$", "").replace("€", "")
                .replace("£", "").replace("₹", "").replace("¥", "").replace("₩", "").replace("₺", "")
                .replace("₦", "");
        if (Pattern.compile("[\\p{L}]").matcher(stripped).find()) return null;
        List<AmountToken> amounts = extractAmounts(line, currency);
        return amounts.size() == 1 ? amounts.get(0) : null;
    }

    private static final Pattern TOTAL_EXCLUDE = Pattern.compile(
            "\\b(sub\\s*-?\\s*total|subtl|total\\s*(items?|qty|quantity|savings?|discount|tax|vat|excl|ex\\.?|before)|"
                    + "items?\\s*total|no\\.?\\s*of\\s*items|total\\s*weight|total\\s*points?|points?)\\b", CI);
    private static final Pattern TOTAL_STRONG = Pattern.compile(
            "\\b(grand\\s*total|total\\s*due|amount\\s*due|balance\\s*due|total\\s*amount|amount\\s*payable|balance\\s*payable)\\b", CI);
    private static final Pattern TOTAL_WEAK = Pattern.compile("\\btotal\\b", CI);
    private static final Pattern TAX_LINE = Pattern.compile("\\b(sales\\s*tax|tax|vat|gst|hst|pst)\\b", CI);
    private static final Pattern TAX_IGNORE = Pattern.compile(
            "\\b(tax\\s*(id|no\\.?|number|invoice|reg|registration|exempt)|tax\\s*exempt|gst\\s*(no|reg|id)|"
                    + "vat\\s*(no|reg|id)|sub\\s*-?\\s*total|subtotal)\\b", CI);
    private static final Pattern SKIP_LINE = Pattern.compile(
            "\\b(phone|tel|zip|postal|receipt\\s*(no|#)|order\\s*(no|#)|card|acct|account|auth|ref\\s*(no|#)|"
                    + "invoice\\s*(no|#)|transaction|cashier|server|table|store\\s*#)\\b", CI);

    private static AmountToken findAmountOnLine(String line, Pattern keyword, String currency, boolean fromEnd) {
        Matcher m = keyword.matcher(line);
        if (!m.find()) return null;
        String rest = line.substring(m.end());
        List<AmountToken> amounts = extractAmounts(rest, currency);
        if (amounts.isEmpty()) return null;
        return fromEnd ? amounts.get(amounts.size() - 1) : amounts.get(0);
    }

    private static List<String> lines(String text) {
        List<String> out = new ArrayList<>();
        for (String line : text.split("\\r?\\n", -1)) {
            String t = line.replaceAll("\\s+", " ").trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    private static final Pattern ANY_DATE_IN_LINE = Pattern.compile(
            "\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}|"
                    + "\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?\\s+\\d{1,2}(st|nd|rd|th)?,?\\s+\\d{4}\\b|"
                    + "\\b\\d{1,2}(st|nd|rd|th)?\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?,?\\s+\\d{4}\\b",
            CI);

    /** True for a bare 4-digit year-like token such as "2026" (no decimals, 1900..2100). */
    private static boolean looksLikeYear(AmountToken amount, String currency) {
        if (amount.text.indexOf('.') >= 0) return false;
        int decimals = Money.decimals(currency);
        if (decimals != 0 && decimals != 2) return false;
        long major = decimals == 2 ? amount.minor / 100 : amount.minor;
        return amount.text.length() == 4 && major >= 1900 && major <= 2100;
    }

    /** Find the receipt total. Scans bottom-up for explicit "total" labels, then the largest amount. */
    static AmountToken extractTotal(String text, String currency) {
        List<String> ls = lines(text);
        for (int i = ls.size() - 1; i >= 0; i--) {
            String line = ls.get(i);
            if (TOTAL_EXCLUDE.matcher(line).find()) continue;
            if (!TOTAL_STRONG.matcher(line).find()) continue;
            AmountToken amount = findAmountOnLine(line, TOTAL_STRONG, currency, true);
            if (amount == null && i + 1 < ls.size()) amount = pureAmountOnLine(ls.get(i + 1), currency);
            if (amount != null) return amount;
        }
        for (int i = ls.size() - 1; i >= 0; i--) {
            String line = ls.get(i);
            if (TOTAL_EXCLUDE.matcher(line).find()) continue;
            if (!TOTAL_WEAK.matcher(line).find()) continue;
            AmountToken amount = findAmountOnLine(line, TOTAL_WEAK, currency, true);
            if (amount == null && i + 1 < ls.size()) amount = pureAmountOnLine(ls.get(i + 1), currency);
            if (amount != null && amount.minor != 0) return amount;
        }
        AmountToken max = null;
        AmountToken maxIncludingYears = null;
        for (String line : ls) {
            if (SKIP_LINE.matcher(line).find()) continue;
            if (ANY_DATE_IN_LINE.matcher(line).find()) continue;
            for (AmountToken amount : extractAmounts(line, currency)) {
                if (amount.minor <= 0) continue;
                if (maxIncludingYears == null || amount.minor > maxIncludingYears.minor) maxIncludingYears = amount;
                if (looksLikeYear(amount, currency)) continue;
                if (max == null || amount.minor > max.minor) max = amount;
            }
        }
        return max != null ? max : maxIncludingYears;
    }

    /** Find the tax amount. Returns null when no tax line is found or the amount is implausible. */
    static AmountToken extractTax(String text, String currency, Long totalMinor) {
        List<String> ls = lines(text);
        for (int i = ls.size() - 1; i >= 0; i--) {
            String line = ls.get(i);
            Matcher kw = TAX_LINE.matcher(line);
            if (!kw.find() || TAX_IGNORE.matcher(line).find()) continue;
            List<AmountToken> amounts = extractAmounts(line.substring(kw.start()), currency);
            if (amounts.isEmpty()) continue;
            AmountToken amount = amounts.get(amounts.size() - 1);
            if (amount.minor == 0) return amount;
            if (totalMinor != null && Math.abs(amount.minor) > Math.abs(totalMinor)) continue;
            if (totalMinor != null && totalMinor != 0 && amount.minor != 0
                    && Long.signum(amount.minor) != Long.signum(totalMinor)) {
                continue;
            }
            return amount;
        }
        return null;
    }

    private static boolean looksTaxIncluded(String text) {
        if (Pattern.compile("\\b(vat|tax|gst|hst)\\s*(incl\\.?|included|inclusive)\\b", CI).matcher(text).find()) return true;
        return Pattern.compile("\\b(incl\\.?|included|includes?)\\s*(vat|tax|gst|hst)\\b", CI).matcher(text).find();
    }

    /** Turn raw OCR text into editable form fields (fields stay null when not recognised). */
    static OcrFields parse(String rawText, String baseCurrency, Calendar today) {
        String normalized = rawText.replace("\r\n", "\n").replace("\r", "\n");
        String currency = detectCurrency(normalized, baseCurrency);
        AmountToken total = extractTotal(normalized, currency);
        AmountToken tax = extractTax(normalized, currency, total == null ? null : total.minor);
        OcrFields fields = new OcrFields();
        fields.merchant = extractMerchant(normalized);
        fields.purchaseDate = extractPurchaseDate(normalized, today);
        fields.currency = currency;
        fields.total = total == null ? null : Money.inputValue(total.minor, currency);
        fields.tax = tax == null ? null : Money.inputValue(tax.minor, currency);
        fields.taxIncluded = tax != null && looksTaxIncluded(normalized);
        return fields;
    }
}
