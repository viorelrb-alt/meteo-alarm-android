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
 * v3.020: Fermier 3.0 faza 2: Azi, Jurnal, Producție, Istoric: the button on the crop's card, its sheet, "Sow again?", the crop list and the
 * sowing date after it, the history, the seasons, the comparison, the PDF and the full export. -Dts -Ddark -Dout
 * [-Dsmall | -Dtablet] [-Dlang=de]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class F3PageShotTest {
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
		for (TextView t : l) if (t.getText().toString().contains(text)) return t;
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

	private void open(long id, int tab) throws Exception {
		Method m = FarmActivity.class.getDeclaredMethod("showFarm3", long.class, int.class);
		m.setAccessible(true);
		m.invoke(a, id, tab);
		ShadowLooper.idleMainLooper();
	}

	private void both(String name) throws Exception {
		end(name);
		turn(true);
		end(name + "-l");
		turn(false);
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/f3p/s");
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
		TerrainLayer.auto = false;
		Demo3.set(app, true);
		Demo3.reset(app);
		for (Parcels.Parcel p : Parcels.all(app)) {
			Fetcher.write(app, Parcels.dataFile(p.id), TodayShotTest.weatherJson());
			Fetcher.prefs(app).edit().putLong("pf_" + p.id, System.currentTimeMillis()).commit();
		}
		// a ripe crop, a crop to sow, products used before
		Parcels.Parcel a1 = Parcels.get(app, 880001), a2 = Parcels.get(app, 880002);
		Crops.State st = CropStore.state(app, a1);
		Crops.Ev t1 = e(Crops.TREAT, "", Agro.plus(today(), -9), "product", "Amistar Xtra", "dose", "0.8", "unit", "l/ha", "subst", "azoxistrobin");
		CropStore.add(app, a1.id, t1);
		CropStore.used(app, "Amistar Xtra");
		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		shot("0-start");
		// from the list: a parcel opens the new page
		List<View> rows = new ArrayList<View>();
		all(root(), View.class, rows);
		View row = null;
		for (View v : rows) if (v.getClass().getSimpleName().equals("Row") && row == null) row = v;
		check(row != null, "a parcel card in the list");
		click(row);
		check("farm3".equals(screenOf()), "the list opens the Fermier 3.0 page: " + screenOf());
		both("1-azi");
		tap(Tr.t("Journal", "Jurnal"));
		both("2-jurnal");
		tap(Tr.t("Production", "Producție"));
		both("3-productie");
		tap(Tr.t("History", "Istoric"));
		both("4-istoric");
		tap(Tr.t("Today", "Azi"));
		tap(Tr.t("Note", "Notează"));
		shot("5-noteaza");
		turn(true);
		shot("5-noteaza-l");
		turn(false);
		tap(Tr.t("Sprayed", "Stropit"));
		shot("6-stropit");
		turn(true);
		shot("6-stropit-l");
		turn(false);
		int before = CropStore.events(app, Parcels.get(app, curId()).id).size();
		tap(Tr.t("Save", "Salvează"));
		check(CropStore.events(app, curId()).size() == before + 1, "one record written by spraying");
		shot("7-dupa-salvare");
		// Undo takes the spraying back
		tap(Tr.t("Undo", "Anulează"));
		check(CropStore.events(app, curId()).size() == before, "undo removed the record");
		// harvest through the old sheet, then Undo
		open(880002, 0);
		Parcels.Parcel h = Parcels.get(app, 880002);
		String cropBefore = CropStore.state(app, h).subs.get(0).crop;
		int n0 = CropStore.events(app, h.id).size();
		ui().harvest(h, 0);
		ShadowLooper.idleMainLooper();
		shot("7b-recoltat");
		tap(Tr.t("Save", "Salvează"));
		check(CropStore.events(app, h.id).size() == n0 + 1 && CropStore.state(app, h).subs.get(0).crop.length() == 0, "harvest written, crop closed");
		shot("7c-recoltat-anuleaza");
		tap(Tr.t("Undo", "Anulează"));
		check(CropStore.events(app, h.id).size() == n0 && CropStore.state(app, h).subs.get(0).crop.equals(cropBefore), "harvest undone, crop back");
		// harvest from the card of a note: irrigation and its undo
		tap(Tr.t("Note", "Notează"));
		tap(Tr.t("Irrigation", "Irigare"));
		shot("8-irigare");
		close();
		tap(Tr.t("History", "Istoric"));
		tap(Tr.t("Export", "Exportă"));
		shot("9-export");
		tap("PDF");
		ShadowLooper.idleMainLooper();
		shot("9b-dupa-export");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
		check("plist".equals(screenOf()), "back goes to the list: " + screenOf());
		System.out.println("DBG ok");
	}

	private String screenOf() throws Exception {
		Field f = FarmActivity.class.getDeclaredField("screen");
		f.setAccessible(true);
		return (String) f.get(a);
	}

	private long curId() throws Exception {
		Field f = FarmActivity.class.getDeclaredField("curId");
		f.setAccessible(true);
		return (Long) f.get(a);
	}
}
