package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.xml.parsers.SAXParserFactory;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xml.sax.Attributes;
import org.xml.sax.helpers.DefaultHandler;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.NavMapWays;
import ro.meteoalarm.android.core.NavRoute;
import ro.meteoalarm.android.core.OffMap;

/**
 * v2.320 (Viorel 24.12): the roads and paths around the phone for NAVIGARE, downloaded whenever
 * there is internet (also a hotspot) and kept for use without it. In three stages, the most useful
 * first: (1) a corridor along the straight line to each of the 3 nearest towns, (2) everything
 * within 5 km, (3) the main roads and tracks within 12 km. What came stays if the connection goes;
 * the rest is taken up at the next connection. The data are OpenStreetMap's (ODbL), fetched from
 * the public Overpass servers; nothing but a rectangle of coordinates is sent.
 */
final class NavFetch {
	private static final String INDEX = "navAreas", WANT = "navWant";
	private static final String[] SERVERS = { "https://overpass.private.coffee/api/interpreter", "https://overpass-api.de/api/interpreter" };
	private static final long MAX_BYTES = 70L << 20, KEEP_DAYS = 60;
	/** What the stages bring, roughly (bytes), to show a percentage. */
	private static final long[] EXPECT = { 700000, 5000000, 9000000 };
	private static final String ALL = "trunk|primary|secondary|tertiary|unclassified|residential|living_street|pedestrian|service|track|path|footway|bridleway|cycleway|steps|road|trunk_link|primary_link|secondary_link|tertiary_link";
	private static final String MAIN = "trunk|primary|secondary|tertiary|unclassified|residential|track|trunk_link|primary_link|secondary_link";

	private static boolean running;
	private static volatile int stageNow = -1, stages;
	private static volatile long got, expected;
	private static volatile float doneBefore;
	private static volatile String error = "";

	private NavFetch() {
	}

	private static File dir(Context c) {
		File d = new File(c.getFilesDir(), "nav");
		d.mkdirs();
		return d;
	}

	/** One piece kept: where it is (the middle and the radius), its stage, when and in which file. */
	static final class Area {
		String file, key;
		double lat, lon, km;
		int stage;
		long time;
	}

	private static synchronized List<Area> areas(Context c) {
		List<Area> out = new ArrayList<Area>();
		try {
			JSONArray a = new JSONArray(Fetcher.prefs(c).getString(INDEX, "[]"));
			for (int i = 0; i < a.length(); i++) {
				JSONObject o = a.getJSONObject(i);
				Area r = new Area();
				r.file = o.getString("f");
				r.key = o.optString("k");
				r.lat = o.getDouble("la");
				r.lon = o.getDouble("lo");
				r.km = o.getDouble("km");
				r.stage = o.getInt("s");
				r.time = o.getLong("t");
				if (new File(dir(c), r.file).exists()) out.add(r);
			}
		} catch (Exception e) {
			// an unreadable list: nothing kept
		}
		return out;
	}

	private static synchronized void keep(Context c, List<Area> l) {
		try {
			JSONArray a = new JSONArray();
			for (Area r : l) a.put(new JSONObject().put("f", r.file).put("k", r.key).put("la", r.lat).put("lo", r.lon).put("km", r.km).put("s", r.stage).put("t", r.time));
			Fetcher.prefs(c).edit().putString(INDEX, a.toString()).apply();
		} catch (Exception e) {
			Log.w(c, "NAVIGARE", "lista hărților nu s-a salvat: " + e);
		}
	}


	// --- v2.327 (Viorel 24.12): the streets of the maps we prepared (the county / region file on the phone) ----------

	/** Called (in any thread) when a download ends or a map arrives, so that the window works out the ways again. */
	static volatile Runnable listener;
	private static volatile boolean pBusy, warming, newData;
	private static volatile String pError = "";
	private static final java.util.Set<String> asked = new java.util.HashSet<String>();
	private static OffMap bigMap;
	private static String bigName = "";
	private static long bigStamp;
	private static final java.util.Map<String, OffMap> heads = new java.util.HashMap<String, OffMap>();

	private static void changed() {
		Runnable r = listener;
		if (r != null) r.run();
	}

	private static File offDir(Context c) {
		return new File(c.getFilesDir(), "offmaps");
	}

