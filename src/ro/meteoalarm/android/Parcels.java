package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

import ro.meteoalarm.android.core.Farm;
import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.Weather;

/**
 * Farmer mode (v2.50, Viorel 2026-11-07): the farmer's parcels, kept only on this phone until the
 * farmer deletes them; each with its last download and its statistics, a line per day, kept 28
 * days. The rain / wind alerts of the parcels that have them on, and the notices promised when
 * Open-Meteo did not answer, come from here, in the background.
 */
final class Parcels {
	static final class Parcel {
		long id;
		String name;
		double lat, lon;
		boolean alerts;
		/** v6.00: the parcel's corners (lat, lon × 4; v6.10: 4 to 7 points), or null. */
		double[] corners;
		/**
		 * v2.001 (Viorel): the crop (a key of Agro.CROPS, or the farmer's own name), its type for
		 * the thresholds (Agro.WINTER…, -1 unknown) and the sowing date ("yyyy-MM-dd", "" none).
		 */
		String crop = "", sow = "";
		int ctype = -1;
		/** v2.280: the earliest sowing of its subparcels (the season's archive starts there), null: SOW. */
		String seasonSow;
		/** v2.280: as a subparcel ("4A"; "" the whole parcel). Not kept. */
		String subCode = "";

		String line() {
			String c = "";
			if (corners != null || crop.length() > 0 || sow.length() > 0) {
				StringBuilder b = new StringBuilder("\t");
				if (corners != null) for (int k = 0; k < corners.length / 2; k++) b.append(k > 0 ? ";" : "").append(corners[2 * k]).append(',').append(corners[2 * k + 1]);
				if (crop.length() > 0 || sow.length() > 0) b.append('\t').append(crop.replace('\t', ' ').replace('\n', ' ')).append('\t').append(ctype).append('\t').append(sow).append(seasonSow != null ? "\t" + seasonSow : "");
				c = b.toString();
			}
			return id + "\t" + name.replace('\t', ' ').replace('\n', ' ') + "\t" + lat + "\t" + lon + "\t" + (alerts ? 1 : 0) + c;
		}

		/** v2.001: the crop with its thresholds (null when none chosen). */
		ro.meteoalarm.android.core.Agro.Crop crop() {
			if (crop.length() == 0) return null;
			ro.meteoalarm.android.core.Agro.Crop c = ro.meteoalarm.android.core.Agro.crop(crop);
			return c != null ? c : ro.meteoalarm.android.core.Agro.own(crop, ctype);
		}

		/** v2.001: the area (ha) inside the corners, NaN without them. */
		double hectares() {
			if (corners == null || corners.length < 6) return Double.NaN;
			int n = corners.length / 2;
			double cos = Math.cos(Math.toRadians(lat)), m = 111320, s = 0;
			for (int k = 0; k < n; k++) {
				int j = (k + 1) % n;
				double x1 = corners[2 * k + 1] * m * cos, y1 = corners[2 * k] * m, x2 = corners[2 * j + 1] * m * cos, y2 = corners[2 * j] * m;
				s += x1 * y2 - x2 * y1;
			}
			return Math.abs(s) / 2 / 10000;
		}

		/** v2.001: the perimeter (km), NaN without corners. */
		double perimeter() {
			if (corners == null || corners.length < 6) return Double.NaN;
			int n = corners.length / 2;
			double cos = Math.cos(Math.toRadians(lat)), m = 111320, s = 0;
			for (int k = 0; k < n; k++) {
				int j = (k + 1) % n;
				double dx = (corners[2 * j + 1] - corners[2 * k + 1]) * m * cos, dy = (corners[2 * j] - corners[2 * k]) * m;
				s += Math.sqrt(dx * dx + dy * dy);
			}
			return s / 1000;
		}

		/** v6.00: the north-west corner (the top left on the map), or null without corners. */
		double[] nw() {
			if (corners == null) return null;
			int best = 0;
			double bs = Double.MAX_VALUE, cos = Math.cos(Math.toRadians(lat));
			for (int k = 0; k < corners.length / 2; k++) {
				double s = corners[2 * k + 1] * cos - corners[2 * k];
				if (s < bs) {
					bs = s;
					best = k;
				}
			}
			return new double[] { corners[2 * best], corners[2 * best + 1] };
		}

