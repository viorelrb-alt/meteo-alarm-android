#!/bin/sh
# v2.358: the parcel alerts' switches in Settings. usage: ./run-alerts-shot.sh OUT WxHxTEXTSCALExDARK [language]
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -sourcepath test -d t_out $T/FarmAlertsShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dcfg=$2 -Dlang=${3:-ro} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.FarmAlertsShotTest 2>&1 | grep -v "Picked up" | grep -A12 "DBG\|^OK\|xception\|ailure"
