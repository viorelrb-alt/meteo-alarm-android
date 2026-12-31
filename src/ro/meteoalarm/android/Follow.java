package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.Area;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Warnings;

/**
 * v2.300 (Viorel 21.12, a drive with the car: the widgets changed town only when the app was
 * opened): the widgets set to "Follow my position" take the town of the phone's position at each
 * refresh in the background. Only the last known position (no new GPS fix, no battery spent),
 * the town named as the compass names it (the nearest locality of the app's lists, within 4 km),
 * the old town kept while the phone is within its boundary plus 150 m, and the forecast
 * downloaded only when the town changes. The app's list of towns and favourites is not touched.
 */
final class Follow {
	/** The town found for the widgets that follow the position (a town key; empty: none yet). */
	static final String KEY = "wfollow";
	/** The last known position older than this is not used. */
	private static final long MAX_AGE_MS = 12 * 3600000L;
	/** Margin past a town's boundary before the town changes (as in the app). */
	private static final double EDGE_M = 150;

	private Follow() {
	}

	/** Some widget on the home screen follows the position. */
	static boolean any(Context ctx) {
		for (int id : Widget.all(ctx).keySet()) if (Widget.Set.of(ctx, id).follow) return true;
		return false;
	}

	/** v3.032.06 (Viorel 31.12): the notices follow the position too, as the widget: automatic location and the notices are on. */
	private static boolean notices(Context ctx) {
		return Fetcher.prefs(ctx).getBoolean("autoLoc", true) && Notifier.on(ctx);
	}

	/**
	 * v3.032.06: the town of the phone's position when the app, not opened since, still shows another one: the background
	 * notices are for it. Null: the notices are for the app's town.
	 */
	static Cities.City place(Context ctx) {
		if (!notices(ctx)) return null;
		SharedPreferences p = Widget.prefs(ctx);
		Cities.City c = Cities.City.fromKey(p.getString(KEY, "")), app = Cities.City.fromKey(p.getString("city", ""));
		if (app == null) app = Cities.City.fromKey(p.getString("cacheCity", ""));
		return c == null || app == null || c.same(app) ? null : c;
	}

	/** Automatic location turned on or off: without widgets, the town found before is not known to be true any more. */
	static void reset(Context ctx) {
		if (!any(ctx)) Widget.prefs(ctx).edit().remove(KEY).remove("wfollowAsked").apply();
	}

	/** The app found the town by the position: the widgets (and the notices) that follow the position take it too. */
	static void fromApp(Context ctx, Cities.City c) {
		if (c == null || !any(ctx) && !notices(ctx)) return;
		Cities.City was = Cities.City.fromKey(Widget.prefs(ctx).getString(KEY, ""));
		if (was != null && was.same(c)) return;
		set(ctx, was, c);
		Log.i(ctx, "WIDGET", "urmează poziția: " + (was == null ? "(niciuna)" : was.name) + " -> " + c.name + " (din aplicație)");
	}

	private static void set(Context ctx, Cities.City was, Cities.City now) {
		SharedPreferences p = Widget.prefs(ctx);
		SharedPreferences.Editor e = p.edit().putString(KEY, now.key());
		// The old town's forecast file goes, unless a widget chose that town itself.
		if (was != null && !was.key().equals(now.key())) {
			boolean used = false;
			for (int id : Widget.all(ctx).keySet()) used |= was.key().equals(Widget.Set.of(ctx, id).town);
			if (!used) {
				String f = Widget.townFile(was);
				new File(ctx.getFilesDir(), f).delete();
				e.remove(f);
			}
			// The weather and warnings kept for its notices, unless it has a screen of its own.
			if (!("\n" + p.getString("screens", "") + "\n").contains("\n" + was.key() + "\n")) Fetcher.dropPlace(ctx, Fetcher.placeId(was));
		}
		e.apply();
	}

