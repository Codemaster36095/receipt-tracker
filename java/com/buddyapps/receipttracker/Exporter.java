package com.buddyapps.receipttracker;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** CSV (RFC 4180 + BOM + formula guard) and PDF (rendered with Android's PdfDocument) exports. */
class Exporter {
    static final String[] CSV_COLUMNS = {
            "Date", "Merchant", "Category", "Payment method", "Total", "Currency", "Tax", "Tax included",
            "Exchange rate", "Base total", "Base currency", "Source", "Notes",
    };

    // ------------------------------------------------------------------- CSV

    private static String guardText(String value) {
        if (value != null && value.matches("^[=+\\-@\\t\\r].*")) return "'" + value;
        return value;
    }

    private static String csvCell(String raw, boolean text) {
        if (raw == null) return "";
        String value = text ? guardText(raw) : raw;
        if (value.matches("(?s).*[\",\\r\\n].*") || value.matches("^\\s.*") || value.matches(".*\\s$")) {
            value = "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static String plainAmount(Long minor, String currency) {
        if (minor == null) return "";
        int decimals = Money.decimals(currency);
        long factor = 1;
        for (int i = 0; i < decimals; i++) factor *= 10;
        long abs = Math.abs(minor);
        String sign = minor < 0 ? "-" : "";
        if (decimals == 0) return sign + (abs / factor);
        String frac = String.valueOf(abs % factor);
        while (frac.length() < decimals) frac = "0" + frac;
        return sign + (abs / factor) + "." + frac;
    }

    static String paymentMethodLabel(String value) {
        if (value == null) return "";
        switch (value) {
            case "card": return "Card";
            case "cash": return "Cash";
            case "bank_transfer": return "Bank transfer";
            case "mobile_wallet": return "Mobile wallet";
            case "other": return "Other";
            default: return value;
        }
    }

    static String toCsv(List<Expense> expenses, String baseCurrency) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        for (int i = 0; i < CSV_COLUMNS.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(csvCell(CSV_COLUMNS[i], false));
        }
        sb.append("\r\n");
        for (Expense e : expenses) {
            sb.append(csvCell(e.purchaseDate, false)).append(',');
            sb.append(csvCell(e.merchant, true)).append(',');
            sb.append(csvCell(e.category == null ? "Uncategorized" : e.category.name, true)).append(',');
            sb.append(csvCell(paymentMethodLabel(e.paymentMethod), true)).append(',');
            sb.append(csvCell(plainAmount(e.totalMinor, e.currency), false)).append(',');
            sb.append(csvCell(e.currency, false)).append(',');
            sb.append(csvCell(e.taxMinor == null ? "" : plainAmount(e.taxMinor, e.currency), false)).append(',');
            sb.append(e.taxIncluded ? "yes" : "no").append(',');
            sb.append(e.fxRate == null ? "" : String.valueOf(e.fxRate)).append(',');
            sb.append(e.baseTotalMinor == null ? "" : plainAmount(e.baseTotalMinor, baseCurrency)).append(',');
            sb.append(baseCurrency).append(',');
            sb.append(e.source).append(',');
            sb.append(csvCell(e.notes == null ? "" : e.notes, true));
            sb.append("\r\n");
        }
        return sb.toString();
    }

    static byte[] csvBytes(List<Expense> expenses, String baseCurrency) {
        return toCsv(expenses, baseCurrency).getBytes(StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------- PDF

    private static final int PAGE_W = 595;
    private static final int PAGE_H = 842;
    private static final float MARGIN = 40f;
    private static final float CONTENT_W = PAGE_W - 2 * MARGIN;

    private static final int C_PRIMARY = 0xFF6750A4;
    private static final int C_ON_PRIMARY = 0xFFFFFFFF;
    private static final int C_PRIMARY_CONTAINER = 0xFFEADDFF;
    private static final int C_ON_PRIMARY_CONTAINER = 0xFF21005D;
    private static final int C_TEXT = 0xFF1D1B20;
    private static final int C_MUTED = 0xFF49454F;
    private static final int C_OUTLINE = 0xFFCAC4D0;
    private static final int C_ROW_ALT = 0xFFF7F2FA;
    private static final int C_SUCCESS = 0xFF2E6B34;

    private static TextPaint paint(float size, int color, boolean bold) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size);
        p.setColor(color);
        p.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return p;
    }

    private static class Column {
        final String title;
        final float width;
        final boolean right;
        final boolean wrap;

        Column(String title, float width, boolean right, boolean wrap) {
            this.title = title;
            this.width = width;
            this.right = right;
            this.wrap = wrap;
        }
    }

    private static final Column[] COLUMNS = {
            new Column("Date", 54, false, false),
            new Column("Merchant", 150, false, true),
            new Column("Category", 92, false, true),
            new Column("Total", 84, true, false),
            new Column("Notes", 135, false, true),
    };

    private static StaticLayout layout(TextPaint paint, String text, float width, int maxLines) {
        if (text == null) text = "";
        StaticLayout.Builder builder = StaticLayout.Builder.obtain(text, 0, text.length(), paint, Math.round(width))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .setLineSpacing(0f, 1.0f)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END);
        return builder.build();
    }

    private static void drawText(Canvas c, String text, float x, float baseline, TextPaint p) {
        c.drawText(text, x, baseline, p);
    }

    /** Render the filtered expense list as a printable A4 PDF report. */
    static void writePdf(OutputStream out, List<Expense> expenses, String baseCurrency,
                         String filterDescription, Long totalBaseMinor, int unconvertedCount) throws IOException {
        PdfDocument doc = new PdfDocument();
        TextPaint pTitle = paint(20, C_TEXT, true);
        TextPaint pBrand = paint(8.5f, C_PRIMARY, true);
        pBrand.setLetterSpacing(0.12f);
        TextPaint pSmall = paint(8.5f, C_MUTED, false);
        TextPaint pBody = paint(8.5f, C_TEXT, false);
        TextPaint pBodyBold = paint(8.5f, C_TEXT, true);
        TextPaint pMuted = paint(8f, C_MUTED, false);
        TextPaint pHead = paint(8f, C_MUTED, true);
        pHead.setLetterSpacing(0.05f);
        TextPaint pAmount = paint(8.5f, C_TEXT, true);
        TextPaint pRefund = paint(8.5f, C_SUCCESS, true);

        int pageNumber = 1;
        PdfDocument.Page page = null;
        Canvas canvas = null;
        float y = 0;

        // First page header is drawn as part of the reusable "start page" routine below.
        float[] total = new float[]{0};
        for (Expense e : expenses) {
            if (e.baseTotalMinor != null) total[0] += e.baseTotalMinor;
        }

        SimpleDateFormat generated = new SimpleDateFormat("MMM d, yyyy 'at' HH:mm", Locale.US);

        // Page 1
        page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create());
        canvas = page.getCanvas();
        canvas.drawColor(Color.WHITE);

        float top = MARGIN;
        drawText(canvas, "RECEIPT TRACKER", MARGIN, top + 8, pBrand);
        String gen = "Generated " + generated.format(new Date());
        drawText(canvas, gen, PAGE_W - MARGIN - pSmall.measureText(gen), top + 8, pSmall);
        drawText(canvas, "Expense Report", MARGIN, top + 34, pTitle);
        String filters = filterDescription == null || filterDescription.isEmpty() ? "All time" : filterDescription;
        drawText(canvas, filters, MARGIN, top + 50, pSmall);

        // Summary card
        float cardTop = top + 60;
        float cardH = 58;
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(C_PRIMARY_CONTAINER);
        canvas.drawRoundRect(new RectF(MARGIN, cardTop, PAGE_W - MARGIN, cardTop + cardH), 12, 12, fill);

        String countLabel = expenses.size() + (expenses.size() == 1 ? " expense" : " expenses");
        drawText(canvas, "TOTAL SPENT", MARGIN + 16, cardTop + 20, paint(7.5f, C_ON_PRIMARY_CONTAINER, true));
        TextPaint pTotal = paint(21, C_ON_PRIMARY_CONTAINER, true);
        drawText(canvas, Money.formatMoney(totalBaseMinor != null ? totalBaseMinor : 0, baseCurrency)
                + " " + baseCurrency, MARGIN + 16, cardTop + 44, pTotal);

        float rx = PAGE_W - MARGIN - 16;
        String c1 = countLabel;
        drawText(canvas, c1, rx - pBody.measureText(c1), cardTop + 26, paint(9, C_ON_PRIMARY_CONTAINER, true));
        String c2 = unconvertedCount > 0
                ? unconvertedCount + " not converted"
                : "All amounts in " + baseCurrency;
        drawText(canvas, c2, rx - pSmall.measureText(c2), cardTop + 42, paint(8, C_ON_PRIMARY_CONTAINER, false));

        y = cardTop + cardH + 18;

        // Column x positions
        float[] xs = new float[COLUMNS.length];
        float cx = MARGIN;
        for (int i = 0; i < COLUMNS.length; i++) {
            xs[i] = cx;
            cx += COLUMNS[i].width;
        }

        final float rowPadTop = 5f, rowPadBottom = 6f, lineH = 10.5f, tableHeadH = 22f, footerY = PAGE_H - 28f;
        boolean needHeader = true;
        float tableHeadY = 0;

        for (int index = 0; index < expenses.size(); index++) {
            Expense e = expenses.get(index);
            String[] cells = {
                    e.purchaseDate,
                    e.merchant,
                    e.category == null ? "Uncategorized" : e.category.name,
                    (e.baseTotalMinor != null ? Money.formatMoney(e.baseTotalMinor, baseCurrency)
                            : Money.formatMoney(e.totalMinor, e.currency)),
                    e.notes == null ? "" : e.notes,
            };
            // Compute row height first.
            StaticLayout[] layouts = new StaticLayout[COLUMNS.length];
            float rowH = 0;
            for (int i = 0; i < COLUMNS.length; i++) {
                float w = COLUMNS[i].width - 8;
                TextPaint tp = i == 3 ? pAmount : (i == 1 ? pBodyBold : (i == 4 ? pMuted : pBody));
                layouts[i] = layout(tp, cells[i], w, COLUMNS[i].wrap ? 2 : 1);
                TextPaint measurePaint = i == 3 ? pAmount : pSmall;
                float h = COLUMNS[i].wrap ? layouts[i].getHeight() : layouts[i].getHeight();
                rowH = Math.max(rowH, h + rowPadTop + rowPadBottom);
                // For non-wrapping single-line cells use the measured height too.
                if (measurePaint == null) rowH += 0;
            }
            rowH = Math.max(rowH, 22f);

            float bottomLimit = PAGE_H - 44f;
            if (needHeader) {
                float needed = tableHeadH + rowH;
                if (y + needed > bottomLimit) {
                    drawFooter(canvas, pageNumber, pSmall);
                    doc.finishPage(page);
                    pageNumber++;
                    page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create());
                    canvas = page.getCanvas();
                    canvas.drawColor(Color.WHITE);
                    y = MARGIN + 6;
                }
                tableHeadY = y;
                drawTableHeader(canvas, xs, pHead, fill, tableHeadY, tableHeadH);
                y += tableHeadH;
                needHeader = false;
            }
            if (y + rowH > bottomLimit) {
                drawFooter(canvas, pageNumber, pSmall);
                doc.finishPage(page);
                pageNumber++;
                page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create());
                canvas = page.getCanvas();
                canvas.drawColor(Color.WHITE);
                y = MARGIN + 6;
                tableHeadY = y;
                drawTableHeader(canvas, xs, pHead, fill, tableHeadY, tableHeadH);
                y += tableHeadH;
            }

            if (index % 2 == 1) {
                fill.setColor(C_ROW_ALT);
                canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + rowH, fill);
            }

            boolean refund = (e.baseTotalMinor != null ? e.baseTotalMinor : e.totalMinor) < 0;
            for (int i = 0; i < COLUMNS.length; i++) {
                TextPaint tp = i == 3 ? (refund ? pRefund : pAmount) : (i == 1 ? pBodyBold : (i == 4 ? pMuted : pBody));
                float left = xs[i] + (i == 0 ? 6 : 4);
                float width = COLUMNS[i].width - (i == COLUMNS.length - 1 ? 10 : 8);
                if (COLUMNS[i].right) {
                    String text = cells[i];
                    // Shrink long amounts to fit the column.
                    float avail = width;
                    float size = tp.getTextSize();
                    while (tp.measureText(text) > avail && size > 6f) {
                        size -= 0.5f;
                        tp.setTextSize(size);
                    }
                    canvas.drawText(text, xs[i] + COLUMNS[i].width - 8 - tp.measureText(text), y + rowPadTop + 8.2f, tp);
                } else {
                    StaticLayout sl = layout(tp, cells[i], width, COLUMNS[i].wrap ? 2 : 1);
                    canvas.save();
                    canvas.translate(left, y + rowPadTop);
                    sl.draw(canvas);
                    canvas.restore();
                }
            }
            y += rowH;
            Paint line = new Paint();
            line.setColor(0xFFE6E0E9);
            line.setStrokeWidth(0.6f);
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, line);
        }

        if (expenses.isEmpty()) {
            drawText(canvas, "No expenses match these filters.", MARGIN, y + 24, pBody);
            y += 30;
        }

        // Closing line
        if (y + 26 < footerY) {
            String done = "End of report \u00B7 " + expenses.size() + (expenses.size() == 1 ? " expense" : " expenses");
            drawText(canvas, done, MARGIN, y + 20, pSmall);
        }
        drawFooter(canvas, pageNumber, pSmall);
        doc.finishPage(page);
        doc.writeTo(out);
        doc.close();
    }

    private static void drawTableHeader(Canvas canvas, float[] xs, TextPaint pHead, Paint fill, float y, float h) {
        fill.setColor(0xFFECE6F0);
        canvas.drawRoundRect(new RectF(MARGIN, y, PAGE_W - MARGIN, y + h), 6, 6, fill);
        for (int i = 0; i < COLUMNS.length; i++) {
            String title = COLUMNS[i].title.toUpperCase(Locale.US);
            float x = COLUMNS[i].right
                    ? xs[i] + COLUMNS[i].width - 8 - pHead.measureText(title)
                    : xs[i] + (i == 0 ? 6 : 4);
            canvas.drawText(title, x, y + h / 2 + 3, pHead);
        }
    }

    private static void drawFooter(Canvas canvas, int pageNumber, TextPaint pSmall) {
        canvas.drawText("Receipt Tracker \u00B7 local-only expense report", MARGIN, PAGE_H - 22, pSmall);
        String page = "Page " + pageNumber;
        canvas.drawText(page, PAGE_W - MARGIN - pSmall.measureText(page), PAGE_H - 22, pSmall);
    }
}
