#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK directory}"
: "${JAVA_HOME:?Set JAVA_HOME to JDK 17 or newer}"
export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"
bt="${ANDROID_BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.1}"
jar="${ANDROID_JAR:-$ANDROID_HOME/platforms/android-35/android.jar}"
work="${BUILD_DIR:-$PWD/build}"
out="${OUT_DIR:-$PWD/dist}"
key="${BTC_KEYSTORE:-$work/dev-signing.p12}"
alias="${BTC_KEY_ALIAS:-btcticker}"
mkdir -p "$work/gen" "$work/classes" "$work/dex" "$work/tests" "$out"
if [ ! -f "$key" ]; then
  if [ -n "${BTC_KEYSTORE:-}" ]; then printf '%s\n' 'BTC_KEYSTORE does not exist.' >&2; exit 1; fi
  keytool -genkeypair -storetype PKCS12 -keystore "$key" -storepass android -keypass android \
    -alias "$alias" -keyalg RSA -keysize 3072 -validity 3650 -dname 'CN=BTC v Stroke, O=Personal Android App' >/dev/null
fi
"$bt/aapt2" compile --dir res -o "$work/res.zip"
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml --java "$work/gen" -o "$work/resources.apk" "$work/res.zip"
find src "$work/gen" -name '*.java' -print > "$work/java-sources.txt"
javac --release 8 -encoding UTF-8 -classpath "$jar" -d "$work/classes" @"$work/java-sources.txt"
javac --release 8 -encoding UTF-8 -d "$work/tests" src/ru/btcticker/Quote.java tests/QuoteTest.java
java -cp "$work/tests" ru.btcticker.QuoteTest
find "$work/classes" -name '*.class' -print > "$work/dex-sources.txt"
"$bt/d8" --min-api 26 --lib "$jar" --output "$work/dex" @"$work/dex-sources.txt"
cp "$work/resources.apk" "$work/un-aligned.apk"
(cd "$work/dex"; zip -q -0 "$work/un-aligned.apk" classes.dex)
"$bt/zipalign" -f -p 4 "$work/un-aligned.apk" "$work/aligned.apk"
"$bt/apksigner" sign --ks "$key" --ks-key-alias "$alias" --ks-pass "${BTC_KS_PASS:-pass:android}" \
  --key-pass "${BTC_KEY_PASS:-pass:android}" --v4-signing-enabled false --out "$out/BTC-Ticker.apk" "$work/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$out/BTC-Ticker.apk"
"$bt/zipalign" -c -p 4 "$out/BTC-Ticker.apk"
"$bt/aapt2" dump badging "$out/BTC-Ticker.apk" | grep -E "^(package:|sdkVersion|targetSdkVersion|uses-permission:|launchable-activity:)"
(cd "$out"; sha256sum BTC-Ticker.apk > BTC-Ticker.sha256)
