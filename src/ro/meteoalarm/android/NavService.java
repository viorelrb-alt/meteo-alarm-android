package ro.meteoalarm.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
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
import ro.meteoalarm.android.core.Tr;

/**
 * v2.320 (Viorel 24.12): NAVIGARE's guidance with the screen off: a foreground service with a
 * notification (town, distance, next turn, GPS) that reads the position every 5 seconds and tells
 * the way with sounds and vibrations on the alarm volume, so they are heard on silent too: one
 * short beep every 30 s on the way, two quick ones off the way or walking back, three when a turn
 * is within 50 m, a long tone on arrival.
 */
public final class NavService extends Service {
	private static final int ID = 74;
	private static final String CHANNEL = "nav", STOP = "ro.meteoalarm.android.NAV_STOP";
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
		app.stopService(new Intent(app, NavService.class));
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
			stopSelf();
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
				awake.acquire(8 * 3600000L);
			}
			try {
				tone = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
			} catch (RuntimeException e) {
				Log.w(this, "NAVIGARE", "fără sunet: " + e);
			}
			lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
			try {
				if (lm != null) {
					if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5000, 0, fix);
					if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 10000, 0, fix);
				}
			} catch (SecurityException e) {
				Log.w(this, "NAVIGARE", "fără permisiunea locației: " + e);
				stopSelf();
				return START_NOT_STICKY;
			}
			Log.i(this, "NAVIGARE", "ghidare cu ecranul stins pornită" + (Nav.guiding.length() > 0 ? " spre " + Nav.guiding : " (fără traseu)"));
		}
		return START_NOT_STICKY;
	}

	private void take(Location l) {
		lastLa = l.getLatitude();
		lastLo = l.getLongitude();
		lastAcc = l.hasAccuracy() ? l.getAccuracy() : Float.NaN;
		lastBearing = l.hasBearing() && l.hasSpeed() && l.getSpeed() > 0.7f ? l.getBearing() : -1;
		lastTime = System.currentTimeMillis();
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
		// The roads around a new place come when there is internet (a hotspot too).
		if (Double.isNaN(dataLa) || CompassPanel.km(lastLa, lastLo, dataLa, dataLo) > 3) {
			dataLa = lastLa;
			dataLo = lastLo;
			List<double[]> t = new ArrayList<double[]>();
			for (CompassPanel.Town x : Nav.towns) if (!Double.isNaN(x.lat)) t.add(new double[] { x.lat, x.lon });
			NavFetch.ensure(this, lastLa, lastLo, t);
		}
		sound(ev);
		NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
		if (nm != null) nm.notify(ID, build(g));
		if (ev == NavGuide.ARRIVED) ui.postDelayed(new Runnable() {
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
		if (g != null && Nav.guiding.length() > 0) {
			title = Tr.t("To ", "Spre ") + Nav.guiding + " · " + NavGuide.distance(g.remaining, false);
			text = (g.offRoute ? Tr.t("Off the way", "În afara traseului") : g.reversed ? Tr.t("Wrong direction", "Direcție greșită") : g.line(false) + (g.onWay().length() > 0 ? " " + g.onWay() : ""));
		} else if (g == null && Nav.guiding.length() == 0 && !Double.isNaN(lastLa)) text = Tr.t("No way found: use the compass", "Fără traseu: folosește busola");
		if (!Double.isNaN(lastLa)) text += "\nGPS " + Nav.coords(lastLa, lastLo);
		b.setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(text.replace("\n", " · "))
				.setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
				.addAction(0, Tr.t("Open", "Deschide"), open).addAction(0, Tr.t("Stop", "Oprește"), stop);
		return b.build();
	}

	@Override
	public void onDestroy() {
		on = false;
		try {
			if (lm != null) lm.removeUpdates(fix);
		} catch (RuntimeException e) {
			// nothing to remove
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
