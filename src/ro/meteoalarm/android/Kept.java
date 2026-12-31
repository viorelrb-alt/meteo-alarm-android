package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Stays;
import ro.meteoalarm.android.core.Warnings;

/**
 * v2.310 (Viorel 24.12): the towns the app never takes out of the list by itself: those the user
 * searched and added, and those where the phone stayed long (Stays.LONG in all). While the phone is
 * in one of them it is the first town; when it leaves, the town comes back as the second. Only the
 * user deletes them.
 */
final class Kept {
	private static final String KEY = "keptTowns";

	private Kept() {
	}

	static List<Cities.City> list(Context ctx) {
		return parse(Fetcher.prefs(ctx).getString(KEY, ""));
	}

	private static List<Cities.City> parse(String s) {
		List<Cities.City> l = new ArrayList<Cities.City>();
		for (String k : s.split("\n")) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null) l.add(c);
		}
		return l;
	}

	private static String join(List<Cities.City> l) {
		StringBuilder b = new StringBuilder();
		for (Cities.City c : l) b.append(b.length() > 0 ? "\n" : "").append(c.key());
		return b.toString();
	}

	private static Cities.City find(List<Cities.City> l, Cities.City c) {
		for (Cities.City o : l) if (o.same(c)) return o;
		return null;
	}

	/** The first start of v2.310: the towns already in the list are kept. */
	static void begin(Context ctx) {
		SharedPreferences p = Fetcher.prefs(ctx);
		if (p.contains(KEY)) return;
		List<Cities.City> l = parse(p.getString("screens", ""));
		Cities.City first = Cities.City.fromKey(p.getString("city", ""));
		if (first != null && find(l, first) == null) l.add(0, first);
		p.edit().putString(KEY, join(l)).apply();
	}

	/**
	 * Abroad a town has a name in the app's language and one of its own, and its region is not always
	 * the same (Florența, Toscana / Firenze): FOUND at LAT, LON as the user's list already has it, else FOUND.
	 */
	static Cities.City asListed(Context ctx, Cities.City found, double lat, double lon) {
		if (found == null || found.country.equals("ro")) return found;
		SharedPreferences p = Fetcher.prefs(ctx);
		List<Cities.City> all = list(ctx);
		all.addAll(parse(p.getString("screens", "")));
		all.addAll(parse(p.getString("city", "")));
		String n = Warnings.fold(found.name), l = last(found.match);
		for (Cities.City c : all) {
			if (!c.country.equals(found.country) || CompassPanel.km(lat, lon, c.lat, c.lon) > 25) continue;
			String cn = Warnings.fold(c.name), cl = last(c.match);
			if (!(cn.equals(n) || cn.equals(l) || cl.equals(n) || cl.length() > 0 && cl.equals(l))) continue;
			// v3.032.06: the listed one was found without internet, so it has no region: it takes the one found now.
			if (noRegion(c) && !noRegion(found)) {
				region(ctx, c, found);
				return new Cities.City(c.country, found.county, c.name, found.lat, found.lon, found.match);
			}
			return new Cities.City(c.country, c.county, c.name, found.lat, found.lon, c.match);
		}
		return found;
	}

	/**
	 * v3.032.06 (the Log from Italy: Cerreto Guidi, found without internet, had its own name as the region, so Toscana's
	 * warnings were lost): a town abroad found without internet, its region still to be asked.
	 */
	static boolean noRegion(Cities.City c) {
		return c != null && c.abroad() && c.match.trim().length() == 0 && (c.county.trim().length() == 0 || Warnings.fold(c.county).equals(Warnings.fold(c.name)));
	}

	/** Everything saved that holds towns, one key on a line. */
	private static final String[] TOWNS = { "city", "cacheCity", "warnCity", "quakeCity", "infpCity", "farmCity", "nCity", "screens", KEY, "myCities", "favs", "favsUS", Follow.KEY };

	/** The town WAS, saved without a region, gets the region and the local names of NOW everywhere it is saved; its name and point stay. */
	static synchronized void region(Context ctx, Cities.City was, Cities.City now) {
		SharedPreferences p = Fetcher.prefs(ctx);
		SharedPreferences.Editor e = p.edit();
		List<String> keys = new ArrayList<String>(java.util.Arrays.asList(TOWNS));
		for (int id : Widget.all(ctx).keySet()) keys.add("w" + id + "_town");
		for (String k : keys) {
			String s = p.getString(k, "");
			if (s.length() == 0) continue;
			java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<String>();
			for (String l : s.split("\n")) {
				Cities.City c = Cities.City.fromKey(l);
				if (noRegion(c) && c.same(was)) {
					Fetcher.dropPlace(ctx, Fetcher.placeId(c));
					l = new Cities.City(c.country, now.county, c.name, c.lat, c.lon, now.match).key();
				}
				out.add(l);
			}
			StringBuilder b = new StringBuilder();
			for (String l : out) b.append(b.length() > 0 ? "\n" : "").append(l);
			if (!b.toString().equals(s)) e.putString(k, b.toString());
		}
		e.commit();
		Log.i(ctx, "LOC", was.name + ", găsită fără internet: regiunea este " + now.county + " (" + now.match + ")");
	}

	/** Off the main thread, with internet: the regions of the towns found without it are asked (at most 3 in a run). True when one came. */
	static boolean regions(Context ctx) {
		SharedPreferences p = Fetcher.prefs(ctx);
		List<Cities.City> all = new ArrayList<Cities.City>();
		for (String k : new String[] { "city", Follow.KEY, "screens", KEY, "favs", "favsUS", "myCities" })
			for (Cities.City c : parse(p.getString(k, ""))) if (noRegion(c) && c.county.length() > 0 && (c.lat != 0 || c.lon != 0) && find(all, c) == null) all.add(c);
		if (all.isEmpty() || !NetJob.online(ctx)) return false;
		boolean any = false;
		int n = 0;
		for (Cities.City c : all) {
			// Asked and still not known (the answer had no region): not again the same day.
			String tried = "regionTried_" + Integer.toHexString(c.key().hashCode());
			if (System.currentTimeMillis() - p.getLong(tried, 0) < 86400000L) continue;
			if (n++ >= 3) break;
			Cities.City on = Locator.online(c.lat, c.lon);
			if (on == null) break; // no answer: at the next refresh
			if (!on.country.equals(c.country) || noRegion(on)) {
				p.edit().putLong(tried, System.currentTimeMillis()).apply();
				continue;
			}
			region(ctx, c, on);
			any = true;
			try {
				Thread.sleep(1100); // OpenStreetMap asks for at most one request a second
			} catch (InterruptedException e) {
				break;
			}
		}
		return any;
	}

	/** The saved town abroad nearest to LA, LO, within 10 km, whose region is known; null: none. */
	static Cities.City near(Context ctx, double la, double lo) {
		SharedPreferences p = Fetcher.prefs(ctx);
		Cities.City best = null;
		double bk = 10;
		for (String k : new String[] { Follow.KEY, "city", "screens", KEY })
			for (Cities.City c : parse(p.getString(k, ""))) {
				if (!c.abroad() || noRegion(c)) continue;
				double km = CompassPanel.km(la, lo, c.lat, c.lon);
				if (km < bk) {
					bk = km;
					best = c;
				}
			}
		return best;
	}

	/** The town's own name in its country: the last of the local names. */
	private static String last(String match) {
		return Warnings.fold(match.substring(match.lastIndexOf('/') + 1).trim());
	}

	/** The user added C (or it is in the list by the user's will). */
	static void add(Context ctx, Cities.City c) {
		List<Cities.City> l = list(ctx);
		if (find(l, c) != null) return;
		l.add(c);
		Fetcher.prefs(ctx).edit().putString(KEY, join(l)).apply();
	}

	/** The user deleted C. */
	static void forget(Context ctx, Cities.City c) {
		SharedPreferences p = Fetcher.prefs(ctx);
		List<Cities.City> l = list(ctx);
		Cities.City o = find(l, c);
		if (o != null) l.remove(o);
		Stays s = new Stays(p.getString("stays", ""));
		s.forget(c);
		p.edit().putString(KEY, join(l)).putString("stays", s.toString()).apply();
	}

	/** The phone is in C now (found by the app or in the background). */
	static void seen(Context ctx, Cities.City c) {
		SharedPreferences p = Fetcher.prefs(ctx);
		Stays s = new Stays(p.getString("stays", ""));
		boolean now = s.seen(c, System.currentTimeMillis());
		p.edit().putString("stays", s.toString()).apply();
		if (now && find(list(ctx), c) == null) {
			add(ctx, c);
			Log.i(ctx, "LOC", c.label() + ": ai stat mult aici, rămâne în listă");
		}
	}

	/**
	 * The position made NOW the first town instead of WAS: every kept town that has no screen gets
	 * one, WAS right after the first. The saved weather of WAS goes to its screen.
	 */
	static void moved(Context ctx, Cities.City was, Cities.City now) {
		SharedPreferences p = Fetcher.prefs(ctx);
		List<Cities.City> scr = parse(p.getString("screens", "")), out = new ArrayList<Cities.City>();
		Cities.City old = null;
		for (Cities.City k : list(ctx)) {
			if (k.same(now) || find(scr, k) != null) continue;
			if (was != null && k.same(was)) old = k;
			else out.add(k);
		}
		if (old == null && was != null && !was.same(now)) old = find(scr, was);
		if (old != null) {
			Cities.City in = find(scr, old);
			if (in != null) scr.remove(in);
			scr.add(0, old);
			Fetcher.stash(ctx, was, old);
			Log.i(ctx, "LOC", old.label() + ": rămâne în listă, pe ecranul 2");
		}
		scr.addAll(out);
		// NOW stays written among the screens too (it is not shown twice), so its place is not lost.
		p.edit().putString("screens", join(scr)).apply();
	}
}
