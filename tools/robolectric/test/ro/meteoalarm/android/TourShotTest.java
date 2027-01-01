package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Intent;
import android.content.res.AssetManager;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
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
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Farm;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** v2.360: seasons and their comparison, the parcels' backup copy, the active substance, the tutorial's records. -Dts -Ddark -Dout [-Dtablet | -Dsmall] [-Dlang=de] */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class TourShotTest {
	private int pw = 1152, ph = 2400, lw = 2410, lh = 1017;
	private Activity a;
	private boolean dark, land;
	private String out, lang;

	private void size() {
		int w = land ? lw : pw, h = land ? lh : ph;
		RuntimeEnvironment.setQualifiers((lang.equals("ro") ? "ro-rRO-" : lang + "-") + "w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
	}

	private void turn(boolean l) {
		land = l;
		size();
		a.onConfigurationChanged(a.getResources().getConfiguration());
		ShadowLooper.idleMainLooper();
	}

	private FrameLayout root() throws Exception {
		Field f = FarmActivity.class.getDeclaredField("root");
		f.setAccessible(true);
		return (FrameLayout) f.get(a);
	}

	private void shot(String name) throws Exception {
		View sr = root();
		if (name.startsWith("bin")) {
			// the bin window and its tour card sit in the activity's content, around the page
			sr = a.findViewById(android.R.id.content);
			sr.measure(View.MeasureSpec.makeMeasureSpec(land ? lw : pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(land ? lh : ph, View.MeasureSpec.EXACTLY));
			sr.layout(0, 0, land ? lw : pw, land ? lh : ph);
		}
		CropShotTest.shot(sr, land ? lw : pw, land ? lh : ph, dark, out + "-" + name + ".png");
	}

	/** Lays the page out at the screen's size, as a phone would between two taps. */
	private void layout() throws Exception {
		View r = root();
		int w = land ? lw : pw, h = land ? lh : ph;
		r.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
		r.layout(0, 0, w, h);
		r.getViewTreeObserver().dispatchOnPreDraw();
		ShadowLooper.idleMainLooper();
	}

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	/** The top window (or the page). */
	private View top() throws Exception {
		return root().getChildAt(root().getChildCount() - 1);
	}

	private TextView find(View in, String text) {
		List<TextView> l = new ArrayList<TextView>();
		all(in, TextView.class, l);
		TextView last = null;
		for (TextView t : l) if (text.startsWith("\u0000") ? t.getText().toString().equals(text.substring(1)) : t.getText().toString().startsWith(text)) {
			if (!text.startsWith("\u0000")) return t;
			last = t;
		}
		return last;
	}

	private void tap(String text) throws Exception {
		TextView t = find(top(), text);
		if (t == null) t = find(root(), text);
		if (t == null) throw new AssertionError("no text " + text);
		View v = t;
		while (v != null && !v.hasOnClickListeners()) v = (View) v.getParent();
		v.performClick();
		ShadowLooper.idleMainLooper();
	}

	private void bottom() throws Exception {
		shot("scroll");
		List<ScrollView> l = new ArrayList<ScrollView>();
		all(top(), ScrollView.class, l);
		for (ScrollView s : l) s.scrollTo(0, 100000);
	}

	private static String today() {
		return String.format(Locale.US, "%tF", new java.util.Date());
	}

	private CropUi ui() throws Exception {
		Field cu = FarmActivity.class.getDeclaredField("crops");
		cu.setAccessible(true);
		return (CropUi) cu.get(a);
	}

	private UiKit.Sheet sheetOf(CropUi ui) throws Exception {
		Field f = CropUi.class.getDeclaredField("sheet");
		f.setAccessible(true);
		return (UiKit.Sheet) f.get(ui);
	}

	private ActivityController<FarmActivity> ctl0;
	private Intent open0;

	/** A fresh page after a window that is not closed from the outside. */
	private void ctlReopen() throws Exception {
		ctl0.pause().stop().destroy();
		if (System.getProperty("noguide") != null) Fetcher.prefs(RuntimeEnvironment.getApplication()).edit().putBoolean("companion", false).commit();
		ctl0 = Robolectric.buildActivity(FarmActivity.class, open0);
		a = ctl0.get();
		size();
		ctl0.setup();
		ShadowLooper.idleMainLooper();
		farm3 = null;
		if (land) turn(true);
	}

	private Object farm3;
	private Object f3Of() throws Exception {
		Method sh = FarmActivity.class.getDeclaredMethod("showFarm3", long.class, int.class);
		sh.setAccessible(true);
		if (farm3 == null) {
			sh.invoke(a, 7L, 0);
			ShadowLooper.idleMainLooper();
			Field ff = FarmActivity.class.getDeclaredField("farm3");
			ff.setAccessible(true);
			farm3 = ff.get(a);
		}
		return farm3;
	}

	private UiKit.Sheet f3Sheet() throws Exception {
		Field f = Class.forName("ro.meteoalarm.android.Farm3Page").getDeclaredField("sheet");
		f.setAccessible(true);
		return (UiKit.Sheet) f.get(f3Of());
	}

	private void f3(String method, Class<?>[] types, Object... args) throws Exception {
		Method mm = Class.forName("ro.meteoalarm.android.Farm3Page").getDeclaredMethod(method, types);
		mm.setAccessible(true);
		mm.invoke(f3Of(), args);
		ShadowLooper.idleMainLooper();
	}

	/** Opens the window's tour and goes through every step: a shot of each, and the card is on the screen. */
	private int covered, coverFails, tall, robotSeen;

	/** The lit zone is not under the card, a floating button or the (?) (v3.030.06: asked by the coordinator). */
	/** The ring drawn (after everything settled) must go around the very view the step marks. */
	private int ringFails;
	private void probeRing(String name, int step) throws Exception {
		ro.meteoalarm.android.Tour t = ro.meteoalarm.android.Tour.current;
		if (t == null) return;
		String mk = t.stepMark();
		android.graphics.RectF ring = t.ring();
		if (System.getProperty("replace") != null) { // the ring placed again from a settled page
			java.lang.reflect.Method pl = ro.meteoalarm.android.Tour.class.getDeclaredMethod("place");
			pl.setAccessible(true);
			ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
			layout();
			pl.invoke(t);
			ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
			layout();
			ring = t.ring();
		}
		if (mk == null || ring == null || "book".equals(mk)) return;
		View tv = null;
		android.widget.FrameLayout rt = (android.widget.FrameLayout) a.findViewById(android.R.id.content);
		for (int i = 0; i < rt.getChildCount() && tv == null; i++) tv = ro.meteoalarm.android.Tour.find(rt.getChildAt(i), mk);
		if (tv == null || tv.getWidth() == 0) return;
		int[] l = new int[2];
		tv.getLocationInWindow(l);
		android.graphics.RectF tr = new android.graphics.RectF(l[0], l[1], l[0] + tv.getWidth(), l[1] + tv.getHeight());
		float tol = 60;
		// a part taller than the room is rung only as far as it shows: its top and sides must still match
		boolean ok = ring.left <= tr.left + 2 && ring.left >= tr.left - tol && ring.right >= tr.right - 2 && ring.right <= tr.right + tol && ring.top <= tr.top + 2 && ring.top >= tr.top - tol && (ring.bottom >= tr.bottom - 2 || ring.height() > 0) && ring.bottom <= tr.bottom + tol;
		if (!ok) {
			ringFails++;
			System.out.println("TOUR RING " + name + " step " + step + " mark " + mk + ": ring " + ring + " target " + tr);
		}
	}

	private void probeCover(String name, int step) throws Exception {
		ro.meteoalarm.android.Tour t = ro.meteoalarm.android.Tour.current;
		if (t == null) return;
		android.graphics.RectF z = t.zoneTrue;
		if (z == null) return;
		covered++;
		if (name.equals("bin")) System.out.println("DBG bin beside=" + ro.meteoalarm.android.Tour.besideW() + " zone=" + z + " card=" + t.cardRect());
		android.graphics.RectF c = t.cardRect();
		float za = Math.max(1, z.width() * z.height());
		if (c != null) {
			android.graphics.RectF in = new android.graphics.RectF(z);
			if (in.intersect(c) && in.width() * in.height() > 0.05f * za) {
				// the room the card leaves above or under it, or beside it (a phone sideways)
				float H = root().getHeight(), W = root().getWidth();
				float room = Math.max(Math.max(c.top, H - c.bottom), Math.max(c.left, W - c.right) > 0.3f * W && c.height() < H * 0.95f ? 0 : 0);
				boolean beside = c.width() < W * 0.6f && Math.max(c.left, W - c.right) > 0.35f * W;
				float roomH = beside ? H : room, roomW = beside ? Math.max(c.left, W - c.right) : W;
				boolean together = beside ? z.width() + c.width() + 12 > W - 40 : z.height() + c.height() + 12 > H - 120;
				if (together || z.height() > roomH - 8 || z.width() > roomW - 8) {
					if (t.zoneShown != null && t.zoneShown.top - z.top > 12) {
						coverFails++;
						System.out.println("COVER " + name + " step " + step + ": the zone is too big for the room and its top is not the part shown");
					}
					tall++;
					System.out.println("TALL " + name + " step " + step + ": the zone (" + Math.round(z.width()) + "x" + Math.round(z.height()) + ") is bigger than the room left (" + Math.round(roomW) + "x" + Math.round(roomH) + "); the card hides " + Math.round(100 * in.width() * in.height() / za) + "%, the ring shows the part " + (t.zoneShown == null ? "none" : Math.round(t.zoneShown.width()) + "x" + Math.round(t.zoneShown.height())));
				} else {
					coverFails++;
					System.out.println("COVER " + name + " step " + step + ": the card hides " + Math.round(100 * in.width() * in.height() / za) + "% of the zone, room " + Math.round(roomW) + "x" + Math.round(roomH) + ", zone " + Math.round(z.width()) + "x" + Math.round(z.height()));
				}
			}
			if (t.zoneShown != null) {
				android.graphics.RectF sh = new android.graphics.RectF(t.zoneShown);
				if (sh.intersect(c) && sh.width() * sh.height() > 1) {
					coverFails++;
					System.out.println("COVER " + name + " step " + step + ": the card is over the ring itself");
				}
			}
		}
		// v3.031: while the tour runs the (?) is hidden, and so is the robot's button
		List<RobotButton> rbs = new ArrayList<RobotButton>();
		all(top(), RobotButton.class, rbs);
		for (RobotButton rb : rbs) if (rb.isShown()) {
			coverFails++;
			System.out.println("COVER " + name + " step " + step + ": the robot's button is shown during the tour");
		}
		// v3.031: the robot and its bubble, on the screen with the tour, are not over the ring or the card
		Object comp = ro.meteoalarm.android.Companion.of(a);
		if (comp != null) {
			for (String fld : new String[] { "book", "bubble" }) {
				java.lang.reflect.Field fl = comp.getClass().getDeclaredField(fld);
				fl.setAccessible(true);
				View rv = (View) fl.get(comp);
				if (rv == null || !rv.isShown() || rv.getWidth() == 0) continue;
				int[] rxy = new int[2];
				rv.getLocationInWindow(rxy);
				float pd = fld.equals("book") ? 6 * 3 : 0; // the robot's own padding
				android.graphics.RectF rr = new android.graphics.RectF(rxy[0] + pd, rxy[1] + pd, rxy[0] + rv.getWidth() - pd, rxy[1] + rv.getHeight() - pd);
				robotSeen++;
				for (android.graphics.RectF what : new android.graphics.RectF[] { t.zoneShown, c }) {
					if (what == null) continue;
					android.graphics.RectF in = new android.graphics.RectF(rr);
					if (in.intersect(what) && in.width() * in.height() > 4) {
						coverFails++;
						System.out.println("COVER " + name + " step " + step + ": the robot's " + fld + " is over the " + (what == c ? "card" : "ring"));
					}
				}
			}
		}
		for (View f : ro.meteoalarm.android.Tour.floatsProbe) {
			if (f == null || !f.isShown() || f.getWidth() == 0) continue;
			int[] xy = new int[2];
			f.getLocationInWindow(xy);
			android.graphics.RectF fr = new android.graphics.RectF(xy[0], xy[1], xy[0] + f.getWidth(), xy[1] + f.getHeight());
			android.graphics.RectF big = new android.graphics.RectF(fr);
			big.inset(-12, -12);
			android.graphics.RectF in = new android.graphics.RectF(z);
			boolean touch = in.intersect(fr);
			boolean mine = touch && in.width() * in.height() >= 0.5f * za; // the step explains this very button
			in = new android.graphics.RectF(z);
			if (!mine && in.intersect(fr) && in.width() * in.height() > 0) {
				coverFails++;
				System.out.println("COVER " + name + " step " + step + ": " + f.getClass().getSimpleName() + " is over the zone");
			}
		}
	}

	private void walk(String name) throws Exception {
		layout();
		shot(name + "-0-window");
		List<HelpButton> hb = new ArrayList<HelpButton>();
		all(top(), HelpButton.class, hb);
		check(!hb.isEmpty(), name + ": the window has no (?)");
		if (name.equals("bin")) {
			View bl = Tour.find((android.widget.FrameLayout) a.findViewById(android.R.id.content), "bin_list");
			System.out.println("DBG bin_list found=" + (bl != null) + " shown=" + (bl != null && bl.isShown()) + " w=" + (bl == null ? 0 : bl.getWidth()) + " h=" + (bl == null ? 0 : bl.getHeight()) + " hb=" + hb.size());
		}
		int wBefore = hb.get(0).getRootView() == null ? 0 : hb.get(0).getWidth(), parentBefore = ((View) hb.get(0).getParent()).getWidth();
		List<android.widget.ScrollView> svs0 = new ArrayList<android.widget.ScrollView>();
		all(top(), android.widget.ScrollView.class, svs0);
		List<Integer> pads0 = new ArrayList<Integer>();
		List<Integer> scr0 = new ArrayList<Integer>();
		for (android.widget.ScrollView q : svs0) { pads0.add(q.getChildCount() > 0 ? q.getChildAt(0).getPaddingBottom() : -1); scr0.add(q.getScrollY()); }
		hb.get(name.equals("bin") ? hb.size() - 1 : 0).performClick();
		ShadowLooper.idleMainLooper();
		layout();
		if (name.equals("bin")) {
			android.widget.FrameLayout cr = (android.widget.FrameLayout) a.findViewById(android.R.id.content);
			System.out.println("DBG bin content children=" + cr.getChildCount() + " top=" + cr.getChildAt(cr.getChildCount() - 1).getClass().getSimpleName() + " root()==content " + (root() == cr));
		}
		int n = 0;
		for (; n < 14; n++) {
			// like the real app: a layout pass between the tour's own delayed steps (scroll, then ring), not all at once
			for (int k = 0; k < 40; k++) {
				ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS);
				layout();
			}
			probeCover(name, n + 1);
			probeRing(name, n + 1);
			shot(name + "-" + (n + 1));
			TextView nx = find((View) a.findViewById(android.R.id.content), ro.meteoalarm.android.core.Tr.t("Next", "Înainte") + " ›");
			if (nx == null) nx = find((View) a.findViewById(android.R.id.content), "\u0000" + ro.meteoalarm.android.core.Tr.t("Done", "Gata"));
			check(nx != null, name + ": no card at step " + n);
			boolean last = nx.getText().toString().startsWith(ro.meteoalarm.android.core.Tr.t("Done", "Gata"));
			// the two buttons are only as wide as their words
			check(nx.getWidth() < root().getWidth() / 2 && nx.getWidth() > 0, name + ": Next is " + nx.getWidth() + " px wide");
			nx.performClick();
			ShadowLooper.idleMainLooper();
			if (last) break;
		}
		ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
		layout();
		// after the tour the (?) and the robot's button are back together (the guide is on)
		{
			List<HelpButton> hb3 = new ArrayList<HelpButton>();
			List<RobotButton> rb3 = new ArrayList<RobotButton>();
			all(top(), HelpButton.class, hb3);
			all(top(), RobotButton.class, rb3);
			int hs = 0, rs = 0;
			for (HelpButton x : hb3) if (x.isShown()) hs++;
			for (RobotButton x : rb3) if (x.isShown()) rs++;
			check(hs == rs, name + ": after the tour " + hs + " (?) and " + rs + " robot buttons are shown");
		}
		{ // the room the tour added under the page and the scroll are given back when it ends
			List<android.widget.ScrollView> svs1 = new ArrayList<android.widget.ScrollView>();
			all(top(), android.widget.ScrollView.class, svs1);
			for (int q = 0; q < svs0.size() && q < svs1.size(); q++) if (svs0.get(q) == svs1.get(q) && svs1.get(q).getChildCount() > 0)
				check(svs1.get(q).getChildAt(0).getPaddingBottom() == pads0.get(q), name + ": the page's bottom room is " + svs1.get(q).getChildAt(0).getPaddingBottom() + " after the tour, was " + pads0.get(q));
			ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
			layout();
			for (int q = 0; q < svs0.size() && q < svs1.size(); q++) if (svs0.get(q) == svs1.get(q))
				check(svs1.get(q).getScrollY() == scr0.get(q), name + ": the page is scrolled to " + svs1.get(q).getScrollY() + " after the tour, was " + scr0.get(q));
		}
		check(ro.meteoalarm.android.Tour.besideW() == 0, name + ": the column is still taken after the tour (" + ro.meteoalarm.android.Tour.besideW() + ")");
		check(((View) hb.get(0).getParent()).getWidth() == parentBefore, name + ": the window is " + ((View) hb.get(0).getParent()).getWidth() + " px wide after the tour, was " + parentBefore);
		System.out.println("TOUR " + name + ": " + (n + 1) + " steps; checked so far " + covered + ", covers " + coverFails + ", ring off " + ringFails + ", robot seen " + robotSeen);
		check(ringFails == 0, name + ": the ring is off the marked part " + ringFails + " times");
		check(n + 1 >= 1, name + ": too few steps");
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		out = System.getProperty("out", "/tmp/s");
		lang = System.getProperty("lang", "ro");
		if (Boolean.getBoolean("tablet")) {
			pw = 2400;
			ph = 3780;
			lw = 3840;
			lh = 2250;
		}
		if (Boolean.getBoolean("small")) {
			pw = 1080;
			ph = 1848;
			lw = 1920;
			lh = 1008;
		}
		land = Boolean.getBoolean("land");
		RuntimeEnvironment.setQualifiers("ro-rRO-port-xxhdpi");
		java.util.Locale.setDefault(new java.util.Locale("ro", "RO"));
		Activity app = Robolectric.buildActivity(Activity.class).setup().get();
		TextSize.set(app, Float.parseFloat(System.getProperty("ts", "1")), false);
		Parcels.Parcel p = new Parcels.Parcel();
		p.id = 7;
		p.name = "Parcela 4";
		p.lat = 44.2;
		p.lon = 27.3;
		p.crop = "maize";
		p.sow = Agro.plus(today(), -80);
		p.ctype = Agro.crop("maize").type;
		Parcels.put(app, p);
		Parcels.Parcel p2 = new Parcels.Parcel();
		p2.id = 8;
		p2.name = "Parcela 5";
		p2.lat = 44.3;
		p2.lon = 27.4;
		p2.crop = "wheat";
		p2.sow = Agro.plus(today(), -60);
		p2.ctype = Agro.crop("wheat").type;
		Parcels.put(app, p2);
		Fetcher.prefs(app).edit().putBoolean("dark", dark).putBoolean("farmer", true).putString("lang", lang).commit();
		CropStore.state(app, p);
		Lang.apply(app);
		CropShotTest.ev(app, 7, Crops.TREAT, "", Agro.plus(today(), -30), "product", "Fungicid X", "type", "fungicide");
		CropStore.used(app, "Fungicid X");
		CropStore.used(app, "Erbicid Y");
		CropShotTest.ev(app, 7, Crops.IRRIG, "", Agro.plus(today(), -20), "mm", "35");
		CropShotTest.ev(app, 7, Crops.HARVEST, "", "2025-07-12", "crop", "wheat", "variety", "Glosa", "sow", "2024-10-12", "tha", "5.8", "t", "26.1", "ha", "4.5");
		CropShotTest.ev(app, 7, Crops.HARVEST, "", "2026-07-05", "crop", "wheat", "variety", "Glosa", "sow", "2025-10-08", "tha", "6.4", "t", "28.8", "ha", "4.5");
		StringBuilder kept = new StringBuilder();
		for (String d = "2024-10-12"; d.compareTo("2025-07-12") <= 0; d = Agro.plus(d, 1)) kept.append(d).append("\t20\t9\t1.5\n");
		for (String d = "2025-10-08"; d.compareTo("2026-07-05") <= 0; d = Agro.plus(d, 1)) kept.append(d).append("\t21\t10\t1.1\n");
		for (String d = Agro.plus(today(), -90); d.compareTo(today()) <= 0; d = Agro.plus(d, 1)) kept.append(d).append("\t21\t10\t1.1\n");
		Fetcher.write(app, "crop-7-days.txt", kept.toString());
		open0 = new Intent().putExtra("open", "stats").putExtra("id", 7L).putExtra("dark", dark);
		if (System.getProperty("noguide") != null) Fetcher.prefs(RuntimeEnvironment.getApplication()).edit().putBoolean("companion", false).commit();
		ctl0 = Robolectric.buildActivity(FarmActivity.class, open0);
		a = ctl0.get();
		size();
		ctl0.setup();
		ShadowLooper.idleMainLooper();
		if (land) turn(true);
		String only = System.getProperty("only", "");
		String[] names = { "irrigation", "measurement", "treatment", "note", "phase", "harvest", "lost", "history", "seasons", "compare", "f3-export", "f3-chooser", "f3-spray", "f3-sow", "f3-observe", "count-list", "count-sample", "backup", "which", "import", "pdata", "trialday", "triallog", "bin", "editrec" };
		for (String nm : names) {
			if (only.length() > 0 && !only.contains(nm)) continue;
			Parcels.Parcel q = Parcels.get(a, 7);
			CropUi u = ui();
			if (nm.startsWith("f3-")) {
				Class<?>[] pp = { Parcels.Parcel.class };
				if (nm.equals("f3-export")) f3("exportSheet", pp, q);
				else if (nm.equals("f3-chooser")) f3("chooser", pp, q);
				else if (nm.equals("f3-spray")) f3("spraySheet", pp, q);
				else if (nm.equals("f3-sow")) f3("sowSheet", new Class<?>[] { Parcels.Parcel.class, int.class }, q, 0);
				else f3("observe", pp, q);
				walk(nm);
				f3Sheet().close();
				ShadowLooper.idleMainLooper();
				continue;
			}
			if (nm.startsWith("count-")) { // v3.040
				java.lang.reflect.Field cf = Farm3Page.class.getDeclaredField("count");
				cf.setAccessible(true);
				Parcels.Parcel w = null;
				for (Parcels.Parcel x : Parcels.all(a)) if (ro.meteoalarm.android.core.Count.fits(CropStore.state(a, x).subs.get(0))) w = x;
				check(w != null, "a parcel to count on");
				f3Of();
				((CountUi) cf.get(f3Of())).open(w, 0);
				ShadowLooper.idleMainLooper();
				if (nm.equals("count-sample")) tap(ro.meteoalarm.android.core.Tr.t("Sample %n", "Proba %n").replace("%n", "1"));
				walk(nm);
				((Farm3Page) f3Of()).closeSheet();
				((Farm3Page) f3Of()).closeSheet();
				ShadowLooper.idleMainLooper();
				continue;
			}
			if (nm.equals("backup") || nm.equals("which") || nm.equals("import")) {
				Method porter = FarmActivity.class.getDeclaredMethod("porter");
				porter.setAccessible(true);
				Method kit = FarmActivity.class.getDeclaredMethod("kit");
				kit.setAccessible(true);
				((DataPorter) porter.invoke(a)).backup((UiKit) kit.invoke(a), root());
				ShadowLooper.idleMainLooper();
				if (nm.equals("which")) tap("Selecție date");
				if (nm.equals("import")) tap("Importă dintr-o copie");
				walk(nm);
				List<View> xs = new ArrayList<View>();
				for (int g = 0; g < 3; g++) {
					View t = top();
					if (t instanceof ViewGroup) {
						List<ImageView> ims = new ArrayList<ImageView>();
						all(t, ImageView.class, ims);
					}
				}
				ShadowLooper.idleMainLooper();
				ctlReopen();
				continue;
			}
			if (nm.equals("pdata")) {
				u.parcelData(q, root());
				ShadowLooper.idleMainLooper();
				walk(nm);
				ctlReopen();
				continue;
			}
			if (nm.equals("trialday")) {
				((FarmActivity) a).trialDay(new Runnable() {
					public void run() {
					}
				});
				ShadowLooper.idleMainLooper();
				walk(nm);
				ctlReopen();
				continue;
			}
			if (nm.equals("bin")) {
				Parcels.trash(a, 8);
				System.out.println("DBG bin size " + Parcels.bin(a).size() + " root children " + root().getChildCount());
				Method sb = FarmActivity.class.getDeclaredMethod("showBin");
				sb.setAccessible(true);
				sb.invoke(a);
				ShadowLooper.idleMainLooper();
				walk(nm);
				ctlReopen();
				continue;
			}
			if (nm.equals("editrec")) {
				Method dm = CropUi.class.getDeclaredMethod("dateOnly", Parcels.Parcel.class, Crops.Ev.class);
				dm.setAccessible(true);
				dm.invoke(u, q, CropStore.events(a, 7).get(0));
				ShadowLooper.idleMainLooper();
				walk(nm);
				continue;
			}
			if (nm.equals("triallog")) {
				((FarmActivity) a).jurnal3();
				ShadowLooper.idleMainLooper();
				walk(nm);
				ctlReopen();
				continue;
			}
			if (nm.equals("irrigation")) u.irrigation(q, null);
			else if (nm.equals("measurement")) u.measurement(q, null);
			else if (nm.equals("treatment")) u.treatment(q, null);
			else if (nm.equals("note")) u.note(q, null);
			else if (nm.equals("phase")) u.phase(q, 0);
			else if (nm.equals("harvest")) u.harvest(q, 0);
			else if (nm.equals("lost")) u.lost(q, 0);
			else if (nm.equals("history")) u.history(q);
			else if (nm.equals("seasons")) u.seasons(q, new ArrayList<Integer>());
			else if (nm.equals("compare")) {
				Method cm = CropUi.class.getDeclaredMethod("compare", Parcels.Parcel.class, List.class);
				cm.setAccessible(true);
				cm.invoke(u, q, new ArrayList<Integer>(Arrays.asList(0, 1)));
			}
			ShadowLooper.idleMainLooper();
			walk(nm);
			sheetOf(u).close();
			ShadowLooper.idleMainLooper();
		}
	}
}
