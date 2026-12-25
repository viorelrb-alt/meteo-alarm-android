#!/bin/sh
# v2.347: draws a parcel's page, the treatment form and the harvest sheet. usage: ./run-crop.sh OUT WIDTH HEIGHT TEXTSCALE DARK
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
javac -nowarn -cp "$CP" -d t_out test/ro/meteoalarm/android/CropShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dw=$2 -Dh=$3 -Dts=$4 -Ddark=$5 ${APPLANG:+-Dlang=$APPLANG} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.CropShotTest 2>&1 | grep -v "Picked up" | grep -i -A6 "fail\|exception\|error\|OK ("
