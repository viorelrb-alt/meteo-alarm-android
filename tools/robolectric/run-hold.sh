#!/bin/sh
# v3.032.04: a long press lifts a card, "Done", the head of the Settings, Back on Trial date. usage: ./run-hold.sh OUT TEXTSCALE DARK [short side px] [long side px]
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/HoldShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
java -Dw=${4:-1080} -Dh=${5:-2340} --add-opens java.base/java.io=ALL-UNNAMED -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.HoldShotTest 2>&1 | grep -v "Picked up" | grep -A14 "^HOLD\|^OK \|xception\|ailure\|rror"
