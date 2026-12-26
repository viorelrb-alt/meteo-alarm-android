package ro.meteoalarm.android;

import android.content.Intent;
import android.content.res.AssetManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v2.358: the two parcel alerts in ⚙︎ › Alerts & behaviour and their help entry. -Dapk -Dcfg=WxHxTEXTSCALExDARK -Dout -Dlang
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class FarmAlertsShotTest {
	private static void texts(View v, List<TextView> to) {
		if (v.getVisibility() != View.VISIBLE) return;
		if (v instanceof TextView) to.add((TextView) v);
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) texts(((ViewGroup) v).getChildAt(i), to);
	}

	/** Scrolls so that the first text starting with START is near the top; false when there is none. */
	private static boolean to(View root, String start, int above) {
		List<TextView> l = new ArrayList<TextView>();
		texts(root, l);
		for (TextView t : l) if (t.getText().toString().startsWith(start)) {
			int y = 0;
			View p = t;
			while (p != null && !(p.getParent() instanceof ScrollView)) {
				y += p.getTop();
				p = (View) p.getParent();
			}
			if (p == null) continue;
			((ScrollView) p.getParent()).scrollTo(0, Math.max(0, y - above));
			System.out.println("DBG " + t.getText() + " | rows " + t.getLineCount() + (t.getLayout() != null && t.getLayout().getEllipsisCount(t.getLineCount() - 1) > 0 ? " CUT" : ""));
			return true;
		}
		return false;
	}

	@Test
	public void run() throws Exception {
		String lang = System.getProperty("lang", "ro");
		Locale.setDefault(new Locale("ro", "RO"));
		LandShotTest.add = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		LandShotTest.add.setAccessible(true);
		LandShotTest.apk = System.getProperty("apk");
		LandShotTest.add.invoke(RuntimeEnvironment.getApplication().getAssets(), LandShotTest.apk);
		String[] q = System.getProperty("cfg").split("x");
		int w = Integer.parseInt(q[0]), h = Integer.parseInt(q[1]);
		boolean dark = q[3].equals("1");
		RuntimeEnvironment.setQualifiers("ro-rRO-sw" + Math.min(w, h) / 3 + "dp-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (w > h ? "land" : "port") + (dark ? "-night" : "-notnight") + "-xxhdpi");
		Fetcher.prefs(RuntimeEnvironment.getApplication()).edit().putString("lang", lang).putBoolean("welcomed", true).putBoolean("farmer", true)
				.putBoolean("farmPhi", true).apply();
		TextSize.set(RuntimeEnvironment.getApplication(), Float.parseFloat(q[2]), false);
		MainActivity a = LandShotTest.start(MainActivity.class, new Intent());
		((WeatherView) ShareShotTest.get(a, "view")).screen.dark = dark;
		String out = System.getProperty("out");
		LandShotTest.draw(a, w, h, out + "-tmp.png");
		LandShotTest.call(a, "onMenu");
		LandShotTest.draw(a, w, h, out + "-tmp.png");
		View root = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
		String first = ro.meteoalarm.android.core.Tr.t("Disease risk alert", "Alertă risc de boală");
		if (!to(root, first, h / 4)) throw new AssertionError("no alert row");
		to(root, ro.meteoalarm.android.core.Tr.t("Parcels, from 60% risk, once a day", "Parcele, de la 60% risc, o dată pe zi"), h / 3);
		LandShotTest.unscroll(root);
		LandShotTest.draw(a, w, h, out + "-settings.png");
		to(root, ro.meteoalarm.android.core.Tr.t("Pre-harvest interval alert", "Alertă timp de pauză"), h / 3);
		System.out.println("OK alerts shot");
	}
}
