#!/bin/sh
# v3.040: Fermier 3.0, faza 4: the count in the field. usage: ./run-count.sh OUT TEXTSCALE DARK [tablet|small|land] [language]
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/ShadowPdf.java $T/TodayShotTest.java $T/CountShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java --add-opens java.base/java.io=ALL-UNNAMED -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -D${4:-phone}=true -Dland=${LAND:-false} -Dlang=${5:-ro} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.CountShotTest 2>&1 | grep -v "Picked up" | grep -A14 "DBG\|OK \|xception\|ailure\|rror"
