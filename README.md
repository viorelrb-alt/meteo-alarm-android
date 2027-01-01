# Meteo Alarm Android

**More than the weather.** A free Android app with the forecast for exactly where you are, official weather warnings, earthquakes, a farmer's notebook for your land, and an emergency map that works without internet. No account, no ads.

**[Download the latest APK](https://github.com/viorelrb-alt/meteo-alarm-android/releases/latest)** · [Video](#video) · [Features](#features) · [Screens](#screens) · [Install](#install-on-the-phone) · [Română](#în-limba-română)

![Meteo Alarm: main screen, parcels and emergency map](assets/share_en.jpg)

## Video

[![Watch the 2-minute presentation video](docs/video/video-poster.jpg)](docs/video/MeteoAlarmAndroid-promo-16x9.mp4)

*2 minutes, 16:9, English voice (computer generated). The screens are drawn on a PC by version 3.023 of the app, with sample data; the hand is an AI-generated picture. Click the picture to open the video.*

Music: ["positive idea"](https://ccmixter.org/files/musicpoint/59318) by musicpoint, licensed under [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/). Trimmed, faded and lowered under the voice.

## Why

It began as [Meteo Alarm Kindle](https://github.com/viorelrb-alt/meteo-alarm-kindle-ro), a weather clock on an old e-reader. On a phone it grew into something much bigger: the same clear screen, plus everything a phone can do when you are on the road, on your land or without signal.

## Features

### Weather and warnings
- Clock, temperature, feels like, high and low, wind, rain and snow in the next hours, and the next five days.
- Sun, UV index, pollen, air quality, pressure with a note when it changes fast, and the best hours to be outside.
- Official warnings on top of the screen: **MeteoAlarm** in the EU, the **National Weather Service** in the US (with tornado notifications).
- A weather map with clouds, temperatures and rain or snow, playable hour by hour.
- Notifications for warnings, rain and snow, earthquakes and parcels, each on its own channel, plus a quiet morning summary.

### Earthquakes
- Your country over the last 7 days, Europe and Turkey (or the United States) over the last 48 hours.
- Distance, depth and an estimate of whether it was felt where you are.
- Values from the national institute where available (for example INFP in Romania, INGV in Italy), otherwise from EMSC.

### Farmer Mode
- Parcels drawn on a satellite or street map, each with its own weather screen.
- **Action of the day** and the spray window hour by hour, drop drying (ΔT), wind and wet leaf.
- Water and soil (rain, evaporation, soil temperature and moisture), growing degree days, and 72-hour risks: fungal diseases, ground frost, heat, wind and hail.
- A crop diary per parcel or subparcel: irrigation, measurements, treatments, notes and harvest.
- Statistics saved as PDF or CSV.

### When you are lost or without signal
- A compass button that always opens at your real position, with your coordinates.
- Routes on roads to the 3 nearest towns, with guidance by arrow, beeps and vibration, also with the screen off.
- **My trail**: a point every 10 minutes while you move, and guided return along it.
- A saved zone with relief, and downloaded streets, that work without internet.
- SOS: the emergency number of the country you are in, and your position ready to send.

It is an emergency aid, not a navigation app: it does not search for addresses.

### Towns, widgets and more
- Towns and villages across Europe and the United States; each one has its own screen. Search in your language or the local one.
- Home-screen widgets in several sizes, which can follow your position or stay on one town.
- Six colour themes, each light and dark; portrait and landscape; phones and tablets; adjustable text size.
- 28 languages, °C/°F, 12h/24h.
- Export and import of everything you set up, to move to another phone.
- Send the app to a friend, with a picture, from inside the app.

## Screens

| Main screen, light | Main screen, dark | Earthquakes |
|---|---|---|
| ![](docs/screens/main-light.jpg) | ![](docs/screens/main-dark.jpg) | ![](docs/screens/earthquakes.jpg) |

| Parcels | Parcel statistics | Parcel statistics, dark |
|---|---|---|
| ![](docs/screens/parcels.jpg) | ![](docs/screens/farmer-statistics.jpg) | ![](docs/screens/farmer-statistics-dark.jpg) |

| Your position, with relief | My trail on relief | My trail on streets |
|---|---|---|
| ![](docs/screens/map-position.jpg) | ![](docs/screens/map-trail-relief.jpg) | ![](docs/screens/map-trail-streets.jpg) |

![Main screen in landscape](docs/screens/main-landscape.jpg)

*Version 2.346, in English. The screens are drawn on a PC by the app's own code, with sample data.*

## Install on the phone

You need an Android phone or tablet with Android 6.0 or newer.

1. On the phone, open [Releases](https://github.com/viorelrb-alt/meteo-alarm-android/releases/latest).
2. Download `MeteoAlarmAndroid-v<version>.apk` (the one without `.direct` in its name).
3. Open the file from **Downloads** or **My Files** and allow **Install unknown apps** when asked.
4. If Play Protect warns about an unknown developer, choose **Install anyway**. On Samsung you may need to turn off Auto Blocker first.
5. Allow Location and Notifications when the app asks.

New versions are checked from inside the app (⚙︎ › Check for updates).

## Your data

No account, no ads, no usage statistics. Your towns, parcels, records and trail stay on your phone. The coordinates of a place are sent to the data services to get its forecast; you decide when to share your position or send the log.

## Where it works

The European Union and the United States have official warnings. Other European countries can be searched too, but what is available differs from place to place.

## Testing and feedback

These are test versions. If something looks wrong or you miss a feature, [open an issue](https://github.com/viorelrb-alt/meteo-alarm-android/issues).

**Project evolution:** [how the app grew from Meteo Alarm Kindle](docs/project-diagram.png) (v0.1 to v2.22, [in Romanian](docs/project-diagram-ro.png)) and the [older timeline](docs/MeteoAlarmAndroid-evolution.pdf).

## Credits

The same list is in the app: ⚙︎ › About › Sources and licences.

| Source | What it gives | Licence |
|---|---|---|
| [Open-Meteo](https://open-meteo.com) | Forecast, pollen, air quality, past weather (pollen and air: Copernicus data) | CC BY 4.0 |
| [MET Norway](https://api.met.no) | Reserve forecast | CC BY 4.0 / NLOD 2.0 |
| [MeteoAlarm – EUMETNET](https://meteoalarm.org) | Official warnings in Europe (delays are possible; see meteoalarm.org for the newest) | see meteoalarm.org |
| [National Weather Service](https://weather.gov), NOAA SPC | US warnings and tornado, hail and wind reports | Public domain |
| [U.S. Drought Monitor](https://droughtmonitor.unl.edu) | US drought level (courtesy of NDMC) | see droughtmonitor.unl.edu |
| [EMSC](https://seismicportal.eu) | Earthquakes (preliminary values) | CC BY 4.0 |
| [USGS](https://earthquake.usgs.gov) | US earthquakes | Public domain |
| INFP, INGV, BCSF-Rénass, KNMI, SED ETH Zürich, NOA | National earthquake values | INGV: CC BY 4.0; others: see their sites |
| © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors | Street maps, search, place names, routes | ODbL |
| [Overture Maps Foundation](https://overturemaps.org) | Localities, buildings, saved maps | ODbL |
| Esri, Maxar, Earthstar Geographics, HERE, Garmin | Satellite view and light maps | Esri terms |
| [GeoNames](https://geonames.org), [Wikidata](https://wikidata.org) | Checks of localities' positions | CC BY 4.0, CC0 |
| [Natural Earth](https://naturalearthdata.com) | Countries, regions, capitals | Public domain |
| [baza-de-date-localitati-romania](https://github.com/catalin87/baza-de-date-localitati-romania) | Localities of Romania | Unlicense |
| [RomGEO grid 25.09](https://github.com/cartografie-ro/romgeo-grid) (ANCPI) | Stereo 70 coordinates, grid used unchanged ([licence](assets/geo/rom_grid3d_LICENSE.txt)) | CC BY-ND 4.0 |
| Mapzen Terrain Tiles | Relief (full attribution in the app) | per data provider |
| “Coloured weather icons collection”, titusurya ([magnific.com](https://magnific.com)) | Classic weather icons | free vectors |
| Google Gemini | Glossy, Flat, Realistic, Atmospheric and Outline icons, adapted for the app | |
| Liberation Sans | Font ([licence file](assets/fonts/LICENSE-Liberation.txt)) | SIL OFL 1.1 |

Calculation methods (cited only, no code taken): FAO Irrigation and Drainage Paper 56 (Allen et al., 1998) for ET0; Hargreaves–Samani (1985) as the ET0 fallback; Stull (2011), "Wet-Bulb Temperature from Relative Humidity and Air Temperature", J. Appl. Meteor. Climatol.; the Magnus formula for the dew point; the guide values for the mass of 1000 grains (field count): INCDA Fundulea, AHDB, James Hutton Institute, Purdue University, Ohio State University, USAMV, IBN, Kulturpflanzenjournal; the standard moisture of the yield: Eurostat (apro_cp).

Design, ideas and testing: **Viorel-R. B.** (Romania). Code: Claude (Anthropic's AI assistant).

## License

[MIT](LICENSE).

---

## În limba română

**Meteo Alarm Android** este o aplicație gratuită, fără cont și fără reclame: vremea exact unde ești, avertizările meteo oficiale, cutremurele din apropiere, Modul Fermier pentru parcele și o hartă de avarie care merge și fără internet. Aplicația are 28 de limbi, inclusiv româna. A pornit de la [Meteo Alarm Kindle](https://github.com/viorelrb-alt/meteo-alarm-kindle-ro).

Instalare: descarci de pe telefon ultimul APK din [Releases](https://github.com/viorelrb-alt/meteo-alarm-android/releases/latest) (cel fără `.direct` în nume), îl deschizi și permiți instalarea. Dacă Play Protect avertizează, alegi „Instalează oricum”. Sunt versiuni de test; problemele le poți scrie la [Issues](https://github.com/viorelrb-alt/meteo-alarm-android/issues).

---

## Build

No Gradle and no Google SDK download needed; Ubuntu's Android tools are enough:

```sh
sudo apt-get install android-sdk-platform-23 aapt dalvik-exchange zipalign apksigner
./build.sh            # -> build/MeteoAlarmAndroid-v<version>.apk
./build.sh preview    # -> build/preview.png (draws the screen on a PC)
```

Signing: every version must be signed with the same key, or it will not install over the one on
the phone. The key is not in this repository: `KEYSTORE=/path/to/debug.keystore ./build.sh`.

## Releases

Put the signed APK and its notes in `dist/` (`MeteoAlarmAndroid-v<version>.apk`,
`notes-v<version>.md`, the version being `android:versionName` in `AndroidManifest.xml`) and push to
`main`: the Release workflow publishes them as the Release `v<version>`, which the app then offers
as an update.

## Code

- `src/ro/meteoalarm/android/core/`: plain Java, no Android: data (`Weather`, `Warnings`), texts
  and the screen drawing (`Screen`, on a 758-unit wide canvas).
- `src/ro/meteoalarm/android/`: the Android activity, view and canvas.
- `preview/`: draws `Screen` with Java2D for a PNG preview.
