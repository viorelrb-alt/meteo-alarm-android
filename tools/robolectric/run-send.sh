#!/bin/sh
# v3.030.03: what "Send a copy" hands to the other app, opened and compared, in every language. usage: ./run-send.sh
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out test/ro/meteoalarm/android/ExportSendTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java --add-opens java.base/java.io=ALL-UNNAMED -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.ExportSendTest 2>&1 | grep -v "Picked up" | grep -A14 " OK \|^OK\|xception\|ailure\|rror"
