package com.buddyapps.receipttracker;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small factory helpers for building Material 3 styled views in code. */
class Ui {
    static final int STYLE_PRIMARY = 0;
    static final int STYLE_TONAL = 1;
    static final int STYLE_OUTLINED = 2;
    static final int STYLE_DANGER = 3;
    static final int STYLE_TEXT = 4;

    static int dp(Context ctx, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()));
    }

    static GradientDrawable round(Context ctx, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(dp(ctx, radiusDp));
        return d;
    }

    static GradientDrawable roundStroke(Context ctx, int fill, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable d = round(ctx, fill, radiusDp);
        d.setStroke(Math.max(1, dp(ctx, strokeDp)), strokeColor);
        return d;
    }

    static GradientDrawable circle(Context ctx, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    /** Clickable background with a ripple and rounded corners. */
    static Drawable clickable(Context ctx, int fill, float radiusDp) {
        GradientDrawable base = round(ctx, fill, radiusDp);
        GradientDrawable mask = round(ctx, 0xFFFFFFFF, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(Theme.alpha(Theme.P.onSurface, 0.12f)), base, mask);
    }

    static Drawable clickableStroke(Context ctx, int fill, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable base = roundStroke(ctx, fill, radiusDp, strokeColor, strokeDp);
        GradientDrawable mask = round(ctx, 0xFFFFFFFF, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(Theme.alpha(Theme.P.onSurface, 0.12f)), base, mask);
    }

    static TextView text(Context ctx, CharSequence value, float sp, int color, Typeface tf) {
        TextView tv = new TextView(ctx);
        tv.setText(value);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        tv.setTypeface(tf == null ? Theme.regular() : tf);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    static TextView icon(Context ctx, String name, float sizeSp, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(name);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        tv.setTypeface(Theme.icons());
        tv.setIncludeFontPadding(false);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    static LinearLayout row(Context ctx) {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout column(Context ctx) {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    static LinearLayout.LayoutParams lp(int width, int height, float weight) {
        return new LinearLayout.LayoutParams(width, height, weight);
    }

    static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams p, int left, int top, int right, int bottom) {
        p.setMargins(left, top, right, bottom);
        return p;
    }

    static View spacer(Context ctx, int heightDp) {
        View v = new View(ctx);
        v.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, heightDp)));
        return v;
    }

    static LinearLayout card(Context ctx, int bg, float radiusDp, float padDp) {
        LinearLayout l = column(ctx);
        l.setBackground(round(ctx, bg, radiusDp));
        int p = dp(ctx, padDp);
        l.setPadding(p, p, p, p);
        return l;
    }

    static LinearLayout outlinedCard(Context ctx, int bg, float radiusDp, float padDp) {
        LinearLayout l = column(ctx);
        l.setBackground(roundStroke(ctx, bg, radiusDp, Theme.P.outlineVariant, 1));
        int p = dp(ctx, padDp);
        l.setPadding(p, p, p, p);
        return l;
    }

    /** Icon-only round button; pass bgColor 0 for a transparent background. */
    static TextView iconButton(Context ctx, String iconName, int color, int bgColor, View.OnClickListener onClick) {
        TextView tv = icon(ctx, iconName, 24, color);
        int size = dp(ctx, 42);
        tv.setLayoutParams(lp(size, size));
        if (bgColor != 0) tv.setBackground(clickable(ctx, bgColor, 21));
        else tv.setBackground(new RippleDrawable(ColorStateList.valueOf(Theme.alpha(color, 0.15f)), null, circle(ctx, 0xFFFFFFFF)));
        tv.setClickable(true);
        tv.setOnClickListener(onClick);
        return tv;
    }

    static LinearLayout button(Context ctx, String iconName, String label, int style, View.OnClickListener onClick) {
        int bg, fg, stroke = 0, strokeWidth = 0;
        switch (style) {
            case STYLE_TONAL:
                bg = Theme.P.secondaryContainer; fg = Theme.P.onSecondaryContainer; break;
            case STYLE_OUTLINED:
                bg = 0x00000000; fg = Theme.P.primary; stroke = Theme.P.outlineVariant; strokeWidth = 1; break;
            case STYLE_DANGER:
                bg = 0x00000000; fg = Theme.P.error; stroke = Theme.P.error; strokeWidth = 1; break;
            case STYLE_TEXT:
                bg = 0x00000000; fg = Theme.P.primary; break;
            default:
                bg = Theme.P.primary; fg = Theme.P.onPrimary;
        }
        LinearLayout l = row(ctx);
        l.setGravity(Gravity.CENTER);
        l.setMinimumHeight(dp(ctx, 48));
        int padH = dp(ctx, style == STYLE_TEXT ? 12 : 20);
        l.setPadding(padH, dp(ctx, 10), padH, dp(ctx, 10));
        if (style == STYLE_OUTLINED || style == STYLE_DANGER) {
            l.setBackground(clickableStroke(ctx, bg, 24, stroke, strokeWidth));
        } else if (style == STYLE_TEXT) {
            l.setBackground(new RippleDrawable(ColorStateList.valueOf(Theme.alpha(fg, 0.15f)), null, round(ctx, 0xFFFFFFFF, 12)));
        } else {
            l.setBackground(clickable(ctx, bg, 24));
        }
        if (iconName != null) {
            TextView ic = icon(ctx, iconName, 18, fg);
            LinearLayout.LayoutParams icp = lp(dp(ctx, 20), dp(ctx, 20));
            icp.rightMargin = dp(ctx, 8);
            l.addView(ic, icp);
        }
        TextView tv = text(ctx, label, 14, fg, Theme.medium());
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        l.addView(tv);
        l.setClickable(true);
        l.setFocusable(true);
        l.setOnClickListener(onClick);
        return l;
    }

    static EditText input(Context ctx, String hint, int inputType) {
        EditText e = new EditText(ctx);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        e.setTextColor(Theme.P.onSurface);
        e.setHintTextColor(Theme.alpha(Theme.P.onSurfaceVariant, 0.7f));
        e.setTypeface(Theme.regular());
        e.setBackground(roundStroke(ctx, Theme.P.highest, 14, Theme.P.outlineVariant, 1));
        int ph = dp(ctx, 14), pv = dp(ctx, 12);
        e.setPadding(ph, pv, ph, pv);
        e.setMinHeight(dp(ctx, 50));
        e.setHighlightColor(Theme.alpha(Theme.P.primary, 0.2f));
        return e;
    }

    static TextView label(Context ctx, String value) {
        TextView tv = text(ctx, value, 12, Theme.P.onSurfaceVariant, Theme.medium());
        return tv;
    }

    static TextView fieldLabel(Context ctx, String value) {
        TextView tv = label(ctx, value);
        LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = dp(ctx, 6);
        tv.setLayoutParams(p);
        return tv;
    }

    static ChipView chip(Context ctx, String iconName, String label, boolean selected, View.OnClickListener onClick) {
        return new ChipView(ctx, iconName, label, selected, true, onClick);
    }

    /** Plain clickable pill without chip selection styling (e.g. "This month"). */
    static TextView pill(Context ctx, String label, int bg, int fg, View.OnClickListener onClick) {
        TextView tv = text(ctx, label, 12, fg, Theme.medium());
        int ph = dp(ctx, 10), pv = dp(ctx, 5);
        tv.setPadding(ph, pv, ph, pv);
        tv.setBackground(clickable(ctx, bg, 16));
        tv.setClickable(true);
        tv.setOnClickListener(onClick);
        return tv;
    }

    static View divider(Context ctx) {
        View v = new View(ctx);
        v.setBackgroundColor(Theme.alpha(Theme.P.outlineVariant, 0.55f));
        v.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(ctx, 1))));
        return v;
    }

    /** One expense list row: category tile, merchant + meta, amount on the right. */
    static LinearLayout expenseRow(final Context ctx, Expense e, String baseCurrency, View.OnClickListener onClick) {
        LinearLayout row = row(ctx);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(Theme.alpha(Theme.P.onSurface, 0.08f)), null, round(ctx, 0xFFFFFFFF, 16)));
        row.setPadding(dp(ctx, 6), dp(ctx, 8), dp(ctx, 6), dp(ctx, 8));
        row.setClickable(true);
        row.setOnClickListener(onClick);

        int color = Theme.chart(e.category == null ? "neutral" : e.category.color);
        TextView tile = icon(ctx, e.category == null ? "help_outline" : e.category.icon, 21, color);
        tile.setBackground(circle(ctx, Theme.alpha(color, 0.15f)));
        tile.setLayoutParams(lp(dp(ctx, 44), dp(ctx, 44)));
        row.addView(tile);

        LinearLayout mid = column(ctx);
        LinearLayout.LayoutParams midParams = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        midParams.leftMargin = dp(ctx, 12);
        midParams.rightMargin = dp(ctx, 8);
        row.addView(mid, midParams);

        LinearLayout nameRow = row(ctx);
        TextView merchant = text(ctx, e.merchant, 15, Theme.P.onSurface, Theme.medium());
        merchant.setSingleLine(true);
        merchant.setEllipsize(TextUtils.TruncateAt.END);
        nameRow.addView(merchant, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if ("ocr".equals(e.source)) {
            TextView scan = icon(ctx, "document_scanner", 14, Theme.P.onSurfaceVariant);
            LinearLayout.LayoutParams sp = lp(dp(ctx, 16), dp(ctx, 16));
            sp.leftMargin = dp(ctx, 4);
            nameRow.addView(scan, sp);
        }
        mid.addView(nameRow);

        String meta = (e.category == null ? "Uncategorized" : e.category.name) + " \u00B7 " + Dates.formatShortDate(e.purchaseDate);
        TextView metaView = text(ctx, meta, 12, Theme.P.onSurfaceVariant, Theme.regular());
        metaView.setSingleLine(true);
        metaView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mp = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mp.topMargin = dp(ctx, 3);
        mid.addView(metaView, mp);

        LinearLayout right = column(ctx);
        right.setGravity(Gravity.END);
        boolean sameCurrency = e.currency.equals(baseCurrency);
        String amount;
        String secondary = null;
        boolean unconverted = false;
        boolean refund;
        if (sameCurrency || e.baseTotalMinor == null) {
            amount = Money.formatMoney(e.totalMinor, e.currency);
            refund = e.totalMinor < 0;
            unconverted = !sameCurrency;
            if (unconverted) secondary = "Not converted to " + baseCurrency;
        } else {
            amount = Money.formatMoney(e.baseTotalMinor, baseCurrency);
            secondary = "\u2248 " + Money.formatMoney(e.totalMinor, e.currency);
            refund = e.baseTotalMinor < 0;
        }
        TextView amountView = text(ctx, amount, 16, refund ? Theme.P.success : Theme.P.onSurface, Theme.medium());
        amountView.setSingleLine(true);
        right.addView(amountView);
        if (secondary != null) {
            TextView sec = text(ctx, secondary, 11, unconverted ? Theme.P.error : Theme.P.onSurfaceVariant, Theme.regular());
            sec.setSingleLine(true);
            sec.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams sp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sp.topMargin = dp(ctx, 3);
            sp.leftMargin = dp(ctx, 12);
            right.addView(sec, sp);
        }
        row.addView(right);
        return row;
    }

    static ImageView photoView(Context ctx) {
        ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(round(ctx, Theme.P.highest, 18));
        iv.setClipToOutline(true);
        iv.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        return iv;
    }

    static void setVisible(View v, boolean visible) {
        v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    static int inputTypeText() {
        return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
    }

    static int inputTypeDecimal() {
        return InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
    }
}

