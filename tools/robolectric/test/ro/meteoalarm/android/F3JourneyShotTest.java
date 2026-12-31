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
 * v3.030.01: the farmer's whole way on the full screens, with the trial date: sowing, observation, spraying, a phase
 * seen, harvest; at each date the parcels' list and the parcel's page show the same stage. Args as F3FullShotTest.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class F3JourneyShotTest {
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
		long id = 880001;
		String[] dates = { "2026-10-05", "2026-11-20", "2027-03-10", "2027-05-05", "2027-05-25", "2027-07-10" };
		int before = -1;
		for (int step = 0; step < dates.length; step++) {
			day(app, dates[step]);
			String n = "p" + step;
			open(id, 0);
			end(n + "-azi");
			if (step == 0) {
				note(Tr.t("Sown", "Semănat"));
				button(Tr.t("Density and rows", "Densitate și rând"));
				field(Tr.t("Density, %s", "Densitate, %s").replace("%s", Crops.densityUnitName("seeds"))).setText("500");
				end(n + "-semanat");
				button(Tr.t("Save", "Salvează"));
				Crops.Ev e = last(id, Crops.SOW);
				check(e != null && e.date.equals(dates[0]) && e.get("dens").equals("500"), "sown " + (e == null ? null : e.date + " " + e.f));
				System.out.println("DBG step sowing OK " + e.date);
			} else if (step == 1) {
				note(Tr.t("Observation", "Observație"));
				field(Tr.t("Which one (optional)", "Care anume (opțional)")).setText("Rugină galbenă");
				end(n + "-observatie");
				button(Tr.t("Save", "Salvează"));
				Crops.Ev e = last(id, Crops.OBS);
				check(e != null && e.date.equals(dates[1]), "observation " + (e == null ? null : e.date));
				System.out.println("DBG step observation OK " + e.date);
			} else if (step == 2) {
				note(Tr.t("Sprayed", "Stropit"));
				if (find(top(), Tr.t("Another product, more details", "Alt produs, mai multe detalii")) != null) tap(Tr.t("Another product, more details", "Alt produs, mai multe detalii"));
				field(Tr.t("Product", "Produs")).setText("Fungicid de probă");
				end(n + "-tratament");
				button(Tr.t("Save", "Salvează"));
				Crops.Ev e = last(id, Crops.TREAT);
				check(e != null && e.date.equals(dates[2]) && e.get("product").equals("Fungicid de probă"), "treatment " + (e == null ? null : e.date + " " + e.f));
				System.out.println("DBG step treatment OK " + e.date);
				close();
			} else if (step == 3) {
				// v3.030.04: a product with no dose asks for it; a new product brings the quick sheet back
				int before3 = 0;
				for (Crops.Ev x : CropStore.events(app, id)) if (x.kind.equals(Crops.TREAT)) before3++;
				note(Tr.t("Sprayed", "Stropit"));
				end(n + "-stropit-rapid");
				check(find(top(), Tr.t("Write the dose and its unit, to be able to save.", "Scrie doza și unitatea, ca să poți salva.")) != null, "the dose is asked");
				button(Tr.t("Save", "Salvează"));
				int mid = 0;
				for (Crops.Ev x : CropStore.events(app, id)) if (x.kind.equals(Crops.TREAT)) mid++;
				check(mid == before3, "no dose: nothing is written");
				field(Tr.t("Dose (required)", "Doză (cerută)")).setText("1,2");
				button(Tr.t("Save", "Salvează"));
				Crops.Ev t3 = last(id, Crops.TREAT);
				check(t3 != null && t3.get("unit").equals("l/ha") && t3.get("dose").startsWith("1"), "dose written: " + (t3 == null ? null : t3.f));
				System.out.println("DBG spray dose OK " + t3.f);
				note(Tr.t("Sprayed", "Stropit"));
				tap(Tr.t("Another product, more details", "Alt produs, mai multe detalii"));
				field(Tr.t("Product", "Produs")).setText("Erbicid nou");
				field(Tr.t("Dose (optional)", "Doză (opțional)")).setText("2,5");
				button(Tr.t("Save", "Salvează"));
				check(find(top(), Tr.t("When: now · all the parcel", "Când: acum · toată parcela")) == null, "v3.032.01: Sprayed does not come back after a new product");
				note(Tr.t("Sprayed", "Stropit"));
				check(find(top(), "Erbicid nou") != null, "the new product is chosen");
								TextView ask = find(top(), Tr.t("Write the dose and its unit, to be able to save.", "Scrie doza și unitatea, ca să poți salva."));
				check(ask == null || ask.getVisibility() != android.view.View.VISIBLE, "a product defined with its dose does not ask for it again");
				check(find(top(), "2.5 l/ha") != null || find(top(), "2,5 l/ha") != null, "its dose shows, as last time");
				System.out.println("DBG spray new product dose shown: " + (find(top(), "2,5") != null));
				end(n + "-dupa-produs-nou");
				close();
			}
			// the same stage in the list and on the parcel's page
			list();
			shot(n + "-lista");
			Crops.Sub u = CropStore.state(app, Parcels.get(app, id)).subs.get(0);
			stats(id);
			end(n + "-parcela");
			String want = Tr.t("Phase: ", "Faza: ");
			TextView ph = find(root(), want);
			check(ph != null, "no phase line at " + dates[step]);
			String stage = ph.getText().toString().substring(want.length());
			a.onBackPressed();
			ShadowLooper.idleMainLooper();
			list();
			// before emergence the list writes only the crop's name (the card is drawn: read what it draws)
			boolean none = stage.equals(Tr.t("before emergence", "înainte de răsărire"));
			String card = card(id);
			check(card.equals(Agro.crop(u.crop).name() + (none ? "" : " · " + stage)), "the list differs: " + card + " / " + stage + " at " + dates[step]);
			int k = -1;
			String[] names = Agro.stageNames(Agro.crop(u.crop).type);
			for (int x = 0; x < names.length; x++) if (stage.equalsIgnoreCase(names[x])) k = x;
			check(k >= before, "the stage went back: " + stage + " at " + dates[step]);
			before = k;
			System.out.println("DBG stage " + dates[step] + " list = page = " + stage + " (" + k + ")");
			if (step == 3) {
				stats(id);
				ui().phase(Parcels.get(app, id), 0);
				ShadowLooper.idleMainLooper();
				tap(names[k + 1].toLowerCase(new Locale("ro")));
				end(n + "-faza-observata");
				button(Tr.t("Save", "Salvează"));
				Crops.Sub seen = CropStore.state(app, Parcels.get(app, id)).subs.get(0);
				check(seen.seen == k + 1, "the phase seen " + seen.seen);
				a.onBackPressed();
				ShadowLooper.idleMainLooper();
				list();
				check(card(id).equals(Agro.crop(u.crop).name() + " · " + names[k + 1].toLowerCase(new Locale("ro"))), "the list shows the phase seen: " + card(id));
				shot(n + "-lista-faza-observata");
				before = k + 1;
				System.out.println("DBG step phase seen OK " + names[k + 1]);
			}
			if (step == dates.length - 1) {
				open(id, 0);
				ui().harvest(Parcels.get(app, id), 0);
				ShadowLooper.idleMainLooper();
				field(Tr.t("Yield (optional), t/ha", "Producție (opțional), t/ha")).setText("6,2");
				end(n + "-recoltare");
				button(Tr.t("Save", "Salvează"));
				Crops.Ev e = last(id, Crops.HARVEST);
				check(e != null && e.date.equals(dates[step]), "harvest " + (e == null ? null : e.date));
				close();
				open(id, 1);
				end(n + "-jurnal");
				check(last(id, Crops.SOW) != null && last(id, Crops.OBS) != null && last(id, Crops.TREAT) != null && last(id, Crops.PHASE) != null, "the journal keeps the season");
				open(id, 3);
				end(n + "-istoric");
				System.out.println("DBG step harvest OK " + e.date);
			}
		}
		open(id, 0);
		tap(Tr.t("Back to today", "Înapoi la azi"));
		check(Crops.testDay().length() == 0, "back to today");
		System.out.println("DBG step trial date OK, back to today");
	}

	private void day(Activity app, String d) throws Exception {
		Demo3.setDay(a, d);
		int shift = Agro.between(today(), d);
		for (Parcels.Parcel p : Parcels.all(app)) {
			Fetcher.write(app, Parcels.dataFile(p.id), Agro.shiftDates(TodayShotTest.weatherJson(), shift));
			Fetcher.prefs(app).edit().putLong("pf_" + p.id, System.currentTimeMillis()).commit();
		}
	}

	/** The first crop row of parcel ID's card in the list. */
	private String card(long id) throws Exception {
		Field f = FarmActivity.class.getDeclaredField("plist");
		f.setAccessible(true);
		Object pl = f.get(a);
		Method m = ParcelList.class.getDeclaredMethod("look", Parcels.Parcel.class);
		m.setAccessible(true);
		ParcelList.Look o = (ParcelList.Look) m.invoke(pl, Parcels.get(a, id));
		return o.crops.get(0);
	}

	private void list() throws Exception {
		Method m = FarmActivity.class.getDeclaredMethod("showParcels");
		m.setAccessible(true);
		m.invoke(a);
		ShadowLooper.idleMainLooper();
		// the cards are read on another thread
		Thread.sleep(1500);
		ShadowLooper.idleMainLooper();
	}

	private void stats(long id) throws Exception {
		Method m = FarmActivity.class.getDeclaredMethod("openStats", long.class);
		m.setAccessible(true);
		m.invoke(a, id);
		ShadowLooper.idleMainLooper();
	}
}
