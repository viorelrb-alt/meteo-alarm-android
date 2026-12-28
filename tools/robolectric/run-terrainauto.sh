#!/bin/sh
# v3.023.03: the relief comes by itself (needs internet). usage: ./run-terrainauto.sh
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/TerrainAutoTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java --add-opens java.base/java.io=ALL-UNNAMED -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.TerrainAutoTest 2>&1 | grep -v "Picked up"
