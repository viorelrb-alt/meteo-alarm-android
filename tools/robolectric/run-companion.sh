#!/bin/sh
# v3.031: the farmer's companion. usage: ./run-companion.sh OUT TEXTSCALE DARK [phone|tablet|small|land] [f3|f2] [language]
# THEMES=1: only the robot's phone in the six themes, light and dark, with its contrasts (v3.032.05)
# ANIM=1: with the animations on, only the flight of the robot, the drag, the typing and the turning (v3.032)
cd "$(dirname "$0")"
REPO=../..
mkdir -p stub_out t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="$REPO/build/classes:t_out:stub_out:$CPL"
T=test/ro/meteoalarm/android
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out $T/CropShotTest.java $T/ShadowPdf.java $T/TodayShotTest.java $T/CompanionShotTest.java 2>&1 | grep -v "Picked\|Note:"
APK=$(ls $REPO/build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
F3=true; [ "$5" = "f2" ] && F3=false
SIZE=${4:-phone}
LAND=false; [ "$SIZE" = "land" ] && LAND=true
SMALL=false; [ "$SIZE" = "small" ] && SMALL=true
TAB=false; [ "$SIZE" = "tablet" ] && TAB=true
java --add-opens java.base/java.io=ALL-UNNAMED -Dapk=$APK -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout=$1 -Dts=$2 -Ddark=$3 -Df3=$F3 -Dland=$LAND -Dsmall=$SMALL -Dtablet=$TAB $([ -z "$ANIM" ] && echo -Dcompanion.nowave=1) -Dfly=${ANIM:+true} -Dthemes=${THEMES:+true} -Dlang=${6:-ro} -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.CompanionShotTest 2>&1 | grep -v "Picked up" | grep "COMPANION\|OK \|xception\|ailure\|rror\|at ro.meteoalarm" | head -2000