		static Parcel of(String l) {
			String[] p = l.split("\t", -1);
			if (p.length < 4) return null;
			try {
				Parcel x = new Parcel();
				x.id = Long.parseLong(p[0]);
				x.name = p[1];
				x.lat = Double.parseDouble(p[2]);
				x.lon = Double.parseDouble(p[3]);
				x.alerts = p.length > 4 && p[4].equals("1");
				if (p.length > 5) {
					String[] cs = p[5].split(";");
					if (cs.length >= 3 && cs.length <= 12) {
						double[] c = new double[2 * cs.length];
						for (int k = 0; k < cs.length; k++) {
							String[] ll = cs[k].split(",");
							c[2 * k] = Double.parseDouble(ll[0]);
							c[2 * k + 1] = Double.parseDouble(ll[1]);
						}
						x.corners = c;
					}
				}
				if (p.length > 8) {
					x.crop = p[6];
					try {
						x.ctype = Integer.parseInt(p[7]);
					} catch (Exception e) {
						x.ctype = -1;
					}
					x.sow = p[8].length() == 10 ? p[8] : "";
					if (p.length > 9 && p[9].length() == 10) x.seasonSow = p[9];
				}
				return x;
			} catch (Exception e) {
				return null;
			}
		}
	}

	/** Background look at the parcels with alerts: every 3 hours, for the next 12 hours. */
	static final long ALERT_MS = 3 * 3600000L;
	static final int ALERT_HOURS = 12;

	private Parcels() {
	}

	private static SharedPreferences prefs(Context ctx) {
		return Fetcher.prefs(ctx);
	}

	/** Farmer mode is on. */
	static boolean farmer(Context ctx) {
		return prefs(ctx).getBoolean("farmer", false);
	}

	/**
	 * v3.010 (Fermier 3.0, faza 1): while Fermier 3.0 is on, the list of parcels is the 5 examples
	 * near Călărași, kept under their own keys; the farmer's real parcels are not touched and
	 * come back when it is turned off (their alerts, the backup and the export go on with them).
	 */
	static boolean demo(Context ctx) {
		return Demo3.on(ctx);
	}

	/** The key of a list: the real one, or the examples' (suffix 3) while Fermier 3.0 is on. */
	private static String key(Context ctx, String name) {
		return demo(ctx) ? name + "3" : name;
	}

	/** The farmer's real parcels, whether Fermier 3.0 is on or not (alerts, backup, export). */
	static synchronized List<Parcel> real(Context ctx) {
		return read(prefs(ctx).getString("parcels", ""));
	}

	static synchronized List<Parcel> all(Context ctx) {
		return read(prefs(ctx).getString(key(ctx, "parcels"), ""));
	}

	private static List<Parcel> read(String text) {
		List<Parcel> out = new ArrayList<Parcel>();
		for (String l : text.split("\n")) {
			Parcel p = Parcel.of(l);
			if (p != null) out.add(p);
		}
		return out;
	}

	/**
	 * The parcels in the order of their names, the numbers in them by value ("parcela 9" before
	 * "parcela 96/5" before "parcela 120"), letters without case and diacritics (Viorel 2026-11-07).
	 */
	static List<Parcel> sorted(Context ctx) {
		List<Parcel> l = all(ctx);
		// v2.280 (Viorel 01.12): the order set on the Parcels page (moved by hand) first; the others after, by name.
		final java.util.Map<Long, Integer> at = new java.util.HashMap<Long, Integer>();
		String[] ord = prefs(ctx).getString(key(ctx, "parcelOrder"), "").split(",");
		for (int k = 0; k < ord.length; k++) try {
			if (ord[k].length() > 0) at.put(Long.parseLong(ord[k]), k);
		} catch (NumberFormatException e) {
			// skip
		}
		java.util.Collections.sort(l, new java.util.Comparator<Parcel>() {
			public int compare(Parcel a, Parcel b) {
				Integer x = at.get(a.id), y = at.get(b.id);
				if (x != null || y != null) return x == null ? 1 : y == null ? -1 : x - y;
				int c = natural(a.name, b.name);
				return c != 0 ? c : Long.compare(a.id, b.id);
			}
		});
		return l;
	}

	/** v2.280: the parcels' order (their ids) as moved on the Parcels page. */
	static void order(Context ctx, List<Long> ids) {
		StringBuilder b = new StringBuilder();
		for (long id : ids) b.append(b.length() > 0 ? "," : "").append(id);
		prefs(ctx).edit().putString(key(ctx, "parcelOrder"), b.toString()).apply();
	}

	static int natural(String a, String b) {
		a = ro.meteoalarm.android.core.Warnings.fold(a);
		b = ro.meteoalarm.android.core.Warnings.fold(b);
		int i = 0, j = 0;
		while (i < a.length() && j < b.length()) {
			char x = a.charAt(i), y = b.charAt(j);
			if (Character.isDigit(x) && Character.isDigit(y)) {
				int i2 = i, j2 = j;
				while (i2 < a.length() && Character.isDigit(a.charAt(i2))) i2++;
				while (j2 < b.length() && Character.isDigit(b.charAt(j2))) j2++;
				String na = a.substring(i, i2).replaceFirst("^0+(?=.)", ""), nb = b.substring(j, j2).replaceFirst("^0+(?=.)", "");
				if (na.length() != nb.length()) return na.length() - nb.length();
				int c = na.compareTo(nb);
				if (c != 0) return c;
				i = i2;
				j = j2;
			} else {
				if (x != y) return x - y;
				i++;
				j++;
			}
		}
		return (a.length() - i) - (b.length() - j);
	}

