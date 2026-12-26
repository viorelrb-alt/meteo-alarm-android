#!/bin/sh
# v2.349: About and "Sources and licences" of the real MainActivity. usage: ./run-sources.sh OUT WIDTH HEIGHT TEXTSCALE DARK [LANG]
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out test/ro/meteoalarm/android/SourcesShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dw=$2 -Dh=$3 -Dts=$4 -Ddark=$5 -Dlang=${6:-ro} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.SourcesShotTest 2>&1 | grep -v "Picked up" | grep -i -A8 "fail\|exception\|error\|OK \|pages "
