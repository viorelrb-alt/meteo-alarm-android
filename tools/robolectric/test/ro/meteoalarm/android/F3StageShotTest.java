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
 * v3.030.01: the stage in the parcels' list agrees with "Today" (a crop that may be ripe shows the last stage), with only
 * a few days of weather and with the whole season kept; the header of "Today" shows its whole line. Args as F3FullShotTest.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class F3StageShotTest {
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

	private void open(long id, int tab) throws Exception {
		Method m = FarmActivity.class.getDeclaredMethod("showFarm3", long.class, int.class);
		m.setAccessible(true);
		m.invoke(a, id, tab);
		ShadowLooper.idleMainLooper();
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
		int ripe = 0;
		Demo3.setDay(a, "2027-07-10");
		int shift = Agro.between(today(), "2027-07-10");
		for (Parcels.Parcel p : Parcels.all(app)) {
			Fetcher.write(app, Parcels.dataFile(p.id), Agro.shiftDates(TodayShotTest.weatherJson(), shift));
			Fetcher.prefs(app).edit().putLong("pf_" + p.id, System.currentTimeMillis()).commit();
		}
		for (int archive = 0; archive < 2; archive++) {
			if (archive == 1) for (Parcels.Parcel p : Parcels.all(app)) {
				// the whole season kept: a mild spring and summer, day by day from each sowing
				Crops.State st = CropStore.state(app, p);
				StringBuilder b = new StringBuilder();
				String from = "2026-08-01";
				for (String d = from; d.compareTo("2027-07-10") < 0; d = Agro.plus(d, 1)) {
					int mo = Integer.parseInt(d.substring(5, 7));
					int max = mo >= 5 && mo <= 9 ? 28 : mo == 4 || mo == 10 ? 18 : 8;
					b.append(d).append('\t').append(max).append('\t').append(max - 10).append("\t1\n");
				}
				Fetcher.write(app, CropStore.daysFile(p.id), b.toString());
			}
			ripe = 0;
			for (Parcels.Parcel p : Parcels.all(app)) {
				Crops.State st = CropStore.state(app, p);
				Agro.Days days = CropStore.days(app, p.id);
				for (Crops.Sub u : st.subs) {
					Agro.Crop c = u.crop();
					if (c == null || c.noGdd() || u.sow.length() != 10 || u.sow.compareTo(Crops.today()) > 0) continue;
					String est = Crops.harvestEst(c, u.sow, Crops.today(), days, p.lat, u.mat);
					int[] stg = Crops.stage(u, Crops.sumFilled(c, u.sow, Crops.today(), days, p.lat));
					boolean due = Crops.harvestDue(u, est, Crops.today());
					boolean last = stg[0] == Agro.stageNames(c.type).length - 1;
					int[] old = Crops.stage(u, Crops.sum(c, u.sow, Crops.today(), days));
					System.out.println("DBG archive=" + archive + " " + p.name + " " + c.key + " sown " + u.sow + " est " + est + " due " + due + " stage " + stg[0] + " (before " + old[0] + ")");
					if (u.harvestSet.length() == 0) check(!due || last, "may be ripe but stage " + stg[0] + " " + p.name);
					if (due) ripe++;
				}
			}
			Method list = FarmActivity.class.getDeclaredMethod("showParcels");
			list.setAccessible(true);
			list.invoke(a);
			ShadowLooper.idleMainLooper();
			// the cards are read on another thread
			Thread.sleep(1500);
			ShadowLooper.idleMainLooper();
			shot("lista-arhiva" + archive);
			// each card that is not split writes the stage counted the same way
			for (Parcels.Parcel p : Parcels.all(app)) {
				Crops.State st = CropStore.state(app, p);
				if (st.split()) continue;
				Crops.Sub u = st.subs.get(0);
				Agro.Crop c = u.crop();
				if (c == null || c.noGdd() || u.sow.length() != 10) continue;
				int[] stg = Crops.stage(u, Crops.sumFilled(c, u.sow, Crops.today(), CropStore.days(app, p.id), p.lat));
				String want = c.name() + " · " + Agro.stageNames(c.type)[stg[0]].toLowerCase(new Locale(lang));
				check(card(p.id).equals(want), "card " + card(p.id) + " / " + want);
				System.out.println("DBG card " + p.name + " = " + want);
			}
			open(880001, 0);
			end("azi-arhiva" + archive);
			TextView sub = find(root(), Farm3Page.longDay("2027-07-10").substring(0, 3));
			for (TextView t : allText(root())) if (t.getText().toString().contains("\u00a0")) sub = t;
			check(sub != null && sub.getLayout() != null, "the header line");
			int end = sub.getLayout().getLineEnd(sub.getLineCount() - 1);
			check(end == sub.getText().length() && sub.getLayout().getHeight() <= sub.getHeight() - sub.getPaddingTop() - sub.getPaddingBottom() + 1,
					"the header is cut: " + sub.getText() + " lines " + sub.getLineCount() + " h " + sub.getHeight() + " need " + sub.getLayout().getHeight());
			System.out.println("DBG header " + sub.getText() + " lines " + sub.getLineCount() + " due " + ripe);
		}
		check(ripe > 0, "no crop may be ripe on 10 July");
		System.out.println("DBG ok");
	}

	private static List<TextView> allText(View v) {
		List<TextView> l = new ArrayList<TextView>();
		all(v, TextView.class, l);
		return l;
	}
}
