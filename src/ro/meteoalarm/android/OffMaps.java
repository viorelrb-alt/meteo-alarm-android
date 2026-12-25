package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import ro.meteoalarm.android.core.Area;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Json;
import ro.meteoalarm.android.core.OffMap;
import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.Warnings;
import ro.meteoalarm.android.core.Weather;

/**
 * v2.310 (Viorel 24.12, before a trip to Italy): the maps kept on the phone for the towns of other
 * countries: the town's streets and its region (outline, main roads, waters), drawn by the app from
 * OpenStreetMap's data, and the localities of the country (Places). Downloaded only when the user
 * agrees; deleted with the town. One download at a time; what is left is taken up at the next start.
 */
final class OffMaps {
	/** The parts of a download, in their order. */
	static final int PLACES = 0, STREETS = 1, REGION = 2;
	static final int WAIT = 0, RUN = 1, OK = 2, FAIL = 3, DRY = 4;
	/** v2.313: the maps kept without their waters (asked again). */
	private static final String DRIED = "offDry";
	/** v2.313: a request waits this long for a server's answer, all tries together; a silent stream this long. */
	private static final long ANSWER_MS = 75000, SILENT_MS = 60000, LONGEST_MS = 300000;
	private static final String WANT = "offWant", INDEX = "offMaps";
	/** The streets are kept this far from the town's middle (km). */
	private static final double TOWN_KM = 4.5;
	/** A region larger than this (km²) is asked for one step smaller (its county). */
	private static final double BIG_KM2 = 130000;

	/** The download of town C: the state of each part. */
	static final class Job {
		final Cities.City c;
		final int[] st = new int[3];
		/** v2.313: how much of each part is done (0..1), the bytes received, since when it runs, why it failed. */
		final float[] done = new float[3];
		final long[] bytes = new long[3], since = new long[3];
		final String[] why = new String[3];
		/** v2.321: how long OpenStreetMap may answer (ms); 0 = the usual time. */
		long limit;

		Job(Cities.City c) {
			this.c = c;
		}

		boolean done() {
			for (int s : st) if (s == WAIT || s == RUN) return false;
			return true;
		}

		boolean ok() {
			for (int s : st) if (s != OK) return false;
			return true;
		}

		/** v2.313: how far the whole download is: the list a tenth, the streets and the region the rest. */
		int percent() {
			float[] w = { 0.1f, 0.45f, 0.45f };
			float p = 0;
			for (int i = 0; i < 3; i++) p += w[i] * (st[i] == OK || st[i] == DRY ? 1 : done[i]);
			return Math.max(0, Math.min(99, Math.round(p * 100)));
		}
	}

	private static final LinkedList<Job> jobs = new LinkedList<Job>();
	private static final Map<String, Job> last = new LinkedHashMap<String, Job>();
	private static boolean running;

	private OffMaps() {
	}

	private static File dir(Context c) {
		File d = new File(c.getFilesDir(), "offmaps");
		d.mkdirs();
		return d;
	}

	/** A file name for S that is different for different names (also for those not in Latin letters). */
	private static String slug(String s) {
		String f = Warnings.fold(s);
		return f.replaceAll("[^a-z0-9]+", "_") + "_" + Integer.toHexString(f.hashCode());
	}

	private static String townFile(Cities.City c) {
		return "t-" + c.country + "-" + slug(c.county + "|" + c.name) + ".map";
	}

	// --- Asking and downloading -------------------------------------------------------------------

	/** The country the user lives in: the SIM's, else where the phone was located, else the first town's. */
	static String home(Context c) {
		String h = Region.simCountry(c);
		if (h.length() != 2) h = Fetcher.prefs(c).getString("locCountry", "");
		if (h.length() != 2) {
			Cities.City f = Cities.City.fromKey(Fetcher.prefs(c).getString("city", ""));
			h = f == null ? "ro" : f.country;
		}
		return h;
	}

	/** The 27 countries of the European Union (ISO codes). */
	private static final String EU = " at be bg hr cy cz dk ee fi fr de gr hu ie it lv lt lu mt nl pl pt ro sk si es se ";

