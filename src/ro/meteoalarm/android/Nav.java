package ro.meteoalarm.android;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.NavGuide;
import ro.meteoalarm.android.core.NavRoute;
import ro.meteoalarm.android.core.Warnings;

/**
 * v2.320 (Viorel 24.12): what NAVIGARE knows at the moment, shared by its window and by the
 * guidance with the screen off: the 3 nearest towns, the roads on the phone, a way to each town
 * and the one being followed. The way is worked out on the phone from the roads kept by NavFetch,
 * so it needs no internet.
 */
final class Nav {
	private Nav() {
	}

	/** The nearest towns to a place: the town you are in (within HERE_KM) and up to 3 others. */
	static final class Near {
		CompassPanel.Town here;
		final List<CompassPanel.Town> towns = new ArrayList<CompassPanel.Town>();
	}

	static Near near(Context ctx, Cities cities, double la, double lo) {
		Near n = new Near();
		List<Cities.City> all = new ArrayList<Cities.City>();
		if (cities != null) all.addAll(cities.nearest(la, lo, 4));
		all.addAll(Places.nearest(ctx, la, lo, 8));
		List<CompassPanel.Town> l = new ArrayList<CompassPanel.Town>();
		for (Cities.City c : all) {
			CompassPanel.Town t = new CompassPanel.Town(c, la, lo);
			boolean dup = false;
			for (CompassPanel.Town o : l) dup |= Warnings.fold(o.name).equals(Warnings.fold(t.name)) && Math.abs(t.km - o.km) < 4;
			if (dup) continue;
			int i = 0;
			while (i < l.size() && l.get(i).km <= t.km) i++;
			l.add(i, t);
		}
		for (CompassPanel.Town t : l) {
			if (n.here == null && n.towns.isEmpty() && t.km <= CompassPanel.HERE_KM) n.here = t;
			else if (n.towns.size() < 3) n.towns.add(t);
		}
		return n;
	}

	/** The country the place is in: the nearest town's; the user's own when no town is near. */
	static String country(Context ctx, Cities cities, double la, double lo) {
		double best = 150;
		String cc = null;
		List<Cities.City> all = new ArrayList<Cities.City>();
		if (cities != null) all.addAll(cities.nearest(la, lo, 1));
		all.addAll(Places.nearest(ctx, la, lo, 2));
		for (Cities.City c : all) {
			double k = CompassPanel.km(la, lo, c.lat, c.lon);
			if (k < best) {
				best = k;
				cc = c.country;
			}
		}
		return cc != null ? cc : OffMaps.home(ctx);
	}

	// --- The way ------------------------------------------------------------------------------------------

	/** The towns the ways lead to and a way to each (null: none found); set by prepare(). */
	static volatile List<CompassPanel.Town> towns = new ArrayList<CompassPanel.Town>();
	static volatile NavRoute.Route[] routes = new NavRoute.Route[3];
	static volatile List<NavRoute.Way> ways = new ArrayList<NavRoute.Way>();
	static volatile boolean ready, working;
	static volatile double fromLa = Double.NaN, fromLo = Double.NaN;
	/** The way being followed (an index into towns) and its follower. */
	static volatile int picked = 0;
	static volatile NavGuide guide;
	static volatile String guiding = "";
	private static long lastTry;

