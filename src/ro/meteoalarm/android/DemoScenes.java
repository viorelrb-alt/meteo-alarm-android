package ro.meteoalarm.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Screen;
import ro.meteoalarm.android.core.Texts;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.Warnings;
import ro.meteoalarm.android.core.Weather;

/**
 * v2.354 (Viorel 26.12): the screens of the Weather and the Navigation tutorials. The main screen and the widgets are the
 * app's own drawing with made-up weather; the settings, the map and the navigation are drawn here. Nothing is saved.
 */
final class DemoScenes {
	static final int MAIN = 10, SETTINGS = 11, HOME = 12, WIDGET = 13, POSITION = 14, NAVIGATION = 15, TRAIL = 16, RETURN = 17;

	private final DemoPage d;
	private final int ink, dim, accent;
	private final boolean dark;
	private WeatherView weather;
	private Weather w;

	DemoScenes(DemoPage d) {
		this.d = d;
		dark = d.dark;
		ink = d.ink;
		dim = d.dim;
		accent = d.accent;
	}

	// --- The steps -----------------------------------------------------------------------------------

	private static String nothing() {
		return " " + Tr.t("Nothing is saved on your phone.", "Nu se salvează nimic în telefon.");
	}

	static List<Tour.Step> weather() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		String m = Tr.t("Weather", "Meteo"), g = Tr.t("Widgets", "Widget-uri");
		main(l, m, Tr.t("The weather in this tour is made up.", "Vremea din acest tur e inventată.") + nothing());
		l.add(new Tour.Step(Tr.t("Notifications", "Notificări"), m, Tr.t("Rain or snow within the hour, after 8 pm rain or snow tomorrow, new warnings and earthquakes, each only once.",
				"Ploaie sau ninsoare în următoarea oră, după ora 20 ploaie sau ninsoare mâine, avertizări noi și cutremure, fiecare o singură dată."), "bell", SETTINGS));
		l.add(new Tour.Step(Tr.t("Preferences & display", "Preferințe & Afișaj"), m, Tr.t("The temperature in °C or °F, the 12 or 24-hour clock, the language, the colour theme and the weather icons.",
				"Temperatura în °C sau °F, ceasul de 12 sau 24 de ore, limba, tema de culoare și iconurile vremii."), "prefs", SETTINGS));
		// v3.023: the new Help
		l.add(new Tour.Step(Tr.t("Help", "Ajutor"), m, Tr.t("⚙︎ › Help. Start with the first tab, Start here: the tutorials and the questions asked most. \"Show me\" opens the right step and brings you back.",
				"⚙︎ › Ajutor. Începe cu prima filă, Începe aici: tutorialele și întrebările cele mai dese. „Arată-mi” deschide pasul potrivit și te aduce înapoi."), "helppage", SETTINGS));
		l.add(new Tour.Step(Tr.t("Meteo Alarm widgets", "Widget-urile Meteo Alarm"), g, Tr.t("Hold the home screen › Widgets › Meteo Alarm. Drag the edges to change the layout (2x2, 4x1, 4x2, 4x3).",
				"Ține apăsat pe ecranul de pornire › Widgeturi › Meteo Alarm. Trage de margini ca să schimbi modelul (2x2, 4x1, 4x2, 4x3)."), "home", HOME));
		l.add(new Tour.Step(Tr.t("Widget 4x2 · list", "Widget-ul 4x2 · listă"), g, Tr.t("A big temperature and, on the right, the next 4 days (one icon each) or hours, as chosen in its settings: Show the weather. On one row it becomes the 4x1.",
				"Temperatura mare și, în dreapta, următoarele 4 zile (câte un icon) sau ore, după alegerea din setări: Afișare starea vremii. Pe un singur rând devine widgetul 4x1."), "list", HOME));
		l.add(new Tour.Step(Tr.t("Codes on widgets", "Coduri pe widget-uri"), g, Tr.t("Three coloured lines for the warning codes, on every widget. Without codes: one blue line with the first information still in force (e.g. Frost).",
				"Trei linii colorate pentru codurile de avertizare, pe toate widget-urile. Fără coduri: o linie albastră cu prima informare încă valabilă (ex. Brumă)."), "codes", HOME));
		l.add(new Tour.Step(Tr.t("Widget settings", "Setări widget"), g, Tr.t("Hold the widget › Settings, or ⚙︎ › Alerts & behaviour › Widgets: town, background, colours, text colour, decoration and tap.",
				"Ține apăsat pe widget › Setări sau ⚙︎ › Alerte & Comportament › Widget-uri: localitatea, fundalul, culorile, culoarea fontului, decorul și atingerea.") + " "
				+ Tr.t("Each setting opens in place and the rest moves down; ▲ closes it, or it closes by itself 7 seconds after a choice. The preview stays in sight.",
						"Fiecare setare se deschide pe loc, iar restul coboară; ▲ o restrânge, sau se restrânge singură la 7 secunde după alegere. Previzualizarea rămâne la vedere."), "preview", WIDGET));
		l.add(new Tour.Step(Tr.t("Widget town", "Localitatea widgetului"), g, Tr.t("In the widget's settings: Follow my position (the default) or Stay on the town chosen. Following, the widget takes at each refresh the town of the phone's last position, as the compass names it; with the app closed it needs Permissions › Allow all the time.",
				"În setările widget-ului: Urmează poziția mea (implicit) sau Rămâne pe localitatea aleasă. Urmând poziția, la fiecare reîmprospătare widgetul ia localitatea ultimei poziții a telefonului, ca la busolă; cu aplicația închisă are nevoie de Permisiuni › Permite tot timpul."), "town", WIDGET));
		l.add(new Tour.Step(Tr.t("Background", "Fundal"), g, Tr.t("The switch puts a background behind the widget; the slider makes it more or less transparent. Without a background only the weather shows, over your picture.",
				"Comutatorul pune un fundal în spatele widget-ului; bara îl face mai mult sau mai puțin transparent. Fără fundal se vede doar vremea, peste poza ta."), "background", WIDGET));
		l.add(new Tour.Step(Tr.t("Colours", "Culori"), g, Tr.t("With the background on: by the weather, as the phone's settings, Widget theme or dark.", "Cu fundalul pornit: după vreme, după setările telefonului, Temă widget sau închis.") + " "
				+ Tr.t("One colour and Light or Dark for all the widgets set to Widget theme, changed from any of them; the app's theme does not change them.",
						"O singură culoare și Luminos sau Întunecat pentru toate widget-urile pe „Temă widget”, schimbate din oricare; tema aplicației nu le schimbă."), "colours", WIDGET));
		l.add(new Tour.Step(Tr.t("Text colour", "Culoare font"), g, Tr.t("Automatic, white or black. If the text is hard to read over your picture, choose white or black.",
				"Automat, alb sau negru. Dacă textul se citește greu peste poza ta, alege alb sau negru."), "font", WIDGET));
		l.add(new Tour.Step(Tr.t("Weather decoration", "Decor după vreme"), g, Tr.t("On the widget's background, by the weather now: snow on the edge, icicles, fog, frost, rain, storm, wind, heat or sun. Still, drawn at each refresh; a switch in the widget's settings.",
				"Pe fundalul widget-ului, după vremea de acum: zăpadă pe margine, țurțuri, ceață, brumă, ploaie, furtună, vânt, caniculă sau soare. Fix, desenat la fiecare reîmprospătare; un comutator în setările widget-ului."), "decor", WIDGET));
		l.add(new Tour.Step(Tr.t("Tap on the widget", "Atingerea widget-ului"), g, Tr.t("In the widget's settings: opens the app, updates the weather or opens the compass.", "În setările widget-ului: deschide aplicația, actualizează vremea sau deschide busola."), "tap", WIDGET));
		l.add(new Tour.Step(Tr.t("Save", "Salvare"), g, Tr.t("Save keeps your choices, Cancel leaves the widget as it was. Each widget has its own settings.",
				"Salvare păstrează alegerile tale, Anulare lasă widget-ul cum era. Fiecare widget are setările lui."), "save", WIDGET));
		return l;
	}

	/** The parts of the main screen, in L; FIRST goes after the first step's text. */
	static void main(List<Tour.Step> l, String m, String first) {
		l.add(new Tour.Step(Tr.t("Main screen", "Ecran principal"), m, Tr.t("The temperature now, how it feels, today's high and low and the wind.",
				"Temperatura de acum, cum se simte, maxima și minima de azi și vântul.") + (first.length() > 0 ? " " + first : ""), "now", MAIN));
		l.add(new Tour.Step(Tr.t("Towns", "Localități"), m, Tr.t("The button with houses opens the list of towns: the magnifier finds a town and adds it, a tap on a name shows its weather.",
				"Butonul cu case deschide lista localităților: lupa găsește o localitate și o adaugă, atingerea unui nume îi arată vremea."), "towns", MAIN));
		l.add(new Tour.Step(Tr.t("Warnings and earthquake", "Avertizări și cutremur"), m, Tr.t("One row under the town: the earthquake, then the warnings by colour. A tap shows the values (gusts, amounts, temperatures) on top, then the details.",
				"Un rând sub localitate: cutremurul, apoi avertizările pe culori. Atingerea arată sus valorile (rafale, cantități, temperaturi), apoi detaliile."), "alerts", MAIN));
		l.add(new Tour.Step(Tr.t("Hours", "Orele"), m, Tr.t("The next hours; the row follows the finger. A tap on a box shows each hour's chance and amount of rain.",
				"Orele următoare; rândul urmează degetul. Atingerea unei casete arată probabilitatea și cantitatea de ploaie pentru fiecare oră."), "hours", MAIN));
		l.add(new Tour.Step(Tr.t("Five-day forecast", "Prognoza pe cinci zile"), m, Tr.t("Tomorrow and the day after on top; under them days 3–5 move on by themselves every 3 seconds until you touch them. The Weather details row moves a little after 6 seconds. A tap on Tomorrow or the day after shows its bubble.",
				"Mâine și poimâine sus; dedesubt zilele 3–5 trec singure la 3 secunde până le atingi. Rândul Detalii meteo se mișcă puțin după 6 secunde. Atingerea casetei Mâine sau Poimâine îi arată bula."), "days", MAIN));
		l.add(new Tour.Step(Tr.t("The row of boxes at the bottom", "Rândul de casete de jos"), m, Tr.t("Sun / Moon, UV, Pollen, Humidity, Air quality, Pressure, Wind, Visibility, Compass. A tap on any box (also the hours and the days) shows its value on top and the explanations under it.",
				"Soare / Lună, UV, Polen, Umiditate, Calitatea aerului, Presiune, Vânt, Vizibilitate, Busolă. Atingerea oricărei casete (și a orelor și zilelor) arată valoarea sus și explicațiile dedesubt."), "info", MAIN));
		l.add(new Tour.Step(Tr.t("Weather map", "Hartă meteo"), m, Tr.t("At the end of the page. The column at the left chooses Map or Satellite and one layer: clouds, temperatures or rain. ▶ plays the hours one after another.",
				"La sfârșitul paginii. Coloana din stânga alege Hartă sau Satelit și un strat: nori, temperaturi sau ploi. ▶ redă orele una după alta."), "map", MAIN));
		l.add(new Tour.Step(Tr.t("Pull down", "Trage în jos"), m, Tr.t("Refreshes the weather; a tap on “updated” does the same.", "Reîmprospătează vremea; la fel și atingerea capsulei „actualizat”."), "updated", MAIN));
		l.add(new Tour.Step(Tr.t("Bottom buttons", "Butoanele de jos"), m, Tr.t("From left to right: Towns, Location (your place by GPS, on or off), Brightness and Theme (light or dark). The button that is on has a ring.",
				"De la stânga la dreapta: Localități, Localizare (locul tău prin GPS, pornit sau oprit), Luminozitate și Temă (luminoasă sau întunecată). Butonul pornit are un inel."), "foot", MAIN));
		l.add(new Tour.Step(Tr.t("Settings", "Setări"), m, Tr.t("⚙︎ opens the settings. A switch turns a function on or off at once; X or a tap outside the window closes them.",
				"⚙︎ deschide setările. Un comutator pornește sau oprește o funcție pe loc; X sau o atingere în afara ferestrei le închide.") + " " + Tr.t("Under About › What's new you see the short list first; Details adds the full one.", "La Despre › Ce e nou vezi întâi lista scurtă; „Detalii” o arată pe cea completă."), "menu", MAIN));
		l.add(new Tour.Step(Tr.t("Help for this screen", "Ajutor pentru acest ecran"), m, Tr.t("The (?) at the bottom right explains, part by part, the screen you are on. It is also on Towns, the compass, the map and the widget settings.",
				"Semnul (?) din dreapta jos explică, pe rând, ecranul pe care ești. Îl găsești și la Localități, busolă, hartă și setările widget-ului."), "help", MAIN));
	}

	static List<Tour.Step> navigation() {
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		String n = Tr.t("Navigation", "Navigare");
		l.add(new Tour.Step(n, n, Tr.t("The round compass button on the main screen opens the map at your real position.",
				"Butonul rotund cu busolă de pe ecranul principal deschide harta la poziția ta reală.") + " " + Tr.t("The places in this tour are made up.", "Locurile din acest tur sunt inventate.") + nothing() + " "
				+ Tr.t("For addresses and streets use Google Maps. This is only an emergency help.", "Pentru adrese și străzi folosește Google Maps. Aici e doar ajutor de avarie."), "nav", MAIN));
		l.add(new Tour.Step(Tr.t("Your position", "Poziția ta"), n, Tr.t("The street or the town where you are, how exact the position is, and the GPS coordinates: you can read them out to someone who is looking for you.",
				"Strada sau localitatea în care ești, cât de exactă e poziția și coordonatele GPS: le poți citi cuiva care te caută."), "position", POSITION));
		l.add(new Tour.Step(Tr.t("Make the sheet smaller", "Micșorează fereastra"), n, Tr.t("The line at the top of the lower box makes it small: drag it down or tap it, and the map grows; drag it up to see everything.",
				"Linia de sus a casetei de jos o face mică: trage-o în jos sau atinge-o și harta crește; trage-o în sus ca să vezi tot."), "grab", POSITION));
		l.add(new Tour.Step(Tr.t("Save the zone (offline)", "Salvează zona (fără internet)"), n, Tr.t("Before a trip, while you have internet: it keeps on the phone the relief around you, so the map also helps without internet.",
				"Înainte de drum, cât ai internet: păstrează în telefon relieful din jurul tău, ca harta să te ajute și fără internet."), "zone", POSITION));
		l.add(new Tour.Step(Tr.t("Navigation to the nearest town", "Navigare spre cea mai apropiată localitate"), n, Tr.t("Starts the emergency navigation and your trail. The red SOS button on the map does the same.",
				"Pornește navigarea de avarie și urma ta. Butonul roșu SOS de pe hartă face același lucru."), "go", POSITION));
		l.add(new Tour.Step(Tr.t("Nearby towns", "Localități din apropiere"), n, Tr.t("The 3 nearest towns: a tap chooses the one you want to reach. Under them: how far it is, how long on foot and in which direction. With the roads on the phone the way follows them; without them, the compass shows the direction.",
				"Cele mai apropiate 3 localități: atingerea o alege pe cea la care vrei să ajungi. Sub ele: cât mai e, cât faci pe jos și în ce direcție. Cu drumurile în telefon, traseul merge pe ele; fără ele, busola arată direcția."), "near", NAVIGATION));
		l.add(new Tour.Step(Tr.t("Emergency numbers", "Numere de urgență"), n, Tr.t("The red round button on the map calls the emergency number of the country you are in. The other one sends your position to someone.",
				"Butonul rotund roșu de pe hartă sună la numărul de urgență al țării în care ești. Celălalt trimite cuiva poziția ta."), "call", NAVIGATION));
		l.add(new Tour.Step(Tr.t("Stop the guidance", "Oprește ghidarea"), n, Tr.t("Ends the navigation; the trail stays on the phone. For the guidance with the screen off, allow the location all the time: ⚙︎ › Permissions.",
				"Încheie navigarea; urma rămâne în telefon. Pentru ghidare cu ecranul stins, permite locația tot timpul: ⚙︎ › Permisiuni."), "stop", NAVIGATION));
		l.add(new Tour.Step(Tr.t("My trail", "Urma mea"), n, Tr.t("While the navigation runs, the app saves a point every 10 minutes, if you moved over 100 m. Tap a point on the map to be guided back to it.",
				"Cât timp merge navigarea, aplicația salvează un punct la 10 minute, dacă te-ai mișcat peste 100 m. Atinge un punct de pe hartă ca să fii ghidat înapoi spre el."), "trail", TRAIL));
		l.add(new Tour.Step(Tr.t("Delete the trail", "Șterge urma"), n, Tr.t("The trail stays on the phone until you delete it here.", "Urma rămâne în telefon până o ștergi de aici."), "delete", TRAIL));
		l.add(new Tour.Step(Tr.t("The way back", "Drumul înapoi"), n, Tr.t("The box at the top says if you are on the right way; if you leave the trail, it warns you to turn around. Below: the point you go to and how far it is.",
				"Caseta de sus spune dacă ești pe calea corectă; dacă ieși de pe urmă, te avertizează să te întorci. Jos: punctul spre care mergi și cât mai e."), "back", RETURN));
		return l;
	}

	// --- The app's own main screen, with made-up weather ----------------------------------------------

	private static String iso(Calendar c, String f) {
		return new java.text.SimpleDateFormat(f, Locale.US).format(c.getTime());
	}

	/** A mild day with some rain in the afternoon: an Open-Meteo answer from the hour that is now. */
	private static Weather made() {
		Calendar c = Calendar.getInstance();
		c.set(Calendar.MINUTE, 0);
		int[] code = { 2, 2, 3, 3, 61, 61, 80, 3, 2, 1, 1, 0 }, prob = { 5, 5, 10, 30, 65, 80, 60, 25, 10, 5, 0, 0 };
		StringBuilder t = new StringBuilder(), pr = new StringBuilder(), am = new StringBuilder(), wc = new StringBuilder(), sn = new StringBuilder(), te = new StringBuilder(), dy = new StringBuilder(),
				cl = new StringBuilder(), wi = new StringBuilder(), gu = new StringBuilder();
		Calendar h = (Calendar) c.clone();
		for (int k = 0; k < Weather.LONG_HOURS; k++) {
			String s = k > 0 ? "," : "";
			int hr = h.get(Calendar.HOUR_OF_DAY), i = k % code.length;
			t.append(s).append('"').append(iso(h, "yyyy-MM-dd'T'HH:mm")).append('"');
			pr.append(s).append(prob[i]);
			am.append(s).append(prob[i] >= 60 ? "1.4" : "0");
			wc.append(s).append(code[i]);
			sn.append(s).append('0');
			te.append(s).append(Math.round(17 + 5 * Math.sin((hr - 9) / 24.0 * 2 * Math.PI)));
			dy.append(s).append(hr >= 7 && hr < 20 ? 1 : 0);
			cl.append(s).append(code[i] < 2 ? 15 : 70);
			wi.append(s).append(12 + i);
			gu.append(s).append(25 + 2 * i);
			h.add(Calendar.HOUR_OF_DAY, 1);
		}
		StringBuilder dt = new StringBuilder(), dx = new StringBuilder(), dn = new StringBuilder(), dc = new StringBuilder(), dp = new StringBuilder(), up = new StringBuilder(), dw = new StringBuilder(), uv = new StringBuilder();
		int[] cd = { 61, 1, 3, 80, 0, 2 }, hi = { 22, 24, 21, 18, 23, 25 }, po = { 80, 5, 20, 70, 0, 10 };
		Calendar day = (Calendar) c.clone();
		for (int k = 0; k < 6; k++) {
			String s = k > 0 ? "," : "", q = iso(day, "yyyy-MM-dd");
			dt.append(s).append('"').append(q).append('"');
			dx.append(s).append(hi[k]);
			dn.append(s).append(hi[k] - 11);
			dc.append(s).append(cd[k]);
			dp.append(s).append(po[k]);
			up.append(s).append('"').append(q).append("T06:48\"");
			dw.append(s).append('"').append(q).append("T19:52\"");
			uv.append(s).append(5);
			day.add(Calendar.DAY_OF_MONTH, 1);
		}
		int hr = c.get(Calendar.HOUR_OF_DAY);
		Weather w = Weather.parse("{\"elevation\":80,\"utc_offset_seconds\":" + c.getTimeZone().getOffset(c.getTimeInMillis()) / 1000
				+ ",\"current\":{\"temperature_2m\":19,\"apparent_temperature\":18,\"weather_code\":2,\"precipitation\":0,\"is_day\":" + (hr >= 7 && hr < 20 ? 1 : 0)
				+ ",\"wind_speed_10m\":14,\"wind_direction_10m\":300,\"soil_temperature_0cm\":16,\"cloud_cover\":55,\"cloud_cover_low\":20,\"cloud_cover_mid\":40}"
				+ ",\"hourly\":{\"time\":[" + t + "],\"precipitation_probability\":[" + pr + "],\"precipitation\":[" + am + "],\"weather_code\":[" + wc + "],\"snowfall\":[" + sn + "],\"temperature_2m\":[" + te
				+ "],\"is_day\":[" + dy + "],\"cloud_cover\":[" + cl + "],\"wind_speed_10m\":[" + wi + "],\"wind_gusts_10m\":[" + gu + "]}"
				+ ",\"daily\":{\"time\":[" + dt + "],\"temperature_2m_max\":[" + dx + "],\"temperature_2m_min\":[" + dn + "],\"weather_code\":[" + dc + "],\"precipitation_probability_max\":[" + dp
				+ "],\"sunrise\":[" + up + "],\"sunset\":[" + dw + "],\"uv_index_max\":[" + uv + "]}}");
		w.humidity = 58;
		w.pressure = 1016;
		w.pressTrend = 0.4;
		w.visibility = 24000;
		w.aqi = 32;
		return w;
	}

	private static Cities.City town() {
		return new Cities.City("București", "București", 44.4323, 26.1063);
	}

	private Weather w() {
		if (w == null) w = made();
		return w;
	}

	private WeatherView main() {
		// The screen reports to the activity; here nothing answers but the map's picture.
		final WeatherView[] v = new WeatherView[1];
		WeatherView.Taps none = (WeatherView.Taps) Proxy.newProxyInstance(DemoScenes.class.getClassLoader(), new Class<?>[] { WeatherView.Taps.class }, new InvocationHandler() {
			public Object invoke(Object p, Method m, Object[] a) {
				if (m.getName().equals("wxMap")) map(v[0], (Integer) a[0], (Integer) a[1]);
				Class<?> r = m.getReturnType();
				return r == boolean.class ? (Object) false : r == float.class ? (Object) 0.5f : r == int.class ? (Object) 0 : null;
			}
		});
		v[0] = new WeatherView(d.a, none);
		v[0].setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS); // the card says what it is
		Screen s = v[0].screen;
		s.dark = dark;
		s.T = new Texts(Lang.apply(d.a));
		s.city = town();
		s.unitF = Region.imperial(d.a, appTown());
		s.clk12 = Region.clk12(d.a, appTown());
		s.w = w();
		s.aqi = w().aqi;
		s.fetched = System.currentTimeMillis();
		s.now = Calendar.getInstance();
		s.batt = 82;
		s.pages = 1;
		s.tabNames = new String[] { s.city.name };
		s.hasCompass = true;
		s.warns = new ArrayList<Warnings.Warn>();
		String[] type = { "wind", "rain" };
		for (int k = 0; k < 2; k++) {
			Warnings.Warn x = new Warnings.Warn();
			x.level = 2 - k;
			x.type = type[k];
			x.from = System.currentTimeMillis() - 3600000L;
			x.until = System.currentTimeMillis() + (9 + k) * 3600000L;
			s.warns.add(x);
		}
		return v[0];
	}

	private Cities.City appTown() {
		Cities.City c = Cities.City.fromKey(Fetcher.prefs(d.a).getString("city", ""));
		return c == null ? town() : c;
	}

	/** The part of step S on the main screen, in window pixels. */
	RectF rect(Tour.Step s, float bottom) {
		return weather == null ? null : part(weather, s.mark, bottom);
	}

	/** The part M of the main screen WEATHER (window pixels; null while it is not drawn). */
	static RectF part(WeatherView weather, String m, float bottom) {
		Screen q = weather.screen;
		boolean up = weather.getWidth() < weather.getHeight();
		if (m.equals("help")) return weather.part(q.helpArea, false, bottom);
		if (m.equals("now")) return weather.part(q.nowFull[2] > 0 ? q.nowFull : q.nowArea, up, bottom);
		if (m.equals("towns")) return weather.part(q.btnTowns, false, bottom);
		if (m.equals("nav")) return weather.part(q.btnNav, false, bottom);
		if (m.equals("menu")) return weather.part(q.btnMenu, false, bottom);
		if (m.equals("updated")) return weather.part(q.updArea, false, bottom);
		if (m.equals("alerts")) return weather.part(q.alertsFull, up, bottom);
		if (m.equals("hours")) return weather.part(q.hoursFull, true, bottom);
		if (m.equals("info")) return weather.part(q.infoBox, true, bottom);
		if (m.equals("map")) return weather.part(q.wxArea, true, bottom);
		if (m.equals("days")) return weather.part(q.daysBox, true, bottom);
		if (m.equals("foot")) {
			RectF a = weather.part(q.btnCity, false, bottom), b = weather.part(q.btnSensor, false, bottom);
			if (a == null || b == null) return null;
			a.union(b);
			return a;
		}
		return null;
	}

	// --- Drawing helpers -------------------------------------------------------------------------------

	private LinearLayout row() {
		LinearLayout r = new LinearLayout(d.a);
		r.setGravity(Gravity.CENTER_VERTICAL);
		return r;
	}

	private static LinearLayout.LayoutParams part(int left) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		l.leftMargin = left;
		return l;
	}

	private View icon(String name, int color, int side) {
		View v = new View(d.a);
		v.setBackground(new LineIcon(name, color));
		v.setLayoutParams(new LinearLayout.LayoutParams(d.px(side), d.px(side)));
		return v;
	}

	private View toggle(final boolean on) {
		View v = new View(d.a) {
			final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float w = getWidth(), h = getHeight();
				p.setColor(on ? Theme.pastel(dark) : Theme.veil(dark, dark ? 0.2f : 0.16f));
				c.drawRoundRect(0, 0, w, h, h / 2, h / 2, p);
				p.setColor(dark ? Theme.page(true) : 0xFFFFFFFF);
				c.drawCircle(on ? w - h / 2 : h / 2, h / 2, h / 2 - 3.5f * d.dp, p);
			}
		};
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(d.px(48), d.px(28));
		l.leftMargin = d.px(10);
		v.setLayoutParams(l);
		return v;
	}

	/** A setting: its icon (or null), its name, the line under it and a view at the end (or null). */
	private LinearLayout setting(String icon, String head, String sub, View end) {
		LinearLayout r = row();
		r.setPadding(0, d.px(8), 0, d.px(8));
		if (icon != null) {
			View i = icon(icon, accent, 24);
			((LinearLayout.LayoutParams) i.getLayoutParams()).rightMargin = d.px(14);
			r.addView(i);
		}
		LinearLayout t = d.col();
		t.addView(d.t(head, 16, true, ink));
		if (sub != null) t.addView(d.t(sub, 13, false, dim));
		r.addView(t, part(0));
		if (end != null) r.addView(end);
		return r;
	}

	/** The options side by side, the first one chosen. */
	private LinearLayout segments(String... n) {
		LinearLayout r = row();
		r.setPadding(d.px(4), d.px(4), d.px(4), d.px(4));
		r.setBackground(Glass.pill(Glass.disc(dark), 0, d.px(18), d.dp));
		for (int i = 0; i < n.length; i++) {
			TextView x = d.t(n[i], 13.5f, true, i == 0 ? Theme.onPastel(dark) : dim);
			x.setGravity(Gravity.CENTER);
			x.setPadding(d.px(6), d.px(7), d.px(6), d.px(7));
			if (i == 0) x.setBackground(Glass.pill(Theme.pastel(dark), 0, d.px(15), d.dp));
			r.addView(x, part(0));
		}
		return r;
	}

	/** A button: 0 plain, 1 the main one (filled), 2 red. */
	private TextView button(String s, int kind) {
		int red = dark ? 0xFFEF4444 : 0xFFDC2626;
		FitText b = new FitText(d.a, 2, 0.6f);
		b.setText(s);
		b.setTextSize(15 * d.fs);
		b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
		b.setTextColor(kind == 1 ? Tour.onAccent(accent) : kind == 2 ? red : ink);
		b.setGravity(Gravity.CENTER);
		b.setPadding(d.px(10), d.px(12), d.px(10), d.px(12));
		b.setBackground(Glass.pill(kind == 1 ? accent : d.card, kind == 1 ? 0 : kind == 2 ? red : d.edge, d.px(24), d.dp));
		return b;
	}

	private String far(double km) {
		boolean mi = Region.imperial(d.a, appTown());
		return String.format(Locale.US, "%.1f", mi ? km * 0.621371 : km).replace('.', Tr.dot()) + (mi ? " mi" : " km");
	}

	// --- The screens -----------------------------------------------------------------------------------

	/** Draws screen K over the whole SCREEN (the main screen) or in the page C. */
	void draw(int k, FrameLayout screen, LinearLayout c) {
		weather = null;
		if (k == MAIN) {
			weather = main();
			weather.band(d.band());
			screen.addView(weather, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		} else if (k == SETTINGS) settings(c);
		else if (k == HOME) home(c);
		else if (k == WIDGET) widget(c);
		else if (k == POSITION) position(c);
		else if (k == NAVIGATION) guidance(c);
		else if (k == TRAIL) trail(c);
		else back(c);
	}

	private void title(LinearLayout c, String s) {
		c.addView(d.t(s, 22, true, ink));
	}

	private void settings(LinearLayout c) {
		title(c, Tr.t("Settings", "Setări"));
		c.addView(d.t(Tr.t("Alerts & behaviour", "Alerte & Comportament").toUpperCase(), 13, true, dim), d.gap(16));
		LinearLayout b = d.box();
		b.addView(setting("locate", Tr.t("Auto location", "Localizare auto"), Tr.t("Follows your position by GPS", "Actualizează poziția prin GPS"), toggle(true)));
		b.addView(Tour.mark(setting("bell", Tr.t("Notifications", "Notificări"), Tr.t("Rain, snow, warnings, earthquakes, updates", "Ploaie, ninsoare, avertizări, cutremure, actualizări"), toggle(true)), "bell"));
		b.addView(setting("widget", Tr.t("Widgets", "Widget-uri"), Tr.t("Town, background, colours", "Localitate, fundal, culori"), icon("chevron", dim, 22)));
		c.addView(b, d.gap(6));
		c.addView(d.t(Tr.t("Preferences & display", "Preferințe & Afișaj").toUpperCase(), 13, true, dim), d.gap(18));
		LinearLayout q = d.box();
		boolean f = Region.imperial(d.a, appTown()), h12 = Region.clk12(d.a, appTown());
		q.addView(setting("thermo", Tr.t("Temperature", "Temperatură"), f ? "°F" : "°C", icon("chevron", dim, 22)));
		q.addView(setting("clock", Tr.t("Clock", "Ceas"), h12 ? "12 h" : "24 h", icon("chevron", dim, 22)));
		q.addView(setting("globe", Tr.t("Display language", "Limbă afișaj"), Tr.name(Lang.apply(d.a)), icon("chevron", dim, 22)));
		q.addView(setting("palette", Tr.t("Theme", "Temă"), null, null));
		LinearLayout dots = row();
		for (int i = 0; i < Theme.NAMES.length; i++) {
			View o = new View(d.a);
			o.setBackground(Glass.pill(Theme.swatch(i, dark), i == 0 ? ink : d.edge, d.px(14), d.dp));
			LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(d.px(28), d.px(28));
			l.rightMargin = d.px(12);
			dots.addView(o, l);
		}
		q.addView(dots, d.gap(2));
		c.addView(Tour.mark(q, "prefs"), d.gap(6));
		LinearLayout hb = d.box();
		hb.addView(setting("help", Tr.t("Help", "Ajutor"), Tr.t("Start here", "Începe aici"), icon("chevron", dim, 22)));
		c.addView(Tour.mark(hb, "helppage"), d.gap(12));
	}

	// The widgets are drawn by the app, as on the phone's home screen.

	private Widget.Data data(int... levels) {
		Widget.Data x = new Widget.Data();
		x.w = w();
		x.en = Lang.en(d.a);
		x.T = new Texts(Lang.apply(d.a));
		x.unitF = Region.imperial(d.a, appTown());
		x.clk12 = Region.clk12(d.a, appTown());
		x.c = town();
		x.levels = levels;
		return x;
	}

	private ImageView picture(int kind, int wdp, int hdp, boolean bg, int... levels) {
		Widget.Set st = new Widget.Set();
		st.bg = bg;
		st.alpha = 75;
		st.font = bg ? "auto" : "white";
		ImageView v = new ImageView(d.a);
		v.setAdjustViewBounds(true);
		v.setScaleType(ImageView.ScaleType.FIT_CENTER);
		Bitmap b = Widget.render(d.a, data(levels), st, wdp, hdp, d.dp, kind);
		v.setImageBitmap(b);
		return v;
	}

	private void wall(View v) {
		GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] { 0xFF4B5A6B, 0xFF22262C, 0xFF6B4A55 });
		g.setCornerRadius(22 * d.dp);
		v.setBackground(g);
	}

	private void home(LinearLayout c) {
		int wide = Math.min(d.room() - 32, 400), half = (wide - 12) / 2;
		LinearLayout h = d.col();
		wall(h);
		h.setPadding(d.px(16), d.px(18), d.px(16), d.px(18));
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(d.px(wide), d.px(wide / 2));
		h.addView(Tour.mark(picture(6, wide, wide / 2, true), "list"), l);
		LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(d.px(wide), d.px(wide / 4));
		l2.topMargin = d.px(16);
		h.addView(Tour.mark(picture(1, wide, wide / 4, true, 2, 1), "codes"), l2);
		LinearLayout r = row();
		r.addView(picture(0, half, half, true), new LinearLayout.LayoutParams(d.px(half), d.px(half)));
		LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(d.px(half), d.px(half));
		l3.leftMargin = d.px(12);
		r.addView(picture(0, half, half, false), l3);
		LinearLayout.LayoutParams l4 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		l4.topMargin = d.px(16);
		h.addView(r, l4);
		LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		hl.gravity = Gravity.CENTER_HORIZONTAL;
		c.addView(Tour.mark(h, "home"), hl);
	}

	private void widget(LinearLayout c) {
		title(c, Tr.t("Widget settings", "Setări widget"));
		int wide = Math.min(d.room() - 32, 320);
		FrameLayout v = new FrameLayout(d.a);
		wall(v);
		v.setPadding(d.px(16), d.px(14), d.px(16), d.px(14));
		v.addView(picture(6, wide, wide / 2, true), new FrameLayout.LayoutParams(d.px(wide), d.px(wide / 2), Gravity.CENTER));
		c.addView(Tour.mark(v, "preview"), d.gap(12));
		LinearLayout t = d.box();
		t.addView(setting(null, Tr.t("Widget town", "Localitatea widgetului"), Tr.t("Follows my position", "Urmează poziția mea"), icon("chev-up", dim, 22)));
		t.addView(segments(Tr.t("Follow my position", "Urmează poziția mea"), Tr.t("Stay on the town chosen", "Rămâne pe localitatea aleasă")), d.gap(4));
		c.addView(Tour.mark(t, "town"), d.gap(12));
		LinearLayout s = d.box();
		s.addView(setting(null, Tr.t("Show the weather", "Afișare starea vremii"), null, null));
		s.addView(segments(Tr.t("Daily forecast", "Prognoză zilnică"), Tr.t("Hourly forecast", "Prognoză orară")), d.gap(2));
		c.addView(s, d.gap(10));
		LinearLayout b = d.box();
		LinearLayout bg = d.col();
		bg.addView(setting(null, Tr.t("Background", "Fundal"), Tr.t("Transparency: ", "Transparență: ") + "25%", toggle(true)));
		bg.addView(new View(d.a) {
			final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas cv) {
				float w = getWidth(), h = getHeight(), r = 9 * d.dp;
				p.setStrokeWidth(4 * d.dp);
				p.setStrokeCap(Paint.Cap.ROUND);
				p.setColor(Theme.veil(dark, 0.25f));
				cv.drawLine(r, h / 2, w - r, h / 2, p);
				p.setColor(accent);
				cv.drawLine(r, h / 2, w * 0.25f, h / 2, p);
				cv.drawCircle(w * 0.25f, h / 2, r, p);
			}
		}, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d.px(28)));
		b.addView(Tour.mark(bg, "background"));
		LinearLayout co = d.col();
		co.addView(setting(null, Tr.t("Colours", "Culori"), Tr.t("By the weather", "După vreme"), icon("chev-up", dim, 22)));
		String[] n = { Tr.t("By the weather", "După vreme"), Tr.t("Match the phone's settings", "Potrivire la setările telefonului"), Tr.t("Widget theme", "Temă widget"), Tr.t("Dark", "Închis") };
		for (int i = 0; i < n.length; i++) co.addView(d.t((i == 0 ? "●  " : "○  ") + n[i], 14.5f, i == 0, i == 0 ? accent : ink), d.gap(6));
		b.addView(Tour.mark(co, "colours"), d.gap(8));
		b.addView(Tour.mark(setting(null, Tr.t("Text colour", "Culoare font"), Tr.t("Automatic", "Automat"), icon("chev-down", dim, 22)), "font"), d.gap(8));
		b.addView(Tour.mark(setting(null, Tr.t("Weather decoration", "Decor după vreme"), null, toggle(true)), "decor"));
		b.addView(Tour.mark(setting(null, Tr.t("Tap on the widget", "Atingerea widget-ului"), Tr.t("Opens the app", "Deschide aplicația"), icon("chev-down", dim, 22)), "tap"));
		c.addView(b, d.gap(10));
		LinearLayout r = row();
		r.addView(button(Tr.t("Cancel", "Anulare"), 0), part(0));
		r.addView(button(Tr.t("Save", "Salvare"), 1), part(d.px(10)));
		c.addView(Tour.mark(r, "save"), d.gap(14));
	}

	// --- The map ---------------------------------------------------------------------------------------

	/** A made-up map: fields, a river, roads; KIND 0 the position, 1 the way to a town, 2 the trail, 3 the way back, 4 the weather map. */
	private void paintMap(Canvas c, float w, float h, int kind) {
		float dp = d.dp;
		Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		c.drawColor(dark ? 0xFF1C2620 : 0xFFE6EFDD);
		p.setColor(dark ? 0xFF25332A : 0xFFD3E4C5);
		c.drawRect(0, 0, w * 0.34f, h * 0.45f, p);
		c.drawRect(w * 0.62f, h * 0.55f, w, h, p);
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeCap(Paint.Cap.ROUND);
		p.setStrokeJoin(Paint.Join.ROUND);
		p.setStrokeWidth(9 * dp);
		p.setColor(dark ? 0xFF1F4560 : 0xFFA9D3EE);
		Path r = new Path();
		r.moveTo(0, h * 0.82f);
		r.cubicTo(w * 0.3f, h * 0.66f, w * 0.4f, h * 0.98f, w, h * 0.86f);
		c.drawPath(r, p);
		Path road = new Path();
		road.moveTo(w * 0.24f, h * 0.70f);
		road.lineTo(w * 0.42f, h * 0.58f);
		road.lineTo(w * 0.52f, h * 0.36f);
		road.lineTo(w * 0.80f, h * 0.20f);
		Path road2 = new Path();
		road2.moveTo(w * 0.42f, h * 0.58f);
		road2.lineTo(w, h * 0.62f);
		for (Path q : new Path[] { road2, road }) {
			p.setStrokeWidth(7 * dp);
			p.setColor(dark ? 0xFF4A5560 : 0xFFC3C9CE);
			c.drawPath(q, p);
			p.setStrokeWidth(5 * dp);
			p.setColor(dark ? 0xFF6A7681 : 0xFFFFFFFF);
			c.drawPath(q, p);
		}
		int teal = dark ? 0xFF4FD1C5 : 0xFF0E8C8C;
		float mx = w * 0.42f, my = h * 0.58f;
		if (kind == 4) {
			p.setStyle(Paint.Style.FILL);
			int[] rain = { 0x5538BDF8, 0x662563EB };
			for (int i = 0; i < 2; i++) {
				p.setColor(rain[i]);
				c.drawOval(w * (0.45f + 0.08f * i), h * (0.08f + 0.06f * i), w * (0.95f - 0.08f * i), h * (0.56f - 0.06f * i), p);
			}
		} else if (kind == 1) {
			p.setStrokeWidth(5 * dp);
			p.setColor(accent);
			Path q = new Path();
			q.moveTo(mx, my);
			q.lineTo(w * 0.52f, h * 0.36f);
			q.lineTo(w * 0.80f, h * 0.20f);
			c.drawPath(q, p);
			CompassPanel.houseMark(c, p, w * 0.80f, h * 0.17f, 12 * dp, CompassPanel.TOWN_COL[0], d.card);
		} else if (kind >= 2) {
			float[][] t = { { 0.80f, 0.20f }, { 0.64f, 0.29f }, { 0.52f, 0.36f }, { 0.46f, 0.49f } };
			p.setStrokeWidth(4 * dp);
			p.setColor(teal);
			p.setPathEffect(new DashPathEffect(new float[] { 2 * dp, 8 * dp }, 0));
			Path q = new Path();
			q.moveTo(w * t[0][0], h * t[0][1]);
			for (int i = 1; i < t.length; i++) q.lineTo(w * t[i][0], h * t[i][1]);
			q.lineTo(mx, my);
			c.drawPath(q, p);
			p.setPathEffect(null);
			p.setStyle(Paint.Style.FILL);
			p.setTextAlign(Paint.Align.CENTER);
			p.setTextSize(12 * dp);
			p.setFakeBoldText(true);
			for (int i = 0; i < t.length; i++) {
				p.setColor(teal);
				c.drawCircle(w * t[i][0], h * t[i][1], 11 * dp, p);
				p.setColor(dark ? 0xFF0A1020 : 0xFFFFFFFF);
				c.drawText("" + (i + 1), w * t[i][0], h * t[i][1] + 4.3f * dp, p);
			}
		}
		p.setStyle(Paint.Style.FILL);
		p.setColor(0x331E88E5);
		c.drawCircle(mx, my, 24 * dp, p);
		p.setColor(0xFFFFFFFF);
		c.drawCircle(mx, my, 10 * dp, p);
		p.setColor(0xFF1E88E5);
		c.drawCircle(mx, my, 7.5f * dp, p);
	}

	/** The weather map's picture on the demonstration's main screen. */
	private void map(WeatherView v, int w, int h) {
		if (v == null || w <= 0 || h <= 0 || v.getParent() == null) return;
		Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		paintMap(new Canvas(b), w, h, 4);
		AndroidGfx.live.put(WxMap.PIC, b);
		v.screen.wxPicW = w;
		v.screen.wxPicH = h;
		v.invalidate();
	}

	private FrameLayout mapBox(LinearLayout c, final int kind, String head) {
		FrameLayout m = new FrameLayout(d.a);
		m.addView(new View(d.a) {
			@Override
			protected void onDraw(Canvas cv) {
				cv.save();
				Path q = new Path();
				q.addRoundRect(new RectF(0, 0, getWidth(), getHeight()), d.px(18), d.px(18), Path.Direction.CW);
				cv.clipPath(q);
				paintMap(cv, getWidth(), getHeight(), kind);
				cv.restore();
			}
		}, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		title(c, head);
		LinearLayout.LayoutParams l = d.gap(12);
		l.height = d.px(d.low() ? 200 : 250);
		c.addView(m, l);
		return m;
	}

	/** A round button on the map at the left, N-th from the bottom. */
	private View round(final String text, final String icon, final int fill, final int color) {
		return new View(d.a) {
			final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float w = getWidth(), r = w / 2;
				p.setStyle(Paint.Style.FILL);
				p.setColor(fill);
				c.drawCircle(r, r, r - d.dp, p);
				if (text != null) {
					p.setColor(color);
					p.setTextAlign(Paint.Align.CENTER);
					p.setFakeBoldText(true);
					p.setTextSize(r * 0.62f);
					c.drawText(text, r, r + r * 0.22f, p);
				} else {
					float s = w * 0.5f / 24;
					c.translate(r - 12 * s, r - 12 * s);
					c.scale(s, s);
					LineIcon.draw(c, p, icon, color);
				}
			}
		};
	}

	private static final int RED = 0xFFD32F2F;

	private LinearLayout sheet(LinearLayout c) {
		LinearLayout s = d.box();
		c.addView(s, d.gap(10));
		return s;
	}

	private void position(LinearLayout c) {
		FrameLayout m = mapBox(c, 0, Tr.t("Your position", "Poziția ta"));
		FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(d.px(56), d.px(56), Gravity.BOTTOM | Gravity.LEFT);
		sl.setMargins(d.px(12), 0, 0, d.px(12));
		m.addView(round("SOS", null, RED, 0xFFFFFFFF), sl);
		LinearLayout s = sheet(c);
		FrameLayout g = new FrameLayout(d.a);
		View line = new View(d.a);
		line.setBackground(Glass.pill(Glass.alpha(dim, 0.75f), 0, d.px(3), d.dp));
		g.addView(line, new FrameLayout.LayoutParams(d.px(52), d.px(5), Gravity.CENTER));
		LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(d.px(120), d.px(24));
		gl.gravity = Gravity.CENTER_HORIZONTAL;
		s.addView(Tour.mark(g, "grab"), gl);
		LinearLayout p = d.col();
		p.addView(d.t(Tr.t("YOU ARE ON", "EȘTI PE"), 12.5f, true, dim));
		p.addView(d.t("DN3", 26, true, ink));
		p.addView(d.t("±6 m", 13.5f, false, dim));
		LinearLayout q = d.box();
		q.addView(d.t(Tr.t("GPS COORDINATES", "COORDONATE GPS"), 12, true, dim));
		q.addView(d.t("44" + Tr.dot() + "41250° N  26" + Tr.dot() + "31480° E", 17, true, ink));
		p.addView(q, d.gap(8));
		s.addView(Tour.mark(p, "position"));
		s.addView(Tour.mark(button(Tr.t("Navigation to the nearest town", "Navigare spre cea mai apropiată localitate"), 1), "go"), d.gap(12));
		s.addView(button(Tr.t("My trail · none yet", "Urma mea · nicio urmă încă"), 0), d.gap(10));
		s.addView(Tour.mark(button(Tr.t("Save the zone (offline)", "Salvează zona (fără internet)"), 0), "zone"), d.gap(10));
	}

	private void guidance(LinearLayout c) {
		FrameLayout m = mapBox(c, 1, Tr.t("Navigation", "Navigare"));
		LinearLayout two = d.col();
		two.addView(round(null, "plane", d.card, ink), new LinearLayout.LayoutParams(d.px(50), d.px(50)));
		LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(d.px(50), d.px(50));
		cl.topMargin = d.px(8);
		String em = ro.meteoalarm.android.core.Emergency.of(appTown().country)[0];
		two.addView(round(em, null, RED, 0xFFFFFFFF), cl);
		FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.LEFT);
		tl.setMargins(d.px(12), 0, 0, d.px(12));
		m.addView(Tour.mark(two, "call"), tl);
		LinearLayout s = sheet(c);
		LinearLayout near = d.col();
		LinearLayout r = row();
		String[] n = { "Fundeni", "Dobroești", "Cernica" };
		double[] km = { 2.4, 3.8, 5.1 };
		for (int i = 0; i < 3; i++) {
			LinearLayout b = d.col();
			b.setPadding(d.px(8), d.px(8), d.px(6), d.px(8));
			int col = CompassPanel.TOWN_COL[i];
			b.setBackground(Glass.pill(i == 0 ? Glass.alpha(col, dark ? 0.22f : 0.16f) : d.card, i == 0 ? accent : d.edge, d.px(12), d.dp));
			FitText x = new FitText(d.a, 1000, 0.6f).one(0.6f);
			x.setText(n[i]);
			x.setTextSize(14 * d.fs);
			x.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
			x.setTextColor(ink);
			b.addView(x);
			b.addView(d.t(far(km[i]), 13, false, dim));
			r.addView(b, part(i == 0 ? 0 : d.px(8)));
		}
		near.addView(r);
		near.addView(d.t(far(2.4) + " " + Tr.t("on the way", "pe drum") + " · 30 min " + Tr.t("on foot", "pe jos") + " · " + CompassPanel.dir8(48) + " 48°", 14, true, ink), d.gap(10));
		s.addView(Tour.mark(near, "near"));
		LinearLayout b = row();
		b.addView(button(Tr.t("My trail", "Urma mea"), 0), part(0));
		b.addView(Tour.mark(button(Tr.t("Stop the guidance", "Oprește ghidarea"), 2), "stop"), part(d.px(10)));
		s.addView(b, d.gap(12));
	}

	private void trail(LinearLayout c) {
		Tour.mark(mapBox(c, 2, Tr.t("My trail", "Urma mea")), "trail");
		LinearLayout s = sheet(c);
		s.addView(d.t(Tr.t("YOUR TRAIL · SAVED ON THE PHONE", "URMA TA · SALVATĂ ÎN TELEFON"), 12.5f, true, dim));
		s.addView(d.t(String.format(Locale.US, Tr.t("%s points · %s", "%s puncte · %s"), 4, far(3.2)), 22, true, ink));
		s.addView(d.t(Tr.t("Touch a point to go back to it", "Atinge un punct ca să te întorci la el"), 14, false, dim), d.gap(4));
		LinearLayout b = row();
		b.addView(button(Tr.t("Close", "Închide"), 0), part(0));
		b.addView(Tour.mark(button(Tr.t("Delete the trail", "Șterge urma"), 2), "delete"), part(d.px(10)));
		s.addView(b, d.gap(12));
	}

	private void back(LinearLayout c) {
		int ok = dark ? 0xFF22C55E : 0xFF15803D;
		LinearLayout all = d.col();
		LinearLayout t = d.box();
		t.setBackground(Glass.pill(Glass.alpha(ok, 0.16f), ok, d.px(16), d.dp));
		t.addView(d.t(Tr.t("YOU ARE ON THE RIGHT WAY", "EȘTI PE CALEA CORECTĂ"), 16, true, ok));
		mapBox(all, 3, Tr.t("My trail", "Urma mea"));
		all.addView(t, 1, d.gap(12));
		LinearLayout s = sheet(all);
		s.addView(d.t(Tr.t("TARGET · YOUR TRAIL", "ȚINTĂ · URMA TA"), 12.5f, true, dim));
		s.addView(d.t(far(1.6), 26, true, ink));
		s.addView(d.t("20 min " + Tr.t("on foot", "pe jos"), 14, false, dim));
		c.addView(Tour.mark(all, "back"));
		LinearLayout b = row();
		b.addView(button(Tr.t("Screen off", "Ecran stins"), 0), part(0));
		b.addView(button(Tr.t("Stop going back", "Oprește întoarcerea"), 2), part(d.px(10)));
		c.addView(b, d.gap(12));
	}
}
