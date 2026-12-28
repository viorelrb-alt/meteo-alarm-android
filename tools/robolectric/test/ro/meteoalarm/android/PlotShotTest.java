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
		if (Boolean.getBoolean("fit")) {
			// every language: the texts are measured, not drawn
			View r = root();
			int w = land ? lw : pw, h = land ? lh : ph;
			for (int k = 0; k < 2; k++) {
				r.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
				r.layout(0, 0, w, h);
				ShadowLooper.idleMainLooper();
			}
			fit(r, name);
			return;
		}
		CropShotTest.shot(root(), land ? lw : pw, land ? lh : ph, dark, out + "-" + name + ".png");
	}

	/** A text that is cut, broken inside a word, or a short label on two lines. */
	private void fit(View v, String screen) {
		if (v.getVisibility() != View.VISIBLE) return;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) fit(((ViewGroup) v).getChildAt(i), screen);
		if (!(v instanceof TextView)) return;
		TextView t = (TextView) v;
		String x = t.getText().toString();
		android.text.Layout l = t.getLayout();
		if (x.length() == 0 || l == null) return;
		String kind = null;
		int lines = l.getLineCount();
		for (int i = 0; i < lines; i++) {
			if (l.getEllipsisCount(i) > 0) kind = "ELLIPSIS";
			int e = l.getLineEnd(i);
			if (i < lines - 1 && e > 0 && e < x.length() && " \n-/\u00B7\u2009\u2013".indexOf(x.charAt(e - 1)) < 0 && !Character.isWhitespace(x.charAt(e))) kind = "BROKEN";
		}
		if (kind == null && lines > 1 && x.length() <= 45 && x.indexOf('.') < 0 && x.indexOf('\n') < 0) kind = "WRAP";
		int in = t.getWidth() - t.getTotalPaddingLeft() - t.getTotalPaddingRight();
		if (kind == null && lines == 1 && !(t instanceof android.widget.EditText) && l.getLineWidth(0) > in + 3) kind = "CUT";
		if (kind == null && t.getHeight() > 0 && l.getHeight() > t.getHeight() + 3) kind = "CUTV";
		if (kind != null) System.out.println("FIT|" + lang + "|" + screen + "|" + kind + "|" + x.replace('\n', ' '));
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
		if (Boolean.getBoolean("fit")) return;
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

	private void fix(android.location.LocationManager lm, double la, double lo, float acc) {
		android.location.Location l = new android.location.Location(android.location.LocationManager.GPS_PROVIDER);
		l.setLatitude(la);
		l.setLongitude(lo);
		l.setAccuracy(acc);
		l.setTime(System.currentTimeMillis());
		l.setElapsedRealtimeNanos(android.os.SystemClock.elapsedRealtimeNanos());
		org.robolectric.Shadows.shadowOf(lm).simulateLocation(l);
		ShadowLooper.idleMainLooper();
	}

	private void type(int field, String text) throws Exception {
		List<EditText> l = new ArrayList<EditText>();
		all(top(), EditText.class, l);
		l.get(field).requestFocus();
		l.get(field).setText(text);
		ShadowLooper.idleMainLooper();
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
		check(scale().getContentDescription().toString().matches("(?s).*\\b1 .*"), "scale said " + scale().getContentDescription());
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
		// v3.021: "Coordinates" is in the chosen card only, and opens a window of its own
		Method fp = FarmActivity.class.getDeclaredMethod("focusParcel", long.class);
		fp.setAccessible(true);
		Method oc = FarmActivity.class.getDeclaredMethod("openCard", long.class);
		oc.setAccessible(true);
		check(find(root(), Tr.t("Coordinates", "Coordonate")) == null, "no Coordinates without a chosen card");
		oc.invoke(a, 880002L);
		ShadowLooper.idleMainLooper();
		pic("4b-card");
		tap(Tr.t("Coordinates", "Coordonate"));
		check(field("coords") != null, "Coordinates opens its window");
		shot("4c-coordinates");
		Method help0 = FarmActivity.class.getDeclaredMethod("help", int.class);
		help0.setAccessible(true);
		for (int i = 0; i < 3; i++) {
			// v3.021: the (?) of the coordinates window
			help0.invoke(a, i);
			ShadowLooper.idleMainLooper();
			shot("4c-help" + i);
			a.onBackPressed();
			ShadowLooper.idleMainLooper();
		}
		check(field("coords") != null, "the help leaves the window open");
		tap(Tr.t("Coordinate system", "Sistem de coordonate"));
		shot("4c2-systems");
		tap(Tr.t("GPS: decimal degrees", "GPS: grade zecimale"));
		shot("4c3-degrees");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		check(field("coords") == null, "back closes the window");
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
		shot("8-coordinates");
		tap("\u270E " + Tr.t("Edit", "Editează"));
		end("8b-edit");
		List<EditText> in = new ArrayList<EditText>();
		all(top(), EditText.class, in);
		check(in.size() == 8, "4 points in fields " + in.size());
		String x = in.get(0).getText().toString(), y = in.get(1).getText().toString();
		in.get(0).setText(y);
		in.get(1).setText(x);
		ShadowLooper.idleMainLooper();
		shot("8c-swapped");
		in.get(0).setText(x);
		in.get(1).setText(y);
		a.onBackPressed();
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		check(field("coords") == null && field("screen").equals("plot"), "back to the outline");

		// --- "Point here" with a pretended GPS
		org.robolectric.Shadows.shadowOf((android.app.Application) RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION);
		android.location.LocationManager lman = (android.location.LocationManager) a.getSystemService(android.content.Context.LOCATION_SERVICE);
		org.robolectric.Shadows.shadowOf(lman).setProviderEnabled(android.location.LocationManager.GPS_PROVIDER, true);
		click(described(root(), Tr.t("Precise location (GPS)", "Localizare precisă (GPS)")));
		double[] cn = plot().working().corners;
		fix(lman, cn[0] - 0.0002, cn[1] + 0.0002, 5);
		shot("8d-gps");
		int had = cn.length;
		tap("\u2316 " + Tr.t("Point here", "Punct aici"));
		check(plot().working().corners.length == had + 2, "a corner from the GPS");
		shot("8e-gps-put");
		fix(lman, cn[0], cn[1], 35);
		shot("8f-gps-weak");
		tap("\u21B6 " + Tr.t("Undo", "Anulează"));
		check(plot().working().corners.length == had, "undo of the GPS corner");

		// --- the split window
		double total = Crops.hectares(plot().working().corners);
		tap(Tr.t("Split", "Împarte"));
		check(field("split") != null, "the split window");
		shot("9-split-none");
		tap("4");
		String three = SplitWindow.num(total * 0.3);
		type(0, three);
		shot("10-split-one");
		type(1, SplitWindow.num(total * 0.8));
		shot("11-split-over");
		type(1, SplitWindow.num(total * 0.7));
		shot("11b-split-used-up");
		type(1, three);
		type(2, SplitWindow.num(total * 0.2));
		end("12-split-four");
		tap("\u270E " + Tr.t("change", "schimbă"));
		tap(Tr.t("Widthwise", "Pe lățime"));
		shot("12b-widthwise");
		tap("2");
		type(0, SplitWindow.num(total * 0.4));
		end("13-split-two");
		tap(Tr.t("Choose the crop", "Alege cultura"));
		shot("13b-crop-sheet");
		tap(Agro.crop("maize").name());
		TextView next = null;
		List<TextView> tv = new ArrayList<TextView>();
		all(top(), TextView.class, tv);
		int chips = 0;
		for (TextView t : tv) if (t.getText().toString().equals(Tr.t("Choose the crop", "Alege cultura")) && ++chips == 1) next = t;
		check(next != null, "next crop chip");
		click(next);
		tap(Agro.crop("barley").name());
		end("13c-crops");
		Method help1 = FarmActivity.class.getDeclaredMethod("help", int.class);
		help1.setAccessible(true);
		for (int i = 0; i < 3; i++) {
			help1.invoke(a, i);
			ShadowLooper.idleMainLooper();
			shot("13d-help" + i);
			a.onBackPressed();
			ShadowLooper.idleMainLooper();
		}
		tap("\u2316 " + Tr.t("points", "puncte"));
		end("14-part-fields");
		tap("\u2316 " + Tr.t("Coordinates", "Coordonate"));
		View sketch = described(top(), Tr.t("Sketch of the parcel with its parts", "Schița parcelei cu părțile ei"));
		check(sketch != null && sketch.getWidth() > 0, "the sketch");
		shot("15-part");
		tap("+ " + Tr.t("Point", "Punct"));
		shot("15b-part-point");
		fix(lman, cn[0] - 0.0004, cn[1] + 0.0004, 4);
		tap("\u2316 " + Tr.t("Point here", "Punct aici"));
		fix(lman, cn[0] - 0.0004, cn[1] + 0.0004, 4);
		end("15c-part-gps");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		shot("16-after-part");
		turn(true);
		end("16b-split-l");
		turn(false);
		check(field("split") != null, "kept after turning");
		if (find(top(), "\u2713 " + Tr.t("Save", "Salvează")).isEnabled()) {
			tap("\u2713 " + Tr.t("Save", "Salvează"));
		} else throw new AssertionError("Save is off");
		Crops.State got = CropStore.state(a, Parcels.get(a, 880002));
		check(got.subs.size() == 2 && got.polys.size() == 2, "saved split " + got.subs.size() + " " + got.polys.size());
		check(got.subs.get(0).next.equals("maize") && got.subs.get(1).crop.equals("barley"), "saved crops " + got.subs.get(0).next + " " + got.subs.get(1).crop);
		ed.invoke(a, Parcels.get(a, 880002));
		tiles();
		tap(Tr.t("Split", "Împarte"));
		end("17-parts");
		tap("\uD83D\uDDD1 " + Tr.t("delete", "șterge"));
		Dialog d = ShadowDialog.getLatestDialog();
		check(d != null && d.isShowing(), "asks before deleting");
		CropShotTest.shot((FrameLayout) ((ViewGroup) d.findViewById(android.R.id.content)).getChildAt(0), pw, ph, dark, out + "-17b-ask.png");
		click(find(d.getWindow().getDecorView(), Tr.t("Delete", "Șterge")));
		end("17c-freed");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		shot("17d-one-left");
		tap(Tr.t("Split again", "Împarte din nou"));
		shot("17e-again");
		a.onBackPressed();
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		check(field("split") == null, "window closed");
		turn(true);
		pic("15-outline-l");
		turn(false);
		pic("16-outline-rotated-back");
		tap(Tr.t("Name and crop", "Nume și cultură"));
		ShadowLooper.idleMainLooper();
		check(field("screen").equals("pedit"), "form");
		pic("17-form");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		check(field("screen").equals("plot"), "back to the map with the work kept");
		tap("\u2713 " + Tr.t("Save", "Salvează"));
		check(CropStore.state(a, Parcels.get(a, 880002)).polys.size() == 2, "parts kept by the outline's save");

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
