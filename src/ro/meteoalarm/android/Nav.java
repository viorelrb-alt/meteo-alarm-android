package ro.meteoalarm.android;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.NavGuide;
import ro.meteoalarm.android.core.NavRoute;
import ro.meteoalarm.android.core.Trail;
import ro.meteoalarm.android.core.TrailReturn;
import ro.meteoalarm.android.core.Tr;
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

	// --- v2.340: the trail ------------------------------------------------------------------------------------

	/** The trail being recorded (or the last one), and the way back along it when the user chose a point. */
	static volatile Trail trail;
	static volatile TrailReturn ret;
	private static volatile boolean legWorking;
	private static long legAt;
	private static final String K_URMA = "nav_urma", K_TINTA = "nav_tinta", K_ON = "nav_on";

	private static File trailFile(Context c, String id) {
		return new File(c.getFilesDir(), "urma/" + id + ".txt");
	}

	/** The last trail, read from its file once (null: there is none). */
	static synchronized Trail trail(Context ctx) {
		if (trail == null) {
			String id = Fetcher.prefs(ctx).getString(K_URMA, "");
			if (id.length() > 0 && trailFile(ctx, id).exists()) trail = new Trail(trailFile(ctx, id));
		}
		return trail;
	}

	/** A new trail ("Începe una nouă" / the first navigation): the old file stays on the phone, only the user deletes it. */
	static synchronized Trail newTrail(Context ctx) {
		String id = "urma-" + System.currentTimeMillis();
		Fetcher.prefs(ctx).edit().putString(K_URMA, id).remove(K_TINTA).apply();
		trail = new Trail(trailFile(ctx, id));
		ret = null;
		return trail;
	}

	static boolean hasTrail(Context ctx) {
		Trail t = trail(ctx);
		return t != null && t.size() > 0;
	}

	/** The user deleted the trail (after a question). */
	static synchronized void deleteTrail(Context ctx) {
		Trail t = trail(ctx);
		if (t != null) t.delete();
		trail = null;
		ret = null;
		Fetcher.prefs(ctx).edit().remove(K_URMA).remove(K_TINTA).apply();
	}

	/** The emergency navigation is on (started and not stopped): kept to find the same screen again after the app was closed. */
	static void setOn(Context ctx, boolean on) {
		Fetcher.prefs(ctx).edit().putBoolean(K_ON, on).apply();
	}

	static boolean isOn(Context ctx) {
		return Fetcher.prefs(ctx).getBoolean(K_ON, false);
	}

	/** The way back to point K of the trail begins (from the place LA, LO). */
	static void returnTo(Context ctx, int k, double la, double lo) {
		Trail t = trail(ctx);
		if (t == null || k < 0 || k >= t.size()) return;
		TrailReturn r = new TrailReturn(t, k);
		if (!Double.isNaN(la)) r.start(la, lo);
		ret = r;
		Fetcher.prefs(ctx).edit().putInt(K_TINTA, k).apply();
		Log.i(ctx, "URMA", "întoarcere spre punctul " + k + " din " + t.size());
		legAsync(ctx.getApplicationContext(), la, lo);
	}

	static void endReturn(Context ctx) {
		ret = null;
		Fetcher.prefs(ctx).edit().remove(K_TINTA).apply();
		guide = null;
		guiding = "";
	}

	/** After the app was closed: the way back chosen before is taken up again. */
	static void restoreReturn(Context ctx) {
		if (ret != null) return;
		int k = Fetcher.prefs(ctx).getInt(K_TINTA, -1);
		Trail t = trail(ctx);
		if (k >= 0 && t != null && k < t.size()) ret = new TrailReturn(t, k);
	}

	static String pointName(int k) {
		return Tr.t("point ", "punctul ") + k;
	}

	/**
	 * The way to the next point of the trail: over the roads on the phone when they join, else a straight line. Worked
	 * out in a thread, not more often than every 20 s; it becomes the way the guidance follows.
	 */
	static void legAsync(final Context app, final double la, final double lo) {
		final TrailReturn r = ret;
		if (r == null || Double.isNaN(la) || legWorking) return;
		legWorking = true;
		legAt = System.currentTimeMillis();
		final int next = r.next;
		final Trail.Pt to = r.trail.pts.get(next);
		final List<NavRoute.Way> ws = ways;
		new Thread(new Runnable() {
			public void run() {
				NavRoute.Route route = null;
				try {
					if (!ws.isEmpty()) route = new NavRoute(ws).find(la, lo, to.la, to.lo);
				} catch (Throwable e) {
					Log.w(app, "URMA", "traseul spre punct nu s-a putut calcula: " + e);
				}
				boolean road = route != null;
				if (route == null) route = NavRoute.straight(la, lo, to.la, to.lo);
				synchronized (Nav.class) {
					if (ret == r && r.next == next) followRoute(route, pointName(next));
				}
				roadLeg = road;
				Log.i(app, "URMA", "spre punctul " + next + ": " + (road ? "pe drumuri " : "linie dreaptă ") + Math.round(route.meters) + " m");
				legWorking = false;
			}
		}, "trail-leg").start();
	}

	/** Whether the way to the next point goes over roads (else it is the straight line). */
	static volatile boolean roadLeg;

	static boolean mayLeg() {
		return !legWorking && System.currentTimeMillis() - legAt > 20000;
	}

	static boolean following() {
		return NavService.running();
	}

	static String coords(double la, double lo) {
		return CompassPanel.coord(la, true) + "  " + CompassPanel.coord(lo, false);
	}
}
