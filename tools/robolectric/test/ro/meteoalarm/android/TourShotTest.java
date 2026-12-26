package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Intent;
import android.content.res.AssetManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v2.350: the "Today" line on a parcel's page, in its states (crop, no crop, pre-harvest interval, split parcel with
 * different intervals, no weather), upright, sideways and turned back. -Dts -Ddark -Dout [-Dtablet=true | -Dsmall=true]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class TourShotTest {
	/** A54 in dp at xxhdpi (384 × 800 upright; sideways without the status bar and the camera's side). */
	private int pw = 1152, ph = 2400, lw = 2410, lh = 1017;
	private Activity a;
	private boolean dark;
	private String out;

	private void size(boolean land) {
		int w = land ? lw : pw, h = land ? lh : ph;
		RuntimeEnvironment.setQualifiers("ro-rRO-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
	}

	private void turn(boolean land) {
		size(land);
		a.onConfigurationChanged(a.getResources().getConfiguration());
		ShadowLooper.idleMainLooper();
	}

	private FrameLayout root() throws Exception {
		Field f = FarmActivity.class.getDeclaredField("root");
		f.setAccessible(true);
		return (FrameLayout) f.get(a);
	}

	private void shot(boolean land, String name) throws Exception {
		CropShotTest.shot(root(), land ? lw : pw, land ? lh : ph, dark, out + "-" + name + ".png");
	}

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	private View described(String d) throws Exception {
		List<View> l = new ArrayList<View>();
		all(root(), View.class, l);
		for (View v : l) if (d.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription())) return v;
		throw new AssertionError("no view " + d);
	}

	private void tap(String text) throws Exception {
		List<TextView> l = new ArrayList<TextView>();
		all(root(), TextView.class, l);
		for (TextView t : l) if (t.getText().toString().startsWith(text)) {
			View v = t;
			while (v != null && !v.hasOnClickListeners()) v = (View) v.getParent();
			v.performClick();
			ShadowLooper.idleMainLooper();
			return;
		}
		throw new AssertionError("no text " + text);
	}

	private List<EditText> fields() throws Exception {
		List<EditText> l = new ArrayList<EditText>();
		View top = root().getChildAt(root().getChildCount() - 1);
		all(top, EditText.class, l);
		return l;
	}

	private void scroll(int y) throws Exception {
		List<ScrollView> l = new ArrayList<ScrollView>();
		all(root(), ScrollView.class, l);
		for (ScrollView s : l) s.scrollTo(0, y);
	}

	/** A made-up Open-Meteo answer: windy except 06–10, mild and wet at night, evaporation above the rain. */
	private static String weather() {
		String today = String.format(Locale.US, "%tF", new java.util.Date());
		String[] keys = { "temperature_2m", "relative_humidity_2m", "precipitation_probability", "precipitation", "wind_speed_10m", "wind_gusts_10m", "soil_temperature_0cm" };
		StringBuilder t = new StringBuilder(), dt = new StringBuilder(), rain = new StringBuilder(), et = new StringBuilder(), hi = new StringBuilder(), lo = new StringBuilder();
		StringBuilder[] v = new StringBuilder[keys.length];
		for (int k = 0; k < keys.length; k++) v[k] = new StringBuilder();
		for (int d = -40; d <= 8; d++) {
			String day = Agro.plus(today, d), c = d > -40 ? "," : "";
			dt.append(c).append('"').append(day).append('"');
			rain.append(c).append(d % 6 == 0 ? 4 : 0);
			et.append(c).append("2.6");
			hi.append(c).append(21);
			lo.append(c).append(12);
			for (int h = 0; h < 24; h++) {
				t.append(t.length() > 0 ? "," : "").append(String.format(Locale.US, "\"%sT%02d:00\"", day, h));
				boolean night = h < 5 || h >= 19, calm = h >= 6 && h < 10;
				double[] x = { night ? 14 : 18, night ? 95 : 65, 5, 0, calm ? 7 : 24, calm ? 12 : 40, 14 };
				for (int k = 0; k < keys.length; k++) v[k].append(v[k].length() > 0 ? "," : "").append(x[k]);
			}
		}
		StringBuilder j = new StringBuilder("{\"hourly\":{\"time\":[" + t + "]");
		for (int k = 0; k < keys.length; k++) j.append(",\"").append(keys[k]).append("\":[").append(v[k]).append("]");
		j.append("},\"daily\":{\"time\":[" + dt + "],\"temperature_2m_max\":[" + hi + "],\"temperature_2m_min\":[" + lo + "],\"precipitation_sum\":[" + rain
				+ "],\"et0_fao_evapotranspiration\":[" + et + "]}}");
		return j.toString();
	}

	private static String now() {
		return String.format(Locale.US, "%tF", new java.util.Date());
	}

	private void setup(Activity app, boolean withParcel) throws Exception {
		Agro.Crop c = Agro.crop("wheat");
		if (!withParcel) return;
		Parcels.Parcel p = new Parcels.Parcel();
		p.id = 7;
		p.name = "Parcela 7";
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = "wheat";
		p.sow = Agro.plus(now(), -80);
		p.ctype = c.type;
		Parcels.put(app, p);
		Fetcher.write(app, Parcels.dataFile(7), TodayShotTest.weatherJson());
		Fetcher.prefs(app).edit().putLong("pf_7", System.currentTimeMillis()).commit();
	}

	private boolean tapNext() throws Exception {
		List<TextView> l = new ArrayList<TextView>();
		all(root(), TextView.class, l);
		for (TextView t : l) {
			String s = t.getText().toString();
			if (s.startsWith("Înainte") || s.equals("Gata")) {
				boolean last = s.equals("Gata");
				View v = t;
				while (v != null && !v.hasOnClickListeners()) v = (View) v.getParent();
				v.performClick();
				ShadowLooper.idleMainLooper();
				ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
				return !last;
			}
		}
		throw new AssertionError("no Next/Done button");
	}

	private void walk(String name, int max) throws Exception {
		for (int i = 0; i < max; i++) {
			ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
			shot(land, name + "-" + (i < 10 ? "0" : "") + i);
			if (!tapNext()) {
				System.out.println(name + ": done after " + (i + 1) + " steps");
				return;
			}
		}
		throw new AssertionError(name + ": the tour does not end");
	}

	private boolean land;

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		land = Boolean.getBoolean("land");
		out = System.getProperty("out", "/tmp/tour");
		if (Boolean.getBoolean("small")) {
			pw = 1080;
			ph = 1848;
			lw = 1920;
			lh = 1008;
		}
		RuntimeEnvironment.setQualifiers("ro-rRO-port-xxhdpi");
		java.util.Locale.setDefault(new java.util.Locale("ro", "RO"));
		Activity app = Robolectric.buildActivity(Activity.class).setup().get();
		TextSize.set(app, Float.parseFloat(System.getProperty("ts", "1")), false);
		boolean with = Boolean.getBoolean("parcel");
		setup(app, with);
		Fetcher.prefs(app).edit().putBoolean("dark", dark).commit();
		String mode = System.getProperty("mode", "").length() > 0 ? System.getProperty("mode") : with ? "stats" : "demo";
		Intent in = new Intent().putExtra("dark", dark);
		if (mode.equals("stats")) in.putExtra("open", "stats").putExtra("id", 7L);
		else if (mode.equals("demo")) in.putExtra("tour", true);
		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, in);
		a = ctl.get();
		size(land);
		ctl.setup();
		ShadowLooper.idleMainLooper();
		ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
		if (!mode.equals("demo")) {
			List<View> vs = new ArrayList<View>();
			all(a.getWindow().getDecorView(), View.class, vs);
			View b = null;
			for (View v : vs) if ("Ajutor pentru acest ecran".contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription()) && v.getVisibility() == View.VISIBLE) b = v;
			if (b == null) throw new AssertionError("no (?) button on " + mode);
			shot(land, "0-before");
			b.performClick();
			ShadowLooper.idleMainLooper();
			ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
		}
		walk(mode, 16);
		System.out.println("OK tour");
	}
}