	/** The street files of prepared maps on the phone (s-<id>.map). */
	private static List<File> streetFiles(Context c) {
		List<File> l = new ArrayList<File>();
		File[] fs = offDir(c).listFiles();
		if (fs != null) for (File f : fs) if (f.getName().startsWith("s-") && f.getName().endsWith(".map")) l.add(f);
		return l;
	}

	/** The file of the streets of a prepared map that holds LA, LO, null when none is on the phone. */
	private static synchronized File preparedFile(Context c, double la, double lo) {
		File first = null;
		for (File f : streetFiles(c)) {
			String k = f.getName() + f.length();
			OffMap h = heads.get(k);
			try {
				if (h == null) {
					h = OffMaps.readMap(new FileInputStream(f), true);
					heads.put(k, h);
				}
				if (!h.covers(la, lo)) continue;
				if (first == null) first = f;
				else {
					// v3.032.06: two regions' maps hold the point: the one of the town's own region.
					String own = ownFile(c, la, lo);
					if (own != null && own.equals(f.getName())) return f;
				}
			} catch (IOException e) {
				// unreadable: not used
			}
		}
		return first;
	}

	private static String ownKey = "", ownName;

	/** Abroad: the file of the streets of the region of the saved town near LA, LO; null when not known. */
	private static synchronized String ownFile(Context c, double la, double lo) {
		Cities.City t = Kept.near(c, la, lo);
		if (t == null) return null;
		if (!t.key().equals(ownKey)) {
			String id = Prepared.id(c, t);
			ownName = id == null ? null : "s-" + id + ".map";
			ownKey = t.key();
		}
		return ownName;
	}

	static boolean hasPrepared(Context c, double la, double lo) {
		return preparedFile(c, la, lo) != null;
	}

	/** The ways of the prepared map inside the box S, W, N, E, empty when the phone has no such map there. */
	static synchronized List<NavRoute.Way> loadPrepared(Context c, double la, double lo, double s, double w, double n, double e) {
		List<NavRoute.Way> out = new ArrayList<NavRoute.Way>();
		File f = preparedFile(c, la, lo);
		if (f == null) return out;
		try {
			if (bigMap == null || !bigName.equals(f.getName()) || bigStamp != f.lastModified()) {
				bigMap = OffMaps.readMap(new FileInputStream(f), false);
				bigName = f.getName();
				bigStamp = f.lastModified();
			}
			NavMapWays.add(bigMap, s, w, n, e, out);
		} catch (IOException | RuntimeException x) {
			Log.w(c, "NAVIGARE", "harta pregătită nu s-a putut citi: " + f.getName() + " (" + x + ")");
			bigMap = null;
		}
		return out;
	}

	/** The prepared map is being downloaded. */
	static boolean preparedBusy() {
		return pBusy;
	}

	/** How far the prepared map comes (0..99); -1 when none comes. */
	static int preparedPercent() {
		return pBusy ? Math.max(0, Math.min(99, Math.round(Math.max(0, Prepared.pct) * 100))) : -1;
	}