	/** The roads of the area are read and a way to each town is worked out, in a thread; DONE runs when ready. */
	static synchronized void prepare(final Context ctx, final double la, final double lo, final List<CompassPanel.Town> to, final Runnable done) {
		if (working) return;
		working = true;
		lastTry = System.currentTimeMillis();
		final Context app = ctx.getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				List<NavRoute.Way> w = new ArrayList<NavRoute.Way>();
				NavRoute.Route[] r = new NavRoute.Route[3];
				try {
					// v2.327: the maps we prepared first (the streets of the county / region), then the roads of OpenStreetMap
					double s0 = la, n0 = la, w0 = lo, e0 = lo;
					for (CompassPanel.Town t : to) if (!Double.isNaN(t.lat)) {
						s0 = Math.min(s0, t.lat);
						n0 = Math.max(n0, t.lat);
						w0 = Math.min(w0, t.lon);
						e0 = Math.max(e0, t.lon);
					}
					s0 = Math.max(la - 0.35, s0 - 0.02);
					n0 = Math.min(la + 0.35, n0 + 0.02);
					w0 = Math.max(lo - 0.5, w0 - 0.03);
					e0 = Math.min(lo + 0.5, e0 + 0.03);
					w = NavFetch.loadPrepared(app, la, lo, s0, w0, n0, e0);
					if (w.isEmpty()) w = NavFetch.load(app, la, lo, 3);
					if (!w.isEmpty()) {
						NavRoute g = new NavRoute(w);
						for (int i = 0; i < to.size() && i < 3; i++) {
							CompassPanel.Town t = to.get(i);
							if (!Double.isNaN(t.lat)) r[i] = g.find(la, lo, t.lat, t.lon);
						}
					}
				} catch (Throwable e) {
					Log.w(app, "NAVIGARE", "traseul nu s-a putut calcula: " + e);
				}
				synchronized (Nav.class) {
					ways = w;
					routes = r;
					towns = to;
					fromLa = la;
					fromLo = lo;
					ready = true;
					working = false;
					if (guide != null && picked < 3 && r[picked] != null && guiding.length() > 0) guide = new NavGuide(r[picked]);
				}
				StringBuilder b = new StringBuilder("ghidare: " + w.size() + " drumuri;");
				for (int i = 0; i < to.size() && i < 3; i++) b.append(" ").append(to.get(i).name).append(r[i] == null ? " fără traseu;" : String.format(java.util.Locale.US, " %.1f km;", r[i].meters / 1000));
				Log.i(app, "NAVIGARE", b.toString());
				if (done != null) done.run();
			}
		}, "nav-route").start();
	}

	/** The name of the street the place is on (within 45 m), "" when none is known. */
	static String streetAt(double la, double lo) {
		List<NavRoute.Way> l = ways;
		double cos = Math.cos(Math.toRadians(la)), best = 45;
		String name = "";
		for (int i = 0; i < l.size(); i++) {
			NavRoute.Way y = l.get(i);
			if (y.name == null || y.name.length() == 0) continue;
			for (int j = 0; j + 1 < y.lat.length; j++) {
				double ax = (y.lon[j] - lo) * 111320 * cos, ay = (y.lat[j] - la) * 110540, bx = (y.lon[j + 1] - lo) * 111320 * cos, by = (y.lat[j + 1] - la) * 110540;
				if (Math.min(ax, bx) > best || Math.max(ax, bx) < -best || Math.min(ay, by) > best || Math.max(ay, by) < -best) continue;
				double dx = bx - ax, dy = by - ay, L = dx * dx + dy * dy, t = L == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / L));
				double d = Math.hypot(ax + t * dx, ay + t * dy);
				if (d < best) {
					best = d;
					name = y.name;
				}
			}
		}
		return name;
	}

	/** A new way from the place when the old one is lost (not more often than every 20 s). */
	static boolean mayRetry() {
		return !working && System.currentTimeMillis() - lastTry > 20000;
	}

	/** Which town the guidance goes to. */
	static void follow(int i) {
		picked = i;
		NavRoute.Route r = i >= 0 && i < 3 ? routes[i] : null;
		guide = r == null ? null : new NavGuide(r);
		guiding = r == null ? "" : towns.get(i).name;
	}

	/** v2.330: the guidance goes to a place chosen on the map (not one of the 3 towns): the way R, called NAME. */
	static void followRoute(NavRoute.Route r, String name) {
		picked = 3;
		guide = r == null ? null : new NavGuide(r);
		guiding = r == null ? "" : name;
	}

	static boolean following() {
		return NavService.running();
	}

	static String coords(double la, double lo) {
		return CompassPanel.coord(la, true) + "  " + CompassPanel.coord(lo, false);
	}
}
