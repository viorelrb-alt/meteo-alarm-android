#!/bin/sh
# v2.359: the variety's maturity and the harvest from the parcel's own days (plain Java, after ./build.sh).
cd "$(dirname "$0")"
REPO=../..
mkdir -p t_out
CPL="$(ls lib/*.jar | tr '\n' ':')"
CP="$REPO/build/classes:t_out:$CPL"
javac -encoding UTF-8 -nowarn -cp "$CP" -d t_out test/ro/meteoalarm/android/HarvestTest.java && java -cp "$CP" org.junit.runner.JUnitCore ro.meteoalarm.android.HarvestTest