	/**
	 * The map of the county / region that holds LA, LO is downloaded from the files we prepared (GitHub, then
	 * Drive), once, when it is not on the phone. FORCE: the user asked (the same file is not asked twice otherwise).
	 */
	static void warm(final Context ctx, final Cities cities, final double la, final double lo, final boolean force, final Runnable orElse) {
		if (pBusy || warming || Double.isNaN(la)) return;
		final Context app = ctx.getApplicationContext();
		final File have = preparedFile(app, la, lo);
		if (have != null) {
			// v3.032.06: the map of a neighbouring region holds the point too: the town's own region is still asked.
			String own = ownFile(app, la, lo);
			if (own == null || own.equals(have.getName())) return;
			synchronized (asked) {
				if (!force && asked.contains(own.substring(2, own.length() - 4))) return;
			}
		}
		if (!NetJob.online(app)) return;
		warming = true;
		new Thread(new Runnable() {
			public void run() {
				String pid = null;
				boolean got = false, tryOther = true;
				try {
					String cc = Nav.country(app, cities, la, lo);
					if (cc.equals("ro")) {
						List<Cities.City> l = cities == null ? null : cities.nearest(la, lo, 1);
						pid = l == null || l.isEmpty() ? null : Prepared.id(app, l.get(0));
					} else pid = Prepared.id(app, cc, la, lo);
					File f = pid == null ? null : new File(offDir(app), "s-" + pid + ".map");
					// A far country is asked only from the EU, or when the phone is there (the rule of the maps).
					boolean allowed = pid != null && (cc.equals(Fetcher.prefs(app).getString("locCountry", "")) || OffMaps.eu(cc));
					if (pid != null && allowed && Prepared.has(pid + "-s.map")) {
						boolean again;
						synchronized (asked) {
							again = !force && asked.contains(pid);
							asked.add(pid);
						}
						if (again) {
							tryOther = false; // asked before, and it did not come: OpenStreetMap is asked by the caller's other path
						} else {
							offDir(app).mkdirs();
							pBusy = true;
							pError = "";
							Prepared.pct = 0.01f;
							long t0 = System.currentTimeMillis();
							try {
								Prepared.get(app, pid + "-s.map", f, null, 0);
								OffMaps.forget();
								got = true;
								tryOther = false;
								Log.i(app, "NAVIGARE", "harta străzilor " + pid + " luată din hărțile noastre în " + (System.currentTimeMillis() - t0) / 1000 + " s");
							} catch (Throwable x) {
								pError = String.valueOf(x);
								Log.w(app, "NAVIGARE", "harta " + pid + " nu a venit din hărțile noastre: " + x);
							}
						}
					}
				} catch (Throwable x) {
					Log.w(app, "NAVIGARE", "harta pregătită nu s-a căutat: " + x);
				} finally {
					pBusy = false;
					warming = false;
					Prepared.pct = -1;
				}
				if (got) changed();
				else if (orElse != null && have == null) orElse.run();
			}
		}, "nav-prepared").start();
	}

	// --- What is on the phone -------------------------------------------------------------------------

	/** Roads on the phone within KM of LA, LO (any stage). */
	static boolean has(Context c, double la, double lo, double km) {
		if (preparedFile(c, la, lo) != null) return true;
		for (Area r : areas(c)) if (r.stage != 1 && CompassPanel.km(la, lo, r.lat, r.lon) < r.km - km) return true;
		for (Area r : areas(c)) if (r.stage == 1 && CompassPanel.km(la, lo, r.lat, r.lon) < r.km + 0.2) return true;
		return false;
	}

	/** All the ways kept that touch the circle of KM around LA, LO. */
	static List<NavRoute.Way> load(Context c, double la, double lo, double km) {
		List<NavRoute.Way> out = new ArrayList<NavRoute.Way>();
		for (Area r : areas(c)) {
			if (CompassPanel.km(la, lo, r.lat, r.lon) > r.km + km) continue;
			try {
				read(new File(dir(c), r.file), out);
			} catch (IOException e) {
				Log.w(c, "NAVIGARE", "fișier de drumuri ilizibil: " + r.file + " (" + e + ")");
			}
		}
		return out;
	}

	/** Date of the newest piece (0: none), for the card. */
	static long newest(Context c) {
		long t = 0;
		for (Area r : areas(c)) t = Math.max(t, r.time);
		return t;
	}

	static long bytes(Context c) {
		long n = 0;
		File[] fs = dir(c).listFiles();
		if (fs != null) for (File f : fs) n += f.length();
		return n;
	}

	// --- Downloading ----------------------------------------------------------------------------------

	static synchronized boolean busy() {
		return running || pBusy;
	}

	/** How far the download is (0..99); -1 when none runs. */
	static int percent() {
		if (pBusy) return preparedPercent();
		if (!running) return -1;
		float total = 0.4f + 0.4f + 0.2f;
		float w = stageNow == 0 ? 0.4f : stageNow == 1 ? 0.4f : 0.2f;
		float in = expected == 0 ? 0 : Math.min(0.95f, (float) got / expected);
		return Math.max(0, Math.min(99, Math.round((doneBefore + w * in) / total * 100)));
	}

	static String error() {
		return error;
	}

