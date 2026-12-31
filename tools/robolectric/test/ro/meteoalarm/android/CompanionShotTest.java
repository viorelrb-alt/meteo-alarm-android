package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Intent;
import android.content.res.AssetManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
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
import ro.meteoalarm.android.core.Tr;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * v3.031: the companion of the farmer (the round book) in Fermier 2.0 and 3.0.
 * Per kind of work: the whole road (the question, the work, the parcel, the window, the record, "What else?"), the book's places
 * (four corners and the middle of the edges), the panel always inside the screen, the keyboard, stop and restart.
 * -Dts -Ddark -Dout [-Df3=false] [-Dsmall | -Dtablet] [-Dland] [-Dlang=de]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE, shadows = ShadowPdf.class)
public class CompanionShotTest {
	private int pw = 1152, ph = 2400, lw = 2410, lh = 1017;
	private Activity a;
	private boolean dark, land, f3;
	private String out, lang;
	private final List<String> bad = new ArrayList<String>();
	private final List<String> said = new ArrayList<String>();

	private void size() {
		int w = land ? lw : pw, h = land ? lh : ph;
		RuntimeEnvironment.setQualifiers((lang.equals("ro") ? "ro-rRO-" : lang + "-") + "w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land ? "land" : "port") + "-xxhdpi");
		a.getResources().getDisplayMetrics().widthPixels = w;
		a.getResources().getDisplayMetrics().heightPixels = h;
	}

	private Object get(String name) throws Exception {
		Field f = FarmActivity.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(a);
	}

	private FrameLayout outer() throws Exception {
		return (FrameLayout) get("outerView");
	}

	private FrameLayout root() throws Exception {
		return (FrameLayout) get("root");
	}

	private Companion comp() throws Exception {
		return (Companion) get("companion");
	}

	private void shot(String name) throws Exception {
		CropShotTest.shot(outer(), land ? lw : pw, land ? lh : ph, dark, out + "-" + name + ".png");
		try {
			Field bf = Companion.class.getDeclaredField("book");
			bf.setAccessible(true);
			View bk = (View) bf.get(comp());
			if (System.getProperty("bookpos") != null) System.out.println("COMPANION BOOKPOS " + name + " " + Math.round(bk.getX()) + " " + Math.round(bk.getY()) + " " + bk.getWidth() + " " + bk.getVisibility());
			if (name.length() > 2 && Character.isDigit(name.charAt(0))) {
				int vis = bk.getVisibility();
				bk.setVisibility(View.INVISIBLE); bk.setAlpha(0f);
				CropShotTest.shot(outer(), land ? lw : pw, land ? lh : ph, dark, out + "-" + name + "-CLEAN.png");
				bk.setVisibility(vis); bk.setAlpha(1f);
			}
		} catch (Exception e) {
		}
	}

	private static <T> void all(View v, Class<T> c, List<T> to) {
		if (c.isInstance(v)) to.add(c.cast(v));
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) all(((ViewGroup) v).getChildAt(i), c, to);
	}

	/** v3.031: the bubble shows TEXT, whole on the screen, off the buttons and the fields, and its text is 14 dp at every text size (v3.032.03, Viorel 31.12). */
	private void bubbleCheck(String where, String text) throws Exception {
		java.lang.reflect.Field f = Companion.class.getDeclaredField("bubble");
		f.setAccessible(true);
		TextView b = (TextView) f.get(comp());
		if (b.getVisibility() != View.VISIBLE || b.getWidth() <= 0) {
			// a dense window at the largest text leaves no free place for a bubble: it does not show (designed); anywhere else it must
			if (Float.parseFloat(System.getProperty("ts", "1")) >= (land || Boolean.getBoolean("small") ? 1.5f : 2f)) said.add(where + ": NO FREE PLACE for the bubble (large text, dense window)");
			else bad.add(where + ": no bubble");
			return;
		}
		check(text.equals(b.getText().toString()), where + ": the bubble says \"" + b.getText() + "\"");
		int[] r = rect(b, layer());
		int[] lr = { 0, 0, layer().getWidth(), layer().getHeight() };
		check(r[0] >= lr[0] && r[1] >= lr[1] && r[2] <= lr[2] && r[3] <= lr[3], where + ": the bubble is not whole on the screen " + java.util.Arrays.toString(r));
		check(overlapWith(r, 300) == 0, where + ": the bubble covers a button or a field " + java.util.Arrays.toString(r));
		check(Math.abs(b.getTextSize() - 14 * a.getResources().getDisplayMetrics().density) < 1, where + ": the bubble's text is not 14 dp " + b.getTextSize());
		said.add(where + ": \"" + text + "\" " + java.util.Arrays.toString(r) + " textsize " + b.getTextSize());
	}

	private void idle() {
		if (Boolean.getBoolean("fly")) for (int t = 0; t < 600; t += 16) frame();
		else ShadowLooper.idleMainLooper(600, TimeUnit.MILLISECONDS);
	}

	// --- v3.032: every frame of a flight: how many flights, stops, turns back; how often the page changes its half

	private String act = "";
	private Object lastFlight;
	private int flights, halves, back, stops, still;
	private float fromX, fromY, toX, toY, far;
	private String half = "";

