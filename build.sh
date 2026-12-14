#!/bin/bash
# Reproducible APK build: aapt2 -> javac -> d8 -> zipalign -> apksigner.
set -euo pipefail
export PATH="$HOME/jdk/bin:$PATH"
SDK="$HOME/android-sdk"
BT="$SDK/build-tools/android-14"
PLATFORM="$SDK/platforms/android-34/android.jar"
P="/tmp/colton4"
OUT="$P/build"
NAME="${1:-unsigned}"

VNAME=$(grep -oP 'VERSION_NAME = "\K[^"]+' "$P/src/com/colton/wifimeter/AppInfo.java")
VCODE=$(grep -oP 'VERSION_CODE = \K[0-9]+' "$P/src/com/colton/wifimeter/AppInfo.java")
echo "building COLTON $VNAME ($VCODE)"

rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/classes" "$OUT/dex" "$OUT/gen"

"$BT/aapt2" compile --dir "$P/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/base.apk" \
  -I "$PLATFORM" \
  --manifest "$P/AndroidManifest.xml" \
  -R "$OUT/res.zip" \
  -A "$P/assets" \
  --java "$OUT/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code "$VCODE" \
  --version-name "$VNAME" \
  --auto-add-overlay

find "$P/src" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
set +e
javac -encoding UTF-8 -nowarn -source 8 -target 8 -bootclasspath "$PLATFORM" -d "$OUT/classes" @"$OUT/sources.txt" 2> "$OUT/javac.log"
JRC=$?
set -e
grep -v "bootstrap class path" "$OUT/javac.log" || true
if [ $JRC -ne 0 ]; then echo "javac failed ($JRC)"; exit 1; fi

find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$BT/d8" --release --min-api 26 --lib "$PLATFORM" --output "$OUT/dex" @"$OUT/classes.txt"

cp "$OUT/base.apk" "$OUT/$NAME-unsigned.apk"
(cd "$OUT/dex" && zip -q "$OUT/$NAME-unsigned.apk" classes.dex)
"$BT/zipalign" -p -f 4 "$OUT/$NAME-unsigned.apk" "$OUT/$NAME-aligned.apk"
echo "built $OUT/$NAME-aligned.apk"
