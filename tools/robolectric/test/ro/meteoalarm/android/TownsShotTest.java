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
public class TownsShotTest {
	private static <T> void all(View v, List<T> to, Class<T> c) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), to, c);
	}

	/** v3.032.01 (Viorel 31.12): upright, the small text at the bottom takes the whole width and ends at the bottom edge of the list; the round buttons float over it. */
	static void noNote(View root, String start, String what) {
		List<android.widget.TextView> l = new ArrayList<android.widget.TextView>();
		all(root, l, android.widget.TextView.class);
		for (android.widget.TextView t : l) if (t.getText().toString().startsWith(start)) throw new AssertionError(what + ": the note is still there");
	}

	static void bottomNote(View root, String start, int w, String what) {
		List<android.widget.TextView> l = new ArrayList<android.widget.TextView>();
		all(root, l, android.widget.TextView.class);
		for (android.widget.TextView t : l) if (t.getText().toString().startsWith(start)) {
			View v = t;
			while (v.getParent() instanceof View && !(v instanceof ScrollView)) v = (View) v.getParent();
			((ScrollView) v).scrollTo(0, 100000);
			int[] at = new int[2], sv = new int[2];
			t.getLocationInWindow(at);
			v.getLocationInWindow(sv);
			int left = at[0] + t.getPaddingLeft(), right = w - (at[0] + t.getWidth() - t.getPaddingRight()), under = sv[1] + v.getHeight() - at[1] - t.getHeight();
			System.out.println("CARDNOTE " + what + " left " + left + " right " + right + " under " + under + " lines " + t.getLineCount() + " list " + v.getHeight());
			// v3.032.03: always the one small size, whatever the app's or the phone's text size
			if (Math.abs(t.getTextSize() - TextSize.NOTE * t.getResources().getDisplayMetrics().density) > 0.5f) throw new AssertionError(what + ": the note is not at the one size: " + t.getTextSize());
			if (left != right || left > 66) throw new AssertionError(what + ": the note is not on the whole width: " + left + " / " + right);
			return;
		}
		throw new AssertionError(what + ": no note " + start);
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
		if (!land) bottomNote(root, "Ordinea listei", w, name);
		ctl.pause().stop().destroy();
	}

	/** v3.030.05: the lifted card's outline is whole: on each of the four sides the pixel is the outline, not the card's fill or the page. */
	static void outline(String png, View r, String what) throws Exception {
		java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.File(png));
		int[] at = new int[2];
		r.getLocationInWindow(at);
		int x0 = at[0], y0 = at[1], x1 = x0 + r.getWidth(), y1 = y0 + r.getHeight(), xm = (x0 + x1) / 2, ym = (y0 + y1) / 2;
		int bg = img.getRGB(2, 2);
		int[][] sides = { { xm, y0 + 3 }, { xm, y1 - 4 }, { x0 + 3, y0 + r.getHeight() / 5 }, { x1 - 4, y0 + r.getHeight() / 5 } };
		String[] names = { "top", "bottom", "left", "right" };
		for (int i = 0; i < 4; i++) {
			if (sides[i][0] < 0 || sides[i][1] < 0 || sides[i][0] >= img.getWidth() || sides[i][1] >= img.getHeight())
				throw new AssertionError(what + ": the " + names[i] + " side is off the picture: " + sides[i][0] + "," + sides[i][1] + " of " + img.getWidth() + "x" + img.getHeight());
			int px = img.getRGB(sides[i][0], sides[i][1]);
			int d = Math.abs(((px >> 16) & 255) - ((bg >> 16) & 255)) + Math.abs(((px >> 8) & 255) - ((bg >> 8) & 255)) + Math.abs((px & 255) - (bg & 255));
			System.out.println("OUTLINE " + what + " " + names[i] + " " + Integer.toHexString(px) + " bg " + Integer.toHexString(bg) + " d=" + d);
			if (d < 120) throw new AssertionError(what + ": the " + names[i] + " side of the outline is missing (" + Integer.toHexString(px) + ")");
		}
	}

	/** v3.030.05 (Viorel 30.12): a town dragged far below or above the list stops at its ends and keeps its colour. */
	private void lift(boolean land, int w, int h, String name) throws Exception {
		RuntimeEnvironment.setQualifiers("ro-rRO-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		boolean dark = Boolean.getBoolean("dark");
		ActivityController<PlacesActivity> ctl = Robolectric.buildActivity(PlacesActivity.class, new android.content.Intent().putExtra("dark", dark));
		PlacesActivity a = ctl.get();
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
		ctl.setup();
		ShadowLooper.idleMainLooper();
		java.lang.reflect.Field mf = PlacesActivity.class.getDeclaredField("mode");
		mf.setAccessible(true);
		mf.set(a, "select");
		Method sl = PlacesActivity.class.getDeclaredMethod("showList");
		sl.setAccessible(true);
		sl.invoke(a);
		ShadowLooper.idleMainLooper();
		View root = a.findViewById(android.R.id.content);
		CropShotTest.shot(root, w, h, dark, name.replace(".png", "-sel.png"));
		if (!land) {
			noNote(root, "Ordinea listei", name + " select"); // v3.032.03: no note while ticking
			CropShotTest.shot(root, w, h, dark, name.replace(".png", "-sel-end.png"));
			List<ScrollView> back = new ArrayList<ScrollView>();
			all(root, back, ScrollView.class);
			for (ScrollView v : back) v.scrollTo(0, 0);
		}
		java.lang.reflect.Field rf = PlacesActivity.class.getDeclaredField("rows");
		rf.setAccessible(true);
		ViewGroup rows = (ViewGroup) rf.get(a);
		int n = rows.getChildCount();
		{ // v3.032.03: the weather of a town that comes while a card is dragged does not take the card from under the finger
			Method fr = PlacesActivity.class.getDeclaredMethod("fresh");
			fr.setAccessible(true);
			View r = rows.getChildAt(0);
			java.lang.reflect.Field dr = r.getClass().getDeclaredField("dragging");
			dr.setAccessible(true);
			touch(r, android.view.MotionEvent.ACTION_DOWN, r.getWidth() - 20, 100, 0);
			touch(r, android.view.MotionEvent.ACTION_MOVE, r.getWidth() - 20, 110, 10);
			fr.invoke(a);
			if (rf.get(a) != rows || !dr.getBoolean(r)) throw new AssertionError(name + ": the list was built again under the finger");
			touch(r, android.view.MotionEvent.ACTION_UP, r.getWidth() - 20, 110, 20);
			ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS);
			if (rf.get(a) == rows) throw new AssertionError(name + ": what came during the drag is not shown after it");
			CropShotTest.shot(root, w, h, dark, name.replace(".png", "-sel-fresh.png"));
		}
		for (int pass = 0; pass < 2; pass++) {
			rows = (ViewGroup) rf.get(a); // the list may have been built again between two drags
			View r = rows.getChildAt(pass == 0 ? 0 : n - 1);
			float x = r.getWidth() - 20, y = 100, far = pass == 0 ? 4000 : -4000;
			touch(r, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
			for (int i = 1; i <= 12; i++) {
				touch(r, android.view.MotionEvent.ACTION_MOVE, x, y + far * i / 12, i * 10);
				root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); // the phone lays out between two touches
				root.layout(0, 0, w, h);
			}
			float top = r.getTop() + r.getTranslationY(), bottom = r.getBottom() + r.getTranslationY();
			System.out.println("LIFT " + name + " " + (pass == 0 ? "down" : "up") + ": card " + top + ".." + bottom + " of 0.." + rows.getHeight() + ", towns " + n);
			if (top < -12 || bottom > rows.getHeight() + 12) throw new AssertionError("the lifted town left the list: " + top + ".." + bottom + " of " + rows.getHeight());
			List<ScrollView> svs = new ArrayList<ScrollView>();
			all(root, svs, ScrollView.class);
			for (ScrollView v : svs) v.scrollTo(0, pass == 0 ? 100000 : 0); // the card is at the end of the list: its end is on the screen
			for (ScrollView v : svs) if (pass == 0) { // and the whole card, below the title row (a short window shows only a part of the list)
				CropShotTest.shot(root, w, h, dark, name.replace(".png", "-probe.png"));
				int[] ca = new int[2], sa = new int[2];
				r.getLocationInWindow(ca);
				v.getLocationInWindow(sa);
				if (ca[1] < sa[1]) v.scrollBy(0, ca[1] - sa[1] - 12);
				else if (ca[1] + r.getHeight() > sa[1] + v.getHeight()) v.scrollBy(0, ca[1] + r.getHeight() - sa[1] - v.getHeight() + 12);
			}
			java.lang.reflect.Field df = r.getClass().getDeclaredField("dragging");
			df.setAccessible(true);
			System.out.println("LIFTDBG pass " + pass + " dragging=" + df.get(r) + " idx=" + rows.indexOfChild(r) + " ty=" + r.getTranslationY() + " top=" + r.getTop());
			String png = name.replace(".png", "-lift-" + (pass == 0 ? "down" : "up") + ".png");
			CropShotTest.shot(root, w, h, dark, png);
			outline(png, r, "Towns " + (pass == 0 ? "bottom" : "top") + " " + name);
			touch(r, android.view.MotionEvent.ACTION_UP, x, y + far, 300);
		}
		ctl.pause().stop().destroy();
	}

	private static void touch(View row, int action, float x, float y, long t) {
		android.view.MotionEvent e = android.view.MotionEvent.obtain(t, t, action, x, y, 0);
		row.dispatchTouchEvent(e);
		e.recycle();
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
				.putString("townLabels", new org.json.JSONObject().put(home.key(), "Acasă").put(par.key(), "Casa părinților de la țară").toString()).commit();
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
		lift(false, w, h, out + "-port.png");
		lift(true, h, w, out + "-land.png");
		// two towns only
		Fetcher.prefs(app).edit().putString("screens", par.key()).commit();
		page(false, w, h, out + "-two-port.png");
		lift(false, w, h, out + "-two-port.png");
		lift(true, h, w, out + "-two-land.png");
	}
}
