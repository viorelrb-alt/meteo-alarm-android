#!/bin/sh
# v2.344: makes assets/share_ro.jpg and share_en.jpg, the picture sent with "Send the app": three screens of the
# app drawn with Robolectric with sample data (weather and warnings, parcels, the emergency map with a trail).
# usage (after ./build.sh in the repo root): tools/robolectric/share-picture.sh WORKDIR
# WORKDIR/tiles: terrarium relief tiles z10 named 10_X_Y.png round 45.36, 22.90; WORKDIR/forecast.json: an Open-Meteo
# answer whose hours start today. Needs python3 with Pillow.
set -e
W=$(cd "$1" && pwd)
cd "$(dirname "$0")"
mkdir -p stub_out t_out "$W/out"
CPL="$(ls lib/*.jar | tr '\n' ':')"
[ -z "$(ls -A stub_out)" ] && javac -nowarn -cp "$CPL" -d stub_out $(find stub -name '*.java')
CP="../../build/classes:t_out:stub_out:$CPL"
javac -nowarn -cp "$CP" -d t_out test/ro/meteoalarm/android/ShareShotTest.java test/ro/meteoalarm/android/PromoShotTest.java
APK=$(ls ../../build/MeteoAlarmAndroid-v*.apk | grep -v direct | head -1)
for L in ro en; do
	java -Dapk=$APK -Dlang=$L -Drobolectric.offline=true -Drobolectric.dependency.dir=lib -Dout="$W/out/$L" -Dforecast="$W/forecast.json" -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.PromoShotTest
	TILES="$W/tiles" APPLANG=$L ./run-nav.sh "$W/out/$L" "1080x2340x3.0x1x0" trail
	python3 -I share-picture.py $L "$W/out/$L" "$W/out/$L"-trail-*.png ../../assets/share_$L.jpg
done
