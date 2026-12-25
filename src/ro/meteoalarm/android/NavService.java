package ro.meteoalarm.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.Intent;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Vibrator;

import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.NavGuide;
import ro.meteoalarm.android.core.NavRoute;
import ro.meteoalarm.android.core.Trail;
import ro.meteoalarm.android.core.TrailReturn;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.340 (Viorel 25.12): the service also keeps the TRAIL (a point at most every 10 minutes, only if the phone moved
 * more than 100 m) and the way back along it. With the screen on the GPS runs all the time (the user sees the map);
 * with the screen off it sleeps and wakes only to save a point (every 10 minutes), every minute on the way back, every
 * 15 s while a possible deviation is being checked. A point is written to its file at once.
 *
 * v2.320 (Viorel 24.12): NAVIGARE's guidance with the screen off: a foreground service with a
 * notification (town, distance, next turn, GPS) that reads the position every 5 seconds and tells
 * the way with sounds and vibrations on the alarm volume, so they are heard on silent too: one
 * short beep every 30 s on the way, two quick ones off the way or walking back, three when a turn
 * is within 50 m, a long tone on arrival.
 */
public final class NavService extends Service {
	private static final int ID = 74;
	private static final String CHANNEL = "nav", STOP = "ro.meteoalarm.android.NAV_STOP", TICK = "ro.meteoalarm.android.NAV_TICK";
	private static volatile boolean on;
	/** The last position the service had (NaN: none), for the window. */
	static volatile double lastLa = Double.NaN, lastLo = Double.NaN;
	static volatile float lastBearing = -1, lastAcc = Float.NaN;
	static volatile long lastTime;

	private final Handler ui = new Handler(Looper.getMainLooper());
	private PowerManager.WakeLock awake;
	private LocationManager lm;
	private ToneGenerator tone;
	private double dataLa = Double.NaN, dataLo = Double.NaN;
	private boolean screenOn = true, window;
	private PendingIntent tickPi;
	private final BroadcastReceiver screenRx = new BroadcastReceiver() {
		@Override
		public void onReceive(Context c, Intent i) {
			screenOn = Intent.ACTION_SCREEN_ON.equals(i.getAction());
			Log.i(NavService.this, "NAVIGARE", "ecran " + (screenOn ? "aprins: GPS continuu" : "stins: GPS doar la punct"));
			applyMode();
		}
	};
	private final Runnable windowEnd = new Runnable() {
		public void run() {
			endWindow();
		}
	};

	static boolean running() {
		return on;
	}

