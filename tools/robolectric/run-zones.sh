#!/bin/sh
# v3.022: the ZONE lines of the Log, the Help text and "What's new". usage: ./run-zones.sh OUT CFG(WxHxTEXTSCALExDARK,...)
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/ShadowPdf.java $T/TodayShotTest.java $T/ShareShotTest.java $T/ZoneLogTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java --add-opens java.base/java.io=ALL-UNNAMED -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dcfg=$2 -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.ZoneLogTest 2>&1 | grep -v "Picked up" | grep -E -A10 "^CHECK|^LOG|^OK|xception|ailure|rror"
