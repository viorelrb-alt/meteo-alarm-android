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
import ro.meteoalarm.android.core.Count;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.FullExport;
import ro.meteoalarm.android.core.Tr;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v3.040: Fermier 3.0 faza 4: "Count in the field": the calculation, the two windows filled as a farmer does, the undo, the harvest
 * beside the estimate, the journal, the export, and every field reachable above the robot and (?).
 * -Dts -Ddark -Dout [-Dsmall | -Dtablet] [-Dland] [-Dlang=de]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class CountShotTest {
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

	/** The window (or page) shot, then scrolled to its end and shot again. */
	private void end(String name) throws Exception {
		shot(name);
		List<ScrollView> l = new ArrayList<ScrollView>();
		all(root(), ScrollView.class, l);
		for (ScrollView s : l) s.scrollTo(0, 100000);
		ShadowLooper.idleMainLooper();
		raw(name + "-end");
		for (ScrollView s : l) s.scrollTo(0, 0);
	}

	private void raw(String name) throws Exception {
		android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(land ? lw : pw, land ? lh : ph, android.graphics.Bitmap.Config.ARGB_8888);
		android.graphics.Canvas cv = new android.graphics.Canvas(bm);
		cv.drawColor(ro.meteoalarm.android.core.Theme.page(dark));
		root().draw(cv);
		java.io.FileOutputStream fo = new java.io.FileOutputStream(out + "-" + name + ".png");
		bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fo);
		fo.close();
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

	private CropUi ui() throws Exception {
		Method m = FarmActivity.class.getDeclaredMethod("crops");
		m.setAccessible(true);
		return (CropUi) m.invoke(a);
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
	}


	private Farm3Page page() throws Exception {
		Field f = FarmActivity.class.getDeclaredField("farm3");
		f.setAccessible(true);
		return (Farm3Page) f.get(a);
	}

	private Crops.Ev last(long id, String kind) {
		Crops.Ev r = null;
		for (Crops.Ev x : CropStore.events(a, id)) if (x.kind.equals(kind) && (r == null || x.at > r.at)) r = x;
		return r;
	}

	/** The field whose label is LABEL, in the open sheet. */
	private EditText field(String label) throws Exception {
		List<TextView> l = new ArrayList<TextView>();
		all(top(), TextView.class, l);
		for (TextView t : l) if (t.getText().toString().equals(label)) {
			List<EditText> e = new ArrayList<EditText>();
			all((View) t.getParent(), EditText.class, e);
			if (e.size() == 1) return e.get(0);
		}
		throw new AssertionError("no field " + label);
	}

	/** The button WORD of the open sheet (the last one with that text). */
	private void button(String word) throws Exception {
		List<TextView> l = new ArrayList<TextView>();
		all(top(), TextView.class, l);
		TextView t = null;
		for (TextView x : l) if (x.getText().toString().equals(word)) t = x;
		check(t != null, "no button " + word);
		click(t);
	}

	private void note(String what) throws Exception {
		tap(Tr.t("Note", "Notează"));
		button(what);
	}

	private void visible(String text, boolean want, String what) throws Exception {
		TextView t = find(top(), text);
		check((t != null && t.isShown()) == want, what);
	}

	private static boolean near(double a, double b) {
		return Math.abs(a - b) < 0.006;
	}

	private static Count count(String crop, double row) {
		Count c = new Count();
		c.crop = crop;
		c.unit = Count.unitOf(crop);
		c.row = row;
		return c;
	}

	private static Crops.Sub sub(String crop, int type) {
		Crops.Sub s = new Crops.Sub();
		s.crop = crop;
		s.ctype = type;
		return s;
	}

	private void logic() {
		// the example of the plan: 500 ears/m2 x 32 x 45 g = 7.2 t/ha
		Count c = count("wheat", 12.5);
		c.own = true;
		c.mass = 45;
		c.moist = 14;
		Count.Sample s = new Count.Sample(62.5, 1, 32, Double.NaN);
		check(near(c.perM2(s), 500) && near(c.tha(s), 7.2), "7.2 t/ha " + c.tha(s));
		c.loss = 120;
		check(near(c.tha(s), 7.08), "less the losses");
		c.moist = 20;
		check(near(c.tha(s), 7.2 * 80 / 86 - 0.12), "reckoned at 14 %");
		c.moist = Double.NaN;
		check(Double.isNaN(c.base()), "own mass without moisture: no moisture claimed");
		for (int i = 0; i < 4; i++) c.list.add(s);
		check(Double.isNaN(c.mean()), "4 samples: no estimate");
		c.list.add(s);
		check(near(c.mean(), 7.08), "5 samples");
		Count z = count("maize", 70);
		check(near(100 / z.row, 1.43) && near(z.perM2(new Count.Sample(47, 10, 14, 32)), 6.714) && near(z.tha(new Count.Sample(47, 10, 14, 32)), 8.42) && z.length() == 10, "maize");
		Count p = count("soy", 50);
		check(near(p.perM2(new Count.Sample(18, 1, 36, 2.4)), 1296) && near(p.tha(new Count.Sample(18, 1, 36, 2.4)), 4.67), "soy");
		check(count("sunflower", 70).base() == 9 && count("rapeseed", 25).base() == 9 && count("oats", 12.5).unit.equals(Count.PANICLE), "bases");
		for (String k : new String[] { "potato", "beet", "sugarbeet", "vine", "alfalfa", "orchard", "vegetables" }) if (Agro.crop(k) != null) check(!Count.fits(sub(k, Agro.crop(k).type)), "no count at " + k);
		for (String k : new String[] { "wheat", "barley", "triticale", "oats", "maize", "sunflower", "rapeseed", "soy" }) check(Count.fits(sub(k, Agro.crop(k).type)) && Count.guide(k) > 0, "count at " + k);
		// written and read back
		Crops.Ev e = CropStore.ev(Crops.COUNT, "");
		c.loss = 120;
		c.into(e);
		Count r = Count.of(e);
		check(r.list.size() == 5 && near(r.mean(), c.mean()) && r.own && r.loss == 120 && Double.isNaN(r.moist), "read back " + e.f);
	}

	private static String text(List<FullExport.Table> t) {
		String all = "";
		for (FullExport.Table x : t) all += new String(FullExport.csv(x), java.nio.charset.StandardCharsets.UTF_8);
		return all;
	}

	private UiKit.Sheet sheet() throws Exception {
		return page().sheet;
	}

	/** Every field and button of the open window can be scrolled to where neither the robot nor (?) covers it. */
	private void reach(String what) throws Exception {
		View sc = sheet().scrim;
		List<ScrollView> l = new ArrayList<ScrollView>();
		all(sc, ScrollView.class, l);
		check(l.size() > 0, "a scroll in " + what);
		ScrollView sv = l.get(0);
		List<View> want = new ArrayList<View>(), over = new ArrayList<View>(), every = new ArrayList<View>();
		all(sv, View.class, every);
		for (View v : every) if (v.isShown() && v.getWidth() > 0 && (v instanceof EditText || v.hasOnClickListeners()) && !v.getClass().getName().endsWith("Button")) want.add(v);
		List<View> r = new ArrayList<View>();
		all(root(), View.class, r);
		Field qf = UiKit.Sheet.class.getDeclaredField("question");
		qf.setAccessible(true);
		if (qf.get(sheet()) != null && ((View) qf.get(sheet())).isShown()) over.add((View) qf.get(sheet()));
		for (View v : r) if ((v.getClass().getName().endsWith("Companion$Book") || v.getClass().getName().endsWith("RobotButton") || v.getClass().getName().endsWith("HelpButton")) && v.isShown()) over.add(v);
		boolean[] ok = new boolean[want.size()];
		int max = Math.max(0, sv.getChildAt(0).getHeight() + sv.getPaddingTop() + sv.getPaddingBottom() - sv.getHeight());
		for (int y = 0;; y = Math.min(max, y + 60)) {
			sv.scrollTo(0, y);
			ShadowLooper.idleMainLooper();
			int[] a = new int[2], b = new int[2], w = new int[2];
			sv.getLocationOnScreen(w);
			for (int i = 0; i < ok.length; i++) {
				View v = want.get(i);
				v.getLocationOnScreen(a);
				if (ok[i] || a[1] < w[1] || a[1] + v.getHeight() > w[1] + sv.getHeight()) continue;
				boolean hit = false;
				for (View o : over) {
					o.getLocationOnScreen(b);
					hit |= a[0] < b[0] + o.getWidth() && b[0] < a[0] + v.getWidth() && a[1] < b[1] + o.getHeight() && b[1] < a[1] + v.getHeight();
				}
				ok[i] = !hit;
			}
			if (y >= max) break;
		}
		sv.scrollTo(0, 0);
		ShadowLooper.idleMainLooper();
		String bad = "";
		for (int i = 0; i < ok.length; i++) if (!ok[i]) {
			View v = want.get(i);
			bad += " [" + (v instanceof TextView ? ((TextView) v).getText() + "/" + ((TextView) v).getHint() : v.getContentDescription() + " " + v.getClass().getSimpleName()) + "]";
		}
		System.out.println("DBG reach " + what + ": " + want.size() + " parts, max " + max + ", over " + over.size() + (bad.length() > 0 ? " COVERED" + bad : " ok"));
		if (bad.length() > 0) covered += what + bad + "; ";
	}

	private String covered = "";

	private void write(String label, String v) throws Exception {
		List<TextView> l = new ArrayList<TextView>();
		all(sheet().scrim, TextView.class, l);
		for (TextView t : l) if (t.getText().toString().equals(label) && t.isShown()) {
			List<EditText> e = new ArrayList<EditText>();
			all((View) t.getParent(), EditText.class, e);
			if (e.size() == 1) {
				e.get(0).setText(v);
				ShadowLooper.idleMainLooper();
				return;
			}
		}
		throw new AssertionError("no field " + label);
	}

	private void press(String word) throws Exception {
		List<TextView> l = new ArrayList<TextView>();
		all(sheet().scrim, TextView.class, l);
		TextView t = null;
		for (TextView x : l) if (x.getText().toString().equals(word) && x.isShown()) t = x;
		if (t == null) t = find(sheet().scrim, word);
		check(t != null, "no button " + word);
		click(t);
	}

	private boolean sees(String s) throws Exception {
		List<TextView> l = new ArrayList<TextView>();
		all(sheet() != null && sheet().open() ? sheet().scrim : root(), TextView.class, l);
		for (TextView t : l) if (t.isShown() && t.getText().toString().replace('\u00a0', ' ').replace("\u2060", "").contains(s)) return true;
		return false;
	}

	/** How many crops of the page have the button. */
	private int buttons(long id) throws Exception {
		open(id, 2);
		List<TextView> l = new ArrayList<TextView>();
		all(root(), TextView.class, l);
		int n = 0;
		for (TextView t : l) if (t.getText().toString().equals(Tr.t("Count in the field", "Numără în câmp"))) n++;
		return n;
	}

	private void countOn(long id) throws Exception {
		open(id, 2);
		// the button of this parcel's card (side by side cards on a wide screen)
		View v = find(root(), Parcels.get(a, id).name);
		TextView t = null;
		while (t == null && v.getParent() instanceof View) {
			v = (View) v.getParent();
			t = find(v, Tr.t("Count in the field", "Numără în câmp"));
		}
		click(t);
		check(sheet() != null && sheet().open(), "the window of " + id);
	}

	private void ears(String n, String g) throws Exception {
		write(Tr.t("Ears counted", "Spice numărate"), n);
		write(Tr.t("Grains in an ear, average", "Boabe într-un spic, media"), g);
	}

	private String sampleN(int n) {
		return Tr.t("Sample %n", "Proba %n").replace("%n", "" + n);
	}

	private void crop(long id, String key, int type) {
		Parcels.Parcel p = Parcels.get(a, id);
		Crops.State st = CropStore.state(a, p);
		st.subs.get(0).crop = key;
		st.subs.get(0).ctype = type;
		CropStore.save(a, p, st);
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/cnt/s");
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
		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		land = Boolean.getBoolean("land");
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		logic();
		String save = Tr.t("Save", "Salvează"), dot = String.valueOf(Tr.dot());
		Demo3.setDay(app, "2027-06-10");
		long id = 880001;
		String line = Parcels.get(app, id).line();

		// the first sample: the space between rows is missing, asked once
		countOn(id);
		end("01-fara-probe");
		reach("lista goala");
		press(sampleN(1));
		end("02-proba-1");
		reach("proba");
		ears("62", "32");
		press(save);
		check(last(id, Crops.COUNT) == null && sees(sampleN(1)), "not saved without the space between rows");
		write(Tr.t("Between rows, cm", "Între rânduri, cm"), "12,5");
		check(sees("496"), "496 ears per m2");
		press(save);
		check(last(id, Crops.COUNT).get("cnt").equals("1") && last(id, Crops.COUNT).get("row").equals("12.5"), "saved at once");
		String[][] q = { { "64", "30" }, { "60", "33" } };
		for (int i = 0; i < 2; i++) {
			press(sampleN(i + 2));
			check(sees("12" + dot + "5 cm"), "the row is known now");
			ears(q[i][0], q[i][1]);
			press(save);
		}
		check(sees(Count.some(3)) && Double.isNaN(last(id, Crops.COUNT).num("tha")), "3 of 5: no estimate");
		end("03-trei-probe");
		// Back closes a sample to the list, and the list to the page
		press(sampleN(4));
		((FarmActivity) a).onBackPressed();
		ShadowLooper.idleMainLooper();
		check(sheet().open() && sees(Count.some(3)), "Back: the list");
		((FarmActivity) a).onBackPressed();
		ShadowLooper.idleMainLooper();
		check(sheet() == null && sees(Count.some(3)), "Back: the page");
		shot("04-productie-trei");
		countOn(id);
		q = new String[][] { { "66", "34" }, { "61", "31" } };
		for (int i = 0; i < 2; i++) {
			press(sampleN(i + 4));
			ears(q[i][0], q[i][1]);
			press(save);
		}
		// guide mass 43 g: mean of 496x32, 512x30, 480x33, 528x34, 488x31
		double want = (496 * 32 + 512 * 30 + 480 * 33 + 528 * 34 + 488 * 31) / 5.0 * 43 / 100000;
		check(near(last(id, Crops.COUNT).num("tha"), want), "the mean " + last(id, Crops.COUNT).f + " want " + want);
		check(sees(Count.t(want) + " t/ha") && sees(Tr.t("estimated", "estimat")), "shown");
		write(Tr.t("Mass of 1000 grains, g", "Masa a 1000 de boabe, g"), "45");
		check(sees(Tr.t("the moisture of the grains weighed is not written", "umiditatea boabelor cântărite nu e scrisă")), "no moisture claimed");
		write(Tr.t("Moisture of the grains weighed, % (optional)", "Umiditatea boabelor cântărite, % (opțional)"), "14");
		write(Tr.t("Losses, kg/ha (optional)", "Pierderi, kg/ha (opțional)"), "120");
		want = want / 43 * 45 - 0.12;
		check(sees(Count.t(want) + " t/ha") && sees("14 %") && near(last(id, Crops.COUNT).num("tha"), want), "own mass, losses " + want);
		end("05-cinci-probe");
		reach("lista cu 5 probe");
		if (!Boolean.getBoolean("tablet")) {
			turn(!land);
			check(sheet().open() && sees(Count.t(want) + " t/ha"), "turned: the window stays");
			end("06-lista-rotita");
			turn(!land);
		}
		// corrected, deleted, brought back
		List<View> rows = new ArrayList<View>();
		all(sheet().scrim, View.class, rows);
		for (View v : rows) if (v.getContentDescription() != null && v.getContentDescription().toString().startsWith(sampleN(4) + ":")) {
			click(v);
			break;
		}
		check(sees(Tr.t("Delete the sample", "Șterge proba")), "the sample to correct");
		end("07-corecteaza");
		reach("corecteaza");
		press(Tr.t("Delete the sample", "Șterge proba"));
		check(last(id, Crops.COUNT).get("cnt").equals("4") && sees(Count.some(4)), "deleted");
		shot("08-stearsa");
		tap(Tr.t("Undo", "Anulează"));
		check(last(id, Crops.COUNT).get("smp").startsWith("62:1:32;64:1:30;60:1:33;66:1:34;61") && near(last(id, Crops.COUNT).num("tha"), want), "undone " + last(id, Crops.COUNT).f);
		check(sheet().open(), "the list stays open after Undo");
		page().closeSheet();
		ShadowLooper.idleMainLooper();
		int k = 0;
		for (Crops.Ev x : CropStore.events(a, id)) if (x.kind.equals(Crops.COUNT)) k++;
		check(k == 1, "one row in the log, " + k);
		open(id, 2);
		end("09-productie");
		open(id, 1);
		check(find(root(), Count.t(want) + " t/ha") != null || false, "in the journal");
		end("10-jurnal");
		// a note written in its window is read in the journal, a long one too (the row showed only the date)
		String n1 = "Rugină pe frunze, la canal", n2 = "Am văzut mistreți lângă canal, în colțul de nord. Gardul electric e rupt pe vreo zece metri și trebuie reparat înainte de recoltare.";
		for (String n : new String[] { n1, n2 }) {
			ui().note(Parcels.get(app, id), null);
			ShadowLooper.idleMainLooper();
			field(Tr.t("Note", "Notă")).setText(n);
			button(save);
			close();
		}
		// v3.040.01: a measurement too, with all its values, then with the rain alone
		String dc = lang.equals("en") ? "." : ",", m1 = Tr.t("rain ", "ploaie ") + "12" + dc + "4 mm · min -3° · max 11" + dc + "5° · " + Tr.t("soil ", "sol ") + "24% · " + Tr.t("hail", "grindină"), m2 = Tr.t("rain ", "ploaie ") + "7 mm";
		for (int i = 0; i < 2; i++) {
			ui().measurement(Parcels.get(app, id), null);
			ShadowLooper.idleMainLooper();
			field(Tr.t("Rain (gauge), mm", "Ploaie (pluviometru), mm")).setText(i == 0 ? "12,4" : "7");
			if (i == 0) {
				field(Tr.t("Soil moisture, %", "Umiditate sol, %")).setText("24");
				field(Tr.t("Low temp., °C", "Temp. minimă, °C")).setText("-3");
				field(Tr.t("High temp., °C", "Temp. maximă, °C")).setText("11,5");
				button(Tr.t("Hail", "Grindină"));
			}
			button(save);
			close();
		}
		// v3.040.02: a phase seen, chosen in its window
		String[] ph = Agro.stageNames(CropStore.state(app, Parcels.get(app, id)).subs.get(0).crop().type);
		String f1 = ph[ph.length - 2].toLowerCase(new Locale(lang));
		// (seen today, so its row is at the top of the journal)
		Crops.State sp = CropStore.state(app, Parcels.get(app, id));
		sp.subs.get(0).seenOn = "";
		CropStore.save(app, Parcels.get(app, id), sp);
		ui().phase(Parcels.get(app, id), 0);
		ShadowLooper.idleMainLooper();
		button(f1);
		button(save);
		close();
		check(last(id, Crops.PHASE).get("name").equals(ph[ph.length - 2]), "the phase is saved");
		open(id, 1);
		shot("10a-faza");
		check(sees(" · " + f1), "the phase's name in the journal: " + f1);
		check(sees(" · " + n1) && sees(" · " + n2), "the notes' text in the journal");
		check(sees(" · " + m1) && sees(" · " + m2), "the measured values in the journal: " + m1);
		end("10b-nota");
		turn(!land);
		open(id, 1);
		check(sees(" · " + n1) && sees(" · " + n2), "the notes' text, turned");
		check(sees(" · " + m1), "the measured values, turned");
		check(sees(" · " + f1), "the phase's name, turned");
		shot("10c-nota-rotita");
		turn(!land);
		String csv = text(FullExport.tables("P", CropStore.events(a, id), null, null));
		check(csv.contains(Tr.t("Ears", "Spice")) && !csv.contains("62:1:32"), "export " + csv);

		// the harvest beside it: without the moisture, then with it
		ui().harvest(Parcels.get(app, id), 0);
		ShadowLooper.idleMainLooper();
		field(Tr.t("Yield (optional), t/ha", "Producție (opțional), t/ha")).setText("6,8");
		button(save);
		close();
		open(id, 2);
		check(sees(Tr.t("The moisture at the harvest is not written, so the two cannot be compared directly.", "Umiditatea la recoltare nu e scrisă, deci cele două nu se pot compara direct.")) && !sees(Tr.t("Difference", "Diferență")), "no moisture: not compared");
		end("11-recoltat-fara-umiditate");
		Crops.Ev h = last(id, Crops.HARVEST);
		h.put("moist", "16");
		CropStore.change(a, id, h);
		open(id, 2);
		double at14 = 6.8 * 84 / 86;
		check(sees(Tr.t("Difference", "Diferență")) && sees(Count.t(at14) + " t/ha"), "compared at 14 %");
		end("12-recoltat");
		open(id, 3);
		check(sees(Tr.t("estimated in the field %s t/ha", "estimat în câmp %s t/ha").replace("%s", Count.t(want))), "in the history");
		shot("13-istoric");

		// the other crops
		long b = 880002;
		crop(b, "sunflower", Agro.crop("sunflower").type);
		countOn(b);
		press(sampleN(1));
		write(Tr.t("Between rows, cm", "Între rânduri, cm"), "70");
		write(Tr.t("Flower heads counted", "Capitule numărate"), "38");
		write(Tr.t("Seeds in a flower head, average", "Semințe într-un capitul, media"), "950");
		shot("14-floarea-proba");
		press(save);
		for (int i = 2; i < 6; i++) {
			press(sampleN(i));
			write(Tr.t("Flower heads counted", "Capitule numărate"), "" + (36 + i));
			write(Tr.t("Seeds in a flower head, average", "Semințe într-un capitul, media"), "950");
			press(save);
		}
		check(sees("60 "), "the warning at sunflower");
		end("15-floarea");
		page().closeSheet();
		crop(b, "maize", Agro.crop("maize").type);
		countOn(b);
		check(sees(Count.some(0)), "another crop: its own count");
		press(sampleN(1));
		write(Tr.t("Between rows, cm", "Între rânduri, cm"), "70");
		write(Tr.t("Cobs counted", "Știuleți numărați"), "47");
		write(Tr.t("Rows on a cob", "Rânduri pe știulete"), "14");
		write(Tr.t("Grains on one row of the cob", "Boabe pe un rând"), "32");
		check(sees("6" + dot + "7") && sees("1" + dot + "43"), "maize per m2");
		end("16-porumb");
		press(save);
		page().closeSheet();
		crop(b, "soy", Agro.crop("soy").type);
		countOn(b);
		press(sampleN(1));
		shot("17-soia");
		reach("soia");
		page().closeSheet();
		page().closeSheet();
		crop(b, "Secară", Agro.crop("wheat").type);
		countOn(b);
		check(sees(Tr.t("to fill in", "de completat")), "named crop: the mass is asked");
		end("18-secara");
		reach("secara");
		write(Tr.t("Losses, kg/ha (optional)", "Pierderi, kg/ha (opțional)"), "50");
		press(Count.unitName(Count.COB));
		check(last(b, Crops.COUNT).get("unit").equals(Count.COB), "what is counted is saved at once");
		page().closeSheet();
		int with = buttons(b);
		crop(b, "potato", Agro.crop("potato").type);
		check(buttons(b) == with - 1, "no button at potato");

		// a split parcel: each piece has its own
		countOn(880003);
		end("19-subparcele");
		reach("subparcele");
		press(sampleN(1));
		if (find(sheet().scrim, Tr.t("Ears counted", "Spice numărate")) != null) {
			write(Tr.t("Between rows, cm", "Între rânduri, cm"), "12,5");
			ears("70", "21");
			press(save);
			check(last(880003, Crops.COUNT).where.equals("A"), "piece A");
		}
		page().closeSheet();
		// v3.040.03: the rest of what was written is in the journal too, as in the history of Fermier 2.0
		long j = 880003;
		String d0 = Crops.today(), pn = Parcels.get(app, j).name;
		String rape = Agro.crop("rapeseed").name();
		CropShotTest.ev(a, j, Crops.LOST, "A", d0, "crop", "rapeseed", "pct", "40", "cause", "hail", "ha", "12.3", "note", "lan culcat pe margine");
		CropShotTest.ev(a, j, Crops.HARVEST, "B", d0, "crop", "rapeseed", "tha", "3.2", "t", "39.4", "ha", "12.3", "note", "umiditate 9%");
		CropShotTest.ev(a, j, Crops.SOW, "", d0, "crop", "rapeseed", "variety", "Soiul Test 7");
		CropShotTest.ev(a, j, Crops.IRRIG, "", d0, "mm", "25", "note", "picurare, 6 ore");
		CropShotTest.ev(a, j, Crops.TREAT, "", d0, "product", "Fungicid Proba", "dose", "0.8", "unit", "l/ha", "phi", "35", "wx", "verde 82");
		CropShotTest.ev(a, j, Crops.LOST, "", d0, "crop", "rapeseed", "pct", "100", "cause", "frost");
		String phi = Tr.t("Pre-harvest interval", "Timp de pauză");
		if (!lang.equals("de")) phi = phi.toLowerCase(Locale.ROOT);
		String[] said = { rape + " · 40% · " + Tr.t("hail", "grindină") + " · 12" + Tr.dot() + "30 ha · lan culcat pe margine · " + Crops.code(pn, 'A', true),
				" t/ha · 39" + dc + "4 t · umiditate 9% · " + Crops.code(pn, 'B', true), rape + " · Soiul Test 7", "25 mm · picurare, 6 ore",
				"Fungicid Proba · 0" + dc + "8 l/ha · " + phi + " 35 " + Tr.t("d", "z") + " · verde 82", rape + " · " + Tr.t("all", "tot") + " · " + Tr.t("frost", "îngheț") };
		for (int i = 0; i < 2; i++) {
			if (i == 1) turn(!land);
			open(j, 1);
			for (String w : said) check(sees(w), "in the journal: " + w);
			shot("20-detalii" + (i == 1 ? "-rotit" : ""));
		}
		turn(!land);
		// a backup copy of a real parcel holds its count and brings it back (the examples are never in a copy)
		Crops.Ev mine = last(id, Crops.COUNT);
		Demo3.set(a, false);
		Parcels.Parcel r = Parcels.Parcel.of(line);
		r.id = 7;
		Parcels.put(a, r);
		CropStore.state(a, r);
		CropStore.add(a, 7, mine);
		String copy = Backup.export(a, Backup.Sel.all()), smp = mine.get("smp");
		Crops.Ev worse = last(7, Crops.COUNT);
		worse.put("smp", "1:1:1").put("cnt", "1");
		CropStore.change(a, 7, worse);
		check(last(7, Crops.COUNT).get("cnt").equals("1"), "changed");
		Backup.apply(a, Backup.read(copy), true);
		check(last(7, Crops.COUNT) != null && last(7, Crops.COUNT).get("smp").equals(smp), "back from the copy");
		check(covered.length() == 0, "covered: " + covered);
		System.out.println("DBG ok");
	}
}
