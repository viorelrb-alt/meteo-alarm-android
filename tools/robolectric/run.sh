#!/bin/sh
# Draws a screen of the app on a PC with Robolectric and writes PNGs (see README.md).
# usage: ./run.sh OUT WIDTH HEIGHT DENSITY TEXTSCALE DARK   e.g. ./run.sh /tmp/a 1080 2340 2.75 1 false
# (run from tools/robolectric after ./build.sh in the repo root, with `mvn dependency:copy-dependencies -DoutputDirectory=lib` done once)
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
javac -nowarn -cp "$CP" -d t_out test/ro/meteoalarm/android/ShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dq="${Q:-}" -Dout=$1 -Dw=$2 -Dh=$3 -Ddens=$4 -Dts=$5 -Ddark=$6 -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.ShotTest 2>&1 | grep -v "Picked up" | grep -i "fail\|exception\|error\|OK ("
