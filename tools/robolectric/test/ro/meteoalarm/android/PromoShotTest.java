package ro.meteoalarm.android;

import android.app.Activity;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import ro.meteoalarm.android.core.Quakes;
import ro.meteoalarm.android.core.Screen;
import ro.meteoalarm.android.core.Warnings;
import ro.meteoalarm.android.core.Weather;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * v2.344: draws the two screens of the picture sent with "Send the app" (the main screen with warnings and the
 * Earthquakes page) with sample data, on the real MainActivity. The third one, the emergency map, comes from
 * NavShotTest (screen "trail"). Not part of the app. See share-picture.py.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class PromoShotTest {
	static Object get(Object o, String f) throws Exception {
		Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		return x.get(o);
	}

	static void set(Object o, String f, Object v) throws Exception {
		Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		x.set(o, v);
	}

	static void shot(View v, int w, int h, String out) throws Exception {
		for (int i = 0; i < 2; i++) {
			v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
			v.layout(0, 0, w, h);
			org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
		}
		Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		v.draw(new Canvas(b));
		FileOutputStream f = new FileOutputStream(out);
		b.compress(Bitmap.CompressFormat.PNG, 100, f);
		f.close();
	}

	static String quake(double la, double lo, double depth, double mag, long at, String region, String id) {
		SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.S'Z'", Locale.US);
		iso.setTimeZone(TimeZone.getTimeZone("UTC"));
		return "{\"type\":\"Feature\",\"properties\":{\"lat\":" + la + ",\"lon\":" + lo + ",\"depth\":" + depth + ",\"mag\":" + mag
				+ ",\"magtype\":\"ml\",\"time\":\"" + iso.format(new Date(at)) + "\",\"flynn_region\":\"" + region + "\",\"unid\":\"" + id + "\"}}";
	}

	static String list(String... q) {
		return "{\"type\":\"FeatureCollection\",\"features\":[" + String.join(",", q) + "]}";
	}

	@Test
	public void run() throws Exception {
		TimeZone.setDefault(TimeZone.getTimeZone("Europe/Bucharest"));
		int w = 1080, h = 2340;
		String lang = System.getProperty("lang", "ro");
		RuntimeEnvironment.setQualifiers((lang.equals("ro") ? "ro-rRO" : "en-rUS") + "-w360dp-h780dp-port-xxhdpi");
		Locale.setDefault(lang.equals("ro") ? new Locale("ro", "RO") : Locale.UK);
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(RuntimeEnvironment.getApplication().getAssets(), System.getProperty("apk"));
		org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
		m.invoke(c.get().getAssets(), System.getProperty("apk"));
		MainActivity a = c.create().get();
		String out = System.getProperty("out", "/tmp/share");
		View root = ((android.view.ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
		WeatherView view = (WeatherView) get(a, "view");
		Screen s = view.screen;
		// the picture shows a day-time screen: 14:05 today
		Calendar at = Calendar.getInstance();
		at.set(Calendar.HOUR_OF_DAY, 14);
		at.set(Calendar.MINUTE, 5);
		long now = at.getTimeInMillis();
		s.dark = false;
		s.city = ((ro.meteoalarm.android.core.Cities) get(a, "cities")).find("București");
		s.clk12 = false;
		s.unitF = false;
		s.w = Weather.parse(new String(java.nio.file.Files.readAllBytes(new java.io.File(System.getProperty("forecast")).toPath()), "UTF-8"));
		s.pollenLvl = 0;
		s.warns = new ArrayList<Warnings.Warn>();
		for (int k = 0; k < 2; k++) {
			Warnings.Warn q = new Warnings.Warn();
			q.level = k == 0 ? 2 : 1;
			q.type = k == 0 ? "wind" : "rain";
			q.from = now - 3600000;
			q.until = now + (8 + k) * 3600000L;
			s.warns.add(q);
		}
		s.batt = 82;
		s.fetched = now;
		s.now = at;
		view.invalidate();
		shot(root, w, h, out + "-main.png");

		// the Earthquakes page, its two lists as if just downloaded
		Method shown = MainActivity.class.getDeclaredMethod("shownTown");
		shown.setAccessible(true);
		long hr = 3600000L;
		set(a, "quakesKey", ((ro.meteoalarm.android.core.Cities.City) shown.invoke(a)).key());
		set(a, "quakesCountry", list(quake(45.68, 26.58, 128, 3.2, now - 120 * hr, "ROMANIA", "a"), quake(45.6, 26.5, 95, 2.3, now - 70 * hr, "ROMANIA", "b"),
				quake(45.51, 26.3, 140, 2.1, now - 120 * hr, "ROMANIA", "c")));
		set(a, "quakesEurope", list(quake(37.9, 22.9, 10, 3.1, now - 30 * hr, "GREECE", "d"), quake(38.3, 38.2, 7, 2.9, now - 34 * hr, "EASTERN TURKEY", "e"),
				quake(42.8, 13.2, 9, 2.7, now - 38 * hr, "CENTRAL ITALY", "f"), quake(42.6, 25.5, 10, 2.5, now - 45 * hr, "BULGARIA", "g")));
		set(a, "quakesAt", now);
		Method q = MainActivity.class.getDeclaredMethod("showQuakes");
		q.setAccessible(true);
		q.invoke(a);
		view.setVisibility(View.INVISIBLE);
		shot(root, w, h, out + "-quakes.png");

		// sample parcels, then the parcels screen
		android.content.Context ctx = RuntimeEnvironment.getApplication();
		String[][] ps = { { "La Stejar", "wheat" }, { "Lunca", "maize" }, { "Dealul Mare", "sunflower" }, { "Valea Nucilor", "rapeseed" } };
		for (int k = 0; k < ps.length; k++) {
			Parcels.Parcel p = new Parcels.Parcel();
			p.id = 1000 + k;
			p.name = ps[k][0];
			p.lat = 44.20 + k * 0.01;
			p.lon = 27.33 + k * 0.01;
			p.alerts = true;
			p.crop = ps[k][1];
			p.ctype = ro.meteoalarm.android.core.Agro.crop(p.crop) == null ? -1 : ro.meteoalarm.android.core.Agro.crop(p.crop).type;
			p.sow = (p.crop.equals("wheat") || p.crop.equals("rapeseed")) ? "2026-10-05" : "2026-04-20";
			Parcels.put(ctx, p);
		}
		org.robolectric.android.controller.ActivityController<FarmActivity> fc = Robolectric.buildActivity(FarmActivity.class);
		m.invoke(fc.get().getAssets(), System.getProperty("apk"));
		FarmActivity f = fc.create().start().resume().visible().get();
		shot(((android.view.ViewGroup) f.findViewById(android.R.id.content)).getChildAt(0), w, h, out + "-parcels.png");
	}
}
