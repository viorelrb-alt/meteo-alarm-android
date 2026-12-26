#!/bin/sh
# v2.351: compiles core/ and runs the checks of the farmer's rules (no Android needed).
cd "$(dirname "$0")/../.."
OUT=${TMPDIR:-/tmp}/disease-check
mkdir -p "$OUT"
javac -nowarn -encoding UTF-8 -d "$OUT" $(find src/ro/meteoalarm/android/core -name '*.java') tools/check/DiseaseCheck.java tools/check/ReserveCheck.java 2>&1 | grep -v "^Note:"
java -cp "$OUT" DiseaseCheck && java -cp "$OUT" ReserveCheck
