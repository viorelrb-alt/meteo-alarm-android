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
 * v3.012: the parcel on the map (Fermier 3.0: outline and split, one Save), the Terrain layer, the scale and the
 * zoom limit, in both farmer modes. -Dts -Ddark -Dout [-Dsmall | -Dtablet] [-Dlang=de]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class PlotShotTest {
	private int pw = 1152, ph = 2400, lw = 2410, lh = 1017;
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
		shot(name);
		List<ScrollView> l = new ArrayList<ScrollView>();
		all(top(), ScrollView.class, l);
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

	private MapView map() throws Exception {
		return (MapView) field("map");
	}

	private PlotPage plot() throws Exception {
		return (PlotPage) field("plot");
	}

	/** The tiles come on their threads: a little time, then the page is drawn again. */
	private void tiles() throws Exception {
		for (int i = 0; i < 12; i++) {
			CropShotTest.shot(root(), land ? lw : pw, land ? lh : ph, dark, out + "-tmp.png");
			Thread.sleep(350);
			ShadowLooper.idleMainLooper();
		}
		new java.io.File(out + "-tmp.png").delete();
	}

	private void pic(String name) throws Exception {
		tiles();
		ShadowLooper.idleMainLooper();
		shot(name);
	}

	private void touch(MapView m, int action, float x, float y) {
		android.view.MotionEvent e = android.view.MotionEvent.obtain(0, 0, action, x, y, 0);
		m.onTouchEvent(e);
		e.recycle();
	}

	private void drag(MapView m, float x0, float y0, float x1, float y1) {
		touch(m, android.view.MotionEvent.ACTION_DOWN, x0, y0);
		for (int i = 1; i <= 5; i++) touch(m, android.view.MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / 5, y0 + (y1 - y0) * i / 5);
		touch(m, android.view.MotionEvent.ACTION_UP, x1, y1);
		ShadowLooper.idleMainLooper();
	}

	private View described(View in, String what) {
		if (in.getContentDescription() != null && in.getContentDescription().toString().startsWith(what)) return in;
		if (in instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) in).getChildCount(); i++) {
			View v = described(((ViewGroup) in).getChildAt(i), what);
			if (v != null) return v;
		}
		return null;
	}

	private ScaleBar scale() throws Exception {
		List<ScaleBar> l = new ArrayList<ScaleBar>();
		all(root(), ScaleBar.class, l);
		check(l.size() == 1, "one scale " + l.size());
		return l.get(0);
	}

	private Parcels.Parcel parcel(Activity app, long id, String name) {
		Parcels.Parcel p = new Parcels.Parcel();
		p.id = id;
		p.name = name;
		p.lat = 44.20074756;
		p.lon = 27.31088452;
		p.crop = "barley";
		p.sow = "2026-10-01";
		p.ctype = Agro.WINTER;
		p.corners = new double[] { 44.20166515618656, 27.310181902152436, 44.19970243511938, 27.31475800532192, 44.19933098833901, 27.314486632654507, 44.19921055116899, 27.314209118597148,
				44.201262124023835, 27.309571985365295 };
		Parcels.put(app, p);
		CropStore.state(app, p);
		return p;
	}

	private static ParcelData3.Terrain fake(Parcels.Parcel p) {
		ParcelData3.Terrain t = new ParcelData3.Terrain();
		t.w = 30;
		t.h = 24;
		double mx = -90, mn = 180, ml = 180;
		for (int i = 0; i < p.corners.length / 2; i++) {
			mx = Math.max(mx, p.corners[2 * i]);
			mn = Math.min(mn, p.corners[2 * i]);
			ml = Math.min(ml, p.corners[2 * i + 1]);
		}
		t.dLat = (mx - mn) / 16;
		t.dLon = t.dLat * 1.4;
		t.lat0 = mx + 4 * t.dLat;
		t.lon0 = ml - 4 * t.dLon;
		t.cellM = 27;
		t.tiles = 4;
		t.bytes = 180000;
		t.at = System.currentTimeMillis();
		t.z = new float[t.w * t.h];
		t.low = new boolean[t.w * t.h];
		t.inside = new boolean[t.w * t.h];
		// v3.011: the hollow lies INSIDE the parcel (cells of the polygon), the same code as the real download decides the rest
		double[] c = p.corners;
		try {
			Method ip = ParcelData3.Terrain.class.getDeclaredMethod("inPoly", double[].class, double.class, double.class);
			ip.setAccessible(true);
			int sx = 0, sy = 0, n = 0;
			for (int y = 0; y < t.h; y++)
				for (int x = 0; x < t.w; x++) {
					double la = t.lat0 - (y + 0.5) * t.dLat, lo = t.lon0 + (x + 0.5) * t.dLon;
					t.inside[y * t.w + x] = (Boolean) ip.invoke(null, c, la, lo);
					if (t.inside[y * t.w + x]) {
						sx += x;
						sy += y;
						n++;
					}
				}
			int cx = n > 0 ? sx / n : 0, cy = n > 0 ? sy / n : 0;
			for (int y = 0; y < t.h; y++)
				for (int x = 0; x < t.w; x++) {
					float z = 40f + x * 0.12f + y * 0.05f;
					if (Math.abs(x - cx) <= 1 && Math.abs(y - cy) <= 1) z -= 2f;
					t.z[y * t.w + x] = z;
				}
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		t.analyse();
		return t;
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
		Fetcher.prefs(app).edit().putBoolean("dark", dark).putBoolean("farmer", true).putString("lang", lang).putInt("mapStyle", 1).commit();
		Lang.apply(app);
		TerrainLayer.auto = false;
		Demo3.set(app, true);
		for (Parcels.Parcel p : Parcels.all(app)) {
			Fetcher.write(app, Parcels.dataFile(p.id), TodayShotTest.weatherJson());
			Fetcher.prefs(app).edit().putLong("pf_" + p.id, System.currentTimeMillis()).commit();
		}
		Parcels.Parcel p3 = Parcels.get(app, 880002);
		Fetcher.write(app, ParcelData3.Terrain.file(880002), fake(p3).text());

		// --- the Parcels map: scale, Terrain off and on, the box, the bubble
		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		Method sl = FarmActivity.class.getDeclaredMethod("showList");
		sl.setAccessible(true);
		sl.invoke(a);
		pic("1-map");
		MapView lm = map();
		for (int i = 0; i < 12; i++) lm.zoomBy(1);
		check(lm.zoom() == 18, "zoom stops at 18: " + lm.zoom());
		check(scale().getContentDescription().toString().contains("1 cm"), "scale said " + scale().getContentDescription());
		scale().performClick();
		ShadowLooper.idleMainLooper();
		pic("2-zoom18-bubble");
		scale().performClick();
		Parcels.Parcel two = Parcels.get(a, 880002);
		lm.fitCorners(two.corners, two.lat, two.lon);
		View open = described(root(), Tr.t("Show the map's buttons", "Arată butoanele hărții"));
		check(open != null, "layer box");
		click(open);
		pic("3-box-open");
		View ground = described(root(), Tr.t("Terrain", "Terenul") + ",");
		check(ground != null, "terrain row");
		click(ground);
		check(TerrainLayer.on(a), "terrain on");
		for (int i = 0; i < 4; i++) ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS);
		pic("4-map-terrain");
		// v3.013: "Coordinates" asks for a chosen parcel; the card only shows it; then the button opens the corners
		java.lang.reflect.Field fo = FarmActivity.class.getDeclaredField("overlay");
		fo.setAccessible(true);
		Method fp = FarmActivity.class.getDeclaredMethod("focusParcel", long.class);
		fp.setAccessible(true);
		fp.invoke(a, 880002L);
		ShadowLooper.idleMainLooper();
		check(fo.get(a) == null && map().focused() == 880002L, "a chosen card opens no window");
		pic("4b-card");
		tap(Tr.t("Coordinates", "Coordonate"));
		check(fo.get(a) != null, "Coordinates opens the corners");
		pic("4c-coordinates");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		scale().performClick();
		ShadowLooper.idleMainLooper();
		pic("4d-bubble-terrain");
		scale().performClick();
		turn(true);
		sl.invoke(a);
		map().fitCorners(two.corners, two.lat, two.lon);
		pic("5-map-terrain-l");
		View o2 = described(root(), Tr.t("Show the map's buttons", "Arată butoanele hărții"));
		click(o2);
		pic("5b-box-l");
		turn(false);

		// --- Fermier 3.0: the pencil opens the map
		Method ed = FarmActivity.class.getDeclaredMethod("edit", Parcels.Parcel.class);
		ed.setAccessible(true);
		ed.invoke(a, Parcels.get(a, 880002));
		ShadowLooper.idleMainLooper();
		check(plot() != null && field("screen").equals("plot"), "the pencil opens the map");
		pic("6-outline");
		double[] before = Parcels.get(a, 880002).corners.clone();
		MapView pm = map();
		float[] c0 = pm.pixelOf(before[0], before[1]);
		drag(pm, c0[0], c0[1], c0[0] - 40, c0[1] - 40);
		check(plot().working().corners[0] != before[0], "corner moved");
		check(Parcels.get(a, 880002).corners[0] == before[0], "not saved yet");
		pm = map();
		float[] q0 = pm.pixelOf(plot().working().corners[0], plot().working().corners[1]), q1 = pm.pixelOf(plot().working().corners[2], plot().working().corners[3]);
		touch(pm, android.view.MotionEvent.ACTION_DOWN, (q0[0] + q1[0]) / 2, (q0[1] + q1[1]) / 2);
		touch(pm, android.view.MotionEvent.ACTION_UP, (q0[0] + q1[0]) / 2, (q0[1] + q1[1]) / 2);
		ShadowLooper.idleMainLooper();
		check(plot().working().corners.length == 10, "a corner added by + : " + plot().working().corners.length / 2);
		pic("7-outline-5");
		click(described(root(), Tr.t("One step back", "Înapoi un pas")));
		check(plot().working().corners.length == 8, "undo");
		click(described(root(), Tr.t("One step back", "Înapoi un pas")));
		check(plot().working().corners[0] == before[0], "undo twice");

		tap(Tr.t("Coordinates", "Coordonate"));
		pic("8-coordinates");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();

		tap(Tr.t("Split", "Împarte"));
		pic("9-split-none");
		pm = map();
		double[] cn = plot().working().corners;
		double[] mid = Crops.centre(cn);
		float[] mp = pm.pixelOf(mid[0], mid[1]);
		float[] a0 = pm.pixelOf(cn[0], cn[1]), a1 = pm.pixelOf(cn[2], cn[3]);
		float half = Math.abs(a1[0] - a0[0]) / 2 + 30;
		drag(pm, mp[0] - half * 0.6f, mp[1] - 20, mp[0] + half * 0.6f, mp[1] + 10);
		check(plot().st.cuts.size() == 1 && plot().st.subs.size() == 2, "a line drawn: " + plot().st.subs.size());
		pic("10-split-drawn");
		tap(Tr.t("2 equal parts", "2 părți egale"));
		List<double[]> pcs = Crops.pieces(plot().working().corners, plot().st.cuts);
		check(pcs.size() == 2, "two parts");
		double h0 = Crops.hectares(pcs.get(0)), h1 = Crops.hectares(pcs.get(1));
		check(Math.abs(h0 - h1) / (h0 + h1) < 0.02, "equal parts " + h0 + " " + h1);
		pic("11-split-equal");
		tap("■ B");
		pic("12-crop-sheet");
		tap(Agro.crop("maize").name());
		check(plot().st.subs.get(1).crop.equals("maize"), "crop chosen");
		tap(Tr.t("+ Second line", "+ A doua linie"));
		check(plot().st.subs.size() >= 3, "second line " + plot().st.subs.size());
		pic("13-split-two-lines");
		tap(Tr.t("− Second line", "− A doua linie"));
		turn(true);
		pic("14-split-l");
		tap(Tr.t("Outline", "Contur"));
		pic("15-outline-l");
		turn(false);
		pic("16-outline-rotated-back");
		check(plot().st.subs.size() == 2, "kept after turning");
		tap(Tr.t("Name and crop", "Nume și cultură"));
		ShadowLooper.idleMainLooper();
		check(field("screen").equals("pedit"), "form");
		pic("17-form");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		check(field("screen").equals("plot") && plot().st.subs.size() == 2, "back to the map with the work kept");
		tap("✓ " + Tr.t("Save", "Salvează"));
		check(Crops.pieces(Parcels.get(a, 880002).corners, CropStore.state(a, Parcels.get(a, 880002)).cuts).size() == 2, "saved split");
		check(CropStore.state(a, Parcels.get(a, 880002)).subs.get(1).crop.equals("maize"), "saved crop");

		// --- help on the plot page
		ed.invoke(a, Parcels.get(a, 880002));
		Method hm = FarmActivity.class.getDeclaredMethod("help", int.class);
		hm.setAccessible(true);
		hm.invoke(a, 0);
		ShadowLooper.idleMainLooper();
		pic("18-help");
		a.onBackPressed();
		a.onBackPressed();
		ShadowLooper.idleMainLooper();

		// --- the terrain warning's details
		ed.invoke(a, Parcels.get(a, 880002));
		tiles();
		List<TerrainLayer.Item> items = TerrainLayer.items(a, java.util.Collections.singletonList(Parcels.get(a, 880002)));
		check(!items.isEmpty() && !items.get(0).zones.isEmpty(), "a lower place");
		Method td = FarmActivity.class.getDeclaredMethod("terrainDetails", TerrainLayer.Item.class);
		td.setAccessible(true);
		td.invoke(a, items.get(0));
		pic("19-lower-place");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		ctl.pause().stop().destroy();

		// --- Fermier 2.0: the real parcel, its map with Terrain, its page's Terrain window
		Demo3.set(app, false);
		Parcels.Parcel real = parcel(app, 7, "Parc de pe lac");
		Fetcher.write(app, Parcels.dataFile(7), TodayShotTest.weatherJson());
		Fetcher.prefs(app).edit().putLong("pf_7", System.currentTimeMillis()).commit();
		TerrainLayer.auto = true;
		ParcelData3.Terrain.compute(app, real, null);
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		sl.invoke(a);
		map().fitCorners(real.corners, real.lat, real.lon, 100, 400, 100, 700);
		pic("20-f2-map-terrain");
		ctl.pause().stop().destroy();
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", 7L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		pic("21-f2-page");
		tap(Tr.t("Terrain", "Terenul"));
		end("22-f2-terrain");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		tap(Tr.t("On the map", "Pe hartă"));
		ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
		check(field("screen").equals("list") && map().focused() == 7L, "On the map: the parcel on the map");
		pic("23-f2-on-map");
		turn(true);
		sl.invoke(a);
		fp.invoke(a, 7L);
		ShadowLooper.idleMainLooper();
		pic("24-f2-map-l");
		turn(false);
		ctl.pause().stop().destroy();
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "map").putExtra("id", 7L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		pic("25-f2-edit");
		turn(true);
		pic("26-f2-edit-l");
		System.out.println("DBG ok");
	}
}
