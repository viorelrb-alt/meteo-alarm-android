package ro.meteoalarm.android;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

/**
 * v2.292 (Viorel 12.12): listens for the phone being unlocked (USER_PRESENT). Since Android 8 this
 * broadcast cannot be received through the manifest: the receiver is registered here, when the
 * app's process starts, and works as long as Android keeps the process alive. When the process is
 * stopped, the alarms (15 / 30 minutes by day, once an hour at night) are the safety net.
 */
public final class App extends Application {
	@Override
	public void onCreate() {
		super.onCreate();
		// v2.342: an exception nobody caught goes into the log (with its place in the code) before the system stops the app
		final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
		final Context ap = this;
		Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
			public void uncaughtException(Thread t, Throwable e) {
				Log.crash(ap, t, e);
				if (old != null) old.uncaughtException(t, e);
			}
		});
		try {
			final Context app = this;
			BroadcastReceiver r = new BroadcastReceiver() {
				@Override
				public void onReceive(Context c, Intent i) {
					Refresher.onUnlock(app);
				}
			};
			IntentFilter f = new IntentFilter(Intent.ACTION_USER_PRESENT);
			if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED);
			else registerReceiver(r, f);
		} catch (Exception e) {
			Log.e(this, "FUNDAL", "receptorul pentru deblocare nu a putut fi pornit", e);
		}
	}
}
