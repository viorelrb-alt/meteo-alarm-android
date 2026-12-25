package ro.meteoalarm.android;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import ro.meteoalarm.android.core.Screen;
import ro.meteoalarm.android.core.Warnings;
import ro.meteoalarm.android.core.Weather;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Locale;

/**
 * v2.344 (Viorel 25.12): every window of the app drawn in landscape, to look for hidden text and oversize buttons.
 * -Dcfg=WxHxTEXTSCALExDARK -Dout=prefix -Dforecast=file [-Donly=a,b]. Density xxhdpi (1920x1080 = a small phone). Not part of the app.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class LandShotTest {
	static Method add;
	static String apk;

	static Object call(Object o, String name) throws Exception {
		Method m = o.getClass().getDeclaredMethod(name);
		m.setAccessible(true);
		return m.invoke(o);
	}

	static <T extends Activity> T start(Class<T> k, Intent i) throws Exception {
		org.robolectric.android.controller.ActivityController<T> c = Robolectric.buildActivity(k, i);
		add.invoke(c.get().getAssets(), apk);
		return k == MainActivity.class ? c.create().get() : c.create().start().resume().visible().get();
	}

	static void unscroll(View v) {
		if (v instanceof android.widget.TextView) {
			android.widget.TextView t = (android.widget.TextView) v;
			if ((t.getGravity() & android.view.Gravity.HORIZONTAL_GRAVITY_MASK) == android.view.Gravity.CENTER_HORIZONTAL) t.setHorizontallyScrolling(false);
		}
		if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) unscroll(((android.view.ViewGroup) v).getChildAt(i));
	}

	static void draw(Activity a, int w, int h, String out) throws Exception {
		View root = ((android.view.ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
		Dialog d = ShadowDialog.getLatestDialog();
		View top = d != null && d.isShowing() ? d.getWindow().getDecorView() : null;
		Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(b);
		for (View v : new View[] { root, top }) {
			if (v == null) continue;
			for (int k = 0; k < 6; k++) {
				v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
				v.layout(0, 0, w, h);
				ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
			}
			v.draw(c);
		}
		FileOutputStream f = new FileOutputStream(out);
		b.compress(Bitmap.CompressFormat.PNG, 100, f);
		f.close();
	}

	@Test
	public void run() throws Exception {
		Locale.setDefault(new Locale("ro", "RO"));
		add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		add.setAccessible(true);
		apk = System.getProperty("apk");
		add.invoke(RuntimeEnvironment.getApplication().getAssets(), apk);
		String[] q = System.getProperty("cfg").split("x");
		int w = Integer.parseInt(q[0]), h = Integer.parseInt(q[1]);
		boolean dark = q[3].equals("1");
		RuntimeEnvironment.setQualifiers("ro-rRO-" + "sw" + h / 3 + "dp-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (w > h ? "land" : "port") + (dark ? "-night" : "-notnight") + "-xxhdpi");
		BottomSheet.probe = true;
		String all = "main,settings,log,help,news,about,quakes,lang,theme,perm,compass,test,places,parcels,widget";
		for (String sc : System.getProperty("only", all).split(",")) {
			try {
				Fetcher.prefs(RuntimeEnvironment.getApplication()).edit().putString("lang", "ro").putBoolean("welcomed", true).apply();
				TextSize.set(RuntimeEnvironment.getApplication(), Float.parseFloat(q[2]), false);
				ShadowDialog.reset();
				String out = System.getProperty("out") + "-" + sc + ".png";
				Intent i = new Intent().putExtra("dark", dark);
				if (sc.equals("places")) draw(start(PlacesActivity.class, i), w, h, out);
				else if (sc.equals("parcels")) draw(start(FarmActivity.class, i), w, h, out);
				else if (sc.equals("widget")) draw(start(WidgetConfig.class, i), w, h, out);
				else {
					MainActivity a = start(MainActivity.class, new Intent());
					WeatherView view = (WeatherView) ShareShotTest.get(a, "view");
					Screen s = view.screen;
					s.dark = dark;
					s.w = Weather.parse(new String(java.nio.file.Files.readAllBytes(new java.io.File(System.getProperty("forecast")).toPath()), "UTF-8"));
					s.warns = new ArrayList<Warnings.Warn>();
					Warnings.Warn wn = new Warnings.Warn();
					wn.level = 2;
					wn.type = "wind";
					wn.from = System.currentTimeMillis() - 3600000;
					wn.until = System.currentTimeMillis() + 8 * 3600000L;
					s.warns.add(wn);
					s.fetched = System.currentTimeMillis();
					draw(a, w, h, System.getProperty("out") + "-tmp.png");
					if (sc.equals("settings")) call(a, "onMenu");
					else if (sc.equals("log")) call(a, "logPanel");
					else if (sc.equals("help")) call(a, "help");
					else if (sc.equals("news")) call(a, "news");
					else if (sc.equals("about")) call(a, "about");
					else if (sc.equals("lang")) call(a, "pickLang");
					else if (sc.equals("theme")) call(a, "pickTheme");
					else if (sc.equals("compass")) call(a, "onCompass");
					else if (sc.equals("test")) call(a, "testMode");
					else if (sc.equals("perm")) ((FirstAsks) call(a, "firstAsks")).show(dark);
					else if (sc.equals("export") || sc.equals("lists")) {
						Method mk = MainActivity.class.getDeclaredMethod("backupPanel");
						mk.setAccessible(true);
						if (sc.equals("export")) ((BackupPanel) mk.invoke(a)).export(null);
						else new ListsPanel(a, dark, android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Regular.ttf"),
								android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Bold.ttf"), s).show();
					}
					else if (sc.equals("quakes")) {
						ShareShotTest.set(a, "quakesKey", ((ro.meteoalarm.android.core.Cities.City) call(a, "shownTown")).key());
						long now = System.currentTimeMillis();
						String l = ShareShotTest.list(ShareShotTest.quake(45.68, 26.58, 128, 4.6, now - 7200000L, "ROMANIA", "a"));
						ShareShotTest.set(a, "quakesCountry", l);
						ShareShotTest.set(a, "quakesEurope", l);
						ShareShotTest.set(a, "quakesAt", now);
						call(a, "showQuakes");
					}
					draw(a, w, h, out);
					// the probe's text engine loses centred one-line labels: let them lay out as on the phone
					if (sc.equals("settings")) { unscroll((View) ShareShotTest.get(a, "settings")); draw(a, w, h, out); }
					if (sc.equals("settings") && System.getProperty("fit") != null) {
						Object sp = ShareShotTest.get(a, "settings");
						Method fa = SettingsPanel.class.getDeclaredMethod("fitAll");
						fa.setAccessible(true);
						fa.invoke(sp);
						draw(a, w, h, out);
					}
				}
				System.out.println("OK " + sc);
			} catch (Throwable e) {
				Throwable t = e instanceof java.lang.reflect.InvocationTargetException ? e.getCause() : e;
				System.out.println("FAIL " + sc + " " + t + " @ " + (t.getStackTrace().length > 0 ? t.getStackTrace()[0] : ""));
			}
		}
	}
}
