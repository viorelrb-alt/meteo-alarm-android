package ro.meteoalarm.android;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.PowerManager;

import java.util.Calendar;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Weather;

/**
 * Brings the weather in the background (Viorel 2026-11-02), for the widgets and so the app opens
 * fresh: every 15 minutes while the screen is on, every 30 minutes with the screen off, once an hour
 * between sunset and sunrise while the screen is off (v2.292), when the phone is unlocked if the weather is older than 15 minutes, and
 * every hour below 25% battery when not charging. With the app open, the app refreshes itself.
 */
public final class Refresher extends BroadcastReceiver {
	static final long SCREEN_ON_MS = 15 * 60000L, SCREEN_OFF_MS = 30 * 60000L, LOW_BATTERY_MS = 60 * 60000L;
	/** v2.292 (Viorel 12.12): at night with the screen off, once an hour (it was a full pause until the screen came on). */
	static final long NIGHT_MS = 60 * 60000L;
	static final int LOW_BATTERY = 25;
	private static final String ACTION = "ro.meteoalarm.android.REFRESH";
	/** v2.030 (Viorel): the light earthquake check, every 10 minutes, also at night with the screen off. */
	private static final String QUAKE = "ro.meteoalarm.android.QUAKE";
	static final long QUAKE_MS = 10 * 60000L;
	/** v2.290 (Viorel 12.12): the warnings again 3 minutes after MeteoAlarm did not answer (at most 10 tries in a row). */
	private static final String WARN = "ro.meteoalarm.android.WARN";

