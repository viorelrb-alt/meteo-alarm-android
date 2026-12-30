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
 * v3.030: Fermier 3.0 faza 3: the full journal (density, rows, fertiliser; observations; moisture and losses; oats) and the trial date.
 * The sheets are filled and saved as a farmer does; -Dts -Ddark -Dout [-Dsmall | -Dtablet] [-Dland] [-Dlang=de]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class F3FullShotTest {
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

	private void logic() {
		// the dates of an archive answer moved forward, and its thick soil layers read
		String j = "{\"hourly\":{\"time\":[\"2026-04-15T00:00\",\"2026-04-15T01:00\"],\"temperature_2m\":[7,8],"
				+ "\"soil_temperature_0_to_7cm\":[9,9.5],\"soil_temperature_7_to_28cm\":[11,11],\"soil_moisture_0_to_7cm\":[0.3,0.3]},"
				+ "\"daily\":{\"time\":[\"2026-04-15\"],\"temperature_2m_max\":[18]}}";
		String s = Agro.shiftDates(j, 365);
		check(s.contains("\"2027-04-15T01:00\"") && s.contains("\"2027-04-15\"") && !s.contains("2026"), "shift " + s);
		ro.meteoalarm.android.core.Farm.Data d = ro.meteoalarm.android.core.Farm.parse(s);
		check(d.soilT[1] == 9.5 && d.soilT6[0] == 9 && d.soilT18[0] == 11 && d.soilM[0] == 0.3 && Double.isNaN(d.prob[0]), "archive layers");
		check(Demo3.lastYear("2028-02-29").equals("2027-02-28") && Demo3.lastYear("2027-04-15").equals("2026-04-15"), "last year");
		Agro.Crop o = Agro.crop("oats");
		check(o != null && o.noGdd() && o.fits(3) && o.fits(4) && !o.fits(5), "oats");
		check(Crops.harvestEst(o, "2026-03-20", "2026-06-01", null, 44).length() == 0, "no estimate for oats");
		check(Crops.densityUnit("maize").equals("plants") && Crops.densityUnit("oats").equals("seeds") && Crops.densityUnit("vine").length() == 0, "units");
		List<Crops.Ev> evs = new ArrayList<Crops.Ev>();
		evs.add(e(Crops.HARVEST, "", "2026-07-01", "crop", "wheat", "tha", "6.2"));
		String plain = text(FullExport.tables("P", evs, null, null));
		check(!plain.contains(Tr.t("Losses, kg/ha", "Pierderi, kg/ha")), "no new columns without the data");
		evs.add(e(Crops.HARVEST, "", "2027-07-01", "crop", "wheat", "moist", "13.5", "loss", "120"));
		evs.add(e(Crops.OBS, "", "2027-04-01", "what", "disease", "amount", "mid", "name", "rugina"));
		evs.add(e(Crops.SOW, "", "2026-10-01", "crop", "wheat", "dens", "500", "dunit", "seeds", "row", "12.5"));
		String all = text(FullExport.tables("P", evs, null, null));
		check(all.contains(Tr.t("Losses, kg/ha", "Pierderi, kg/ha")) && all.contains(Crops.seenName("disease")) && all.contains(Crops.amountName("mid"))
				&& all.contains(Crops.densityUnitName("seeds")) && all.contains("rugina"), "export: " + all);
	}

	private static String text(List<FullExport.Table> t) {
		String all = "";
		for (FullExport.Table x : t) all += new String(FullExport.csv(x), java.nio.charset.StandardCharsets.UTF_8);
		return all;
	}

	/** The statistics of parcel ID: the first tab, one hour's bubble, then the other tabs. */
	private void statistics(long id, String name) throws Exception {
		Method show = FarmActivity.class.getDeclaredMethod("openStats", long.class);
		show.setAccessible(true);
		show.invoke(a, id);
		ShadowLooper.idleMainLooper();
		Field f = FarmActivity.class.getDeclaredField("stats");
		f.setAccessible(true);
		StatsPage st = (StatsPage) f.get(a);
		for (int k = 0; k < 4; k++) {
			st.tab = k;
			show.invoke(a, id);
			ShadowLooper.idleMainLooper();
			end(name + "-fila" + k);
		}
		st.tab = 0;
		show.invoke(a, id);
		ShadowLooper.idleMainLooper();
		Method bubble = StatsPage.class.getDeclaredMethod("hourBubble", int.class, View.class);
		bubble.setAccessible(true);
		bubble.invoke(st, st.d.nowIndex(Crops.now()) + 3, new View(a));
		ShadowLooper.idleMainLooper();
		shot(name + "-ora");
		check(find(root(), "–") != null && find(root(), "0%") == null, "an hour without a chance of rain shows –");
		a.onBackPressed();
		ShadowLooper.idleMainLooper();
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
		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		land = Boolean.getBoolean("land");
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		logic();
		long id = 880001;
		shot("01-parcele");
		open(id, 0);

		// 3.a sowing: first only the two "+", then the fields
		note(Tr.t("Sown", "Semănat"));
		visible(Tr.t("Amount, kg/ha", "Cantitate, kg/ha"), false, "fertiliser hidden at first");
		end("02-semanat");
		button(Tr.t("Density and rows", "Densitate și rând"));
		tap(Tr.t("Fertiliser", "Îngrășământ"));
		field(Tr.t("Density, %s", "Densitate, %s").replace("%s", Crops.densityUnitName("seeds"))).setText("500");
		field(Tr.t("Between rows, cm", "Între rânduri, cm")).setText("12,5");
		field(Tr.t("Fertiliser (optional)", "Îngrășământ (opțional)")).setText("DAP 18-46-0");
		field(Tr.t("Amount, kg/ha", "Cantitate, kg/ha")).setText("150");
		end("03-semanat-detalii");
		button(Tr.t("Save", "Salvează"));
		Crops.Ev s = last(id, Crops.SOW);
		check(s.get("dens").equals("500") && s.get("dunit").equals("seeds") && s.get("row").equals("12.5") && s.get("fert").equals("DAP 18-46-0") && s.get("fertkg").equals("150"),
				"sow extras " + s.f);

		// 3.b observations
		note(Tr.t("Observation", "Observație"));
		field(Tr.t("Which one (optional)", "Care anume (opțional)")).setText("Rugină galbenă");
		end("04-boala");
		button(Tr.t("Save", "Salvează"));
		Crops.Ev o = last(id, Crops.OBS);
		check(o != null && o.get("what").equals("disease") && o.get("amount").equals("mid"), "disease " + (o == null ? null : o.f));
		note(Tr.t("Observation", "Observație"));
		tap(Crops.seenName("plants"));
		tap(Crops.countName("winter"));
		button(Tr.t("Save", "Salvează"));
		check(find(top(), Tr.t("Plants per m²", "Plante pe m²")) != null, "no number: the sheet stays");
		field(Tr.t("Plants per m²", "Plante pe m²")).setText("412");
		end("05-plante");
		button(Tr.t("Save", "Salvează"));
		o = last(id, Crops.OBS);
		check(o.get("what").equals("plants") && o.get("plants").equals("412") && o.get("when").equals("winter"), "plants " + o.f);

		// 3.c harvest with moisture and losses
		ui().harvest(Parcels.get(app, id), 0);
		ShadowLooper.idleMainLooper();
		field(Tr.t("Yield (optional), t/ha", "Producție (opțional), t/ha")).setText("6,2");
		field(Tr.t("Moisture, % (optional)", "Umiditate, % (opțional)")).setText("13,5");
		field(Tr.t("Losses, kg/ha (optional)", "Pierderi, kg/ha (opțional)")).setText("120");
		end("06-recoltat");
		button(Tr.t("Save", "Salvează"));
		Crops.Ev h = last(id, Crops.HARVEST);
		check(h.get("moist").equals("13.5") && h.get("loss").equals("120"), "harvest " + h.f);
		close();
		open(id, 1);
		end("07-jurnal");
		tap(Tr.t("Observations", "Observații"));
		check(find(root(), "412") != null && find(root(), "DAP") == null, "the Observations filter");
		end("08-jurnal-observatii");

		// oats: in the list; no estimated stages or harvest date
		Parcels.Parcel p5 = Parcels.get(app, 880005);
		Crops.State st = CropStore.state(app, p5);
		Crops.Sub u = st.subs.get(0);
		u.crop = "oats";
		u.ctype = Agro.crop("oats").type;
		u.sow = Agro.plus(Crops.today(), -20);
		CropStore.save(app, p5, st);
		open(880005, 0);
		end("09-ovaz-azi");
		open(880005, 2);
		end("10-ovaz-productie");
		check(find(root(), Tr.t("No estimated harvest date for this crop", "Fără dată de recoltare estimată la această cultură")) != null, "oats: no date");

		// 3.d the trial date: the sheet, closed by Back, then started as the farmer does
		open(id, 0);
		((FarmActivity) a).trialDay(new Runnable() {
			public void run() {
			}
		});
		ShadowLooper.idleMainLooper();
		((FarmActivity) a).onBackPressed();
		ShadowLooper.idleMainLooper();
		check(find(root(), Tr.t("Trial day", "Ziua de probă")) == null, "Back closes the date sheet");
		((FarmActivity) a).trialDay(new Runnable() {
			public void run() {
			}
		});
		ShadowLooper.idleMainLooper();
		tap(Tr.t("Spring", "Primăvară"));
		end("11-data");
		button(Tr.t("Start", "Pornește"));
		String day = Demo3.day(a);
		check(day.endsWith("-04-15") && Crops.today().equals(day) && Crops.realToday().equals(today()), "the trial day " + day);
		Thread.sleep(3000); // the download has no network here; it ends by itself
		ShadowLooper.idleMainLooper();
		check(Parcels.data(a, id) == null, "the weather of today was thrown away");
		int shift = Agro.between(today(), day);
		for (Parcels.Parcel p : Parcels.all(app)) {
			Fetcher.write(app, Parcels.dataFile(p.id), Agro.shiftDates(TodayShotTest.weatherJson(), shift).replace("\"precipitation_probability", "\"no_probability"));
			Fetcher.prefs(app).edit().putLong("pf_" + p.id, System.currentTimeMillis()).commit();
		}
		open(id, 0);
		check(find(root(), Farm3Page.longDay(day)) != null, "the card of the trial day");
		end("12-azi-proba");
		for (int k = 1; k < 4; k++) {
			open(id, k);
			shot("13-proba-fila" + k);
		}
		// the archive has no chance of rain: "–", never 0 %
		statistics(id, "15-statistici");
		statistics(880005, "16-statistici-ovaz");
		check(find(root(), Tr.t("Fungal diseases", "Boli fungice").toLowerCase(Locale.getDefault())) != null && find(root(), Tr.t("Crown rust", "Rugină coronată")) == null, "oats: the general disease name");
		Agro.Crop oc = Agro.crop("oats");
		check(oc.disease().equals(Tr.t("Fungal diseases", "Boli fungice")), "oats disease");
		Method list = FarmActivity.class.getDeclaredMethod("showList");
		list.setAccessible(true);
		list.invoke(a);
		ShadowLooper.idleMainLooper();
		end("14-parcele-proba");
		open(id, 0);
		tap(Tr.t("Back to today", "Înapoi la azi"));
		check(Crops.testDay().length() == 0 && Demo3.day(a).length() == 0, "back to today");

		// Fermier 3.0 off: none of it
		Demo3.setDay(a, day);
		Demo3.set(a, false);
		check(Crops.today().equals(today()), "off: the real day");
		System.out.println("DBG ok");
	}
}
