#!/bin/sh
# v2.357: the Statistics PDF with the treatment register. usage: ./run-register.sh OUT [language]
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/TodayShotTest.java $T/ShadowPdf.java $T/RegisterShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dlang=${2:-de} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.RegisterShotTest 2>&1 | grep -v "Picked up" | grep -A15 "DBG\|^OK\|xception\|ailure"