	static Parcel get(Context ctx, long id) {
		for (Parcel p : all(ctx)) if (p.id == id) return p;
		return null;
	}

	private static synchronized void saveAll(Context ctx, List<Parcel> l) {
		StringBuilder b = new StringBuilder();
		for (Parcel p : l) b.append(p.line()).append('\n');
		prefs(ctx).edit().putString(key(ctx, "parcels"), b.toString()).commit();
	}

	/** Adds or changes P (by its id). */
	static synchronized void put(Context ctx, Parcel p) {
		List<Parcel> l = all(ctx);
		boolean found = false;
		for (int k = 0; k < l.size(); k++) if (l.get(k).id == p.id) {
			l.set(k, p);
			found = true;
		}
		if (!found) l.add(p);
		saveAll(ctx, l);
	}

	/** Deletes the parcel with its data and statistics. */
	static synchronized void delete(Context ctx, long id) {
		List<Parcel> l = all(ctx);
		for (int k = l.size() - 1; k >= 0; k--) if (l.get(k).id == id) l.remove(k);
		saveAll(ctx, l);
		ctx.deleteFile(dataFile(id));
		ctx.deleteFile(statsFile(id));
		ctx.deleteFile(seasonFile(id));
		CropStore.forget(ctx, id);
		FarmAlerts.forget(ctx, id);
		for (String part : new String[] { "forecast.json", "uv.json", "air.json", "warn.xml" }) ctx.deleteFile(Fetcher.parcelFile(id, part));
		prefs(ctx).edit().remove("pmf_" + id).remove("pms_" + id).remove("pf_" + id).remove("pa_" + id).remove("pn_" + id + "_r").remove("pn_" + id + "_w").remove("pn_" + id + "_s").remove("pd_" + id).remove("pt_" + id).remove("pp_" + id).apply();
	}

	// --- v5.40 (Viorel): the bin: a deleted parcel is kept 15 days and can be restored ----------

	static final long BIN_MS = 15 * 86400000L;

	/** A parcel in the bin and when it was put there. */
	static final class Binned {
		Parcel p;
		long at;
	}

	/** The bin, the newest first; parcels older than 15 days are deleted for good. */
	static synchronized List<Binned> bin(Context ctx) {
		List<Binned> out = new ArrayList<Binned>();
		boolean gone = false;
		long now = System.currentTimeMillis();
		for (String l : prefs(ctx).getString(key(ctx, "parcelBin"), "").split("\n")) {
			int t = l.indexOf('\t');
			if (t <= 0) continue;
			try {
				Binned b = new Binned();
				b.at = Long.parseLong(l.substring(0, t));
				b.p = Parcel.of(l.substring(t + 1));
				if (b.p == null) continue;
				if (now - b.at > BIN_MS) {
					forget(ctx, b.p.id);
					gone = true;
					continue;
				}
				out.add(b);
			} catch (Exception e) {
				// a broken line
			}
		}
		java.util.Collections.sort(out, new java.util.Comparator<Binned>() {
			public int compare(Binned a, Binned b) {
				return Long.compare(b.at, a.at);
			}
		});
		if (gone) saveBin(ctx, out);
		return out;
	}

	private static synchronized void saveBin(Context ctx, List<Binned> l) {
		StringBuilder b = new StringBuilder();
		for (Binned x : l) b.append(x.at).append('\t').append(x.p.line()).append('\n');
		prefs(ctx).edit().putString(key(ctx, "parcelBin"), b.toString()).commit();
	}

	/** Moves the parcel to the bin (its statistics are kept; the forecasts are downloaded again on restoring). */
	static synchronized void trash(Context ctx, long id) {
		Parcel p = get(ctx, id);
		if (p == null) return;
		List<Parcel> l = all(ctx);
		for (int k = l.size() - 1; k >= 0; k--) if (l.get(k).id == id) l.remove(k);
		saveAll(ctx, l);
		List<Binned> b = bin(ctx);
		Binned x = new Binned();
		x.p = p;
		x.at = System.currentTimeMillis();
		b.add(0, x);
		saveBin(ctx, b);
		ctx.deleteFile(dataFile(id));
		for (String part : new String[] { "forecast.json", "uv.json", "air.json", "warn.xml" }) ctx.deleteFile(Fetcher.parcelFile(id, part));
		prefs(ctx).edit().remove("pmf_" + id).remove("pf_" + id).apply();
	}

	/** The saved parcel with NAME (letters' case aside), null when none. */
	static Parcel named(Context ctx, String name) {
		for (Parcel p : all(ctx)) if (p.name.trim().equalsIgnoreCase(name.trim())) return p;
		return null;
	}

