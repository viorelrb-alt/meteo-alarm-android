package ro.meteoalarm.android;

import android.app.Application;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.res.AssetManager;
import android.location.Location;
import android.location.LocationManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import ro.meteoalarm.android.core.Area;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Json;
import ro.meteoalarm.android.core.Warnings;

/**
 * v3.026.01: a widget that follows the position takes Slobozia Nouă, though the boundary kept for Slobozia holds it;
 * a point in Slobozia near its edge stays Slobozia. Run: run-village.sh. Not part of the app.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class VillageFollowTest {
	private static String after(Context app, double lat, double lon) {
		Location l = new Location(LocationManager.GPS_PROVIDER);
		l.setLatitude(lat);
		l.setLongitude(lon);
		l.setTime(System.currentTimeMillis());
		Shadows.shadowOf((LocationManager) app.getSystemService(Context.LOCATION_SERVICE)).setLastKnownLocation(LocationManager.GPS_PROVIDER, l);
		Widget.prefs(app).edit().putString(Follow.KEY, new Cities.City("Ialomița", "Slobozia", 44.5636, 27.3618).key()).commit();
		Follow.refresh(app, "proba");
		return Cities.City.fromKey(Widget.prefs(app).getString(Follow.KEY, "")).name;
	}

	@Test
	public void run() throws Exception {
		Application app = RuntimeEnvironment.getApplication();
		Method add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		add.setAccessible(true);
		add.invoke(app.getAssets(), System.getProperty("apk"));
		Shadows.shadowOf(app).grantPermissions("android.permission.ACCESS_FINE_LOCATION");
		Object shadow = Shadows.shadowOf(AppWidgetManager.getInstance(app));
		Method bind = shadow.getClass().getDeclaredMethod("bindAppWidgetIdIfAllowed", int.class, ComponentName.class);
		bind.setAccessible(true);
		bind.invoke(shadow, 7, new ComponentName(app, Widget.KINDS[0]));
		if (!Follow.any(app)) throw new AssertionError("no widget in the test");
		// A boundary of Slobozia that holds Slobozia Nouă, as the municipality's does.
		File dir = new File(app.getFilesDir(), "areas");
		dir.mkdirs();
		Area a = Area.fromGeoJson(Json.obj(Json.parse("{\"g\":{\"type\":\"Polygon\",\"coordinates\":[[[27.30,44.52],[27.45,44.52],[27.45,44.63],[27.30,44.63],[27.30,44.52]]]}}"), "g"));
		FileOutputStream o = new FileOutputStream(new File(dir, Warnings.fold("ro_Ialomița_Slobozia").replaceAll("[^a-z0-9]+", "_") + ".txt"));
		o.write(a.save().getBytes("UTF-8"));
		o.close();
		Map<String, Object[]> cases = new LinkedHashMap<String, Object[]>();
		cases.put("in Slobozia Noua", new Object[] { 44.6010, 27.3909, "Slobozia Nouă" });
		cases.put("Slobozia centre", new Object[] { 44.5636, 27.3618, "Slobozia" });
		cases.put("between them, nearer the town", new Object[] { 44.5760, 27.3720, "Slobozia" });
		for (Map.Entry<String, Object[]> c : cases.entrySet()) {
			String got = after(app, (Double) c.getValue()[0], (Double) c.getValue()[1]);
			System.out.println("CHECK " + c.getKey() + ": " + got);
			if (!got.equals(c.getValue()[2])) throw new AssertionError(c.getKey() + ": " + got);
		}
	}
}
