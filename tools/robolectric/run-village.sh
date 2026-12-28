#!/bin/sh
# v3.026.01: a village apart from its town keeps its name (widget that follows the position). Needs ./build.sh first.
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/VillageFollowTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java --add-opens java.base/java.io=ALL-UNNAMED -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.VillageFollowTest 2>&1 | grep -v "Picked up" | grep -E -A10 "^CHECK|^LOG|^OK|xception|ailure|rror"
