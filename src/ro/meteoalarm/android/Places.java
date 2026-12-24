package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.Villages;

/**
 * v4.20: every locality of Romania (assets/villages.txt), read once when first needed.
 * v4.40 (Viorel 2026-11-10): the small localities of the other countries and US states, downloaded
 * once from OpenStreetMap the first time the phone is located there with internet (files/places/AREA.txt),
 * and one US state's list in the app from the start (assets/places-us-OK.txt), left aside 7 days after
 * the start on a phone in Europe. A downloaded list not used for UNUSED_DAYS is deleted.
 */
final class Places {
	private static Villages all;
	private static final Map<String, Villages> areas = new LinkedHashMap<String, Villages>();
	private static boolean loaded;
	private static volatile boolean busy;
	/** v2.310: changes with the lists on the phone (the maps then read the names again). */
	static volatile int version;
	/** v2.310 (Viorel 24.12): the smallest localities round the phone in another country, one file per cell of CELL degrees. */
	private static final double CELL = 0.5;

	static final String BUNDLED = "us-OK", BUNDLED_FILE = "places-us-OK.txt";
	static final long DAY = 86400000L;
	static final int UNUSED_DAYS = 60, BUNDLED_DAYS = 7, RETRY_DAYS = 3;

	private Places() {
	}

	static synchronized Villages villages(Context c) {
		if (all == null) {
			try {
				all = new Villages(Fetcher.readAll(c.getAssets().open("villages.txt")));
			} catch (Exception e) {
				all = new Villages("");
			}
		}
		return all;
	}

	private static File dir(Context c) {
		File d = new File(c.getFilesDir(), "places");
		d.mkdirs();
		return d;
	}

	/** "us-OK" for a US state, the country code elsewhere; null in Romania (its list is in the app). */
	static String area(String country, String county) {
		if (country == null || country.length() == 0 || country.equals("ro")) return null;
		if (country.equals("us")) {
			String st = Cities.stateCode(county);
			return st.length() == 2 ? "us-" + st : null;
		}
		return country.matches("[a-z]{2}") ? country : null;
	}

	static String country(String area) {
		return area.startsWith("us-") ? "us" : area.length() > 2 ? area.substring(0, 2) : area;
	}

	/** The lists of the other countries and states on the phone. */
	static synchronized List<Villages> areas(Context c) {
		if (!loaded) {
			loaded = true;
			areas.clear();
			File[] fs = dir(c).listFiles();
			if (fs != null) for (File f : fs) {
				String n = f.getName();
				if (!n.endsWith(".txt")) continue;
				String a = n.substring(0, n.length() - 4);
				try {
					areas.put(a, new Villages(Fetcher.readAll(new java.io.FileInputStream(f)), country(a)));
				} catch (Exception e) {
					Log.e(c, "LOCALITĂȚI", "citire " + n, e);
				}
			}
			if (!areas.containsKey(BUNDLED) && !Fetcher.prefs(c).getBoolean("okDropped", false)) {
				try {
					areas.put(BUNDLED, new Villages(Fetcher.readAll(c.getAssets().open(BUNDLED_FILE)), "us"));
				} catch (Exception e) {
					// not in this build
				}
			}
		}
		return new ArrayList<Villages>(areas.values());
	}

	/** The N localities nearest to LAT, LON from all the lists (Romania's and the others'), nearest first. */
	static List<Cities.City> nearest(Context c, double la, double lo, int n) {
		List<Cities.City> out = new ArrayList<Cities.City>();
		if (villages(c).covers(la, lo)) out.addAll(villages(c).nearest(la, lo, n));
		for (Villages v : areas(c)) if (v.covers(la, lo)) out.addAll(v.nearest(la, lo, n));
		return out;
	}

	/** The locality within KM of LAT, LON from any list (Romania first); null when none. */
	static Cities.City at(Context c, double la, double lo, double km) {
		Cities.City v = villages(c).at(la, lo, km);
		if (v != null) return v;
		for (Villages a : areas(c)) {
			v = a.at(la, lo, km);
			if (v != null) return v;
		}
		return null;
	}

	/**
	 * At the start: the US state's list in the app is left aside on a phone in Europe 7 days after
	 * the first start (only the app's own US towns stay); downloaded lists not used for 60 days go.
	 */
	static void tidy(Context c) {
		SharedPreferences p = Fetcher.prefs(c);
		long now = System.currentTimeMillis();
		if (!p.contains("okSince")) p.edit().putLong("okSince", now).apply();
		if (!p.getBoolean("okDropped", false) && !Region.usPhone(c) && now - p.getLong("okSince", now) > BUNDLED_DAYS * DAY) {
			p.edit().putBoolean("okDropped", true).apply();
			synchronized (Places.class) {
				loaded = false;
				version++;
			}
			Log.i(c, "LOCALITĂȚI", "telefon în Europa: lista ascunsă din SUA scoasă după 7 zile");
		}
		tidyGone(c);
		File[] fs = dir(c).listFiles();
		if (fs != null) for (File f : fs) {
			String a = f.getName().replace(".txt", "");
			long used = p.getLong("plUsed_" + a, f.lastModified());
			// v2.310: a list asked for with a town of the user's list goes only with the last town there.
			if (p.getBoolean("plKeep_" + a, false)) continue;
			if (now - used > UNUSED_DAYS * DAY && f.delete()) {
				p.edit().remove("plUsed_" + a).apply();
				synchronized (Places.class) {
					loaded = false;
					version++;
				}
				Log.i(c, "LOCALITĂȚI", "lista " + a + " ștearsă (nefolosită " + UNUSED_DAYS + " de zile)");
			}
		}
	}

