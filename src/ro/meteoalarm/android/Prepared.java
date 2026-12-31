package ro.meteoalarm.android;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Warnings;

/**
 * v2.320 (Viorel 24.12): the maps we prepared (Overture, ODbL; one file for the region and one with all its
 * streets, on GitHub, the same files copied to Google Drive as a back-up). The app asks them first and goes
 * to OpenStreetMap only where we have no map. The size is known from index.txt, so the percentage is exact.
 */
final class Prepared {
	static final String BASE = "https://raw.githubusercontent.com/viorelrb-alt/meteo-alarm-android/main/harti/";
	/** The Google Doc with "file=id" lines (the Drive back-up); empty until it is made. */
	static final String DRIVE_DOC = "";
	/** The Drive document id given by index.txt ("#drive=ID" line), so it can change without a new version. */
	private static String driveDoc = DRIVE_DOC;
	private static final long INDEX_MS = 6L * 3600 * 1000;
	private static Map<String, String[]> ix;
	private static long ixAt;
	private static Map<String, String> drive;
	/** v2.327: how far the file now downloaded is (0..1), for the percentage of NAVIGARE; -1 when none. */
	static volatile float pct = -1;

	private Prepared() {
	}

	/** The id of the region of the country CC that holds LA, LO ("it-toscana"), null when it is not in regions.txt. */
	static String id(Context ctx, Cities.City c) {
		// Romania: one file per county, ro-<county> (regions.txt has no rows for it).
		if (c.country.equals("ro")) return "ro-" + Warnings.fold(c.county).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
		return id(ctx, c.country, c.lat, c.lon, c);
	}

	/** Only a point is known: the region of the saved town near it, else the box. */
	static String id(Context ctx, String cc, double la, double lo) {
		Cities.City c = Kept.near(ctx, la, lo);
		return id(ctx, cc, la, lo, c != null && c.country.equals(cc) ? c : null);
	}

	private static String plain(String s) {
		return Warnings.fold(s).replaceAll("[^\\p{L}\\p{N}]+", "");
	}

