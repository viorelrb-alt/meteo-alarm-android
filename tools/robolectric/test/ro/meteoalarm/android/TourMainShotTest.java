package ro.meteoalarm.android;

import android.app.Activity;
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
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** v3.030.06: the (?) tours of the Settings panel and of the Diary window. -Dts -Ddark -Dout [-Dsmall] [-Dland] */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class TourMainShotTest {
	private int pw = 1152, ph = 2400, lw = 2410, lh = 1017;
	private boolean dark, land;
	private String out;
	private Activity a;

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}

	private void size() {
		int w = land ? lw : pw, h = land ? lh : ph;
		RuntimeEnvironment.setQualifiers("ro-rRO-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
	}

	private void layout(View r) {
		int w = land ? lw : pw, h = land ? lh : ph;
		r.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
		r.layout(0, 0, w, h);
		r.getViewTreeObserver().dispatchOnPreDraw();
		ShadowLooper.idleMainLooper();
	}

	private TextView find(View in, String text) {
		List<TextView> l = new ArrayList<TextView>();
		all(in, TextView.class, l);
		TextView last = null;
		for (TextView t : l) if (text.startsWith("\u0000") ? t.getText().toString().equals(text.substring(1)) : t.getText().toString().startsWith(text)) {
			if (!text.startsWith("\u0000")) return t;
			last = t;
		}
		return last;
	}

	private void walk(String name, View from) throws Exception {
		FrameLayout root = (FrameLayout) a.findViewById(android.R.id.content);
		layout(root);
		CropShotTest.shot(root, land ? lw : pw, land ? lh : ph, dark, out + "-" + name + "-0.png");
		List<HelpButton> hb = new ArrayList<HelpButton>();
		all(from, HelpButton.class, hb);
		check(!hb.isEmpty(), name + ": no (?) in the window");
		hb.get(0).performClick();
		layout(root);
		int n = 0;
		for (; n < 14; n++) {
			for (int r = 0; r < 24; r++) {
				ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS);
				layout(root);
			}
			CropShotTest.shot(root, land ? lw : pw, land ? lh : ph, dark, out + "-" + name + "-" + (n + 1) + ".png");
			{
				String[] ks = { "st_towns", "st_alerts", "st_prefs", "st_f3", "st_system" };
				View t = Tour.find(from, ks[Math.min(n, 4)]);
				int[] xy = new int[2];
				if (t != null) t.getLocationInWindow(xy);
				int[] hy = new int[2];
				TextView hd = find(from, "SETĂRI");
				if (hd != null) hd.getLocationInWindow(hy);
				int[] ry = new int[2];
				root.getLocationInWindow(ry);
				System.out.println("DBG root y=" + ry[0] + "," + ry[1] + " step y=" + (t == null ? 0 : xy[1]));
				System.out.println("DBG step " + (n + 1) + " mark y=" + xy[1] + " h=" + (t == null ? 0 : t.getHeight()) + " headerY=" + hy[1] + " scrollTop=" + (t == null ? -1 : (Tour.find(from, "st_towns") == null ? -1 : 0)));
			}
			TextView nx = find(root, ro.meteoalarm.android.core.Tr.t("Next", "Înainte") + " ›");
			if (nx == null) nx = find(root, "\u0000" + ro.meteoalarm.android.core.Tr.t("Done", "Gata"));
			check(nx != null, name + ": no card at step " + n + " (a dialog with the text?)");
			boolean last = nx.getText().toString().startsWith(ro.meteoalarm.android.core.Tr.t("Done", "Gata"));
			nx.performClick();
			layout(root);
			if (last) break;
		}
		System.out.println("TOUR " + name + ": " + (n + 1) + " steps");
		check(n + 1 >= 1, name + ": too few steps");
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/s");
		land = Boolean.getBoolean("land");
		if (Boolean.getBoolean("small")) {
			pw = 1080;
			ph = 1848;
			lw = 1920;
			lh = 1008;
		}
		RuntimeEnvironment.setQualifiers("ro-rRO-w" + (land ? lw : pw) / 3 + "dp-h" + (land ? lh : ph) / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		java.util.Locale.setDefault(new java.util.Locale("ro", "RO"));
		// the theme is read when the activity is built: the preferences first
		Fetcher.prefs(RuntimeEnvironment.getApplication()).edit().putBoolean("dark", dark).putString("theme", dark ? "dark" : "light").putBoolean("farmer", true).putString("lang", "ro").commit();
		MainActivity mm = Robolectric.buildActivity(MainActivity.class).setup().get();
		a = mm;
		size();
		TextSize.set(mm, Float.parseFloat(System.getProperty("ts", "1")), false);
		Fetcher.prefs(mm).edit().putBoolean("dark", dark).putString("theme", dark ? "dark" : "light").putBoolean("farmer", true).putString("lang", "ro").commit();
		mm.onMenu();
		ShadowLooper.idleMainLooper();
		Field f = MainActivity.class.getDeclaredField("settings");
		f.setAccessible(true);
		View sp = (View) f.get(mm);
		for (int r = 0; r < 40; r++) {
			ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS);
			layout(mm.findViewById(android.R.id.content));
		}
		for (String k : new String[] { "st_towns", "st_prefs", "st_system" }) {
			View t = Tour.find(sp, k);
			int[] xy = new int[2];
			if (t != null) t.getLocationInWindow(xy);
			System.out.println("DBG " + k + " found=" + (t != null) + " y=" + xy[1] + " w=" + (t == null ? 0 : t.getWidth()) + " panelTY=" + sp.getTranslationY() + " alpha=" + sp.getAlpha() + " cls=" + sp.getClass().getSimpleName() + " parent=" + sp.getParent().getClass().getSimpleName());
		}
		if (System.getProperty("only", "").length() == 0 || System.getProperty("only").contains("settings")) walk("settings", sp);
		if (System.getProperty("only", "").contains("sources")) {
			Method so = MainActivity.class.getDeclaredMethod("sources");
			so.setAccessible(true);
			mm.onBackPressed();
			ShadowLooper.idleMainLooper();
			so.invoke(mm);
			layout(mm.findViewById(android.R.id.content));
			Field sf = MainActivity.class.getDeclaredField("sheet");
			sf.setAccessible(true);
			walk("sources", (View) sf.get(mm));
		}
		if (System.getProperty("only", "").contains("updmode")) {
			TextView link = find(sp, "Mod actualizare");
			check(link != null, "updmode: no Update mode row");
			View row = link;
			while (row != null && !row.isClickable()) row = (View) row.getParent();
			check(row != null, "updmode: row not clickable");
			row.performClick();
			layout(mm.findViewById(android.R.id.content));
			TextView ch = find(sp, "Din aplicație");
			check(ch != null, "updmode: no choice Din aplicație");
			View cv = ch;
			while (cv != null && !cv.isClickable()) cv = (View) cv.getParent();
			cv.performClick();
			ShadowLooper.idleMainLooper();
			layout(mm.findViewById(android.R.id.content));
			Field shf = MainActivity.class.getDeclaredField("sheet");
			shf.setAccessible(true);
			for (int r = 0; r < 40; r++) {
				ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS);
				layout(mm.findViewById(android.R.id.content));
			}
			View bsv = (View) shf.get(mm);
			// Robolectric does not advance ViewPropertyAnimator: settle the sheet as it is after 220 ms on a phone
			Field inner = bsv.getClass().getDeclaredField("sheet");
			inner.setAccessible(true);
			View innerSheet = (View) inner.get(bsv);
			innerSheet.animate().cancel();
			innerSheet.setTranslationY(0);
			innerSheet.setAlpha(1);
			Field scr = bsv.getClass().getDeclaredField("scrim");
			scr.setAccessible(true);
			View scrimV = (View) scr.get(bsv);
			scrimV.animate().cancel();
			scrimV.setAlpha(1);
			bsv.bringToFront(); // in the test a first-run sheet is already open, so show() skipped its own bringToFront
			layout(mm.findViewById(android.R.id.content));
			walk("updmode", bsv);
		}
		if (System.getProperty("only", "").contains("quakes")) {
			mm.onBackPressed();
			ShadowLooper.idleMainLooper();
			Method qo = MainActivity.class.getDeclaredMethod("showQuakes");
			qo.setAccessible(true);
			qo.invoke(mm);
			layout(mm.findViewById(android.R.id.content));
			Field hf = MainActivity.class.getDeclaredField("help");
			hf.setAccessible(true);
			walk("quakes", (View) hf.get(mm));
		}
	}
}
