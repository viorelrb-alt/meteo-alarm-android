package ro.meteoalarm.android;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.location.Location;
import android.location.LocationManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import ro.meteoalarm.android.core.Cities;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** v3.032.06: the six corrections from the Log of the trip to Italy, with the servers answered from here. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class TravelTest {
	/** Part of the address to its answer; not here: HTTP 500. Shared with Robolectric's own class loader, as the URL factory is one for the whole JVM. */
	static final Map<String, String> net = shared("net", new HashMap<String, String>());
	static final List<String> asked = shared("asked", Collections.synchronizedList(new ArrayList<String>()));

	@SuppressWarnings("unchecked")
	private static synchronized <T> T shared(String k, T now) {
		Object o = System.getProperties().get("travel." + k);
		if (o == null) System.getProperties().put("travel." + k, o = now);
		return (T) o;
	}

	static {
		if (shared("set", new boolean[1])[0]) System.out.println();
		else URL.setURLStreamHandlerFactory(new URLStreamHandlerFactory() {
			public URLStreamHandler createURLStreamHandler(String p) {
				if (!p.startsWith("http")) return null;
				return new URLStreamHandler() {
					protected URLConnection openConnection(final URL u) {
						asked.add(u.toString());
						String a = null;
						for (Map.Entry<String, String> e : net.entrySet()) if (u.toString().contains(e.getKey())) a = e.getValue();
						final String x = a;
						return new HttpURLConnection(u) {
							public int getResponseCode() { return x == null ? 500 : 200; }
							public InputStream getInputStream() throws IOException { if (x == null) throw new IOException("500"); return new ByteArrayInputStream(x.getBytes("UTF-8")); }
							public InputStream getErrorStream() { return null; }
							public void disconnect() { }
							public boolean usingProxy() { return false; }
							public void connect() { }
						};
					}
				};
			}
		});
		shared("set", new boolean[1])[0] = true;
	}

	private Context app;
	private boolean screen;

	static void ok(boolean b, String what) {
		System.out.println("\n" + (b ? "CHECK ok   " : "CHECK FAIL ") + what);
		if (!b) throw new AssertionError(what);
	}

	private static String at(long t) {
		SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss+00:00", Locale.US);
		f.setTimeZone(TimeZone.getTimeZone("UTC"));
		return f.format(new Date(t));
	}

	private static String feed(String area) {
		long now = System.currentTimeMillis(), from = now - now % 3600000L;
		return "<feed><entry><cap:areaDesc>" + area + "</cap:areaDesc><cap:onset>" + at(from) + "</cap:onset><cap:expires>" + at(from + 86400000L)
				+ "</cap:expires><title>Yellow Wind Warning issued for " + area + "</title></entry></feed>";
	}

	private static java.lang.reflect.Method assets;

	/** The tests with the whole app (screen) and those without run in two JVMs: the app's threads go on after a test and would write in its Log. */
	private void begin() throws Exception {
		org.junit.Assume.assumeTrue(screen == Boolean.getBoolean("screen"));
		net.clear();
		asked.clear();
		app = RuntimeEnvironment.getApplication();
		Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS", "android.permission.ACCESS_FINE_LOCATION",
				"android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_BACKGROUND_LOCATION");
		java.lang.reflect.Field la = Log.class.getDeclaredField("app"); // each test has files of its own
		la.setAccessible(true);
		la.set(null, null);
		assets = android.content.res.AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		assets.setAccessible(true);
		assets.invoke(app.getAssets(), System.getProperty("apk"));
		Shadows.shadowOf(app.getPackageManager()).getInternalMutablePackageInfo(app.getPackageName()).versionName = "3.032.06";
		Fetcher.prefs(app).edit().putLong("updWeek", System.currentTimeMillis()).putString("updDailyVer", "3.032.06").commit();
		Locale.setDefault(new Locale("ro"));
		MainActivity.onScreen = false;
	}

	private void phoneAt(double la, double lo) {
		LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
		Location l = new Location("gps");
		l.setLatitude(la);
		l.setLongitude(lo);
		l.setTime(System.currentTimeMillis());
		l.setElapsedRealtimeNanos(1);
		l.setAccuracy(10);
		Shadows.shadowOf(lm).setLastKnownLocation("gps", l);
	}

	private List<String> titles() {
		NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
		List<String> l = new ArrayList<String>();
		for (Notification x : Shadows.shadowOf(nm).getAllNotifications()) l.add(String.valueOf(x.extras.getCharSequence(Notification.EXTRA_TITLE)));
		nm.cancelAll();
		return l;
	}

	private String log() throws Exception {
		StringBuilder b = new StringBuilder();
		File[] fs = new File(app.getFilesDir(), "log").listFiles();
		if (fs != null) for (File f : fs) b.append(new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8"));
		return b.toString();
	}

	private static String address(String town) {
		return "{\"address\":{\"town\":\"" + town + "\",\"county\":\"Firenze\",\"state\":\"Toscana\",\"country_code\":\"it\"}}";
	}

	private static final String CL = "Călărași|Călărași|44.2|27.33";

	/** 1: the button never turns automatic location off; the switch in Settings does. */
	@Test
	public void button() throws Exception {
		screen = true;
		begin();
		Fetcher.prefs(app).edit().putString("city", CL).putBoolean("autoLoc", true).putBoolean("firstFound", true).apply();
		org.robolectric.android.controller.ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class);
		assets.invoke(mc.get().getAssets(), System.getProperty("apk"));
		MainActivity m = mc.create().visible().get();
		m.onLocate();
		m.onLocate();
		ok(Fetcher.prefs(app).getBoolean("autoLoc", true), "1 button, twice with it on: stays on");
		java.lang.reflect.Method sw = MainActivity.class.getDeclaredMethod("switchLocate");
		sw.setAccessible(true);
		sw.invoke(m);
		ok(!Fetcher.prefs(app).getBoolean("autoLoc", true), "1 switch in Settings: off");
		m.onLocate();
		ok(Fetcher.prefs(app).getBoolean("autoLoc", false), "1 button with it off: on");
		ok(log().contains("caut poziția"), "1 the button looks for the position");
	}

	/** 2: a town found without internet gets its region, everywhere it is saved; the list is not doubled. */
	@Test
	public void region() throws Exception {
		begin();
		net.put("nominatim", address("Cerreto Guidi"));
		String bad = "it|Cerreto Guidi|Cerreto Guidi|43.7596|10.8788|";
		Fetcher.prefs(app).edit().putString("city", bad).putString("cacheCity", bad).putString("screens", CL + "\n" + bad).putString("myCities", bad).putString("favs", bad + "\n" + CL).apply();
		ok(Cities.City.fromKey(bad).warnNames()[0].equals("Cerreto Guidi"), "2 before: only its own name is looked for");
		ok(Kept.regions(app), "2 region asked with internet");
		Cities.City c = Cities.City.fromKey(Fetcher.prefs(app).getString("city", ""));
		ok(Arrays.toString(c.warnNames()).equals("[Toscana]"), "2 after: " + Arrays.toString(c.warnNames()) + " · " + c.key());
		for (String k : new String[] { "city", "cacheCity", "screens", "myCities", "favs" }) ok(!Fetcher.prefs(app).getString(k, "").contains("Cerreto Guidi|Cerreto Guidi"), "2 " + k + " repaired");
		ok(Fetcher.prefs(app).getString("screens", "").split("\n").length == 2 && Fetcher.prefs(app).getString("screens", "").startsWith(CL), "2 the list keeps its order and size");
		int n = asked.size();
		ok(!Kept.regions(app) && asked.size() == n, "2 nothing more is asked");
		// found again online by the app, with the list still wrong
		Fetcher.prefs(app).edit().putString("screens", bad).putString("city", CL).putString("keptTowns", "").apply();
		Cities.City f = Kept.asListed(app, new Cities.City("it", "Florența", "Cerreto Guidi", 43.76, 10.88, "Toscana/Firenze/Cerreto Guidi"), 43.76, 10.88);
		ok(f.warnNames()[0].equals("Toscana"), "2 the listed one takes the region found now");
		// and offline later: the list's region stays
		f = Kept.asListed(app, new Cities.City("it", "Cerreto Guidi", "Cerreto Guidi", 43.76, 10.88, ""), 43.76, 10.88);
		ok(f.warnNames()[0].equals("Toscana"), "2 without internet the known region stays");
	}

	/** 2, on the screen: the town shown gets its region while the app is open, and stays the town shown. */
	@Test
	public void regionShown() throws Exception {
		screen = true;
		begin();
		net.put("nominatim", address("Cerreto Guidi"));
		String bad = "it|Cerreto Guidi|Cerreto Guidi|43.7596|10.8788|";
		Fetcher.prefs(app).edit().putString("city", bad).putString("cacheCity", bad).putString("screens", CL).putBoolean("autoLoc", false).putBoolean("firstFound", true).apply();
		org.robolectric.android.controller.ActivityController<MainActivity> mc = Robolectric.buildActivity(MainActivity.class);
		assets.invoke(mc.get().getAssets(), System.getProperty("apk"));
		MainActivity m = mc.create().visible().get();
		java.lang.reflect.Method ask = MainActivity.class.getDeclaredMethod("askRegions");
		ask.setAccessible(true);
		ask.invoke(m);
		java.lang.reflect.Field tf = MainActivity.class.getDeclaredField("town");
		tf.setAccessible(true);
		for (int i = 0; i < 40 && Kept.noRegion((Cities.City) tf.get(m)); i++) {
			Thread.sleep(150);
			org.robolectric.shadows.ShadowLooper.idleMainLooper();
		}
		Cities.City t = (Cities.City) tf.get(m);
		ok(t.name.equals("Cerreto Guidi") && t.warnNames()[0].equals("Toscana"), "2 the town shown: " + t.key());
		ok(Fetcher.prefs(app).getString("screens", "").equals(CL), "2 the list is as it was");
	}

	/** 3: the streets of the town's own region. */
	@Test
	public void streets() throws Exception {
		begin();
		Cities.City fi = new Cities.City("it", "Florența", "Florența", 43.7698, 11.2556, "Toscana/Firenze/Firenze");
		ok("it-toscana".equals(Prepared.id(app, fi)), "3 Florence: " + Prepared.id(app, fi));
		ok("it-emilia_romagna".equals(Prepared.id(app, new Cities.City("it", "Bologna", "Bologna", 44.4938, 11.3387, "Emilia-Romagna/Bologna/Bologna"))), "3 Bologna");
		ok("it-emilia_romagna".equals(Prepared.id(app, "it", 43.7698, 11.2556)), "3 only a point, nothing known: the box, as before");
		Fetcher.prefs(app).edit().putString("city", fi.key()).apply();
		ok("it-toscana".equals(Prepared.id(app, "it", 43.775, 11.26)), "3 only a point, near the saved Florence: Toscana");
		ok("bg-sofia_grad".equals(Prepared.id(app, new Cities.City("bg", "Sofia-Grad", "Sofia", 42.6977, 23.3219, "Sofia-Grad/Sofia"))), "3 Sofia");
		// every region named by a town in it gives that region
		int n = 0, bad = 0;
		String s = Fetcher.readAll(app.getAssets().open("regions.txt"));
		for (String l : s.split("\n")) {
			String[] p = l.split("\\|");
			if (l.startsWith("#") || p.length < 6 || p[0].length() != 2 || p[0].equals("ro")) continue;
			double la = (Double.parseDouble(p[2]) + Double.parseDouble(p[4])) / 2, lo = (Double.parseDouble(p[3]) + Double.parseDouble(p[5])) / 2;
			String want = p[0] + "-" + ro.meteoalarm.android.core.Warnings.fold(p[1]).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
			if (p[0].equals("it") || n % 9 == 0) if (!want.equals(Prepared.id(app, new Cities.City(p[0], "", "X", la, lo, p[1] + "/X")))) {
				bad++;
				System.out.println("  " + want + " -> " + Prepared.id(app, new Cities.City(p[0], "", "X", la, lo, p[1] + "/X")));
			}
			n++;
		}
		ok(bad == 0, "3 regions by name, " + n + " rows, wrong " + bad);
	}

	/** 4: with the app not opened, the notices are for the town of the position; the app's town and lists stay. 5, 6: the test once a day, the times in the Log. */
	@Test
	public void notices() throws Exception {
		begin();
		net.put("nominatim", address("Firenze"));
		net.put("legacy-atom-italy", feed("Toscana"));
		net.put("legacy-atom-romania", feed("Călărași"));
		net.put("webservices.ingv.it", "#EventID|Time\n");
		net.put("seismicportal.eu", "{\"features\":[]}");
		Fetcher.prefs(app).edit().putString("city", CL).putString("cacheCity", CL).putString("screens", CL).putBoolean("notify", true).putBoolean("autoLoc", true).apply();
		phoneAt(43.7698, 11.2556);
		Refresher.work(app, "probă");
		Thread.sleep(1500);
		List<String> t = titles();
		System.out.println("  notices: " + t);
		ok(t.size() == 1 && t.get(0).startsWith("Firenze |"), "4 only the warning of the position");
		ok(Fetcher.prefs(app).getString("city", "").equals(CL) && Fetcher.prefs(app).getString("screens", "").equals(CL), "4 the app's town and the list stay");
		Refresher.work(app, "probă");
		Thread.sleep(1500);
		t = titles();
		ok(t.isEmpty(), "4 told once: " + t);
		String g = log();
		ok(g.contains("cutremure, timp: webservices.ingv.it") && g.contains("cutremure, timp: seismicportal.eu"), "6 the time of each source is in the Log");
		for (String l : g.split("\n")) if (l.contains("timp: ")) { System.out.println("  " + l); break; }
		// back home
		phoneAt(44.2, 27.33);
		Refresher.work(app, "probă");
		Thread.sleep(500);
		t = titles();
		System.out.println("  home: " + t);
		ok(Follow.place(app) == null, "4 back home: the app's town again");
		Notifier.check(app, Cities.City.fromKey(CL));
		t.addAll(titles());
		ok(t.size() == 1 && t.get(0).startsWith("Călărași |"), "4 the notice of home: " + t);
		// automatic location off: the app's town
		phoneAt(43.7698, 11.2556);
		Fetcher.prefs(app).edit().putBoolean("autoLoc", false).apply();
		Refresher.work(app, "probă");
		Thread.sleep(500);
		t = titles();
		ok(t.isEmpty() && Follow.place(app) == null, "4 automatic location off: nothing for Firenze " + t);
	}

	/** 5: outside Romania the test of the new service once a day. */
	@Test
	public void probe() throws Exception {
		begin();
		ok(Fetcher.probeDue(app, "it") && !Fetcher.probeDue(app, "it") && Fetcher.probeDue(app, "fr"), "5 Italy once a day, France apart");
		ok(Fetcher.probeDue(app, "ro") && Fetcher.probeDue(app, "ro"), "5 Romania at every update");
		Fetcher.prefs(app).edit().putLong("probed_it", System.currentTimeMillis() - 86400001L).apply();
		ok(Fetcher.probeDue(app, "it"), "5 the next day again");
		final Cities.City pisa = new Cities.City("it", "Toscana", "Pisa", 43.7, 10.4, "Toscana/Pisa");
		Fetcher.prefs(app).edit().remove("probed_it").apply();
		String host = URI.create(ro.meteoalarm.android.core.WarnProbe.url("italy")).getHost();
		for (int pass = 0; pass < 2; pass++) {
			asked.clear();
			if (pass == 1) net.put(host, "{\"warnings\":[]}");
			for (int i = 0; i < 3; i++) {
				Fetcher.probeNewApi(app, pisa, feed("Toscana"));
				Thread.sleep(400);
			}
			int n = 0;
			for (String a : asked) if (a.contains(host)) n++;
			ok(n == (pass == 0 ? 3 : 1), pass == 0 ? "5 no answer: asked again (" + n + ")" : "5 answered: once (" + n + ")");
		}
		ok(log().contains("ZONE"), "5 the line of the warnings zone stays in the Log");
	}
}
