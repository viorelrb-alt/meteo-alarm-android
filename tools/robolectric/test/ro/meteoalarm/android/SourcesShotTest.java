package ro.meteoalarm.android;

import android.app.Activity;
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
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** v2.349: the real MainActivity's About and its "Sources and licences" page. -Dw -Dh -Dts -Ddark -Dlang -Dout */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class SourcesShotTest {
	private int w, h;
	private boolean dark;

	private static Object field(Object o, Class<?> c, String n) throws Exception {
		Field f = c.getDeclaredField(n);
		f.setAccessible(true);
		return f.get(o);
	}

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (v.getVisibility() != View.VISIBLE) return;
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	private void lay(View v) {
		for (int k = 0; k < 3; k++) {
			v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
			v.layout(0, 0, w, h);
			ShadowLooper.idleMainLooper();
		}
	}

	private void shot(BottomSheet s, String out, int y) throws Exception {
		lay(s);
		List<ScrollView> sc = new ArrayList<ScrollView>();
		all(s, ScrollView.class, sc);
		sc.get(0).scrollTo(0, y);
		((View) field(s, BottomSheet.class, "sheet")).setTranslationY(0);
		Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(b);
		c.drawColor(dark ? 0xFF10141C : 0xFFB9C6D8);
		s.draw(c);
		FileOutputStream f = new FileOutputStream(out);
		b.compress(Bitmap.CompressFormat.PNG, 100, f);
		f.close();
	}

	private static void tap(BottomSheet s, String text) {
		List<TextView> l = new ArrayList<TextView>();
		all(s, TextView.class, l);
		for (TextView t : l) if (t.getText().toString().equals(text)) {
			t.performClick();
			ShadowLooper.idleMainLooper();
			return;
		}
		throw new AssertionError("no " + text);
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		w = Integer.getInteger("w", 1080);
		h = Integer.getInteger("h", 2340);
		dark = Boolean.getBoolean("dark");
		String lang = System.getProperty("lang", "ro"), out = System.getProperty("out", "/tmp/src");
		RuntimeEnvironment.setQualifiers("w" + w / 3 + "dp-h" + h / 3 + "dp-" + (w > h ? "land" : "port") + "-xxhdpi");
		RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().widthPixels = w;
		RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().heightPixels = h;
		Fetcher.prefs(RuntimeEnvironment.getApplication()).edit().putString("theme", dark ? "dark" : "light").putString("lang", lang)
				.putBoolean("welcomed", true).putString("seenVersion", "2.349").commit();
		org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager())
				.getInternalMutablePackageInfo(RuntimeEnvironment.getApplication().getPackageName()).versionName = "2.349";
		BottomSheet.probe = true;
		Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
		ShadowLooper.idleMainLooper();
		TextSize.set(a, Float.parseFloat(System.getProperty("ts", "1")), false);
		Method about = MainActivity.class.getDeclaredMethod("about");
		about.setAccessible(true);
		about.invoke(a);
		ShadowLooper.idleMainLooper();
		BottomSheet s = (BottomSheet) field(a, MainActivity.class, "sheet");
		shot(s, out + "-1about.png", 0);
		tap(s, ro.meteoalarm.android.core.Tr.t("Open", "Deschide"));
		shot(s, out + "-2top.png", 0);
		List<ScrollView> sc = new ArrayList<ScrollView>();
		all(s, ScrollView.class, sc);
		int total = sc.get(0).getChildAt(0).getHeight(), page = sc.get(0).getHeight() - sc.get(0).getPaddingBottom();
		int n = 3;
		for (int y = page; y < total; y += page) shot(s, out + "-" + n++ + "more.png", y);
		System.out.println("pages " + (n - 2) + " text height " + total);
		// back to About, then the change log and back again: the box must go and return
		tap(s, ro.meteoalarm.android.core.Tr.t("About", "Despre"));
		shot(s, out + "-9back.png", 0);
		tap(s, ro.meteoalarm.android.core.Tr.t("What's new", "Ce e nou"));
		shot(s, out + "-9news.png", 0);
		tap(s, ro.meteoalarm.android.core.Tr.t("About", "Despre"));
		shot(s, out + "-9again.png", 0);
	}
}
