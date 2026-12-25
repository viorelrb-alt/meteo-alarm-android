#!/bin/sh
# v2.340: draws NavPanel screens. usage: ./run-nav.sh OUTPREFIX "WxHxDENSxTEXTSCALExDARK,..." [screens]
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
javac -nowarn -cp "$CP" -d t_out test/ro/meteoalarm/android/NavShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dcfg=$2 ${3:+-Dscreens=$3} ${TILES:+-Dtiles=$TILES} ${APPLANG:+-Dlang=$APPLANG} ${ON:+-Don=true} ${BLD:+-Dbld=$BLD} ${TAKE:+-Dtake=true} ${PTS:+-Dpts=$PTS} ${STREETS:+-Dstreets=$STREETS} ${LA:+-Dla=$LA} ${LO:+-Dlo=$LO} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.NavShotTest 2>&1 | grep -v "Picked up" | head -60
