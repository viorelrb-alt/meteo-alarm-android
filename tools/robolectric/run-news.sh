#!/bin/sh
# v3.029: "What's new" and the update window, short and with "Details". usage: SIZES=a54,small,tablet APPLANG=ro ./run-news.sh OUT TEXTSCALE DARK
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -n "$NOBUILD" ] || [ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
[ -n "$NOBUILD" ] || javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out test/ro/meteoalarm/android/NewsShotTest.java test/ro/meteoalarm/android/FitAudit.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Xmx3g -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -Dsizes=${SIZES:-a54} -Dshots=${SHOTS:-true} -Dfit=${FIT:-false} -Dpress=${PRESS:-true} -Dlang=${APPLANG:-ro} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.NewsShotTest 2>&1 | grep -v "Picked up" | grep -A12 "DBG\|OK news\|xception\|^FIT\|^OK\|FAIL"
