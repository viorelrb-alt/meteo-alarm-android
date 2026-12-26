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
public class LostShotTest {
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

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/lost/s");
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
		logic();
		Fetcher.prefs(app).edit().putBoolean("dark", dark).putBoolean("farmer", true).putString("lang", lang).commit();
		Lang.apply(app);
		String sow = Agro.plus(today(), -60);
		parcel(app, 7, "Parcela 4", "rapeseed", sow);
		Fetcher.write(app, Parcels.dataFile(7), TodayShotTest.weatherJson());
		Fetcher.prefs(app).edit().putLong("pf_7", System.currentTimeMillis()).commit();
		CropShotTest.ev(app, 7, Crops.SOW, "", sow, "crop", "rapeseed", "type", "0");
		CropShotTest.ev(app, 7, Crops.TREAT, "", Agro.plus(today(), -30), "product", "Fungicid X", "type", "fungicide");
		CropShotTest.ev(app, 7, Crops.HARVEST, "", "2025-07-05", "crop", "wheat", "sow", "2024-10-08", "tha", "6.4", "ha", "4.5");

		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", 7L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		end("1-page");

		// a part lost: the crop goes on
		tap(Tr.t("Crop lost", "Cultură pierdută"));
		shot("2-sheet");
		int before = CropStore.events(a, 7).size();
		tap(Tr.t("Save", "Salvează"));
		check(CropStore.events(a, 7).size() == before, "no cause: nothing saved " + CropStore.events(a, 7).size());
		tap(Tr.t("hail", "grindină"));
		tap(Tr.t("A part", "O parte"));
		List<EditText> f = new ArrayList<EditText>();
		all(top(), EditText.class, f);
		f.get(0).setText("30");
		end("3-part");
		turn(true);
		end("4-part-l");
		turn(false);
		tap(Tr.t("Save", "Salvează"));
		check(CropStore.state(a, Parcels.get(a, 7)).subs.get(0).crop.equals("rapeseed"), "after a part the crop goes on");

		// all lost: sow again
		tap(Tr.t("Crop lost", "Cultură pierdută"));
		tap(Tr.t("drought", "secetă"));
		tap(Tr.t("Save", "Salvează"));
		check(CropStore.state(a, Parcels.get(a, 7)).subs.get(0).crop.length() == 0, "after all the crop is closed");
		check(Parcels.get(a, 7).crop.length() == 0, "the parcel has no crop");
		Dialog d = ShadowDialog.getLatestDialog();
		check(d != null && d.isShowing(), "Sow again?");
		CropShotTest.shot(d.getWindow().getDecorView(), pw, ph, dark, out + "-5-ask.png");
		click(find(d.getWindow().getDecorView(), Tr.t("Sow again", "Reînsămânțez")));
		shot("6-crops");
		tap(Agro.crop("wheat").name());
		Dialog dp = ShadowDialog.getLatestDialog();
		check(dp instanceof android.app.DatePickerDialog && dp.isShowing(), "the sowing date is asked");
		((android.app.DatePickerDialog) dp).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
		ShadowLooper.idleMainLooper();
		end("7-edit");
		tap("✓ " + Tr.t("Save", "Salvează"));
		check(CropStore.state(a, Parcels.get(a, 7)).subs.get(0).crop.equals("wheat"), "sown again");

		// history, seasons, comparison
		end("8-page");
		tap(Tr.t("All the history ›", "Tot istoricul ›"));
		end("9-history");
		tap(Tr.t("Seasons ›", "Sezoane ›"));
		end("10-seasons");
		turn(true);
		end("11-seasons-l");
		turn(false);
		List<Crops.Season> list = Crops.seasons(CropStore.events(a, 7), CropStore.days(a, 7));
		check(list.size() == 2 && list.get(0).lost && list.get(0).losses.size() == 2, "seasons " + list.size() + " " + list.get(0).losses.size());
		click((View) find(top(), today().substring(0, 4) + " · " + Agro.crop("rapeseed").name()).getParent().getParent());
		click((View) find(top(), "2025 · " + Agro.crop("wheat").name()).getParent().getParent());
		tap(Tr.t("Compare", "Compară"));
		end("12-compare");

		// the PDF, with no crop and with one
		Method sp = FarmActivity.class.getDeclaredMethod("statsPage");
		sp.setAccessible(true);
		ShadowPdf.PAGES.clear();
		new StatsExport(a, (StatsPage) sp.invoke(a), false).pdf();
		ShadowPdf.save(out + "-pdf");
		check(CropStore.fullExport(a, Parcels.get(a, 7)) != null, "full export");

		// a parcel in two: one subparcel lost
		Parcels.Parcel p = parcel(app, 8, "Tarla 5", "maize", sow);
		Crops.State st = CropStore.state(app, p);
		Crops.Sub b = new Crops.Sub();
		b.code = 'B';
		b.crop = "sunflower";
		b.ctype = Agro.crop("sunflower").type;
		b.sow = sow;
		st.subs.add(b);
		st.cuts.add(Crops.firstCut(p.corners, true));
		CropStore.save(app, p, st);
		ctl.pause().stop().destroy();
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", 8L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		end("13-split");
		turn(true);
		end("14-split-l");
		turn(false);
		ui().lost(Parcels.get(a, 8), 1);
		ShadowLooper.idleMainLooper();
		tap(Tr.t("frost", "îngheț"));
		tap(Tr.t("Save", "Salvează"));
		Crops.State after = CropStore.state(a, Parcels.get(a, 8));
		check(after.subs.get(0).crop.equals("maize") && after.subs.get(1).crop.length() == 0, "only B lost");
		click(find(ShadowDialog.getLatestDialog().getWindow().getDecorView(), Tr.t("Leave it free", "Rămâne liber")));
		end("15-split-after");

		// an orchard stays
		parcel(app, 9, "Livada", "orchard", "");
		ctl.pause().stop().destroy();
		ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", 9L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		ui().lost(Parcels.get(a, 9), 0);
		ShadowLooper.idleMainLooper();
		shot("16-orchard");
		tap(Tr.t("frost", "îngheț"));
		tap(Tr.t("Save", "Salvează"));
		check(CropStore.state(a, Parcels.get(a, 9)).subs.get(0).crop.equals("orchard"), "the orchard stays");
		System.out.println("DBG ok");
	}
}
