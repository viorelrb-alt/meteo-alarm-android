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
public class TodayShotTest {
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
	static String weatherJson() {
		return weather();
	}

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

	private List<TextView> today() throws Exception {
		List<TextView> l = new ArrayList<TextView>(), o = new ArrayList<TextView>();
		all(root(), TextView.class, l);
		for (TextView t : l) if (t.getText().toString().startsWith("Azi:")) o.add(t);
		return o;
	}

	/** Draws the page and then the line in the middle of the screen; fails when the line is cut or missing. */
	private void line(boolean land, String name, int lines) throws Exception {
		scroll(0);
		shot(land, name);
		List<TextView> l = today();
		if (l.size() != lines) throw new AssertionError(name + ": " + l.size() + " lines, not " + lines);
		for (TextView t : l) {
			System.out.println(name + " | " + t.getText() + " | rows " + t.getLineCount() + " " + t.getWidth() + "x" + t.getHeight());
			if (t.getLayout().getHeight() > t.getHeight() - t.getPaddingTop() - t.getPaddingBottom() || t.getLayout().getEllipsisCount(t.getLineCount() - 1) > 0)
				throw new AssertionError(name + ": the line is cut");
		}
		View p = l.get(0);
		int y = 0;
		while (p != null && !(p.getParent() instanceof ScrollView)) {
			y += p.getTop();
			p = (View) p.getParent();
		}
		scroll(Math.max(0, y - (land ? 250 : 700)));
		shot(land, name);
	}

	private static String now() {
		return String.format(Locale.US, "%tF", new java.util.Date());
	}

	private Parcels.Parcel parcel(Activity app, long id, String crop, int sown) {
		Parcels.Parcel p = new Parcels.Parcel();
		p.id = id;
		p.name = "Parcela " + id;
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = crop;
		if (crop.length() > 0) {
			p.sow = Agro.plus(now(), sown);
			p.ctype = Agro.crop(crop).type;
		}
		Parcels.put(app, p);
		return p;
	}

	private void page(long id) throws Exception {
		Method st = FarmActivity.class.getDeclaredMethod("showStats", long.class);
		st.setAccessible(true);
		st.invoke(a, id);
		ShadowLooper.idleMainLooper();
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/today");
		if (Boolean.getBoolean("tablet")) {
			pw = 2400;
			ph = 3780;
			lw = 3840;
			lh = 2250;
		}
		RuntimeEnvironment.setQualifiers("ro-rRO-port-xxhdpi");
		java.util.Locale.setDefault(new java.util.Locale("ro", "RO"));
		if (Boolean.getBoolean("small")) {
			pw = 1080;
			ph = 1848;
			lw = 1920;
			lh = 1008;
		}
		Activity app = Robolectric.buildActivity(Activity.class).setup().get();
		TextSize.set(app, Float.parseFloat(System.getProperty("ts", "1")), false);
		parcel(app, 7, "wheat", -80);
		parcel(app, 8, "", 0);
		Parcels.Parcel split = parcel(app, 9, "maize", -40);
		parcel(app, 10, "vine", -40);
		for (long id : new long[] { 7, 8, 9 }) {
			Fetcher.write(app, Parcels.dataFile(id), weather());
			Fetcher.prefs(app).edit().putLong("pf_" + id, System.currentTimeMillis()).commit();
		}
		Fetcher.prefs(app).edit().putBoolean("dark", dark).commit();
		Crops.State st = CropStore.state(app, split);
		Crops.Sub one = st.subs.get(0);
		one.pct = 50;
		Crops.Sub two = new Crops.Sub();
		two.pct = 50;
		two.sow = one.sow;
		two.code = 'B';
		two.crop = "sunflower";
		two.ctype = Agro.crop("sunflower").type;
		st.subs.add(two);
		CropStore.save(app, split, st);
		CropShotTest.ev(app, 7, Crops.TREAT, "", Agro.plus(now(), -2), "product", "Fungicid X", "type", "fungicide", "phi", "14");
		CropShotTest.ev(app, 9, Crops.TREAT, "B", Agro.plus(now(), -1), "product", "Fungicid X", "type", "fungicide", "phi", "21");

		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class,
				new Intent().putExtra("open", "stats").putExtra("id", 7L).putExtra("dark", dark));
		a = ctl.get();
		size(false);
		ctl.setup();
		ShadowLooper.idleMainLooper();
		line(false, "1-grau-p", 1);
		turn(true);
		line(true, "1-grau-l", 1);
		turn(false);
		line(false, "1-grau-p2", 1);
		page(8);
		line(false, "2-fara-cultura-p", 1);
		turn(true);
		line(true, "2-fara-cultura-l", 1);
		turn(false);
		page(9);
		line(false, "3-impartita-p", 2);
		turn(true);
		line(true, "3-impartita-l", 2);
		turn(false);
		// the same intervals on both: one line for the parcel
		CropShotTest.ev(app, 9, Crops.TREAT, "A", Agro.plus(now(), -1), "product", "Fungicid X", "type", "fungicide", "phi", "21");
		page(9);
		line(false, "4-impartita-un-rand-p", 1);
		turn(true);
		line(true, "4-impartita-un-rand-l", 1);
		turn(false);
		page(10);
		line(false, "5-fara-date-p", 1);
		System.out.println("OK today line");
	}
}
