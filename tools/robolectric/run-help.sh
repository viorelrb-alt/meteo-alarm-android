#!/bin/sh
# v2.353: the (?) button and its help on every Farmer page. usage: MODES=plist,list SIZES=a54,small,tablet ./run-help.sh OUT TEXTSCALE DARK
# TURN=true: the phone is turned in the middle of each tour instead.
# FORECAST=an Open-Meteo answer (for the main screen: MODES town, parcel, mstats)
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/TodayShotTest.java $T/HelpShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Xmx3g -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -Dmodes=${MODES:-plist} -Dsizes=${SIZES:-a54} -Dshots=${SHOTS:-true} -Dturn=${TURN:-false} -Dlang=${APPLANG:-ro} -Dforecast=$FORECAST -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.HelpShotTest 2>&1 | grep -v "Picked up" | grep -A8 "DBG\|OK help\|xception"
