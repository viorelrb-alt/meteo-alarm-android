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

/** v2.359: the variety's maturity on the parcel's edit page: drawn, chosen, turned, saved. -Dts -Ddark -Dout [-Dtablet | -Dsmall] */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class MaturityShotTest {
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

	/** An Open-Meteo answer made up for the drawing: 100 days back, 8 ahead. */
	private static String weather() {
		String today = String.format(Locale.US, "%tF", new java.util.Date());
		StringBuilder t = new StringBuilder(), v = new StringBuilder(), dt = new StringBuilder(), dv = new StringBuilder();
		for (int d = -100; d <= 8; d++) {
			String day = Agro.plus(today, d);
			dt.append(dt.length() > 0 ? "," : "").append('"').append(day).append('"');
			dv.append(dv.length() > 0 ? "," : "").append(d % 6 == 0 ? 4 : 0);
			for (int h = 0; h < 24; h++) {
				t.append(t.length() > 0 ? "," : "").append(String.format(Locale.US, "\"%sT%02d:00\"", day, h));
				v.append(v.length() > 0 ? "," : "").append(6 + h % 7);
			}
		}
		String a = "[" + v + "]", b = "[" + dv + "]";
		StringBuilder j = new StringBuilder("{\"current\":{\"temperature_2m\":6,\"relative_humidity_2m\":80,\"precipitation\":0,\"wind_speed_10m\":9,\"weather_code\":3},\"hourly\":{\"time\":[" + t + "]");
		for (String k : new String[] { "temperature_2m", "relative_humidity_2m", "precipitation_probability", "wind_speed_10m", "wind_gusts_10m", "soil_temperature_0cm" })
			j.append(",\"").append(k).append("\":").append(a);
		j.append("},\"daily\":{\"time\":[" + dt + "]");
		for (String k : new String[] { "temperature_2m_max", "temperature_2m_min", "precipitation_sum", "wind_speed_10m_max" }) j.append(",\"").append(k).append("\":").append(b);
		return j.append("}}").toString();
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/turn");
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
		Parcels.Parcel p = new Parcels.Parcel();
		p.id = 7;
		p.name = "Parcela 4";
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = "wheat";
		p.sow = Agro.plus(String.format(Locale.US, "%tF", new java.util.Date()), -80);
		p.ctype = Agro.crop("wheat").type;
		Parcels.put(app, p);
		Fetcher.write(app, Parcels.dataFile(7), weather());
		Fetcher.prefs(app).edit().putLong("pf_7", System.currentTimeMillis()).putBoolean("dark", dark).commit();
		CropStore.state(app, p);
		CropStore.used(app, "Fungicid X");
		CropShotTest.ev(app, 7, Crops.TREAT, "", Agro.plus(String.format(Locale.US, "%tF", new java.util.Date()), -2), "product", "Fungicid X", "type", "fungicide", "phi", "14");

		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class,
				new Intent().putExtra("open", "stats").putExtra("id", 7L).putExtra("dark", dark));
		a = ctl.get();
		size(false);
		ctl.setup();
		ShadowLooper.idleMainLooper();
		shot(false, "1-parcel-mid");
		Method ed = FarmActivity.class.getDeclaredMethod("showEdit", Parcels.Parcel.class);
		ed.setAccessible(true);
		ed.invoke(a, Parcels.get(a, 7));
		ShadowLooper.idleMainLooper();
		to("MATURITATE");
		shot(false, "2-edit-p");
		tap("Tardivă");
		to("MATURITATE");
		shot(false, "3-edit-late-p");
		turn(true);
		to("MATURITATE");
		shot(true, "4-edit-late-l");
		turn(false);
		tap("✓ Salvează");
		if (CropStore.state(a, Parcels.get(a, 7)).subs.get(0).mat != 2) throw new AssertionError("maturity not saved");
		ed.invoke(a, Parcels.get(a, 7));
		ShadowLooper.idleMainLooper();
		tap("Timpurie");
		tap("✓ Salvează");
		if (CropStore.state(a, Parcels.get(a, 7)).subs.get(0).mat != 0) throw new AssertionError("early not saved");
		Method st = FarmActivity.class.getDeclaredMethod("showStats", long.class);
		st.setAccessible(true);
		st.invoke(a, 7L);
		ShadowLooper.idleMainLooper();
		scroll(0);
		shot(false, "5-parcel-early");
		System.out.println("OK maturity saved");
	}

	/** Scrolls the page so that the text TEXT is near the top. */
	private void to(String text) throws Exception {
		CropShotTest.shot(root(), a.getResources().getDisplayMetrics().widthPixels, a.getResources().getDisplayMetrics().heightPixels, dark, out + "-scroll.png");
		List<TextView> l = new ArrayList<TextView>();
		all(root(), TextView.class, l);
		for (TextView t : l) if (t.getText().toString().equals(text)) {
			android.graphics.Rect r = new android.graphics.Rect(0, 0, 1, 1);
			View v = t;
			while (v.getParent() != null && !(v.getParent() instanceof ScrollView)) {
				r.offset(v.getLeft(), v.getTop());
				v = (View) v.getParent();
			}
			((ScrollView) v.getParent()).scrollTo(0, Math.max(0, r.top - a.getResources().getDisplayMetrics().heightPixels / 5));
			return;
		}
		throw new AssertionError("no text " + text);
	}

	private void same(View sheet, EditText e, String what) throws Exception {
		if (sheet.getParent() != root()) throw new AssertionError(what + ": the window closed");
		if (root().getChildAt(root().getChildCount() - 1) != sheet) throw new AssertionError(what + ": the window is not on top");
		if (e.getText().length() == 0) throw new AssertionError(what + ": the text was lost");
	}
}