	/** Brings parcel ID back from the bin as NAME; the parcel REPLACED (if any) goes to the bin. */
	static synchronized Parcel restore(Context ctx, long id, String name, Parcel replaced) {
		List<Binned> b = bin(ctx);
		Parcel back = null;
		for (int k = b.size() - 1; k >= 0; k--) if (b.get(k).p.id == id) back = b.remove(k).p;
		if (back == null) return null;
		saveBin(ctx, b);
		if (replaced != null) trash(ctx, replaced.id);
		back.name = name;
		put(ctx, back);
		return back;
	}

	/** Everything kept for parcel ID goes (out of the bin after 15 days). */
	private static void forget(Context ctx, long id) {
		ctx.deleteFile(dataFile(id));
		ctx.deleteFile(statsFile(id));
		ctx.deleteFile(seasonFile(id));
		CropStore.forget(ctx, id);
		FarmAlerts.forget(ctx, id);
		for (String part : new String[] { "forecast.json", "uv.json", "air.json", "warn.xml" }) ctx.deleteFile(Fetcher.parcelFile(id, part));
		prefs(ctx).edit().remove("pmf_" + id).remove("pms_" + id).remove("pf_" + id).remove("pa_" + id).remove("pn_" + id + "_r").remove("pn_" + id + "_w").remove("pn_" + id + "_s").remove("pd_" + id).remove("pt_" + id).remove("pp_" + id).apply();
	}

	static String dataFile(long id) {
		return "parcel-" + id + ".json";
	}

	static String statsFile(long id) {
		return "parcel-" + id + "-stats.txt";
	}

	/** The last download of the parcel (null when none). */
	static Farm.Data data(Context ctx, long id) {
		String s = Fetcher.read(ctx, dataFile(id));
		try {
			return s == null ? null : Farm.parse(s);
		} catch (Exception e) {
			return null;
		}
	}

	/** When the parcel's data came (0 never). */
	static long fetched(Context ctx, long id) {
		return prefs(ctx).getLong("pf_" + id, 0);
	}

	static String seasonFile(long id) {
		return "parcel-" + id + "-season.json";
	}

	/**
	 * v2.001: the day the season's growing degree days start: the sowing date (orchard / vine: the
	 * 1st of January, when planted before), at most a year back; "" without a sowing date.
	 */
	static String seasonStart(Parcel p, String today) {
		String s = p.seasonSow != null && p.seasonSow.length() == 10 ? p.seasonSow : p.sow;
		if (s.length() != 10) return "";
		ro.meteoalarm.android.core.Agro.Crop c = p.crop();
		if (c != null && c.type == ro.meteoalarm.android.core.Agro.TREES && s.compareTo(today.substring(0, 4) + "-01-01") < 0) s = today.substring(0, 4) + "-01-01";
		String min = ro.meteoalarm.android.core.Agro.plus(today, -365);
		return s.compareTo(min) < 0 ? min : s;
	}

	/**
	 * v2.001: off the main thread, the season's days from the archive of Open-Meteo (ERA5): from
	 * a year before the season's start to a few days ago, once a day. Returns the answer (or the
	 * kept one, null when none).
	 */
	static String season(Context ctx, Parcel p, boolean download) {
		boolean example = Demo3.isExample(p.id);
		Calendar now = example ? ro.meteoalarm.android.core.Crops.now() : Calendar.getInstance();
		String today = Farm.date(now, 0), start = seasonStart(p, today);
		if (start.length() == 0) return null;
		String key = start + "|" + today + "|" + p.lat + "|" + p.lon, kept = Fetcher.read(ctx, seasonFile(p.id));
		if (kept != null && key.equals(prefs(ctx).getString("ps_" + p.id, ""))) return kept;
		if (!download) return kept;
		try {
			String from = ro.meteoalarm.android.core.Agro.plus(start, -365), to = Farm.date(now, -2);
			if (from.compareTo(to) > 0) return kept;
			// v3.030: on a trial day the season is read a year earlier and moved forward
			String trial = example ? ro.meteoalarm.android.core.Crops.testDay() : "";
			int shift = trial.length() == 0 ? 0 : ro.meteoalarm.android.core.Agro.between(Demo3.lastYear(trial), trial);
			String json = Weather.get(ro.meteoalarm.android.core.Agro.archiveUrl(p.lat, p.lon, ro.meteoalarm.android.core.Agro.plus(from, -shift),
					ro.meteoalarm.android.core.Agro.plus(to, -shift), tz()));
			if (shift != 0) json = ro.meteoalarm.android.core.Agro.shiftDates(json, shift);
			Fetcher.write(ctx, seasonFile(p.id), json);
			prefs(ctx).edit().putString("ps_" + p.id, key).apply();
			Log.i(ctx, "FERMIER", "sezonul parcelei " + p.name + " descărcat: " + from + " – " + to);
			return json;
		} catch (Exception e) {
			Log.e(ctx, "FERMIER", "sezonul parcelei " + p.name + ": " + e.getMessage());
			return kept;
		}
	}

