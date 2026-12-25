# Receipt Tracker

A smart, **completely offline** receipt & expense tracker for Android. One small native app, no account, no cloud, no server — and no internet permission.

Snap or pick a photo of a receipt; the bundled OCR engine reads the merchant, date, total and tax on the device, guesses a category, and saves the expense to a local SQLite database.

## Features

- **Receipt scanning, fully on-device**: bundled Tesseract OCR (`tess-two`) + English training data in the APK; photos never leave the phone.
- **Smart parsing**: merchant, purchase date, total, tax, and keyword-based category suggestion (with merchant→category rules learned from your edits).
- **Monthly dashboard**: total spent in your base currency, month-over-month comparison, category breakdown.
- **Expenses list**: search by merchant/category, filter by month, category and source; edit or delete any entry.
- **Manual entry & refunds**: add expenses without a receipt; negative amounts supported for refunds; zero-decimal and 3-decimal currencies handled with integer minor units.
- **Multi-currency**: each expense keeps its own currency; expenses in other currencies are converted to the base currency with a saved exchange-rate snapshot.
- **Exports**: CSV (RFC 4180, BOM, formula-injection safe) and PDF reports of the filtered list, saved to `Downloads/Receipt Tracker/`.
- **Material 3 UI** in light/dark/system theme, built directly on the Android framework (no AndroidX, no Kotlin, no Gradle).
- **Privacy by design**: no `INTERNET` permission, `allowBackup=false`, all data lives in the app's private storage.

## Install

Grab the latest APK from the [Releases](../../releases) page and install it (allow "Install unknown apps" for your file manager/browser if asked). Minimum Android 8.0 (API 26). Supports `arm64-v8a` and `armeabi-v7a`.

## Build from source

Requirements (all in `PATH`): Android SDK build-tools (`aapt2`, `d8`, `apksigner`, `zipalign`), `javac` (JDK 17), `python3`, and `android.jar` from API 36 at `$ANDROID_SDK/android-36/android.jar` (or set `SDK_JAR`).

```bash
bash build.sh          # -> build/app.apk (signed)
```

Signing uses a keystore at `~/.buddy/keys/apps.jks`; the script creates one on first run if missing (edit the `KEYDIR` variable in `build.sh` to use your own).

The build pipeline is deliberately tiny: `aapt2` compiles and links resources → `javac --release 8` → `d8` (with `libs/tess-two.jar`) → a Python script zips `classes.dex` and the native OCR libraries → `apksigner` signs it (v2 + v3 schemes).

## Project layout

```
AndroidManifest.xml            single-activity manifest (no INTERNET permission)
app.properties                 versionCode / versionName / minSdk
build.sh                       the whole build pipeline
java/com/buddyapps/receipttracker/
  MainActivity.java            shell, navigation, camera/gallery, exports
  HomeScreen.java              monthly dashboard
  ExpensesScreen.java          searchable/filterable list + export actions
  EditorScreen.java            add/edit screen with OCR flow
  SettingsScreen.java          theme, base currency, data management
  Db.java                      SQLiteOpenHelper, schema, queries, seed data
  Models.java, Money.java, Dates.java, Ids.java, SeedCategories.java
  OcrEngine.java               Tesseract wrapper (tess-two)
  OcrParser.java               receipt text -> merchant/date/total/tax/category
  ImageLoader.java             EXIF-aware downscaling of receipt photos
  Exporter.java                CSV + PDF generation
  Theme.java, Ui.java          Material 3 palette, fonts, view factories
  CrashGuard.java              last-resort crash reporter with copyable trace
libs/tess-two.jar              Tesseract/Leptonica Java bindings
jni/<abi>/*.so                 native OCR libraries (arm64-v8a, armeabi-v7a)
assets/tessdata/eng.traineddata  English OCR model
assets/fonts/                  Roboto variable font + Material Icons font
res/                           launcher icons, theme, app name
```

## How scanning works

1. You take a photo (via the system camera, saved through MediaStore) or pick one from the gallery.
2. `ImageLoader` downscales it to at most 2000 px and applies the EXIF rotation.
3. On a background thread, `OcrEngine` copies `eng.traineddata` into the app's files directory on first use and runs Tesseract.
4. `OcrParser` extracts the merchant (first non-numeric lines), a date (several common formats), the total (preferring lines labelled Total / Amount Due / Grand Total), tax, and a category from keyword rules — and asks you to review before saving.

No network calls are made or even possible.

## Third-party components

- [tess-two](https://github.com/rmtheis/tess-two) — Apache License 2.0
- [Tesseract OCR](https://github.com/tesseract-ocr/tesseract) 3.05 and [Leptonica](http://leptonica.org/) — Apache License 2.0 / BSD-2-Clause
- Tesseract English traineddata (`tessdata` 3.04.00) — Apache License 2.0
- Roboto and Material Icons fonts — Apache License 2.0

## License

[Apache License 2.0](LICENSE)