	@Override
	public void onReceive(final Context ctx, Intent intent) {
		final Context app = ctx.getApplicationContext();
		final String act = intent == null || intent.getAction() == null ? "widget" : intent.getAction();
		// After an update of the app: the widgets already on the screen were set up long ago (the
		// settings screen must not take them for new ones).
		if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(act)) {
			SharedPreferences.Editor e = Fetcher.prefs(app).edit();
			// …and may have been resized since: the size of a home-screen cell is learned only from new ones.
			for (int id : Widget.all(app).keySet()) e.putBoolean("w" + id + "_seen", true).putBoolean("w" + id + "_cell", true);
			e.apply();
			Log.i(app, "APP", "aplicația a fost actualizată la " + MainActivity.VERSION);
		}
		if (Intent.ACTION_BOOT_COMPLETED.equals(act)) Log.i(app, "APP", "telefonul a pornit");
		if (QUAKE.equals(act)) {
			final PendingResult qd = goAsync();
			new Thread(new Runnable() {
				public void run() {
					try {
						quakeCheck(app);
					} catch (Exception e) {
						Log.e(app, "FUNDAL", "verificarea cutremurelor", e);
					} finally {
						scheduleQuake(app);
						qd.finish();
					}
				}
			}).start();
			return;
		}
		if (WARN.equals(act)) {
			final PendingResult wd = goAsync();
			new Thread(new Runnable() {
				public void run() {
					try {
						warnAgain(app);
					} catch (Exception e) {
						Log.e(app, "FUNDAL", "reîncercarea avertizărilor", e);
					} finally {
						wd.finish();
					}
				}
			}).start();
			return;
		}
		// v2.151: the work runs in RefreshJob (a broadcast is stopped by Android after a short while).
		schedule(app);
		RefreshJob.start(app, act.endsWith("REFRESH") ? "alarmă" : act.endsWith(".NET") ? "rețea revenită" : act.endsWith("REPLACED") ? "actualizare" : act.endsWith("COMPLETED") ? "pornire" : act);
	}

	/** v2.292 (Viorel 12.12): the phone was unlocked; if the weather is older than 15 minutes and the app is not open, a refresh now. */
	static void onUnlock(Context app) {
		try {
			if (MainActivity.onScreen) return;
			SharedPreferences p = Fetcher.prefs(app);
			long now = System.currentTimeMillis();
			long age = now - p.getLong("fetched", 0);
			if (age < SCREEN_ON_MS) {
				Log.i(app, "FUNDAL", "deblocare · vremea are " + age / 60000 + " min, nu descarc");
				return;
			}
			if (now - p.getLong("bgTried", 0) < Fetcher.WARN_RETRY_MS) return; // a try failed a moment ago
			Log.i(app, "FUNDAL", "deblocare · vremea are " + (p.getLong("fetched", 0) == 0 ? "?" : String.valueOf(age / 60000)) + " min, descarc");
			RefreshJob.start(app, "deblocare");
		} catch (Exception e) {
			Log.e(app, "FUNDAL", "deblocare", e);
		}
	}

	/** v2.151: the background work, run by RefreshJob. */
	static void work(Context app, String why) {
		try {
			if (why.equals("actualizare")) {
				SharedPreferences p = Fetcher.prefs(app);
				Cities.City c = Cities.City.fromKey(p.getString("city", ""));
				if (c == null) c = Cities.City.fromKey(p.getString("cacheCity", ""));
				Fetcher.quakesAfterUpdate(app, c);
			}
			Updater.weekly(app);
			refresh(app, why);
		} finally {
			schedule(app);
		}
	}

	/** The phone's state: { screen on, battery low, night (sunset to sunrise) }. */
	private static boolean[] state(Context ctx) {
		PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
		boolean on = pm == null || pm.isInteractive();
		Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
		boolean low = false;
		if (b != null) {
			int lvl = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
			boolean plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
			low = lvl >= 0 && lvl * 100 / Math.max(1, sc) < LOW_BATTERY && !plugged;
		}
		return new boolean[] { on, low, night(ctx), storm(ctx) };
	}

	/** Between today's sunset and sunrise, from the saved forecast (else 19:00–07:00). */
	static boolean night(Context ctx) {
		String rise = "07:00", set = "19:00";
		try {
			Weather w = Weather.parse(Fetcher.read(ctx, "forecast.json"));
			if (w.sunrise.length() >= 5) rise = w.sunrise;
			if (w.sunset.length() >= 5) set = w.sunset;
		} catch (Exception e) {
			// the usual hours
		}
		Calendar now = Calendar.getInstance();
		String hm = String.format("%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE));
		return hm.compareTo(set) >= 0 || hm.compareTo(rise) < 0;
	}

	/** During a US tornado watch or warning for the town shown: every 5 minutes, also at night (v2.30). */
	static final long STORM_MS = 5 * 60000L;

	/** A tornado watch or warning (NWS) is in force for the town shown. */
	static boolean storm(Context ctx) {
		try {
			Cities.City at = Follow.place(ctx), c = at != null ? at : Cities.City.fromKey(Fetcher.prefs(ctx).getString("city", ""));
			if (c == null || !c.us()) return false;
			long now = System.currentTimeMillis();
			for (ro.meteoalarm.android.core.Warnings.Warn w : at != null ? Fetcher.parcelWarnings(ctx, Fetcher.placeId(c), c) : Fetcher.warnings(ctx, c))
				if (ro.meteoalarm.android.core.Nws.tornado(w.type) && w.level >= 2 && w.from <= now + 3600000L && w.until > now) return true;
		} catch (Exception e) {
			// no storm known
		}
		return false;
	}

	/** How often now (ms). */
	private static long every(boolean[] st) {
		if (st.length > 3 && st[3]) return STORM_MS;
		if (!st[0] && st[2]) return NIGHT_MS;
		if (st[1]) return LOW_BATTERY_MS;
		return st[0] ? SCREEN_ON_MS : SCREEN_OFF_MS;
	}

	/** Downloads everything for the town shown, if it is due and the app is not open. */
	private static void refresh(Context ctx, String why) {
		boolean[] st = state(ctx);
		long every = every(st);
		String state = (st[0] ? "ecran aprins" : "ecran stins") + (st[1] ? ", baterie sub 25%" : "") + (st[2] ? (st[0] ? ", noapte" : ", noapte, la 60 min") : ", zi") + (st[3] ? ", TORNADĂ: la 5 min" : "");
		if (MainActivity.onScreen) {
			Log.i(ctx, "FUNDAL", why + " · " + state + " · aplicația e deschisă, se ocupă ea");
			return;
		}
		SharedPreferences p = Fetcher.prefs(ctx);
		// No internet: no tries until the network is back (NetJob), the next look as usual.
		if (!NetJob.online(ctx)) {
			if (NetJob.waitForNet(ctx)) Log.i(ctx, "FUNDAL", why + " · " + state + " · fără internet: aștept să revină rețeaua");
			// The end of a pre-harvest interval needs no internet.
			FarmAlerts.run(ctx);
			ParcelCopy.run(ctx);
			ParcelCopy.ask(ctx, java.util.Calendar.getInstance());
			Widget.show(ctx);
			return;
		}
		// v3.032.06: the region of a town found without internet; its warnings are looked for by it.
		try {
			Kept.regions(ctx);
		} catch (Exception e) {
			Log.e(ctx, "LOC", "regiunea localităților găsite fără internet", e);
		}
		// v2.300: the widgets that follow the position: the town of the last known position.
		// v3.032.06: before the downloads, so the notices are for that town.
		try {
			Follow.refresh(ctx, why);
		} catch (Exception e) {
			Log.e(ctx, "WIDGET", "urmează poziția", e);
		}
		Cities.City c = Cities.City.fromKey(p.getString("city", ""));
		if (c == null) c = Cities.City.fromKey(p.getString("cacheCity", ""));
		if (c != null) {
			long age = c.key().equals(p.getString("cacheCity", "")) ? System.currentTimeMillis() - p.getLong("fetched", 0) : Long.MAX_VALUE;
			// A minute early is on time (the alarms are not exact).
			if (age < every - 60000L) Log.i(ctx, "FUNDAL", why + " · " + state + " · vremea are " + age / 60000 + " min, următoarea la " + every / 60000 + " min");
			else {
				Log.i(ctx, "FUNDAL", why + " · " + state + " · descarc pentru " + c.name);
				long t0 = System.currentTimeMillis();
				Fetcher.Result r = Fetcher.download(ctx, c);
				Fetcher.save(ctx, c, r);
				Fetcher.finish(ctx, c, r);
				Log.i(ctx, "FUNDAL", why + " · descărcare din fundal gata în " + (System.currentTimeMillis() - t0) / 1000 + "," + (System.currentTimeMillis() - t0) / 100 % 10 + " s" + (r.forecast == null ? " (prognoza nu a venit)" : ""));
				if (r.forecast != null && !c.us() && r.warnFailed) {
					p.edit().putInt("warnTries", 0).apply();
					scheduleWarn(ctx);
				}
				// Failed: the next try after the usual time, not in a minute (a lost network is
				// caught by NetJob).
				p.edit().putLong("bgTried", r.error != null ? System.currentTimeMillis() : 0).apply();
				if (r.error != null && Fetcher.reason(r.error, false).startsWith("fără internet")) NetJob.waitForNet(ctx);
			}
		}
		Cities.City at = Follow.place(ctx);
		if (at != null) {
			long age = System.currentTimeMillis() - p.getLong("pmf_" + Fetcher.placeId(at), 0);
			if (age >= every - 60000L) {
				Log.i(ctx, "FUNDAL", why + " · notificările urmează poziția · descarc pentru " + at.name + (c == null ? "" : " (aplicația arată " + c.name + ")"));
				if (Fetcher.followed(ctx, at)) {
					p.edit().putInt("warnTries", 0).apply();
					scheduleWarn(ctx);
				}
			}
		}
		// Farmer mode (v2.50): the parcels' alerts and the data promised when Open-Meteo did not answer.
		if (Parcels.anything(ctx)) Parcels.background(ctx);
		FarmAlerts.run(ctx);
		ParcelCopy.run(ctx);
		ParcelCopy.ask(ctx, java.util.Calendar.getInstance());
		// The widgets' own towns.
		for (Cities.City o : Widget.ownTowns(ctx)) if (c == null || !o.same(c)) fetchTown(ctx, o, false);
		Widget.show(ctx);
	}

	/** The forecast of a widget's own town, when older than 30 minutes (or NOW). */
	static void fetchTown(Context ctx, Cities.City c, boolean now) {
		SharedPreferences p = Fetcher.prefs(ctx);
		String f = Widget.townFile(c);
		if (!now && System.currentTimeMillis() - p.getLong(f, 0) < SCREEN_OFF_MS - 60000L) return;
		try {
			String json = Fetcher.forecast(ctx, c, Fetcher.tz(c))[0];
			Fetcher.write(ctx, f, json);
			p.edit().putLong(f, System.currentTimeMillis()).apply();
			Log.i(ctx, "DATE", "widget: prognoza pentru " + c.name + " OK");
		} catch (Exception e) {
			Log.e(ctx, "DATE", "widget: prognoza pentru " + c.name + " a eșuat: " + Fetcher.reason(e, false));
		}
	}

	/**
	 * v2.030 (Viorel, the quake of 2026-11-18 was learned 5 minutes late, the phone being asleep):
	 * only the earthquakes (EMSC, and INFP in Romania; a few KB), when their notices are on, the app
	 * is closed and they are older than 9 minutes.
	 */
	private static void quakeCheck(Context ctx) {
		if (!Notifier.on(ctx) || !Notifier.quakes(ctx)) return;
		if (MainActivity.onScreen) return;
		SharedPreferences p = Fetcher.prefs(ctx);
		Cities.City at = Follow.place(ctx);
		if (System.currentTimeMillis() - p.getLong(at != null ? "quakeAtFollow" : "quakeAt", 0) < QUAKE_MS - 60000L) return;
		if (!NetJob.online(ctx)) return;
		Cities.City c = at != null ? at : Cities.City.fromKey(p.getString("city", ""));
		if (c == null) c = Cities.City.fromKey(p.getString("cacheCity", ""));
		if (c == null) return;
		boolean[] st = state(ctx);
		Log.i(ctx, "FUNDAL", "cutremure · verificare ușoară · " + (st[0] ? "ecran aprins" : "ecran stins") + (st[2] ? ", noapte" : ", zi"));
		if (at != null) Fetcher.followedQuakes(ctx, at);
		else Fetcher.quakesOnly(ctx, c);
	}

	private static void warnAgain(Context ctx) {
		SharedPreferences p = Fetcher.prefs(ctx);
		if (MainActivity.onScreen || !NetJob.online(ctx)) return;
		Cities.City at = Follow.place(ctx), c = at != null ? at : Cities.City.fromKey(p.getString("city", ""));
		if (c == null) c = Cities.City.fromKey(p.getString("cacheCity", ""));
		if (c == null || c.us()) return;
		int tries = p.getInt("warnTries", 0) + 1;
		Log.i(ctx, "FUNDAL", "avertizări MeteoAlarm · reîncercare " + tries + " (la 3 minute)");
		if (at != null ? Fetcher.followedWarns(ctx, at) : Fetcher.warnsOnly(ctx, c, 0)) {
			p.edit().putInt("warnTries", 0).apply();
			Widget.show(ctx);
		} else if (tries < 10) {
			p.edit().putInt("warnTries", tries).apply();
			scheduleWarn(ctx);
		} else p.edit().putInt("warnTries", 0).apply();
	}

	/** v2.290: the next try of the warnings in 3 minutes. */
	static void scheduleWarn(Context ctx) {
		AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
		if (am == null) return;
		Intent i = new Intent(ctx, Refresher.class).setAction(WARN);
		PendingIntent pi = PendingIntent.getBroadcast(ctx, 9, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
		try {
			am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + Fetcher.WARN_RETRY_MS, pi);
		} catch (Exception e) {
			Log.e(ctx, "FUNDAL", "alarma pentru avertizări nu a putut fi pusă", e);
		}
	}

	/** v2.030: the next light earthquake check in 10 minutes (none while their notices are off). */
	static void scheduleQuake(Context ctx) {
		AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
		if (am == null) return;
		Intent i = new Intent(ctx, Refresher.class).setAction(QUAKE);
		PendingIntent pi = PendingIntent.getBroadcast(ctx, 8, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
		try {
			if (!Notifier.on(ctx) || !Notifier.quakes(ctx)) {
				am.cancel(pi);
				return;
			}
			am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + QUAKE_MS, pi);
		} catch (Exception e) {
			Log.e(ctx, "FUNDAL", "alarma pentru cutremure nu a putut fi pusă", e);
		}
	}

	/**
	 * The next look (v2.292: also at night with the screen off, once an hour).
	 */
	static void schedule(Context ctx) {
		AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
		if (am == null) return;
		Intent i = new Intent(ctx, Refresher.class).setAction(ACTION);
		PendingIntent pi = PendingIntent.getBroadcast(ctx, 7, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
		scheduleQuake(ctx);
		boolean[] st = state(ctx);
		long every = every(st), at = System.currentTimeMillis();
		try {
			// When the weather was fetched counts: the next one when it is due.
			SharedPreferences p = Fetcher.prefs(ctx);
			long due = Math.max(at + 60000L, Math.max(p.getLong("fetched", 0), p.getLong("bgTried", 0)) + every);
			if (!NetJob.online(ctx)) due = at + every;
			am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, Math.min(due, at + every), pi);
		} catch (Exception e) {
			Log.e(ctx, "FUNDAL", "alarma nu a putut fi pusă", e);
		}
	}
}