/** Small pill chip holding an optional icon and a label; selected chips use the secondary-container tone. */
class ChipView extends LinearLayout {
    private final TextView iconView;
    private final TextView labelView;

    private final int iconTint;

    ChipView(Context ctx, String iconName, String label, boolean selected, boolean toggleStyle, int iconTint, View.OnClickListener onClick) {
        super(ctx);
        this.iconTint = iconTint;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER);
        setClickable(true);
        setFocusable(true);
        int ph = Ui.dp(ctx, 12), pv = Ui.dp(ctx, 8);
        setPadding(ph, pv, ph, pv);
        iconView = iconName == null ? null : Ui.icon(ctx, iconName, 16, Theme.P.onSurfaceVariant);
        labelView = Ui.text(ctx, label, 13, Theme.P.onSurfaceVariant, Theme.medium());
        labelView.setSingleLine(true);
        applyState(selected);
        if (iconView != null) {
            LayoutParams icp = new LayoutParams(Ui.dp(ctx, 18), Ui.dp(ctx, 18));
            icp.rightMargin = Ui.dp(ctx, 5);
            addView(iconView, icp);
        }
        addView(labelView);
        setOnClickListener(onClick);
    }

    ChipView(Context ctx, String iconName, String label, boolean selected, boolean toggleStyle, View.OnClickListener onClick) {
        this(ctx, iconName, label, selected, toggleStyle, 0, onClick);
    }

    private void applyState(boolean selected) {
        Context ctx = getContext();
        int fg = selected ? Theme.P.onSecondaryContainer : Theme.P.onSurfaceVariant;
        if (selected) {
            setBackground(Ui.clickable(ctx, Theme.P.secondaryContainer, 20));
        } else {
            setBackground(Ui.clickableStroke(ctx, Theme.P.surface, 20, Theme.P.outlineVariant, 1));
        }
        if (iconView != null) iconView.setTextColor(selected || iconTint == 0 ? fg : iconTint);
        labelView.setTextColor(fg);
    }
}

