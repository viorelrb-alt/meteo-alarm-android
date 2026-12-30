package ro.meteoalarm.android;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Farm;
import ro.meteoalarm.android.core.FullExport;

/**
 * v2.280 (Viorel 01.12, phase 1): where a parcel's crops and history are kept: in the app's own
 * files, not in the settings (where a value is overwritten). For parcel ID:
 * crop-ID-state.txt (the split and the current crop of each subparcel), crop-ID-log.txt (one fact
 * per line, never overwritten), crop-ID-days.txt (the parcel's daily weather from the sowing),
 * crop-ID-bin.txt (the facts deleted). The parcels of the earlier versions move here by themselves.
 */
final class CropStore {
	private CropStore() {
	}

	static String stateFile(long id) {
		return "crop-" + id + "-state.txt";
	}

	static String logFile(long id) {
		return "crop-" + id + "-log.txt";
	}

	static String daysFile(long id) {
		return "crop-" + id + "-days.txt";
	}

	static String binFile(long id) {
		return "crop-" + id + "-bin.txt";
	}

	/** The files of parcel ID (for the export and for deleting). */
	static String[] files(long id) {
		return new String[] { stateFile(id), logFile(id), daysFile(id), binFile(id) };
	}

	/** Parcel P's state; the first time, made from the parcel's crop and sowing date (and written in its log). */
	static synchronized Crops.State state(Context ctx, Parcels.Parcel p) {
		String s = Fetcher.read(ctx, stateFile(p.id));
		if (s != null) return Crops.State.of(s);
		Crops.State st = new Crops.State();
		Crops.Sub a = st.subs.get(0);
		a.crop = p.crop;
		a.ctype = p.ctype;
		a.sow = p.sow;
		Fetcher.write(ctx, stateFile(p.id), st.text());
		Crops.Ev c = ev(Crops.CREATED, "");
		c.put("name", p.name).put("migrated", "1");
		double ha = p.hectares();
		c.put("ha", Double.isNaN(ha) ? Double.NaN : Math.round(ha * 100) / 100.0);
		add(ctx, p.id, c);
		if (p.crop.length() > 0) {
			Crops.Ev w = ev(p.sow.length() == 10 ? Crops.SOW : Crops.CROP, "");
			if (p.sow.length() == 10) w.date = p.sow;
			w.put("crop", p.crop).put("type", String.valueOf(p.ctype));
			add(ctx, p.id, w);
		}
		Log.i(ctx, "FERMIER", "istoric: parcela " + p.name + " mutată în fișierul ei" + (p.crop.length() > 0 ? " (cultura " + p.crop + ")" : ""));
		return st;
	}

	/** Moves every parcel of the earlier versions into its files (at the start of the app). */
	static void migrate(Context ctx) {
		for (Parcels.Parcel p : Parcels.all(ctx)) if (Fetcher.read(ctx, stateFile(p.id)) == null) state(ctx, p);
	}

	/**
	 * Keeps ST for parcel P. The parcel's own crop and sowing date (the main screen's statistics,
	 * the notices) follow its first subparcel with a crop; the sowing date is the earliest one, so
	 * the season's archive covers every subparcel.
	 */
	static synchronized void save(Context ctx, Parcels.Parcel p, Crops.State st) {
		Fetcher.write(ctx, stateFile(p.id), st.text());
		Crops.Sub first = null;
		String early = "";
		for (Crops.Sub s : st.subs) {
			if (first == null && s.crop.length() > 0) first = s;
			if (s.sow.length() == 10 && (early.length() == 0 || s.sow.compareTo(early) < 0)) early = s.sow;
		}
		Parcels.Parcel q = Parcels.get(ctx, p.id);
		if (q == null) q = p;
		q.crop = first != null ? first.crop : "";
		q.ctype = first != null ? first.ctype : -1;
		q.sow = first != null && first.sow.length() == 10 ? first.sow : early;
		q.seasonSow = early.length() == 10 ? early : null;
		p.crop = q.crop;
		p.ctype = q.ctype;
		p.sow = q.sow;
		p.seasonSow = q.seasonSow;
		Parcels.put(ctx, q);
	}

