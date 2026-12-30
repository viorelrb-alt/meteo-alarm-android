#!/bin/sh
# v3.030: Fermier 3.0, faza 3. usage: ./run-f3full.sh OUT TEXTSCALE DARK [tablet|small|land] [language]
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/ShadowPdf.java $T/TodayShotTest.java $T/F3FullShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java --add-opens java.base/java.io=ALL-UNNAMED -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -D${4:-phone}=true -Dlang=${5:-ro} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.F3FullShotTest 2>&1 | grep -v "Picked up" | grep -A14 "OK \|xception\|ailure\|rror"
