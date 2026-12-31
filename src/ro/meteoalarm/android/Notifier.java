package ro.meteoalarm.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.Calendar;
import java.util.List;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Nws;
import ro.meteoalarm.android.core.Quakes;
import ro.meteoalarm.android.core.Texts;
import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.Warnings;
import ro.meteoalarm.android.core.Weather;

/**
 * Notifications (Viorel 2026-11-04), only with the user's consent and only for: rain or snow
 * starting (now or within the hour), new MeteoAlarm warnings for the town, and earthquakes of
 * magnitude 3 or more in the town's country. Each event is notified once.
 */
final class Notifier {
	/** v2.152 (design audit): one channel per kind, so each can be turned off in the phone's settings. */
	private static final String CH_WARN = "warnings", CH_WEATHER = "weather", CH_QUAKE = "quakes", CH_FARM = "farm", CH_APP = "app", CH_MORNING = "morning";
	/** The single channel before v2.152 (deleted). */
	private static final String OLD = "alerts";
	/** v5.00 (Viorel): earthquake notices only within this distance of your place (km). */
	static final double QUAKE_KM = 300;

	/** ⚙︎ › Cutremure: notices of earthquakes near your place (on unless turned off). */
	static boolean quakes(Context ctx) {
		// v2.280 (Viorel 01.12): the earthquakes are part of Notifications, no switch of their own.
		return on(ctx);
	}

	/** ⚙︎ › Tornade (US): tornado notices for your town (on unless turned off). */
	static boolean tornadoes(Context ctx) {
		return prefs(ctx).getBoolean("tornadoNotify", true);
	}

	/** US tornado and other extreme warnings (v2.30): high importance, alarm sound, vibration. */
	private static final String CHANNEL_EXTREME = "extreme";
	/** How long a notified event is remembered (so it is not notified again). */
	private static final long KEEP_MS = 3 * 86400000L;

	private Notifier() {
	}

	static SharedPreferences prefs(Context ctx) {
		return Fetcher.prefs(ctx);
	}

	/** The user said yes (in the app) and the phone allows them. */
	static boolean on(Context ctx) {
		return prefs(ctx).getBoolean("notify", false) && allowed(ctx);
	}

	/** The phone lets the app notify (Android 13+: the permission; older: not blocked in the settings). */
	static boolean allowed(Context ctx) {
		if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
			return false;
		NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
		return nm == null || Build.VERSION.SDK_INT < 24 || nm.areNotificationsEnabled();
	}

