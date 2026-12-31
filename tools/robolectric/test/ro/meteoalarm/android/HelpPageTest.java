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
 * v3.023: the new Help. Draws each tab, opens "Details", searches, and presses every "Show me" / "Start" button: the
 * tutorial must open at its step and Help must come back on the same card. -Dsizes=a54,small,tablet -Dts -Ddark -Dout [-Dlang]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class HelpPageTest {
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

	private List<TextView> buttons() {
		List<TextView> l = new ArrayList<TextView>(), o = new ArrayList<TextView>();
		try {
			all((View) get(get(a, "help"), "list"), TextView.class, l);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		for (TextView t : l) if (t.getText().toString().startsWith("▶ ")) o.add(t);
		return o;
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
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
			Fetcher.prefs(plain).edit().putBoolean("dark", dark).commit();
			ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
			m.invoke(c.get().getAssets(), System.getProperty("apk"));
			a = c.create().visible().get();
			top = (ViewGroup) get(a, "tourRoot");
			((WeatherView) get(a, "view")).screen.dark = dark;
			settle(4);
			TextSize.set(a, Float.parseFloat(System.getProperty("ts", "1")), false); // the first start resets the settings
			call(a, "help", new Class<?>[0]);
			settle(6);
			HelpPanel help = (HelpPanel) get(a, "help");
			System.out.println("DBG " + name + " text size " + get(help, "ts"));
			shot("start");
			ScrollView sv = (ScrollView) get(help, "scroll");
			sv.scrollTo(0, 100000);
			settle(2);
			shot("start-end");
			List<?> tabs = (List<?>) get(help, "tabViews");
			System.out.println("DBG " + name + " tabs " + tabs.size() + ", scroll height " + sv.getHeight());
			int pressed = 0;
			for (int k = 0; k < tabs.size(); k++) {
				((View) tabs.get(k)).performClick();
				settle(3);
				if (k > 0) shot("tab" + k);
				int n = "false".equals(System.getProperty("press")) ? 0 : buttons().size();
				for (int j = 0; j < n; j++) {
					TextView b = buttons().get(j);
					b.requestRectangleOnScreen(new android.graphics.Rect(0, 0, b.getWidth(), b.getHeight()), true);
					settle(2);
					int y = topOf(b, sv) - sv.getScrollY();
					Shadows.shadowOf(a).getNextStartedActivityForResult();
					b.performClick();
					settle(10);
					pressed++;
					org.robolectric.shadows.ShadowActivity.IntentForResult in = Shadows.shadowOf(a).getNextStartedActivityForResult();
					Object demo = get(a, "demo");
					Tour t = demo == null ? null : (Tour) get(demo, "tour");
					if (in != null) {
						String mark = in.intent.getStringExtra("tourAt");
						farm(mark, c);
						call(a, "onActivityResult", new Class<?>[] { int.class, int.class, Intent.class }, in.requestCode, 0, null);
					} else if (t != null && t.active()) {
						List<?> steps = (List<?>) get(t, "steps");
						Tour.Step s = (Tour.Step) steps.get(t.step());
						System.out.println("DBG tab " + k + " button " + j + " -> step " + (t.step() + 1) + " " + s.title);
						if (pressed == 4 || pressed == 6) shot("demo" + pressed);
						call(a, "onBackPressed", new Class<?>[0]);
					} else fail("tab " + k + " button " + j + ": no tutorial");
					settle(8);
					if (!help.isOpen()) fail("Help did not come back after tab " + k + " button " + j);
					else {
						if (((Integer) get(help, "shown")) != k) fail("back on tab " + get(help, "shown") + " not " + k);
						b = buttons().get(j);
						int now = topOf(b, sv) - sv.getScrollY();
						if (Math.abs(now - y) > 30) fail("back at " + now + " not " + y + " (tab " + k + " button " + j + ")");
						if (pressed == 6) shot("back");
					}
				}
			}
			System.out.println("DBG " + name + " buttons pressed " + pressed);
			// Details and search
			((View) tabs.get(1)).performClick();
			settle(3);
			List<TextView> l = new ArrayList<TextView>();
			all((View) get(help, "list"), TextView.class, l);
			for (TextView t : l) if (t.getText().toString().endsWith("▾")) {
				t.performClick();
				break;
			}
			settle(3);
			shot("details");
			((TextView) get(help, "query")).setText(System.getProperty("find", "auto blocker"));
			settle(12);
			System.out.println("DBG " + name + " search: " + ((TextView) get(help, "found")).getText() + " tab " + get(help, "shown"));
			shot("search");
			c.pause().stop().destroy();
		}
		if (bad > 0) throw new AssertionError(bad + " problems");
		System.out.println("OK help");
	}

	private static int topOf(View v, View upTo) {
		int y = 0;
		while (v != null && v != ((ViewGroup) upTo).getChildAt(0)) {
			y += v.getTop();
			v = (View) v.getParent();
		}
		return y;
	}

	private int farmed;

	private void farm(String mark, ActivityController<MainActivity> main) throws Exception {
		ActivityController<FarmActivity> c = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark).putExtra("tour", true).putExtra("tourAt", mark));
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(c.get().getAssets(), System.getProperty("apk"));
		Activity f = c.create().visible().get();
		ViewGroup old = top;
		top = (ViewGroup) ((ViewGroup) f.findViewById(android.R.id.content)).getChildAt(0);
		settle(10);
		Object demo = get(f, "demo");
		Tour t = (Tour) get(demo, "tour");
		Tour.Step s = (Tour.Step) ((List<?>) get(t, "steps")).get(t.step());
		System.out.println("DBG farmer '" + mark + "' -> step " + (t.step() + 1) + " " + s.title + " / " + s.mark);
		// v3.032.03 (Viorel 31.12): the guide's "Show me" starts at step 1, on purpose
		if (mark.length() > 0 && !mark.equals("guide") && !s.mark.equals(mark.split("/")[0])) fail("farmer step " + s.mark + " not " + mark);
		if (farmed++ == 2) shot("farmer");
		c.pause().stop().destroy();
		top = old;
	}
}
