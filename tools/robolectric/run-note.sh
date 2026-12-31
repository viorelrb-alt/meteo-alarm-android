#!/bin/sh
# v3.032.03: the small notes and their 4 second bubble. usage: ./run-note.sh OUT TEXTSCALE DARK
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$REPO/build/classes:${RES_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}:$CP" -d t_out $T/CropShotTest.java $T/NoteBubbleTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.NoteBubbleTest 2>&1 | grep -v "Picked up" | grep -v "^ERROR: .*jar$" | grep -A8 "OK (\|Exception\|Failure\|rror:\|NOTE"
