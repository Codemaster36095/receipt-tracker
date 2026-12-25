#!/bin/bash
# Build the standalone Receipt Tracker APK (plain Java + Android framework,
# plus the bundled tess-two OCR jar and its native libraries).
#   ./build.sh            -> build/app.apk
set -euo pipefail
P=$(cd "$(dirname "$0")" && pwd)
SDK_JAR=${SDK_JAR:-$HOME/android-sdk/android-36/android.jar}
KEYDIR=$HOME/.buddy/keys
OUT=$P/build

prop() { [ -f "$P/app.properties" ] && sed -n "s/^$1=//p" "$P/app.properties" | head -1 || true; }
VCODE=$(prop versionCode); VCODE=${VCODE:-1}
VNAME=$(prop versionName); VNAME=${VNAME:-1.0}
MINSDK=$(prop minSdk); MINSDK=${MINSDK:-26}

[ -f "$SDK_JAR" ] || { echo "android.jar missing at $SDK_JAR" >&2; exit 1; }
for t in javac d8 aapt2 apksigner keytool python3; do
  command -v $t >/dev/null || { echo "$t missing. Run setup-toolchain.sh first." >&2; exit 1; }
done

rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "1/5 Resources + assets"
RES=()
if [ -d "$P/res" ] && [ -n "$(ls -A "$P/res")" ]; then
  aapt2 compile --dir "$P/res" -o "$OUT/res.zip"
  RES=("$OUT/res.zip")
fi
ASSETS=()
[ -d "$P/assets" ] && ASSETS=(-A "$P/assets")
aapt2 link -I "$SDK_JAR" --manifest "$P/AndroidManifest.xml" \
  --min-sdk-version "$MINSDK" --target-sdk-version 36 \
  --version-code "$VCODE" --version-name "$VNAME" \
  "${ASSETS[@]}" --java "$OUT/gen" -o "$OUT/base.apk" "${RES[@]}"

echo "2/5 Java"
EXTRA_CP=""
LIBS_JAR=""
if [ -f "$P/libs/tess-two.jar" ]; then
  EXTRA_CP=":$P/libs/tess-two.jar"
  LIBS_JAR="$P/libs/tess-two.jar"
fi
javac --release 8 -classpath "$SDK_JAR$EXTRA_CP" -Xlint:-options -encoding UTF-8 -nowarn \
  -d "$OUT/classes" $(find "$P/java" "$OUT/gen" -name '*.java')

echo "3/5 Dex"
d8 --release --min-api "$MINSDK" --lib "$SDK_JAR" --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class') $LIBS_JAR

echo "4/5 Package"
python3 - "$P" "$OUT/base.apk" "$OUT/dex/classes.dex" "$OUT/aligned.apk" <<'EOF'
import os, sys, zipfile
proj, src, dex, dst = sys.argv[1:]
with zipfile.ZipFile(src) as zin, zipfile.ZipFile(dst, "w") as zout:
    entries = [(i, zin.read(i.filename)) for i in zin.infolist()]
    for info, data in entries:
        out = zipfile.ZipInfo(info.filename, date_time=info.date_time)
        out.compress_type = info.compress_type
        out.external_attr = info.external_attr
        if out.compress_type == zipfile.ZIP_STORED:  # align stored data (resources.arsc) to 4 bytes
            start = zout.fp.tell() + 30 + len(out.filename.encode())
            out.extra = b"\0" * ((-start) % 4)
        zout.writestr(out, data)
    dexinfo = zipfile.ZipInfo("classes.dex")
    dexinfo.compress_type = zipfile.ZIP_DEFLATED
    zout.writestr(dexinfo, open(dex, "rb").read())
    jni = os.path.join(proj, "jni")
    if os.path.isdir(jni):
        for abi in sorted(os.listdir(jni)):
            d = os.path.join(jni, abi)
            if not os.path.isdir(d):
                continue
            for name in sorted(os.listdir(d)):
                if not name.endswith(".so"):
                    continue
                info = zipfile.ZipInfo("lib/%s/%s" % (abi, name))
                info.compress_type = zipfile.ZIP_DEFLATED
                info.external_attr = 0o100644 << 16
                zout.writestr(info, open(os.path.join(d, name), "rb").read())
EOF

echo "5/5 Sign"
if [ ! -f "$KEYDIR/apps.jks" ]; then
  mkdir -p "$KEYDIR"; chmod 700 "$KEYDIR"
  head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 24 > "$KEYDIR/password"
  chmod 600 "$KEYDIR/password"
  keytool -genkeypair -keystore "$KEYDIR/apps.jks" -alias apps -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$(cat "$KEYDIR/password")" -keypass "$(cat "$KEYDIR/password")" -dname "CN=Buddy apps" >/dev/null 2>&1
fi
apksigner sign --ks "$KEYDIR/apps.jks" --ks-key-alias apps --ks-pass "file:$KEYDIR/password" \
  --out "$OUT/app.apk" "$OUT/aligned.apk"
apksigner verify "$OUT/app.apk"
rm -f "$OUT/aligned.apk"
ls -la "$OUT/app.apk"
echo "Built $OUT/app.apk"
