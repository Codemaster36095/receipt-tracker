package com.buddyapps.receipttracker;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Add / edit form: scan a receipt (on-device OCR), review the recognised fields, save or delete. */
class EditorScreen {
    private static final String[] PAY_VALUES = {null, "card", "cash", "bank_transfer", "mobile_wallet", "other"};
    private static final String[] PAY_LABELS = {"Not specified", "Card", "Cash", "Bank transfer", "Mobile wallet", "Other"};
    private static final String[] PAY_ICONS = {"clear", "credit_card", "payments", "account_balance", "account_balance_wallet", "more_horiz"};

    private final MainActivity act;
    private final boolean isNew;
    private Expense existing;
    private final String expenseKey;

    // form state
    private String selectedDate;
    private String selectedCurrency;
    private Long selectedCategoryId;
    private String selectedPayment = null;
    private boolean categoryTouched = false;
    private boolean ocrApplied = false;

    // receipt state
    private Bitmap pendingBitmap;
    private String existingReceipt;
    private boolean receiptRemoved = false;
    private boolean photoBusy = false;
    private boolean ocrRunning = false;
    private int ocrSeq = 0;

    // views
    private View rootView;
    private EditText merchantInput, totalInput, taxInput, fxInput, notesInput;
    private TextView dateValue, currencyValue, fxLabel, fxPreview, ocrStatus, formError;
    private LinearLayout fxSection, receiptBox, scanButtons;
    private FlowLayout categoryFlow, paymentFlow;
    private CheckBox taxIncludedBox;
    private ProgressBar ocrSpinner;
    private ImageView receiptPreview;
    private String statusText = "";
    private int statusColor;
    private boolean statusSpinner = false;

    EditorScreen(MainActivity act, String expenseId) {
        this.act = act;
        if (expenseId != null) existing = act.db.getExpense(expenseId);
        isNew = existing == null;
        expenseKey = isNew ? Ids.ulid() : existing.id;

        if (isNew) {
            selectedDate = Dates.todayISO();
            selectedCurrency = act.db.getBaseCurrency();
            selectedCategoryId = null;
            selectedPayment = null;
            existingReceipt = null;
        } else {
            selectedDate = existing.purchaseDate;
            selectedCurrency = Money.isSupported(existing.currency) ? existing.currency : act.db.getBaseCurrency();
            selectedCategoryId = existing.categoryId;
            selectedPayment = existing.paymentMethod;
            existingReceipt = existing.receiptPath;
            ocrApplied = "ocr".equals(existing.source);
            categoryTouched = existing.categoryId != null;
        }
    }

    View getView() {
        if (rootView == null) rootView = build();
        return rootView;
    }

    // ------------------------------------------------------------------ build

