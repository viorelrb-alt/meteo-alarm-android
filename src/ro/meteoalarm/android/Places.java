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
import ro.meteoalarm.android.core.Lands;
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
		// v2.333 (Viorel 25.12): the switch "Download automatically when I arrive in another country", and a list the user deleted
		if (!p.getBoolean("plAuto", true) || p.getBoolean("plOff_" + a, false)) return;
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
		String d = date(remote(ctx), a);
		if (d.length() > 0) Fetcher.prefs(ctx).edit().putString("plDate_" + a, d).apply();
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

	/** v2.333: something changed (a download, a check): the window redraws itself. */
	interface Listener {
		void changed();
	}

	/** The result of "Check now": STATE "done", "net" (no internet), "busy" (another download) or "err"; ROWS {area, "ok" / "new" / "err", old date, new date}. */
	static final class Report {
		final long at;
		final String state, err;
		final List<String[]> rows;

		Report(String state, List<String[]> rows, String err) {
			this.at = System.currentTimeMillis();
			this.state = state;
			this.rows = rows;
			this.err = err;
		}
	}

	static volatile Report report;
	static volatile boolean checking;
	/** The check in progress: how many areas are done of how many, and the one being read. */
	static volatile int stepDone, stepTotal;
	static volatile String stepArea;
	/** The download of the countries added by hand: the one in progress, its percentage, the ones waiting, the last error. */
	static volatile String dlArea, addErr;
	static volatile int dlPct;
	static final List<String> queued = new ArrayList<String>();
	private static volatile Listener tick;

	static boolean busy() {
		return busy;
	}

	/** "2026-12-25" of FILE's line in the index, or "" (older index without dates). */
	private static String fileDate(Map<String, String[]> idx, String file) {
		String[] e = idx.get(file);
		return e != null && e.length >= 4 ? e[3].trim() : "";
	}

	/** The date of AREA's lists in the index: the newest of its files. */
	static String date(Map<String, String[]> idx, String a) {
		String best = "";
		String[] names = a.equals("ro") ? new String[] { "ro.bin", "villages-ro.txt.gz" } : new String[] { a + ".bin", "towns-" + a + ".bin" };
		for (String f : names) {
			String d = fileDate(idx, f);
			if (d.compareTo(best) > 0) best = d;
		}
		return best;
	}

	/** "25.12" from "2026-12-25"; "" when it is not a date. */
	static String shortDate(String iso) {
		return iso != null && iso.length() == 10 && iso.charAt(4) == '-' ? iso.substring(8) + "." + iso.substring(5, 7) : "";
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
					sync(app);
				} catch (Exception e) {
					Log.w(app, "LOCALITĂȚI", "verificarea listelor de pe GitHub: " + Fetcher.reason(e, false));
				} finally {
					busy = false;
				}
			}
		}, "lists").start();
	}

	/**
	 * v2.333 (Viorel 25.12): "Check now" in Settings > Town lists: the same check at once, whatever the hour, with a
	 * report of what changed. L is told at every step (any thread).
	 */
	static void check(final Context ctx, final Listener l) {
		final Context app = ctx.getApplicationContext();
		if (checking) return;
		if (busy) {
			Log.i(app, "LISTE", "„Verifică acum” apăsat: o descărcare e în curs");
			report = new Report("busy", null, null);
			l.changed();
			return;
		}
		if (!NetJob.online(app)) {
			Log.i(app, "LISTE", "„Verifică acum” apăsat: fără internet");
			report = new Report("net", null, null);
			l.changed();
			return;
		}
		Log.i(app, "LISTE", "„Verifică acum” apăsat");
		busy = true;
		checking = true;
		report = null;
		tick = l;
		stepDone = 0;
		stepTotal = 0;
		stepArea = null;
		l.changed();
		new Thread(new Runnable() {
			public void run() {
				try {
					List<String[]> rows = sync(app);
					report = new Report("done", rows, null);
					int nw = 0, er = 0;
					StringBuilder what = new StringBuilder();
					for (String[] x : rows) {
						if (x[1].equals("new")) nw++;
						else if (x[1].equals("err")) er++;
						if (!x[1].equals("ok")) what.append(' ').append(x[0]).append(':').append(x[1]);
					}
					Log.i(app, "LISTE", "verificare cerută de utilizator: " + rows.size() + " liste, " + nw + " noi, " + er + " erori" + (what.length() > 0 ? " (" + what.toString().trim() + ")" : ""));
				} catch (Exception e) {
					Log.w(app, "LOCALITĂȚI", "verificarea listelor: " + Fetcher.reason(e, false));
					report = new Report("err", null, Fetcher.reason(e, false));
				} finally {
					busy = false;
					checking = false;
					tick = null;
					l.changed();
				}
			}
		}, "lists-check").start();
	}

	private static void tick() {
		Listener t = tick;
		if (t != null) t.changed();
	}

	/** Reads the index again and takes the lists that changed; the rows of the report (see Report). */
	private static List<String[]> sync(Context app) throws Exception {
		SharedPreferences p = Fetcher.prefs(app);
		List<String[]> rows = new ArrayList<String[]>();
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
		stepTotal = now.size();
		stepDone = 0;
		boolean roChanged = false;
		for (String a : now) {
			stepArea = a;
			tick();
			boolean changed = false;
			String err = null;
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
			String old = p.getString("plDate_" + a, ""), cur = date(idx, a);
			if (changed) {
				if (a.equals("ro")) roChanged = true;
				byte[] small = fromGit(app, a + ".bin");
				if (a.equals("ro") && small == null && !new File(dir(app), "ro.txt").exists()) changed = false;
				else try {
					build(app, a, small);
				} catch (Exception x) {
					err = "" + x;
					Log.w(app, "LOCALITĂȚI", "lista " + a + " nu s-a putut face din nou: " + x);
				}
			}
			if (cur.length() > 0 && err == null) p.edit().putString("plDate_" + a, cur).apply();
			rows.add(new String[] { a, err != null ? "err" : changed ? "new" : "ok", old, cur });
			stepDone++;
		}
		stepArea = null;
		if (roChanged) synchronized (Places.class) {
			all = null;
			version++;
		}
		return rows;
	}

	// --- v2.333 (Viorel 25.12): Settings > Town lists -------------------------------------------------------------------

	/** A list on the phone: KIND 0 in the app (stays), 1 added by the user (stays), 2 downloaded on arrival (60 days). */
	static final class Entry {
		String area, name, date;
		int count, kind;
		long bytes;
	}

	/** A country or state that can be added: its download size (both files) and whether the phone has it. */
	static final class Option {
		String area, name;
		long bytes;
		boolean have;
	}

	private static Lands landsC;

	private static synchronized Lands lands(Context c) {
		if (landsC == null) {
			try {
				landsC = new Lands(Fetcher.readAll(c.getAssets().open("lands.txt")), Fetcher.readAll(c.getAssets().open("regions.txt")));
			} catch (Exception e) {
				landsC = new Lands("", "");
			}
		}
		return landsC;
	}

	/** v2.346 (Viorel 25.12): the usual short form of the United States in the app's language (one line, "SUA · Ohio"), USA where there is no clear one. */
	static String usa() {
		String l = Tr.lang();
		if (l.equals("ro")) return "SUA";
		if (l.equals("es")) return "EE. UU.";
		if (l.equals("pt")) return "EUA";
		if (l.equals("fr")) return "É.-U.";
		if (l.equals("nl")) return "VS";
		return "USA";
	}

	/** The other ways to write the United States, for the search box of the picker. */
	static final String USA_ALIASES = " sua usa statele unite united states ee. uu. eua vs états-unis";

	/** The name of AREA ("it", "us-TX") for the lists, in the app's language: "Italia", "Statele Unite · Texas" (not the capital). */
	static String name(Context c, String a) {
		if (a.startsWith("us-")) {
			String st = a.equals("us-DC") ? "Washington, D.C." : Cities.stateName(a.substring(3));
			return usa() + " · " + st;
		}
		String code = a.toUpperCase();
		java.util.Locale tongue = new java.util.Locale(Tr.lang().equals("us") ? "en" : Tr.lang());
		String n = new java.util.Locale("", code).getDisplayCountry(tongue);
		if (n.length() == 0 || n.equals(code)) n = new java.util.Locale("", code).getDisplayCountry(java.util.Locale.ENGLISH);
		if (n.length() == 0 || n.equals(code)) {
			String[] x = {"AX", "Åland", "JE", "Jersey", "GG", "Guernsey", "IM", "Isle of Man", "SJ", "Svalbard", "XK", "Kosovo", "GI", "Gibraltar", "FO", "Faroe Islands"};
			for (int i = 0; i < x.length; i += 2) if (x[i].equals(code)) return x[i + 1];
			Lands.Land l = lands(c).get(a);
			return l == null ? code : (Tr.ro() ? l.ro : l.en);
		}
		return n;
	}

	private static java.text.Collator colC;
	private static String colL;

	private static synchronized java.text.Collator COL() {
		String l = Tr.lang();
		if (colC == null || !l.equals(colL)) {
			colC = java.text.Collator.getInstance(new java.util.Locale(l.equals("us") ? "en" : l));
			colL = l;
		}
		return colC;
	}

	/** The lists on the phone, Romania first, then by name. */
	static List<Entry> entries(Context c) {
		SharedPreferences p = Fetcher.prefs(c);
		Map<String, String[]> idx = remote(c);
		List<Entry> out = new ArrayList<Entry>();
		Entry ro = new Entry();
		ro.area = "ro";
		ro.name = name(c, "ro");
		ro.count = villages(c).size;
		ro.kind = 0;
		File g = new File(srcDir(c), "villages-ro.txt.gz");
		ro.bytes = g.exists() ? g.length() : 0;
		ro.date = shortDate(p.getString("plDate_ro", date(idx, "ro")));
		out.add(ro);
		List<Entry> rest = new ArrayList<Entry>();
		for (Map.Entry<String, Villages> e : lists(c).entrySet()) {
			String a = e.getKey();
			if (a.equals("ro")) continue; // Romania is the first row (its places are the app's and the downloaded ones together)
			Entry x = new Entry();
			x.area = a;
			x.name = name(c, a);
			x.count = e.getValue().size;
			File f = new File(dir(c), a + ".txt");
			x.bytes = f.length();
			x.kind = !f.exists() ? 0 : p.getBoolean("plKeep_" + a, false) ? 1 : 2;
			String d = p.getString("plDate_" + a, date(idx, a));
			if (d.length() == 0 && f.exists()) d = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date(f.lastModified()));
			x.date = shortDate(d);
			rest.add(x);
		}
		java.util.Collections.sort(rest, new java.util.Comparator<Entry>() {
			public int compare(Entry a, Entry b) {
				return COL().compare(a.name, b.name);
			}
		});
		out.addAll(rest);
		return out;
	}

	/** The countries and states that GitHub has a list for (countries first, by name). Empty until the index came once. */
	static List<Option> options(Context c) {
		Map<String, String[]> idx = remote(c);
		Map<String, Villages> have = lists(c);
		List<Option> countries = new ArrayList<Option>(), states = new ArrayList<Option>();
		for (String k : idx.keySet()) {
			if (!k.matches("([a-z]{2}|us-[A-Z]{2})\\.bin")) continue;
			Option o = new Option();
			o.area = k.substring(0, k.length() - 4);
			if (!o.area.equals("ro") && !inApp(c, o.area)) continue; // without the towns in the app the list would come from OpenStreetMap, which is not reliable
			o.name = name(c, o.area);
			o.have = o.area.equals("ro") || have.containsKey(o.area) && new File(dir(c), o.area + ".txt").exists();
			try {
				o.bytes = Long.parseLong(idx.get(k)[1]);
				String[] t = idx.get("towns-" + o.area + ".bin");
				if (t != null) o.bytes += Long.parseLong(t[1]);
			} catch (NumberFormatException e) {
				// no size
			}
			(o.area.startsWith("us-") ? states : countries).add(o);
		}
		java.util.Comparator<Option> by = new java.util.Comparator<Option>() {
			public int compare(Option a, Option b) {
				return COL().compare(a.name, b.name);
			}
		};
		java.util.Collections.sort(countries, by);
		java.util.Collections.sort(states, by);
		countries.addAll(states);
		return countries;
	}

	/** Reads the index from GitHub when the phone has none yet (the picker needs it). Not on the main thread. */
	static void loadIndex(Context ctx) {
		Context app = ctx.getApplicationContext();
		if (!remote(app).isEmpty() || !NetJob.online(app)) return;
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
		} catch (Exception e) {
			Log.w(app, "LOCALITĂȚI", "indexul listelor: " + Fetcher.reason(e, false));
		}
	}

	/**
	 * Downloads the lists of AREAS (the user's choice), one after the other: they stay until the user deletes them.
	 * Returns false when another download is going on.
	 */
	static boolean add(final Context ctx, final List<String> areas, final Listener l) {
		final Context app = ctx.getApplicationContext();
		synchronized (Places.class) {
			if (busy) return false;
			busy = true;
		}
		final SharedPreferences p = Fetcher.prefs(app);
		synchronized (queued) {
			queued.clear();
			queued.addAll(areas);
		}
		addErr = null;
		tick = l;
		Log.i(app, "LISTE", "descărcare cerută de utilizator: " + areas);
		l.changed();
		new Thread(new Runnable() {
			public void run() {
				try {
					for (String a : areas) {
						dlArea = a;
						dlPct = 0;
						l.changed();
						p.edit().putBoolean("plKeep_" + a, true).remove("plOff_" + a).remove("plGone_" + a).apply();
						try {
							browse(app, a);
							Log.i(app, "LOCALITĂȚI", "țară adăugată de utilizator: " + a);
						} catch (Exception e) {
							addErr = name(app, a) + ": " + Fetcher.reason(e, false);
							Log.w(app, "LOCALITĂȚI", "adăugarea " + a + ": " + Fetcher.reason(e, false));
						}
						synchronized (queued) {
							queued.remove(a);
						}
						synchronized (Places.class) {
							loaded = false;
							version++;
						}
					}
				} finally {
					dlArea = null;
					synchronized (queued) {
						queued.clear();
					}
					busy = false;
					tick = null;
					l.changed();
				}
			}
		}, "lists-add").start();
		return true;
	}

	/** Deletes the list of AREA (not Romania's): the towns the user saved stay, the lists do not come back by themselves. */
	static void remove(Context ctx, String a) {
		if (a.equals("ro")) return;
		SharedPreferences p = Fetcher.prefs(ctx);
		File[] fs = dir(ctx).listFiles();
		if (fs != null) for (File f : fs) if (f.getName().equals(a + ".txt") || f.getName().startsWith(a + "_")) f.delete();
		new File(srcDir(ctx), a + ".bin").delete();
		if (a.equals(BUNDLED)) p.edit().putBoolean("okDropped", true).apply();
		p.edit().remove("plKeep_" + a).remove("plUsed_" + a).remove("plTry_" + a).remove("plFull_" + a).remove("plGone_" + a).remove("plDate_" + a)
				.putBoolean("plOff_" + a, true).apply();
		synchronized (Places.class) {
			loaded = false;
			version++;
		}
		Log.i(ctx, "LOCALITĂȚI", "lista " + a + " ștearsă de utilizator");
	}

	static boolean auto(Context ctx) {
		return Fetcher.prefs(ctx).getBoolean("plAuto", true);
	}

	static void auto(Context ctx, boolean on) {
		Log.i(ctx, "LISTE", "descărcare automată în altă țară: " + (on ? "pornită" : "oprită"));
		Fetcher.prefs(ctx).edit().putBoolean("plAuto", on).apply();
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
			int n, len = c.getContentLength();
			while ((n = in.read(buf)) > 0 && out.size() < 40 * 1024 * 1024) {
				out.write(buf, 0, n);
				if (len > 0 && dlArea != null) {
					int pct = (int) (out.size() * 100L / len);
					if (pct != dlPct) {
						dlPct = pct;
						tick();
					}
				}
			}
			in.close();
			return out.toByteArray();
		} finally {
			c.disconnect();
		}
	}
}