	static String stats(Context ctx, long id) {
		return Fetcher.read(ctx, statsFile(id));
	}

	/** The time zone of the parcels (the phone's). */
	static String tz() {
		return TimeZone.getDefault().getID();
	}

	/**
	 * Off the main thread: downloads parcel P (the last 28 days and the next 3) and puts its days in
	 * the statistics; throws when Open-Meteo does not answer.
	 */
	static Farm.Data fetch(Context ctx, Parcel p) throws Exception {
		boolean example = Demo3.isExample(p.id);
		String trial = example ? ro.meteoalarm.android.core.Crops.testDay() : "";
		String json;
		if (trial.length() > 0) {
			// v3.030: the trial day's weather is the one of the same day of the year before (the archive)
			String then = Demo3.lastYear(trial);
			json = ro.meteoalarm.android.core.Agro.shiftDates(Weather.get(ro.meteoalarm.android.core.Agro.archiveHourlyUrl(p.lat, p.lon,
					ro.meteoalarm.android.core.Agro.plus(then, -Farm.KEEP_DAYS), ro.meteoalarm.android.core.Agro.plus(then, Farm.AHEAD), tz())),
					ro.meteoalarm.android.core.Agro.between(then, trial));
		} else json = Weather.get(Farm.url(p.lat, p.lon, tz(), Farm.KEEP_DAYS, Farm.AHEAD));
		Farm.Data d = Farm.parse(json);
		Fetcher.write(ctx, dataFile(p.id), json);
		Calendar now = example ? ro.meteoalarm.android.core.Crops.now() : Calendar.getInstance();
		String today = Farm.date(now, 0), oldest = Farm.date(now, -Farm.KEEP_DAYS);
		Fetcher.write(ctx, statsFile(p.id), Farm.merge(stats(ctx, p.id), Farm.days(d, today), oldest));
		prefs(ctx).edit().putLong("pf_" + p.id, System.currentTimeMillis()).apply();
		Log.i(ctx, "FERMIER", "parcela " + p.name + " descărcată: " + d.size() + " ore");
		return d;
	}

	/** Open-Meteo did not answer for parcel ID: the notice comes when its data are downloaded. */
	static void pending(Context ctx, long id) {
		prefs(ctx).edit().putBoolean("pp_" + id, true).apply();
	}

	/** The farmer's forecast of the main screen did not come: notified when it does. */
	static void pendingMain(Context ctx) {
		prefs(ctx).edit().putBoolean("farmPending", true).apply();
	}

	/** Something waits for the background (parcels with alerts, data promised). */
	static boolean anything(Context ctx) {
		for (Parcel p : real(ctx)) if (p.alerts || prefs(ctx).getBoolean("pp_" + p.id, false)) return true;
		return false;
	}

	/**
	 * Off the main thread, from the background refresh and the app's: the promised data of the
	 * parcels (then a notice), and the alerts of the parcels that have them on.
	 */
	static void background(Context ctx) {
		try {
			Lang.apply(ctx);
			SharedPreferences sp = prefs(ctx);
			long now = System.currentTimeMillis();
			if (farmer(ctx)) CropStore.migrate(ctx);
			for (Parcel p : real(ctx)) {
				if (farmer(ctx)) harvestAsk(ctx, p);
				boolean pend = sp.getBoolean("pp_" + p.id, false);
				// v3.30 (Viorel): a parcel's notifications only in farmer mode.
				boolean due = p.alerts && farmer(ctx) && now - sp.getLong("pa_" + p.id, 0) >= ALERT_MS - 60000L;
				boolean on = p.alerts && farmer(ctx);
				if (!pend && !due) {
					// v3.40 (Viorel): rain in the next hour and, in the evening, tomorrow's rain, from the saved data.
					if (on) {
						Farm.Data d0 = data(ctx, p.id);
						if (d0 != null && now - fetched(ctx, p.id) < 6 * 3600000L) soon(ctx, p, d0);
					}
					continue;
				}
				Farm.Data d;
				try {
					d = fetch(ctx, p);
				} catch (Exception e) {
					Log.w(ctx, "FERMIER", "parcela " + p.name + ": Open-Meteo nu a răspuns (" + Fetcher.reason(e, false) + ")");
					if (due) sp.edit().putLong("pa_" + p.id, now - ALERT_MS + 30 * 60000L).apply();
					continue;
				}
				if (pend) {
					// v3.40 (Viorel): no notice any more when the data come after a pause of Open-Meteo.
					sp.edit().remove("pp_" + p.id).apply();
					Log.i(ctx, "FERMIER", "parcela " + p.name + ": date descărcate după pauza Open-Meteo");
				}
				if (on) soon(ctx, p, d);
				if (due) {
					sp.edit().putLong("pa_" + p.id, now).apply();
					check(ctx, p, d);
				}
			}
		} catch (Exception e) {
			Log.e(ctx, "FERMIER", "verificarea parcelelor", e);
		}
	}