	/** A new fact of KIND for subparcel WHERE ("" the whole parcel), dated now. */
	static Crops.Ev ev(String kind, String where) {
		Crops.Ev e = new Crops.Ev();
		e.at = System.currentTimeMillis();
		e.date = Crops.today();
		java.util.Calendar c = java.util.Calendar.getInstance();
		e.time = String.format(java.util.Locale.US, "%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE));
		e.kind = kind;
		e.where = where == null ? "" : where;
		return e;
	}

	static synchronized void add(Context ctx, long id, Crops.Ev e) {
		String s = Fetcher.read(ctx, logFile(id));
		// two facts written in the same millisecond keep apart ids
		List<Crops.Ev> l = events(ctx, id);
		for (Crops.Ev o : l) if (o.at >= e.at) e.at = o.at + 1;
		Fetcher.write(ctx, logFile(id), (s == null ? "" : s) + e.line() + "\n");
	}

	/** Parcel ID's facts, the oldest first (by their date, then as written). */
	static synchronized List<Crops.Ev> events(Context ctx, long id) {
		List<Crops.Ev> out = new ArrayList<Crops.Ev>();
		String s = Fetcher.read(ctx, logFile(id));
		if (s == null) return out;
		for (String l : s.split("\n")) {
			Crops.Ev e = Crops.Ev.of(l);
			if (e != null) out.add(e);
		}
		java.util.Collections.sort(out, new java.util.Comparator<Crops.Ev>() {
			public int compare(Crops.Ev a, Crops.Ev b) {
				int c = (a.date + a.time).compareTo(b.date + b.time);
				return c != 0 ? c : Long.compare(a.at, b.at);
			}
		});
		return out;
	}

	/** Changes the fact with E's id (its date, fields). */
	static synchronized void change(Context ctx, long id, Crops.Ev e) {
		StringBuilder b = new StringBuilder();
		for (Crops.Ev o : events(ctx, id)) b.append(o.at == e.at ? e.line() : o.line()).append('\n');
		Fetcher.write(ctx, logFile(id), b.toString());
	}

	/** Moves fact AT to the bin of the facts (kept there). */
	static synchronized void delete(Context ctx, long id, long at) {
		StringBuilder b = new StringBuilder();
		String gone = null;
		for (Crops.Ev o : events(ctx, id)) {
			if (o.at == at) gone = o.line();
			else b.append(o.line()).append('\n');
		}
		if (gone == null) return;
		Fetcher.write(ctx, logFile(id), b.toString());
		String bin = Fetcher.read(ctx, binFile(id));
		Fetcher.write(ctx, binFile(id), (bin == null ? "" : bin) + System.currentTimeMillis() + "\t" + gone + "\n");
	}

	/** The facts deleted, the newest first: { when deleted (ms), the fact }. */
	static synchronized List<Object[]> bin(Context ctx, long id) {
		List<Object[]> out = new ArrayList<Object[]>();
		String s = Fetcher.read(ctx, binFile(id));
		if (s == null) return out;
		for (String l : s.split("\n")) {
			int i = l.indexOf('\t');
			if (i < 0) continue;
			Crops.Ev e = Crops.Ev.of(l.substring(i + 1));
			if (e == null) continue;
			try {
				out.add(0, new Object[] { Long.parseLong(l.substring(0, i)), e });
			} catch (Exception x) {
				// a broken line is left out
			}
		}
		return out;
	}

	/** Brings fact AT back from the bin. */
	static synchronized void restore(Context ctx, long id, long at) {
		StringBuilder b = new StringBuilder();
		Crops.Ev back = null;
		String s = Fetcher.read(ctx, binFile(id));
		if (s == null) return;
		for (String l : s.split("\n")) {
			int i = l.indexOf('\t');
			Crops.Ev e = i < 0 ? null : Crops.Ev.of(l.substring(i + 1));
			if (e != null && e.at == at && back == null) back = e;
			else if (l.length() > 0) b.append(l).append('\n');
		}
		if (back == null) return;
		Fetcher.write(ctx, binFile(id), b.toString());
		add(ctx, id, back);
	}

	/** Everything of parcel ID goes (the parcel left the bin for good). */
	static void forget(Context ctx, long id) {
		for (String f : files(id)) ctx.deleteFile(f);
	}

	// --- The subparcels as parcels (for the statistics) ---------------------------------------------

	/** Subparcel K of parcel P as a parcel of its own (the same id and weather; its corners, crop and sowing date). */
	static Parcels.Parcel asParcel(Parcels.Parcel p, Crops.State st, int k) {
		Parcels.Parcel q = Parcels.Parcel.of(p.line());
		if (q == null) return p;
		Crops.Sub s = st.subs.get(k);
		q.crop = s.crop;
		q.ctype = s.ctype;
		q.sow = s.sow;
		q.seasonSow = p.seasonSow != null ? p.seasonSow : p.sow;
		List<double[]> pc = Crops.pieces(p.corners, st);
		if (st.split() && k < pc.size()) q.corners = pc.get(k);
		q.subCode = st.split() ? Crops.code(p.name, s.code, true) : "";
		return q;
	}

	/** The area of parcel P's subparcel K (ha): the declared area shared out, else the corners'. */
	static double hectares(Parcels.Parcel p, Crops.State st, int k) {
		List<double[]> pc = Crops.pieces(p.corners, st);
		double[] sh = Crops.shares(st, pc);
		double all = !Double.isNaN(st.declared) ? st.declared : p.hectares();
		return Double.isNaN(all) ? Double.NaN : all * sh[k] / 100;
	}

	/** The whole parcel's area (ha): the declared one, else the corners'. */
	static double hectares(Parcels.Parcel p, Crops.State st) {
		return !Double.isNaN(st.declared) ? st.declared : p.hectares();
	}

	// --- The daily weather and the farmer's own measurements ----------------------------------------

	/** v3.030: forgets the kept days from FROM on (a trial day may have left days that have not come yet). */
	static synchronized void dropDaysFrom(Context ctx, long id, String from) {
		String s = Fetcher.read(ctx, daysFile(id));
		if (s == null) return;
		StringBuilder b = new StringBuilder();
		for (String l : s.split("\n"))
			if (l.length() >= 10 && l.substring(0, 10).compareTo(from) < 0) b.append(l).append('\n');
		Fetcher.write(ctx, daysFile(id), b.toString());
	}

	/** Keeps the days of DAYS from the earliest sowing on (a line per day: date, high, low, rain). */
	static synchronized void keepDays(Context ctx, Parcels.Parcel p, Agro.Days days) {
		String from = p.seasonSow != null ? p.seasonSow : p.sow;
		if (days == null || from == null || from.length() != 10) return;
		java.util.TreeMap<String, String> all = new java.util.TreeMap<String, String>();
		String s = Fetcher.read(ctx, daysFile(p.id));
		if (s != null) for (String l : s.split("\n")) {
			int i = l.indexOf('\t');
			if (i == 10) all.put(l.substring(0, 10), l);
		}
		int n0 = all.size();
		String now = Demo3.isExample(p.id) ? Crops.today() : Crops.realToday();
		for (int k = 0; k < days.date.size(); k++) {
			String d = days.date.get(k);
			if (d.compareTo(from) < 0 || d.compareTo(now) >= 0) continue;
			double[] v = days.v.get(k);
			all.put(d, d + "\t" + Crops.num(Math.round(v[0] * 10) / 10.0) + "\t" + Crops.num(Math.round(v[1] * 10) / 10.0) + "\t"
					+ (Double.isNaN(v[2]) ? "" : Crops.num(Math.round(v[2] * 10) / 10.0)));
		}
		if (all.size() == n0 && s != null) return;
		StringBuilder b = new StringBuilder();
		for (String l : all.values()) b.append(l).append('\n');
		Fetcher.write(ctx, daysFile(p.id), b.toString());
	}

	/** The days kept for parcel ID (with the farmer's measurements), null when none yet. */
	static Agro.Days days(Context ctx, long id) {
		String s = Fetcher.read(ctx, daysFile(id));
		if (s == null) return null;
		Agro.Days d = new Agro.Days();
		for (String l : s.split("\n")) {
			String[] p = l.split("\t", -1);
			if (p.length < 3 || p[0].length() != 10) continue;
			try {
				d.put(p[0], Double.parseDouble(p[1]), Double.parseDouble(p[2]), p.length > 3 && p[3].length() > 0 ? Double.parseDouble(p[3]) : Double.NaN);
			} catch (Exception e) {
				// a broken line is left out
			}
		}
		measured(ctx, id, d);
		return d;
	}

	/** The farmer's measurements put into DAYS: the rain, the low and the high measured replace the estimates of their day. */
	static void measured(Context ctx, long id, Agro.Days days) {
		if (days == null) return;
		for (Crops.Ev e : events(ctx, id)) {
			if (!e.kind.equals(Crops.MEAS)) continue;
			int k = days.index(e.date);
			if (k < 0) continue;
			double[] v = days.v.get(k).clone();
			double mx = e.num("max"), mn = e.num("min"), r = e.num("rain");
			if (!Double.isNaN(mx)) v[0] = mx;
			if (!Double.isNaN(mn)) v[1] = mn;
			if (!Double.isNaN(r)) v[2] = r;
			days.v.set(k, v);
		}
	}

	/** The water given by irrigation (mm) on subparcel WHERE ("" or null: any) from FROM (date) on. */
	static double irrigated(Context ctx, long id, String where, String from) {
		double s = 0;
		for (Crops.Ev e : events(ctx, id)) {
			if (!e.kind.equals(Crops.IRRIG) || e.date.compareTo(from) < 0) continue;
			if (where != null && where.length() > 0 && e.where.length() > 0 && !e.where.equals(where)) continue;
			double mm = e.num("mm");
			if (!Double.isNaN(mm)) s += mm;
		}
		return s;
	}

	/** v2.356: the irrigation (mm) by date on subparcel WHERE ("" or null: any), chosen as irrigated() does. */
	static java.util.Map<String, Double> irrigationByDay(Context ctx, long id, String where) {
		java.util.Map<String, Double> m = new java.util.HashMap<String, Double>();
		for (Crops.Ev e : events(ctx, id)) {
			if (!e.kind.equals(Crops.IRRIG)) continue;
			if (where != null && where.length() > 0 && e.where.length() > 0 && !e.where.equals(where)) continue;
			double mm = e.num("mm");
			if (Double.isNaN(mm)) continue;
			Double had = m.get(e.date);
			m.put(e.date, had == null ? mm : had + mm);
		}
		return m;
	}

	/**
	 * v2.347: the last day a pre-harvest interval still runs for WHERE ("" = the whole parcel), "" when none. A treatment
	 * on the whole parcel counts for every subparcel; a harvest recorded after the treatment's day ends it.
	 */
	static String phiUntil(Context ctx, long id, String where, String today) {
		List<Crops.Ev> all = events(ctx, id);
		String until = "";
		for (Crops.Ev e : all) {
			if (!e.kind.equals(Crops.TREAT) || e.date.length() != 10) continue;
			if (where.length() > 0 && e.where.length() > 0 && !e.where.equals(where)) continue;
			double days = e.num("phi");
			if (!(days > 0)) continue;
			boolean harvested = false;
			for (Crops.Ev h : all)
				if (Crops.ends(h) && h.date.compareTo(e.date) > 0 && (h.where.length() == 0 || h.where.equals(where.length() > 0 ? where : e.where))) harvested = true;
			if (harvested) continue;
			String end = Agro.plus(e.date, (int) days);
			if (end.compareTo(today) >= 0 && end.compareTo(until) > 0) until = end;
		}
		return until;
	}

	/** Phase 11: all of parcel P's data as a .zip of CSV tables; null when there is nothing to export. */
	static byte[] fullExport(Context ctx, Parcels.Parcel p) throws java.io.IOException {
		List<Crops.Ev> evs = events(ctx, p.id);
		Agro.Days kept = days(ctx, p.id);
		// the weather days: the last weeks of the parcel's statistics, then the days kept since the sowing
		Agro.Days weather = new Agro.Days();
		for (Farm.Day d : Farm.read(Parcels.stats(ctx, p.id), "0000-00-00", Crops.today())) weather.put(d.date, d.tmax, d.tmin, d.rain);
		measured(ctx, p.id, weather);
		if (kept != null) for (int k = 0; k < kept.date.size(); k++) weather.put(kept.date.get(k), kept.v.get(k)[0], kept.v.get(k)[1], kept.v.get(k)[2]);
		return FullExport.empty(evs, weather) ? null : FullExport.zip(FullExport.tables(p.name, evs, weather, kept));
	}

	// --- The products used (the treatment's list) -------------------------------------------------

	static List<String> products(Context ctx) {
		List<String> l = new ArrayList<String>();
		for (String s : Fetcher.prefs(ctx).getString("treatProducts", "").split("\n")) if (s.trim().length() > 0) l.add(s.trim());
		return l;
	}

	static void used(Context ctx, String product) {
		if (product == null || product.trim().length() == 0) return;
		List<String> l = products(ctx);
		l.remove(product.trim());
		l.add(0, product.trim());
		while (l.size() > 20) l.remove(l.size() - 1);
		StringBuilder b = new StringBuilder();
		for (String s : l) b.append(s).append('\n');
		Fetcher.prefs(ctx).edit().putString("treatProducts", b.toString()).apply();
	}
}