	private static void channel(Context ctx, NotificationManager nm) {
		if (Build.VERSION.SDK_INT < 26) return;
		nm.deleteNotificationChannel(OLD);
		make(nm, CH_WARN, Tr.t("Weather warnings", "Avertizări meteo"), Tr.t("New weather warnings for your towns.", "Avertizări meteo noi pentru localitățile tale."));
		make(nm, CH_WEATHER, Tr.t("Rain, snow and information", "Ploaie, ninsoare și informări"),
				Tr.t("Rain or snow starting, tomorrow's rain or snow, the app's own information (frost, heat, wind).",
						"Ploaie sau ninsoare care începe, ploaia sau ninsoarea de mâine, informările aplicației (îngheț, caniculă, vânt)."));
		make(nm, CH_QUAKE, Tr.t("Earthquakes", "Cutremure"), Tr.t("Earthquakes around you.", "Cutremure din jurul tău."));
		make(nm, CH_FARM, Tr.t("Farmer mode: parcels", "Mod Fermier: parcele"), Tr.t("Rain, snow, wind, drought and information for your parcels.",
				"Ploaie, ninsoare, vânt, secetă și informări pentru parcelele tale."));
		make(nm, CH_APP, Tr.t("App updates", "Actualizări aplicație"), Tr.t("A new version of the app and the test notice.", "O versiune nouă a aplicației și notificarea de probă."));
		// v2.240 (Nimbus idea 12.3): quiet, its own channel; off unless turned on in ⚙︎.
		NotificationChannel mo = new NotificationChannel(CH_MORNING, Tr.t("Morning summary", "Rezumat de dimineață"), NotificationManager.IMPORTANCE_LOW);
		mo.setDescription(Tr.t("Once a morning: today's weather, the best hours outside and the biometeo note.", "O dată dimineața: vremea de azi, cele mai bune ore afară și nota biometeo."));
		nm.createNotificationChannel(mo);
		// Only where the US part is shown (v2.30).
		if (!Region.showUS(ctx)) return;
		NotificationChannel ex = new NotificationChannel(CHANNEL_EXTREME, Tr.t("Tornado and extreme warnings", "Tornade și avertizări extreme"),
				NotificationManager.IMPORTANCE_HIGH);
		ex.setDescription(Tr.t("United States: tornado, severe thunderstorm, flash flood and other dangerous warnings of the National Weather Service for your town.",
				"Statele Unite: avertizările de tornadă, furtună severă, viitură și alte fenomene periculoase ale National Weather Service pentru localitatea ta."));
		ex.enableVibration(true);
		ex.setVibrationPattern(new long[] { 0, 800, 400, 800, 400, 800 });
		ex.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
		android.net.Uri alarm = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM);
		if (alarm != null) ex.setSound(alarm, new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM)
				.setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
		nm.createNotificationChannel(ex);
	}

	@android.annotation.TargetApi(26)
	private static void make(NotificationManager nm, String id, String name, String desc) {
		NotificationChannel ch = new NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT);
		ch.setDescription(desc);
		nm.createNotificationChannel(ch);
	}

	/** After a download for the app's town C: the new events, notified once each. */
	static void check(Context ctx, Cities.City c) {
		try {
			Lang.apply(ctx);
			if (!on(ctx) || c == null) return;
			// The times in the town's own zone (a US town's local time, v2.50).
			ro.meteoalarm.android.core.Zone.set(Fetcher.tz(c));
			SharedPreferences p = prefs(ctx);
			long now = System.currentTimeMillis();
			// Only for the town chosen now (v2.50, Viorel 2026-11-07: a US earthquake came while the
			// app showed Călărași): a download for a town left meanwhile notifies nothing, and US
			// events only where the US part is shown (a phone in the US, or the test mode).
			// v3.032.06: with automatic location on, the town of the position, also before the app is opened there.
			Cities.City at = Follow.place(ctx), sel = at != null ? at : Cities.City.fromKey(p.getString("city", ""));
			if (sel != null && !sel.same(c)) {
				Log.i(ctx, "NOTIF", "descărcare pentru " + c.name + ", dar " + (at != null ? "poziția" : "localitatea aleasă") + " e " + sel.name + ": fără notificări");
				return;
			}
			if (c.us() ? !Region.showUS(ctx) : !Region.showEU(ctx)) {
				Log.i(ctx, "NOTIF", c.name + " nu e în partea arătată acum (Europa / SUA): fără notificări");
				return;
			}
			// A newly chosen town: its earthquakes from before the choice are not notified.
			if (!c.key().equals(p.getString("nCity", ""))) p.edit().putString("nCity", c.key()).putLong("nCityAt", now).apply();
			long quakesSince = Math.max(p.getLong("notifySince", now), p.getLong("nCityAt", now));
			Texts T = new Texts(Tr.lang());
			boolean clk12 = Region.clk12(ctx, c), imp = Region.imperial(ctx, c);
			// Rain or snow: falling now, or starting within the hour.
			long pid = Fetcher.placeId(c); // the files of the town of the position
			String f = Fetcher.read(ctx, at != null ? Fetcher.parcelFile(pid, "forecast.json") : "forecast.json");
			if (f != null) {
				Weather w = Weather.parse(f);
				boolean wet = w.wetNow() || (w.wet.length > 1 && w.wet[1]);
				if (wet) {
					boolean snow = w.wetNow() ? Weather.snowCode(w.code) : w.snowy.length > 1 && w.snowy[1];
					// One notice per spell: again only after 3 dry hours.
					if (now - p.getLong("nPrecipLast", 0) > 3 * 3600000L) {
						// v3.40 (Viorel): like the phone's weather app: "Town | Rain", "Rain possible within the hour".
						String title = c.name + " | " + (snow ? Tr.t("Snow", "Ninsoare") : Tr.t("Rain", "Ploaie"));
						String body = (w.wetNow() ? (snow ? Tr.t("It is snowing now", "Ninge acum") : Tr.t("It is raining now", "Plouă acum"))
								: (snow ? Tr.t("Snow possible within the hour", "Ninsoare posibilă în următoarea oră") : Tr.t("Rain possible within the hour", "Ploaie posibilă în următoarea oră"))
										+ (w.probs.length > 1 && w.probs[1] > 0 ? " · " + w.probs[1] + "%" : ""))
								+ (w.rainEnd.length() > 0 ? " · " + T.until + " " + Texts.clock(w.rainEnd, clk12) : "");
						post(ctx, 1, title, body, CH_WEATHER, false);
						Log.i(ctx, "NOTIF", "precipitații: " + body);
					}
					p.edit().putLong("nPrecipLast", now).apply();
				}
				tomorrow(ctx, c, w, p);
				morning(ctx, c, w, p, T, clk12, imp);
			}
			// New warnings for the town.
			{
				List<Warnings.Warn> ws = at != null ? Fetcher.parcelWarnings(ctx, pid, c) : Fetcher.warnings(ctx, c);
				for (Warnings.Warn wr : ws) {
					// v5.00 (Viorel): ⚙︎ › Tornade off: no tornado notices (the other NWS warnings stay).
					if (wr.nws && !tornadoes(ctx) && wr.type.toLowerCase(java.util.Locale.US).contains("tornado")) continue;
					// v3.028.02 (Viorel 29.12: the same warning for Pisa twice): the town without its point, which moves
					// with the phone. The old key is still looked at, so the update itself does not notify again.
					String key = warnKey(c.country + "_" + c.county + "_" + c.name, wr);
					if (p.getLong(key, 0) > 0 || p.getLong(warnKey(c.key(), wr), 0) > 0) continue;
					p.edit().putLong(key, now).apply();
					String lvl = T.warn[Math.max(0, Math.min(2, wr.level - 1))];
					String title = c.name + " | " + Tr.t("Warning", "Avertizare") + " " + T.warnCode.toLowerCase() + " " + lvl.toLowerCase();
					String body = T.warnType(wr.type) + " · " + T.weekdayTime(wr.from, clk12) + " – " + T.weekdayTime(wr.until, clk12);
					boolean loud = false;
					if (wr.nws) {
						// United States: the NWS event as the title; the dangerous ones on the loud channel.
						loud = Nws.extreme(wr.type);
						title = (loud ? "⚠ " : "") + c.name + " | " + Nws.event(wr.type).toUpperCase();
						body = T.weekdayTime(wr.from, clk12) + " – " + T.weekdayTime(wr.until, clk12)
								+ (wr.headline.length() > 0 ? "\n" + wr.headline : "") + (wr.instr.length() > 0 ? "\n" + wr.instr : "");
					}
					post(ctx, 100 + (key.hashCode() & 0xFFFF), title, body, loud ? CHANNEL_EXTREME : CH_WARN, false);
					Log.i(ctx, "NOTIF", "avertizare: " + title + " · " + body);
				}
			}
			// v3.30 (Viorel): the app's own information (frost, freeze, fog, freezing rain, strong
			// gusts) for the town, in a notice of its own; Europe only (the US has the NWS advisories).
			if (!c.us() && f != null) info(ctx, c, Weather.parse(f), at != null ? Fetcher.parcelWarnings(ctx, pid, c) : Fetcher.warnings(ctx, c), clk12, imp);
			quakeNotices(ctx, c, p, T, clk12, imp, quakesSince, now);
			clean(p, now);
		} catch (Exception e) {
			Log.e(ctx, "NOTIF", "verificarea notificărilor", e);
		}
	}

	/** The mark of a warning already notified for TOWN. */
	static String warnKey(String town, Warnings.Warn w) {
		return "nW_" + Warnings.fold(town + "_" + w.level + "_" + w.type + "_" + w.from).replaceAll("[^a-z0-9_]+", "");
	}

	/**
	 * v2.030 (Viorel): after the light earthquake check in the background (also at night with the
	 * screen off): only the earthquake notices, with the same rules as check().
	 */
	static void checkQuakes(Context ctx, Cities.City c) {
		try {
			Lang.apply(ctx);
			if (!on(ctx) || c == null || !quakes(ctx)) return;
			ro.meteoalarm.android.core.Zone.set(Fetcher.tz(c));
			SharedPreferences p = prefs(ctx);
			long now = System.currentTimeMillis();
			Cities.City at = Follow.place(ctx), sel = at != null ? at : Cities.City.fromKey(p.getString("city", ""));
			if (sel != null && !sel.same(c)) return;
			if (c.us() ? !Region.showUS(ctx) : !Region.showEU(ctx)) return;
			if (!c.key().equals(p.getString("nCity", ""))) p.edit().putString("nCity", c.key()).putLong("nCityAt", now).apply();
			long quakesSince = Math.max(p.getLong("notifySince", now), p.getLong("nCityAt", now));
			quakeNotices(ctx, c, p, new Texts(Tr.lang()), Region.clk12(ctx, c), Region.imperial(ctx, c), quakesSince, now);
		} catch (Exception e) {
			Log.e(ctx, "NOTIF", "verificarea cutremurelor", e);
		}
	}

	/**
	 * Earthquakes: v5.00 (Viorel) only within QUAKE_KM of the place, and only while ⚙︎ › Cutremure is
	 * on. v2.030: a notice already given is updated (silently) when the magnitude is revised, and a
	 * quake INFP had first is not told again when EMSC has it too.
	 */
	private static void quakeNotices(Context ctx, Cities.City c, SharedPreferences p, Texts T, boolean clk12, boolean imp, long quakesSince, long now) {
		for (Quakes.Quake q : quakes(ctx) ? Fetcher.quakes(ctx, c) : new java.util.ArrayList<Quakes.Quake>()) {
			if (q.time < quakesSince) continue;
			if (q.dist > QUAKE_KM) continue;
			// US: the box shows from 2.5, the notice comes from 3 (as in Europe).
			if (c.us() && q.mag < Quakes.MIN_MAG) continue;
			String key = "nQ_" + (q.id.length() > 0 ? q.id : Long.toString(q.time)).replaceAll("[^A-Za-z0-9_]+", "");
			String alt = q.altId.length() > 0 ? "nQ_" + q.altId.replaceAll("[^A-Za-z0-9_]+", "") : null;
			if (p.getLong(key, 0) == 0 && alt != null && p.getLong(alt, 0) > 0) {
				// Told under INFP's id: the same notice from now on under this one.
				p.edit().putLong(key, p.getLong(alt, 0)).putInt("m" + key, p.getInt("m" + alt, -1)).putInt("i" + key, p.getInt("i" + alt, 0)).apply();
			}
			int m10 = (int) Math.round(q.mag * 10);
			boolean told = p.getLong(key, 0) > 0, revised = told && p.getInt("m" + key, m10) != m10;
			if (told && !revised) continue;
			int id = told ? p.getInt("i" + key, 1000 + (key.hashCode() & 0xFFFF)) : 1000 + (key.hashCode() & 0xFFFF);
			p.edit().putLong(key, told ? p.getLong(key, now) : now).putInt("m" + key, m10).putInt("i" + key, id).apply();
			String title = Tr.t("Earthquake M", "Cutremur M") + String.format(java.util.Locale.US, "%.1f", q.mag) + " · " + ro.meteoalarm.android.core.Screen.place(q.region, imp)
					+ (revised ? " · " + Tr.t("revised", "revizuit") : "");
			String body = T.weekdayTime(q.time, clk12) + " · " + (imp ? Math.round(q.dist * 0.621371) + " mi " : Math.round(q.dist) + " km ") + Tr.t("from ", "de ") + c.name
					+ (q.felt >= 2 ? " · " + Tr.t("probably felt: ", "probabil resimțit: ") + ro.meteoalarm.android.core.Screen.roman(q.felt) : "")
					+ (q.official ? " · " + q.src : "");
			post(ctx, id, title, body, CH_QUAKE, revised);
			Log.i(ctx, "NOTIF", "cutremur" + (revised ? " (revizuit)" : "") + ": " + title + " · " + body);
		}
	}

	/** The town's own information found in the next 25 hours; each spell told once. */
	/**
	 * v3.40 (Viorel): after 8 in the evening, once a day, a notice when rain (or snow) is possible
	 * tomorrow in town C ("Town | Rain", "Rain possible tomorrow · 70%").
	 */
	private static void tomorrow(Context ctx, Cities.City c, Weather w, SharedPreferences p) {
		Calendar now = Calendar.getInstance();
		if (now.get(Calendar.HOUR_OF_DAY) < 20) return;
		String today = ro.meteoalarm.android.core.Farm.date(now, 0), tom = ro.meteoalarm.android.core.Farm.date(now, 1);
		if (today.equals(p.getString("nTom", ""))) return;
		int i = w.dayDates.indexOf(tom);
		if (i < 0) return;
		p.edit().putString("nTom", today).apply();
		int pop = w.dayPop.get(i), code = w.dayCodes.get(i);
		if (pop < Weather.RAIN_PROBABILITY || code < 50) {
			// v3.51: the evening check is in the log even when nothing is told.
			Log.i(ctx, "NOTIF", "mâine: fără anunț (" + c.name + ", prob. " + pop + "% < " + Weather.RAIN_PROBABILITY + "% sau cod " + code + ")");
			return;
		}
		boolean snow = Weather.snowCode(code);
		String body = (snow ? Tr.t("Snow possible tomorrow", "Ninsoare posibilă mâine") : Tr.t("Rain possible tomorrow", "Ploaie posibilă mâine")) + " · " + pop + "%";
		post(ctx, 1600, c.name + " | " + (snow ? Tr.t("Snow", "Ninsoare") : Tr.t("Rain", "Ploaie")), body, CH_WEATHER, false);
		Log.i(ctx, "NOTIF", "mâine: " + body);
	}

	/** v2.240 (Nimbus idea 12.3): the morning summary is on (⚙︎ › Morning summary; off at first). */
	/** v2.240 (Viorel 30.11): part of the notifications, no switch of its own (its channel can be muted in Android). */
	static boolean morningOn(Context ctx) {
		return on(ctx);
	}

	/**
	 * v2.240 (Viorel 2026-11-30, inventar §12.3): between 6 and 10 in the morning, once a day, a quiet
	 * notice with today's high and low, the weather, the rain, the best hours outside (12.2) and the
	 * biometeo note (12.5).
	 */
	private static void morning(Context ctx, Cities.City c, Weather w, SharedPreferences p, Texts T, boolean clk12, boolean imp) {
		if (!morningOn(ctx)) return;
		Calendar now = Calendar.getInstance();
		int h = now.get(Calendar.HOUR_OF_DAY);
		if (h < 6 || h >= 10) return;
		String today = ro.meteoalarm.android.core.Farm.date(now, 0);
		if (today.equals(p.getString("nMorning", ""))) return;
		p.edit().putString("nMorning", today).apply();
		StringBuilder b = new StringBuilder();
		if (!Double.isNaN(w.tmax) && !Double.isNaN(w.tmin)) {
			long hi = Math.round(imp ? w.tmax * 9 / 5 + 32 : w.tmax), lo = Math.round(imp ? w.tmin * 9 / 5 + 32 : w.tmin);
			b.append(T.hi).append(' ').append(hi).append("° · ").append(T.lo).append(' ').append(lo).append("°");
		}
		int i = w.dayDates.indexOf(today);
		if (i >= 0) {
			if (b.length() > 0) b.append(" · ");
			b.append(T.describe(w.dayCodes.get(i), true)[1]);
			int pop = w.dayPop.get(i);
			if (pop >= Weather.RAIN_PROBABILITY) b.append(" · ").append(Weather.snowCode(w.dayCodes.get(i)) ? Tr.t("snow ", "ninsoare ") : Tr.t("rain ", "ploaie ")).append(pop).append('%');
		}
		String best = ro.meteoalarm.android.core.Outdoor.bestText(w, ro.meteoalarm.android.core.Outdoor.best(w), clk12, imp);
		if (best != null) b.append("\n").append(Tr.t("Best hours outside: ", "Cele mai bune ore afară: ")).append(best);
		String bio = ro.meteoalarm.android.core.Outdoor.bio(w);
		if (bio != null) b.append("\n").append(Tr.t("Biometeo: ", "Biometeo: ")).append(bio);
		post(ctx, 1700, c.name + " | " + Tr.t("Today", "Azi"), b.toString(), CH_MORNING, true);
		Log.i(ctx, "NOTIF", "rezumat de dimineață: " + b.toString().replace('\n', ' '));
	}

	private static void info(Context ctx, Cities.City c, Weather w, List<Warnings.Warn> ws, boolean clk12, boolean imp) {
		int n = Math.min(w.tileTemp.length, 25);
		if (n == 0) return;
		long nowMs = System.currentTimeMillis();
		String off = "";
		for (Warnings.Warn wr : ws) if (!wr.nws && wr.until > nowMs) off += wr.type + ",";
		double[] code = new double[n], day = new double[n];
		for (int k = 0; k < n; k++) {
			code[k] = k < w.tileCode.length ? w.tileCode[k] : 0;
			day[k] = k < w.tileDay.length && !w.tileDay[k] ? 0 : 1;
		}
		java.util.Calendar h0 = ro.meteoalarm.android.core.Zone.now();
		int month = h0.get(java.util.Calendar.MONTH) + 1;
		h0.set(java.util.Calendar.MINUTE, 0);
		h0.set(java.util.Calendar.SECOND, 0);
		h0.set(java.util.Calendar.MILLISECOND, 0);
		long t0 = h0.getTimeInMillis();
		int today = h0.get(java.util.Calendar.DAY_OF_YEAR);
		List<ro.meteoalarm.android.core.Screen.OwnHit> hits = ro.meteoalarm.android.core.Screen.ownHits(w.tileTemp, w.tileCloud, w.tileWind, w.tileGust, code, day, 0, n, month, off);
		SharedPreferences p = prefs(ctx);
		SharedPreferences.Editor ed = p.edit();
		StringBuilder body = new StringBuilder();
		for (ro.meteoalarm.android.core.Screen.OwnHit h : hits) {
			long a = t0 + h.a * 3600000L, b = t0 + (h.b + 1) * 3600000L;
			String key = "nI_" + Warnings.fold(c.key()).replaceAll("[^a-z0-9_]+", "") + "_" + h.key;
			long told = p.getLong(key, 0);
			// A spell starting before the end of the last one told is the same one.
			if (told > 0 && a < told) {
				if (b > told) ed.putLong(key, b);
				continue;
			}
			ed.putLong(key, b);
			java.util.Calendar ca = (java.util.Calendar) h0.clone(), cb = (java.util.Calendar) h0.clone();
			ca.setTimeInMillis(a);
			cb.setTimeInMillis(b);
			String name = ro.meteoalarm.android.core.Screen.ownName(h.key);
			String when = (ca.get(java.util.Calendar.DAY_OF_YEAR) == today ? "" : Tr.t("tomorrow ", "mâine "))
					+ Texts.clock(String.format(java.util.Locale.US, "%02d:00", ca.get(java.util.Calendar.HOUR_OF_DAY)), clk12) + "–"
					+ Texts.clock(String.format(java.util.Locale.US, "%02d:00", cb.get(java.util.Calendar.HOUR_OF_DAY)), clk12);
			String val = h.key.equals("freeze") || h.key.equals("frost") ? " · " + Tr.t("lowest ", "minima ") + (imp ? Math.round(h.val * 9 / 5 + 32) : Math.round(h.val)) + "°"
					: h.key.equals("wind") ? " · " + Tr.t("gusts ", "rafale ") + (imp ? Math.round(h.val * 0.621371) + " mph" : Math.round(h.val) + " km/h") : "";
			if (body.length() > 0) body.append("\n");
			body.append(name.substring(0, 1)).append(name.substring(1).toLowerCase()).append(": ").append(when).append(val);
		}
		ed.apply();
		if (body.length() == 0) return;
		post(ctx, 1500, Parcels.title(c.name, Tr.t("Information · ", "Informare · ")), body.toString(), CH_WEATHER, false);
		Log.i(ctx, "NOTIF", "informare " + c.name + ": " + body.toString().replace('\n', ';'));
	}

	/** Forgets events notified more than KEEP_MS ago. */
	private static void clean(SharedPreferences p, long now) {
		SharedPreferences.Editor e = null;
		for (java.util.Map.Entry<String, ?> en : p.getAll().entrySet()) {
			String k = en.getKey();
			if ((k.startsWith("mnQ_") || k.startsWith("inQ_")) && !p.contains(k.substring(1))) {
				if (e == null) e = p.edit();
				e.remove(k);
				continue;
			}
			if (!(k.startsWith("nW_") || k.startsWith("nQ_")) || !(en.getValue() instanceof Long)) continue;
			if (now - (Long) en.getValue() < KEEP_MS) continue;
			if (e == null) e = p.edit();
			e.remove(k);
		}
		if (e != null) e.apply();
	}

	/**
	 * v3.90 (Viorel): another town was chosen: the notices of OLD (rain, warnings, information,
	 * tomorrow; their titles start with "Town |") are removed. Parcels and earthquakes stay.
	 */
	static void clearTown(Context ctx, Cities.City old) {
		try {
			NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
			if (nm == null || Build.VERSION.SDK_INT < 23) return;
			String a = old.name + " |", b = "⚠ " + old.name + " |";
			int n = 0;
			for (android.service.notification.StatusBarNotification sb : nm.getActiveNotifications()) {
				int id = sb.getId();
				CharSequence t = sb.getNotification().extras.getCharSequence(Notification.EXTRA_TITLE);
				String title = t == null ? "" : t.toString();
				if (id == 1 || id == 1500 || id == 1600 || title.startsWith(a) || title.startsWith(b)) {
					nm.cancel(sb.getTag(), id);
					n++;
				}
			}
			if (n > 0) Log.i(ctx, "NOTIF", "localitate schimbată: " + n + " notificări pentru " + old.name + " șterse");
		} catch (Exception e) {
			Log.e(ctx, "NOTIF", "notificările vechi nu au putut fi șterse", e);
		}
	}

	/** A parcel's notice (Farmer mode). */
	static void post(Context ctx, int id, String title, String body) {
		post(ctx, id, title, body, CH_FARM, false);
	}

	/** v2.360: the reminder of the parcels' backup copy; a tap opens its window. */
	static void copy(Context ctx, int id, String title, String body) {
		post(ctx, id, title, body, CH_FARM, false);
	}

	/** v2.030: QUIET updates a notice without sound; an earthquake's notice opens its bubble at a tap. v2.152: on channel CH. */
	@SuppressWarnings("deprecation")
	private static void post(Context ctx, int id, String title, String body, String ch, boolean quiet) {
		boolean loud = CHANNEL_EXTREME.equals(ch), quake = CH_QUAKE.equals(ch);
		NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
		if (nm == null) return;
		channel(ctx, nm);
		Intent open = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		if (quake) open.putExtra(MainActivity.OPEN_QUAKE, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
		boolean copy = id == ParcelCopy.NOTICE;
		if (copy) open.putExtra(MainActivity.OPEN_COPY, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
		PendingIntent pi = PendingIntent.getActivity(ctx, quake ? 4 : copy ? 6 : 3, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
		Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(ctx, ch) : new Notification.Builder(ctx);
		if (loud) {
			b.setPriority(Notification.PRIORITY_MAX).setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC);
			if (Build.VERSION.SDK_INT < 26) b.setDefaults(Notification.DEFAULT_ALL);
		}
		b.setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(body).setContentIntent(pi).setAutoCancel(true)
				.setStyle(new Notification.BigTextStyle().bigText(body)).setWhen(System.currentTimeMillis()).setShowWhen(true);
		if (quiet) b.setOnlyAlertOnce(true);
		try {
			nm.notify(id, b.build());
		} catch (SecurityException e) {
			Log.e(ctx, "NOTIF", "telefonul nu permite notificarea", e);
		}
	}

	/** v2.110: a new version of the app; a tap opens ⚙︎ › Check for updates. */
	@SuppressWarnings("deprecation")
	static void update(Context ctx, String title, String body) {
		NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
		if (nm == null) return;
		channel(ctx, nm);
		Intent open = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.OPEN_UPDATE, true);
		PendingIntent pi = PendingIntent.getActivity(ctx, 5, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
		Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(ctx, CH_APP) : new Notification.Builder(ctx);
		b.setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(body).setContentIntent(pi).setAutoCancel(true)
				.setStyle(new Notification.BigTextStyle().bigText(body)).setWhen(System.currentTimeMillis()).setShowWhen(true);
		try {
			nm.notify(9, b.build());
		} catch (SecurityException e) {
			Log.e(ctx, "NOTIF", "telefonul nu permite notificarea", e);
		}
	}

	/** Test notice, after the user said yes. */
	static void hello(Context ctx) {
		post(ctx, 2, "Meteo Alarm", Tr.t("Notifications are on: rain or snow, weather warnings and earthquakes around you. Each kind can be turned off in the phone's settings.",
				"Notificările sunt pornite: ploaie sau ninsoare, avertizări meteo și cutremure din jurul tău. Fiecare fel se poate opri din setările telefonului."), CH_APP, false);
	}

	/** Unused helper kept for the hour of day (night quiet hours may come later). */
	static int hour() {
		return Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
	}
}
