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
 * v2.363: a crop lost, whole or a part: the button on the crop's card, its sheet, "Sow again?", the crop list and the
 * sowing date after it, the history, the seasons, the comparison, the PDF and the full export. -Dts -Ddark -Dout
 * [-Dsmall | -Dtablet] [-Dlang=de]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class F3ShotTest {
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

	private static String today() {
		return String.format(Locale.US, "%tF", new java.util.Date());
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}

	private static Crops.Ev e(String kind, String where, String date, String... kv) {
		Crops.Ev e = CropStore.ev(kind, where);
		e.date = date;
		for (int i = 0; i < kv.length; i += 2) e.put(kv[i], kv[i + 1]);
		return e;
	}

	private static void logic() {
		List<Crops.Ev> evs = new ArrayList<Crops.Ev>();
		evs.add(e(Crops.LOST, "", "2025-05-01", "crop", "rapeseed", "sow", "2024-09-10", "pct", "30", "cause", "hail"));
		evs.add(e(Crops.LOST, "", "2025-09-28", "crop", "rapeseed", "sow", "2025-09-01", "pct", "100", "cause", "drought"));
		evs.add(0, e(Crops.HARVEST, "", "2025-07-01", "crop", "rapeseed", "sow", "2024-09-10", "tha", "3"));
		java.util.Collections.swap(evs, 0, 1);
		List<Crops.Season> s = Crops.seasons(evs, null);
		check(s.size() == 2 && s.get(0).lost && s.get(0).losses.size() == 1, "the whole loss is a season of its own " + s.size());
		check(!s.get(1).lost && s.get(1).losses.size() == 1 && s.get(1).losses.get(0).get("cause").equals("hail"), "the part loss goes with its harvest");
		List<FullExport.Table> t = FullExport.tables("P", evs, null, null);
		String all = "";
		for (FullExport.Table x : t) all += new String(FullExport.csv(x), java.nio.charset.StandardCharsets.UTF_8);
		check(all.contains(Tr.ro() ? "secetă" : "drought") && all.contains("2025-09-28"), "export");
	}

	private Parcels.Parcel parcel(Activity app, long id, String name, String crop, String sow) {
		Parcels.Parcel p = new Parcels.Parcel();
		p.id = id;
		p.name = name;
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = crop;
		p.sow = sow;
		p.ctype = Agro.crop(crop).type;
		p.corners = new double[] { 44.200, 27.300, 44.200, 27.304, 44.2025, 27.304, 44.2025, 27.300 };
		Parcels.put(app, p);
		CropStore.state(app, p);
		return p;
	}

	private CropUi ui() throws Exception {
		Method m = FarmActivity.class.getDeclaredMethod("crops");
		m.setAccessible(true);
		return (CropUi) m.invoke(a);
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

	private void close() throws Exception {
		Method m = CropUi.class.getDeclaredMethod("closeSheet");
		m.setAccessible(true);
		m.invoke(ui());
		ShadowLooper.idleMainLooper();
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/f3/s");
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
		Fetcher.prefs(app).edit().putBoolean("dark", dark).putBoolean("farmer", true).putString("lang", lang).commit();
		Lang.apply(app);
		// the farmer's own parcel, to be hidden
		parcel(app, 7, "Parcela mea", "wheat", Agro.plus(today(), -60));
		check(Parcels.all(app).size() == 1, "one real parcel");
		check(Demo3.on(app) == false, "off at the start");
		TerrainLayer.auto = false;
		Demo3.set(app, true);
		check(Demo3.on(app), "on");
		check(Parcels.all(app).size() == 5, "five examples " + Parcels.all(app).size());
		check(Parcels.real(app).size() == 1 && Parcels.real(app).get(0).id == 7, "the real one is untouched");
		Demo3.reset(app);
		check(Parcels.all(app).size() == 5, "five examples after reset");
		for (Parcels.Parcel p : Parcels.all(app)) {
			Fetcher.write(app, Parcels.dataFile(p.id), TodayShotTest.weatherJson());
			Fetcher.prefs(app).edit().putLong("pf_" + p.id, System.currentTimeMillis()).commit();
		}
		Parcels.Parcel p3 = Parcels.get(app, 880003);
		Fetcher.write(app, ParcelData3.Terrain.file(880003), fake(p3).text());

		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		end("1-list");
		Method hm = FarmActivity.class.getDeclaredMethod("help", int.class);
		hm.setAccessible(true);
		hm.invoke(a, 0);
		ShadowLooper.idleMainLooper();
		shot("1h-help");
		turn(true);
		shot("1h-help-l");
		turn(false);
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		tap(Tr.t("Trial log", "Jurnal de probă"));
		end("2-diary");
		turn(true);
		end("3-diary-l");
		turn(false);
		close();

		ctl.pause().stop().destroy();
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", 880003L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		end("4-page");
		hm.invoke(a, 0);
		ShadowLooper.idleMainLooper();
		shot("4h-tour");
		tap(Tr.t("Next", "Înainte") + " ›");
		shot("4h-tour-f3");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		tap(Tr.t("Parcel data", "Datele parcelei"));
		end("5-data");
		turn(true);
		end("6-data-l");
		turn(false);
		close();
		tap(Tr.t("Terrain", "Terenul"));
		end("7-terrain");
		turn(true);
		end("8-terrain-l");
		turn(false);
		close();

		ctl.pause().stop().destroy();
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", 880004L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		tap(Tr.t("Terrain", "Terenul"));
		Dialog d = ShadowDialog.getLatestDialog();
		check(d != null && d.isShowing(), "download question");
		CropShotTest.shot(d.getWindow().getDecorView(), pw, ph, dark, out + "-10-ask.png");
		Demo3.set(app, false);
		check(Parcels.all(app).size() == 1 && Parcels.all(app).get(0).id == 7, "the real parcel is back");
		System.out.println("DBG ok");
	}
}
