package ro.meteoalarm.android;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * "Sources and licences" (v2.349): what the app really uses, one entry per source (name and licence,
 * then what it gives). Keep it in step with README.md, "Credits".
 */
final class SourcesText {
	private SourcesText() {
	}

	/** The relief's attribution, as its providers word it (Mapzen Terrain Tiles). */
	private static final String RELIEF = "Europe terrain data produced using Copernicus data and information funded by the European Union - EU-DEM layers; United States 3DEP (formerly NED) and global GMTED2010 and SRTM terrain data courtesy of the U.S. Geological Survey; global ETOPO1 terrain data U.S. National Oceanic and Atmospheric Administration; Austria © offene Daten Österreichs – Digitales Geländemodell (DGM) Österreich; Norway © Kartverket; United Kingdom © Environment Agency copyright and/or database right 2015; Canada: information licensed under the Open Government Licence – Canada; Australia © Commonwealth of Australia (Geoscience Australia) 2017; New Zealand Crown copyright (c) Land Information New Zealand; Mexico: INEGI, Continental relief, 2016.";

	/** The page in N columns (1 on a phone held upright; 2 or 3 on a wide screen), sections kept whole. */
	static CharSequence[] columns(boolean dark, int n) {
		SpannableStringBuilder[] c = new SpannableStringBuilder[n];
		for (int k = 0; k < n; k++) c[k] = new SpannableStringBuilder();
		int ink = Theme.ink(dark);
		// The order upright; on a wide screen the long "Maps" section has its own column.
		SpannableStringBuilder first = c[0], maps = c[n > 1 ? 1 : 0], icons = c[n - 1], methods = c[n == 2 ? 0 : n - 1];
		SpannableStringBuilder b = first;

		head(b, ink, Tr.t("Weather", "Vremea"));
		entry(b, ink, "Open-Meteo.com · CC BY 4.0", Tr.t("Forecast, pollen, air quality, past weather. Pollen and air: Copernicus data.",
				"Prognoza, polenul, calitatea aerului, vremea din trecut. Polenul și aerul: date Copernicus."));
		entry(b, ink, "MET Norway (api.met.no) · CC BY 4.0 / NLOD 2.0", Tr.t("Reserve forecast, when Open-Meteo is overloaded.",
				"Prognoza de rezervă, când Open-Meteo e supraîncărcat."));

		head(b, ink, Tr.t("Warnings", "Avertizări"));
		entry(b, ink, "MeteoAlarm – EUMETNET (meteoalarm.org)", Tr.t("Official warnings in Europe. Delays are possible: the newest ones are on meteoalarm.org.",
				"Avertizările oficiale din Europa. Pot exista întârzieri: cele mai noi sunt pe meteoalarm.org."));
		entry(b, ink, "National Weather Service, NOAA SPC (weather.gov)", Tr.t("United States: warnings and tornado, hail and wind reports. Public domain.",
				"Statele Unite: avertizări și rapoarte de tornade, grindină și vânt. Domeniu public."));
		entry(b, ink, "U.S. Drought Monitor (droughtmonitor.unl.edu)", Tr.t("United States: drought, in farmer mode. Courtesy of NDMC.",
				"Statele Unite: seceta, în modul fermier. Prin amabilitatea NDMC."));

		head(b, ink, Tr.t("Earthquakes", "Cutremure"));
		entry(b, ink, "EMSC (seismicportal.eu) · CC BY 4.0", Tr.t("Earthquakes in Europe and around. The values are preliminary.",
				"Cutremurele din Europa și din jur. Valorile sunt preliminare."));
		entry(b, ink, "USGS (earthquake.usgs.gov)", Tr.t("Earthquakes in the United States. Public domain.",
				"Cutremurele din Statele Unite. Domeniu public."));
		entry(b, ink, "INFP · INGV (CC BY 4.0) · BCSF-Rénass · KNMI · SED ETH Zürich · NOA", Tr.t("National institutes, asked first in their country.",
				"Institutele naționale, întrebate primele în țara lor."));

		b = maps;
		head(b, ink, Tr.t("Maps and places", "Hărți și localități"));
		entry(b, ink, "© OpenStreetMap contributors · ODbL", Tr.t("Street maps, search, place names and routes.",
				"Hărțile cu străzi, căutarea, numele locurilor și traseele."));
		entry(b, ink, "Overture Maps Foundation · ODbL", Tr.t("Localities, buildings and the saved maps.",
				"Localitățile, clădirile și hărțile salvate."));
		entry(b, ink, "Esri, Maxar, Earthstar Geographics, HERE, Garmin", Tr.t("Satellite view and light maps.",
				"Vederea din satelit și hărțile luminoase."));
		entry(b, ink, "GeoNames (CC BY 4.0) · Wikidata (CC0)", Tr.t("Checks of the localities' positions.",
				"Verificarea pozițiilor localităților."));
		entry(b, ink, "Natural Earth", Tr.t("Countries, regions and capitals. Public domain.",
				"Țări, regiuni și capitale. Domeniu public."));
		entry(b, ink, "github.com/catalin87/baza-de-date-localitati-romania · Unlicense", Tr.t("Localities of Romania.",
				"Localitățile din România."));
		entry(b, ink, "RomGEO · ANCPI (CC BY-ND 4.0) · github.com/cartografie-ro/romgeo-grid", Tr.t("Stereo 70 coordinates: the official grid, used unchanged.",
				"Coordonatele Stereo 70: grila oficială, folosită nemodificată."));
		entry(b, ink, "Mapzen Terrain Tiles", Tr.t("Relief on the emergency map.", "Relieful de pe harta de avarie.") + "\n" + RELIEF);

		b = icons;
		head(b, ink, Tr.t("Icons and font", "Iconuri și font"));
		entry(b, ink, "titusurya (magnific.com) · “Coloured weather icons collection”", Tr.t("Classic weather icons, free vectors.",
				"Iconurile vremii Clasic, vectori gratuiți."));
		entry(b, ink, "Google Gemini", Tr.t("Glossy, Flat, Realistic, Atmospheric and Outline icons, made with Gemini and adapted.",
				"Iconurile Lucios, Plat, Realist, Atmosferic și Contur, create cu Gemini și adaptate."));
		entry(b, ink, "Liberation Sans · SIL Open Font License 1.1", Tr.t("The text of the app.", "Textul aplicației."));

		b = methods;
		head(b, ink, Tr.t("Calculation methods", "Metode de calcul"));
		entry(b, ink, "FAO Irrigation and Drainage Paper 56 (Allen et al., 1998)", Tr.t("Evapotranspiration (ET0) and crop coefficients (Kc), for the water in the soil.",
				"Evapotranspirația (ET0) și coeficienții de cultură (Kc), pentru apa din sol."));
		entry(b, ink, "Hargreaves–Samani (1985)", Tr.t("ET0 when the forecast has none.", "ET0 când prognoza nu o are."));
		entry(b, ink, "Stull (2011), J. Appl. Meteor. Climatol.", Tr.t("Wet-bulb temperature, for spraying.",
				"Temperatura bulbului umed, pentru stropire."));
		entry(b, ink, "Magnus", Tr.t("Dew point, for wet leaves.", "Punctul de rouă, pentru frunza udă."));
		entry(b, ink, "INCDA Fundulea · AHDB · James Hutton Institute · Purdue University · Ohio State University · USAMV · IBN · Kulturpflanzenjournal", Tr.t("Guide values for the mass of 1000 grains, at the count in the field.",
				"Valorile orientative pentru masa a 1000 de boabe, la numărătoarea din câmp."));
		entry(b, ink, "Eurostat (apro_cp)", Tr.t("The standard moisture of the yield: 14 % for cereals, maize and soybean, 9 % for rapeseed and sunflower.",
				"Umiditatea standard a producției: 14 % la cereale, porumb și soia, 9 % la rapiță și floarea-soarelui."));
		return c;
	}

	private static void head(SpannableStringBuilder b, int ink, String t) {
		if (b.length() > 0) b.append('\n');
		int from = b.length();
		b.append(t).append('\n');
		b.setSpan(new StyleSpan(Typeface.BOLD), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		b.setSpan(new RelativeSizeSpan(1.2f), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		b.setSpan(new ForegroundColorSpan(ink), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
	}

	private static void entry(SpannableStringBuilder b, int ink, String name, String what) {
		int from = b.length();
		b.append(name).append('\n');
		b.setSpan(new ForegroundColorSpan(ink), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		b.append(what).append("\n\n");
	}
}