	/**
	 * Takes the roads around LA, LO and toward TARGETS (towns: { lat, lon }) that are not on the phone yet.
	 * Asked again at the next connection when there is no internet or the stages did not all come.
	 */
	static synchronized void ensure(final Context ctx, final double la, final double lo, final List<double[]> targets) {
		final Context app = ctx.getApplicationContext();
		StringBuilder w = new StringBuilder(String.format(Locale.US, "%.5f,%.5f", la, lo));
		for (double[] t : targets) w.append(String.format(Locale.US, ";%.5f,%.5f", t[0], t[1]));
		Fetcher.prefs(app).edit().putString(WANT, w.toString()).apply();
		if (running || !NetJob.online(app)) return;
		running = true;
		error = "";
		new Thread(new Runnable() {
			public void run() {
				try {
					work(app, la, lo, targets);
				} catch (Throwable e) {
					error = String.valueOf(e);
					Log.w(app, "NAVIGARE", "descărcarea drumurilor s-a oprit: " + e);
				} finally {
					synchronized (NavFetch.class) {
						running = false;
						stageNow = -1;
					}
					if (newData) {
						newData = false;
						changed();
					}
				}
			}
		}, "nav-fetch").start();
		MapService.begin(app);
	}

	/** At the start and when the internet is back: the stages that did not come. */
	static void resume(Context ctx) {
		String w = Fetcher.prefs(ctx).getString(WANT, "");
		if (w.length() == 0 || running || !NetJob.online(ctx)) return;
		try {
			String[] p = w.split(";");
			String[] a = p[0].split(",");
			List<double[]> t = new ArrayList<double[]>();
			for (int i = 1; i < p.length; i++) {
				String[] q = p[i].split(",");
				t.add(new double[] { Double.parseDouble(q[0]), Double.parseDouble(q[1]) });
			}
			ensure(ctx, Double.parseDouble(a[0]), Double.parseDouble(a[1]), t);
		} catch (RuntimeException e) {
			Fetcher.prefs(ctx).edit().remove(WANT).apply();
		}
	}

	private static void work(Context ctx, double la, double lo, List<double[]> targets) throws Exception {
		List<Area> kept = areas(ctx);
		stages = 3;
		boolean all = true;
		doneBefore = 0;
		got = 0;
		// (1) corridors to the towns
		stageNow = 0;
		expected = EXPECT[0] * Math.max(1, targets.size());
		for (double[] t : targets) {
			double d = CompassPanel.km(la, lo, t[0], t[1]);
			if (d > 40) continue;
			String key = String.format(Locale.US, "c%.3f,%.3f>%.3f,%.3f", la, lo, t[0], t[1]);
			if (has(kept, key)) continue;
			String q = String.format(Locale.US, "way[\"highway\"~\"^(%s)$\"](around:%d,%.5f,%.5f,%.5f,%.5f);", ALL, (int) (d < 3 ? 1500 : 1200), la, lo, t[0], t[1]);
			all &= fetch(ctx, kept, key, (la + t[0]) / 2, (lo + t[1]) / 2, d / 2 + 1.3, 1, q);
		}
		doneBefore = 0.4f;
		// (2) everything within 5 km
		stageNow = 1;
		got = 0;
		expected = EXPECT[1];
		if (!coveredBy(kept, la, lo, 2, 5, 1.5)) all &= fetch(ctx, kept, "n5-" + String.format(Locale.US, "%.3f,%.3f", la, lo), la, lo, 5, 2,
				String.format(Locale.US, "way[\"highway\"~\"^(%s)$\"](around:5000,%.5f,%.5f);", ALL, la, lo));
		doneBefore = 0.8f;
		// (3) the main roads and tracks within 12 km
		stageNow = 2;
		got = 0;
		expected = EXPECT[2];
		if (!coveredBy(kept, la, lo, 3, 12, 4)) all &= fetch(ctx, kept, "n12-" + String.format(Locale.US, "%.3f,%.3f", la, lo), la, lo, 12, 3,
				String.format(Locale.US, "way[\"highway\"~\"^(%s)$\"](around:12000,%.5f,%.5f);", MAIN, la, lo));
		if (all) Fetcher.prefs(ctx).edit().remove(WANT).apply();
		tidy(ctx, kept, la, lo);
		Log.i(ctx, "NAVIGARE", "drumuri pe telefon: " + kept.size() + " părți, " + bytes(ctx) / 1024 + " KB" + (all ? "" : " (nu au venit toate etapele)"));
	}

	private static boolean has(List<Area> l, String key) {
		for (Area r : l) if (key.equals(r.key) && System.currentTimeMillis() - r.time < KEEP_DAYS * 86400000L) return true;
		return false;
	}

