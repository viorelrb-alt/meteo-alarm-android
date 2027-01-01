# Robolectric: draw the app's screens on a PC

Not part of the app (nothing here goes into the APK). It draws a window of the app on a PC, as PNG, so layout
errors show before a phone is needed. Used for "Liste de localități" (v2.334): portrait, landscape, large text, light and dark.

## Once
```
cd tools/robolectric
mvn -B dependency:copy-dependencies -DoutputDirectory=lib     # needs repo1.maven.org (Robolectric 4.14.1, android-all 13 and 15)
```
`maven.google.com` / `dl.google.com` are not reachable from the cloud, so `androidx.test` is not downloaded: the few classes
Robolectric asks for are small stand-ins in `stub/` (compiled by `run.sh`). `pom.xml` excludes the androidx.test artifacts.

## Each time
```
./build.sh                      # in the repo root: build/classes and the APK (assets are read from the APK)
tools/robolectric/run.sh /tmp/a 1080 2340 2.75 1 false     # out, width px, height px, density, text scale, dark
```
Writes `/tmp/a-1main.png` (the window) and `/tmp/a-2pick.png` (the "Add a country" sheet). For landscape pass 2340 1080.

## What it does and does not draw
- Draws: layouts, columns, text sizes, themes, the dialogs of `ListsPanel`; sample data (a report, two lists) is put in `ShotTest`.
- Does not draw: the main screen, the map and compass canvases, GPS/sensors, real downloads, TalkBack.
- The density of the test is always xxhdpi (3.0), whatever DENSITY says: tablets must be given a larger width in px.
- A window turned while open is not reliable in the test (Robolectric lays the window out twice at different sizes);
  to see landscape start the test in landscape.
- `ShotTest.java` is a template: for another screen replace `ListsPanel` and the data.

## Fereastra de navigare (NavPanel)
`TILES=/tmp/tiles tools/robolectric/run-nav.sh <prefix> "WxHxDENSxTSxDARK,..." [ecrane]`
Ecrane: pos, nav, trail, ret-ok, ret-verify, ret-dev, stop. `TILES` = folder cu plăci de relief (opțional).
La prima rulare copiază jar-ul android-all 13: `mvn -B dependency:copy -Dartifact=org.robolectric:android-all-instrumented:13-robolectric-9030017-i7 -DoutputDirectory=lib`.
Nu desenează GPS, busolă, descărcări reale, TalkBack.

## The picture of "Send the app" and the Log window (v2.344)
- `share-picture.sh WORKDIR` makes `assets/share_ro.jpg` / `share_en.jpg` from three screens drawn with sample data (see the script).
- `ShareSendTest` checks what "Send the app" hands to the other app (text and picture); `LogShotTest` draws the Log window.

## Pagina fermierului și rotirea (v2.348)
`run-turn.sh <prefix> <scara textului> <întunecat> [tablet|small]` pornește FarmActivity, deschide fiecare fereastră, scrie în ea,
rotește și verifică să rămână deschisă, cu textul. Jar-ul android-all 13 e necesar (vezi mai sus).

## The treatment register in the Statistics PDF (v2.357)
`run-register.sh <prefix> [language]` draws every page of the PDF as PNG (`ShadowPdf`, as Robolectric cannot write PDFs).

## The parcel alerts (v2.358)
`run-alerts.sh` checks when the disease and pre-harvest interval notices are sent and when not.
`run-alerts-shot.sh <prefix> WxHxTEXTSCALExDARK [language]` draws the two switches in Settings.

## Maturity and the harvest estimate (v2.359)
`run-harvest.sh` checks the maturity factor and the parcel's own monthly means (plain Java). `run-maturity.sh <prefix> <text scale> <dark> [tablet|small]`
draws the choice on the parcel's edit page, turns it and saves it.

Seasons, backup copy, reminder boxes (v2.360): `tools/robolectric/run-seasons.sh OUT TEXTSCALE DARK [tablet|small] [language]`.

"Export all" (phase 11): `tools/robolectric/run-export.sh OUT TEXTSCALE DARK [tablet|small] [language]` checks the tables of the zip and draws the two windows.

Crop lost (v2.364): `tools/robolectric/run-lost.sh OUT TEXTSCALE DARK [tablet|small] [language]` (also draws the PDF pages).

## A long press moves a card (v3.032.04)
`run-hold.sh <prefix> <text scale> <dark> [short side px] [long side px]` lifts a card of Towns and Parcels with a long press, drags it, lets go in place (it is ticked), ends with "Done", and Back in the middle; also the head of the Settings (whole at every text size) and Back on "Trial date".

## The robot's phone in the six themes (v3.032.05)
`THEMES=1 tools/robolectric/run-companion.sh <prefix> <text scale> <dark> phone f2` opens the robot's phone in every theme, light and dark: texts at 4.5:1 or more, lines at 3:1 or more, and a short text gives a lower phone than a list.

## The trip corrections (v3.032.06)
`run-travel.sh` checks the location button, the region of a town found offline, the streets of the right region, the notices that follow the position, the daily test of the new warnings service and the times of the earthquake sources. The servers are answered from the test (no internet).

## The count in the field (v3.040)
`run-count.sh <prefix> <text scale> <dark> [tablet|small] [language]` (`LAND=true` starts sideways) checks the calculation, fills the two windows as a farmer does (missing row space, 5 samples, correction, delete and Undo), the harvest beside the estimate, the journal, the history, the export and a backup copy, and that every field can be scrolled clear of the robot and (?).
