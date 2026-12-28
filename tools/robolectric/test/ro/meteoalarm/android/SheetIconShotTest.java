package ro.meteoalarm.android;

import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowLooper;

/** v3.025.01: the windows whose icon changed: "Which parcels", "Parcel data" and the US test rows of the settings. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(sdk = 33, manifest = org.robolectric.annotation.Config.NONE)
public class SheetIconShotTest {
	private static Object field(Object o, String f) throws Exception {
		java.lang.reflect.Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		return x.get(o);
	}

	@org.junit.Test
	public void run() throws Exception {
		android.content.res.AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		java.lang.reflect.Method m = android.content.res.AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		boolean dark = Boolean.getBoolean("dark"), small = Boolean.getBoolean("small");
		float ts = Float.parseFloat(System.getProperty("ts", "1"));
		String out = System.getProperty("out");
		java.util.Locale.setDefault(new java.util.Locale("ro", "RO"));
		for (int land = 0; land < 2; land++) {
			int dw = small ? 360 : 384, dh = small ? 616 : 832, w = 3 * (land == 1 ? dh : dw), h = 3 * (land == 1 ? dw : dh);
			RuntimeEnvironment.setQualifiers("ro-rRO-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land == 1 ? "land" : "port") + "-xxhdpi");
			String n = out + "-" + (land == 1 ? "land" : "port");
			android.app.Activity app = Robolectric.buildActivity(android.app.Activity.class).setup().get();
			TextSize.set(app, ts, false);
			Parcels.Parcel p = new Parcels.Parcel();
			p.id = 7;
			p.name = "Parcela 7";
			p.lat = 44.2;
			p.lon = 27.3;
			Parcels.put(app, p);
			Fetcher.prefs(app).edit().putBoolean("dark", dark).putBoolean("usTest", true).putString("usTestState", "OK").commit();
			for (int which = 0; which < 2; which++) {
				org.robolectric.android.controller.ActivityController<FarmActivity> c = Robolectric.buildActivity(FarmActivity.class,
						new android.content.Intent().putExtra("dark", dark));
				m.invoke(c.get().getAssets(), System.getProperty("apk"));
				FarmActivity a = c.create().visible().get();
				ShadowLooper.idleMainLooper();
				android.widget.FrameLayout root = (android.widget.FrameLayout) field(a, "root");
				if (which == 0) ParcelCopy.showPick(a, a.kit(), root, null);
				else new ParcelData3(a, a.kit()).data(Parcels.get(a, 7), root);
				for (int i = 0; i < 5; i++) ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS);
				CropShotTest.shot(root, w, h, dark, n + (which == 0 ? "-which" : "-data") + ".png");
			}
			org.robolectric.android.controller.ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
			m.invoke(c.get().getAssets(), System.getProperty("apk"));
			MainActivity a = c.create().visible().get();
			android.view.ViewGroup top = (android.view.ViewGroup) field(a, "tourRoot");
			((WeatherView) field(a, "view")).screen.dark = dark;
			TextSize.set(a, ts, false);
			Fetcher.prefs(a).edit().putBoolean("usTest", true).putString("usTestState", "OK").commit();
			a.onMenu();
			for (int i = 0; i < 6; i++) CropShotTest.shot(top, w, h, dark, n + "-test.png");
			java.util.List<android.widget.TextView> l = new java.util.ArrayList<android.widget.TextView>();
			all(top, l);
			boolean found = false;
			for (android.widget.TextView t : l) if (t.getText().toString().startsWith("Stat de test")) {
				t.requestRectangleOnScreen(new android.graphics.Rect(0, 0, t.getWidth(), t.getHeight() * 3), true);
				for (android.view.ViewParent q = t.getParent(); q != null; q = q.getParent()) if (q instanceof android.widget.ScrollView) {
					android.widget.ScrollView sv = (android.widget.ScrollView) q;
					android.graphics.Rect r = new android.graphics.Rect(0, 0, t.getWidth(), t.getHeight());
					sv.offsetDescendantRectToMyCoords(t, r);
					sv.scrollTo(0, Math.max(0, r.top - sv.getHeight() / 2));
					break;
				}
				found = true;
			}
			ShadowLooper.idleMainLooper();
			android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
			android.graphics.Canvas cv = new android.graphics.Canvas(b);
			cv.drawColor(ro.meteoalarm.android.core.Theme.page(dark) | 0xFF000000);
			top.draw(cv);
			java.io.FileOutputStream f = new java.io.FileOutputStream(n + "-test.png");
			b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, f);
			f.close();
			System.out.println("DBG test row " + found);
		}
		System.out.println("OK icons");
	}

	private static void all(android.view.View v, java.util.List<android.widget.TextView> to) {
		if (v.getVisibility() != android.view.View.VISIBLE) return;
		if (v instanceof android.widget.TextView) to.add((android.widget.TextView) v);
		if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) all(((android.view.ViewGroup) v).getChildAt(i), to);
	}
}
