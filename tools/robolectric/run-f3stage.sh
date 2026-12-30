#!/bin/sh
# v3.030.01: the stage in the list vs "Today", the header at large text. usage: ./run-f3stage.sh OUT TEXTSCALE DARK [tablet|small|land] [language]
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/ShadowPdf.java $T/TodayShotTest.java $T/F3StageShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java --add-opens java.base/java.io=ALL-UNNAMED -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -D${4:-phone}=true -Dlang=${5:-ro} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.F3StageShotTest 2>&1 | grep -v "Picked up" | grep -A14 "DBG\|OK \|xception\|ailure\|rror"
