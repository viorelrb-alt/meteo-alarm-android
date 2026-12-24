package ro.meteoalarm.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import ro.meteoalarm.android.core.Tr;

/**
 * v2.313 (Viorel 24.12): keeps the phone downloading the maps outside the app, with a notification
 * that shows the percentage and goes when all is done. The downloading itself is OffMaps'.
 */
public final class MapService extends Service {
	private static final int ID = 73;
	private static final String CHANNEL = "maps";

	private final Handler ui = new Handler(Looper.getMainLooper());
	private PowerManager.WakeLock awake;
	private String shown = "";

	/** Started from the app; where Android does not allow it (from the background) the download runs without it. */
	static void begin(Context app) {
		try {
			Intent i = new Intent(app, MapService.class);
			if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i);
			else app.startService(i);
		} catch (RuntimeException e) {
			Log.w(app, "HĂRȚI", "fără notificare de descărcare: " + e);
		}
	}

	private final Runnable tick = new Runnable() {
		public void run() {
			if (!OffMaps.busy() && !NavFetch.busy()) {
				stopForeground(true);
				stopSelf();
				return;
			}
			show();
			ui.postDelayed(this, 1000);
		}
	};

	@Override
	public int onStartCommand(Intent intent, int flags, int startId) {
		shown = "";
		try {
			startForeground(ID, build());
		} catch (RuntimeException e) {
			Log.w(this, "HĂRȚI", "notificarea de descărcare nu a pornit: " + e);
			stopSelf();
			return START_NOT_STICKY;
		}
		if (awake == null) {
			PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
			if (pm != null) {
				awake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "meteoalarm:maps");
				awake.setReferenceCounted(false);
				awake.acquire(20 * 60000L);
			}
		}
		ui.removeCallbacks(tick);
		ui.postDelayed(tick, 1000);
		return START_NOT_STICKY;
	}

	private void show() {
		OffMaps.Job j = OffMaps.current();
		String now = j == null ? "nav " + NavFetch.percent() : j.c.name + " " + j.percent();
		if (now.equals(shown)) return;
		shown = now;
		NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
		if (nm != null) nm.notify(ID, build());
	}

	@SuppressWarnings("deprecation")
	private Notification build() {
		NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
		if (Build.VERSION.SDK_INT >= 26 && nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, Tr.t("Downloads", "Descărcări"), NotificationManager.IMPORTANCE_LOW));
		Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
		OffMaps.Job j = OffMaps.current();
		int p = j == null ? Math.max(0, NavFetch.percent()) : j.percent();
		PendingIntent open = PendingIntent.getActivity(this, ID, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
		b.setSmallIcon(R.drawable.ic_notify)
				.setContentTitle(j == null ? Tr.t("NAVIGATION: roads around you", "NAVIGARE: drumurile din jurul tău") : Tr.t("Maps of %s", "Hărțile pentru %s").replace("%s", j.c.name))
				.setContentText(j == null ? Tr.t("Downloading", "Descărcare") + " " + p + "%" : OffMaps.status(this, j.c))
				.setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
				.setProgress(100, p, false);
		return b.build();
	}

	@Override
	public void onDestroy() {
		ui.removeCallbacks(tick);
		if (awake != null && awake.isHeld()) awake.release();
		super.onDestroy();
	}

	@Override
	public IBinder onBind(Intent intent) {
		return null;
	}
}
