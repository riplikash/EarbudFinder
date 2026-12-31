#!/usr/bin/env bash
set -euo pipefail
# Build without external Gradle dependencies using Android SDK tools and a JDK >=17.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
PLATFORM="${ANDROID_PLATFORM_JAR:-$SDK/platforms/android-35/android.jar}"
TOOLS="${ANDROID_BUILD_TOOLS:-$SDK/build-tools/35.0.0}"
OUT="${APK_BUILD_DIR:-$ROOT/app/build/manual}"
mkdir -p "$OUT" "$OUT/generated" "$OUT/classes" "$OUT/dex" "$OUT/test"
javac -d "$OUT/test" app/src/main/java/com/riplikash/earbudfinder/Signal.java tests/SignalTest.java
java -cp "$OUT/test" SignalTest
# AGP supplies the package normally; the standalone link step needs it in the manifest.
sed 's/<manifest /<manifest package="com.riplikash.earbudfinder" /' app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
"$TOOLS/aapt2" compile --dir app/src/main/res -o "$OUT/resources.zip"
"$TOOLS/aapt2" link -I "$PLATFORM" --manifest "$OUT/AndroidManifest.xml" \
  --min-sdk-version 28 --target-sdk-version 35 --version-name 0.1.0 --version-code 1 \
  --java "$OUT/generated" -o "$OUT/unsigned.apk" "$OUT/resources.zip"
find app/src/main/java "$OUT/generated" -name '*.java' -print0 | xargs -0 javac --release 17 -classpath "$PLATFORM" -d "$OUT/classes"
jar cf "$OUT/classes.jar" -C "$OUT/classes" .
"$TOOLS/d8" --min-api 28 --lib "$PLATFORM" --output "$OUT/dex" "$OUT/classes.jar"
(cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes*.dex)
"$TOOLS/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
# Use a local development key only, not checked into git. Reuse it for future device updates.
KEY="${EARBUD_DEV_KEY:-$HOME/.android/earbudfinder-dev.jks}"
mkdir -p "$(dirname "$KEY")"
if [ ! -f "$KEY" ]; then
 keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias earbudfinder-dev -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=EarbudFinder Development"
fi
"$TOOLS/apksigner" sign --ks "$KEY" --ks-pass pass:android --key-pass pass:android --ks-key-alias earbudfinder-dev --out "$OUT/EarbudFinder-0.1.0.apk" "$OUT/aligned.apk"
"$TOOLS/apksigner" verify --verbose "$OUT/EarbudFinder-0.1.0.apk"
"$TOOLS/aapt2" dump badging "$OUT/EarbudFinder-0.1.0.apk" | head -45
