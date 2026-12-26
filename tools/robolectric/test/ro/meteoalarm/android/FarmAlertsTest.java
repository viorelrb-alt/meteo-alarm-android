package ro.meteoalarm.android;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.res.AssetManager;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** v2.358 (farmer plan, phase 7): when the two parcel alerts are sent and when not. -Dapk */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class FarmAlertsTest {
	private Activity app;
	private String today;

	private static Calendar at(int hour) {
		Calendar c = Calendar.getInstance();
		c.set(Calendar.HOUR_OF_DAY, hour);
		return c;
	}

	private List<String> sent() {
		NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
		List<String> l = new ArrayList<String>();
		for (Notification n : Shadows.shadowOf(nm).getAllNotifications())
			l.add(n.extras.getCharSequence(Notification.EXTRA_TITLE) + " — " + n.extras.getCharSequence(Notification.EXTRA_TEXT));
		return l;
	}

	private void clear() {
		((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).cancelAll();
	}

	private void expect(String name, int n) {
		List<String> l = sent();
		System.out.println("DBG " + name + " | " + l);
		if (l.size() != n) throw new AssertionError(name + ": " + l.size() + " notices, not " + n + " " + l);
		clear();
	}

	/** Hourly: the same temperature and humidity everywhere. */
	private static String weather(double temp, double hum) {
		String today = String.format(Locale.US, "%tF", new java.util.Date());
		String[] keys = { "temperature_2m", "relative_humidity_2m", "precipitation_probability", "precipitation", "wind_speed_10m", "wind_gusts_10m", "soil_temperature_0cm" };
		double[] x = { temp, hum, 5, 0, 8, 12, 14 };
		StringBuilder t = new StringBuilder(), dt = new StringBuilder(), z = new StringBuilder();
		StringBuilder[] v = new StringBuilder[keys.length];
		for (int k = 0; k < keys.length; k++) v[k] = new StringBuilder();
		for (int d = -3; d <= 4; d++) {
			String day = Agro.plus(today, d), c = d > -3 ? "," : "";
			dt.append(c).append('"').append(day).append('"');
			z.append(c).append(1);
			for (int h = 0; h < 24; h++) {
				t.append(t.length() > 0 ? "," : "").append(String.format(Locale.US, "\"%sT%02d:00\"", day, h));
				for (int k = 0; k < keys.length; k++) v[k].append(v[k].length() > 0 ? "," : "").append(x[k]);
			}
		}
		StringBuilder j = new StringBuilder("{\"hourly\":{\"time\":[" + t + "]");
		for (int k = 0; k < keys.length; k++) j.append(",\"").append(keys[k]).append("\":[").append(v[k]).append("]");
		j.append("},\"daily\":{\"time\":[" + dt + "],\"temperature_2m_max\":[" + z + "],\"temperature_2m_min\":[" + z + "],\"precipitation_sum\":[" + z + "],\"et0_fao_evapotranspiration\":[" + z + "]}}");
		return j.toString();
	}

	private Parcels.Parcel parcel(long id, String crop) {
		Parcels.Parcel p = new Parcels.Parcel();
		p.id = id;
		p.name = "Ogor " + id;
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = crop;
		if (crop.length() > 0) {
			p.sow = Agro.plus(today, -40);
			p.ctype = Agro.crop(crop).type;
		}
		Parcels.put(app, p);
		return p;
	}

	private void treat(long id, String where, int daysAgo, int phi) {
		CropShotTest.ev(app, id, Crops.TREAT, where, Agro.plus(today, -daysAgo), "product", "X", "type", "fungicide", "phi", String.valueOf(phi));
	}

	private void data(long id, double temp, double hum) {
		Fetcher.write(app, Parcels.dataFile(id), weather(temp, hum));
		Fetcher.prefs(app).edit().putLong("pf_" + id, System.currentTimeMillis()).commit();
	}

	private void set(String key, boolean on) {
		Fetcher.prefs(app).edit().putBoolean(key, on).commit();
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		Locale.setDefault(new Locale("ro", "RO"));
		RuntimeEnvironment.setQualifiers("ro-rRO-port-xxhdpi");
		today = String.format(Locale.US, "%tF", new java.util.Date());
		app = Robolectric.buildActivity(Activity.class).setup().get();
		Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS");
		Fetcher.prefs(app).edit().putString("lang", "ro").putBoolean("farmer", true).commit();

		parcel(1, "wheat"); // the interval ends tomorrow, disease weather
		treat(1, "", 13, 14);
		data(1, 18, 97);
		parcel(2, "maize"); // ends in 5 days, dry weather
		treat(2, "", 2, 7);
		data(2, 25, 40);
		parcel(3, ""); // no crop
		treat(3, "", 7, 7);
		data(3, 18, 97);

		FarmAlerts.run(app, at(10), false);
		expect("1 switches off", 0);
		set(FarmAlerts.PHI, true);
		FarmAlerts.run(app, at(23), false);
		expect("2 night 23:00", 0);
		FarmAlerts.run(app, at(5), false);
		expect("3 night 05:00", 0);
		Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions("android.permission.POST_NOTIFICATIONS");
		FarmAlerts.run(app, at(10), false);
		expect("4 notifications not allowed", 0);
		Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS");
		FarmAlerts.run(app, at(10), false);
		expect("5 interval ends tomorrow (only parcel 1)", 1);
		FarmAlerts.run(app, at(10), false);
		expect("6 second check", 0);

		set(FarmAlerts.PHI, false);
		set(FarmAlerts.DISEASE, true);
		FarmAlerts.run(app, at(10), false);
		expect("7 disease (only parcel 1)", 1);
		FarmAlerts.run(app, at(11), false);
		expect("8 disease again the same day", 0);
		Fetcher.prefs(app).edit().remove("nFarmDis-1").putLong("pf_1", System.currentTimeMillis() - 7 * 3600000L).commit();
		FarmAlerts.run(app, at(10), false);
		expect("9 old weather", 0);
		app.deleteFile(Parcels.dataFile(1));
		FarmAlerts.run(app, at(10), false);
		expect("10 no weather", 0);

		set(FarmAlerts.DISEASE, false);
		set(FarmAlerts.PHI, true);
		Parcels.Parcel split = parcel(4, "maize");
		Crops.State st = CropStore.state(app, split);
		Crops.Sub one = st.subs.get(0);
		Crops.Sub two = new Crops.Sub();
		two.code = 'B';
		two.crop = "sunflower";
		two.ctype = Agro.crop("sunflower").type;
		two.sow = one.sow;
		st.subs.add(two);
		CropStore.save(app, split, st);
		treat(4, "A", 7, 7); // ends today
		treat(4, "B", 6, 7); // ends tomorrow
		FarmAlerts.run(app, at(10), false);
		expect("11 split parcel, two dates", 2);
		set("farmer", false);
		Fetcher.prefs(app).edit().remove("nFarmPhi-1-" + Agro.plus(today, 1)).commit();
		FarmAlerts.run(app, at(10), false);
		expect("12 farmer mode off", 0);
		set("farmer", true);
		Parcels.delete(app, 1);
		FarmAlerts.run(app, at(10), false);
		expect("13 deleted parcel", 0);
		System.out.println("OK farm alerts");
	}
}
