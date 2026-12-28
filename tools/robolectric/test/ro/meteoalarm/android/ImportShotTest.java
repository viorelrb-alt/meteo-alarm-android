package ro.meteoalarm.android;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.AssetManager;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v3.023.02: the Import window counts the parcels it can add, not the lines of the file (a doubled parcel
 * and a broken line were counted). -Dts -Ddark -Dout [-Dsmall | -Dtablet] [-Dlang=de] [-Dland]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class ImportShotTest {
	/** A good parcel, two more, the first once again and a broken line: 3 parcels. */
	private static final String FILE = "{\"app\":\"meteo-alarm-android\",\"format\":1,\"parcels\":\""
			+ "991001\\tSIM D1\\t44.24\\t27.29\\t0\\t\\twheat\\t0\\t2026-10-10\\n"
			+ "991002\\tSIM D2\\t44.24\\t27.30\\t0\\t\\tmaize\\t1\\t2026-04-10\\n"
			+ "991003\\tSIM D3\\t44.24\\t27.31\\t0\\t\\twheat\\t0\\t\\n"
			+ "991001\\tSIM D1\\t44.24\\t27.29\\t0\\t\\twheat\\t0\\t2026-10-10\\n"
			+ "991004\\tSIM D4\\n\"}";

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	private static String texts(View v) {
		List<TextView> l = new ArrayList<TextView>();
		all(v, TextView.class, l);
		StringBuilder b = new StringBuilder();
		for (TextView t : l) b.append(t.getText()).append(" | ");
		return b.toString();
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		boolean dark = Boolean.getBoolean("dark"), land = Boolean.getBoolean("land");
		String out = System.getProperty("out", "/tmp/imp"), lang = System.getProperty("lang", "ro");
		int w = 1152, h = 2400;
		if (Boolean.getBoolean("tablet")) { w = 2400; h = 3780; }
		if (Boolean.getBoolean("small")) { w = 1080; h = 1848; }
		if (land) { int x = w; w = h; h = x; }
		RuntimeEnvironment.setQualifiers((lang.equals("ro") ? "ro-rRO-" : lang + "-") + "w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		Locale.setDefault(new Locale(lang));
		Activity a = Robolectric.buildActivity(Activity.class).setup().get();
		TextSize.set(a, Float.parseFloat(System.getProperty("ts", "1")), false);
		Fetcher.prefs(a).edit().putBoolean("dark", dark).putString("lang", lang).commit();
		Lang.apply(a);
		org.json.JSONObject o = new org.json.JSONObject(FILE);
		if (System.getProperty("file", "").length() > 0)
			o = new org.json.JSONObject(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(System.getProperty("file"))), "UTF-8"));
		final Backup.Sel[] got = new Backup.Sel[1];
		new BackupPanel(a, dark, Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Regular.ttf"),
				Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Bold.ttf"), null).imports(o, "test", new BackupPanel.Done() {
			public void run(Backup.Sel sel, int b) { got[0] = sel; }
		});
		ShadowLooper.idleMainLooper();
		Dialog d = ShadowDialog.getLatestDialog();
		CropShotTest.shot(d.getWindow().getDecorView(), w, h, dark, out + "-import.png");
		String t = texts(d.getWindow().getDecorView());
		System.out.println("DBG texts " + t);
		System.out.println("DBG what " + Backup.what(a, o)[Backup.PARCELS] + " crops " + Backup.what(a, o)[Backup.CROPS] + " counts " + Backup.counts(a, o)[2]);
		if (System.getProperty("file", "").length() == 0 && (Backup.what(a, o)[Backup.PARCELS] != 3 || Backup.counts(a, o)[2] != 3)) throw new AssertionError("counted");
		List<TextView> l = new ArrayList<TextView>();
		all(d.getWindow().getDecorView(), TextView.class, l);
		for (TextView b : l) if (b.getText().toString().equals(ro.meteoalarm.android.core.Tr.t("Add", "Adaugă"))) b.performClick();
		ShadowLooper.idleMainLooper();
		Backup.apply(a, o, false, got[0]);
		System.out.println("DBG added " + Parcels.real(a).size());
		Backup.apply(a, o, false, got[0]);
		System.out.println("DBG added again " + Parcels.real(a).size());
		Backup.apply(a, o, true, got[0]);
		System.out.println("DBG replaced " + Parcels.real(a).size());
		if (Parcels.real(a).size() != 3) throw new AssertionError("added");
	}
}
