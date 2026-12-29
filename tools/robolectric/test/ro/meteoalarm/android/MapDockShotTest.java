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
 * v2.348: the real FarmActivity: a parcel's whole Statistics page, its windows, and the phone turned while a window is
 * open (the window and what was written must stay). -Dts -Ddark -Dout [-Dtablet=true | -Dsmall=true]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class MapDockShotTest {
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

	private TextView chip(String name) throws Exception {
		List<TextView> l = new ArrayList<TextView>();
		all(root(), TextView.class, l);
		for (TextView t : l) if (t.getText().toString().equals(name) && t.hasOnClickListeners()) return t;
		throw new AssertionError("no chip " + name);
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/dock");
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
		int n = Boolean.getBoolean("one") ? 1 : Boolean.getBoolean("none") ? 0 : 4;
		String[] names = { "Parcela 1 la sosea", "Parcela 2", "Dealul mare", "Livada de la moara" };
		for (int i = 0; i < n; i++) {
			Parcels.Parcel p = new Parcels.Parcel();
			p.id = 11 + i;
			p.name = names[i];
			p.lat = 44.2 + i * 0.004;
			p.lon = 27.3 + i * 0.006;
			p.crop = "wheat";
			p.ctype = Agro.crop("wheat").type;
			p.sow = Agro.plus(String.format(Locale.US, "%tF", new java.util.Date()), -80);
			double w = 0.0012 + 0.0004 * i, h = 0.0008 + 0.0003 * (i % 2);
			p.corners = new double[] { p.lat - h, p.lon - w, p.lat - h, p.lon + w, p.lat + h, p.lon + w * 0.8, p.lat + h, p.lon - w };
			Parcels.put(app, p);
		}
		Fetcher.prefs(app).edit().putBoolean("dark", dark).commit();
		if (System.getProperty("last") != null) Fetcher.prefs(app).edit().putLong("farm_last_parcel", 11 + Integer.parseInt(System.getProperty("last"))).commit(); // v3.028: the parcel opened last
		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		size(false);
		ctl.setup();
		ShadowLooper.idleMainLooper();
		shot(false, "01-list-p");
		if (n == 0) return;
		if (Boolean.getBoolean("cases")) {
			cases(app);
			return;
		}
		tap("Vezi parcelele pe hartă");
		ShadowLooper.idleMainLooper();
		shot(false, "02-map-p");
		turn(true);
		ShadowLooper.idleMainLooper();
		shot(true, "03-map-l");
		if (n < 2) return;
		// the last chip (at the right): the card goes to the right; a chip at the left: the card goes to the left
		chip(names[3]).performClick();
		ShadowLooper.idleMainLooper();
		shot(true, "04-card-last-l");
		chip(names[0]).performClick();
		ShadowLooper.idleMainLooper();
		shot(true, "05-card-first-l");
		turn(false);
		shot(false, "06-card-turned-p");
		turn(true);
		shot(true, "07-card-turned-back-l");
	}

	private Object field(String name) throws Exception {
		Field f = FarmActivity.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(a);
	}

	private Object call(String name, Class<?>[] types, Object... args) throws Exception {
		Method m = FarmActivity.class.getDeclaredMethod(name, types);
		m.setAccessible(true);
		return m.invoke(a, args);
	}

	private void fresh(Activity app) throws Exception {
		ActivityController<FarmActivity> c = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = c.get();
		size(false);
		c.setup();
		ShadowLooper.idleMainLooper();
	}

	private long last(Activity app) {
		return Fetcher.prefs(app).getLong("farm_last_parcel", -1);
	}

	private void fix(double la, double lo) throws Exception {
		android.location.Location l = new android.location.Location("gps");
		l.setLatitude(la);
		l.setLongitude(lo);
		l.setAccuracy(10);
		l.setTime(System.currentTimeMillis());
		call("found", new Class<?>[] { android.location.Location.class, boolean.class, boolean.class }, l, false, false);
		ShadowLooper.idleMainLooper();
	}

	/** v3.028.01: the cases of the map's entry. */
	private void cases(Activity app) throws Exception {
		// 1: a parcel opened from the list is the last one
		Fetcher.prefs(app).edit().remove("farm_last_parcel").commit();
		fresh(app);
		call("showStats", new Class<?>[] { long.class }, 12L);
		ShadowLooper.idleMainLooper();
		if (last(app) != 12) throw new AssertionError("1: last parcel " + last(app));
		fresh(app);
		tap("Vezi parcelele pe hartă");
		ShadowLooper.idleMainLooper();
		if ((Long) field("listPick") != 12L) throw new AssertionError("1: map entered on " + field("listPick"));
		MapView mv = (MapView) field("listMap");
		if (mv.zoom() < 15) throw new AssertionError("1: zoom " + mv.zoom());
		shot(false, "c1-entry-on-last");
		System.out.println("CASE 1 OK (zoom " + mv.zoom() + ")");
		// 2: a turn before the position answers, then the position answers
		turn(true);
		double z0 = ((MapView) field("listMap")).zoom();
		fix(44.2, 27.3);
		MapView m2 = (MapView) field("listMap");
		if (m2.zoom() < 15 || Math.abs(m2.zoom() - z0) > 0.5) throw new AssertionError("2a: zoom " + z0 + " -> " + m2.zoom());
		shot(true, "c2a-turned-then-fix");
		Fetcher.prefs(app).edit().remove("farm_last_parcel").commit();
		fresh(app);
		tap("Vezi parcelele pe hartă");
		turn(true);
		fix(44.25, 27.35);
		MapView m3 = (MapView) field("listMap");
		if (m3.zoom() < 17.9 || Math.abs(m3.lat() - 44.25) > 0.001) throw new AssertionError("2b: zoom " + m3.zoom() + " at " + m3.lat());
		shot(true, "c2b-position-turned-then-fix");
		System.out.println("CASE 2 OK (parcel: zoom stays; position: zoom " + m3.zoom() + ")");
		// 3: the card the tutorial opens is not remembered
		Fetcher.prefs(app).edit().putLong("farm_last_parcel", 13).commit();
		fresh(app);
		tap("Vezi parcelele pe hartă");
		call("tourOpen", new Class<?>[] { long.class }, 11L);
		ShadowLooper.idleMainLooper();
		if (last(app) != 13) throw new AssertionError("3: last parcel " + last(app));
		System.out.println("CASE 3 OK");
	}
}
