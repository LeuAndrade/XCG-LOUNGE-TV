#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"/..
if [ ! -f build/client.jar ];then ./build.sh;fi
cd tools
if [ -d jdk/bin ];then export PATH="$PWD/jdk/bin:$PATH";fi
mkdir -p robot pics screens
[ -f json.jar ]||curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o json.jar
javac -cp json.jar -d . ../src/tv/aurora/{Net,Store,Languages}.java ../tests/PublicApi.java
java -cp .:json.jar tv.aurora.PublicApi
curl -fsSL https://play.xbox.com/pt-br/products/BT5P2X999VH2/fortnite -o detail
if ! grep -q '"Channel"' detail;then curl -fsSL https://play.xbox.com/pt-br/products/BT5P2X999VH2 -o detail;fi
python3 ../tests/pics.py
cd robot
python3 ../../tests/deps.py
[ -f robojunit.jar ]||curl -fsSL https://repo.maven.apache.org/maven2/org/robolectric/junit/4.14.1/junit-4.14.1.jar -o robojunit.jar
f=android-all-instrumented-14-robolectric-10818077-i7.jar
[ -f "$f" ]||mv android-all-instrumented.jar "$f"
f=android-all-instrumented-15-robolectric-12650502-i7.jar
[ -f "$f" ]||curl -fsSL "https://repo.maven.apache.org/maven2/org/robolectric/android-all-instrumented/15-robolectric-12650502-i7/$f" -o "$f"
cp=".:../../assets:../../build/client.jar:../rtc/classes.jar:../qr.jar:*"
javac -cp "../android-35/android.jar:$cp" -d . ../../tests/ScreenTest.java ../../tests/ProtocolTest.java
java -Xmx1300m -Drobolectric.offline=true -Drobolectric.dependency.dir="$PWD" -cp "$cp" org.junit.runner.JUnitCore tv.aurora.ScreenTest tv.aurora.ProtocolTest
