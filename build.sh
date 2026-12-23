#!/usr/bin/env bash
# Builds the LSPosed module APK with a JDK 17+ and the Android SDK tools. No Gradle.
#   ./build.sh            dist/NotifDock.apk, signed with the local development key
#   ./build.sh --test     also run tests/RulesTest.java first
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd -P)
SDK=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}}
TOOLS=${BUILD_TOOLS:-$(command ls -d "$SDK"/build-tools/* | sort -V | tail -n 1)}
ANDROID_JAR=${ANDROID_JAR:-$(command ls -d "$SDK"/platforms/android-*/android.jar | sort -V | tail -n 1)}
APP=$HERE/app/src/main
SRC=$APP/java/io/github/dipsysu/notifdock
API=$HERE/.build/deps/api-82.jar
API_SHA256=f48c635f1c7469fdec0e00ad2ea0b7a6b2f5b55065784a35b7ca3a84615e8e25
KEY=${XDG_DATA_HOME:-$HOME/.local/share}/x9p-ksu-modules/signing/development.p12
OUT=$HERE/dist/NotifDock.apk
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
sha256() { shasum -a 256 "$1" | cut -d ' ' -f 1; }
fail() { echo "$1" >&2; exit 1; }

VERSION=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$APP/AndroidManifest.xml")
grep -q "VERSION = \"$VERSION\"" "$SRC/Contract.java" || fail "Contract.VERSION does not match versionName $VERSION."
[ -f "$KEY" ] || fail "Development key not found: $KEY"
mkdir -p "$(dirname "$API")" "$HERE/dist" "$WORK/classes" "$WORK/dex" "$WORK/gen" "$WORK/test"

if [ "${1:-}" = "--test" ]; then
    javac --release 17 -proc:none -encoding UTF-8 -d "$WORK/test" \
        "$SRC/Contract.java" "$SRC/Rules.java" "$HERE/tests/RulesTest.java"
    java -cp "$WORK/test" io.github.dipsysu.notifdock.RulesTest
fi

# This JAR is only on the compiler classpath. LSPosed provides its implementation.
if [ ! -f "$API" ]; then
    curl -fsSL --max-time 60 -o "$WORK/api.jar" https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar
    cp "$WORK/api.jar" "$API"
fi
[ "$(sha256 "$API")" = "$API_SHA256" ] || fail "Unexpected Xposed 82 JAR at $API"

"$TOOLS/aapt2" compile --dir "$APP/res" -o "$WORK/res.zip"
"$TOOLS/aapt2" link -o "$WORK/module.apk" -I "$ANDROID_JAR" --manifest "$APP/AndroidManifest.xml" \
    -A "$APP/assets" --java "$WORK/gen" "$WORK/res.zip"
find "$APP/java" "$WORK/gen" -name '*.java' > "$WORK/sources.txt"
javac --release 17 -proc:none -encoding UTF-8 -Xlint:-options -classpath "$ANDROID_JAR:$API" \
    -d "$WORK/classes" @"$WORK/sources.txt"
jar --create --file "$WORK/module.jar" --no-manifest -C "$WORK/classes" .
"$TOOLS/d8" --release --min-api 33 --lib "$ANDROID_JAR" --classpath "$API" --output "$WORK/dex" "$WORK/module.jar"

TYPES=$("$TOOLS/dexdump" "$WORK/dex/classes.dex" | grep 'Class descriptor')
ENTRY=$(tr -d '[:space:]' < "$APP/assets/xposed_init" | tr . /)
grep -q "L$ENTRY;" <<< "$TYPES" || fail "Missing Xposed entry in DEX."
if grep -q 'Lde/robv/android/xposed/' <<< "$TYPES"; then fail "Xposed API bundled by mistake."; fi

jar --update --file "$WORK/module.apk" --no-compress -C "$WORK/dex" classes.dex
"$TOOLS/zipalign" -f 4 "$WORK/module.apk" "$WORK/aligned.apk"
"$TOOLS/apksigner" sign --ks "$KEY" --ks-key-alias x9p-dev --ks-pass pass:android \
    --v4-signing-enabled false --out "$OUT" "$WORK/aligned.apk"
"$TOOLS/apksigner" verify "$OUT"
echo "Version: $VERSION"
echo "APK: $OUT"
echo "SHA256: $(sha256 "$OUT")"
