package ro.meteoalarm.android;

import android.app.Activity;
import android.content.res.AssetManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import ro.meteoalarm.android.core.Cities;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v3.026.01: the Towns page, upright and sideways (with the camera's side padded): sideways two equal columns, no card
 * past the edges, the explanation under the cards. Run: run-towns.sh. -Dts -Ddark -Dw -Dh -Dcutl -Dcutr. Not part of the app.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class TownsIconShotTest {
	private static <T> void all(View v, List<T> to, Class<T> c) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), to, c);
	}

	private void page(boolean land, int w, int h, String name) throws Exception {
		RuntimeEnvironment.setQualifiers("ro-rRO-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		boolean dark = Boolean.getBoolean("dark");
		ActivityController<PlacesActivity> ctl = Robolectric.buildActivity(PlacesActivity.class, new android.content.Intent().putExtra("dark", dark));
		Activity a = ctl.get();
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
		ctl.setup();
		ShadowLooper.idleMainLooper();
		View root = a.findViewById(android.R.id.content);
		int l = land ? Integer.getInteger("cutl", 0) : 0, r = land ? Integer.getInteger("cutr", 0) : 0;
		root.setPadding(l, 0, r, 0);
		CropShotTest.shot(root, w, h, dark, name);
		if (Boolean.getBoolean("dialog")) {
			Method ask = PlacesActivity.class.getDeclaredMethod("askLabel", int.class);
			ask.setAccessible(true);
			ask.invoke(a, 1);
			ShadowLooper.idleMainLooper();
			CropShotTest.shot(root, w, h, dark, name.replace(".png", "-dialog.png"));
			ctl.pause().stop().destroy();
			return;
		}
		List<View> views = new ArrayList<View>();
		all(root, views, View.class);
		int cw = -1, ch = -1;
		for (View v : views) {
			if (!v.getClass().getName().endsWith("PlacesActivity$Row")) continue;
			int[] at = new int[2];
			v.getLocationInWindow(at);
			System.out.println("CARD " + (land ? "land" : "port") + " x=" + at[0] + " " + v.getWidth() + "x" + v.getHeight());
			if (at[0] < l || at[0] + v.getWidth() > w - r) throw new AssertionError("card cut");
			if (land && cw >= 0 && (v.getWidth() != cw || v.getHeight() != ch)) throw new AssertionError("cards not equal");
			cw = v.getWidth();
			ch = v.getHeight();
		}
		if (cw < 0) throw new AssertionError("no cards");
		List<ScrollView> sv = new ArrayList<ScrollView>();
		all(root, sv, ScrollView.class);
		for (ScrollView s : sv) s.scrollTo(0, 100000);
		CropShotTest.shot(root, w, h, dark, name.replace(".png", "-end.png"));
		ctl.pause().stop().destroy();
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		Locale.setDefault(new Locale("ro", "RO"));
		Activity app = Robolectric.buildActivity(Activity.class).setup().get();
		TextSize.set(app, Float.parseFloat(System.getProperty("ts", "1")), false);
		Cities.City home = new Cities.City("Călărași", "Călărași", 44.2, 27.33);
		Cities.City par = new Cities.City("Brăila", "Movila Miresii", 45.2, 27.6);
		Cities.City farm = new Cities.City("Ialomița", "Slobozia Nouă", 44.6, 27.39);
		Cities.City lng = new Cities.City("Caraș-Severin", "Sângeorgiu de Pădure de Sus", 45.3, 22.1);
		Fetcher.prefs(app).edit().putString("city", home.key()).putString("lang", "ro").putBoolean("dark", Boolean.getBoolean("dark"))
				.putString("screens", par.key() + "\n" + farm.key() + "\n" + lng.key())
				.putString("townLabels", new org.json.JSONObject().put(home.key(), "Acasă").put(par.key(), "Casa părinților de la țară").put(farm.key(), "Serviciu").put(lng.key(), "Cabana din munți").toString())
				.putString("townIcons", new org.json.JSONObject().put(home.key(), "home").put(par.key(), "parents").put(farm.key(), "work").put(lng.key(), "mountain").toString()).commit();
		Lang.apply(app);
		for (Cities.City c : new Cities.City[] { home, par, farm }) {
			long id = Fetcher.placeId(c);
			Fetcher.write(app, Fetcher.parcelFile(id, "forecast.json"), new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("../../preview/fixtures/forecast.json")), "UTF-8"));
			Fetcher.prefs(app).edit().putLong("pmf_" + id, System.currentTimeMillis()).commit();
		}
		String out = System.getProperty("out", "/tmp/towns");
		int w = Integer.getInteger("w", 1080), h = Integer.getInteger("h", 2340);
		page(false, w, h, out + "-port.png");
		page(true, h, w, out + "-land.png");
	}
}
