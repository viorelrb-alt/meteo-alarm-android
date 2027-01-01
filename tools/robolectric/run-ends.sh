#!/bin/sh
# v3.040.03: the end of every page and window that scrolls (HelpShotTest.endPage): the last row whole, nothing under the (?) or the
# robot's button, no empty strip. usage: FORECAST=fc.json [SIZES=a54,small,tablet] [LIST=true: only tell, do not fail] ./run-ends.sh OUT TEXTSCALE DARK
cd "$(dirname "$0")"
REPO=${REPO:-../..}
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/TodayShotTest.java $T/HelpShotTest.java $T/FitAudit.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Xmx3g -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -Dendpage=true -Dendlist=${LIST:-false} -Dmodes=${MODES:-stats,plist,pedit,split,f3today,f3plist,places,select,widget,mstats} -Dsizes=${SIZES:-a54} -Dshots=${SHOTS:-true} -Dforecast=$FORECAST -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.HelpShotTest 2>&1 | grep -v "Picked up" | grep -A8 "DBG\|OK help\|xception"
