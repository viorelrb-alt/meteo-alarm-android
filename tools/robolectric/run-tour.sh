#!/bin/sh
# v3.030.06: the (?) tours of the windows. usage: ./run-tour.sh OUT TEXTSCALE DARK [tablet|small|land] [only,names]
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/TourShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java --add-opens java.base/java.io=ALL-UNNAMED -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -D${4:-phone}=true -Donly=${5:-} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.TourShotTest 2>&1 | grep -v "Picked up" | grep "DBG\|COVER\|TALL\|TOUR\|^OK\|xception\|ailure\|rror\|AssertionError\|at ro.meteoalarm" | head -300