/** Wraps children onto new lines (used for category and payment-method chips). */
class FlowLayout extends ViewGroup {
    private final int hGap;
    private final int vGap;

    FlowLayout(Context ctx, int hGapDp, int vGapDp) {
        super(ctx);
        hGap = Ui.dp(ctx, hGapDp);
        vGap = Ui.dp(ctx, vGapDp);
    }

    @Override
    protected ViewGroup.LayoutParams generateDefaultLayoutParams() {
        return new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    @Override
    protected boolean checkLayoutParams(ViewGroup.LayoutParams p) {
        return p != null;
    }

    @Override
    public ViewGroup.LayoutParams generateLayoutParams(android.util.AttributeSet attrs) {
        return new ViewGroup.LayoutParams(getContext(), attrs);
    }

    @Override
    protected ViewGroup.LayoutParams generateLayoutParams(ViewGroup.LayoutParams p) {
        return new ViewGroup.LayoutParams(p);
    }

    @Override
    public boolean shouldDelayChildPressedState() {
        return false;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
        int x = 0, y = 0, lineHeight = 0, maxWidth = 0;
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            measureChild(child, MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            if (x + cw > width && x > 0) {
                y += lineHeight + vGap;
                x = 0;
                lineHeight = 0;
            }
            x += cw + hGap;
            lineHeight = Math.max(lineHeight, ch);
            maxWidth = Math.max(maxWidth, x - hGap);
        }
        int totalHeight = y + lineHeight + getPaddingTop() + getPaddingBottom();
        int totalWidth = Math.max(maxWidth, MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight());
        setMeasuredDimension(resolveSize(totalWidth + getPaddingLeft() + getPaddingRight(), widthMeasureSpec), resolveSize(totalHeight, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l - getPaddingLeft() - getPaddingRight();
        int x = 0, y = 0, lineHeight = 0;
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            if (x + cw > width && x > 0) {
                y += lineHeight + vGap;
                x = 0;
                lineHeight = 0;
            }
            child.layout(getPaddingLeft() + x, getPaddingTop() + y, getPaddingLeft() + x + cw, getPaddingTop() + y + ch);
            x += cw + hGap;
            lineHeight = Math.max(lineHeight, ch);
        }
    }
}