    private View build() {
        final MainActivity ctx = act;
        LinearLayout page = Ui.column(ctx);
        page.setBackgroundColor(Theme.P.surface);

        // top bar
        LinearLayout topBar = Ui.row(ctx);
        topBar.setPadding(Ui.dp(ctx, 6), Ui.dp(ctx, 8), Ui.dp(ctx, 12), Ui.dp(ctx, 6));
        topBar.addView(Ui.iconButton(ctx, "arrow_back", Theme.P.onSurface, 0, v -> act.goBack()));
        TextView title = Ui.text(ctx, isNew ? "Add expense" : "Edit expense", 20, Theme.P.onSurface, Theme.medium());
        LinearLayout.LayoutParams tp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = Ui.dp(ctx, 6);
        topBar.addView(title, tp);
        if (!isNew) {
            topBar.addView(Ui.iconButton(ctx, "delete", Theme.P.error, 0, v -> confirmDelete()));
        }
        page.addView(topBar);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        LinearLayout content = Ui.column(ctx);
        content.setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 6), Ui.dp(ctx, 16), Ui.dp(ctx, 32));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(scroll, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- scan card
        LinearLayout scanCard = Ui.outlinedCard(ctx, Theme.P.surface, 24, 16);
        content.addView(scanCard, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout scanHead = Ui.row(ctx);
        scanHead.setGravity(Gravity.TOP);
        TextView scanTile = Ui.icon(ctx, "document_scanner", 21, Theme.P.primary);
        scanTile.setBackground(Ui.circle(ctx, Theme.P.primaryContainer));
        scanHead.addView(scanTile, Ui.lp(Ui.dp(ctx, 42), Ui.dp(ctx, 42)));
        LinearLayout scanTitles = Ui.column(ctx);
        scanTitles.addView(Ui.text(ctx, "Scan a receipt", 15, Theme.P.onSurface, Theme.medium()));
        TextView scanSub = Ui.text(ctx, "Snap a photo or pick one \u2014 merchant, date, total and category are read on this device.", 12, Theme.P.onSurfaceVariant, Theme.regular());
        scanSub.setLineSpacing(Ui.dp(ctx, 2), 1f);
        LinearLayout.LayoutParams ssp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ssp.topMargin = Ui.dp(ctx, 3);
        scanTitles.addView(scanSub, ssp);
        LinearLayout.LayoutParams stp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        stp.leftMargin = Ui.dp(ctx, 12);
        scanHead.addView(scanTitles, stp);
        scanCard.addView(scanHead);

        scanButtons = Ui.row(ctx);
        LinearLayout.LayoutParams sbp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbp.topMargin = Ui.dp(ctx, 14);
        scanCard.addView(scanButtons, sbp);
        LinearLayout camBtn = Ui.button(ctx, "camera_alt", "Camera", Ui.STYLE_PRIMARY, v -> {
            if (busy()) { act.toast("Still reading the receipt\u2026"); return; }
            act.pickFromCamera();
        });
        LinearLayout galBtn = Ui.button(ctx, "photo_library", "Gallery", Ui.STYLE_TONAL, v -> {
            if (busy()) { act.toast("Still reading the receipt\u2026"); return; }
            act.pickFromGallery();
        });
        LinearLayout.LayoutParams cb = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cb.rightMargin = Ui.dp(ctx, 5);
        LinearLayout.LayoutParams gb = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        gb.leftMargin = Ui.dp(ctx, 5);
        scanButtons.addView(camBtn, cb);
        scanButtons.addView(galBtn, gb);

        // status row (spinner + text)
        LinearLayout statusRow = Ui.row(ctx);
        statusRow.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams srp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srp.topMargin = Ui.dp(ctx, 10);
        scanCard.addView(statusRow, srp);
        ocrSpinner = new ProgressBar(ctx, null, android.R.attr.progressBarStyleSmall);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            ocrSpinner.setIndeterminateTintList(ColorStateList.valueOf(Theme.P.primary));
        }
        LinearLayout.LayoutParams spp = Ui.lp(Ui.dp(ctx, 18), Ui.dp(ctx, 18));
        spp.rightMargin = Ui.dp(ctx, 8);
        spp.topMargin = Ui.dp(ctx, 1);
        statusRow.addView(ocrSpinner, spp);
        ocrStatus = Ui.text(ctx, "", 13, Theme.P.onSurfaceVariant, Theme.regular());
        ocrStatus.setLineSpacing(Ui.dp(ctx, 2), 1f);
        statusRow.addView(ocrStatus, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        refreshStatusRow();

        // receipt preview
        receiptBox = Ui.column(ctx);
        LinearLayout.LayoutParams rbp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rbp.topMargin = Ui.dp(ctx, 12);
        scanCard.addView(receiptBox, rbp);
        receiptPreview = Ui.photoView(ctx);
        receiptBox.addView(receiptPreview, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 170)));
        LinearLayout receiptCap = Ui.row(ctx);
        LinearLayout.LayoutParams rcp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rcp.topMargin = Ui.dp(ctx, 6);
        receiptBox.addView(receiptCap, rcp);
        TextView attached = Ui.text(ctx, "Receipt attached", 12, Theme.P.onSurfaceVariant, Theme.medium());
        receiptCap.addView(attached, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView removeBtn = Ui.text(ctx, "Remove photo", 13, Theme.P.error, Theme.medium());
        removeBtn.setPadding(Ui.dp(ctx, 8), Ui.dp(ctx, 4), Ui.dp(ctx, 4), Ui.dp(ctx, 4));
        removeBtn.setBackground(Ui.clickable(ctx, 0x00000000, 12));
        removeBtn.setOnClickListener(v -> removePhoto());
        receiptCap.addView(removeBtn);
        updateReceiptPreview();

        // ---- form card
        LinearLayout formCard = Ui.outlinedCard(ctx, Theme.P.surface, 24, 18);
        LinearLayout.LayoutParams fcp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fcp.topMargin = Ui.dp(ctx, 14);
        content.addView(formCard, fcp);

        // merchant
        formCard.addView(Ui.fieldLabel(ctx, "Merchant"));
        merchantInput = Ui.input(ctx, "e.g. Blue Bottle Coffee", Ui.inputTypeText());
        merchantInput.setSingleLine(true);
        merchantInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        if (!isNew) merchantInput.setText(existing.merchant);
        formCard.addView(merchantInput);

        // date + currency
        LinearLayout dateCurRow = Ui.row(ctx);
        dateCurRow.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams dcr = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dcr.topMargin = Ui.dp(ctx, 14);
        formCard.addView(dateCurRow, dcr);

        LinearLayout dateCol = Ui.column(ctx);
        dateCol.addView(Ui.fieldLabel(ctx, "Date"));
        LinearLayout dateBox = clickableBox(ctx, dateValue = Ui.text(ctx, Dates.formatShortDate(selectedDate), 15, Theme.P.onSurface, Theme.regular()), "calendar_month", v -> pickDate());
        dateCol.addView(dateBox, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams dcp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dcp.rightMargin = Ui.dp(ctx, 5);
        dateCurRow.addView(dateCol, dcp);

        LinearLayout curCol = Ui.column(ctx);
        curCol.addView(Ui.fieldLabel(ctx, "Currency"));
        currencyValue = Ui.text(ctx, currencyLabel(selectedCurrency), 15, Theme.P.onSurface, Theme.regular());
        currencyValue.setSingleLine(true);
        currencyValue.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout curBox = clickableBox(ctx, currencyValue, "arrow_drop_down", v -> pickCurrency());
        curCol.addView(curBox, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams ccp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ccp.leftMargin = Ui.dp(ctx, 5);
        dateCurRow.addView(curCol, ccp);

        // total + tax
        LinearLayout amountRow = Ui.row(ctx);
        amountRow.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams arp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        arp.topMargin = Ui.dp(ctx, 14);
        formCard.addView(amountRow, arp);

        LinearLayout totalCol = Ui.column(ctx);
        totalCol.addView(Ui.fieldLabel(ctx, "Total"));
        totalInput = Ui.input(ctx, Money.decimals(selectedCurrency) == 0 ? "0" : "0.00", Ui.inputTypeDecimal());
        totalInput.setSingleLine(true);
        totalInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        if (!isNew) totalInput.setText(Money.inputValue(existing.totalMinor, selectedCurrency));
        totalCol.addView(totalInput);
        LinearLayout.LayoutParams tcp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f);
        tcp.rightMargin = Ui.dp(ctx, 5);
        amountRow.addView(totalCol, tcp);

        LinearLayout taxCol = Ui.column(ctx);
        taxCol.addView(Ui.fieldLabel(ctx, "Tax (optional)"));
        taxInput = Ui.input(ctx, Money.decimals(selectedCurrency) == 0 ? "0" : "0.00", Ui.inputTypeDecimal());
        taxInput.setSingleLine(true);
        taxInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        if (!isNew && existing.taxMinor != null) taxInput.setText(Money.inputValue(existing.taxMinor, selectedCurrency));
        taxCol.addView(taxInput);
        LinearLayout.LayoutParams txp = Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        txp.leftMargin = Ui.dp(ctx, 5);
        amountRow.addView(taxCol, txp);

        // tax included checkbox
        LinearLayout taxRow = Ui.row(ctx);
        taxRow.setPadding(0, Ui.dp(ctx, 6), 0, Ui.dp(ctx, 2));
        taxIncludedBox = new CheckBox(ctx);
        int[][] states = {{android.R.attr.state_checked}, {}};
        taxIncludedBox.setButtonTintList(new ColorStateList(states, new int[]{Theme.P.primary, Theme.P.outline}));
        taxIncludedBox.setChecked(!isNew && existing.taxIncluded);
        taxRow.addView(taxIncludedBox, Ui.lp(Ui.dp(ctx, 40), Ui.dp(ctx, 40)));
        TextView taxLabel = Ui.text(ctx, "Tax already included in total", 14, Theme.P.onSurface, Theme.regular());
        taxRow.addView(taxLabel, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        taxRow.setOnClickListener(v -> taxIncludedBox.toggle());
        formCard.addView(taxRow);

        // exchange rate (foreign currency only)
        fxSection = Ui.column(ctx);
        LinearLayout.LayoutParams fxp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fxp.topMargin = Ui.dp(ctx, 12);
        formCard.addView(fxSection, fxp);
        fxLabel = Ui.fieldLabel(ctx, "");
        fxSection.addView(fxLabel);
        fxInput = Ui.input(ctx, "e.g. 1.08", Ui.inputTypeDecimal());
        fxInput.setSingleLine(true);
        if (!isNew && existing.fxRate != null && !existing.currency.equals(act.db.getBaseCurrency())) {
            fxInput.setText(Money.rateToString(existing.fxRate));
        }
        fxSection.addView(fxInput);
        fxPreview = Ui.text(ctx, "", 12, Theme.P.onSurfaceVariant, Theme.regular());
        fxPreview.setLineSpacing(Ui.dp(ctx, 2), 1f);
        LinearLayout.LayoutParams fpp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fpp.topMargin = Ui.dp(ctx, 6);
        fxSection.addView(fxPreview, fpp);

        // category
        TextView catLabel = Ui.fieldLabel(ctx, "Category");
        LinearLayout.LayoutParams clp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(ctx, 16);
        formCard.addView(catLabel, clp);
        categoryFlow = new FlowLayout(ctx, 8, 8);
        formCard.addView(categoryFlow, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rebuildCategoryChips();

        // payment method
        TextView payLabelView = Ui.fieldLabel(ctx, "Payment method");
        LinearLayout.LayoutParams plp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(ctx, 16);
        formCard.addView(payLabelView, plp);
        paymentFlow = new FlowLayout(ctx, 8, 8);
        formCard.addView(paymentFlow, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rebuildPaymentChips();

        // notes
        TextView notesLabel = Ui.fieldLabel(ctx, "Notes");
        LinearLayout.LayoutParams nlp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(ctx, 16);
        formCard.addView(notesLabel, nlp);
        notesInput = Ui.input(ctx, "What was this for?", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        notesInput.setSingleLine(false);
        notesInput.setMinLines(3);
        notesInput.setGravity(Gravity.TOP | Gravity.START);
        notesInput.setMinHeight(Ui.dp(ctx, 92));
        if (!isNew && existing.notes != null) notesInput.setText(existing.notes);
        formCard.addView(notesInput);

        // live previews
        TextWatcher fxWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateFx();
            }
        };
        fxInput.addTextChangedListener(fxWatcher);
        totalInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateFx();
            }
        });
        updateFx();

        // error + save
        formError = Ui.text(ctx, "", 13, Theme.P.error, Theme.medium());
        formError.setGravity(Gravity.CENTER);
        formError.setVisibility(View.GONE);
        LinearLayout.LayoutParams fep = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fep.topMargin = Ui.dp(ctx, 16);
        content.addView(formError, fep);

        LinearLayout saveBtn = Ui.button(ctx, "save", isNew ? "Save expense" : "Save changes", Ui.STYLE_PRIMARY, v -> save());
        LinearLayout.LayoutParams saveP = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveP.topMargin = Ui.dp(ctx, 14);
        content.addView(saveBtn, saveP);

        if (!isNew) {
            LinearLayout deleteBtn = Ui.button(ctx, "delete", "Delete expense", Ui.STYLE_DANGER, v -> confirmDelete());
            LinearLayout.LayoutParams dp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dp.topMargin = Ui.dp(ctx, 10);
            content.addView(deleteBtn, dp);
        }

        LinearLayout footer = Ui.row(ctx);
        footer.setGravity(Gravity.CENTER);
        footer.addView(Ui.icon(ctx, "lock", 15, Theme.P.onSurfaceVariant));
        TextView foot = Ui.text(ctx, "Everything is stored only on this device", 12, Theme.P.onSurfaceVariant, Theme.regular());
        LinearLayout.LayoutParams fp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fp.leftMargin = Ui.dp(ctx, 6);
        footer.addView(foot, fp);
        LinearLayout.LayoutParams footerP = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerP.topMargin = Ui.dp(ctx, 18);
        content.addView(footer, footerP);

        return page;
    }

    private String currencyLabel(String code) {
        Money.Currency c = Money.info(code);
        return c.code + " \u2014 " + c.name;
    }

    private LinearLayout clickableBox(MainActivity ctx, TextView valueView, String iconName, View.OnClickListener onClick) {
        LinearLayout box = Ui.row(ctx);
        box.setBackground(Ui.clickableStroke(ctx, Theme.P.highest, 14, Theme.P.outlineVariant, 1));
        box.setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 0), Ui.dp(ctx, 8), Ui.dp(ctx, 0));
        box.setMinimumHeight(Ui.dp(ctx, 50));
        valueView.setSingleLine(true);
        valueView.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(valueView, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(Ui.icon(ctx, iconName, 22, Theme.P.onSurfaceVariant));
        box.setOnClickListener(onClick);
        return box;
    }

    private boolean busy() {
        return photoBusy || ocrRunning;
    }

    // ----------------------------------------------------------- status / busy

    private void setStatus(String text, int color, boolean spinner) {
        statusText = text == null ? "" : text;
        statusColor = color;
        statusSpinner = spinner;
        refreshStatusRow();
    }

    private void refreshStatusRow() {
        if (ocrStatus == null || ocrSpinner == null) return;
        ocrStatus.setText(statusText);
        ocrStatus.setTextColor(statusColor);
        boolean showSpinner = statusSpinner || busy();
        ocrSpinner.setVisibility(showSpinner ? View.VISIBLE : View.GONE);
        boolean hasContent = showSpinner || !statusText.isEmpty();
        ((View) ocrStatus.getParent()).setVisibility(hasContent ? View.VISIBLE : View.GONE);
        if (scanButtons != null) {
            scanButtons.setAlpha(busy() ? 0.55f : 1f);
        }
    }

    // ----------------------------------------------------------- receipt photo

    void onPhotoLoading() {
        photoBusy = true;
        setStatus("Preparing photo\u2026", Theme.P.onSurfaceVariant, true);
    }

    void onPhotoError(String message) {
        photoBusy = false;
        setStatus(message, Theme.P.error, false);
        act.toast(message);
    }

    void onPhotoDecoded(Bitmap bitmap, boolean runOcr) {
        photoBusy = false;
        pendingBitmap = bitmap;
        receiptRemoved = false;
        updateReceiptPreview();
        if (runOcr) {
            startOcr();
        } else {
            setStatus("Photo attached. Tap Camera again for a sharper picture, or fill in the fields manually.", Theme.P.onSurfaceVariant, false);
        }
    }

    private void removePhoto() {
        pendingBitmap = null;
        receiptRemoved = true;
        ocrSeq++;
        ocrRunning = false;
        updateReceiptPreview();
        setStatus("Receipt photo removed.", Theme.P.onSurfaceVariant, false);
    }

    private void updateReceiptPreview() {
        if (receiptBox == null || receiptPreview == null) return;
        Bitmap shown = null;
        if (pendingBitmap != null) {
            shown = pendingBitmap;
        } else if (existingReceipt != null && !receiptRemoved) {
            shown = ImageLoader.loadThumbnail(new File(act.receiptsDir(), existingReceipt), 600);
        }
        if (shown != null) {
            receiptPreview.setImageBitmap(shown);
            receiptBox.setVisibility(View.VISIBLE);
        } else {
            receiptPreview.setImageDrawable(null);
            receiptBox.setVisibility(View.GONE);
        }
    }

    private void startOcr() {
        if (pendingBitmap == null || ocrRunning) return;
        ocrRunning = true;
        final int seq = ++ocrSeq;
        final Bitmap bmp = pendingBitmap;
        setStatus("Reading receipt\u2026", Theme.P.onSurfaceVariant, true);
        final MainActivity ctx = act;
        new Thread(() -> {
            final OcrEngine.Result result = OcrEngine.recognize(ctx, bmp);
            OcrParser.OcrFields fields = null;
            if (result.error == null && result.text != null && !result.text.trim().isEmpty()) {
                try {
                    fields = OcrParser.parse(result.text, ctx.db.getBaseCurrency(), Dates.now());
                } catch (Throwable ignored) {
                    fields = null;
                }
            }
            final OcrParser.OcrFields parsed = fields;
            ctx.runOnUiThread(() -> {
                if (seq != ocrSeq || rootView == null) return;
                ocrRunning = false;
                applyOcr(result, parsed);
            });
        }, "receipt-ocr").start();
    }

    private void applyOcr(OcrEngine.Result result, OcrParser.OcrFields fields) {
        if (result.error != null) {
            setStatus("Automatic reading isn't available on this device (" + result.error + "). The photo is attached \u2014 fill in the fields manually.", Theme.P.error, false);
            return;
        }
        if (fields == null) {
            setStatus("Scanned the photo, but couldn't read the text. Fill in the fields manually.", Theme.P.onSurfaceVariant, false);
            return;
        }
        boolean any = false;
        if (fields.merchant != null && !fields.merchant.isEmpty()) {
            merchantInput.setText(fields.merchant);
            any = true;
        }
        if (fields.purchaseDate != null) {
            selectedDate = fields.purchaseDate;
            dateValue.setText(Dates.formatShortDate(selectedDate));
            any = true;
        }
        if (fields.currency != null && Money.isSupported(fields.currency)) {
            selectedCurrency = fields.currency;
            currencyValue.setText(currencyLabel(selectedCurrency));
        }
        if (fields.total != null) {
            totalInput.setText(fields.total);
            any = true;
        }
        if (fields.tax != null) {
            taxInput.setText(fields.tax);
            taxIncludedBox.setChecked(fields.taxIncluded);
            any = true;
        } else {
            taxIncludedBox.setChecked(false);
        }
        if (!categoryTouched) {
            String merchant = fields.merchant != null ? fields.merchant : merchantInput.getText().toString();
            Category suggested = act.db.suggestCategory(merchant);
            if (suggested != null) selectedCategoryId = suggested.id;
            rebuildCategoryChips();
        }
        ocrApplied = true;
        updateFx();
        if (any) {
            String conf = result.confidence > 0 ? " \u00B7 " + Math.max(0, Math.min(100, result.confidence)) + "% confidence" : "";
            setStatus("Receipt scanned" + conf + " \u2014 review the fields below.", Theme.P.success, false);
        } else {
            setStatus("Scanned the photo, but couldn't find the details. Fill in the fields manually.", Theme.P.onSurfaceVariant, false);
        }
    }

    // ----------------------------------------------------------- pickers

    private void pickDate() {
        Calendar c = Dates.parseISO(selectedDate);
        if (c == null) c = Dates.now();
        DatePickerDialog dialog = new DatePickerDialog(act, (view, year, month, dayOfMonth) -> {
            String iso = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
            if (Dates.isValidISODate(iso)) {
                selectedDate = iso;
                dateValue.setText(Dates.formatShortDate(iso));
            }
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        dialog.show();
    }

    private void pickCurrency() {
        final List<String> codes = Money.codes();
        final String[] labels = Money.labels();
        int checked = codes.indexOf(selectedCurrency);
        if (checked < 0) checked = 0;
        new AlertDialog.Builder(act)
                .setTitle("Currency")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    selectedCurrency = codes.get(which);
                    currencyValue.setText(currencyLabel(selectedCurrency));
                    if (selectedCurrency.equals(act.db.getBaseCurrency())) fxInput.setText("");
                    updateFx();
                    d.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void rebuildCategoryChips() {
        if (categoryFlow == null) return;
        final MainActivity ctx = act;
        categoryFlow.removeAllViews();
        for (final Category c : act.db.categories()) {
            final boolean selected = selectedCategoryId != null && selectedCategoryId == c.id;
            int color = Theme.chart(c.color);
            ChipView chip = new ChipView(ctx, c.icon, c.name, selected, true, selected ? 0 : color, v -> {
                if (selectedCategoryId != null && selectedCategoryId == c.id) selectedCategoryId = null;
                else selectedCategoryId = c.id;
                categoryTouched = true;
                rebuildCategoryChips();
            });
            FlowLayout.LayoutParams lp = new FlowLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chip.setLayoutParams(lp);
            categoryFlow.addView(chip);
        }
    }

    private void rebuildPaymentChips() {
        if (paymentFlow == null) return;
        final MainActivity ctx = act;
        paymentFlow.removeAllViews();
        for (int i = 0; i < PAY_VALUES.length; i++) {
            final String value = PAY_VALUES[i];
            boolean selected = value == null ? selectedPayment == null : value.equals(selectedPayment);
            ChipView chip = new ChipView(ctx, PAY_ICONS[i], PAY_LABELS[i], selected, true, 0, v -> {
                selectedPayment = value;
                rebuildPaymentChips();
            });
            chip.setLayoutParams(new FlowLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            paymentFlow.addView(chip);
        }
    }

    private void updateFx() {
        if (fxSection == null || fxInput == null || fxPreview == null) return;
        String base = act.db.getBaseCurrency();
        boolean foreign = !selectedCurrency.equals(base);
        fxSection.setVisibility(foreign ? View.VISIBLE : View.GONE);
        if (!foreign) return;
        fxLabel.setText("Exchange rate (1 " + selectedCurrency + " = ? " + base + ")");
        String rateText = fxInput.getText().toString().trim();
        if (rateText.isEmpty()) {
            fxPreview.setTextColor(Theme.P.onSurfaceVariant);
            fxPreview.setText("Without a rate this expense is saved as not converted and left out of " + base + " totals.");
            return;
        }
        try {
            Double rate = Money.parseRate(rateText);
            long total = Money.parse(totalInput.getText().toString(), selectedCurrency);
            Long converted = rate == null ? null : Money.convertToBaseMinor(total, selectedCurrency, base, rate);
            if (converted == null) throw new Money.ParseException("Enter a positive exchange rate.");
            fxPreview.setTextColor(Theme.P.onSurfaceVariant);
            fxPreview.setText("\u2248 " + Money.formatMoney(converted, base) + " in " + base);
        } catch (Money.ParseException e) {
            fxPreview.setTextColor(Theme.P.error);
            fxPreview.setText(e.getMessage());
        }
    }

    // ----------------------------------------------------------- save / delete

    private void fail(String message, View field) {
        formError.setText(message);
        formError.setVisibility(View.VISIBLE);
        act.toast(message);
        if (field != null) field.requestFocus();
    }

    private void save() {
        formError.setVisibility(View.GONE);
        String merchant = merchantInput.getText().toString().trim();
        if (merchant.isEmpty()) {
            fail("Merchant name is required.", merchantInput);
            return;
        }
        if (merchant.length() > 120) {
            fail("Merchant name is too long.", merchantInput);
            return;
        }
        if (selectedDate == null || !Dates.isValidISODate(selectedDate)) {
            fail("Choose a valid date.", null);
            return;
        }
        if (!Money.isSupported(selectedCurrency)) {
            fail("Unsupported currency code.", null);
            return;
        }
        long totalMinor;
        try {
            totalMinor = Money.parse(totalInput.getText().toString(), selectedCurrency);
        } catch (Money.ParseException e) {
            fail(e.getMessage(), totalInput);
            return;
        }
        if (Math.abs(totalMinor) > Money.MAX_AMOUNT_MINOR) {
            fail("Amount is too large.", totalInput);
            return;
        }
        Long taxMinor = null;
        String taxText = taxInput.getText().toString().trim();
        if (!taxText.isEmpty()) {
            try {
                taxMinor = Money.parse(taxText, selectedCurrency);
            } catch (Money.ParseException e) {
                fail(e.getMessage(), taxInput);
                return;
            }
            if (Math.abs(taxMinor) > Money.MAX_AMOUNT_MINOR) {
                fail("Tax amount is too large.", taxInput);
                return;
            }
            if (Math.abs(taxMinor) > Math.abs(totalMinor)) {
                fail("Tax cannot be larger than the total.", taxInput);
                return;
            }
            if (taxMinor != 0 && totalMinor != 0 && Long.signum(taxMinor) != Long.signum(totalMinor)) {
                fail("Tax must have the same sign as the total (negative for refunds).", taxInput);
                return;
            }
        }
        String base = act.db.getBaseCurrency();
        Double fxRate = null;
        if (!selectedCurrency.equals(base)) {
            try {
                fxRate = Money.parseRate(fxInput.getText().toString());
            } catch (Money.ParseException e) {
                fail(e.getMessage(), fxInput);
                return;
            }
        }
        String notes = notesInput.getText().toString().trim();
        if (notes.length() > 1000) {
            fail("Notes are too long.", notesInput);
            return;
        }
        if (notes.isEmpty()) notes = null;

        Expense e = isNew ? new Expense() : existing;
        e.id = expenseKey;
        e.merchant = merchant;
        e.purchaseDate = selectedDate;
        e.totalMinor = totalMinor;
        e.taxMinor = taxMinor;
        e.taxIncluded = taxMinor != null && taxIncludedBox.isChecked();
        e.currency = selectedCurrency;
        e.fxRate = fxRate;
        e.categoryId = selectedCategoryId;
        e.paymentMethod = selectedPayment;
        e.notes = notes;
        if (isNew) e.source = ocrApplied ? "ocr" : "manual";

        // Receipt image: save a new photo, keep the old one, or remove it.
        String receipt = receiptRemoved ? null : (pendingBitmap != null ? null : existingReceipt);
        if (pendingBitmap != null) {
            String fileName = expenseKey + ".jpg";
            File outFile = new File(act.receiptsDir(), fileName);
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                if (!pendingBitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos)) {
                    throw new IOException("The image could not be encoded.");
                }
            } catch (Exception ex) {
                fail("Could not save the receipt image: " + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()), null);
                return;
            }
            receipt = fileName;
        }
        e.receiptPath = receipt;

        try {
            if (isNew) act.db.insertExpense(e);
            else act.db.updateExpense(e);
        } catch (Exception ex) {
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            if (message.contains("Could not convert")) {
                fail("Could not convert the amount with the given exchange rate.", fxInput);
            } else {
                fail("Could not save the expense: " + message, null);
            }
            return;
        }
        if (existingReceipt != null && !existingReceipt.equals(receipt)) {
            act.deleteReceiptFile(existingReceipt);
        }
        act.toast("Expense saved");
        act.finishEditor();
    }

    private void confirmDelete() {
        if (isNew || existing == null) return;
        new AlertDialog.Builder(act)
                .setTitle("Delete this expense?")
                .setMessage("This removes the expense and its receipt image from this device. This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> {
                    act.db.deleteExpense(existing.id);
                    act.deleteReceiptFile(existing.receiptPath);
                    act.toast("Expense deleted");
                    act.finishEditor();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
