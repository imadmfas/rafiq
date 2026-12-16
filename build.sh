#!/usr/bin/env bash
# Builds the APK without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# Needs ANDROID_HOME (platform android-34, build-tools 35.0.0) and a JDK.
# Signing: KEYSTORE, KS_PASS, KEY_ALIAS (defaults to a throwaway debug key).
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:?set ANDROID_HOME}"
BT="$SDK/build-tools/35.0.0"; JAR="$SDK/platforms/android-34/android.jar"
rm -rf out && mkdir -p out/res out/gen out/classes out/dex
"$BT/aapt2" compile --dir res -o out/res/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java out/gen -o out/base.apk out/res/res.zip
javac -nowarn -Xlint:-options --release 8 -classpath "$JAR" -d out/classes $(find src out/gen -name '*.java')
"$BT/d8" --release --min-api 21 --lib "$JAR" --output out/dex $(find out/classes -name '*.class')
(cd out/dex && zip -q -j ../base.apk classes.dex)
"$BT/zipalign" -f 4 out/base.apk out/aligned.apk
KEYSTORE="${KEYSTORE:-out/debug.jks}"; KS_PASS="${KS_PASS:-android}"; KEY_ALIAS="${KEY_ALIAS:-rafiq}"
[ -f "$KEYSTORE" ] || keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KS_PASS" \
  -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Rafiq debug" >/dev/null 2>&1
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --ks-key-alias "$KEY_ALIAS" \
  --v1-signing-enabled true --v2-signing-enabled true --out out/rafiq.apk out/aligned.apk
"$BT/apksigner" verify out/rafiq.apk && ls -la out/rafiq.apk
