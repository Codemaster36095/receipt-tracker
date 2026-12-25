package com.buddyapps.receipttracker;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Standalone Receipt Tracker: a single-activity app with everything on the
 * device (SQLite storage, bundled OCR engine, CSV/PDF export). No server.
 */
public class MainActivity extends Activity {
    static final int TAB_HOME = 0;
    static final int TAB_EXPENSES = 1;
    static final int TAB_SETTINGS = 2;
    static final int ROUTE_EDITOR = 3;

    private static final int REQ_GALLERY = 4101;
    private static final int REQ_CAMERA = 4102;
    private static final int REQ_CAMERA_THUMB = 4103;

    static class Route {
        final int type;
        final String arg;

        Route(int type, String arg) {
            this.type = type;
            this.arg = arg;
        }
    }

    Db db;
    private FrameLayout root;
    private FrameLayout contentHost;
    private LinearLayout bottomNav;
    private LinearLayout[] navItems;
    private TextView[] navIcons;
    private TextView[] navLabels;

    private final ArrayDeque<Route> stack = new ArrayDeque<>();
    HomeScreen homeScreen;
    ExpensesScreen expensesScreen;
    SettingsScreen settingsScreen;
    EditorScreen editorScreen;

    private Uri cameraOutputUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashGuard.install(this);
        try {
            startApp(savedInstanceState);
        } catch (Throwable t) {
            CrashGuard.report(this, "The app hit an error while opening", t);
            return;
        }
        String prior = getSharedPreferences(CrashGuard.PREFS, MODE_PRIVATE).getString(CrashGuard.KEY, null);
        if (prior != null && !prior.isEmpty()) {
            CrashGuard.show(this, "The previous launch crashed", prior);
        }
    }

    private void startApp(Bundle savedInstanceState) {
        Theme.init(this);
        db = Db.get(this);

        root = new FrameLayout(this);
        root.setBackgroundColor(Theme.P.surface);
        applyEdgeToEdgeInsets(root);

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);

        contentHost = new FrameLayout(this);
        shell.addView(contentHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bottomNav = buildBottomNav();
        shell.addView(bottomNav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(shell, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        // Must run after setContentView: before that the decor view does not exist
        // yet and getInsetsController() throws on some Android 11-13 builds.
        configureWindow();

        homeScreen = new HomeScreen(this);
        expensesScreen = new ExpensesScreen(this);
        settingsScreen = new SettingsScreen(this);

        if (savedInstanceState != null) {
            int count = savedInstanceState.getInt("routeCount", 0);
            for (int i = 0; i < count; i++) {
                stack.addLast(new Route(savedInstanceState.getInt("routeType" + i), savedInstanceState.getString("routeArg" + i)));
            }
        }
        if (stack.isEmpty()) stack.addLast(new Route(TAB_HOME, null));
        render();
    }

    // ------------------------------------------------------------- window / insets

    private void configureWindow() {
        Window window = getWindow();
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        window.setStatusBarColor(0x00000000);
        window.setNavigationBarColor(0x00000000);
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = null;
            try {
                controller = window.getInsetsController();
            } catch (Throwable ignored) {
                // Some Android 11-13 builds throw if the decor view is not ready.
            }
            if (controller != null) {
                int appearance = 0;
                if (!Theme.dark) {
                    appearance = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                }
                controller.setSystemBarsAppearance(appearance, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
            if (!Theme.dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            window.getDecorView().setSystemUiVisibility(flags);
        }
    }

    private void applyEdgeToEdgeInsets(final View view) {
        if (Build.VERSION.SDK_INT < 30) return;
        view.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    // ------------------------------------------------------------- bottom nav

    private LinearLayout buildBottomNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Theme.P.container);
        nav.setElevation(Ui.dp(this, 3));
        nav.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        navItems = new LinearLayout[4];
        navIcons = new TextView[4];
        navLabels = new TextView[4];

        String[] icons = {"home", "receipt_long", "add", "settings"};
        String[] labels = {"Home", "Expenses", "Add", "Settings"};

        for (int i = 0; i < 4; i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(Ui.dp(this, 2), Ui.dp(this, 4), Ui.dp(this, 2), Ui.dp(this, 4));
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription(labels[i]);

            TextView icon = Ui.icon(this, icons[i], 22, Theme.P.onSurfaceVariant);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 30));
            item.addView(icon, ip);

            TextView label = Ui.text(this, labels[i], 11, Theme.P.onSurfaceVariant, Theme.medium());
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 3);
            item.addView(label, lp);

            item.setOnClickListener(v -> {
                if (index == 2) openEditor(null);
                else showTab(index == 0 ? TAB_HOME : (index == 1 ? TAB_EXPENSES : TAB_SETTINGS));
            });

            nav.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            navItems[i] = item;
            navIcons[i] = icon;
            navLabels[i] = label;
        }
        return nav;
    }

    private void updateNavSelection(int routeType) {
        int selectedIndex = routeType == TAB_HOME ? 0 : (routeType == TAB_EXPENSES ? 1 : (routeType == TAB_SETTINGS ? 3 : -1));
        for (int i = 0; i < 4; i++) {
            boolean selected = i == selectedIndex;
            boolean add = i == 2;
            if (add) {
                navIcons[i].setBackground(Ui.round(this, Theme.P.primary, 15));
                navIcons[i].setTextColor(Theme.P.onPrimary);
                navLabels[i].setTextColor(Theme.P.primary);
                continue;
            }
            if (selected) {
                navIcons[i].setBackground(Ui.round(this, Theme.P.secondaryContainer, 15));
                navIcons[i].setTextColor(Theme.P.onSecondaryContainer);
                navLabels[i].setTextColor(Theme.P.onSurface);
                navLabels[i].setTypeface(Theme.bold());
            } else {
                navIcons[i].setBackgroundColor(0x00000000);
                navIcons[i].setTextColor(Theme.P.onSurfaceVariant);
                navLabels[i].setTextColor(Theme.P.onSurfaceVariant);
                navLabels[i].setTypeface(Theme.medium());
            }
        }
    }

    // ------------------------------------------------------------- navigation

    void render() {
        try {
            renderInternal();
        } catch (Throwable t) {
            CrashGuard.report(this, "The app hit an error while drawing a screen", t);
        }
    }

    private void renderInternal() {
        Route top = stack.peekLast();
        if (top == null) return;
        boolean showNav = top.type != ROUTE_EDITOR;
        bottomNav.setVisibility(showNav ? View.VISIBLE : View.GONE);
        View view;
        switch (top.type) {
            case TAB_EXPENSES:
                view = expensesScreen.build();
                break;
            case TAB_SETTINGS:
                view = settingsScreen.build();
                break;
            case ROUTE_EDITOR:
                if (editorScreen == null) editorScreen = new EditorScreen(this, top.arg);
                view = editorScreen.getView();
                break;
            case TAB_HOME:
            default:
                view = homeScreen.build();
                break;
        }
        contentHost.removeAllViews();
        contentHost.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        updateNavSelection(top.type);
    }

    void showTab(int tab) {
        stack.clear();
        stack.addLast(new Route(tab, null));
        render();
    }

    void openEditor(String expenseId) {
        stack.addLast(new Route(ROUTE_EDITOR, expenseId));
        render();
    }

    void openExpensesWithQuery(String query) {
        stack.clear();
        expensesScreen.resetForQuery(query);
        stack.addLast(new Route(TAB_EXPENSES, null));
        render();
    }

    void openExpensesForMonth(String month) {
        stack.clear();
        expensesScreen.resetForMonth(month);
        stack.addLast(new Route(TAB_EXPENSES, null));
        render();
    }

    /** Leave the editor after saving or deleting; the previous tab is rebuilt with fresh data. */
    void finishEditor() {
        if (stack.size() > 1 && stack.peekLast().type == ROUTE_EDITOR) stack.pollLast();
        editorScreen = null;
        render();
    }

    void goBack() {
        Route top = stack.peekLast();
        if (top == null) {
            finish();
            return;
        }
        if (top.type == ROUTE_EDITOR) {
            editorScreen = null;
        }
        if (stack.size() > 1) {
            stack.pollLast();
            render();
        } else if (top.type != TAB_HOME) {
            showTab(TAB_HOME);
        } else {
            finish();
        }
    }

    @Override
    public void onBackPressed() {
        goBack();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        List<Route> routes = new ArrayList<>(stack);
        outState.putInt("routeCount", routes.size());
        for (int i = 0; i < routes.size(); i++) {
            outState.putInt("routeType" + i, routes.get(i).type);
            outState.putString("routeArg" + i, routes.get(i).arg);
        }
    }

    /** Recreate the activity after a theme change, staying on the settings tab. */
    void recreateOnSettings() {
        showTab(TAB_SETTINGS);
        recreate();
    }

    // ------------------------------------------------------------- helpers

    void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    File receiptsDir() {
        File dir = new File(getFilesDir(), "receipts");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    void deleteReceiptFile(String name) {
        if (name == null) return;
        File f = new File(receiptsDir(), name);
        if (f.exists()) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    void deleteAllReceiptFiles() {
        File[] files = receiptsDir().listFiles();
        if (files == null) return;
        for (File f : files) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    // ------------------------------------------------------------- photo picking

    void pickFromGallery() {
        cameraOutputUri = null;
        Intent gallery = new Intent(Intent.ACTION_GET_CONTENT);
        gallery.addCategory(Intent.CATEGORY_OPENABLE);
        gallery.setType("image/*");
        try {
            startActivityForResult(Intent.createChooser(gallery, "Choose a receipt photo"), REQ_GALLERY);
        } catch (ActivityNotFoundException e) {
            toast("No gallery app is available to pick a photo.");
        }
    }

    void pickFromCamera() {
        cameraOutputUri = null;
        Intent camera = createCameraIntent();
        if (camera == null) {
            Intent fallback = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if (fallback.resolveActivity(getPackageManager()) == null) {
                toast("No camera app is available on this device.");
                return;
            }
            try {
                startActivityForResult(fallback, REQ_CAMERA_THUMB);
            } catch (ActivityNotFoundException e) {
                toast("No camera app is available on this device.");
            }
            return;
        }
        try {
            startActivityForResult(camera, REQ_CAMERA);
        } catch (ActivityNotFoundException e) {
            cleanupCameraOutput(null);
            toast("No camera app is available on this device.");
        }
    }

    private Intent createCameraIntent() {
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, "receipt-" + System.currentTimeMillis() + ".jpg");
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= 29) {
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Receipt Tracker");
            }
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) return null;

            Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            camera.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            camera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            camera.setClipData(ClipData.newRawUri("receipt", uri));
            if (camera.resolveActivity(getPackageManager()) == null) {
                try {
                    getContentResolver().delete(uri, null, null);
                } catch (Exception ignored) {
                    // Nothing to clean up.
                }
                return null;
            }
            cameraOutputUri = uri;
            return camera;
        } catch (Exception e) {
            cameraOutputUri = null;
            return null;
        }
    }

    private void cleanupCameraOutput(Uri keep) {
        Uri uri = cameraOutputUri;
        cameraOutputUri = null;
        if (uri != null && !uri.equals(keep)) {
            try {
                getContentResolver().delete(uri, null, null);
            } catch (Exception ignored) {
                // The capture may already have been removed.
            }
        }
    }

    private boolean hasContent(Uri uri) {
        if (uri == null) return false;
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            return in != null && in.read() != -1;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_CAMERA_THUMB) {
            if (resultCode == RESULT_OK && data != null && data.getExtras() != null && editorScreen != null) {
                Object bmp = data.getExtras().get("data");
                if (bmp instanceof Bitmap) {
                    editorScreen.onPhotoDecoded((Bitmap) bmp, false);
                }
            }
            return;
        }
        if (requestCode != REQ_GALLERY && requestCode != REQ_CAMERA) {
            super.onActivityResult(requestCode, resultCode, data);
            return;
        }
        Uri picked = null;
        if (resultCode == RESULT_OK) {
            if (requestCode == REQ_GALLERY) {
                picked = data == null ? null : data.getData();
            } else if (cameraOutputUri != null && hasContent(cameraOutputUri)) {
                picked = cameraOutputUri;
            }
        }
        final Uri uri = picked;
        final int code = requestCode;
        final EditorScreen editor = editorScreen;
        if (uri == null || editor == null) {
            if (code == REQ_CAMERA) cleanupCameraOutput(null);
            return;
        }
        editor.onPhotoLoading();
        final Uri toDecode = uri;
        new Thread(() -> {
            Bitmap bitmap = null;
            String error = null;
            try {
                bitmap = ImageLoader.load(this, toDecode);
            } catch (Throwable t) {
                error = t.getMessage() == null ? "The photo could not be opened." : t.getMessage();
            }
            final Bitmap resultBitmap = bitmap;
            final String resultError = error;
            runOnUiThread(() -> {
                if (code == REQ_CAMERA) cleanupCameraOutput(null);
                if (isFinishing() || editorScreen != editor) return;
                if (resultBitmap == null) editor.onPhotoError(resultError == null ? "The photo could not be opened." : resultError);
                else editor.onPhotoDecoded(resultBitmap, true);
            });
        }, "receipt-decode").start();
    }

    // ------------------------------------------------------------- exports

    /** Build the export off the main thread, then save it into Downloads/Receipt Tracker. */
    void exportAsync(final boolean pdf, final List<Expense> items, final String baseCurrency,
                     final String description, final Long totalBaseMinor, final int unconvertedCount) {
        toast(pdf ? "Preparing PDF…" : "Preparing CSV…");
        new Thread(() -> {
            try {
                final byte[] data;
                final String baseName = pdf ? "receipts-report" : "receipts";
                final String mime = pdf ? "application/pdf" : "text/csv";
                final String ext = pdf ? "pdf" : "csv";
                if (pdf) {
                    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                    Exporter.writePdf(out, items, baseCurrency, description, totalBaseMinor, unconvertedCount);
                    data = out.toByteArray();
                } else {
                    data = Exporter.csvBytes(items, baseCurrency);
                }
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    saveExport(baseName, mime, ext, data);
                });
            } catch (Throwable t) {
                final String message = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
                runOnUiThread(() -> toast("Could not create the export: " + message));
            }
        }, "receipt-export").start();
    }

    private void saveExport(String baseName, String mime, String ext, byte[] data) {
        String fileName = baseName + "-" + new SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(new Date()) + "." + ext;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                v.put(MediaStore.Downloads.MIME_TYPE, mime);
                v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Receipt Tracker");
                v.put(MediaStore.Downloads.IS_PENDING, 1);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri == null) throw new IOException("Could not create the file in Downloads.");
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new IOException("Could not open the exported file.");
                    out.write(data);
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.Downloads.IS_PENDING, 0);
                getContentResolver().update(uri, done, null, null);
                showExportDialog(fileName, uri, mime);
            } else {
                File dir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Receipt Tracker");
                if (!dir.exists() && !dir.mkdirs()) throw new IOException("Could not create the export folder.");
                File f = new File(dir, fileName);
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(data);
                }
                toast("Saved to " + f.getAbsolutePath());
            }
        } catch (Exception e) {
            toast("Could not save the export: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    private void showExportDialog(String fileName, final Uri uri, final String mime) {
        new AlertDialog.Builder(this)
                .setTitle("Export ready")
                .setMessage("Saved to Downloads/Receipt Tracker/" + fileName)
                .setPositiveButton("Open", (d, w) -> openExported(uri, mime, false))
                .setNeutralButton("Share", (d, w) -> openExported(uri, mime, true))
                .setNegativeButton("Done", null)
                .show();
    }

    private void openExported(Uri uri, String mime, boolean share) {
        try {
            Intent intent;
            if (share) {
                intent = new Intent(Intent.ACTION_SEND);
                intent.setType(mime);
                intent.putExtra(Intent.EXTRA_STREAM, uri);
            } else {
                intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(uri, mime);
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            toast(share ? "No app is available to share this file." : "No app is available to open this file.");
        }
    }
}
