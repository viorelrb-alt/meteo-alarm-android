#!/bin/sh
# v2.340: runs the GPS walk simulations of Trail and TrailReturn on a PC (not part of the app).
set -e
cd "$(dirname "$0")/../.."
OUT=${OUT:-/tmp/trailsim}
rm -rf "$OUT" && mkdir -p "$OUT"
javac -nowarn -encoding UTF-8 -d "$OUT" src/ro/meteoalarm/android/core/Trail.java src/ro/meteoalarm/android/core/TrailReturn.java \
	src/ro/meteoalarm/android/core/NavRoute.java src/ro/meteoalarm/android/core/Tr.java tools/sim/TrailSim.java
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT" TrailSim