	/**
	 * The phone was located in COUNTRY (COUNTY = the US state): the first time there, with internet,
	 * the area's small localities are downloaded in the background, then (v2.310) the smallest ones
	 * round LAT, LON. Call it after a location found online.
	 */
	static void located(final Context ctx, String country, String county, double lat, double lon) {
		final String a = area(country, county);
		if (a == null) return;
		final SharedPreferences p = Fetcher.prefs(ctx);
		final long now = System.currentTimeMillis();
		final String cell = a.startsWith("us-") ? null : a + cell(lat, lon);
		SharedPreferences.Editor e = p.edit().putLong("plUsed_" + a, now);
		if (cell != null) e.putLong("plUsed_" + cell, now);
		e.apply();
		final boolean all, near;
		synchronized (Places.class) {
			areas(ctx);
			all = !areas.containsKey(a) && now - p.getLong("plTry_" + a, 0) >= RETRY_DAYS * DAY;
			near = cell != null && !new File(dir(ctx), cell + ".txt").exists() && now - p.getLong("plTry_" + cell, 0) >= RETRY_DAYS * DAY;
			if (!all && !near || busy) return;
			busy = true;
		}
		final Context app = ctx.getApplicationContext();
		final double s = Math.floor(lat / CELL) * CELL, w = Math.floor(lon / CELL) * CELL;
		new Thread(new Runnable() {
			public void run() {
				String what = a;
				try {
					if (all) download(app, a);
					what = cell;
					if (near) around(app, cell, s, w);
				} catch (Exception e) {
					p.edit().putLong("plTry_" + what, System.currentTimeMillis()).apply();
					Log.e(app, "LOCALITĂȚI", "descărcare " + what, e);
				} finally {
					busy = false;
				}
			}
		}).start();
	}

	private static String cell(double lat, double lon) {
		return "_" + (int) Math.floor(lat / CELL) + "_" + (int) Math.floor(lon / CELL);
	}

	private static String named() {
		return "\"name:" + (Tr.lang().equals("us") ? "en" : Tr.lang()) + "\"";
	}

	private static final Object ONE = new Object();

	/** Whether AREA's list is on the phone. */
	static synchronized boolean has(Context ctx, String a) {
		areas(ctx);
		return areas.containsKey(a);
	}

	/**
	 * v2.311 (Viorel 24.12, on the phone: no locality after the country was chosen): the list of the
	 * area chosen in the search, one download at a time. It is deleted like the other lists when it
	 * is not used. Not on the main thread; an error is thrown.
	 */
	static void browse(Context ctx, String a) throws Exception {
		Fetcher.prefs(ctx).edit().putLong("plUsed_" + a, System.currentTimeMillis()).remove("plGone_" + a).apply();
		synchronized (ONE) {
			if (!has(ctx, a)) download(ctx, a);
		}
	}

	/**
	 * v2.310 (Viorel 24.12): the localities of the area of a town the user saved, down to the
	 * communes, on the phone before the trip. Not on the main thread; an error is thrown.
	 */
	static void fetch(Context ctx, String country, String county) throws Exception {
		String a = area(country, county);
		if (a == null) return;
		Fetcher.prefs(ctx).edit().putBoolean("plKeep_" + a, true).remove("plGone_" + a).apply();
		synchronized (Places.class) {
			areas(ctx);
			if (areas.containsKey(a)) return;
		}
		synchronized (ONE) {
			if (!has(ctx, a)) download(ctx, a);
		}
	}

	/**
	 * v2.310 (Viorel 24.12): town GONE was deleted from the list; when none of LEFT is in its area,
	 * the area's localities go too. While the phone is there, they wait until it leaves (tidyGone).
	 */
	static void deleted(Context ctx, Cities.City gone, List<Cities.City> left) {
		String a = area(gone.country, gone.county);
		if (a == null) return;
		for (Cities.City c : left) if (a.equals(area(c.country, c.county))) return;
		Fetcher.prefs(ctx).edit().remove("plKeep_" + a).putBoolean("plGone_" + a, true).apply();
		tidyGone(ctx);
	}

	/** Deletes the lists of the areas without a town in the list any more, except where the phone is now. */
	static void tidyGone(Context ctx) {
		SharedPreferences p = Fetcher.prefs(ctx);
		String loc = p.getString("locCountry", "");
		String here = loc.length() == 2 ? area(loc, p.getString("usState", "")) : null;
		for (String k : p.getAll().keySet()) {
			if (!k.startsWith("plGone_")) continue;
			String a = k.substring(7);
			if (a.equals(here)) continue;
			int n = 0;
			File[] fs = dir(ctx).listFiles();
			if (fs != null) for (File f : fs) if ((f.getName().equals(a + ".txt") || f.getName().startsWith(a + "_")) && f.delete()) n++;
			p.edit().remove(k).remove("plUsed_" + a).remove("plTry_" + a).apply();
			if (n > 0) {
				synchronized (Places.class) {
					loaded = false;
					version++;
				}
				Log.i(ctx, "LOCALITĂȚI", "lista " + a + " ștearsă: nicio localitate de acolo nu mai e în listă");
			}
		}
	}

