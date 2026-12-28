#!/bin/sh
# every language: texts cut or wrapped on the new screens (small phone). usage: ./fit.sh TEXTSCALE lang...
cd "$(dirname "$0")"
CP="../../build/classes:t_out:stub_out:$(ls lib/*.jar | tr '\n' ':')"
APK=$(ls ../../build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
TS=$1; shift
for l in "$@"; do
	mkdir -p /tmp/fit/$l
	timeout 900 java -Xmx1500m -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 --add-opens java.base/java.io=ALL-UNNAMED -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dfit=true -Dout=/tmp/fit/$l/s -Dts=$TS -Ddark=false -Dsmall=true -Dlang=$l -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.PlotShotTest > /tmp/fit/$l.log 2>&1
	echo "$l $(grep -c '^FIT' /tmp/fit/$l.log) $(grep -E -m1 '^OK|Tests run|Error|Exception' /tmp/fit/$l.log | cut -c1-150)"
done
