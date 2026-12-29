#!/bin/sh
cd "$(dirname "$0")"
REPO=../..
CPL="$(ls lib/*.jar | tr '\n' ':')"
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/ShapeSheetTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java --add-opens java.base/java.io=ALL-UNNAMED -Dfile.encoding=UTF-8 -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.ShapeSheetTest 2>&1 | grep -A8 "^OK \|xception\|ailure"
