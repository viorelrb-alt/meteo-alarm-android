package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Intent;
import android.content.res.AssetManager;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Tr;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * v3.032.04: a long press on a card of Towns or Parcels lifts it: dragged, it moves at once; let go in place, it is
 * ticked, and "Done" ends the ticking. The head of the Settings whole at every text size; Back closes "Trial date".
 * Run: run-hold.sh. Not part of the app.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class HoldShotTest {
	private int w, h;
	private boolean dark, land;
	private String out;

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
		System.out.println("HOLD ok " + what);
	}

	private static Object get(Object o, String f) throws Exception {
		Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		return x.get(o);
	}

	private static void call(Object o, String f) throws Exception {
		Method m = o.getClass().getDeclaredMethod(f);
		m.setAccessible(true);
		m.invoke(o);
	}

	private static <T> void all(View v, List<T> to, Class<T> c) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), to, c);
	}

	private void screen(boolean l, int pw, int ph) {
		land = l;
		w = l ? ph : pw;
		h = l ? pw : ph;
		RuntimeEnvironment.setQualifiers("ro-rRO-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (l ? "land" : "port") + "-xxhdpi");
	}

	private static void size(Activity a, int w, int h) {
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
	}

	private void lay(View r) {
		for (int k = 0; k < 2; k++) {
			r.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
			r.layout(0, 0, w, h);
			r.getViewTreeObserver().dispatchOnPreDraw();
			ShadowLooper.idleMainLooper();
		}
	}

	private static void touch(View row, int action, float x, float y) {
		long t = android.os.SystemClock.uptimeMillis();
		MotionEvent e = MotionEvent.obtain(t, t, action, x, y, 0);
		row.dispatchTouchEvent(e);
		e.recycle();
	}

	private List<View> rows(View root) {
		List<View> l = new ArrayList<View>(), r = new ArrayList<View>();
		all(root, l, View.class);
		for (View v : l) if (v.getClass().getName().endsWith("$Row")) r.add(v);
		return r;
	}

	/** What the two pages have in common: how the list is read. */
	private interface Page {
		View root();
		String order() throws Exception;
		boolean ticking() throws Exception;
		void back();
	}

	private void hold(Page p, String name) throws Exception {
		View root = p.root();
		lay(root);
		List<View> rs = rows(root);
		int n = rs.size();
		String[] was = p.order().split("\\|");
		check(n >= 3 && !p.ticking(), name + ": the list with " + n + " cards");
		// held and dragged to the next card but one
		View r = rs.get(0), t = rs.get(2);
		float x = r.getWidth() / 3f, y = r.getHeight() / 2f, dx = t.getLeft() - r.getLeft(), dy = t.getBottom() - r.getBottom();
		touch(r, MotionEvent.ACTION_DOWN, x, y);
		ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS);
		check(!p.ticking() && Boolean.TRUE.equals(get(r, "dragging")), name + ": a long press lifts the card, no ticking");
		for (int i = 1; i <= 16; i++) {
			touch(r, MotionEvent.ACTION_MOVE, x + dx * i / 16, y + dy * i / 16);
			lay(root);
		}
		CropShotTest.shot(root, w, h, dark, out + "-" + name + "-held.png");
		touch(r, MotionEvent.ACTION_UP, x + dx, y + dy);
		ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
		String[] now = p.order().split("\\|");
		check(now[2].equals(was[0]) && now[0].equals(was[1]) && now.length == was.length, name + ": the card moved at once: " + p.order());
		check(!p.ticking(), name + ": no ticking after the move");
		// Back with the card lifted: the old order
		lay(root);
		r = rows(root).get(0);
		String before = p.order();
		touch(r, MotionEvent.ACTION_DOWN, x, y);
		ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS);
		for (int i = 1; i <= 8; i++) touch(r, MotionEvent.ACTION_MOVE, x + dx * i / 8, y + dy * i / 8);
		check(!p.order().equals(before), name + ": the card is on its way");
		p.back();
		touch(r, MotionEvent.ACTION_UP, x + dx, y + dy);
		ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
		check(p.order().equals(before) && !p.ticking(), name + ": Back gives the card back");
		// held and let go in place: ticked; "Done" ends it
		lay(root);
		r = rows(root).get(1);
		touch(r, MotionEvent.ACTION_DOWN, x, y);
		ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS);
		touch(r, MotionEvent.ACTION_MOVE, x + 3, y + 3);
		touch(r, MotionEvent.ACTION_UP, x + 3, y + 3);
		ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
		check(p.ticking() && p.order().equals(before), name + ": held and let go in place, the card is ticked");
		lay(root);
		CropShotTest.shot(root, w, h, dark, out + "-" + name + "-ticked.png");
		List<TextView> tv = new ArrayList<TextView>();
		all(root, tv, TextView.class);
		View done = null;
		for (TextView q : tv) if (q.getText().toString().equals("Gata") && q.isShown()) {
			check(q.getLineCount() == 1 && q.getLayout().getEllipsisCount(0) == 0, name + ": Done is whole");
			done = q;
		}
		check(done != null, name + ": there is Done");
		int[] at = new int[2];
		done.getLocationInWindow(at);
		check(at[0] >= 0 && at[1] >= 0 && at[0] + done.getWidth() <= w && at[1] + done.getHeight() <= h, name + ": Done is on the screen");
		View bar = done;
		while (!(bar instanceof ViewGroup) || ((ViewGroup) bar).getChildCount() < 3) bar = (View) bar.getParent();
		android.graphics.Rect seen = new android.graphics.Rect();
		check(bar.getGlobalVisibleRect(seen) && seen.width() == bar.getWidth() && seen.height() == bar.getHeight(), name + ": the bar of the ticking is whole: " + seen.height() + " of " + bar.getHeight());
		// the number on the bin is a whole circle: its colour near each of its four ends
		View bin = ((ViewGroup) ((ViewGroup) bar).getChildAt(1)).getChildAt(0);
		boolean parcel = name.startsWith("parcels");
		float bx = bin.getWidth() - (parcel ? 5 : 9) * 3, by = (parcel ? 6 : 9) * 3, br = ((parcel ? 8 : 9) - 1) * 3;
		int[] ba = new int[2];
		bin.getLocationInWindow(ba);
		java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.File(out + "-" + name + "-ticked.png"));
		int want = dark ? 0xF2B8B5 : 0xB3261E;
		float[][] ends = { { 0, -br }, { 0, br }, { -br, 0 }, { br, 0 } };
		for (float[] q : ends) {
			int px = img.getRGB(Math.round(ba[0] + bx + q[0]), Math.round(ba[1] + by + q[1]));
			int far = Math.abs((px >> 16 & 255) - (want >> 16 & 255)) + Math.abs((px >> 8 & 255) - (want >> 8 & 255)) + Math.abs((px & 255) - (want & 255));
			check(far < 40, name + ": the number on the bin is whole at " + q[0] + "," + q[1] + " (" + Integer.toHexString(px) + ")");
		}
		View last = ((ViewGroup) bar).getChildAt(((ViewGroup) bar).getChildCount() - 1);
		check(last.getBottom() <= bar.getHeight(), name + ": the buttons fit in the bar");
		while (!done.hasOnClickListeners()) done = (View) done.getParent();
		done.performClick();
		ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
		check(!p.ticking() && p.order().equals(before), name + ": Done ends the ticking");
	}

	private void towns(boolean l, int pw, int ph) throws Exception {
		screen(l, pw, ph);
		final ActivityController<PlacesActivity> ctl = Robolectric.buildActivity(PlacesActivity.class, new Intent().putExtra("dark", dark));
		final PlacesActivity a = ctl.get();
		size(a, w, h);
		ctl.setup();
		ShadowLooper.idleMainLooper();
		hold(new Page() {
			public View root() {
				return a.findViewById(android.R.id.content);
			}
			public String order() throws Exception {
				StringBuilder b = new StringBuilder();
				for (Object c : (List<?>) get(a, "list")) b.append(((Cities.City) c).name).append("|");
				return b.toString();
			}
			public boolean ticking() throws Exception {
				return "select".equals(get(a, "mode"));
			}
			public void back() {
				a.onBackPressed();
			}
		}, "towns" + (l ? "-l" : ""));
		ctl.pause().stop().destroy();
	}

	private void parcels(boolean l, int pw, int ph) throws Exception {
		screen(l, pw, ph);
		final ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		final FarmActivity a = ctl.get();
		size(a, w, h);
		ctl.setup();
		ShadowLooper.idleMainLooper();
		if (!"plist".equals(get(a, "screen"))) call(a, "home");
		Companion robot = (Companion) get(a, "companion");
		if (robot != null && robot.isOpen()) robot.close();
		final Object pl = get(a, "plist");
		final FrameLayout root = (FrameLayout) get(a, "root");
		hold(new Page() {
			public View root() {
				return root;
			}
			public String order() throws Exception {
				StringBuilder b = new StringBuilder();
				for (Object q : (List<?>) get(pl, "list")) b.append(((Parcels.Parcel) q).name).append("|");
				return b.toString();
			}
			public boolean ticking() throws Exception {
				return Boolean.TRUE.equals(get(pl, "select"));
			}
			public void back() {
				a.onBackPressed();
			}
		}, "parcels" + (l ? "-l" : ""));
		// "Trial date": Back closes it, the page under it stays
		a.trialDay(new Runnable() {
			public void run() {}
		});
		lay(root);
		CropShotTest.shot(root, w, h, dark, out + "-trial" + (l ? "-l" : "") + ".png");
		UiKit.Sheet sh = (UiKit.Sheet) get(a, "trialSheet");
		check(sh.open(), "Trial date is open");
		a.onBackPressed();
		ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
		check(!sh.open() && sh.scrim.getParent() == null && !a.isFinishing(), "Back closes Trial date");
		ctl.pause().stop().destroy();
	}

	private static float need(TextView v) {
		return v.getPaint().measureText(v.getText().toString());
	}

	/** The robot's button comes after the first layout: the title is still whole, the small text has the whole width under the buttons. */
	private void settings(boolean l, int pw, int ph) throws Exception {
		screen(l, pw, ph);
		ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class);
		MainActivity a = ctl.get();
		size(a, w, h);
		ctl.setup();
		FrameLayout root = (FrameLayout) a.findViewById(android.R.id.content);
		lay(root);
		ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS);
		lay(root);
		a.onMenu();
		lay(root);
		root.getViewTreeObserver().dispatchOnGlobalLayout();
		for (int i = 0; i < 20; i++) {
			ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS);
			lay(root);
			root.getViewTreeObserver().dispatchOnGlobalLayout();
		}
		String o = "settings" + (l ? "-l" : "") + " " + w + "x" + h;
		CropShotTest.shot(root, w, h, dark, out + "-settings" + (l ? "-l" : "") + ".png");
		Object sp = get(a, "settings");
		TextView title = (TextView) get(sp, "title"), sub = (TextView) get(sp, "subtitle");
		for (TextView v : new TextView[] { title, sub }) {
			android.text.Layout y = v.getLayout();
			int cut = 0;
			for (int i = 0; i < y.getLineCount(); i++) {
				cut += y.getEllipsisCount(i);
				check(y.getLineWidth(i) <= v.getWidth() + 1, o + ": a row of \"" + v.getText() + "\" has room");
			}
			check(cut == 0 && y.getLineEnd(y.getLineCount() - 1) == y.getText().length() && y.getHeight() <= v.getHeight() + 1, o + ": \"" + v.getText() + "\" is whole, " + y.getLineCount() + " rows, " + v.getTextSize() / 3 + " dp");
		}
		check(Math.abs(sub.getTextSize() / 3 - TextSize.NOTE) < 0.2f, o + ": the small text is at the one small size");
		if (!l) check(sub.getWidth() == ((View) sub.getParent()).getWidth() && sub.getWidth() > title.getWidth(), o + ": the small text goes under the buttons: " + sub.getWidth());
		ctl.pause().stop().destroy();
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		Locale.setDefault(new Locale("ro", "RO"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/hold");
		int pw = Integer.getInteger("w", 1080), ph = Integer.getInteger("h", 2340);
		Activity app = Robolectric.buildActivity(Activity.class).setup().get();
		TextSize.set(app, Float.parseFloat(System.getProperty("ts", "1")), false);
		TerrainLayer.auto = false;
		Cities.City home = new Cities.City("Călărași", "Călărași", 44.2, 27.33), b = new Cities.City("Brăila", "Movila Miresii", 45.2, 27.6);
		Cities.City c = new Cities.City("Ialomița", "Slobozia Nouă", 44.6, 27.39), d = new Cities.City("Caraș-Severin", "Sângeorgiu de Pădure de Sus", 45.3, 22.1);
		String screens = b.key() + "\n" + c.key() + "\n" + d.key();
		Fetcher.prefs(app).edit().putString("city", home.key()).putString("lang", "ro").putBoolean("dark", dark).putString("theme", dark ? "dark" : "light").putBoolean("farmer", true).putFloat("textScale", Float.parseFloat(System.getProperty("ts", "1"))).putString("screens", screens).commit();
		Lang.apply(app);
		for (int i = 1; i <= 5; i++) {
			Parcels.Parcel p = new Parcels.Parcel();
			p.id = 100 + i;
			p.name = "Lot " + i;
			p.lat = 44.2;
			p.lon = 27.3;
			p.crop = "maize";
			p.sow = Agro.plus(String.format(Locale.US, "%tF", new java.util.Date()), -80);
			p.ctype = Agro.crop("maize").type;
			p.corners = new double[] { 44.199, 27.298, 44.199, 27.302, 44.202, 27.302, 44.202, 27.298 };
			Parcels.put(app, p);
		}
		for (boolean l : new boolean[] { false, true }) {
			settings(l, pw, ph);
			towns(l, pw, ph);
			Fetcher.prefs(app).edit().putString("city", home.key()).putString("screens", screens).commit();
			parcels(l, pw, ph);
		}
	}
}
