#!/bin/sh
# v2.352: the tutorial. usage: ./run-tour.sh OUT TEXTSCALE DARK [tablet|small]
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out test/ro/meteoalarm/android/CropShotTest.java test/ro/meteoalarm/android/TodayShotTest.java test/ro/meteoalarm/android/TourShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -D${4:-phone}=true -Dparcel=${PARCEL:-false} -Dmode=${MODE:-} -Dland=${LAND:-false} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.TourShotTest 2>&1 | grep -v "Picked up" | grep -i -A8 " | \|fail\|exception\|error\|OK \|DBG"