	static boolean eu(String cc) {
		return EU.contains(" " + cc + " ");
	}

	/** C is in another country than the user's: its maps are offered. */
	static boolean offered(Context ctx, Cities.City c) {
		// v2.323/v2.324 (Viorel 24.12): only the countries of the European Union are offered maps from afar (our maps);
		// the US and the other European countries only while the phone is there (OpenStreetMap, as before).
		// To offer a country from afar again, add it to EU.
		return !c.country.equals(home(ctx)) && (eu(c.country) || here(ctx, c));
	}

	/** Both maps of town C are on the phone. */
	static boolean has(Context ctx, Cities.City c) {
		String r = index(ctx).optString(c.key(), "");
		return r.length() > 0 && new File(dir(ctx), townFile(c)).exists() && new File(dir(ctx), r).exists();
	}

	/** The running or the last download of C (null: none since the start). */
	static synchronized Job job(Cities.City c) {
		return last.get(c.key());
	}

	/** The user agreed: the maps of C are downloaded, in the background. */
	static synchronized Job start(Context ctx, Cities.City c) {
		Job old = last.get(c.key());
		if (old != null && !old.done()) return old;
		SharedPreferences p = Fetcher.prefs(ctx);
		Set<String> want = lines(p.getString(WANT, ""));
		if (want.add(c.key())) p.edit().putString(WANT, join(want)).apply();
		Bld.ensure(ctx, c.lat, c.lon, null);
		Job j = new Job(c);
		last.put(c.key(), j);
		jobs.add(j);
		watch(ctx.getApplicationContext());
		pump(ctx.getApplicationContext());
		MapService.begin(ctx.getApplicationContext());
		return j;
	}

