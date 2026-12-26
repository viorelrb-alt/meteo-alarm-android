package ro.meteoalarm.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.AssetManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;
import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.FullExport;
import ro.meteoalarm.android.core.Tr;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Farmer plan phase 11: "Export all": the tables of the zip and the two windows. -Dout -Dts -Ddark [-Dtablet | -Dsmall] [-Dlang=de] */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class FullExportShotTest {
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

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	private FrameLayout root() throws Exception {
		Field f = FarmActivity.class.getDeclaredField("root");
		f.setAccessible(true);
		return (FrameLayout) f.get(a);
	}

	/** The dialog as the window would place it: as wide as 90% of the screen at most, its own height. */
	private void dialog(AlertDialog d, String name) throws Exception {
		View v = d.getWindow().getDecorView();
		int w = Math.min((land ? lw : pw) * 92 / 100, 1680);
		v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((land ? lh : ph) * 92 / 100, View.MeasureSpec.AT_MOST));
		CropShotTest.shot(v, w, v.getMeasuredHeight(), dark, out + "-" + name + ".png");
	}

	private void tap(String text) throws Exception {
		List<TextView> l = new ArrayList<TextView>();
		all(root(), TextView.class, l);
		for (TextView t : l) if (t.getText().toString().startsWith(text)) {
			View v = t;
			while (v != null && !v.hasOnClickListeners()) v = (View) v.getParent();
			v.performClick();
			ShadowLooper.idleMainLooper();
			return;
		}
		throw new AssertionError("no text " + text);
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}

	private static Map<String, String> unzip(byte[] zip) throws Exception {
		Map<String, String> m = new LinkedHashMap<String, String>();
		ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip));
		for (ZipEntry e = z.getNextEntry(); e != null; e = z.getNextEntry()) {
			ByteArrayOutputStream o = new ByteArrayOutputStream();
			byte[] b = new byte[4096];
			for (int n = z.read(b); n > 0; n = z.read(b)) o.write(b, 0, n);
			byte[] r = o.toByteArray();
			check(r.length >= 3 && r[0] == (byte) 0xEF && r[1] == (byte) 0xBB && r[2] == (byte) 0xBF, "BOM " + e.getName());
			m.put(e.getName(), new String(r, 3, r.length - 3, "UTF-8"));
		}
		return m;
	}

	/** Every line of a CSV has as many fields as its head (quotes kept in mind). */
	private static int columns(String name, String csv) {
		int cols = -1, k = 1, lines = 0;
		boolean q = false;
		for (int i = 0; i < csv.length(); i++) {
			char c = csv.charAt(i);
			if (c == '"') q = !q;
			else if (!q && c == ';') k++;
			else if (!q && c == '\n') {
				if (cols < 0) cols = k;
				check(k == cols, name + " line " + lines + ": " + k + " fields of " + cols);
				k = 1;
				lines++;
			}
		}
		return lines;
	}

	private static String today() {
		return Crops.today();
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/x");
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

		Parcels.Parcel p = new Parcels.Parcel();
		p.id = 7;
		p.name = "Tarla 4/2";
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = "maize";
		p.sow = Agro.plus(today(), -80);
		p.ctype = Agro.crop("maize").type;
		Parcels.put(app, p);
		CropStore.state(app, p);
		CropShotTest.ev(app, 7, Crops.TREAT, "", "2026-05-02", "product", "Fungicid; \"Ș\" ăîâț", "subst", "azoxistrobin 250 g/l", "type", "fungicide", "dose", "0.8", "unit", "l/ha",
				"phi", "14", "wx", "bun de stropit", "wT", "18.5", "wW", "7", "wH", "65", "wD", "4.2", "wR", "0");
		CropShotTest.ev(app, 7, Crops.IRRIG, "", "2026-06-10", "mm", "12.5", "m3", "562", "note", "seara; aspersiune");
		CropShotTest.ev(app, 7, Crops.MEAS, "", "2025-05-20", "rain", "8.4", "soil", "31", "seen", "frost,hail");
		CropShotTest.ev(app, 7, Crops.NOTE, "B", "2026-06-11", "text", "-3 plante, \"test\"");
		CropShotTest.ev(app, 7, Crops.SOW, "", "2025-10-08", "crop", "wheat", "type", "0", "variety", "Glosa");
		CropShotTest.ev(app, 7, Crops.HARVEST, "", "2025-07-12", "crop", "wheat", "variety", "Glosa", "sow", "2024-10-12", "tha", "5.8", "t", "26.1", "ha", "4.5", "note", "umiditate 14%");
		for (int k = 0; k < 1200; k++) CropShotTest.ev(app, 8, Crops.NOTE, "", "2026-01-01", "text", "n" + k);
		StringBuilder kept = new StringBuilder();
		for (String d = "2024-10-12"; d.compareTo("2025-07-12") <= 0; d = Agro.plus(d, 1)) kept.append(d).append("\t20.5\t9\t1.5\n");
		Fetcher.write(app, "crop-7-days.txt", kept.toString());
		Lang.apply(app);

		// the tables
		byte[] zip = CropStore.fullExport(app, Parcels.get(app, 7));
		FileOutputStream f = new FileOutputStream(out + ".zip");
		f.write(zip);
		f.close();
		Map<String, String> t = unzip(zip);
		check(t.size() == 7, "seven tables " + t.keySet());
		for (Map.Entry<String, String> e : t.entrySet()) {
			columns(e.getKey(), e.getValue());
			System.out.println("DBG ---- " + e.getKey());
			String[] l = e.getValue().split("\r\n");
			for (int i = 0; i < Math.min(l.length, 8); i++) System.out.println("DBG " + l[i]);
		}
		if (Tr.ro()) {
			check(t.get("tratamente.csv").contains("\"Fungicid; \"\"Ș\"\" ăîâț\";azoxistrobin 250 g/l;Fungicid;0,8;l/ha;14;bun de stropit;18,5;7;65;4,2;0"), "treatment line");
			check(t.get("irigari.csv").contains("2026-06-10;;12,5;562;\"seara; aspersiune\""), "irrigation line");
			check(t.get("zile-meteo.csv").contains("2024-10-12;20,5;9;1,5"), "day line");
			check(t.get("recolte.csv").contains("2025-07-12;;Grâu;Glosa;2024-10-12;5,8;26,1;4,5;umiditate 14%"), "harvest line");
			check(t.get("sezoane.csv").contains(";2024-10-12;2025-07-12;274;274;5,8;"), "season line");
			check(t.get("jurnal.csv").contains("brumă, grindină"), "seen");
		}
		check(columns("log", unzip(FullExport.zip(FullExport.tables("P", CropStore.events(app, 8), null, null))).values().iterator().next()) == 1201, "1200 records");
		check(FullExport.fileName("Tarla 4/2 \"a\"", "2026-12-26").matches("Tarla-4-2-a-(date|data)-2026-12-26\\.zip"), FullExport.fileName("Tarla 4/2 \"a\"", "2026-12-26"));
		// a parcel with nothing: only the history's start
		Parcels.Parcel empty = new Parcels.Parcel();
		empty.id = 9;
		empty.name = "Gol";
		empty.lat = 44;
		empty.lon = 27;
		Parcels.put(app, empty);
		CropStore.state(app, empty);
		check(CropStore.fullExport(app, empty) == null, "nothing to export");

		// the two windows
		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("open", "stats").putExtra("id", 7L).putExtra("dark", dark));
		a = ctl.get();
		size();
		ctl.setup();
		ShadowLooper.idleMainLooper();
		for (boolean l : new boolean[] { false, true }) {
			land = l;
			size();
			a.onConfigurationChanged(a.getResources().getConfiguration());
			ShadowLooper.idleMainLooper();
			tap("PDF · CSV");
			AlertDialog ask = ShadowAlertDialog.getLatestAlertDialog();
			check(ask.getListView().getAdapter().getCount() == 3, "three choices");
			dialog(ask, "1-ask" + (l ? "-l" : ""));
			org.robolectric.Shadows.shadowOf(ask).clickOnItem(2);
			ShadowLooper.idleMainLooper();
			AlertDialog saved = ShadowAlertDialog.getLatestAlertDialog();
			check(saved != ask, "saved window: " + Fetcher.read(a, "log.txt"));
			dialog(saved, "2-saved" + (l ? "-l" : ""));
			saved.dismiss();
		}
		System.out.println("OK export");
	}
}
