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
 * v3.025.01: "What's new" (About › What's new): the whole card, and the details page, as long pictures. -Dsizes=a54,small,tablet -Dts -Ddark -Dout [-Dlang]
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

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		for (String size : System.getProperty("sizes", "a54").split(",")) for (int land = 0; land < 2; land++) {
			int dw = size.equals("small") ? 320 : 384, dh = size.equals("small") ? 568 : 832;
			w = 3 * (land == 1 ? dh : dw);
			h = 3 * (land == 1 ? dw : dh);
			String lang = System.getProperty("lang", "ro");
			Locale.setDefault(new Locale(lang));
			RuntimeEnvironment.setQualifiers(lang + "-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land == 1 ? "land" : "port") + "-xxhdpi");
			name = size + (land == 1 ? "-land" : "-port");
			Activity plain = Robolectric.buildActivity(Activity.class).setup().get();
			TextSize.set(plain, Float.parseFloat(System.getProperty("ts", "1")), false);
			Fetcher.prefs(plain).edit().putBoolean("dark", dark).commit();
			ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
			m.invoke(c.get().getAssets(), System.getProperty("apk"));
			a = c.create().visible().get();
			top = (ViewGroup) get(a, "tourRoot");
			((WeatherView) get(a, "view")).screen.dark = dark;
			settle(4);
			TextSize.set(a, Float.parseFloat(System.getProperty("ts", "1")), false);
			call(a, "about", new Class<?>[0]);
			settle(6);
			find(top, ro.meteoalarm.android.core.Tr.t("What's new", "Ce e nou")).performClick();
			settle(6);
			shot("screen");
			whole("news");
			TextView more = find((View) get(get(a, "sheet"), "rich"), ro.meteoalarm.android.core.Tr.t("See all details", "Vezi toate"));
			if (more != null) {
				more.performClick();
				settle(6);
				whole("details");
			}
			List<TextView> l = new ArrayList<TextView>();
			all((View) get(get(a, "sheet"), "rich"), TextView.class, l);
		}
		System.out.println("OK news");
	}
}
