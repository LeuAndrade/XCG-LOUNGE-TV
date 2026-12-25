#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
T="${T:-$PWD/tools}"
mkdir -p "$T"
if [ -x "$T/jdk/bin/javac" ]; then export JAVA_HOME="$T/jdk"; export PATH="$JAVA_HOME/bin:$PATH"; fi
B=${BUILD_TOOLS:-$T/android-15}
A=${ANDROID_JAR:-$T/android-35/android.jar}
if [ ! -f "$A" ];then curl -fLsS https://dl.google.com/android/repository/platform-35_r02.zip -o "$T/p.zip"; unzip -qo "$T/p.zip" '*/android.jar' -d "$T";fi
if [ ! -x "$B/aapt2" ];then curl -fLsS https://dl.google.com/android/repository/build-tools_r35_linux.zip -o "$T/b.zip"; unzip -qo "$T/b.zip" -d "$T";fi
[ -f "$T/rtc.aar" ] || curl -fLsS https://repo.maven.apache.org/maven2/io/github/webrtc-sdk/android/125.6422.07/android-125.6422.07.aar -o "$T/rtc.aar"
[ -f "$T/qr.jar" ] || curl -fLsS https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar -o "$T/qr.jar"
unzip -qo "$T/rtc.aar" -d "$T/rtc"
rm -rf build
mkdir -p build/classes build/lib
"$B/aapt2" compile --dir res -o build/res.zip
"$B/aapt2" link -I "$A" --manifest AndroidManifest.xml -A assets -o build/base.apk build/res.zip
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$B/core-lambda-stubs.jar:$A" -cp "$T/rtc/classes.jar:$T/qr.jar" -d build/classes $(find src -name '*.java')
jar cf build/client.jar -C build/classes .
"$B/d8" --lib "$A" --min-api 26 --output build build/client.jar "$T/rtc/classes.jar" "$T/qr.jar"
cp -r "$T/rtc/jni/"* build/lib/
(cd build && zip -q -r base.apk classes*.dex lib)
"$B/zipalign" -f -P 16 4 build/base.apk build/aligned.apk
K=${SIGNING_KEY:-"$T/xcg-lounge.jks"}
export KEY_PASS=${KEY_PASS:-android}
[ -f "$K" ] || keytool -genkeypair -keystore "$K" -storepass:env KEY_PASS -keypass:env KEY_PASS -alias aurora -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=XCG-Lounge TV Test'
"$B/apksigner" sign --ks "$K" --ks-pass env:KEY_PASS --out build/XCG-Lounge-TV-0.6.0.apk build/aligned.apk
"$B/apksigner" verify --verbose build/XCG-Lounge-TV-0.6.0.apk
