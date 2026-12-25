package ro.meteoalarm.android;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class ShotTest {
	static void shot(Dialog d, int w, int h, String out) throws Exception {
		ShadowLooper.idleMainLooper();
		View v = d.getWindow().getDecorView();
		v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
		v.layout(0, 0, w, h);
		ShadowLooper.idleMainLooper();
		v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
		v.layout(0, 0, w, h);
		Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(b);
		c.drawColor(0xFFDDE3EE);
		v.draw(c);
		FileOutputStream f = new FileOutputStream(out);
		b.compress(Bitmap.CompressFormat.PNG, 100, f);
		f.close();
	}

	@Test
	public void run() throws Exception {
		String apk = System.getProperty("apk");
		Activity a = Robolectric.buildActivity(Activity.class).setup().get();
		Context ctx = a;
		AssetManager am = ctx.getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		System.out.println("addAssetPath " + m.invoke(am, apk));
		System.out.println("asset " + am.open("villages.txt").available());
		File src = new File(ctx.getFilesDir(), "places-src");
		src.mkdirs();
		Files.copy(new File("../../dist/locuri/index.txt").toPath(), new File(src, "index.txt").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		Files.copy(new File("../../dist/locuri/villages-ro.txt.gz").toPath(), new File(src, "villages-ro.txt.gz").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		ctx.getSharedPreferences("x", 0);
		float dens = Float.parseFloat(System.getProperty("dens", "2.75"));
		int w = Integer.parseInt(System.getProperty("w", "1080")), h = Integer.parseInt(System.getProperty("h", "2340"));
		boolean dark = Boolean.getBoolean("dark");
		String out = System.getProperty("out", "/tmp/shot");
		ctx.getResources().getDisplayMetrics().widthPixels = w; ctx.getResources().getDisplayMetrics().heightPixels = h;
		RuntimeEnvironment.setQualifiers("w" + (int) (w / dens) + "dp-h" + (int) (h / dens) + "dp-" + (w > h ? "land" : "port") + "-xxhdpi");
		TextSize.set(ctx, Float.parseFloat(System.getProperty("ts", "1")), false);
		File pl = new File(ctx.getFilesDir(), "places");
		pl.mkdirs();
		java.util.zip.ZipFile zf = new java.util.zip.ZipFile(apk);
		java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(zf.getInputStream(zf.getEntry("assets/villages.txt")), "UTF-8"));
		StringBuilder sb = new StringBuilder();
		String ln;
		for (int i = 0; i < 400 && (ln = br.readLine()) != null; i++) sb.append(ln).append('\n');
		for (String q : new String[] { "nl", "fr" }) Files.write(new File(pl, q + ".txt").toPath(), sb.toString().getBytes("UTF-8"));
		ctx.getSharedPreferences("x", 0);
		ro.meteoalarm.android.Fetcher.prefs(ctx).edit().putBoolean("plKeep_nl", true).apply();
		java.util.List<String[]> rows = new java.util.ArrayList<String[]>();
		rows.add(new String[] { "it", "new", "2026-12-24", "2026-12-25" });
		rows.add(new String[] { "fr", "err", "", "" });
		Places.report = new Places.Report("done", rows, null);
		ListsPanel p = new ListsPanel(ctx, dark, Typeface.DEFAULT, Typeface.DEFAULT_BOLD, null);
		p.show();
		Dialog main = ShadowDialog.getLatestDialog();
		shot(main, w, h, out + "-1main.png");
		Method pk = ListsPanel.class.getDeclaredMethod("pick");
		pk.setAccessible(true);
		pk.invoke(p);
		Dialog pick = ShadowDialog.getLatestDialog();
		String qq = System.getProperty("q", "");
		if (qq.length() > 0) {
			android.widget.EditText et = find(pick.getWindow().getDecorView());
			if (et != null) et.setText(qq);
			org.robolectric.shadows.ShadowLooper.idleMainLooper();
		}
		shot(pick, w, h, out + "-2pick.png");
		// v2.347: two countries ticked, so the download button (over the end of the list) is drawn too
		java.lang.reflect.Field ch = ListsPanel.class.getDeclaredField("chosen"), fp = ListsPanel.class.getDeclaredField("fillPicker");
		ch.setAccessible(true);
		fp.setAccessible(true);
		@SuppressWarnings("unchecked")
		java.util.Set<String> chosen = (java.util.Set<String>) ch.get(p);
		chosen.add("de");
		chosen.add("es");
		((Runnable) fp.get(p)).run();
		shot(ShadowDialog.getLatestDialog(), w, h, out + "-3tick.png"); // the sheet may have been built again
		pick.dismiss();
		ShadowLooper.idleMainLooper();
		if (Boolean.getBoolean("large")) {
			TextSize.set(ctx, 1.5f, false);
		}
	}

	static void turn(Context ctx, int w, int h, float dens, boolean land) {
		int a = land ? h : w, b = land ? w : h;
		RuntimeEnvironment.setQualifiers("w" + (int) (a / dens) + "dp-h" + (int) (b / dens) + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		ctx.getResources().getDisplayMetrics().widthPixels = a;
		ctx.getResources().getDisplayMetrics().heightPixels = b;
	}
	private static android.widget.EditText find(android.view.View v) {
		if (v instanceof android.widget.EditText) return (android.widget.EditText) v;
		if (v instanceof android.view.ViewGroup) {
			android.view.ViewGroup g = (android.view.ViewGroup) v;
			for (int i = 0; i < g.getChildCount(); i++) {
				android.widget.EditText e = find(g.getChildAt(i));
				if (e != null) return e;
			}
		}
		return null;
	}
}