	/**
	 * v2.280: "Did you harvest?" as a notice, once a day at most, when a subparcel's crop is ripe (the
	 * estimated or the farmer's harvest date has come); "Not yet" on the parcel page puts it off 7 days.
	 */
	static void harvestAsk(Context ctx, Parcel p) {
		try {
			String today = ro.meteoalarm.android.core.Crops.realToday();
			SharedPreferences sp = prefs(ctx);
			if (today.equals(sp.getString("ph_" + p.id, ""))) return;
			ro.meteoalarm.android.core.Crops.State st = CropStore.state(ctx, p);
			ro.meteoalarm.android.core.Agro.Days days = null;
			for (int i = 0; i < st.subs.size(); i++) {
				ro.meteoalarm.android.core.Crops.Sub s = st.subs.get(i);
				ro.meteoalarm.android.core.Agro.Crop c = s.crop();
				if (c == null) continue;
				if (days == null) days = CropStore.days(ctx, p.id);
				if (!ro.meteoalarm.android.core.Crops.harvestDue(s, ro.meteoalarm.android.core.Crops.harvestEst(c, s.sow, today, days, p.lat, s.mat), today)) continue;
				sp.edit().putString("ph_" + p.id, today).apply();
				// Asked again in 7 days, unless the farmer answers sooner on the parcel page.
				s.askAfter = ro.meteoalarm.android.core.Agro.plus(today, 7);
				CropStore.save(ctx, p, st);
				String where = st.split() ? ro.meteoalarm.android.core.Crops.code(p.name, s.code, true) : p.name;
				Notifier.post(ctx, 3600 + (int) (p.id & 0xFFF), where + " | " + Tr.t("Did you harvest?", "Ai recoltat?"),
						Tr.t(c.en, c.ro) + ": " + Tr.t("the crop should be ripe. Record the harvest on the parcel's page.", "cultura ar trebui să fie coaptă. Notează recolta pe pagina parcelei."));
				Log.i(ctx, "FERMIER", "notificare recoltare: " + where + " (" + c.ro + ")");
				return;
			}
		} catch (Exception e) {
			Log.e(ctx, "FERMIER", "întrebarea de recoltare", e);
		}
	}

	/** Parcel P's alerts: rain or strong wind within 12 hours, each spell notified once. */
	static void check(Context ctx, Parcel p, Farm.Data d) {
		int cur = d.nowIndex(Calendar.getInstance());
		if (cur < 0) return;
		int[] a = Farm.alert(d, cur, ALERT_HOURS);
		SharedPreferences sp = prefs(ctx);
		Cities0 u = new Cities0(ctx);
		// v3.30 (Viorel): snow in the next 12 hours, a notice of its own (it stands for the rain one).
		int snowAt = -1;
		double cm = 0;
		if (d.snow != null) for (int k = cur; k < Math.min(d.size(), cur + ALERT_HOURS + 1); k++) {
			if (Double.isNaN(d.snow[k]) || d.snow[k] < 0.1) continue;
			if (snowAt < 0) snowAt = k;
			cm += d.snow[k];
		}
		if (snowAt >= 0) {
			String key = "pn_" + p.id + "_s";
			long last = sp.getLong(key, 0), at = System.currentTimeMillis();
			if (at - last > 6 * 3600000L) {
				String body = Tr.t("Snow expected from ", "Ninsoare prognozată de la ") + u.clock(d.hourOf(snowAt)) + " · "
						+ (u.imp ? String.format(java.util.Locale.US, "%.1f in", cm / 2.54) : String.format(java.util.Locale.US, "%.1f cm", cm).replace('.', Tr.dot()))
						+ Tr.t(" in the next 12 hours", " în următoarele 12 ore");
				Notifier.post(ctx, 3400 + (int) (p.id & 0xFFF), title(p.name, Tr.t("Snow · ", "Ninsoare · ")), body);
				Log.i(ctx, "NOTIF", "parcela " + p.name + ": " + body);
			}
			sp.edit().putLong(key, at).apply();
		}
		drought(ctx, p, d, cur);
		if (a[1] >= 0) {
			String key = "pn_" + p.id + "_w";
			long last = sp.getLong(key, 0), at = System.currentTimeMillis();
			if (at - last > 6 * 3600000L) {
				double gmax = 0, wmax = 0;
				for (int k = a[1]; k < Math.min(d.size(), cur + ALERT_HOURS + 1); k++) {
					if (!Double.isNaN(d.gust[k])) gmax = Math.max(gmax, d.gust[k]);
					if (!Double.isNaN(d.wind[k])) wmax = Math.max(wmax, d.wind[k]);
				}
				String body = Tr.t("Strong wind from ", "Vânt puternic de la ") + u.clock(d.hourOf(a[1])) + " · " + u.kmh(wmax)
						+ Tr.t(", gusts ", ", rafale ") + u.kmh(gmax);
				Notifier.post(ctx, 3200 + (int) (p.id & 0xFFF), title(p.name, Tr.t("Wind · ", "Vânt · ")), body);
				Log.i(ctx, "NOTIF", "parcela " + p.name + ": " + body);
			}
			sp.edit().putLong(key, at).apply();
		}
		info(ctx, p, d, cur, u);
	}

