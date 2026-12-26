package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Intent;
import java.lang.reflect.Field;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.357: the Statistics PDF with the treatment register, its pages drawn to -Dout-CASE-pN.png (ShadowPdf): no, one, 15 and 120 treatments
 * (old ones without PHI or numbers, long names, no hour), a parcel split in two (whole and one subparcel), another language.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class RegisterShotTest {
	private static Object get(Object o, String f) throws Exception {
		Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		return x.get(o);
	}

	@Test
	public void register() throws Exception {
		java.lang.reflect.Method m = android.content.res.AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(RuntimeEnvironment.getApplication().getAssets(), System.getProperty("apk"));
		Locale.setDefault(new Locale("ro"));
		RuntimeEnvironment.setQualifiers("ro-w384dp-h832dp-port-xxhdpi");
		Activity app = Robolectric.buildActivity(Activity.class).setup().get();
		String today = String.format(Locale.US, "%tF", new java.util.Date());
		Parcels.Parcel p = new Parcels.Parcel();
		p.id = 7;
		p.name = "Parcela 7";
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = "wheat";
		p.ctype = Agro.crop("wheat").type;
		p.sow = Agro.plus(today, -80);
		p.corners = new double[] { p.lat - 0.002, p.lon - 0.003, p.lat - 0.002, p.lon + 0.003, p.lat + 0.002, p.lon + 0.003, p.lat + 0.002, p.lon - 0.003 };
		Parcels.put(app, p);
		Fetcher.write(app, Parcels.dataFile(p.id), TodayShotTest.weatherJson());
		Fetcher.prefs(app).edit().putLong("pf_7", System.currentTimeMillis()).commit();
		Intent in = new Intent().putExtra("open", "stats").putExtra("id", 7L);
		FarmActivity a = Robolectric.buildActivity(FarmActivity.class, in).setup().get();
		ShadowLooper.idleMainLooper();
		StatsPage s = (StatsPage) get(a, "stats");

		for (int n : new int[] { 0, 1, 15, 120 }) {
			log(app, n, today, "");
			write(app, s, "" + n);
		}
		// split in two, treatments on the whole parcel and on each half
		Crops.State st = CropStore.state(app, p);
		st.cuts.add(new double[] { p.lat, p.lon - 0.004, p.lat, p.lon + 0.004 });
		Crops.Sub b = new Crops.Sub();
		b.code = 'B';
		b.crop = "maize";
		b.ctype = Agro.crop("maize").type;
		b.sow = Agro.plus(today, -60);
		st.subs.add(b);
		CropStore.save(app, p, st);
		log(app, 9, today, "AB ");
		s.set(Parcels.get(app, 7), s.d, null);
		write(app, s, "split");
		s.sub = 1;
		s.set(Parcels.get(app, 7), s.d, null);
		write(app, s, "sub");
		String code = System.getProperty("lang", "de");
		Tr.set(code, new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("../../assets/lang/" + code + ".txt")), "UTF-8"));
		write(app, s, code);
		Tr.set("ro", "");
	}

	private void log(Activity app, int n, String today, String wheres) {
		Fetcher.write(app, CropStore.logFile(7), "");
		String[] products = { "Fungicid Ș", "Erbicid pentru buruieni cu frunză lată și înguste, concentrat emulsionabil de primăvară, ambalaj de 5 litri, lot îndelungat", "Țiram", "Foliar azot" };
		String[] types = { "fungicide", "herbicide", "insecticide", "foliar", "" };
		for (int k = 0; k < n; k++) {
			Crops.Ev e = CropStore.ev(Crops.TREAT, wheres.length() == 0 || wheres.charAt(k % 3) == ' ' ? "" : "" + wheres.charAt(k % 3));
			e.date = Agro.plus(today, -(n - k));
			e.time = k % 7 == 3 ? "" : "07:30";
			e.put("product", products[k % 4]).put("type", types[k % 5]);
			if (k % 6 != 5) e.put("dose", "0.8").put("unit", k % 2 == 0 ? "l/ha" : "kg/ha");
			if (k % 3 == 1) e.put("wx", "bun de stropit"); // a treatment from before v2.347: no PHI, no numbers
			else if (k % 3 == 0) e.put("phi", "14").put("wT", "18").put("wW", "9").put("wH", "62").put("wD", "5.1");
			CropStore.add(app, 7, e);
		}
	}

	private void write(Activity app, StatsPage s, String name) throws Exception {
		ShadowPdf.PAGES.clear();
		new StatsExport(app, s, false).pdf();
		System.out.println("DBG " + name + " " + ShadowPdf.PAGES.size() + " pages");
		ShadowPdf.save(System.getProperty("out") + "-" + name);
	}
}
