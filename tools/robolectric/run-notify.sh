#!/bin/sh
# v3.028.02: a warning is notified once, also when the town's point moves. Run ./build.sh first.
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out test/ro/meteoalarm/android/NotifyTwiceTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.NotifyTwiceTest 2>&1 | grep -v "Picked up" | grep -E -A10 "^CHECK|^OK|xception|ailure"