	/**
	 * v3.032.06 (the Log from Italy: Florence got the streets of Emilia-Romagna, whose box is smaller and holds it too):
	 * among the regions whose box holds the point, the one TOWN names as its own; the smallest box only when none is named.
	 */
	private static String id(Context ctx, String cc, double la, double lo, Cities.City town) {
		java.util.Set<String> own = new java.util.HashSet<String>();
		if (town != null) {
			for (String s : (town.county + "/" + town.match).split("/")) if (s.trim().length() > 0) own.add(plain(s));
			if (cc.equals("it")) {
				String r = ro.meteoalarm.android.core.ItZones.region(town.county, town.match);
				own.clear(); // a province or a town never stands for the region
				if (r != null) own.add(plain(r.replace("Emilia e Romagna", "Emilia-Romagna")));
			}
		}
		boolean named = false;
		String best = null;
		double bestA = 1e18;
		try {
			java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(ctx.getAssets().open("regions.txt"), "UTF-8"));
			String l;
			while ((l = r.readLine()) != null) {
				if (l.startsWith("#")) continue;
				String[] p = l.split("\\|");
				if (p.length < 6 || !p[0].equals(cc)) continue;
				double s = Double.parseDouble(p[2]), w = Double.parseDouble(p[3]), n = Double.parseDouble(p[4]), e = Double.parseDouble(p[5]);
				if (la < s || la > n || lo < w || lo > e) continue;
				double a = (n - s) * (e - w);
				boolean mine = own.contains(plain(p[1]));
				if (named && !mine) continue;
				if (a < bestA || mine && !named) {
					named = mine;
					bestA = a;
					best = p[0] + "-" + Warnings.fold(p[1]).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
				}
			}
			r.close();
		} catch (Exception x) {
			return null;
		}
		return best;
	}

	private static byte[] bytes(String u, int max) throws IOException {
		HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
		c.setConnectTimeout(15000);
		c.setReadTimeout(30000);
		try {
			if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
			InputStream in = c.getInputStream();
			java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
			byte[] b = new byte[8192];
			int n;
			while ((n = in.read(b)) > 0 && o.size() < max) o.write(b, 0, n);
			return o.toByteArray();
		} finally {
			c.disconnect();
		}
	}

	/** "file|bytes|sha256" lines of index.txt, kept 6 hours; null when the index does not come. */
	private static synchronized Map<String, String[]> index() {
		if (ix != null && System.currentTimeMillis() - ixAt < INDEX_MS) return ix;
		try {
			Map<String, String[]> m = new HashMap<String, String[]>();
			for (String l : new String(bytes(BASE + "index.txt", 4 << 20), "UTF-8").split("\n")) {
				if (l.startsWith("#drive=")) driveDoc = l.substring(7).trim();
				String[] p = l.trim().split("\\|");
				if (p.length >= 3) m.put(p[0], new String[] { p[1], p[2] });
			}
			if (!m.isEmpty()) {
				ix = m;
				ixAt = System.currentTimeMillis();
			}
		} catch (Exception e) {
			// no index now: the maps of OpenStreetMap
		}
		return ix;
	}

	/** True when we have the prepared file NAME. */
	static boolean has(String name) {
		Map<String, String[]> m = index();
		return (m != null && m.containsKey(name)) || driveId(name) != null;
	}

	/** NAME is on GitHub (Italy and Romania); the other countries are on Drive only. */
	static boolean onGithub(String name) {
		Map<String, String[]> m = index();
		return m != null && m.containsKey(name);
	}

	/** The Drive id of NAME (from the back-up document), null when none. */
	private static synchronized String driveId(String name) {
		if (driveDoc.length() == 0) return null;
		try {
			if (drive == null) {
				Map<String, String> m = new HashMap<String, String>();
				for (String l : new String(bytes("https://docs.google.com/document/d/" + driveDoc + "/export?format=txt", 1 << 20), "UTF-8").split("\n")) {
					int k = l.indexOf('=');
					if (k > 0) m.put(l.substring(0, k).trim(), l.substring(k + 1).trim());
				}
				drive = m;
			}
		} catch (Exception e) {
			return null;
		}
		return drive.get(name);
	}

	/**
	 * Downloads NAME into DEST (GitHub, then Google Drive when GitHub does not answer); the percentage of PART
	 * of job J follows the bytes received. False when we have no such map; an IOException when it did not come.
	 */
	static boolean get(Context ctx, String name, File dest, OffMaps.Job j, int part) throws IOException {
		Map<String, String[]> m = index();
		String[] e = m == null ? null : m.get(name);
		String id = driveId(name);
		if (e == null && id == null) return false;
		long total = e == null ? -1 : Long.parseLong(e[0]);
		IOException last = null;
		String[] urls = { e == null ? null : BASE + name, null };
		if (id != null) urls[1] = "https://drive.google.com/uc?export=download&id=" + id;
		long t0 = System.currentTimeMillis();
		for (String u : urls) {
			if (u == null) continue;
			File tmp = new File(dest.getPath() + ".part");
			try {
				HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
				c.setConnectTimeout(15000);
				c.setReadTimeout(30000);
				if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
				long size = e != null && u.startsWith(BASE) ? total : c.getContentLengthLong();
				MessageDigest md = MessageDigest.getInstance("SHA-256");
				InputStream in = c.getInputStream();
				FileOutputStream o = new FileOutputStream(tmp);
				byte[] b = new byte[16384];
				long got = 0;
				int n;
				while ((n = in.read(b)) > 0) {
					o.write(b, 0, n);
					md.update(b, 0, n);
					got += n;
					pct = size > 0 ? Math.min(0.99f, (float) got / size) : Math.min(0.9f, got / 20e6f);
					if (j != null) {
						j.bytes[part] = got;
						j.done[part] = size > 0 ? Math.min(0.99f, (float) got / size) : Math.min(0.9f, got / 20e6f);
					}
				}
				o.close();
				c.disconnect();
				StringBuilder h = new StringBuilder();
				for (byte x : md.digest()) h.append(String.format("%02x", x & 255));
				boolean github = e != null && u.startsWith(BASE);
				if (github ? (got != total || !h.toString().equalsIgnoreCase(e[1])) : got < 1000) throw new IOException("the file " + name + " is not whole");
				dest.delete();
				if (!tmp.renameTo(dest)) throw new IOException("cannot save " + name);
				if (j != null) j.done[part] = 1f;
				Log.i(ctx, "HĂRȚI", name + ": de pe " + (u.startsWith(BASE) ? "GitHub" : "Drive") + ", " + got / 1024 + " KB, " + (System.currentTimeMillis() - t0) / 1000 + " s");
				return true;
			} catch (Exception x) {
				last = x instanceof IOException ? (IOException) x : new IOException(x);
				tmp.delete();
				Log.w(ctx, "HĂRȚI", name + ": " + (u.startsWith(BASE) ? "GitHub" : "Drive") + " nu a dat harta (" + x + ")");
			}
		}
		throw last == null ? new IOException("no source") : last;
	}
}
