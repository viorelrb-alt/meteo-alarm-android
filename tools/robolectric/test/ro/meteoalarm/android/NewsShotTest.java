package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Intent;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v3.029: "What's new" (after an update and in About) and the update window: the short text, then "Details"; the buttons stay on
 * the screen, also after turning it. -Dsizes=a54,small,tablet -Dts -Ddark -Dout [-Dlang]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class NewsShotTest {
	private Activity a;
	private ViewGroup top;
	private int w, h, bad;
	private boolean dark;
	private String name;

	private static Object get(Object o, String f) throws Exception {
		Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		return x.get(o);
	}

	private static Object call(Object o, String f, Class<?>[] c, Object... v) throws Exception {
		Method m = o.getClass().getDeclaredMethod(f, c);
		m.setAccessible(true);
		return m.invoke(o, v);
	}

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (v.getVisibility() != View.VISIBLE) return;
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	private void settle(int n) {
		for (int i = 0; i < n; i++) {
			top.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
			top.layout(0, 0, w, h);
			ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS);
		}
		top.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
		top.layout(0, 0, w, h);
	}

	private void shot(String n) throws Exception {
		if (Boolean.getBoolean("fit")) FitAudit.run(name + " " + n, top, new int[] { 0 });
		if ("false".equals(System.getProperty("shots"))) return;
		Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(b);
		c.drawColor(ro.meteoalarm.android.core.Theme.page(dark) | 0xFF000000);
		top.draw(c);
		FileOutputStream f = new FileOutputStream(System.getProperty("out") + "-" + name + "-" + n + ".png");
		Bitmap.createScaledBitmap(b, w / 2, h / 2, true).compress(Bitmap.CompressFormat.PNG, 100, f);
		f.close();
	}

	private void fail(String s) {
		bad++;
		System.out.println("DBG FAIL " + name + ": " + s);
	}

	private void whole(String n) throws Exception {
		View rich = (View) get(get(a, "sheet"), "rich");
		View sheet = (View) get(a, "sheet");
		Bitmap b = Bitmap.createBitmap(rich.getWidth(), rich.getHeight(), Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(b);
		c.drawColor(ro.meteoalarm.android.core.Theme.card(dark) | 0xFF000000);
		rich.draw(c);
		FileOutputStream f = new FileOutputStream(System.getProperty("out") + "-" + name + "-" + n + "-long.png");
		b.compress(Bitmap.CompressFormat.PNG, 100, f);
		f.close();
		System.out.println("DBG " + name + " " + n + " " + b.getWidth() + "x" + b.getHeight());
	}

	private TextView find(View root, String start) {
		List<TextView> l = new ArrayList<TextView>();
		all(root, TextView.class, l);
		for (TextView t : l) if (t.getText().toString().startsWith(start)) return t;
		return null;
	}

	/** Every visible button is wholly on the screen, on one row, not cut. */
	private void buttons(String n) throws Exception {
		List<android.widget.Button> l = new ArrayList<android.widget.Button>();
		all((View) get(a, "sheet"), android.widget.Button.class, l);
		StringBuilder b = new StringBuilder();
		for (android.widget.Button x : l) {
			android.graphics.Rect r = new android.graphics.Rect(0, 0, x.getWidth(), x.getHeight());
			top.offsetDescendantRectToMyCoords(x, r);
			b.append(" [").append(x.getText()).append(' ').append(Math.round(x.getTextSize() / 3)).append("px]");
			if (r.left < 0 || r.right > w || r.top < 0 || r.bottom > h || x.getWidth() <= 0) fail(n + " button off the screen: " + x.getText() + " " + r);
			android.text.Layout y = x.getLayout();
			if (y != null && x.getPaint().measureText(x.getText().toString()) > x.getWidth() - x.getPaddingLeft() - x.getPaddingRight() + 3) fail(n + " button text cut: " + x.getText());
		}
		System.out.println("DBG " + name + " " + n + b);
	}

	private android.widget.Button button(String... labels) {
		List<android.widget.Button> l = new ArrayList<android.widget.Button>();
		try {
			all((View) get(a, "sheet"), android.widget.Button.class, l);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		for (android.widget.Button x : l) for (String s : labels) if (x.getText().toString().equals(s)) return x;
		return null;
	}

	private String allText() throws Exception {
		List<TextView> l = new ArrayList<TextView>();
		all((View) get(a, "sheet"), TextView.class, l);
		StringBuilder b = new StringBuilder();
		for (TextView t : l) b.append(t.getText()).append('\n');
		return b.toString();
	}

	private void turn() throws Exception {
		int t = w;
		w = h;
		h = t;
		RuntimeEnvironment.setQualifiers("+w" + w / 3 + "dp-h" + h / 3 + "dp-" + (w > h ? "land" : "port"));
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
		top.requestLayout();
		settle(8);
	}

	/** v3.029.01: "Aa" at the top, and "About" and "Details" side by side below. */
	private void oneRow(String n) throws Exception {
		Object sheet = get(a, "sheet");
		if (button("Aa") == null || button("Aa").getParent() != get(sheet, "head")) fail(n + " Aa is not at the top");
		if (((View) get(sheet, "row2")).getVisibility() == View.VISIBLE) fail(n + " the buttons are on two lines");
	}

	/** Opens "Details", checks it, turns the screen and back, closes it again. */
	private void toggle(String n, String mustFull) throws Exception {
		String d = ro.meteoalarm.android.core.Tr.t("Details", "Detalii"), hd = ro.meteoalarm.android.core.Tr.t("Hide details", "Ascunde detaliile");
		buttons(n + "-short");
		shot(n + "-short");
		if (button(d) == null) {
			fail(n + ": no Details button");
			return;
		}
		if (allText().contains(mustFull)) fail(n + ": the full list shows before Details");
		button(d).performClick();
		settle(8);
		if (button(hd) == null) fail(n + ": no Hide details button");
		if (!allText().contains(mustFull)) fail(n + ": the full list is missing: " + mustFull);
		buttons(n + "-full");
		shot(n + "-full");
		turn();
		buttons(n + "-turned");
		shot(n + "-turned");
		if (button(hd) == null) fail(n + ": Details closed by turning");
		turn();
		buttons(n + "-back");
		button(hd).performClick();
		settle(8);
		if (allText().contains(mustFull)) fail(n + ": Hide details did not hide");
		buttons(n + "-again");
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		android.content.pm.PackageInfo pi = Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager()).getInternalMutablePackageInfo(RuntimeEnvironment.getApplication().getPackageName());
		pi.versionName = "3.029.01";
		pi.versionCode = 285;
		BottomSheet.probe = true;
		for (String size : System.getProperty("sizes", "a54").split(",")) for (int land = 0; land < 2; land++) {
			int dw = size.equals("small") ? 320 : size.equals("tablet") ? 800 : 384, dh = size.equals("small") ? 568 : size.equals("tablet") ? 1280 : 832;
			w = 3 * (land == 1 ? dh : dw);
			h = 3 * (land == 1 ? dw : dh);
			String lang = System.getProperty("lang", "ro");
			Locale.setDefault(new Locale(lang));
			RuntimeEnvironment.setQualifiers(lang + "-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land == 1 ? "land" : "port") + "-xxhdpi");
			name = size + (land == 1 ? "-land" : "-port");
			Activity plain = Robolectric.buildActivity(Activity.class).setup().get();
			TextSize.set(plain, Float.parseFloat(System.getProperty("ts", "1")), false);
			Fetcher.prefs(plain).edit().putBoolean("dark", dark).putString("seenVersion", "3.028.02").commit();
			ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
			m.invoke(c.get().getAssets(), System.getProperty("apk"));
			a = c.create().visible().get();
			top = (ViewGroup) get(a, "tourRoot");
			((WeatherView) get(a, "view")).screen.dark = dark;
			((ro.meteoalarm.android.core.Screen) ((WeatherView) get(a, "view")).screen).dark = dark;
			settle(4);
			TextSize.set(a, Float.parseFloat(System.getProperty("ts", "1")), false);
			String fullOnly = System.getProperty("full", "Caseta parcelei arată forma ei");

			// 1. After the update (from 3.028.02: only the news of 3.029).
			Field res = MainActivity.class.getDeclaredField("resumed");
			res.setAccessible(true);
			res.set(a, true);
			Fetcher.prefs(a).edit().putString("seenVersion", "3.028.02").commit();
			call(a, "news", new Class<?>[0]);
			settle(8);
			if (allText().matches("(?s).*»[@+*»].*")) fail("raw markers on screen");
			toggle("after", fullOnly);
			call(get(a, "sheet"), "cancel", new Class<?>[0]);
			settle(6);

			// 2. About › What's new, having come from an older version: three functions.
			Fetcher.prefs(a).edit().putString("newsFrom", "2.200").commit();
			call(a, "about", new Class<?>[0]);
			settle(6);
			button(ro.meteoalarm.android.core.Tr.t("What's new", "Ce e nou")).performClick();
			settle(8);
			toggle("about", fullOnly);
			oneRow("about-short");
			button(ro.meteoalarm.android.core.Tr.t("Details", "Detalii")).performClick();
			settle(8);
			oneRow("about-full");
			button(ro.meteoalarm.android.core.Tr.t("Hide details", "Ascunde detaliile")).performClick();
			settle(8);
			button(ro.meteoalarm.android.core.Tr.t("About", "Despre")).performClick();
			settle(6);
			if (button(ro.meteoalarm.android.core.Tr.t("Details", "Detalii")) != null) fail("Details stays in About");
			if (button("Aa") == null || button("Aa").getParent() != get(get(a, "sheet"), "row")) fail("Aa is not back at the bottom in About");
			call(get(a, "sheet"), "cancel", new Class<?>[0]);
			settle(6);

			// 3. The update window, for a made-up next version whose notes carry two versions.
			String notes = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("../../dist/notes-v3.029.md")), "UTF-8")
					.replace("#### v3.029\n", "#### v3.030\n+ Proba: funcție nouă de probă cu un text mai lung, ca să se rupă pe două rânduri.\n* fix\n- Rand complet de proba\n#### v3.029\n");
			ro.meteoalarm.android.core.Release r = ro.meteoalarm.android.core.Release.fromTag("v3.030");
			r.notes = notes;
			Object updater = get(a, "updater");
			call(updater, "checked", new Class<?>[] { ro.meteoalarm.android.core.Release.class, String.class, Exception.class, boolean.class }, r, null, null, true);
			settle(8);
			toggle("update", ro.meteoalarm.android.core.Tr.t("All the news", "Toate noutățile"));
			call(get(a, "sheet"), "cancel", new Class<?>[0]);
			settle(6);
		}
		System.out.println("OK news fails=" + bad);
	}
}