	/** One frame of 16 ms, looked at. */
	private void frame() {
		ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS);
		try {
			Companion c = comp();
			if (c == null) return;
			Field f = Companion.class.getDeclaredField("flight");
			f.setAccessible(true);
			Object now = f.get(c);
			View b = book();
			if (now != null && now != lastFlight) {
				flights++;
				said.add("FLIGHT " + act + " at " + android.os.SystemClock.uptimeMillis() + " from " + Math.round(b.getX()) + "," + Math.round(b.getY()) + (lastFlight != null ? " (the one before was still going)" : "") + ", open " + c.isOpen());
				far = 0;
				still = 0;
				fromX = b.getX();
				fromY = b.getY();
			} else if (now != null) {
				// away from where it left, in every frame further along (the arch goes up and down: the longer of the two ways counts)
				float d = Math.max(Math.abs(b.getX() - fromX), Math.abs(b.getY() - fromY));
				boolean side = Math.abs(b.getX() - fromX) > Math.abs(b.getY() - fromY);
				if (side && d < far - 2) back++;
				still = Math.abs(b.getX() - toX) < 0.01f && Math.abs(b.getY() - toY) < 0.01f ? still + 1 : 0;
				if (still == 4) stops++;
				far = Math.max(far, d);
			}
			toX = b.getX();
			toY = b.getY();
			if (now != null || lastFlight != null) lastFlight = now;
			String h = Tour.robotSide() ? "page at " + Tour.insetLeft() : "whole page";
			if (half.length() > 0 && !half.equals(h)) halves++;
			half = h;
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	/** A new act of the farmer begins. */
	private void act(String name) {
		act = name;
		flights = halves = back = stops = 0;
		try {
			startAt = comp() == null ? "" : Math.round(book().getX()) + "," + Math.round(book().getY());
		} catch (Exception e) {
			startAt = "";
		}
	}

	private String startAt = "";

	/** The act is over: one flight at most, straight, and the page changes its half once at most. */
	private void acted() throws Exception {
		said.add("TRACE " + act + ": " + flights + " flight(s), " + back + " back, " + stops + " stops, page changed " + halves + " time(s), now " + half + "; robot " + startAt + " > " + Math.round(book().getX()) + "," + Math.round(book().getY()));
		if (flights > 1) bad.add(act + ": the robot flies " + flights + " times");
		if (back > 0) bad.add(act + ": the robot turns back");
		if (stops > 0) bad.add(act + ": the robot stops on its way");
		if (halves > 1) bad.add(act + ": the page changes its half " + halves + " times");
	}

	/** The layer of the companion (the last child of the outer frame). */
	private ViewGroup layer() throws Exception {
		return (ViewGroup) outer().getChildAt(outer().getChildCount() - 1);
	}

	private int h0() throws Exception {
		return layer().getHeight();
	}

	private ViewGroup panel() throws Exception {
		return (ViewGroup) layer().getChildAt(0);
	}

	private View book() throws Exception {
		return layer().getChildAt(1);
	}

	private boolean startsWithText(View in, String prefix) {
		List<TextView> l = new ArrayList<TextView>();
		all(in, TextView.class, l);
		for (TextView t : l) if (t.isShown() && t.getText().toString().startsWith(prefix)) return true;
		return false;
	}

	private TextView find(View in, String text) {
		List<TextView> l = new ArrayList<TextView>();
		all(in, TextView.class, l);
		for (TextView t : l) if (t.getText().toString().equals(text) && t.isShown()) return t;
		return null;
	}

	private void click(View v) {
		while (v != null && !v.hasOnClickListeners()) v = (View) v.getParent();
		v.performClick();
		idle();
	}

	/** A touch on the book (it handles the touch itself: down, up, no move). */
	private void tapBook() throws Exception {
		View b = book();
		long t = android.os.SystemClock.uptimeMillis();
		b.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, 5, 5, 0));
		b.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 50, android.view.MotionEvent.ACTION_UP, 5, 5, 0));
		idle();
	}

	private boolean tapPanel(String text) throws Exception {
		TextView t = find(panel(), text);
		if (t == null) {
			bad.add("no option in the panel: " + text + " (panel: " + texts(panel()) + ")");
			return false;
		}
		click(t);
		return true;
	}

	private boolean tapIn(View in, String text) throws Exception {
		TextView t = find(in, text);
		if (t == null) return false;
		click(t);
		return true;
	}

	private String texts(View v) {
		List<TextView> l = new ArrayList<TextView>();
		all(v, TextView.class, l);
		StringBuilder b = new StringBuilder();
		for (TextView t : l) b.append(b.length() > 0 ? " | " : "").append(t.getText());
		return b.toString();
	}

	private void check(boolean ok, String what) {
		if (!ok) bad.add(what);
	}

	/** The rectangle of V in the layer's coordinates. */
	private int[] rect(View v, View ancestor) {
		int x = 0, y = 0;
		View c = v;
		while (c != null && c != ancestor) {
			x += c.getLeft() + Math.round(c.getTranslationX());
			y += c.getTop() + Math.round(c.getTranslationY());
			c = (View) c.getParent();
		}
		return new int[] { x, y, x + v.getWidth(), y + v.getHeight() };
	}

	/** The book and the panel inside the screen; every text of the panel inside the panel; the book 64 dp. */
	private void inside(String where) throws Exception {
		int w = land ? lw : ph == 0 ? 0 : pw, h = land ? lh : ph;
		shot("tmp");
		float dp = a.getResources().getDisplayMetrics().density;
		View b = book();
		int[] bb = rect(b, layer());
		check(Math.abs(b.getWidth() - Math.round(76 * dp)) <= 1 && b.getHeight() == b.getWidth(), where + ": the robot view is " + b.getWidth() + " px, not 76 dp (64 dp drawing + 6 dp shadow each side)");
		float mid = bb[0] + b.getWidth() / 2f, edge = 2 * dp + 1;
		if (panel().getVisibility() != View.VISIBLE) check(mid < w / 2f ? bb[0] <= (a.getResources().getDisplayMetrics().density * 2 + layer().getPaddingLeft() + 1) : bb[2] >= w - layer().getPaddingRight() - edge, where + ": the robot is not on an edge " + java.util.Arrays.toString(bb));
		check(bb[0] >= 0 && bb[1] >= 0 && bb[2] <= w && bb[3] <= h, where + ": the book out of the screen " + java.util.Arrays.toString(bb));
		ViewGroup pn = panel();
		if (pn.getVisibility() != View.VISIBLE) return;
		int[] pr = rect(pn, layer());
		check(pr[0] >= 0 && pr[1] >= 0 && pr[2] <= w && pr[3] <= h, where + ": the panel out of the screen " + java.util.Arrays.toString(pr) + " in " + w + "x" + h);
		List<TextView> l = new ArrayList<TextView>();
		all(pn, TextView.class, l);
		ScrollView sv = null;
		List<ScrollView> ss = new ArrayList<ScrollView>();
		all(pn, ScrollView.class, ss);
		if (!ss.isEmpty()) sv = ss.get(0);
		for (TextView t : l) {
			if (!t.isShown() || sv == null) continue;
			int[] r = rect(t, pn);
			boolean inScroll = isIn(t, sv);
			// a text of the scrolling body may go below the visible part (it scrolls); its width must be inside
			check(r[0] >= 0 && r[2] <= pn.getWidth(), where + ": text wider than the panel: " + t.getText());
			if (!inScroll) check(r[1] >= 0 && r[3] <= pn.getHeight(), where + ": head text outside the panel: " + t.getText());
			check(t.getEllipsize() == null, where + ": ellipsis on " + t.getText());
		}
		phone(where, pn, pr);
		// the book and the panel do not cover each other
		boolean over = bb[0] < pr[2] && bb[2] > pr[0] && bb[1] < pr[3] && bb[3] > pr[1];
		if (over) said.add(where + ": the panel covers the book (clamped)");
	}

	/** Robolectric's window keeps its first size: the page gets the size of the turned screen. */
	private void whole() throws Exception {
		int w = land ? lw : pw, h = land ? lh : ph;
		android.view.ViewGroup.LayoutParams l = outer().getLayoutParams();
		if (l.width == w && l.height == h) return;
		l.width = w;
		l.height = h;
		outer().setLayoutParams(l);
	}

	private void turn(boolean l) throws Exception {
		land = l;
		size();
		a.onConfigurationChanged(a.getResources().getConfiguration());
		// Robolectric does not lay the window out again for the turned screen: done here, as the phone would
		whole();
		idle();
		idle();
	}

	/** Weighted overlap of the book (or the panel) with what the farmer touches or reads in the window. */
	private long overlapWith(int[] r, int minWeight) throws Exception {
		long s = 0;
		for (int[] o : comp().debugObstacles()) {
			if (o[4] < minWeight) continue;
			long w = Math.min(r[2], o[2]) - Math.max(r[0], o[0]), h = Math.min(r[3], o[3]) - Math.max(r[1], o[1]);
			if (w > 0 && h > 0) s += w * h;
		}
		return s;
	}

	/** Is there a place for the book that touches nothing (a 64 dp square on the 8 dp grid)? */
	private boolean freeSpot() throws Exception {
		return freeSpot(1);
	}

	private boolean freeSpot(int minWeight) throws Exception {
		float dp = a.getResources().getDisplayMetrics().density;
		int bp = Math.round(64 * dp), pad = Math.round(6 * dp), m = Math.round(10 * dp), step = Math.round(8 * dp), e = Math.round(2 * dp);
		int w = land ? lw : pw, h = land ? lh : ph;
		ViewGroup ly = layer();
		// the drawing (64 dp) sits on the left edge or the right edge of the screen
		int y0 = ly.getPaddingTop() + m + pad, y1 = h - ly.getPaddingBottom() - m - pad - bp; // the 76 dp view stays inside the layer's margin, so the drawing is 6 dp further in
		int[] xs = { ly.getPaddingLeft() + e + pad, w - ly.getPaddingRight() - e - pad - bp };
		for (int y = y0; y <= y1; y += step)
			for (int x : xs)
				if (overlapWith(new int[] { x, y, x + bp, y + bp }, minWeight) == 0) {
					if (System.getProperty("bookpos") != null) System.out.println("COMPANION FREE " + x + " " + y + " w" + minWeight);
					return true;
				}
		return false;
	}

	/** v3.032: the robot's phone: no text under 11 sp, the buttons as wide as the phone and 48 dp to touch, 4 rows of text (or all of it) or 3 options. */
	private void phone(String where, ViewGroup pn, int[] pr) throws Exception {
		float dp = a.getResources().getDisplayMetrics().density, sp = a.getResources().getDisplayMetrics().scaledDensity;
		List<TextView> l = new ArrayList<TextView>();
		all(pn, TextView.class, l);
		ScrollView sv = null;
		List<ScrollView> ss = new ArrayList<ScrollView>();
		all(pn, ScrollView.class, ss);
		sv = ss.get(0);
		float least = 99;
		int wrapped = 0;
		for (TextView t : l) {
			if (!t.isShown() || t.getText().length() == 0) continue;
			least = Math.min(least, t.getTextSize() / sp);
			if (t.hasOnClickListeners()) {
				// v3.032.04: over a tall window the two buttons stand side by side: together they are as wide as the phone
				boolean beside = t.getParent() instanceof android.widget.LinearLayout && ((android.widget.LinearLayout) t.getParent()).getOrientation() == android.widget.LinearLayout.HORIZONTAL && ((ViewGroup) t.getParent()).getChildCount() == 2;
				int bw = beside ? ((ViewGroup) t.getParent()).getChildAt(1).getRight() - ((ViewGroup) t.getParent()).getChildAt(0).getLeft() : t.getWidth();
				check(bw >= pn.getWidth() - pn.getPaddingLeft() - pn.getPaddingRight() - 16 * dp, where + ": a button narrower than the phone: " + t.getText());
				check(t.getHeight() >= 48 * dp - 1, where + ": a button lower than 48 dp: " + t.getText());
				if (t.getLineCount() > 1) wrapped++;
			} else if (isIn(t, sv)) {
				int vis = 0;
				for (int k = 0; k < t.getLineCount(); k++) if (t.getTop() + t.getLayout().getLineBottom(k) <= sv.getHeight() + 2) vis++;
				check(vis >= Math.min(4, t.getLineCount()), where + ": only " + vis + " of " + t.getLineCount() + " rows of text");
			}
		}
		check(least >= 10.95f, where + ": text of " + least + " sp in the phone");
		if (wrapped > 0) said.add(where + ": " + wrapped + " buttons on two rows");
		int W = layer().getWidth(), H = layer().getHeight();
		if (W > H && H < 500 * dp) {
			check(overlapWith(pr, 1) == 0, where + ": the phone covers the page beside it");
			int[] bb = rect(book(), layer());
			int pd = Math.round(6 * dp);
			long o = overlapWith(new int[] { bb[0] + pd, bb[1] + pd, bb[2] - pd, bb[3] - pd }, 1);
			check(o == 0, where + ": the robot beside its phone covers the page");
		} else check(pr[0] <= 9 * dp || pr[2] >= W - 9 * dp, where + ": the phone is not at a side of the screen");
		said.add(where + ": phone " + Math.round((pr[2] - pr[0]) / dp) + "x" + Math.round((pr[3] - pr[1]) / dp) + " dp, " + Math.round(100f * (pr[3] - pr[1]) / H) + "%, least " + least + " sp");
	}

	/** Is there a place for a panel of this size that touches nothing of weight minWeight or more (24 px grid)? */
	private boolean panelFreeSpot(int pw0, int ph0, int minWeight) throws Exception {
		float dp = a.getResources().getDisplayMetrics().density;
		int step = Math.round(12 * dp), m = Math.round(10 * dp);
		int w = land ? lw : pw, h = land ? lh : ph;
		ViewGroup ly = layer();
		int x0 = ly.getPaddingLeft() + m, y0 = ly.getPaddingTop() + m, x1 = w - ly.getPaddingRight() - m - pw0, y1 = h - ly.getPaddingBottom() - m - ph0;
		for (int y = y0; y <= y1; y += step)
			for (int x : new int[] { x0, x1 }) // only at a side of the screen
				if (overlapWith(new int[] { x, y, x + pw0, y + ph0 }, minWeight) == 0) return true;
		return false;
	}

	private static int countBooks(View v) {
		int n = v.getClass().getName().endsWith("Companion$Book") ? 1 : 0;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) n += countBooks(((ViewGroup) v).getChildAt(i));
		return n;
	}

	/** The book touches nothing of the window under it (when a free place exists); the panel does not cover Save. */
	private void clear(String where, boolean panelOpen) throws Exception {
		shot("tmp");
		if (!panelOpen) comp().dodge(); // after the layout of the test's size, as the phone does it
		// v3.032: the robot's button stands on the same line as the (?), at its left
		List<HelpButton> hs = new ArrayList<HelpButton>();
		all(outer(), HelpButton.class, hs);
		for (HelpButton q : hs) if (q.isShown() && q.getAlpha() > 0 && q.robot != null && q.robot.getVisibility() == View.VISIBLE) {
			int[] qr = rect(q, outer()), rr = rect(q.robot, outer());
			check(Math.abs(qr[1] - rr[1]) <= 3 && rr[0] < qr[0], where + ": the robot's button is not beside the (?): " + java.util.Arrays.toString(rr) + " / " + java.util.Arrays.toString(qr));
		}
		int[] bb = rect(book(), layer());
		int pd = Math.round(6 * a.getResources().getDisplayMetrics().density); // the robot's drawing is 6 dp inside its view
		bb = new int[] { bb[0] + pd, bb[1] + pd, bb[2] - pd, bb[3] - pd };
		long fields = overlapWith(bb, 300), labels = overlapWith(bb, 1);
		if (!panelOpen) {
			if (fields > 0 && freeSpot(300)) bad.add(where + ": the book covers a button or a field although there is a free place");
			else if (fields > 0) said.add(where + ": the book covers a field, no free place");
			if (labels > 0 && freeSpot()) bad.add(where + ": the book covers a label although there is a free place");
			else if (labels > 0) said.add(where + ": the book covers a label, no free place");
		} else {
			int[] pr = rect(panel(), layer());
			TextView sv = find(root(), Tr.t("Save", "Salvează"));
			if (sv == null) sv = find(root(), "✓ " + Tr.t("Save", "Salvează"));
			if (sv != null) {
				int[] sr = rect(sv, outer());
				boolean over = pr[0] < sr[2] && pr[2] > sr[0] && pr[1] < sr[3] && pr[3] > sr[1];
				check(!over, where + ": the panel covers Save");
			}
			// the panel must not cover a button, a field, Save or the part the hint speaks of (weight 300+),
			// unless there is no place of its size that touches none of them (then it is said, never passed as good)
			// Save and the part the hint names (weight 600+) are never covered when a place of the panel's size avoids them
			if (overlapWith(pr, 600) > 0) {
				if (panelFreeSpot(pr[2] - pr[0], pr[3] - pr[1], 600)) bad.add(where + ": the panel covers Save or the part it names although there is a place that does not");
				else said.add(where + ": NO PLACE avoiding Save and the named part");
			}
			int hair = Math.round(2 * a.getResources().getDisplayMetrics().density); // 2 dp over a card's border is not a covered field
			long pf = overlapWith(new int[] { pr[0] + hair, pr[1] + hair, pr[2] - hair, pr[3] - hair }, 300);
			if (pf > 0) {
				if (panelFreeSpot(pr[2] - pr[0], pr[3] - pr[1], 300)) bad.add(where + ": the panel covers a button, a field or the part it speaks of although there is a free place");
				else said.add(where + ": NO FREE PLACE for the panel: it covers a button, a field or the part it speaks of");
			}
			java.lang.reflect.Field hf = Companion.class.getDeclaredField("hintMarks");
			hf.setAccessible(true);
			for (String mk : (String[]) hf.get(comp())) {
				View mv = ro.meteoalarm.android.Tour.find(outer(), mk);
				if (mv == null || mv.getVisibility() != View.VISIBLE) said.add(where + ": part '" + mk + "' not on screen");
				else check(mv.getForeground() != null, where + ": the part '" + mk + "' the hint speaks of is not outlined");
			}
			// the hint text shows whole lines at the edge of its window, and Got it / Stop the guide are fully in the panel
			java.lang.reflect.Field sf = Companion.class.getDeclaredField("scroll");
			sf.setAccessible(true);
			android.widget.ScrollView scr = (android.widget.ScrollView) sf.get(comp());
			if (scr.getHeight() > 0 && scr.getChildAt(0) instanceof ViewGroup) {
				ViewGroup bd = (ViewGroup) scr.getChildAt(0);
				for (int i = 0; i < bd.getChildCount(); i++) {
					if (!(bd.getChildAt(i) instanceof TextView)) continue;
					TextView nt = (TextView) bd.getChildAt(i);
					android.text.Layout lay = nt.getLayout();
					if (lay == null) continue;
					int edge = scr.getHeight() + scr.getScrollY() - nt.getTop();
					for (int ln = 0; ln < lay.getLineCount(); ln++) {
						int lt = lay.getLineTop(ln), lb = lay.getLineBottom(ln);
						if (lt < edge && lb > edge + 2) check(false, where + ": half a line at the bottom of the hint text (line " + ln + ")");
					}
				}
			}
			TextView stop = find(panel(), Tr.t("Stop the guide", "Oprește ghidul"));
			if (stop != null) {
				int[] st = rect(stop, layer());
				check(st[1] >= pr[1] && st[3] <= pr[3] && st[0] >= pr[0] && st[2] <= pr[2], where + ": 'Stop the guide' is not whole inside the panel");
			}
			int books = countBooks(a.getWindow().getDecorView());
			check(books == 1, where + ": " + books + " books on screen");
		}
	}

	private static boolean isIn(View v, View anc) {
		View c = v;
		while (c != null) {
			if (c == anc) return true;
			c = c.getParent() instanceof View ? (View) c.getParent() : null;
		}
		return false;
	}

	private static String today() {
		return String.format(Locale.US, "%tF", new java.util.Date());
	}

	private int events(long id) {
		return CropStore.events(a, id).size();
	}

	private void ask() throws Exception {
		Method m = Companion.class.getDeclaredMethod("ask", String.class);
		m.setAccessible(true);
		m.invoke(comp(), Tr.t("What do you want to do now?", "Ce vrei să faci acum?"));
		idle();
	}

	private void home() throws Exception {
		Method m = FarmActivity.class.getDeclaredMethod("home");
		m.setAccessible(true);
		m.invoke(a);
		idle();
	}

	/** v3.032: no empty strip under the page: what scrolls goes down to the edge of the screen (it ended 38 dp higher in v3.031). */
	private void strip(String where) throws Exception {
		if (f3 || !("pedit".equals(screen()) || "stats".equals(screen()))) return;
		float d = a.getResources().getDisplayMetrics().density;
		int h = land ? lh : ph, low = Integer.MAX_VALUE;
		List<ScrollView> ss = new ArrayList<ScrollView>();
		all(root(), ScrollView.class, ss);
		for (ScrollView v : ss) if (v.isShown() && v.getHeight() > 100 * d) low = Math.min(low, h - rect(v, outer())[3]);
		said.add("STRIP " + where + ": " + (low == Integer.MAX_VALUE ? "no page" : Math.round(low / d) + " dp"));
		check(low != Integer.MAX_VALUE && Math.abs(low) <= 2 * d, where + ": an empty strip of " + Math.round(low / d) + " dp under the page");
	}

	/** Out of the window that is open, with Back, as the farmer does (home() alone leaves it over the list). */
	private void leave() throws Exception {
		for (int i = 0; i < 3 && (find(root(), Tr.t("Cancel", "Renunță")) != null || find(root(), Tr.t("Another product, more details", "Alt produs, mai multe detalii") + " ›") != null); i++) {
			comp().close();
			a.onBackPressed();
			idle();
		}
		check(find(root(), Tr.t("Cancel", "Renunță")) == null, "the window stays open after Back");
	}

	private String screen() throws Exception {
		return (String) get("screen");
	}

	/** Runs MS milliseconds, a frame at a time: the phone is never on the screen while its robot moves; the frames in which it moved. */
	private int watch(String where, int ms) throws Exception {
		float lx = book().getX(), ly = book().getY();
		int moved = 0;
		boolean seen = false;
		for (int t = 0; t < ms; t += 16) {
			frame();
			float x = book().getX(), y = book().getY();
			boolean on = panel().getVisibility() == View.VISIBLE;
			if (Math.abs(x - lx) > 1 || Math.abs(y - ly) > 1) {
				moved++;
				if (on && seen) bad.add(where + ": the phone is on the screen while the robot flies, at " + t + " ms");
				if (moved == 12 || moved == 24) shot("fly-" + where.replace(' ', '-') + "-" + moved);
			}
			seen = on;
			lx = x;
			ly = y;
		}
		said.add(where + ": " + moved + " frames of flight, phone " + (panel().getVisibility() == View.VISIBLE ? "shown" : "away"));
		return moved;
	}

	private void touch(View v, int action, float x, float y, long t0) {
		android.view.MotionEvent e = android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(), action, x, y, 0);
		int[] at = new int[2];
		v.getLocationOnScreen(at);
		e.offsetLocation(-at[0], -at[1]);
		v.dispatchTouchEvent(e);
		e.recycle();
	}

	/** v3.032: with the animations on. */
	private void flights() throws Exception {
		org.robolectric.shadows.ShadowChoreographer.setPaused(true);
		org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16));
		act("start");
		watch("start", 1600);
		acted();
		check(comp().isOpen() && panel().getVisibility() == View.VISIBLE, "start: no phone");
		// the robot and its phone are dragged to the other side
		for (int i = 0; i < 2; i++) {
			int[] at = new int[2];
			book().getLocationOnScreen(at);
			float x = at[0] + book().getWidth() / 2f, y = at[1] + book().getHeight() / 2f, W = layer().getWidth();
			boolean toLeft = land ? panel().getLeft() > W / 4f : comp().bookRect().centerX() > W / 2f; // sideways the robot stands between the page and the phone
			float tx = toLeft ? W * 0.1f : W * 0.9f;
			long t0 = android.os.SystemClock.uptimeMillis();
			act("drag " + i);
			touch(book(), android.view.MotionEvent.ACTION_DOWN, x, y, t0);
			for (int k = 1; k <= 8; k++) {
				touch(book(), android.view.MotionEvent.ACTION_MOVE, x + (tx - x) * k / 8, y - k, t0);
				frame();
				check(panel().getVisibility() != View.VISIBLE, "drag: the phone stays while the robot is dragged");
			}
			touch(book(), android.view.MotionEvent.ACTION_UP, tx, y - 8, t0);
			watch("drag " + i, 1800);
			acted();
			check(comp().isOpen() && panel().getVisibility() == View.VISIBLE, "drag " + i + ": the phone does not come back");
			int[] pr = rect(panel(), layer());
			check(toLeft ? pr[0] < W * 0.1f : pr[2] > W * 0.9f, "drag " + i + ": the phone is not on the side the robot was put " + java.util.Arrays.toString(pr));
			inside("drag " + i);
			shot("fly-drag-" + i);
		}
		// to another window: the hint
		for (int k : new int[] { CompanionText.HARVEST, CompanionText.IRRIG, CompanionText.NOTE, CompanionText.SOW }) {
			String w = CompanionText.workName(k);
			act(w + " works");
			tapPanel(Tr.t("Note a work", "Notez o lucrare"));
			watch("works", 1200);
			acted();
			act(w + " which");
			tapPanel(w);
			watch("which", 1200);
			acted();
			act(w + " hint");
			if (find(panel(), Tr.t("Which parcel?", "Pe ce parcelă?")) != null) tapPanel(Parcels.sorted(a).get(0).name);
			watch("hint", 1800);
			acted();
			check(comp().isOpen() && panel().getVisibility() == View.VISIBLE, w + " hint: no phone");
			if (k == CompanionText.SOW) break;
			act(w + " left with Back");
			leave();
			watch("left", 1600);
			acted();
			act(w + " back to the list");
			home(); // the list asks by itself
			check(comp().isOpen(), w + ": the list does not ask");
			watch("ask", 1600);
			acted();
		}
		check(comp().isOpen() && panel().getVisibility() == View.VISIBLE, "hint: no phone");
		inside("fly hint");
		int[] hp = rect(panel(), layer());
		check(overlapWith(hp, 600) == 0 || !panelFreeSpot(hp[2] - hp[0], hp[3] - hp[1], 600), "fly hint: the phone landed on the lit part " + java.util.Arrays.toString(hp));
		shot("fly-hint");
		// a field is touched: the phone folds, the page gets its width back under the keyboard and is not built again
		List<EditText> ed = new ArrayList<EditText>();
		all(root(), EditText.class, ed);
		EditText f = null;
		for (EditText e : ed) if (e.isShown() && (f == null || f.getForeground() == null && e.getForeground() != null)) f = e;
		if (f != null) {
			f.setFocusableInTouchMode(true);
			f.requestFocus();
			if (f.getForeground() == null) { // not one of the hint's fields: the keyboard folds the phone
				Method cl = Companion.class.getDeclaredMethod("close", boolean.class);
				cl.setAccessible(true);
				cl.invoke(comp(), true);
			}
			// the keyboard is up (no real one here)
			Field kf = FarmActivity.class.getDeclaredField("keys");
			kf.setAccessible(true);
			kf.setBoolean(a, true);
			watch("typing", 1600);
			float ex = book().getX() + book().getWidth() / 2f, ew = layer().getWidth();
			check(ex < ew * 0.12f || ex > ew * 0.88f, "typing: the robot is not at a side " + ex + " of " + ew);
			check(!comp().isOpen(), "typing: the phone stays open");
			check(f.isAttachedToWindow() && f.hasFocus(), "typing: the field was built again under the finger");
			check(!Tour.robotSide(), "typing: the page stays narrow");
			said.add("typing: the field is " + Math.round(f.getWidth() / a.getResources().getDisplayMetrics().density) + " dp wide");
			shot("fly-typing");
			// and down again: the page takes its columns back, what was written stays
			f.setText("Scris");
			kf.setBoolean(a, false);
			f.clearFocus();
			Method fs = FarmActivity.class.getDeclaredMethod("fabSync");
			fs.setAccessible(true);
			fs.invoke(a);
			ShadowLooper.idleMainLooper(2500, TimeUnit.MILLISECONDS);
			ed.clear();
			all(root(), EditText.class, ed);
			boolean kept = false;
			for (EditText e : ed) kept |= e.getText().toString().equals("Scris");
			said.add("typing: after the keyboard the text " + (kept ? "stays" : "is lost"));
			check(kept || f3, "typing: the text is lost when the page takes its columns back");
			shot("fly-typed");
		} else said.add("typing: no field in this window");
		// and turned with the phone open
		home();
		ask();
		watch("ask", 1600);
		for (int i = 0; i < 2; i++) {
			act("turned " + i);
			turn(!land);
			watch("turned " + i, 1500);
			acted();
			check(comp().isOpen() && panel().getVisibility() == View.VISIBLE, "turned " + i + ": no phone, open=" + comp().isOpen());
			inside("fly turned " + i);
			shot("fly-turned-" + i);
		}
		act("closed");
		comp().close();
		watch("closed", 1200);
		acted();
		check(panel().getVisibility() != View.VISIBLE, "closed: the phone stays");
		check(!Tour.robotSide(), "closed: the page stays narrow");
		inside("fly closed");
	}

	private int colour(String name) throws Exception {
		java.lang.reflect.Field f = Companion.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.getInt(comp());
	}

	/** v3.032.05: the robot's phone in the six themes, light and dark: the texts at 4.5:1, the lines at 3:1; a list and a short text (THEMES=1). */
	private void themes(android.content.Context app) throws Exception {
		for (int pal = 0; pal < 6; pal++) for (int d = 0; d < 2; d++) {
			dark = d == 1;
			String w = "theme " + pal + (dark ? " dark" : " light");
			Fetcher.prefs(app).edit().putBoolean("dark", dark).putInt("palette", pal).commit();
			ActivityController<FarmActivity> c = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
			a = c.get();
			size();
			c.setup();
			idle();
			String[][] pairs = { { "pInk", "pHead", "4.5" }, { "pInk", "pBody", "4.5" }, { "pInk", "pPlain", "4.5" }, { "pFillInk", "pFill", "4.5" }, { "pFill", "pBody", "3" } };
			String line = "";
			for (String[] p : pairs) {
				double r = ro.meteoalarm.android.core.Theme.contrast(colour(p[0]), colour(p[1]));
				line += " " + p[0] + "/" + p[1] + " " + Math.round(r * 10) / 10.0;
				check(r >= Double.parseDouble(p[2]), w + ": " + p[0] + " on " + p[1] + " only " + r);
			}
			said.add(w + ":" + line);
			comp().close();
			idle();
			ask();
			int tall = panel().getHeight();
			shot("tema-" + pal + "-" + d + "-lista");
			tapPanel(Tr.t("Note a work", "Notez o lucrare"));
			tapPanel(CompanionText.workName(CompanionText.SOW));
			tapPanel(Parcels.sorted(a).get(0).name);
			idle();
			check(comp().isOpen() && panel().getHeight() < tall, w + ": the phone of a short text is not lower than the list's: " + panel().getHeight() + " / " + tall);
			shot("tema-" + pal + "-" + d + "-text");
			c.pause().stop().destroy();
		}
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		f3 = !"false".equals(System.getProperty("f3"));
		out = System.getProperty("out", "/tmp/cmp/s");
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
		RuntimeEnvironment.setQualifiers("ro-rRO-port-xxhdpi");
		Locale.setDefault(new Locale("ro", "RO"));
		Activity app = Robolectric.buildActivity(Activity.class).setup().get();
		TextSize.set(app, Float.parseFloat(System.getProperty("ts", "1")), false);
		Fetcher.prefs(app).edit().putBoolean("dark", dark).putBoolean("farmer", true).putString("lang", lang).commit();
		Lang.apply(app);
		TerrainLayer.auto = false;
		Companion.set(app, true);
		if (f3) {
			Demo3.set(app, true);
			Demo3.reset(app);
		} else {
			Demo3.set(app, false);
			for (int i = 1; i <= 2; i++) {
				Parcels.Parcel p = new Parcels.Parcel();
				p.id = 900 + i;
				p.name = "Parcela " + i;
				p.lat = 44.2 + i / 100.0;
				p.lon = 27.3;
				if (i == 1) {
					p.crop = "wheat";
					p.sow = Agro.plus(today(), -80);
					p.ctype = Agro.crop("wheat").type;
				}
				Parcels.put(app, p);
			}
		}
		for (Parcels.Parcel p : Parcels.all(app)) {
			Fetcher.write(app, Parcels.dataFile(p.id), TodayShotTest.weatherJson());
			Fetcher.prefs(app).edit().putLong("pf_" + p.id, System.currentTimeMillis()).commit();
		}
		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, new Intent().putExtra("dark", dark));
		a = ctl.get();
		land = Boolean.getBoolean("land");
		size();
		ctl.setup();
		idle();

		if (Boolean.getBoolean("themes")) {
			ctl.pause().stop().destroy();
			themes(app);
			for (String l : said) System.out.println("COMPANION " + l);
			org.junit.Assert.assertTrue(bad.toString(), bad.isEmpty());
			return;
		}
		if (Boolean.getBoolean("fly")) {
			flights();
			for (String l : said) System.out.println("COMPANION " + l);
			for (String l : bad) System.out.println("COMPANION-BAD " + l);
			if (!bad.isEmpty()) throw new AssertionError(bad.size() + " problems: " + bad);
			return;
		}
		// 1. entering the Parcels page: the question, the choices from what exists
		check("plist".equals(screen()), "not on the Parcels page: " + screen());
		check(comp().isOpen(), "the companion does not ask on entering the Parcels");
		check(find(panel(), Tr.t("What do you want to do now?", "Ce vrei să faci acum?")) != null, "no question: " + texts(panel()));
		for (String o : new String[] { Tr.t("Note a work", "Notez o lucrare"), Tr.t("Add a parcel", "Adaug o parcelă"), Tr.t("Copy and export", "Copie și export"),
				Tr.t("Exit Farmer mode", "Ies din Modul Fermier"), Tr.t("Stop the guide", "Oprește ghidul") })
			check(find(panel(), o) != null, "no choice " + o);
		check(find(panel(), f3 ? Tr.t("Look at \"Today\"", "Mă uit la „Azi”") : Tr.t("Look at the Statistics", "Mă uit la Statistici")) != null, "no look choice");
		inside("01 question");
		// v3.031: the list of options ends at a whole option (none cut at the edge) and shows at least three when they fit
		{
			ScrollView sv0 = null;
			List<ScrollView> ss0 = new ArrayList<ScrollView>();
			all(panel(), ScrollView.class, ss0);
			if (!ss0.isEmpty()) sv0 = ss0.get(0);
			if (sv0 != null && sv0.getChildAt(0) instanceof ViewGroup) {
				ViewGroup lst = (ViewGroup) sv0.getChildAt(0);
				int vh = sv0.getHeight(), whole = 0, cut = 0;
				for (int i = 0; i < lst.getChildCount(); i++) {
					View c = lst.getChildAt(i);
					if (c.getBottom() <= vh) whole++;
					else if (c.getTop() < vh) cut++;
				}
				System.out.println("COMPANION ROWS " + (land ? "land " : "port ") + whole + " whole of " + lst.getChildCount() + ", cut " + cut + ", window " + vh);
				check(cut == 0, "01 question: an option is cut at the edge of the list (" + whole + " whole of " + lst.getChildCount() + ")");
				if (lst.getChildCount() >= 3 && whole < 3 && !land) bad.add("01 question: only " + whole + " options show in portrait (the panel has room: " + (h0() - rect(panel(), layer())[3]) + " px under it)");
			}
		}
		shot("01-intrebare");

		// 2. the list of works
		tapPanel(Tr.t("Note a work", "Notez o lucrare"));
		int[] kinds = f3 ? new int[] { CompanionText.SPRAY, CompanionText.SOW, CompanionText.HARVEST, CompanionText.IRRIG, CompanionText.MEAS, CompanionText.OBS, CompanionText.NOTE }
				: new int[] { CompanionText.SOW, CompanionText.HARVEST, CompanionText.IRRIG, CompanionText.MEAS, CompanionText.TREAT, CompanionText.NOTE };
		for (int k : kinds) check(find(panel(), CompanionText.workName(k)) != null, "no work " + CompanionText.workName(k));
		inside("02 works");
		shot("02-lucrari");

		// 3. each work: the road from the question to "What else?"
		long id = Parcels.sorted(a).get(0).id;
		for (int k : kinds) {
			home();
			ask();
			if (!tapPanel(Tr.t("Note a work", "Notez o lucrare"))) continue;
			if (!tapPanel(CompanionText.workName(k))) continue;
			// two parcels: which one
			Parcels.Parcel first = Parcels.sorted(a).get(0);
			if (Parcels.sorted(a).size() > 1) {
				check(find(panel(), Tr.t("Which parcel?", "Pe ce parcelă?")) != null, "no parcel question for " + CompanionText.workName(k));
				inside("03 parcel " + k);
				if (k == kinds[0]) shot("03-parcela");
				tapPanel(first.name);
			}
			String name = CompanionText.workName(k);
			check(!screen().equals("plist") || find(root(), "Salvează") != null || find(root(), "Save") != null, name + ": no window opened (screen " + screen() + ")");
			check(comp().waiting, name + ": the companion does not wait for the record");
			check(comp().isOpen() && find(panel(), Tr.t("Got it", "Am înțeles")) != null, name + ": no hint (" + texts(panel()) + ")");
			String fullHint = CompanionText.hint(k, f3);
			int dot = fullHint.indexOf(". ");
			// landscape at large text shows the first sentence and "more ›" (the full text appears on tap)
			check(find(panel(), fullHint) != null || (dot > 0 && startsWithText(panel(), fullHint.substring(0, dot + 1) + " ")), name + ": hint text is not the one for it");
			inside("04 window " + name);
			clear("04 hint " + name, true);
			shot("04-" + k + "-fereastra");
			strip("04 " + name);
			tapPanel(Tr.t("Got it", "Am înțeles"));
			check(!comp().isOpen() && comp().visible(), name + ": the panel did not fold into the book");
			idle();
			clear("05 book " + name, false);
			shot("05-" + k + "-carte");
			strip("05 " + name);
			// the fields have an outline
			List<EditText> ed = new ArrayList<EditText>();
			all(root(), EditText.class, ed);
			int outlined = 0;
			for (EditText e : ed) if (e.isShown() && e.getForeground() != null) outlined++;
			said.add(name + ": " + ed.size() + " fields, " + outlined + " outlined; screen " + screen());
			// the farmer fills and saves (a sheet without a Save asks for the full form first)
			if (find(root(), Tr.t("Save", "Salvează")) == null && find(root(), "✓ " + Tr.t("Save", "Salvează")) == null)
				if (tapIn(root(), Tr.t("Another product, more details", "Alt produs, mai multe detalii") + " ›")) {
					ed.clear();
					all(root(), EditText.class, ed);
				}
			int before = events(first.id);
			for (EditText e : ed) if (e.isShown() && e.getText().length() == 0 && e.getInputType() != 0) {
				e.setText(k == CompanionText.NOTE ? "O notă" : "5");
				break;
			}
			boolean saved = tapIn(root(), Tr.t("Save", "Salvează")) || tapIn(root(), "✓ " + Tr.t("Save", "Salvează"));
			idle();
			if (saved) {
				boolean gained = events(first.id) > before || (!f3 && k == CompanionText.SOW);
				said.add(name + ": saved=" + gained);
				if (gained) {
					check(comp().isOpen() && find(panel(), Tr.t("What else do you want?", "Ce mai dorești?")) != null, name + ": no \"What else?\" after saving (" + texts(panel()) + ")");
					if (k == kinds[0]) {
						inside("06 what else");
						shot("06-ce-mai-doresti");
					}
				}
			} else said.add(name + ": no Save button found on the page");
		}

		// 3b. v3.032: sideways, the phone open: the form scrolled to its end shows its last field whole over Cancel and Save
		if (f3 && land) for (int k : new int[] { CompanionText.SOW, CompanionText.IRRIG, CompanionText.OBS, CompanionText.HARVEST, CompanionText.MEAS, CompanionText.NOTE }) {
			String name = CompanionText.workName(k);
			leave();
			home();
			ask();
			tapPanel(Tr.t("Note a work", "Notez o lucrare"));
			tapPanel(name);
			if (find(panel(), Tr.t("Which parcel?", "Pe ce parcelă?")) != null) tapPanel(Parcels.sorted(a).get(1).name); // the first one's crop has been harvested above
			idle();
			if (k == CompanionText.SOW) {
				tapIn(root(), Tr.t("Density and rows", "Densitate și rând"));
				tapIn(root(), Tr.t("Fertiliser", "Îngrășământ"));
				idle();
			}
			check(comp().isOpen() && panel().getVisibility() == View.VISIBLE, "end " + name + ": the phone is not open");
			TextView sv = find(root(), Tr.t("Save", "Salvează")), cn = find(root(), Tr.t("Cancel", "Renunță"));
			List<EditText> ed = new ArrayList<EditText>();
			all(root(), EditText.class, ed);
			EditText last = null;
			for (EditText e : ed) if (e.isShown() && (last == null || rect(e, outer())[3] >= rect(last, outer())[3])) last = e;
			if (sv == null || cn == null || last == null) {
				bad.add("end " + name + ": Save " + (sv != null) + ", Cancel " + (cn != null) + ", field " + (last != null));
				continue;
			}
			View q = (View) last.getParent();
			while (q != null && !(q instanceof ScrollView)) q = q.getParent() instanceof View ? (View) q.getParent() : null;
			ScrollView sc = (ScrollView) q;
			if (sc == null) {
				bad.add("end " + name + ": the form does not scroll");
				continue;
			}
			sc.scrollTo(0, 100000);
			idle();
			int[] fr = rect((View) last.getTag(), outer()), sr = rect(sv, outer()), cr = rect(cn, outer()), vr = rect(sc, outer());
			fr[1] -= sc.getScrollY(); // rect() does not count the scrolling
			fr[3] -= sc.getScrollY();
			float d = a.getResources().getDisplayMetrics().density;
			int edge = Math.min(sr[1], cr[1]);
			said.add("END " + name + ": the last field ends " + Math.round((edge - fr[3]) / d) + " dp over the buttons, starts " + Math.round((fr[1] - vr[1]) / d) + " dp under the top of the form");
			check(fr[3] <= edge, "end " + name + ": the last field is under the buttons " + java.util.Arrays.toString(fr) + " / " + edge);
			check(fr[3] - fr[1] <= edge - vr[1], "end " + name + ": the last field is taller than the room over the buttons");
			check(sr[3] <= outer().getHeight() || sr[3] <= lh, "end " + name + ": Save is off the screen");
			shot("09-" + k + "-capat");
		}
		// 3c. v3.032.01 (Viorel 31.12): "Sprayed" > "Another product" > Save notes one record and "Sprayed" does not come back
		//     0: no dose, 1: with a dose, 2: by the companion's way (it asks "What else?"), 3: Cancel, 4: Back, 5: Undo
		if (f3) for (int way = 0; way < 6; way++) {
			String name = "spray " + way, moreT = Tr.t("Another product, more details", "Alt produs, mai multe detalii") + " ›";
			String quick = Tr.t("When: now · all the parcel", "Când: acum · toată parcela"), prod = "Produs nou " + way;
			leave();
			home();
			Parcels.Parcel one = Parcels.sorted(a).get(1);
			if (way == 2) {
				if (!comp().isOpen()) ask();
				tapPanel(Tr.t("Note a work", "Notez o lucrare"));
				tapPanel(CompanionText.workName(CompanionText.SPRAY));
				if (find(panel(), Tr.t("Which parcel?", "Pe ce parcelă?")) != null) tapPanel(one.name);
				check(comp().waiting, name + ": the companion does not wait for the record");
			} else {
				Method cw = FarmActivity.class.getDeclaredMethod("companionWork", int.class, Parcels.Parcel.class);
				cw.setAccessible(true);
				cw.invoke(a, CompanionText.SPRAY, one);
			}
			idle();
			comp().close();
			idle();
			int n0 = events(one.id);
			check(tapIn(root(), moreT), name + ": no way to the full form");
			idle();
			List<EditText> ed = new ArrayList<EditText>();
			all(root(), EditText.class, ed);
			int nth = 0;
			for (EditText e : ed) if (e.isShown()) {
				if (nth == 0) e.setText(prod);
				if (nth == 2 && way > 0) e.setText("0,8");
				nth++;
			}
			check(nth > 2, name + ": the full form is not open");
			if (way == 3) check(tapIn(root(), Tr.t("Cancel", "Renunță")), name + ": no Cancel");
			else if (way == 4) a.onBackPressed();
			else check(tapIn(root(), Tr.t("Save", "Salvează")), name + ": no Save");
			idle();
			int n1 = events(one.id);
			boolean again = find(root(), quick) != null, form = find(root(), Tr.t("Dose (optional)", "Doză (opțional)")) != null;
			boolean told = find(root(), Tr.t("Saved in the parcel's history", "Salvat în istoricul parcelei")) != null;
			said.add("SPRAY " + way + ": records " + n0 + " > " + n1 + ", Sprayed open " + again + ", form open " + form + ", Saved shown " + told + ", companion open " + comp().isOpen());
			check(n1 - n0 == (way == 3 || way == 4 ? 0 : 1), name + ": records " + n0 + " > " + n1);
			check(!again, name + ": \"Sprayed\" comes back");
			check(!form, name + ": the full form stays open");
			check(told == (way != 3 && way != 4), name + ": \"Saved\" shown: " + told);
			check("farm3".equals(screen()), name + ": the page is " + screen());
			if (way == 2) check(comp().isOpen() && find(panel(), Tr.t("What else do you want?", "Ce mai dorești?")) != null, name + ": no \"What else?\" (" + texts(panel()) + ")");
			if (told) { // whole on the screen, and nothing of the robot over it
				View bar = (View) find(root(), Tr.t("Undo", "Anulează")).getParent();
				int[] u = rect(bar, outer()), ph = rect(panel(), outer());
				check(u[0] >= 0 && u[1] >= 0 && u[2] <= outer().getWidth() && u[3] <= outer().getHeight(), name + ": the Saved bar is off the screen " + java.util.Arrays.toString(u));
				if (comp().isOpen() && panel().getVisibility() == View.VISIBLE) check(ph[2] <= u[0] || ph[0] >= u[2] || ph[3] <= u[1] || ph[1] >= u[3], name + ": the robot's phone covers Saved " + java.util.Arrays.toString(u) + " / " + java.util.Arrays.toString(ph));
			}
			if (way < 4) shot("10-stropit-" + new String[] { "fara-doza", "cu-doza", "prin-robot", "renunta" }[way]);
			if (way == 5) {
				check(tapIn(root(), Tr.t("Undo", "Anulează")), name + ": no Undo");
				idle();
				check(events(one.id) == n0, name + ": Undo leaves " + events(one.id) + " of " + n0);
			}
			if (way == 1) { // the product just written is the one chosen next time, with its dose
				comp().close();
				Method cw = FarmActivity.class.getDeclaredMethod("companionWork", int.class, Parcels.Parcel.class);
				cw.setAccessible(true);
				cw.invoke(a, CompanionText.SPRAY, one);
				idle();
				check(find(root(), prod) != null && find(root(), "0,8 l/ha · " + Tr.t("as last time", "ca data trecută")) != null, name + ": the new product is not there next time");
				check(tapIn(root(), Tr.t("Save", "Salvează")), name + ": no Save in Sprayed");
				idle();
				check(events(one.id) == n1 + 1, name + ": the quick Save writes " + (events(one.id) - n1));
			}
		}

		if (f3) leave();
		// 4. the book's places: four corners and the middle of the edges, with the panel open on a long text
		home();
		float[][] at = { { 0, 0 }, { 1, 0 }, { 0, 1 }, { 1, 1 }, { 0.5f, 0 }, { 0.5f, 1 }, { 0, 0.5f }, { 1, 0.5f } };
		String[] nm = { "sus-stanga", "sus-dreapta", "jos-stanga", "jos-dreapta", "sus-mijloc", "jos-mijloc", "stanga-mijloc", "dreapta-mijloc" };
		for (int i = 0; i < at.length; i++) {
			comp().place(at[i][0], at[i][1]);
			comp().close();
			idle();
			inside("book " + nm[i]);
			tapBook();
			if (!comp().isOpen()) bad.add("book " + nm[i] + ": a touch does not open the panel");
			tapPanel(Tr.t("What does it mean?", "Ce înseamnă?"));
			inside("panel " + nm[i]);
			shot("07-" + nm[i]);
			comp().close();
		}

		// 4b. the phone is turned with the panel open: the book and the panel are inside the new screen
		for (int i = 0; i < 2; i++) {
			boolean was = land;
			comp().place(i == 0 ? 1f : 0f, i == 0 ? 1f : 0f);
			comp().close();
			idle();
			tapBook();
			tapPanel(Tr.t("What does it mean?", "Ce înseamnă?"));
			turn(!was);
			inside("turned panel open " + (was ? "to portrait" : "to landscape"));
			shot("08-rotit-" + (was ? "portret" : "peisaj"));
			turn(was);
			inside("turned back " + (was ? "to landscape" : "to portrait"));
			comp().close();
		}

		// 5. the keyboard folds the panel; back closes it first
		comp().place(0.5f, 0.5f);
		comp().close();
		tapBook();
		check(comp().isOpen(), "the panel does not open");
		Field kf = FarmActivity.class.getDeclaredField("keys");
		kf.setAccessible(true);
		kf.set(a, true);
		Method fs = FarmActivity.class.getDeclaredMethod("fabSync");
		fs.setAccessible(true);
		fs.invoke(a);
		idle();
		check(!comp().isOpen(), "the keyboard did not fold the panel");
		kf.set(a, false);
		fs.invoke(a);
		tapBook();
		check(comp().isOpen(), "the panel does not open again");
		a.onBackPressed();
		idle();
		check(!comp().isOpen() && !a.isFinishing(), "back did not close the panel only");

		// 5b. v3.031 (bubbles): a hint shows once, whole on the screen, off the buttons and the fields; it goes by itself and does not come back
		{
			android.content.SharedPreferences.Editor ed0 = Fetcher.prefs(a).edit();
			for (String key : new ArrayList<String>(Fetcher.prefs(a).getAll().keySet())) if (key.startsWith("cmpHint_")) ed0.remove(key);
			ed0.commit();
			if (comp().isOpen()) comp().close();
			idle();
			Method ho = Companion.class.getDeclaredMethod("hintOnce", String.class, String.class, long.class);
			ho.setAccessible(true);
			String ht = Tr.t("Touch a lit field to fill it in.", "Atinge un câmp luminat ca să-l completezi.");
			ho.invoke(comp(), "fields", ht, 0L);
			ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS);
			bubbleCheck("06 hint", ht);
			shot("06-bula-indiciu");
			ShadowLooper.idleMainLooper(5500, TimeUnit.MILLISECONDS);
			check(!comp().saying(), "06 hint: the bubble does not go by itself");
			ho.invoke(comp(), "fields", ht, 0L);
			ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS);
			check(!comp().saying(), "06 hint: the same hint came back on the same screen");
		}

		// 6. stop and restart: the robot says goodbye first (the bubble and the wave), then goes away
		tapBook();
		tapPanel(Tr.t("Stop the guide", "Oprește ghidul"));
		ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS);
		bubbleCheck("07 goodbye", Tr.t("See you later!", "Ne revedem mai târziu!"));
		check(book().isShown() || Float.parseFloat(System.getProperty("ts", "1")) >= 2f, "07 goodbye: the robot is not on the screen while it says goodbye");
		shot("07-bula-ramas-bun");
		ShadowLooper.idleMainLooper(3500, TimeUnit.MILLISECONDS);
		check(layer().getVisibility() != View.VISIBLE, "07 goodbye: the robot did not go away after it");
		check(!Companion.on(a), "the guide did not stop");
		home();
		check(layer().getVisibility() != View.VISIBLE && !comp().isOpen(), "the stopped guide came back by itself");
		Companion.set(a, true);
		fs.invoke(a);
		// the farmer comes back to the Parcels from another page: a parcel first
		Method look = FarmActivity.class.getDeclaredMethod(f3 ? "showFarm3" : "showStats", f3 ? new Class[] { long.class, int.class } : new Class[] { long.class });
		look.setAccessible(true);
		if (f3) look.invoke(a, id, 0);
		else look.invoke(a, id);
		idle();
		home();
		check(layer().getVisibility() == View.VISIBLE && comp().isOpen(), "the guide did not come back after Settings");

		// 6b. animations off in the phone: no wave, the goodbye is shorter (the bubble, then the robot goes)
		android.provider.Settings.Global.putFloat(a.getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
		tapPanel(Tr.t("Stop the guide", "Oprește ghidul"));
		ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
		bubbleCheck("08 goodbye, animations off", Tr.t("See you later!", "Ne revedem mai târziu!"));
		ShadowLooper.idleMainLooper(2200, TimeUnit.MILLISECONDS);
		check(layer().getVisibility() != View.VISIBLE, "08 animations off: the robot did not go away after the short goodbye");
		android.provider.Settings.Global.putFloat(a.getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
		Companion.set(a, true);
		fs.invoke(a);
		if (f3) look.invoke(a, id, 0);
		else look.invoke(a, id);
		idle();
		home();
		check(layer().getVisibility() == View.VISIBLE && comp().isOpen(), "the guide did not come back after the second Settings");

		// 7. Exit Farmer mode
		tapPanel(Tr.t("Exit Farmer mode", "Ies din Modul Fermier"));
		check(a.isFinishing(), "\"Exit Farmer mode\" did not leave the Farmer pages");

		for (String s : said) System.out.println("COMPANION " + s);
		for (String s : bad) System.out.println("COMPANION-BAD " + s);
		if (!bad.isEmpty()) throw new AssertionError(bad.size() + " problems: " + bad);
	}
}