	/** A kept piece of STAGE or a larger one with its middle within SLACK km of LA, LO and radius of at least KM. */
	private static boolean coveredBy(List<Area> l, double la, double lo, int stage, double km, double slack) {
		for (Area r : l) if (r.stage >= 2 && r.stage <= stage + 0 && r.km >= km - 0.01 && CompassPanel.km(la, lo, r.lat, r.lon) < slack
				&& System.currentTimeMillis() - r.time < KEEP_DAYS * 86400000L) {
			if (r.stage == stage) return true;
		}
		return false;
	}

	/** Asks for one piece and keeps it; false when it did not come (the others go on). */
	private static boolean fetch(Context ctx, List<Area> kept, String key, double la, double lo, double km, int stage, String q) {
		try {
			List<NavRoute.Way> ways = new ArrayList<NavRoute.Way>();
			ask(ctx, "[out:xml][timeout:120];" + q + "out geom;", ways);
			if (ways.isEmpty()) {
				Log.w(ctx, "NAVIGARE", "niciun drum în " + key + " (zonă fără drumuri?)");
			}
			String file = "n" + Long.toHexString(key.hashCode() & 0xffffffffL) + "-" + System.currentTimeMillis() % 100000 + ".dat";
			write(new File(dir(ctx), file), ways);
			for (int i = kept.size() - 1; i >= 0; i--) if (key.equals(kept.get(i).key)) {
				new File(dir(ctx), kept.get(i).file).delete();
				kept.remove(i);
			}
			Area a = new Area();
			a.file = file;
			a.key = key;
			a.lat = la;
			a.lon = lo;
			a.km = km;
			a.stage = stage;
			a.time = System.currentTimeMillis();
			kept.add(a);
			keep(ctx, kept);
			newData = true;
			Log.i(ctx, "NAVIGARE", "etapa " + stage + ": " + ways.size() + " drumuri, " + new File(dir(ctx), file).length() / 1024 + " KB");
			return true;
		} catch (Exception e) {
			Log.w(ctx, "NAVIGARE", "etapa " + stage + " nu a venit: " + e);
			error = String.valueOf(e);
			return false;
		}
	}

	/** Old pieces go when the roads take more than they should; the ones near the phone stay. */
	private static void tidy(Context ctx, List<Area> kept, double la, double lo) {
		while (bytes(ctx) > MAX_BYTES) {
			Area old = null;
			for (Area r : kept) if (CompassPanel.km(la, lo, r.lat, r.lon) > 15 && (old == null || r.time < old.time)) old = r;
			if (old == null) break;
			new File(dir(ctx), old.file).delete();
			kept.remove(old);
		}
		keep(ctx, kept);
	}

	private static void ask(Context ctx, String q, List<NavRoute.Way> out) throws Exception {
		Exception why = null;
		long until = System.currentTimeMillis() + 300000;
		for (int k = 0; k < 4; k++) {
			if (k > 0) Thread.sleep(k == 1 ? 1000L : 5000L);
			long left = until - System.currentTimeMillis();
			if (left < 5000 || !NetJob.online(ctx)) break;
			HttpURLConnection c = (HttpURLConnection) new URL(SERVERS[k % SERVERS.length] + "?data=" + URLEncoder.encode(q, "UTF-8")).openConnection();
			c.setConnectTimeout((int) Math.min(20000, left));
			c.setReadTimeout((int) Math.min(k % 2 == 0 ? 90000 : 60000, left));
			c.setRequestProperty("User-Agent", "MeteoAlarmAndroid github.com/viorelrb-alt/meteo-alarm-android");
			try {
				int code = c.getResponseCode();
				if (code == 200) {
					final long end = System.currentTimeMillis() + 240000;
					InputStream in = new FilterInputStream(c.getInputStream()) {
						@Override
						public int read(byte[] b, int off, int len) throws IOException {
							if (System.currentTimeMillis() > end) throw new SocketTimeoutException("too long");
							int n = super.read(b, off, len);
							if (n > 0) got += n;
							return n;
						}
					};
					out.clear();
					parse(new BufferedInputStream(in, 65536), out);
					return;
				}
				why = new IOException("HTTP " + code);
			} catch (Exception e) {
				why = e;
			} finally {
				c.disconnect();
			}
		}
		throw why != null ? why : new SocketTimeoutException("no answer");
	}

	// --- Reading Overpass' answer ------------------------------------------------------------------------