	static void begin(Context app) {
		Log.i(app, "NAVIGARE", "ghidarea cu ecranul stins a pornit");
		try {
			Intent i = new Intent(app, NavService.class);
			if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i);
			else app.startService(i);
		} catch (RuntimeException e) {
			Log.w(app, "NAVIGARE", "ghidarea cu ecranul stins nu a pornit: " + e);
		}
	}

	static void end(Context app) {
		Log.i(app, "NAVIGARE", "ghidarea cu ecranul stins s-a oprit");
		stopped(app);
		app.stopService(new Intent(app, NavService.class));
	}

	/** v2.340: the user stopped the navigation: the trail is only paused, so what was saved stays and "Continuă" goes on from it. */
	static void stopped(Context app) {
		Nav.setOn(app, false);
		Trail t = Nav.trail;
		if (t != null) t.pause();
	}

	private final LocationListener fix = new LocationListener() {
		public void onLocationChanged(Location l) {
			take(l);
		}

		public void onStatusChanged(String s, int i, Bundle b) {
		}

		public void onProviderEnabled(String s) {
		}

		public void onProviderDisabled(String s) {
		}
	};

	@Override
	public int onStartCommand(Intent intent, int flags, int startId) {
		if (intent != null && STOP.equals(intent.getAction())) {
			Log.i(this, "NAVIGARE", "ghidare oprită din notificare");
			stopped(this);
			stopSelf();
			return START_NOT_STICKY;
		}
		if (intent != null && TICK.equals(intent.getAction())) {
			if (on && !screenOn) openWindow();
			return START_NOT_STICKY;
		}
		try {
			startForeground(ID, build(null));
		} catch (RuntimeException e) {
			Log.w(this, "NAVIGARE", "notificarea de ghidare nu a pornit: " + e);
			stopSelf();
			return START_NOT_STICKY;
		}
		if (!on) {
			on = true;
			PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
			if (pm != null) {
				awake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "meteoalarm:nav");
				awake.setReferenceCounted(false);
				screenOn = Build.VERSION.SDK_INT < 20 || pm.isInteractive();
			}
			try {
				tone = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
			} catch (RuntimeException e) {
				Log.w(this, "NAVIGARE", "fără sunet: " + e);
			}
			lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
			if (Nav.trail == null && Nav.trail(this) == null) Nav.newTrail(this);
			Nav.restoreReturn(this);
			Nav.setOn(this, true);
			try {
				IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
				f.addAction(Intent.ACTION_SCREEN_OFF);
				registerReceiver(screenRx, f);
			} catch (RuntimeException e) {
				Log.w(this, "NAVIGARE", "ecranul nu se poate urmări: " + e);
			}
			try {
				applyMode();
			} catch (SecurityException e) {
				Log.w(this, "NAVIGARE", "fără permisiunea locației: " + e);
				stopSelf();
				return START_NOT_STICKY;
			}
			Log.i(this, "NAVIGARE", "ghidare cu ecranul stins pornită" + (Nav.guiding.length() > 0 ? " spre " + Nav.guiding : " (fără traseu)"));
		}
		return START_NOT_STICKY;
	}

	// --- v2.340: the GPS runs all the time with the screen on, wakes only when needed with the screen off ----------

	private void stopUpdates() {
		try {
			if (lm != null) lm.removeUpdates(fix);
		} catch (RuntimeException e) {
			// nothing to remove
		}
	}

	private void startUpdates(long ms) {
		if (lm == null) return;
		if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, ms, 0, fix);
		if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, Math.max(ms, 10000), 0, fix);
	}

	private void applyMode() {
		stopUpdates();
		cancelTick();
		ui.removeCallbacks(windowEnd);
		window = false;
		if (awake != null && awake.isHeld()) awake.release();
		if (screenOn) startUpdates(5000);
		else {
			openWindow();
		}
	}

	/** Screen off: the GPS wakes for a fix, then sleeps until the next tick. */
	private void openWindow() {
		if (window) return;
		window = true;
		try {
			if (awake != null) awake.acquire(75000);
			stopUpdates();
			startUpdates(0);
		} catch (SecurityException e) {
			Log.w(this, "NAVIGARE", "fără permisiunea locației: " + e);
		}
		ui.postDelayed(windowEnd, 45000);
	}

	private void endWindow() {
		if (!window) return;
		window = false;
		ui.removeCallbacks(windowEnd);
		stopUpdates();
		if (awake != null && awake.isHeld()) awake.release();
		if (!screenOn && on) scheduleTick(nextDelay());
	}

	/** How long the GPS sleeps with the screen off: 15 s while a deviation is being checked, 1 min on the way back, else 10 min. */
	private long nextDelay() {
		TrailReturn r = Nav.ret;
		if (r != null && r.state != TrailReturn.ARRIVED) return r.state == TrailReturn.VERIFY ? 15000 : 60000;
		return Trail.EVERY_MS;
	}

	private void scheduleTick(long ms) {
		AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
		if (am == null) return;
		int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
		tickPi = PendingIntent.getService(this, ID + 2, new Intent(this, NavService.class).setAction(TICK), fl);
		long at = System.currentTimeMillis() + ms;
		if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, tickPi);
		else am.set(AlarmManager.RTC_WAKEUP, at, tickPi);
	}

	private void cancelTick() {
		AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
		if (am != null && tickPi != null) am.cancel(tickPi);
		tickPi = null;
	}

	private void take(Location l) {
		lastLa = l.getLatitude();
		lastLo = l.getLongitude();
		lastAcc = l.hasAccuracy() ? l.getAccuracy() : Float.NaN;
		lastBearing = l.hasBearing() && l.hasSpeed() && l.getSpeed() > 0.7f ? l.getBearing() : -1;
		lastTime = System.currentTimeMillis();
		Trail tr = Nav.trail;
		if (tr != null && tr.offer(lastLa, lastLo, lastAcc, lastTime)) Log.i(this, "URMA", "punct " + (tr.size() - 1) + " salvat" + (tr.pts.get(tr.size() - 1).gap ? " (după un gol)" : "") + String.format(java.util.Locale.US, " la %.5f %.5f ±%.0f m", lastLa, lastLo, Float.isNaN(lastAcc) ? -1f : lastAcc));
		NavGuide g = Nav.guide;
		int ev = NavGuide.NONE;
		if (g != null) {
			ev = g.update(lastLa, lastLo, lastBearing, l.hasSpeed() ? l.getSpeed() : 0, lastTime);
			if (g.offRoute && Nav.picked < 3 && Nav.mayRetry() && !Nav.towns.isEmpty()) {
				Log.i(this, "NAVIGARE", "în afara traseului: traseu nou");
				final int again = Nav.picked;
				Nav.prepare(this, lastLa, lastLo, Nav.towns, null);
				ui.postDelayed(new Runnable() {
					public void run() {
						if (Nav.ready && Nav.guiding.length() > 0) Nav.follow(again);
					}
				}, 3000);
			}
		}
		TrailReturn tret = Nav.ret;
		if (tret != null) {
			int was = tret.next;
			boolean onRoad = g != null && Nav.roadLeg && !g.offRoute && !g.reversed && g.off < NavGuide.OFF_M;
			int te = tret.update(lastLa, lastLo, lastAcc, onRoad);
			if (te == TrailReturn.PASSED) {
				Log.i(this, "URMA", "punctul " + tret.passed + " atins: pe calea corectă");
				ev = NavGuide.ON_WAY;
			} else if (te == TrailReturn.DEVIATION) {
				Log.i(this, "URMA", "abatere confirmată de " + TrailReturn.CONFIRM + " citiri GPS, " + Math.round(tret.distNext) + " m de punctul " + tret.next);
				ev = NavGuide.WRONG;
			} else if (te == TrailReturn.SUSPECT) Log.i(this, "URMA", "posibilă abatere: verific poziția (" + Math.round(tret.distNext) + " m de punctul " + tret.next + ")");
			else if (te == TrailReturn.BACK) {
				Log.i(this, "URMA", "înapoi pe calea corectă");
				ev = NavGuide.ON_WAY;
			} else if (te == TrailReturn.DONE) {
				Log.i(this, "URMA", "ai ajuns la punctul " + tret.passed);
				ev = NavGuide.ARRIVED;
			}
			if (te != TrailReturn.DONE && (tret.next != was || Nav.guide == null || (g != null && g.arrived && tret.state != TrailReturn.ARRIVED) || (Nav.mayLeg() && (g == null || g.offRoute)))) Nav.legAsync(this, lastLa, lastLo);
			if (te == TrailReturn.DONE) Nav.guide = null;
		}
		// The roads around a new place come when there is internet (a hotspot too).
		if (Double.isNaN(dataLa) || CompassPanel.km(lastLa, lastLo, dataLa, dataLo) > 3) {
			dataLa = lastLa;
			dataLo = lastLo;
			List<double[]> t = new ArrayList<double[]>();
			for (CompassPanel.Town x : Nav.towns) if (!Double.isNaN(x.lat)) t.add(new double[] { x.lat, x.lon });
			NavFetch.ensure(this, lastLa, lastLo, t);
		}
		sound(ev);
		if (window && (Float.isNaN(lastAcc) || lastAcc <= 40)) endWindow();
		NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
		if (nm != null) nm.notify(ID, build(g));
		if (ev == NavGuide.ARRIVED && Nav.ret == null) ui.postDelayed(new Runnable() {
			public void run() {
				stopSelf();
			}
		}, 60000);
	}

	private void sound(int ev) {
		if (ev == NavGuide.NONE) return;
		int n = ev == NavGuide.WRONG ? 2 : ev == NavGuide.TURN ? 3 : 1;
		long[] pat;
		if (ev == NavGuide.ARRIVED) {
			beep(1500);
			pat = new long[] { 0, 800 };
		} else {
			long at = 0;
			for (int i = 0; i < n; i++) {
				final long when = at;
				ui.postDelayed(new Runnable() {
					public void run() {
						beep(150);
					}
				}, when);
				at += ev == NavGuide.WRONG ? 300 : 350;
			}
			pat = n == 1 ? new long[] { 0, 120 } : n == 2 ? new long[] { 0, 120, 120, 120 } : new long[] { 0, 150, 150, 150, 150, 150 };
		}
		try {
			Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
			if (v != null) v.vibrate(pat, -1);
		} catch (RuntimeException e) {
			// no vibrator
		}
	}

	private void beep(int ms) {
		try {
			if (tone != null) tone.startTone(ToneGenerator.TONE_PROP_BEEP, ms);
		} catch (RuntimeException e) {
			// the sound is not available
		}
	}

	@SuppressWarnings("deprecation")
	private Notification build(NavGuide g) {
		NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
		if (Build.VERSION.SDK_INT >= 26 && nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, Tr.t("Navigation", "Navigare"), NotificationManager.IMPORTANCE_LOW));
		Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
		int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
		PendingIntent open = PendingIntent.getActivity(this, ID, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("nav", true), flags);
		PendingIntent stop = PendingIntent.getService(this, ID + 1, new Intent(this, NavService.class).setAction(STOP), flags);
		String title = Tr.t("NAVIGATION", "NAVIGARE");
		String text = Tr.t("Looking for your position…", "Caut poziția ta…");
		TrailReturn tr = Nav.ret;
		if (tr != null && tr.state != TrailReturn.ARRIVED) {
			title = Tr.t("Back to ", "Înapoi la ") + Nav.pointName(tr.target) + (Double.isNaN(lastLa) ? "" : " · " + NavGuide.distance(tr.remaining(lastLa, lastLo), false));
			text = tr.state == TrailReturn.DEVIATED ? Tr.t("You went off the trail: turn around", "Ai deviat de la urmă: întoarce-te")
					: tr.state == TrailReturn.VERIFY ? Tr.t("Checking your position…", "Verific poziția…") : Tr.t("On the right way", "Ești pe calea corectă");
			if (g != null && tr.state == TrailReturn.OK) text = g.line(false) + (g.onWay().length() > 0 ? " " + g.onWay() : "");
		} else if (tr != null) {
			title = Tr.t("You are back at ", "Ai ajuns la ") + Nav.pointName(tr.target);
			text = Tr.t("The trail is kept on the phone", "Urma rămâne în telefon");
		} else if (g != null && Nav.guiding.length() > 0) {
			title = Tr.t("To ", "Spre ") + Nav.guiding + " · " + NavGuide.distance(g.remaining, false);
			text = (g.offRoute ? Tr.t("Off the way", "În afara traseului") : g.reversed ? Tr.t("Wrong direction", "Direcție greșită") : g.line(false) + (g.onWay().length() > 0 ? " " + g.onWay() : ""));
		} else if (g == null && Nav.guiding.length() == 0 && !Double.isNaN(lastLa)) text = Tr.t("No way found: use the compass", "Fără traseu: folosește busola");
		Trail tl = Nav.trail;
		if (tl != null && tl.size() > 0) text += "\n" + (tl.size() == 1 ? Tr.t("Trail: 1 point", "Urma: 1 punct") : String.format(java.util.Locale.US, Tr.t("Trail: %s points", "Urma: %s puncte"), NavPanel.many(tl.size())));
		if (!Double.isNaN(lastLa)) text += "\nGPS " + Nav.coords(lastLa, lastLo);
		b.setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(text.replace("\n", " · "))
				.setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
				.addAction(0, Tr.t("Open", "Deschide"), open).addAction(0, Tr.t("Stop", "Oprește"), stop);
		return b.build();
	}

	@Override
	public void onDestroy() {
		on = false;
		stopUpdates();
		cancelTick();
		try {
			unregisterReceiver(screenRx);
		} catch (RuntimeException e) {
			// not registered
		}
		if (awake != null && awake.isHeld()) awake.release();
		if (tone != null) tone.release();
		ui.removeCallbacksAndMessages(null);
		super.onDestroy();
	}

	@Override
	public IBinder onBind(Intent intent) {
		return null;
	}
}
