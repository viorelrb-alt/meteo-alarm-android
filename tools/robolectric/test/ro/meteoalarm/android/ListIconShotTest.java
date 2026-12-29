package ro.meteoalarm.android;

import android.app.Activity;
import android.app.Dialog;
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
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.FullExport;
import ro.meteoalarm.android.core.Tr;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v3.012: the Parcels list with long names, many crops, weather codes (nothing cut).
 * Same switches as PlotShotTest.
 */
/**
 * v3.012: the parcel on the map (Fermier 3.0: outline and split, one Save), the Terrain layer, the scale and the
 * zoom limit, in both farmer modes. -Dts -Ddark -Dout [-Dsmall | -Dtablet] [-Dlang=de]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class ListIconShotTest {
	private int pw = 1152, ph = 2400, lw = Integer.getInteger("lw", 2410), lh = Integer.getInteger("lh", 1017);
	private Activity a;
	private boolean dark, land;
	private String out, lang;

	private void size() {
		int w = land ? lw : pw, h = land ? lh : ph;
		RuntimeEnvironment.setQualifiers((lang.equals("ro") ? "ro-rRO-" : lang + "-") + "w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
	}

	private void turn(boolean l) {
		land = l;
		size();
		try {
			root().setPadding(l ? Integer.getInteger("cutl", 0) : 0, 0, l ? Integer.getInteger("cutr", 0) : 0, 0);
		} catch (Exception e) {
			throw new AssertionError(e);
		}
		a.onConfigurationChanged(a.getResources().getConfiguration());
		ShadowLooper.idleMainLooper();
	}

	private FrameLayout root() throws Exception {
		Field f = FarmActivity.class.getDeclaredField("root");
		f.setAccessible(true);
		return (FrameLayout) f.get(a);
	}

	private void shot(String name) throws Exception {
		CropShotTest.shot(root(), land ? lw : pw, land ? lh : ph, dark, out + "-" + name + ".png");
	}

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	private View top() throws Exception {
		return root().getChildAt(root().getChildCount() - 1);
	}

	private static TextView find(View in, String text) {
		List<TextView> l = new ArrayList<TextView>();
		all(in, TextView.class, l);
		for (TextView t : l) if (t.getText().toString().equals(text)) return t;
		for (TextView t : l) if (t.getText().toString().startsWith(text)) return t;
		return null;
	}

	private static void click(View v) {
		while (v != null && !v.hasOnClickListeners()) v = (View) v.getParent();
		v.performClick();
		ShadowLooper.idleMainLooper();
	}

	private void tap(String text) throws Exception {
		TextView t = find(top(), text);
		if (t == null) t = find(root(), text);
		if (t == null) throw new AssertionError("no text " + text);
		click(t);
	}

	/** The sheet or page scrolled to its end, shot, then left there. */
	private void end(String name) throws Exception {
		List<ScrollView> l = new ArrayList<ScrollView>();
		all(top(), ScrollView.class, l);
		for (ScrollView s : l) s.scrollTo(0, Integer.getInteger("scroll", 0));
		shot(name);
		for (ScrollView s : l) s.scrollTo(0, 100000);
		shot(name + "-end");
		for (ScrollView s : l) s.scrollTo(0, 0);
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}

	private Object field(String name) throws Exception {
		Field f = FarmActivity.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(a);
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/plot/s");
		lang = System.getProperty("lang", "ro");
		if (Boolean.getBoolean("tablet")) {
			pw = 2400;
			ph = 3780;
			lw = 3840;
			lh = 2250;
		}
		if (Boolean.getBoolean("small")) {
			pw = 1080;
			ph = 1848;
			lw = 1920;
			lh = 1008;
		}
		RuntimeEnvironment.setQualifiers("ro-rRO-port-xxhdpi");
		Locale.setDefault(new Locale("ro", "RO"));
		Activity app = Robolectric.buildActivity(Activity.class).setup().get();
		TextSize.set(app, Float.parseFloat(System.getProperty("ts", "1")), false);
		Fetcher.prefs(app).edit().putBoolean("dark", dark).putBoolean("farmer", true).putString("lang", lang).putInt("mapStyle", 1).putBoolean("plist_map_min", Boolean.getBoolean("fold")).commit();
		Lang.apply(app);
		TerrainLayer.auto = false;
		boolean empty = Boolean.getBoolean("empty");
		Demo3.set(app, !empty);
		if (!empty) for (Parcels.Parcel p : Parcels.all(app)) {
			Fetcher.write(app, Parcels.dataFile(p.id), TodayShotTest.weatherJson());
			Fetcher.prefs(app).edit().putLong("pf_" + p.id, System.currentTimeMillis()).commit();
		}
		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		if (empty) {
			end("1-port");
			turn(true);
			end("2-land");
			return;
		}
		hard("1-port");
		turn(true);
		hard("2-land");
		whole();
		turn(false);
	}

	/** v3.026.01: sideways, no card past the edges of the room it stands in, and the map card drawn to its bottom. */
	private void whole() throws Exception {
		List<View> all = new ArrayList<View>();
		all(root(), View.class, all);
		for (View v : all) {
			String n = v.getClass().getName();
			if (n.endsWith("ParcelList$Row") || n.endsWith("ParcelMapCard$Rounded")) {
				int[] at = new int[2];
				v.getLocationInWindow(at);
				System.out.println("CARD x=" + at[0] + ".." + (at[0] + v.getWidth()) + " h=" + v.getHeight());
				check(at[0] >= Integer.getInteger("cutl", 0) && at[0] + v.getWidth() <= lw - Integer.getInteger("cutr", 0), "card cut at the edge " + at[0] + ".." + (at[0] + v.getWidth()));
			}
			if (n.endsWith("ParcelMapCard$Terrain")) check(v.getHeight() == ((View) v.getParent()).getHeight(), "white under the drawing: " + v.getHeight() + " of " + ((View) v.getParent()).getHeight());
		}
	}

	private void hard(String name) throws Exception {
		List<View> all = new ArrayList<View>();
		all(root(), View.class, all);
		List<View> rows = new ArrayList<View>();
		for (View v : all) if (v.getClass().getName().endsWith("ParcelList$Row")) rows.add(v);
		if (rows.size() < 5) throw new AssertionError("rows " + rows.size());
		String[][] t = { { "-12°", "Nu stropi", "" }, { "18°", "Bun", "" }, { "5°", "Atenție", "COD PORTOCALIU · VÂNT PUTERNIC" }, { "5°", "Nu stropi", "COD GALBEN · CEAȚĂ DENSĂ ȘI POLEI, VIZIBILITATE REDUSĂ" }, { "5°", "Nu stropi", "" } };
		for (int i = 0; i < 5; i++) {
			Field f = rows.get(i).getClass().getDeclaredField("o");
			f.setAccessible(true);
			ParcelList.Look o = (ParcelList.Look) f.get(rows.get(i));
			o.temp = t[i][0];
			o.verdict = t[i][1];
			o.warn = t[i][2];
			o.level = i == 2 ? 2 : 1;
			o.good = i == 1;
			o.tl = i == 1 ? 0 : i == 2 ? 1 : 2;
			if (i == 4) o.hasCrop = false;
			if (i == 2) {
				o.line2 = "51,45 ha · 3 subparcele";
				o.crops.clear();
				o.cols.clear();
				for (String s : new String[] { "A Porumb pentru boabe", "B Floarea-soarelui", "C Grâu de toamnă" }) {
					o.crops.add(s);
					o.cols.add(0xFFE3C35A);
				}
				o.due = 0;
			}
			int[] yel = { 0xFFE3C35A }, tri = { 0xFFD9B44A, 0xFFF0B429, 0xFF9DB35C };
			float[][] sh = null;
			if (i == 0) { sh = new float[][] { { 0, 20, 40, 0, 100, 12, 90, 55, 15, 60 } }; o.shapeCols = yel; }
			if (i == 1) { sh = new float[][] { { 0, 0, 180, 8, 180, 30, 0, 22 } }; o.shapeCols = yel; }
			if (i == 2) {
				sh = new float[][] { { 0, 0, 45, 0, 42, 28, 40, 60, 0, 60 }, { 45, 0, 100, 0, 100, 28, 42, 28 }, { 42, 28, 100, 28, 100, 60, 40, 60 } };
				o.shapeCols = tri;
				o.cols.clear();
				for (int q : tri) o.cols.add(q);
			}
			o.shape = sh;
			rows.get(i).requestLayout();
			rows.get(i).invalidate();
		}
		ShadowLooper.idleMainLooper();
		end(name);
	}
}
