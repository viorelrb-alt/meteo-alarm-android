#!/bin/sh
# v3.023.03: every tutorial and every (?) help, each step: the card whole, a ring on its part, the part not under the card.
# Fails on any step that does not find its part or has it covered. FORECAST=an Open-Meteo answer (for the main screen).
# usage: FORECAST=fc.json [SIZES=a54,small] ./run-audit.sh OUT TEXTSCALE DARK
cd "$(dirname "$0")"
M=f3sheets,asks,settings,demo,meteo,nav,coords,splitwin,f3today,f3plist,plist,empty,list,new,map,pedit,split,stats,town,parcel,mstats,places,select,search,widget,compass,position,guide,trail,plot
MODES=${MODES:-$M} ./run-help.sh "$@" | tee /tmp/audit.log
grep -q "OK help" /tmp/audit.log
