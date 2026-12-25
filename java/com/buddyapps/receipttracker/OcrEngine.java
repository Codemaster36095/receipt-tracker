package com.buddyapps.receipttracker;

import android.content.Context;
import android.graphics.Bitmap;

import com.googlecode.tesseract.android.TessBaseAPI;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** On-device OCR using the bundled Tesseract engine (tess-two) and eng traineddata. */
class OcrEngine {
    static class Result {
        String text;
        int confidence;
        String error;
    }

    /** Runs OCR synchronously; call from a background thread. Never throws. */
    static synchronized Result recognize(Context ctx, Bitmap bitmap) {
        Result r = new Result();
        TessBaseAPI api = null;
        try {
            File trained = prepareTrainedData(ctx);
            api = new TessBaseAPI();
            boolean ok = api.init(ctx.getFilesDir().getAbsolutePath(), "eng");
            if (!ok) {
                r.error = "The OCR engine could not start.";
                return r;
            }
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
            api.setImage(bitmap);
            r.text = api.getUTF8Text();
            r.confidence = api.meanConfidence();
            return r;
        } catch (Throwable t) {
            r.error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
            return r;
        } finally {
            if (api != null) {
                try {
                    api.end();
                } catch (Throwable ignored) {
                    // Native cleanup failed; nothing else to do.
                }
            }
        }
    }

    private static File prepareTrainedData(Context ctx) throws Exception {
        File dir = new File(ctx.getFilesDir(), "tessdata");
        if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Cannot create the tessdata folder.");
        File trained = new File(dir, "eng.traineddata");
        if (trained.exists() && trained.length() > 1_000_000L) return trained;
        File tmp = new File(dir, "eng.traineddata.tmp");
        try (InputStream in = ctx.getAssets().open("tessdata/eng.traineddata");
             OutputStream out = new FileOutputStream(tmp)) {
            byte[] buffer = new byte[1 << 16];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        }
        if (!tmp.renameTo(trained)) throw new IllegalStateException("Cannot store the OCR language data.");
        return trained;
    }
}