	private static void download(Context c, String a) throws Exception {
		boolean us = a.startsWith("us-");
		// US states: hamlets too (few); a whole European country: villages, towns and cities.
		String q = "[out:csv(place,name,::lat,::lon," + named() + ";false;\"|\")][timeout:180];"
				+ (us ? "area[\"ISO3166-2\"=\"US-" + a.substring(3) + "\"][admin_level=4]->.a;node(area.a)[place~\"^(city|town|village|hamlet)$\"][name];"
						: "area[\"ISO3166-1\"=\"" + a.toUpperCase() + "\"][admin_level=2]->.a;node(area.a)[place~\"^(city|town|village)$\"][name];")
				+ "out;";
		Log.i(c, "LOCALITĂȚI", "descarc localitățile mici pentru " + a + " (OpenStreetMap)");
		int n = keep(c, a, us ? Cities.stateName(a.substring(3)) : "", q);
		if (n < 10) {
			new File(dir(c), a + ".txt").delete();
			throw new Exception("doar " + n + " localități");
		}
	}

	/** The hamlets of the cell of CELL degrees from S, W. */
	private static void around(Context c, String cell, double s, double w) throws Exception {
		String q = String.format(java.util.Locale.US, "[out:csv(place,name,::lat,::lon,%s;false;\"|\")][timeout:60];node(%.2f,%.2f,%.2f,%.2f)[place~\"^(hamlet|isolated_dwelling)$\"][name];out;", named(), s, w, s + CELL, w + CELL);
		keep(c, cell, "", q);
	}

	/** Asks Q ("place|name|lat|lon" lines) and keeps the list as AREA's, the big ones first; returns how many. */
	private static int keep(Context c, String a, String st, String q) throws Exception {
		String body = get("https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(q, "UTF-8"));
		String[] kinds = { "city", "town", "village" };
		StringBuilder[] by = { new StringBuilder(), new StringBuilder(), new StringBuilder(), new StringBuilder() };
		int n = 0;
		for (String line : body.split("\n")) {
			String[] f = line.split("\\|", -1);
			if (f.length != 5 || f[1].trim().length() == 0) continue;
			// v2.311: the name in the app's language first (Florența), the town's own after it (Firenze).
			String own = f[1].trim(), said = f[4].trim();
			String names = said.length() == 0 || said.equalsIgnoreCase(own) ? own : said;
			String after = names.equals(own) ? "" : "|" + own;
			int k = 0;
			while (k < 3 && !kinds[k].equals(f[0])) k++;
			try {
				double la = Double.parseDouble(f[2]), lo = Double.parseDouble(f[3]);
				by[k].append(st).append('|').append(names).append('|').append(Math.round(la * 10000) / 10000.0).append('|').append(Math.round(lo * 10000) / 10000.0).append('|').append(k).append(after).append('\n');
				n++;
			} catch (NumberFormatException e) {
				// a line without coordinates
			}
		}
		StringBuilder b = new StringBuilder("# " + a + " din OpenStreetMap (© contribuitorii OpenStreetMap, ODbL). Format: zonă|localitate|lat|lon|mărime|nume local\n");
		for (StringBuilder x : by) b.append(x);
		File tmp = new File(dir(c), a + ".part"), f = new File(dir(c), a + ".txt");
		FileOutputStream out = new FileOutputStream(tmp);
		out.write(b.toString().getBytes("UTF-8"));
		out.close();
		if (!tmp.renameTo(f)) throw new Exception("redenumire");
		synchronized (Places.class) {
			loaded = false;
			version++;
		}
		Log.i(c, "LOCALITĂȚI", a + ": " + n + " localități salvate (" + f.length() / 1024 + " KB)");
		return n;
	}

	/** v2.310: the lists of the other countries on the phone, by area. */
	static synchronized Map<String, Villages> lists(Context c) {
		areas(c);
		return new LinkedHashMap<String, Villages>(areas);
	}

	private static String get(String url) throws Exception {
		HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
		c.setConnectTimeout(20000);
		c.setReadTimeout(200000);
		c.setRequestProperty("User-Agent", "MeteoAlarmAndroid github.com/viorelrb-alt/meteo-alarm-android");
		try {
			if (c.getResponseCode() / 100 != 2) throw new Exception("HTTP " + c.getResponseCode());
			InputStream in = c.getInputStream();
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buf = new byte[16384];
			int n;
			while ((n = in.read(buf)) > 0 && out.size() < 40 * 1024 * 1024) out.write(buf, 0, n);
			in.close();
			return new String(out.toByteArray(), "UTF-8");
		} finally {
			c.disconnect();
		}
	}
}
