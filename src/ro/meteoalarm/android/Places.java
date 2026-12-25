package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Release;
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
	static final String BUNDLED = "us-OK", BUNDLED_FILE = "places-us-OK.txt";
	static final long DAY = 86400000L;
	static final int UNUSED_DAYS = 60, BUNDLED_DAYS = 7, RETRY_DAYS = 3;

	private Places() {
	}

	static synchronized Villages villages(Context c) {
		if (all == null) {
			try {
				// v2.332: the list of Romania from GitHub (taken by itself, corrected) when it is on the phone
				File g = new File(srcDir(c), "villages-ro.txt.gz");
				String text = null;
				if (g.exists()) {
					try {
						text = new String(Fetcher.readAll(new GZIPInputStream(new java.io.FileInputStream(g))).getBytes("UTF-8"), "UTF-8");
					} catch (Exception x) {
						g.delete();
					}
				}
				all = new Villages(text != null ? text : Fetcher.readAll(c.getAssets().open("villages.txt")));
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
		refresh(c);
		File[] fs = dir(c).listFiles();
		if (fs != null) for (File f : fs) {
			String a = f.getName().replace(".txt", "");
			long used = p.getLong("plUsed_" + a, f.lastModified());
			// v2.310: a list asked for with a town of the user's list goes only with the last town there.
			if (p.getBoolean("plKeep_" + a, false)) continue;
			if (now - used > UNUSED_DAYS * DAY && f.delete()) {
				p.edit().remove("plUsed_" + a).remove("plFull_" + a).apply();
				synchronized (Places.class) {
					loaded = false;
					version++;
				}
				Log.i(c, "LOCALITĂȚI", "lista " + a + " ștearsă (nefolosită " + UNUSED_DAYS + " de zile)");
			}
		}
	}

	/**
	 * The phone was located in COUNTRY (COUNTY = the US state): the first time there, the area's
	 * localities are put on the phone, in the background. Call it after a location found online.
	 */
	static void located(final Context ctx, String country, String county) {
		final String a = "ro".equals(country) ? "ro" : area(country, county);
		if (a == null) return;
		final SharedPreferences p = Fetcher.prefs(ctx);
		p.edit().putLong("plUsed_" + a, System.currentTimeMillis()).apply();
		synchronized (Places.class) {
			if (has(ctx, a) || System.currentTimeMillis() - p.getLong("plTry_" + a, 0) < RETRY_DAYS * DAY || busy) return;
			busy = true;
		}
		final Context app = ctx.getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				try {
					browse(app, a);
				} catch (Exception e) {
					p.edit().putLong("plTry_" + a, System.currentTimeMillis()).apply();
					Log.w(app, "LOCALITĂȚI", "descărcare " + a + ": " + Fetcher.reason(e, false));
				} finally {
					busy = false;
				}
			}
		}).start();
	}

	private static String named() {
		return "\"name:" + (Tr.lang().equals("us") ? "en" : Tr.lang()) + "\"";
	}

	private static final Object ONE = new Object(), BASE = new Object();

	/**
	 * Whether AREA's whole list is on the phone: the towns and villages (from the app) with the
	 * smaller localities (from GitHub). Outside Europe and the US, the list from OpenStreetMap.
	 */
	static synchronized boolean has(Context ctx, String a) {
		areas(ctx);
		if (a.equals("ro") || inApp(ctx, a)) return Fetcher.prefs(ctx).getBoolean("plFull_" + a, false) && areas.containsKey(a);
		return areas.containsKey(a);
	}

	/** Whether the app holds AREA's towns and villages (assets/towns/AREA.bin). */
	private static boolean inApp(Context c, String a) {
		try {
			c.getAssets().open("towns/" + a + ".bin").close();
			return true;
		} catch (IOException e) {
			// v2.332: a country that comes later: its towns are on GitHub (or already taken from there)
			return remote(c).containsKey("towns-" + a + ".bin") || new File(srcDir(c), "towns-" + a + ".bin").exists();
		}
	}

	/**
	 * v2.312 (Viorel 24.12): the towns and villages of AREA, from the app's own list, without
	 * internet; a list already on the phone stays. Romania's are always in the app.
	 */
	static void base(Context c, String a) throws Exception {
		Fetcher.prefs(c).edit().putLong("plUsed_" + a, System.currentTimeMillis()).remove("plGone_" + a).apply();
		synchronized (BASE) {
			if (inApp(c, a) && !new File(dir(c), a + ".txt").exists()) build(c, a, null);
		}
	}

	/**
	 * v2.311 (Viorel 24.12, on the phone: no locality after the country was chosen): the list of the
	 * area chosen in the search, one download at a time. It is deleted like the other lists when it
	 * is not used. Not on the main thread; an error is thrown.
	 */
	static void browse(Context ctx, String a) throws Exception {
		base(ctx, a);
		synchronized (ONE) {
			if (!has(ctx, a)) download(ctx, a);
		}
	}

	/**
	 * v2.310 (Viorel 24.12): the localities of the area of a town the user saved, on the phone before
	 * the trip. Not on the main thread; an error is thrown.
	 */
	static void fetch(Context ctx, String country, String county) throws Exception {
		String a = "ro".equals(country) ? "ro" : area(country, county);
		if (a == null) return;
		Fetcher.prefs(ctx).edit().putBoolean("plKeep_" + a, true).apply();
		browse(ctx, a);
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
			p.edit().remove(k).remove("plUsed_" + a).remove("plTry_" + a).remove("plFull_" + a).apply();
			if (n > 0) {
				synchronized (Places.class) {
					loaded = false;
					version++;
				}
				Log.i(ctx, "LOCALITĂȚI", "lista " + a + " ștearsă: nicio localitate de acolo nu mai e în listă");
			}
		}
	}

	/**
	 * v2.312 (Viorel 24.12: OpenStreetMap's server answered HTTP 502): the smaller localities come
	 * from our own files on GitHub; the towns and villages are in the app.
	 */
	private static void download(Context c, String a) throws Exception {
		if (a.equals("ro") || inApp(c, a)) {
			Log.i(c, "LOCALITĂȚI", "descarc localitățile mici pentru " + a + " (GitHub)");
			byte[] small = null;
			try {
				small = fromGit(c, a + ".bin");
				if (small == null) small = get(Release.RAW + "locuri/" + a + ".bin");
			} catch (Exception e) {
				if (!"HTTP 404".equals(e.getMessage())) throw e; // no smaller localities there
			}
			build(c, a, small);
			Fetcher.prefs(c).edit().putBoolean("plFull_" + a, true).apply();
			return;
		}
		String q = "[out:csv(place,name,::lat,::lon," + named() + ";false;\"|\")][timeout:180];"
				+ "area[\"ISO3166-1\"=\"" + a.toUpperCase() + "\"][admin_level=2]->.a;node(area.a)[place~\"^(city|town|village)$\"][name];out;";
		Log.i(c, "LOCALITĂȚI", "descarc localitățile pentru " + a + " (OpenStreetMap)");
		int n = keep(c, a, q);
		if (n < 10) {
			new File(dir(c), a + ".txt").delete();
			throw new Exception("doar " + n + " localități");
		}
	}

	/** Writes AREA's list: the app's towns and villages, then SMALL (the GitHub file), when given. */
	private static void build(Context c, String a, byte[] small) throws Exception {
		String lang = Tr.lang().equals("us") ? "en" : Tr.lang();
		String state = a.startsWith("us-") ? Cities.stateName(a.substring(3)) : "";
		StringBuilder b = new StringBuilder("# " + a + " (© OpenStreetMap contributors, Overture Maps Foundation, ODbL). Format: zonă|localitate|lat|lon|mărime|nume local\n");
		int n = 0;
		if (!a.equals("ro")) n += add(b, townsIn(c, a), lang, state);
		if (small != null) n += add(b, new ByteArrayInputStream(small), lang, state);
		if (n < 1 && !a.equals("ro")) throw new Exception("doar " + n + " localități");
		save(c, a, b, n);
	}

	/** The lines "name|lat|lon|size|names by language[|zone]" of the packed list IN, as the phone keeps them. */
	private static int add(StringBuilder b, InputStream in, String lang, String state) throws IOException {
		BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(in), "UTF-8"));
		int n = 0;
		try {
			boolean latin = !(lang.equals("bg") || lang.equals("el") || lang.equals("ru") || lang.equals("uk") || lang.equals("sr"));
			for (String line; (line = r.readLine()) != null;) {
				if (line.startsWith("#")) continue;
				String[] p = line.split("\\|", -1);
				if (p.length < 5) continue;
				String own = p[0], said = named(p[4], lang);
				// A name in Greek or Cyrillic letters: the English one, for a language with Latin letters.
				if (said == null && latin && own.length() > 0 && own.charAt(0) >= 0x370 && own.charAt(0) < 0x530) said = named(p[4], "en");
				if (said == null) said = own;
				b.append(p.length > 5 ? p[5] : state).append('|').append(said).append('|').append(p[1]).append('|').append(p[2]).append('|').append(p[3]);
				if (!said.equalsIgnoreCase(own)) b.append('|').append(own);
				b.append('\n');
				n++;
			}
		} finally {
			r.close();
		}
		return n;
	}

	/** The name for LANG in "bg=…;ro=…", or null. */
	private static String named(String names, String lang) {
		int i = (";" + names).indexOf(";" + lang + "=");
		if (i < 0) return null;
		int from = i + lang.length() + 1, to = names.indexOf(';', from);
		return names.substring(from, to < 0 ? names.length() : to);
	}

	private static void save(Context c, String a, StringBuilder b, int n) throws Exception {
		File f = new File(dir(c), a + ".txt"), tmp = File.createTempFile("lista-" + a, ".part", dir(c));
		FileOutputStream out = new FileOutputStream(tmp);
		try {
			out.write(b.toString().getBytes("UTF-8"));
		} finally {
			out.close();
		}
		if (!tmp.renameTo(f)) throw new Exception("redenumire");
		synchronized (Places.class) {
			loaded = false;
			version++;
		}
		Log.i(c, "LOCALITĂȚI", a + ": " + n + " localități salvate (" + f.length() / 1024 + " KB)");
	}

	/** Asks Q ("place|name|lat|lon" lines) and keeps the list as AREA's, the big ones first; returns how many. */
	private static int keep(Context c, String a, String q) throws Exception {
		String body = new String(get("https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(q, "UTF-8")), "UTF-8");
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
				by[k].append('|').append(names).append('|').append(Math.round(la * 10000) / 10000.0).append('|').append(Math.round(lo * 10000) / 10000.0).append('|').append(k).append(after).append('\n');
				n++;
			} catch (NumberFormatException e) {
				// a line without coordinates
			}
		}
		StringBuilder b = new StringBuilder("# " + a + " din OpenStreetMap (© contribuitorii OpenStreetMap, ODbL). Format: zonă|localitate|lat|lon|mărime|nume local\n");
		for (StringBuilder x : by) b.append(x);
		save(c, a, b, n);
		return n;
	}

	/** v2.310: the lists of the other countries on the phone, by area. */
	static synchronized Map<String, Villages> lists(Context c) {
		areas(c);
		return new LinkedHashMap<String, Villages>(areas);
	}

	// --- v2.332 (Viorel 25.12): the lists come from GitHub and are taken again when corrected, without a new version -----

	private static Map<String, String[]> rix;
	private static long rixAt;

	private static File srcDir(Context c) {
		File d = new File(c.getFilesDir(), "places-src");
		d.mkdirs();
		return d;
	}

	/** "file|bytes|sha256" lines of dist/locuri/index.txt, from the copy on the phone (asked again once a day, see refresh). */
	private static synchronized Map<String, String[]> remote(Context c) {
		if (rix == null) {
			Map<String, String[]> m = new java.util.HashMap<String, String[]>();
			try {
				File f = new File(srcDir(c), "index.txt");
				if (f.exists()) for (String l : Fetcher.readAll(new java.io.FileInputStream(f)).split("\n")) {
					String[] p = l.trim().split("\\|");
					if (p.length >= 3) m.put(p[0], p);
				}
			} catch (Exception e) {
				// no index yet
			}
			rix = m;
		}
		return rix;
	}

	private static String sha(byte[] b) throws Exception {
		java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
		StringBuilder sb = new StringBuilder();
		for (byte x : md.digest(b)) sb.append(String.format("%02x", x));
		return sb.toString();
	}

	private static byte[] readFile(File f) throws IOException {
		java.io.FileInputStream in = new java.io.FileInputStream(f);
		try {
			ByteArrayOutputStream o = new ByteArrayOutputStream();
			byte[] buf = new byte[16384];
			int n;
			while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
			return o.toByteArray();
		} finally {
			in.close();
		}
	}

	/**
	 * FILE of dist/locuri from the phone when it matches the index, else from GitHub (kept on the phone); the copy
	 * on the phone when there is no internet; null when the index does not list it.
	 */
	private static byte[] fromGit(Context c, String file) {
		String[] e = remote(c).get(file);
		File f = new File(srcDir(c), file);
		try {
			if (f.exists()) {
				byte[] b = readFile(f);
				if (e == null || sha(b).equals(e[2])) return b;
			}
			if (e == null) return null;
			byte[] b = get(Release.RAW + "locuri/" + file);
			if (!sha(b).equals(e[2])) throw new IOException("suma de control");
			FileOutputStream o = new FileOutputStream(f);
			try {
				o.write(b);
			} finally {
				o.close();
			}
			return b;
		} catch (Exception x) {
			try {
				if (f.exists()) return readFile(f);
			} catch (Exception y) {
				// none
			}
			return null;
		}
	}

	/** The towns and villages of AREA, packed: the newer list from GitHub, else the app's. */
	private static InputStream townsIn(Context c, String a) throws IOException {
		byte[] t = fromGit(c, "towns-" + a + ".bin");
		if (t != null) return new ByteArrayInputStream(t);
		return c.getAssets().open("towns/" + a + ".bin");
	}

	/**
	 * Once a day, with internet: the index on GitHub is read again; a list that changed there (corrected or new) is
	 * taken and the area's list on the phone is made again. It works for any country, also one added later.
	 */
	static void refresh(final Context ctx) {
		final SharedPreferences p = Fetcher.prefs(ctx);
		if (busy || System.currentTimeMillis() - p.getLong("lstAt", 0) < DAY || !NetJob.online(ctx)) return;
		busy = true;
		final Context app = ctx.getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				try {
					byte[] ix = get(Release.RAW + "locuri/index.txt");
					FileOutputStream o = new FileOutputStream(new File(srcDir(app), "index.txt"));
					try {
						o.write(ix);
					} finally {
						o.close();
					}
					synchronized (Places.class) {
						rix = null;
					}
					p.edit().putLong("lstAt", System.currentTimeMillis()).apply();
					Map<String, String[]> idx = remote(app);
					java.util.Set<String> now = new java.util.LinkedHashSet<String>();
					now.add("ro");
					File[] fs = dir(app).listFiles();
					if (fs != null) for (File f : fs) if (f.getName().endsWith(".txt")) now.add(f.getName().replace(".txt", ""));
					boolean roChanged = false;
					for (String a : now) {
						boolean changed = false;
						String[] names = a.equals("ro") ? new String[] { "ro.bin", "villages-ro.txt.gz" } : new String[] { a + ".bin", "towns-" + a + ".bin" };
						for (String file : names) {
							String[] e = idx.get(file);
							if (e == null) continue;
							File f = new File(srcDir(app), file);
							if (f.exists() && sha(readFile(f)).equals(e[2])) continue;
							if (fromGit(app, file) != null && f.exists() && sha(readFile(f)).equals(e[2])) {
								changed = true;
								Log.i(app, "LOCALITĂȚI", "listă nouă de pe GitHub: " + file);
							}
						}
						if (!changed) continue;
						if (a.equals("ro")) roChanged = true;
						byte[] small = fromGit(app, a + ".bin");
						if (a.equals("ro") && small == null && !new File(dir(app), "ro.txt").exists()) continue;
						try {
							build(app, a, small);
						} catch (Exception x) {
							Log.w(app, "LOCALITĂȚI", "lista " + a + " nu s-a putut face din nou: " + x);
						}
					}
					if (roChanged) synchronized (Places.class) {
						all = null;
						version++;
					}
				} catch (Exception e) {
					Log.w(app, "LOCALITĂȚI", "verificarea listelor de pe GitHub: " + Fetcher.reason(e, false));
				} finally {
					busy = false;
				}
			}
		}, "lists").start();
	}

	private static byte[] get(String url) throws Exception {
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
			return out.toByteArray();
		} finally {
			c.disconnect();
		}
	}
}