	private static byte cls(String h) {
		if (h.startsWith("trunk") || h.startsWith("primary")) return NavRoute.PRIMARY;
		if (h.startsWith("secondary")) return NavRoute.SECONDARY;
		if (h.startsWith("tertiary")) return NavRoute.TERTIARY;
		if (h.equals("track")) return NavRoute.TRACK;
		if (h.equals("service")) return NavRoute.SERVICE;
		if (h.equals("path") || h.equals("footway") || h.equals("bridleway") || h.equals("cycleway") || h.equals("steps")) return NavRoute.PATH;
		return NavRoute.STREET;
	}

	static void parse(InputStream in, final List<NavRoute.Way> out) throws Exception {
		SAXParserFactory f = SAXParserFactory.newInstance();
		f.newSAXParser().parse(in, new DefaultHandler() {
			double[] la = new double[64], lo = new double[64];
			int n;
			String hw, name, ref;
			boolean inWay;

			@Override
			public void startElement(String u, String l, String q, Attributes a) {
				if (q.equals("way")) {
					inWay = true;
					n = 0;
					hw = name = ref = null;
				} else if (inWay && q.equals("nd")) {
					String x = a.getValue("lat"), y = a.getValue("lon");
					if (x == null || y == null) return;
					if (n == la.length) {
						la = java.util.Arrays.copyOf(la, n * 2);
						lo = java.util.Arrays.copyOf(lo, n * 2);
					}
					la[n] = Double.parseDouble(x);
					lo[n++] = Double.parseDouble(y);
				} else if (inWay && q.equals("tag")) {
					String k = a.getValue("k");
					if ("highway".equals(k)) hw = a.getValue("v");
					else if ("name".equals(k)) name = a.getValue("v");
					else if ("ref".equals(k)) ref = a.getValue("v");
				}
			}

			@Override
			public void endElement(String u, String l, String q) {
				if (!q.equals("way")) return;
				inWay = false;
				if (hw == null || n < 2) return;
				byte c = cls(hw);
				String nm = c >= NavRoute.TERTIARY && ref != null ? ref : name != null ? name : ref;
				out.add(new NavRoute.Way(c, nm, java.util.Arrays.copyOf(la, n), java.util.Arrays.copyOf(lo, n)));
			}
		});
	}

	// --- The files --------------------------------------------------------------------------------------

	private static final int MAGIC = 0x4E415631;

	private static void write(File f, List<NavRoute.Way> ways) throws IOException {
		File tmp = new File(f.getPath() + ".part");
		DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(new FileOutputStream(tmp))));
		try {
			o.writeInt(MAGIC);
			o.writeInt(ways.size());
			for (NavRoute.Way w : ways) {
				o.writeByte(w.cls);
				o.writeUTF(w.name.length() > 200 ? w.name.substring(0, 200) : w.name);
				o.writeShort(Math.min(w.lat.length, 32000));
				int pa = 0, po = 0;
				for (int i = 0; i < Math.min(w.lat.length, 32000); i++) {
					int a = (int) Math.round(w.lat[i] * 1e7), b = (int) Math.round(w.lon[i] * 1e7);
					o.writeInt(a - pa);
					o.writeInt(b - po);
					pa = a;
					po = b;
				}
			}
		} finally {
			o.close();
		}
		if (!tmp.renameTo(f)) throw new IOException("rename");
	}

	private static void read(File f, List<NavRoute.Way> out) throws IOException {
		DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(f)), 65536));
		try {
			if (in.readInt() != MAGIC) throw new IOException("not a roads file");
			int n = in.readInt();
			for (int k = 0; k < n; k++) {
				byte c = in.readByte();
				String name = in.readUTF();
				int m = in.readShort();
				double[] la = new double[m], lo = new double[m];
				int pa = 0, po = 0;
				for (int i = 0; i < m; i++) {
					pa += in.readInt();
					po += in.readInt();
					la[i] = pa / 1e7;
					lo[i] = po / 1e7;
				}
				out.add(new NavRoute.Way(c, name, la, lo));
			}
		} finally {
			in.close();
		}
	}

	/** Deletes all the roads kept (Settings: delete). */
	static synchronized void erase(Context c) {
		File[] fs = dir(c).listFiles();
		if (fs != null) for (File f : fs) f.delete();
		SharedPreferences.Editor e = Fetcher.prefs(c).edit();
		e.remove(INDEX).remove(WANT).apply();
	}
}
