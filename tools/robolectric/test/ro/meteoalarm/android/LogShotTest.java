package ro.meteoalarm.android;

import android.content.res.AssetManager;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.lang.reflect.Method;
import java.util.Locale;

/** v2.344: draws the Log window. -Dcfg=WxHxTEXTSCALExDARK,... -Dout=prefix. Not part of the app. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class LogShotTest {
	@Test
	public void run() throws Exception {
		Locale.setDefault(new Locale("ro", "RO"));
		Method add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		add.setAccessible(true);
		add.invoke(RuntimeEnvironment.getApplication().getAssets(), System.getProperty("apk"));
		for (String cf : System.getProperty("cfg").split(",")) {
			String[] q = cf.split("x");
			int w = Integer.parseInt(q[0]), h = Integer.parseInt(q[1]);
			RuntimeEnvironment.setQualifiers("ro-rRO-sw" + Math.min(w, h) / 3 + "dp-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (w > h ? "land" : "port") + (q[3].equals("1") ? "-night" : "-notnight") + "-xxhdpi");
			Fetcher.prefs(RuntimeEnvironment.getApplication()).edit().putString("lang", "ro").apply();
			TextSize.set(RuntimeEnvironment.getApplication(), Float.parseFloat(q[2]), false);
			org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
			add.invoke(c.get().getAssets(), System.getProperty("apk"));
			MainActivity a = c.create().get();
			((WeatherView) ShareShotTest.get(a, "view")).screen.dark = q[3].equals("1");
			Method m = MainActivity.class.getDeclaredMethod("logPanel");
			m.setAccessible(true);
			m.invoke(a);
			View root = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
			ShareShotTest.shot(root, w, h, System.getProperty("out") + "-" + cf + ".png");
		}
	}
}
