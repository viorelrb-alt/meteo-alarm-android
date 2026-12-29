package ro.meteoalarm.android;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import ro.meteoalarm.android.core.Cities;
import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** v3.028.02: one warning for one town is notified once, also when the town's point moves (Log of 29.12: Pisa at 11:10 and 14:02). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class NotifyTwiceTest {
	private Activity app;

	private static String at(long t) {
		SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss+00:00", Locale.US);
		f.setTimeZone(TimeZone.getTimeZone("UTC"));
		return f.format(new Date(t));
	}

	/** Warning notices sent since the last call. */
	private int warnings() {
		NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
		int n = 0;
		for (android.app.Notification x : Shadows.shadowOf(nm).getAllNotifications())
			if (String.valueOf(x.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)).contains("–")) n++;
		nm.cancelAll();
		return n;
	}

	private void select(Cities.City c) {
		Fetcher.prefs(app).edit().putString("city", c.key()).apply();
		Notifier.check(app, c);
	}

	@Test
	public void once() throws Exception {
		Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS");
		app = Robolectric.buildActivity(Activity.class).setup().get();
		long now = System.currentTimeMillis(), from = now - now % 3600000L;
		FileOutputStream o = new FileOutputStream(new File(app.getFilesDir(), "warn.xml"));
		o.write(("<feed><entry><cap:areaDesc>Toscana</cap:areaDesc><cap:onset>" + at(from) + "</cap:onset><cap:expires>" + at(from + 86400000L)
				+ "</cap:expires><title>Yellow Wind Warning issued for Italy - Toscana</title></entry></feed>").getBytes("UTF-8"));
		o.close();
		Fetcher.prefs(app).edit().putBoolean("notify", true).apply();
		select(new Cities.City("it", "Toscana", "Pisa", 43.7095, 10.3983, "Toscana/Pisa"));
		int first = warnings();
		select(new Cities.City("it", "Toscana", "Pisa", 43.7221, 10.3967, "Toscana/Pisa"));
		int moved = warnings();
		System.out.println("CHECK first " + first + " · after the point moved " + moved);
		if (first != 1 || moved != 0) throw new AssertionError("first " + first + ", moved " + moved);
	}
}