	/**
	 * The background refresh (not on the main thread): the town of the last known position for the
	 * widgets that follow it; the forecast when the town changed. True when the town changed.
	 */
	static boolean refresh(Context ctx, String why) {
		if (!any(ctx) && !notices(ctx)) return false;
		if (!Locator.allowed(ctx)) {
			Log.i(ctx, "WIDGET", "urmează poziția: fără permisiunea de locație, rămâne localitatea de acum");
			return false;
		}
		Location l = Locator.lastKnown(ctx);
		long age = l == null ? -1 : System.currentTimeMillis() - l.getTime();
		if (l == null || age > MAX_AGE_MS) {
			Log.i(ctx, "WIDGET", "urmează poziția: " + (l == null ? "nicio poziție cunoscută" : "poziția are " + age / 3600000 + " h")
					+ (Locator.background(ctx) ? "" : " (lipsește „Permite tot timpul”)") + ", rămâne localitatea de acum");
			return false;
		}
		double lat = l.getLatitude(), lon = l.getLongitude();
		SharedPreferences p = Widget.prefs(ctx);
		Cities.City cur = Cities.City.fromKey(p.getString(KEY, ""));
		if (cur == null) cur = Cities.City.fromKey(p.getString("city", ""));
		Cities.City near = nearest(ctx, lat, lon);
		// v2.310 (Viorel 24.12): abroad, or where the phone has no list, the name is asked online.
		if (near == null || !near.country.equals("ro")) {
			String[] was = p.getString("wfollowAsked", "").split(" ");
			boolean moved = was.length != 2 || CompassPanel.km(Double.parseDouble(was[0]), Double.parseDouble(was[1]), lat, lon) > 0.5;
			if (!moved && cur != null && (near == null || near.country.equals(cur.country))) {
				if (Fetcher.prefs(ctx).getBoolean("autoLoc", true)) Kept.seen(ctx, cur); // still there: its time adds up
				return false;
			}
			Cities.City on = NetJob.online(ctx) ? Locator.online(lat, lon) : null;
			if (on != null) {
				near = on;
				p.edit().putString("wfollowAsked", lat + " " + lon).apply();
				Places.located(ctx, on.country, on.county);
			}
			near = Kept.asListed(ctx, near, lat, lon);
		}
		String at = String.format(java.util.Locale.US, "%.4f, %.4f, de acum %d min", lat, lon, age / 60000);
		if (near == null) {
			Log.i(ctx, "WIDGET", "urmează poziția: nicio localitate la cel mult " + Math.round(CompassPanel.HERE_KM) + " km (" + at + "), rămâne "
					+ (cur == null ? "localitatea aplicației" : cur.name));
			return false;
		}
		if (Fetcher.prefs(ctx).getBoolean("autoLoc", true)) Kept.seen(ctx, near);
		if (near.same(cur)) return false;
		// The list on the phone has no region: the same name in the same country is the same town.
		if (cur != null && near.county.length() == 0 && near.country.equals(cur.country) && Warnings.fold(near.name).equals(Warnings.fold(cur.name))) return false;
		// Still within the old town's boundary (+150 m): it stays.
		// v3.026.01: not over a village apart from the old town, though its boundary holds it.
		Cities.City v = cur != null && cur.country.equals("ro") ? Places.villages(ctx).part(lat, lon, cur.name) : null;
		if (cur != null && (v == null || !Warnings.fold(v.name).equals(Warnings.fold(near.name)))) {
			Area a = area(ctx, cur);
			if (a != null && a.holds(lat, lon, EDGE_M)) {
				Log.i(ctx, "WIDGET", "urmează poziția: rămâne " + cur.name + ", încă în limitele ei (+" + Math.round(EDGE_M) + " m), deși cea mai apropiată e " + near.name + " (" + at + ")");
				return false;
			}
		}
		double la = Math.round(lat * 10000) / 10000.0, lo = Math.round(lon * 10000) / 10000.0;
		Cities.City now = new Cities.City(near.country, near.county, near.name, la, lo, near.match);
		set(ctx, Cities.City.fromKey(p.getString(KEY, "")), now);
		Log.i(ctx, "WIDGET", "urmează poziția: " + (cur == null ? "(niciuna)" : cur.name) + " -> " + now.name + ", " + now.county + " (" + why + "; " + at + ")");
		Cities.City app = Cities.City.fromKey(p.getString("cacheCity", ""));
		if (any(ctx) && place(ctx) == null && (app == null || !app.same(now)) && NetJob.online(ctx)) Refresher.fetchTown(ctx, now, true);
		return true;
	}

	/** As the compass: the nearest locality of the app's lists (towns, villages, other countries) within HERE_KM. */
	static Cities.City nearest(Context ctx, double lat, double lon) {
		List<Cities.City> all = new ArrayList<Cities.City>(cities(ctx).nearest(lat, lon, 4));
		all.addAll(Places.nearest(ctx, lat, lon, 8));
		Cities.City best = null;
		double bk = Double.MAX_VALUE;
		for (Cities.City c : all) {
			double k = CompassPanel.km(lat, lon, c.lat, c.lon);
			if (k < bk) {
				bk = k;
				best = c;
			}
		}
		return bk <= CompassPanel.HERE_KM ? best : null;
	}

	private static Cities cities;

	private static synchronized Cities cities(Context ctx) {
		if (cities == null) {
			try {
				cities = new Cities(Fetcher.readAll(ctx.getAssets().open("cities.txt")));
				cities.addWorld(Fetcher.readAll(ctx.getAssets().open("world.txt")));
			} catch (Exception e) {
				cities = new Cities("");
			}
		}
		for (String k : Widget.prefs(ctx).getString("myCities", "").split("\n")) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null) cities.put(c);
		}
		return cities;
	}

	/** The boundary the app kept for C (the same file as the app's), or null. */
	private static Area area(Context ctx, Cities.City c) {
		File f = new File(new File(ctx.getFilesDir(), "areas"), Warnings.fold(c.country + "_" + c.county + "_" + c.name).replaceAll("[^a-z0-9]+", "_") + ".txt");
		if (!f.exists()) return null;
		try {
			return Area.load(Fetcher.readAll(new java.io.FileInputStream(f)));
		} catch (Exception e) {
			return null;
		}
	}
}