	/**
	 * v3.40 (Viorel): rain (or snow) possible in the next hour on parcel P, like the phone's weather
	 * app ("Parcel | Rain", "Rain possible within the hour"), again only after 3 dry hours; and after
	 * 8 in the evening, once a day, rain (or snow) possible tomorrow.
	 */
	static void soon(Context ctx, Parcel p, Farm.Data d) {
		Calendar now = Calendar.getInstance();
		int cur = d.nowIndex(now);
		if (cur < 0) return;
		SharedPreferences sp = prefs(ctx);
		long at = System.currentTimeMillis();
		int k = cur + 1;
		if (k < d.size()) {
			double pr = d.prob[k], mm = d.precip[k];
			boolean wet = (!Double.isNaN(pr) && pr >= Weather.RAIN_PROBABILITY) || (!Double.isNaN(mm) && mm >= 0.1);
			if (wet) {
				boolean sn = d.snow != null && !Double.isNaN(d.snow[k]) && d.snow[k] > 0;
				String key = "pn_" + p.id + "_r";
				if (at - sp.getLong(key, 0) > 3 * 3600000L) {
					String body = (sn ? Tr.t("Snow possible within the hour", "Ninsoare posibilă în următoarea oră") : Tr.t("Rain possible within the hour", "Ploaie posibilă în următoarea oră"))
							+ (Double.isNaN(pr) ? "" : " · " + Math.round(pr) + "%");
					Notifier.post(ctx, 3100 + (int) (p.id & 0xFFF), p.name + " | " + (sn ? Tr.t("Snow", "Ninsoare") : Tr.t("Rain", "Ploaie")), body);
					Log.i(ctx, "NOTIF", "parcela " + p.name + ": " + body);
				}
				sp.edit().putLong(key, at).apply();
			}
		}
		if (now.get(Calendar.HOUR_OF_DAY) < 20) return;
		String today = Farm.date(now, 0), key = "pt_" + p.id;
		if (today.equals(sp.getString(key, ""))) return;
		int t = d.dayIndex(Farm.date(now, 1));
		if (t < 0 || t >= d.dPop.length) return;
		sp.edit().putString(key, today).apply();
		double pop = d.dPop[t], mm = t < d.dRain.length ? d.dRain[t] : Double.NaN;
		boolean wet = (!Double.isNaN(pop) && pop >= Weather.RAIN_PROBABILITY && (Double.isNaN(mm) || mm >= 0.5)) || (!Double.isNaN(mm) && mm >= 1);
		if (!wet) {
			Log.i(ctx, "NOTIF", "parcela " + p.name + ": mâine fără anunț (prob. " + (Double.isNaN(pop) ? "–" : Math.round(pop) + "%") + ", " + (Double.isNaN(mm) ? "–" : String.format(java.util.Locale.US, "%.1f mm", mm)) + ")");
			return;
		}
		double cm = 0;
		String tom = Farm.date(now, 1);
		if (d.snow != null) for (int h = 0; h < d.size(); h++) if (tom.equals(d.dateOf(h)) && !Double.isNaN(d.snow[h])) cm += d.snow[h];
		boolean sn = cm >= 0.5;
		Cities0 u = new Cities0(ctx);
		String body = (sn ? Tr.t("Snow possible tomorrow", "Ninsoare posibilă mâine") : Tr.t("Rain possible tomorrow", "Ploaie posibilă mâine"))
				+ (Double.isNaN(pop) ? "" : " · " + Math.round(pop) + "%") + (Double.isNaN(mm) ? "" : " · " + u.mm(mm));
		Notifier.post(ctx, 3000 + (int) (p.id & 0xFFF), p.name + " | " + (sn ? Tr.t("Snow", "Ninsoare") : Tr.t("Rain", "Ploaie")), body);
		Log.i(ctx, "NOTIF", "parcela " + p.name + ": mâine " + body);
	}

