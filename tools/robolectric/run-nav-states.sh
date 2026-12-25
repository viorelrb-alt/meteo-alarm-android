#!/bin/sh
# v2.342: NAVIGARE's screens in the states of a real phone (saved zone, roads of Călărași, a GPS fix, "on" with 0, 1 and 12 trail points); fails on any exception.
# needs: relief tiles in /tmp/tilesCL (z10 x588-590 y370-372 from s3.amazonaws.com/elevation-tiles-prod/terrarium), ./build.sh done
cd "$(dirname "$0")"
R=$(cd ../..; pwd)
for pts in 0 1 12; do
  for on in "" 1; do
    echo "== trail $pts points, on=${on:-no}"
    ON=$on PTS=$pts TAKE=1 STREETS=$R/harti/ro-calarasi-s.map BLD=$R/harti/cladiri/ro-calarasi-calarasi.bld TILES=${TILES:-/tmp/tilesCL} LA=44.204 LO=27.3185 \
      ./run-nav.sh /tmp/nav-states/s$pts${on:+on} "1080x2340x2.8125x1x0,720x1280x2.0x1.5x1,2340x1080x2.75x1x0" pos,stop,nav,trail | grep -E "OK \(|FAIL|Exception" || exit 1
  done
done

# v2.343: the roads arrive from another thread while the relief is drawn (the stop of 25.12 16:06); must pass
STREETS=${STREETS:-$(cd "$(dirname "$0")/../.." && pwd)/harti/ro-calarasi-s.map} TILES=${TILES:-/tmp/tilesCL} LA=44.204 LO=27.3185 "$(dirname "$0")/run-nav.sh" /tmp/nav-race "1080x2340x2.8125x1x0" race