	/** At the start, and when the internet is back: the downloads that did not finish. */
	static void resume(Context ctx) {
		watch(ctx.getApplicationContext());
		NavFetch.resume(ctx);
		if (!NetJob.online(ctx)) {
			if (!lines(Fetcher.prefs(ctx).getString(WANT, "")).isEmpty()) NetJob.waitForNet(ctx);
			return;
		}
		for (String k : lines(Fetcher.prefs(ctx).getString(WANT, ""))) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null && (eu(c.country) || here(ctx, c))) start(ctx, c);
		}
	}

	private static boolean watching, lost;

	/** v2.313 (Viorel 24.12): while the app lives, the network coming back takes the downloads up again. */
	private static synchronized void watch(final Context app) {
		if (watching || Build.VERSION.SDK_INT < 24) return;
		try {
			ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
			if (cm == null) return;
			cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
				@Override
				public void onLost(Network n) {
					if (!lost) Log.i(app, "RETEA", "internetul s-a pierdut");
					lost = true;
				}

				@Override
				public void onAvailable(Network n) {
					Log.i(app, "RETEA", "internet disponibil");
					if (!lost) return;
					lost = false;
					new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
						public void run() {
							Log.i(app, "HĂRȚI", "internetul a revenit: reiau descărcările");
							resume(app);
						}
					}, 3000);
				}
			});
			watching = true;
		} catch (RuntimeException e) {
			Log.w(app, "HĂRȚI", "nu pot urmări rețeaua: " + e);
		}
	}

	/** Whether a town still waits for its maps. */
	private static boolean wants(Context ctx, Cities.City c) {
		for (String k : lines(Fetcher.prefs(ctx).getString(WANT, ""))) if (c.same(Cities.City.fromKey(k))) return true;
		return false;
	}

	/** v2.320 (Viorel 24.12): the part of the download that runs, in words ("Streets of the town (2 of 3)"). */
	static String partName(Job j) {
		int part = -1;
		for (int i = 0; i < 3; i++) if (j.st[i] == RUN) part = i;
		if (part < 0) for (int i = 0; i < 3; i++) if (j.st[i] == WAIT) {
			part = i;
			break;
		}
		if (part < 0) return "";
		String w = part == PLACES ? Tr.t("The localities of the country", "Localitățile țării") : part == STREETS ? Tr.t("The streets of the town", "Străzile orașului")
				: Tr.t("The map of the region", "Harta regiunii");
		return w + " (" + (part + 1) + Tr.t(" of 3", " din 3") + ")";
	}

	/**
	 * v2.313: what town C's download says now ("Downloading 45% · The streets of the town (2 of 3)"), null
	 * when there is nothing to say. v2.320: it says what comes; a town of another country without its
	 * maps says so, and its action (see action()) starts them.
	 */
	static String status(Context ctx, Cities.City c) {
		Job j = job(c);
		boolean running = j != null && !j.done();
		if (running) {
			if (!NetJob.online(ctx)) return Tr.t("Waiting for the internet", "Așteaptă internetul");
			return Tr.t("Downloading", "Descărcare") + " " + j.percent() + "% · " + partName(j);
		}
		if (wants(ctx, c)) {
			if (!NetJob.online(ctx)) return Tr.t("Waiting for the internet", "Așteaptă internetul");
			if (j == null) return Tr.t("Waiting to download", "Așteaptă descărcarea");
			if (offered(ctx, c) && !here(ctx, c)) return Tr.t("The map could not be downloaded now. It downloads by itself when you arrive in the area of %s.", "Harta nu a putut fi descărcată acum. Se descarcă singură când ajungi în zona %s.").replace("%s", c.name);
			return Tr.t("The download did not come", "Descărcarea nu a venit");
		}
		if (offered(ctx, c) && !has(ctx, c)) return Tr.t("The maps are not on the phone", "Hărțile nu sunt în telefon");
		return null;
	}

	/** v2.320: the button beside the status: "Try again" after a failure, "Download" when the maps were never asked for; null: none. */
	static String action(Context ctx, Cities.City c) {
		Job j = job(c);
		if (j != null && !j.done()) return null;
		if (has(ctx, c)) return null;
		if (wants(ctx, c) || (j != null && !j.ok())) return Tr.t("Try again", "Reîncearcă");
		return offered(ctx, c) ? Tr.t("Download", "Descarcă") : null;
	}

	/** v2.313: the town whose download runs, else one that waits; null when none. */
	static Cities.City active(Context ctx) {
		synchronized (OffMaps.class) {
			for (Job j : last.values()) for (int i = 0; i < 3; i++) if (j.st[i] == RUN) return j.c;
		}
		for (String k : lines(Fetcher.prefs(ctx).getString(WANT, ""))) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null) return c;
		}
		return null;
	}

	/** Whether a download runs or is next. */
	static synchronized boolean busy() {
		return running || !jobs.isEmpty();
	}

	/** The running download, for the notification. */
	static synchronized Job current() {
		for (Job j : last.values()) if (!j.done()) return j;
		return null;
	}

	private static synchronized void pump(final Context ctx) {
		if (running || jobs.isEmpty()) return;
		running = true;
		final Job j = jobs.removeFirst();
		new Thread(new Runnable() {
			public void run() {
				try {
					work(ctx, j);
				} finally {
					synchronized (OffMaps.class) {
						running = false;
					}
					pump(ctx);
				}
			}
		}).start();
	}

	private static void work(Context ctx, Job j) {
		long t0 = System.currentTimeMillis();
		Log.i(ctx, "HĂRȚI", "salvez hărțile pentru " + j.c.label());
		for (int part = 0; part < 3; part++) {
			j.st[part] = RUN;
			j.since[part] = System.currentTimeMillis();
			try {
				boolean whole = true;
				if (part == PLACES) {
					Places.fetch(ctx, j.c.country, j.c.county);
				} else if (part == STREETS) whole = streets(ctx, j);
				else whole = region(ctx, j);
				j.st[part] = whole ? OK : DRY;
			} catch (Throwable e) {
				j.why[part] = Fetcher.reason(e instanceof Exception ? (Exception) e : new Exception(e), !Tr.lang().equals("ro"));
				j.st[part] = FAIL;
				Log.w(ctx, "HĂRȚI", j.c.name + ": " + (part == PLACES ? "localitățile" : part == STREETS ? "străzile" : "regiunea") + " nu au venit: " + e);
			}
		}
		if (j.ok()) {
			SharedPreferences p = Fetcher.prefs(ctx);
			synchronized (OffMaps.class) {
				Set<String> want = lines(p.getString(WANT, ""));
				if (want.remove(j.c.key())) p.edit().putString(WANT, join(want)).apply();
			}
		} else if (!NetJob.online(ctx)) {
			lost = true;
			NetJob.waitForNet(ctx);
		}
		// Deleted from the list meanwhile: nothing stays behind.
		if (!wanted(ctx, j.c)) erase(ctx, j.c);
		Log.i(ctx, "HĂRȚI", j.c.name + (j.ok() ? ": salvate" : ": incomplete, se reiau când revine internetul sau la următoarea pornire") + " în " + (System.currentTimeMillis() - t0) / 1000 + " s, " + size(ctx) / 1024 + " KB în total");
	}

	private static boolean dry(Context ctx, File f) {
		return lines(Fetcher.prefs(ctx).getString(DRIED, "")).contains(f.getName());
	}

	private static synchronized void setDry(Context ctx, File f, boolean dry) {
		Set<String> l = lines(Fetcher.prefs(ctx).getString(DRIED, ""));
		if (dry ? l.add(f.getName()) : l.remove(f.getName())) Fetcher.prefs(ctx).edit().putString(DRIED, join(l)).apply();
	}

	/** The town's streets; false when they are kept without the waters. */
	private static boolean streets(Context ctx, Job j) throws Exception {
		Cities.City c = j.c;
		File f = new File(dir(ctx), townFile(c));
		if (f.exists() && !dry(ctx, f)) return true;
		String pid = Prepared.id(ctx, c);
		String sname = pid + "-s.map";
		boolean prep = pid != null && Prepared.has(sname);
		// v2.322 (Viorel 24.12): Italy and Romania: GitHub first. The other countries: OpenStreetMap first, and
		// our file from Google Drive when it does not answer in 2 minutes. Away from the country, when ours
		// did not come, nothing more is asked: the map downloads on arrival.
		boolean gh = prep && Prepared.onGithub(sname);
		if (gh) {
			try {
				prepared(ctx, j, pid, sname, f);
				return true;
			} catch (IOException x) {
				if (!here(ctx, c)) throw x;
				j.done[STREETS] = 0f;
			}
		} else if (prep) j.limit = 120000;
		long t0s = System.currentTimeMillis();
		double dla = TOWN_KM / 111.2, dlo = dla / Math.cos(Math.toRadians(c.lat));
		OffMap m = new OffMap(OffMap.TOWN, c.name, c.lat - dla, c.lon - dlo, c.lat + dla, c.lon + dlo);
		String bb = box(m);
		try {
			int n = ask(ctx, "[out:xml][timeout:120];(way[\"highway\"~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|pedestrian|motorway_link|trunk_link|primary_link|secondary_link)$\"]"
					+ bb + ";way[\"railway\"=\"rail\"][!\"service\"]" + bb + ";);out geom;", m, 3, null, j, STREETS);
			if (n < 5) throw new IOException("only " + n + " streets");
		} catch (Exception e) {
			if (prep && !gh) {
				j.limit = 0;
				j.done[STREETS] = 0f;
				prepared(ctx, j, pid, sname, f); // OpenStreetMap did not answer: our file from Drive
				return true;
			}
			if (f.exists()) return false; // the streets kept before stay
			throw e;
		}
		j.limit = 0;
		j.done[STREETS] = 0.8f;
		Log.i(ctx, "HĂRȚI", c.name + ": străzile de pe OpenStreetMap, " + (System.currentTimeMillis() - t0s) / 1000 + " s");
		boolean wet = waters(ctx, "(way[\"waterway\"~\"^(river|canal)$\"]" + bb + ";way[\"natural\"~\"^(water|coastline)$\"]" + bb + ";relation[\"natural\"=\"water\"]" + bb + ";);", m, 5, null, j, STREETS);
		save(ctx, m, f);
		setDry(ctx, f, !wet);
		return wet;
	}

	/** v2.321: the phone is in the country of town C now (OpenStreetMap is asked only there, or where we have no map). */
	private static boolean here(Context ctx, Cities.City c) {
		return c.country.equals(Fetcher.prefs(ctx).getString("locCountry", ""));
	}

	private static void prepared(Context ctx, Job j, String pid, String sname, File f) throws IOException {
		File big = new File(dir(ctx), "s-" + pid + ".map");
		if (!big.exists()) {
			j.done[STREETS] = 0.01f;
			Prepared.get(ctx, sname, big, j, STREETS);
		}
		copy(big, f);
		setDry(ctx, f, false);
		forgetLoaded();
	}

	private static void copy(File a, File b) throws IOException {
		java.io.InputStream in = new FileInputStream(a);
		java.io.OutputStream o = new java.io.FileOutputStream(b);
		byte[] buf = new byte[16384];
		int n;
		while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
		in.close();
		o.close();
	}

	private static boolean region(Context ctx, Job j) throws Exception {
		Cities.City c = j.c;
		org.json.JSONObject ix = index(ctx);
		String have = ix.optString(c.key(), "");
		if (have.length() > 0 && new File(dir(ctx), have).exists() && !dry(ctx, new File(dir(ctx), have))) return true;
		// v2.313 (Viorel 24.12, Siena after Florence): a region kept already that holds the town serves it too.
		File[] kept = dir(ctx).listFiles();
		if (kept != null) for (File k : kept) {
			if (!k.getName().startsWith("r-" + c.country + "-") || !k.getName().endsWith(".map") || dry(ctx, k)) continue;
			try {
				if (read(new FileInputStream(k), false).covers(c.lat, c.lon)) {
					index(ctx, c, k.getName());
					return true;
				}
			} catch (IOException x) {
				// read again from the server
			}
		}
		// v2.320: the map we prepared (GitHub, then Google Drive); OpenStreetMap only where we have none.
		String pid = Prepared.id(ctx, c);
		if (pid != null && Prepared.has(pid + ".map")) {
			String file = "r-" + c.country + "-p_" + pid + ".map";
			File f = new File(dir(ctx), file);
			boolean got = true;
			if (!f.exists() || dry(ctx, f)) {
				try {
					j.done[REGION] = 0.01f;
					Prepared.get(ctx, pid + ".map", f, j, REGION);
					setDry(ctx, f, false);
					forgetLoaded();
				} catch (IOException x) {
					if (!here(ctx, c)) throw x; // away from there: it downloads on arrival, from OpenStreetMap
					got = false; // our map did not come: OpenStreetMap below
					j.done[REGION] = 0f;
				}
			}
			if (got) {
				index(ctx, c, file);
				return true;
			}
		}
		Map<String, Object> o = null;
		// The region the town lies in; its county when the region is as large as a country (always in the US).
		for (int zoom : c.us() ? new int[] { 8 } : new int[] { 5, 8 }) {
			Thread.sleep(1100); // OpenStreetMap asks for at most one request a second
			Object r = Json.parse(Weather.get("https://nominatim.openstreetmap.org/reverse?format=jsonv2&polygon_geojson=1&polygon_threshold=0.001&zoom=" + zoom
					+ "&accept-language=" + lang() + "&lat=" + c.lat + "&lon=" + c.lon));
			@SuppressWarnings("unchecked")
			Map<String, Object> m = r instanceof Map ? (Map<String, Object>) r : null;
			if (m == null || Area.fromGeoJson(Json.obj(m, "geojson")) == null) continue;
			o = m;
			if (!"country".equals(m.get("addresstype")) && km2(bounds(Area.fromGeoJson(Json.obj(m, "geojson")))) < BIG_KM2) break;
		}
		if (o == null) throw new IOException("no region here");
		Area a = Area.fromGeoJson(Json.obj(o, "geojson"));
		double[] b = bounds(a);
		if (km2(b) > BIG_KM2 * 2) throw new IOException("the region is too large");
		String name = String.valueOf(o.get("name"));
		String file = "r-" + c.country + "-" + slug(name) + ".map";
		File f = new File(dir(ctx), file);
		boolean wet = true;
		if (!f.exists() || dry(ctx, f)) {
			OffMap m = new OffMap(OffMap.REGION, name, b[0], b[1], b[2], b[3]);
			for (double[] r : a.rings) {
				double[] la = new double[r.length / 2], lo = new double[la.length];
				for (int i = 0; i < la.length; i++) {
					la[i] = r[2 * i];
					lo[i] = r[2 * i + 1];
				}
				m.add(OffMap.LAND, name, la, lo, la.length, 30);
			}
			String bb = box(m);
			boolean small = km2(b) < 12000;
			j.done[REGION] = 0.1f;
			int n = ask(ctx, "[out:xml][timeout:180];way[\"highway\"~\"^(motorway|trunk|primary" + (small ? "|secondary" : "") + ")$\"]" + bb + ";out geom;", m, 25, a, j, REGION);
			if (n < 1) throw new IOException("no roads");
			j.done[REGION] = 0.8f;
			wet = waters(ctx, "(way[\"waterway\"=\"river\"][\"name\"]" + bb + ";way[\"natural\"=\"coastline\"]" + bb + ";);", m, 60, a, j, REGION);
			save(ctx, m, f);
			setDry(ctx, f, !wet);
		}
		index(ctx, c, file);
		return wet;
	}

	private static synchronized void index(Context ctx, Cities.City c, String file) throws org.json.JSONException {
		org.json.JSONObject ix = index(ctx);
		ix.put(c.key(), file);
		Fetcher.prefs(ctx).edit().putString(INDEX, ix.toString()).apply();
	}

	/** The rivers, lakes and coast: the map is good without them too; false when they did not come. */
	private static boolean waters(Context ctx, String q, OffMap m, double tol, Area hold, Job j, int part) {
		try {
			ask(ctx, "[out:xml][timeout:120];" + q + "out geom;", m, tol, hold, j, part);
			return true;
		} catch (Exception e) {
			Log.w(ctx, "HĂRȚI", m.name + ": fără ape (" + e + ")");
			return false;
		}
	}

	private static final String[] SERVERS = { "https://overpass.private.coffee/api/interpreter", "https://overpass-api.de/api/interpreter" };

	/**
	 * Asks Overpass (twice more, at another server, when one fails) and adds the answer to M; returns
	 * how many shapes came. v2.313: all the tries wait at most ANSWER_MS for an answer.
	 */
	private static int ask(Context ctx, String q, OffMap m, double tol, Area hold, final Job j, final int part) throws Exception {
		Exception why = null;
		long until = System.currentTimeMillis() + (j.limit > 0 ? j.limit : ANSWER_MS);
		for (int k = 0; k < 3; k++) {
			if (k > 0) Thread.sleep(k == 1 ? 1000L : 5000L);
			long left = until - System.currentTimeMillis();
			if (left < 5000) break;
			int had = m.shapes.size();
			// v2.312: two public servers in turn (the second when the first one answers with an error).
			HttpURLConnection c = (HttpURLConnection) new URL(SERVERS[k % SERVERS.length] + "?data=" + URLEncoder.encode(q, "UTF-8")).openConnection();
			c.setConnectTimeout((int) Math.min(20000, left));
			// The first server gets most of the time (a big region is worked out before anything is sent).
			c.setReadTimeout((int) Math.min(k == 0 ? 75000 : SILENT_MS, left));
			c.setRequestProperty("User-Agent", "MeteoAlarmAndroid github.com/viorelrb-alt/meteo-alarm-android");
			try {
				int code = c.getResponseCode();
				if (code == 200) {
					final long end = System.currentTimeMillis() + LONGEST_MS;
					InputStream in = new FilterInputStream(c.getInputStream()) {
						@Override
						public int read(byte[] b, int off, int len) throws IOException {
							if (System.currentTimeMillis() > end) throw new SocketTimeoutException("too long");
							int n = super.read(b, off, len);
							if (n > 0) j.bytes[part] += n;
							return n;
						}
					};
					return m.read(new BufferedInputStream(in, 65536), tol, hold);
				}
				why = new IOException("HTTP " + code);
			} catch (Exception e) {
				why = e;
			} finally {
				c.disconnect();
			}
			while (m.shapes.size() > had) m.shapes.remove(m.shapes.size() - 1);
			if (!NetJob.online(ctx)) break;
		}
		throw why != null ? why : new SocketTimeoutException("no answer");
	}

	private static String box(OffMap m) {
		return String.format(Locale.US, "(%.4f,%.4f,%.4f,%.4f)", m.s, m.w, m.n, m.e);
	}

	private static double[] bounds(Area a) {
		double[] b = { 90, 180, -90, -180 };
		for (double[] r : a.rings) for (int i = 0; i < r.length; i += 2) {
			b[0] = Math.min(b[0], r[i]);
			b[1] = Math.min(b[1], r[i + 1]);
			b[2] = Math.max(b[2], r[i]);
			b[3] = Math.max(b[3], r[i + 1]);
		}
		return b;
	}

	private static double km2(double[] b) {
		return (b[2] - b[0]) * 111.2 * (b[3] - b[1]) * 111.2 * Math.cos(Math.toRadians((b[0] + b[2]) / 2));
	}

	private static String lang() {
		return Tr.lang().equals("us") ? "en" : Tr.lang();
	}

	private static void save(Context ctx, OffMap m, File f) throws IOException {
		File tmp = new File(f.getPath() + ".part");
		DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(new FileOutputStream(tmp))));
		try {
			m.write(o);
		} finally {
			o.close();
		}
		if (!tmp.renameTo(f)) throw new IOException("rename");
		Log.i(ctx, "HĂRȚI", m.name + ": " + m.shapes.size() + " linii, " + f.length() / 1024 + " KB");
		forgetLoaded();
	}

	// --- Deleting -----------------------------------------------------------------------------------

	private static boolean wanted(Context ctx, Cities.City c) {
		SharedPreferences p = Fetcher.prefs(ctx);
		if (c.same(Cities.City.fromKey(p.getString("city", "")))) return true;
		for (String k : lines(p.getString("screens", ""))) if (c.same(Cities.City.fromKey(k))) return true;
		return false;
	}

	/** Town C was deleted from the list: its streets go, and its region when no other town uses it. */
	static synchronized void erase(Context ctx, Cities.City c) {
		SharedPreferences p = Fetcher.prefs(ctx);
		Set<String> want = lines(p.getString(WANT, ""));
		org.json.JSONObject ix = index(ctx), left = new org.json.JSONObject();
		String region = "";
		Set<String> used = new HashSet<String>();
		try {
			for (java.util.Iterator<String> it = ix.keys(); it.hasNext();) {
				String k = it.next();
				if (c.same(Cities.City.fromKey(k))) region = ix.optString(k, "");
				else {
					left.put(k, ix.optString(k, ""));
					used.add(ix.optString(k, ""));
				}
			}
		} catch (org.json.JSONException e) {
			return;
		}
		for (String k : new ArrayList<String>(want)) if (c.same(Cities.City.fromKey(k))) want.remove(k);
		p.edit().putString(INDEX, left.toString()).putString(WANT, join(want)).apply();
		last.remove(c.key());
		boolean gone = new File(dir(ctx), townFile(c)).delete();
		if (region.length() > 0 && !used.contains(region)) gone |= new File(dir(ctx), region).delete();
		if (gone) Log.i(ctx, "HĂRȚI", c.name + ": hărțile șterse odată cu localitatea");
		forgetLoaded();
	}

	private static long size(Context ctx) {
		long n = 0;
		File[] fs = dir(ctx).listFiles();
		if (fs != null) for (File f : fs) n += f.length();
		return n;
	}

	private static org.json.JSONObject index(Context ctx) {
		try {
			return new org.json.JSONObject(Fetcher.prefs(ctx).getString(INDEX, "{}"));
		} catch (org.json.JSONException e) {
			return new org.json.JSONObject();
		}
	}

	private static Set<String> lines(String s) {
		Set<String> l = new java.util.LinkedHashSet<String>();
		for (String k : s.split("\n")) if (k.length() > 0) l.add(k);
		return l;
	}

	private static String join(Set<String> l) {
		StringBuilder b = new StringBuilder();
		for (String k : l) b.append(b.length() > 0 ? "\n" : "").append(k);
		return b.toString();
	}

	// --- Showing ------------------------------------------------------------------------------------

	private static final class Kept {
		File f;
		OffMap head, map;
		boolean loading;
		long used;
	}

	private static List<Kept> kept;
	private static OffMap land;
	private static boolean landAsked;

	private static synchronized void forgetLoaded() {
		kept = null;
	}

	/** v2.327: a file came from outside save(): the list of the maps read is made again. */
	static void forget() {
		forgetLoaded();
	}

	/** v2.327: a kept map read (HEAD: only its name and box). */
	static OffMap readMap(InputStream in, boolean head) throws IOException {
		return read(in, head);
	}

	/** The kept maps that reach into the box S, W, N, E, the region's before the towns'; R runs when one more is read. */
	static synchronized List<OffMap> in(final Context ctx, double s, double w, double n, double e, final Runnable r) {
		if (kept == null) {
			kept = new ArrayList<Kept>();
			File[] fs = dir(ctx).listFiles();
			if (fs != null) for (File f : fs) {
				if (!f.getName().endsWith(".map")) continue;
				try {
					Kept k = new Kept();
					k.f = f;
					k.head = read(new FileInputStream(f), true);
					kept.add(k);
				} catch (IOException x) {
					Log.w(ctx, "HĂRȚI", "hartă necitită, ștearsă: " + f.getName());
					f.delete();
				}
			}
		}
		List<OffMap> out = new ArrayList<OffMap>();
		long now = System.currentTimeMillis();
		int loaded = 0;
		for (byte type : new byte[] { OffMap.REGION, OffMap.TOWN }) for (final Kept k : kept) {
			if (k.head.type != type || k.head.n < s || k.head.s > n || k.head.e < w || k.head.w > e) continue;
			k.used = now;
			if (k.map != null) out.add(k.map);
			else if (!k.loading) {
				k.loading = true;
				new Thread(new Runnable() {
					public void run() {
						OffMap m = null;
						try {
							m = read(new FileInputStream(k.f), false);
						} catch (Throwable x) {
							Log.w(ctx, "HĂRȚI", "hartă necitită: " + k.f.getName() + " (" + x + ")");
						}
						synchronized (OffMaps.class) {
							k.map = m;
							k.loading = m == null; // a broken one is not read again and again
						}
						if (m != null) new Handler(Looper.getMainLooper()).post(r);
					}
				}).start();
			}
		}
		// At most 6 maps stay in memory: the ones not seen lately go.
		for (Kept k : kept) if (k.map != null) loaded++;
		if (loaded > 6) for (Kept k : kept) if (k.map != null && now - k.used > 60000) k.map = null;
		return out;
	}

	/** The land and the large lakes of Europe and the US, coarse (assets/land.bin); null while it is read. */
	static synchronized OffMap land(final Context ctx, final Runnable r) {
		if (land == null && !landAsked) {
			landAsked = true;
			new Thread(new Runnable() {
				public void run() {
					try {
						OffMap m = read(ctx.getAssets().open("land.bin"), false);
						synchronized (OffMaps.class) {
							land = m;
						}
						new Handler(Looper.getMainLooper()).post(r);
					} catch (IOException e) {
						Log.w(ctx, "HĂRȚI", "conturul uscatului: " + e);
					}
				}
			}).start();
		}
		return land;
	}

	private static OffMap read(InputStream in, boolean head) throws IOException {
		DataInputStream i = new DataInputStream(new BufferedInputStream(new GZIPInputStream(in), 65536));
		try {
			return OffMap.load(i, head);
		} finally {
			i.close();
		}
	}
}