	/**
	 * v3.30 (Viorel): drought on parcel P: the soil at 3–9 cm "dry" now and no rain (under 1 mm) in
	 * the next 7 days; told once, again only after the soil got wetter or rain came in the forecast.
	 */
	static void drought(Context ctx, Parcel p, Farm.Data d, int cur) {
		if (d.soilM == null || cur >= d.soilM.length) return;
		double m = d.soilM[cur];
		int end = Math.min(d.size(), cur + 1 + 7 * 24);
		double rain = 0;
		for (int k = cur + 1; k < end; k++) if (!Double.isNaN(d.precip[k])) rain += d.precip[k];
		boolean dry = Farm.soilLevel(m) == 0 && end - cur > 6 * 24 && rain < 1;
		SharedPreferences sp = prefs(ctx);
		String key = "pd_" + p.id;
		if (!dry) {
			if (sp.getBoolean(key, false)) sp.edit().remove(key).apply();
			return;
		}
		if (sp.getBoolean(key, false)) return;
		sp.edit().putBoolean(key, true).apply();
		String body = Tr.t("Dry soil (", "Sol uscat (") + Math.round(m * 100) + Tr.t("% at 3–9 cm, estimated) and no rain in the next 7 days.", "% la 3–9 cm, estimat) și fără ploaie în următoarele 7 zile.");
		Notifier.post(ctx, 3500 + (int) (p.id & 0xFFF), title(p.name, Tr.t("Drought · ", "Secetă · ")), body);
		Log.i(ctx, "NOTIF", "parcela " + p.name + ": " + body);
	}

	/**
	 * v3.20 (Viorel): the information boxes (frost, freeze, fog, freezing rain, strong wind) found
	 * for parcel P in the next 25 hours, in a notice of its own for each parcel; each spell once.
	 * Europe only, as the boxes (in the US the NWS advisories do this).
	 */
	static void info(Context ctx, Parcel p, Farm.Data d, int cur, Cities0 u) {
		if (p.lat > 15 && p.lat < 72 && p.lon < -50 && p.lon > -180) return;
		if (d.code == null || d.isDay == null) return;
		int month = Calendar.getInstance().get(Calendar.MONTH) + 1;
		List<ro.meteoalarm.android.core.Screen.OwnHit> hits = ro.meteoalarm.android.core.Screen.ownHits(d.temp, d.cloud, d.wind, d.gust, d.code, d.isDay, cur, 25, month, "");
		SharedPreferences sp = prefs(ctx);
		StringBuilder body = new StringBuilder();
		SharedPreferences.Editor ed = sp.edit();
		String today = d.dateOf(cur);
		for (ro.meteoalarm.android.core.Screen.OwnHit h : hits) {
			int a = cur + h.a, b = cur + h.b;
			// Each spell once: the end of the last one told; a spell starting before it is the same one.
			String key = "pi_" + p.id + "_" + h.key, start = d.time[a], end = d.time[b];
			String told = sp.getString(key, "");
			if (told.length() > 0 && start.compareTo(told) <= 0) {
				if (end.compareTo(told) > 0) ed.putString(key, end);
				continue;
			}
			ed.putString(key, end);
			String name = ro.meteoalarm.android.core.Screen.ownName(h.key);
			String when = (d.dateOf(a).equals(today) ? "" : Tr.t("tomorrow ", "mâine ")) + u.clock(d.hourOf(a)) + "–" + u.clock(d.hourOf(Math.min(d.size() - 1, b + 1)));
			String val = h.key.equals("freeze") || h.key.equals("frost") ? " · " + Tr.t("lowest ", "minima ") + u.deg(h.val)
					: h.key.equals("wind") ? " · " + Tr.t("gusts ", "rafale ") + u.kmh(h.val) : "";
			if (body.length() > 0) body.append("\n");
			body.append(name.substring(0, 1)).append(name.substring(1).toLowerCase()).append(": ").append(when).append(val);
		}
		ed.apply();
		if (body.length() == 0) return;
		Notifier.post(ctx, 3300 + (int) (p.id & 0xFFF), title(p.name, Tr.t("Information · ", "Informare · ")), body.toString());
		Log.i(ctx, "NOTIF", "parcela " + p.name + ": informare " + body.toString().replace('\n', ';'));
	}

	/** v3.40 (Viorel): a notice's title as the phone's weather app writes it: "Place | Rain". */
	static String title(String place, String what) {
		what = what.trim();
		if (what.endsWith("·")) what = what.substring(0, what.length() - 1).trim();
		return place + " | " + what;
	}

	/** Units of the phone's region for the notices (metric or imperial, 24 or 12 hours). */
	static final class Cities0 {
		final boolean imp, clk12;

		Cities0(Context ctx) {
			ro.meteoalarm.android.core.Cities.City c = ro.meteoalarm.android.core.Cities.City.fromKey(prefs(ctx).getString("city", ""));
			imp = Region.imperial(ctx, c);
			clk12 = Region.clk12(ctx, c);
		}

		String clock(String hm) {
			return ro.meteoalarm.android.core.Texts.clock(hm, clk12);
		}

		String mm(double v) {
			return imp ? String.format(java.util.Locale.US, "%.2f in", v / 25.4) : String.format(java.util.Locale.US, "%.1f mm", v).replace('.', Tr.dot());
		}

		String kmh(double v) {
			return imp ? Math.round(v * 0.621371) + " mph" : Math.round(v) + " km/h";
		}

		String deg(double c) {
			return (imp ? Math.round(c * 9 / 5 + 32) : Math.round(c)) + "°";
		}
	}
}
