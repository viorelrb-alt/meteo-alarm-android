package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Intent;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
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
import ro.meteoalarm.android.core.Farm;
import ro.meteoalarm.android.core.Screen;
import ro.meteoalarm.android.core.Weather;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * v2.353: the (?) button and its help on every page of Farmer mode, checked at each step: the card and its buttons whole
 * on the screen, the card off the ring; before it, the (?) over no other button.
 * v2.354: also the three tutorials (demo, meteo, nav), the (?) of the screens outside Farmer mode and the Settings row;
 * the X is measured like Back and Next. -Dmodes=meteo,nav,normal,compass,position,guide,trail,settings,places,select,search,widget
 * v3.023.03: plus coords,splitwin,f3today,f3plist (all of them: run-audit.sh).
 * -Dmodes=demo,plist,empty,list,new,map,pedit,split,stats,town,parcel,mstats -Dsizes=a54,small,tablet -Dts -Ddark -Dout [-Dlang=de]
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 33, manifest = Config.NONE)
public class HelpShotTest {
	private Activity a;
	private ViewGroup top;
	private int w, h, bad, steps, checked;
	private boolean dark, shots;
	private String name;

	private static Object get(Object o, String f) throws Exception {
		Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		return x.get(o);
	}

	private static void set(Object o, String f, Object v) throws Exception {
		Field x = o.getClass().getDeclaredField(f);
		x.setAccessible(true);
		x.set(o, v);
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

	/** Lays the screen out at its size and lets the delayed work run, a few times (the tour places itself in turns). */
	private void settle(int n) throws Exception {
		for (int i = 0; i < n; i++) {
			if (a instanceof FarmActivity) insets();
			top.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
			top.layout(0, 0, w, h);
			if (a instanceof MainActivity) top.draw(new Canvas(canvas()));
			ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS);
		}
		if (Boolean.getBoolean("fit")) {
			FitAudit.run(System.getProperty("lang", "ro") + " " + name, top, new int[1]);
			FitAudit.canvas(System.getProperty("lang", "ro") + " " + name);
		}
	}

	private Bitmap bmp;

	private Bitmap canvas() {
		if (bmp == null || bmp.getWidth() != w) bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
		return bmp;
	}

	private static void tr(String line) {
		try (java.io.FileWriter fw = new java.io.FileWriter(System.getProperty("trfile", "/tmp/w/rh/tourrects.txt"), true)) {
			fw.write(line + "\n");
		} catch (Exception e) {
		}
	}

	private static View findBook(View v) {
		if (v.getClass().getName().endsWith("Companion$Book")) return v;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
			View f = findBook(((ViewGroup) v).getChildAt(i));
			if (f != null) return f;
		}
		return null;
	}

	private static void hideBook(View v) {
		if (v.getClass().getName().endsWith("Companion$Book")) v.setAlpha(0f);
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) hideBook(((ViewGroup) v).getChildAt(i));
	}

	private void shot(String n) throws Exception {
		if (!shots) return;
		if (System.getProperty("hidebook") != null) hideBook(top);
		Bitmap b = canvas();
		Canvas c = new Canvas(b);
		c.drawColor(ro.meteoalarm.android.core.Theme.page(dark));
		top.draw(c);
		Bitmap s = Bitmap.createScaledBitmap(b, w / 2, h / 2, true);
		FileOutputStream f = new FileOutputStream(System.getProperty("out", "/tmp/help") + "-" + name + "-" + n + ".png");
		s.compress(Bitmap.CompressFormat.PNG, 100, f);
		f.close();
	}

	private Rect at(View v) {
		int[] p = new int[2], q = new int[2];
		v.getLocationInWindow(p);
		top.getLocationInWindow(q);
		int x = p[0] - q[0], y = p[1] - q[1];
		return new Rect(x, y, x + v.getWidth(), y + v.getHeight());
	}

	private void fail(String s) {
		bad++;
		System.out.println("DBG FAIL " + name + ": " + s);
	}

	private int barB, barL, barR;

	private Object dbgFlag(Object act, String f) {
		try {
			Object c = compOf(act);
			java.lang.reflect.Field fl = c.getClass().getDeclaredField(f);
			fl.setAccessible(true);
			return fl.get(c);
		} catch (Throwable e) {
			return "?";
		}
	}

	/** The robot of the activity: the farmer's own, or the guest of the weather screens. */
	private Object compOf(Object act) throws Exception {
		try {
			return get(act, "companion");
		} catch (Throwable e) {
			return get(act, "guest");
		}
	}

	/** v3.032: the page passes under the floating buttons to the edge of the screen: V comes up over Q when its page is scrolled to the end. */
	private boolean comesUp(View v, Rect q) {
		for (android.view.ViewParent p = v.getParent(); p instanceof ViewGroup && p != top; p = p.getParent()) if (p instanceof android.widget.ScrollView) {
			android.widget.ScrollView sv = (android.widget.ScrollView) p;
			if (sv.getChildCount() == 0) return false;
			int left = Math.max(0, sv.getChildAt(0).getHeight() - (sv.getHeight() - sv.getPaddingTop() - sv.getPaddingBottom()) - sv.getScrollY());
			return at(v).bottom - left <= q.top;
		}
		return false;
	}

	/** The (?) covers no button (a view that can be clicked) and is whole on the screen. */
	private void checkButton(Rect q) {
		if (q.left < barL || q.right > w - barR || q.bottom > h - barB || q.top < 0) fail("(?) off the screen " + q);
		List<View> l = new ArrayList<View>();
		all(top, View.class, l);
		for (View v : l) if (!(v instanceof HelpButton) && !(v instanceof RobotButton) && !(v instanceof MapView) && !(v instanceof WeatherView) && v.hasOnClickListeners()) {
			Rect r = at(v);
			for (android.view.ViewParent p = v.getParent(); p instanceof ViewGroup && p != top; p = p.getParent()) if (!r.intersect(at((View) p))) r.setEmpty();
			if (!r.isEmpty() && Rect.intersects(r, q) && !comesUp(v, q)) fail("(?) " + q + " over a button " + r + " " + v.getClass().getSimpleName() + " " + (v instanceof TextView ? ((TextView) v).getText() : v.getContentDescription()));
		}
	}

	/**
	 * v3.031 (Viorel 30.12): the robot button beside the (?) at Q: there (when the guide is on), as big as the (?), 8 dp to its left, on the
	 * screen, over no button and no text (so over no row of the page).
	 */
	private void checkRobot(Rect q) throws Exception {
		List<RobotButton> l = new ArrayList<RobotButton>();
		all(top, RobotButton.class, l);
		boolean want = Companion.of(a) != null && Companion.on(a);
		RobotButton rb = null;
		for (RobotButton r : l) if (r.getVisibility() == View.VISIBLE && r.isShown()) rb = r;
		if (!want) {
			if (rb != null) fail("the robot button is there with the guide off");
			return;
		}
		// v3.032: held sideways with the robot's phone open on the right: both corner buttons are away until it closes
		if (rb == null && Companion.of(a) instanceof Companion && ((Companion) Companion.of(a)).isOpen() && Tour.robotSide() && Tour.insetLeft() == 0) return;
		if (rb == null) {
			fail("no robot button beside the (?)");
			return;
		}
		float d = a.getResources().getDisplayMetrics().density;
		Rect v = at(rb);
		Rect r = new Rect(v.right - Math.round(39 * d), v.bottom - Math.round(35 * d), v.right - Math.round(9 * d), v.bottom - Math.round(5 * d));
		Rect want0 = new Rect(q);
		want0.offset(-Math.round(37 * d), 0);
		if (Math.abs(r.left - want0.left) > 4 || Math.abs(r.top - want0.top) > 4 || Math.abs(r.width() - want0.width()) > 4) fail("the robot button " + r + " is not where it belongs " + want0);
		if (Rect.intersects(r, q)) fail("the robot button " + r + " over the (?) " + q);
		checkBox(r, "robot button");
		// the robot's own panel (the question, the works) never covers the (?) or the robot's button: both stay touchable
		Object comp0 = Companion.of(a);
		View pn = comp0 == null ? null : (View) get(comp0, "panel");
		if (pn != null && pn.getVisibility() == View.VISIBLE && pn.isShown() && pn.getWidth() > 0) {
			Rect pr = at(pn);
			if (Rect.intersects(pr, q)) fail("the guide's panel " + pr + " covers the (?) " + q);
			if (Rect.intersects(pr, r)) fail("the guide's panel " + pr + " covers the robot button " + r);
		}
		tr("ROBOTBTN " + name + " " + r.flattenToString() + " (?) " + q.flattenToString());
	}

	/**
	 * v3.031: the robot button touched three times: the robot comes, waves and says the first tip, then the next ones; the bubble is whole on the screen
	 * and over neither (?) nor the button; it goes away by itself (the guest robot too); with the guide off the button is gone.
	 */
	private void tapRobot(View rb, Rect q) throws Exception {
		Object comp = Companion.of(a);
		TextView bub = (TextView) get(comp, "bubble");
		View lay = (View) get(comp, "layer");
		String first = null;
		java.util.Set<String> seen = new java.util.LinkedHashSet<String>();
		// the page's own bubble (a hint on entering) goes first: a touch meanwhile leaves it to say its words
		ShadowLooper.idleMainLooper(7000, java.util.concurrent.TimeUnit.MILLISECONDS);
		for (int k = 0; k < 4; k++) {
			rb.performClick();
			ShadowLooper.idleMainLooper(900, java.util.concurrent.TimeUnit.MILLISECONDS);
			boolean on = bub.getVisibility() == View.VISIBLE && bub.getWidth() > 0 && lay.getVisibility() == View.VISIBLE;
			String t = on ? bub.getText().toString() : null;
			tr("ROBOTTAP " + name + " " + k + " bubble=" + t + " layer=" + (lay.getVisibility() == View.VISIBLE));
			if (lay.getVisibility() != View.VISIBLE) fail("the robot did not come after the touch " + k);
			if (t != null) {
				seen.add(t);
				if (k == 0 && !t.equals(ro.meteoalarm.android.core.Tr.t("Don't know what to do? Touch (?)", "Nu știi ce să faci? Apasă (?)"))) fail("the first tip is not the agreed one: " + t);
				int[] bq = new int[2], tq = new int[2];
				bub.getLocationInWindow(bq);
				top.getLocationInWindow(tq);
				Rect br = new Rect(bq[0] - tq[0], bq[1] - tq[1], bq[0] - tq[0] + bub.getWidth(), bq[1] - tq[1] + bub.getHeight());
				if (br.left < barL || br.top < 0 || br.right > w - barR || br.bottom > h - barB) fail("the tip is off the screen " + br);
				if (Rect.intersects(br, q)) fail("the tip " + br + " over the (?) " + q);
				// v3.032.03 (Viorel 31.12): one size at any text size, the small round buttons drawn, the bubble no wider than its text
				float den = a.getResources().getDisplayMetrics().density;
				if (Math.abs(bub.getTextSize() - 14 * den) > 0.5f) fail("the tip's text is " + bub.getTextSize() / den + " dp, not 14");
				int marks = ((android.text.Spanned) bub.getText()).getSpans(0, bub.length(), BubbleMarks.class).length;
				if (marks != (t.contains("(?)") || t.contains(" \u203a") ? 1 : 0)) fail("the tip has " + marks + " drawn buttons: " + t);
				float wide = 0;
				for (int i = 0; i < bub.getLayout().getLineCount(); i++) wide = Math.max(wide, bub.getLayout().getLineWidth(i));
				if (bub.getWidth() - bub.getPaddingLeft() - bub.getPaddingRight() > wide + 3 * den) fail("the tip is wider than its text");
				if (bub.getHeight() < bub.getLayout().getHeight() + bub.getPaddingTop() + bub.getPaddingBottom() - 1) fail("the tip's text is cut");
				tr("ROBOTBUBBLE " + name + " " + k + " rows " + bub.getLayout().getLineCount() + " dp " + Math.round(bub.getWidth() / den) + "x" + Math.round(bub.getHeight() / den));
				shot("tap" + (k == 0 ? "" : "" + k));
			} else if (k == 0) {
				boolean smallLand = w > h && h < 420 * 3;
				tr("ROBOTTAP " + name + " no bubble (small phone on its side, big text: " + smallLand + ")");
				if (!(smallLand && Float.parseFloat(System.getProperty("ts", "1")) >= 1.8f)) fail("no tip after the first touch");
				shot("tap");
			}
			if (k == 0) { // a touch while it speaks does not start it again
				rb.performClick();
			}
			ShadowLooper.idleMainLooper(7, java.util.concurrent.TimeUnit.SECONDS);
			if (bub.getVisibility() == View.VISIBLE && bub.getWidth() > 0) fail("the tip stayed on the screen");
		}
		tr("ROBOTTIPS " + name + " " + seen.size() + " " + seen);
		Companion.set(a, false);
		top.invalidate();
		settle(3);
		top.draw(new Canvas(canvas()));
		List<RobotButton> l = new ArrayList<RobotButton>();
		all(top, RobotButton.class, l);
		for (RobotButton r : l) if (r.getVisibility() == View.VISIBLE && r.isShown()) fail("the robot button stayed with the guide off");
		Companion.set(a, true);
		top.invalidate();
		settle(3);
		top.draw(new Canvas(canvas()));
		ShadowLooper.idleMainLooper(7000, java.util.concurrent.TimeUnit.MILLISECONDS); // the guest robot goes away again
	}

	private List<RobotButton> firstRobots() {
		List<RobotButton> l = new ArrayList<RobotButton>(), out = new ArrayList<RobotButton>();
		all(top, RobotButton.class, l);
		for (RobotButton r : l) if (r.isShown()) out.add(r);
		return out;
	}

	private RobotButton firstRobot() {
		List<RobotButton> l = new ArrayList<RobotButton>();
		all(top, RobotButton.class, l);
		for (RobotButton r : l) if (r.getVisibility() == View.VISIBLE && r.isShown()) return r;
		return null;
	}

	/** Nothing the finger can touch and no text under the box R (a button of the page, a row of text). */
	private void checkBox(Rect r, String what) {
		if (r.left < barL || r.right > w - barR || r.bottom > h - barB || r.top < 0) fail(what + " off the screen " + r);
		List<View> l = new ArrayList<View>();
		all(top, View.class, l);
		for (View v : l) {
			if (v instanceof HelpButton || v instanceof RobotButton || v instanceof MapView || v instanceof WeatherView) continue;
			boolean btn = v.hasOnClickListeners(), txt = v instanceof TextView && ((TextView) v).getText().length() > 0 && v.isShown();
			if (!btn && !txt) continue;
			Rect z = at(v);
			for (android.view.ViewParent p = v.getParent(); p instanceof ViewGroup && p != top; p = p.getParent()) if (!z.intersect(at((View) p))) z.setEmpty();
			if (z.isEmpty() || !Rect.intersects(z, r) || comesUp(v, r)) continue;
			if (txt && !btn) {
				// the text itself, not the box of the line: measured on its width
				TextView t = (TextView) v;
				android.text.Layout lay = t.getLayout();
				boolean hit = false;
				if (lay != null) for (int i = 0; i < lay.getLineCount(); i++) {
					Rect ln = new Rect(Math.round(v.getLeft() + t.getTotalPaddingLeft() + lay.getLineLeft(i)), Math.round(lay.getLineTop(i)), Math.round(v.getLeft() + t.getTotalPaddingLeft() + lay.getLineRight(i)), Math.round(lay.getLineBottom(i)));
					int[] at0 = new int[2], top0 = new int[2];
					v.getLocationInWindow(at0);
					top.getLocationInWindow(top0);
					ln.offsetTo(at0[0] - top0[0] + t.getTotalPaddingLeft() + Math.round(lay.getLineLeft(i)), at0[1] - top0[1] + t.getTotalPaddingTop() + lay.getLineTop(i));
					ln.right = ln.left + Math.round(lay.getLineRight(i) - lay.getLineLeft(i));
					ln.bottom = ln.top + lay.getLineBottom(i) - lay.getLineTop(i);
					if (Rect.intersects(ln, r)) hit = true;
				}
				else hit = true;
				if (!hit) continue;
			}
			// v3.032.01 (Viorel 31.12): the small text at the bottom of the lists runs under the floating round buttons
			if (!btn && v instanceof TextView && (((TextView) v).getText().toString().startsWith("Atinge o parcelă ca s-o") || ((TextView) v).getText().toString().startsWith("Ordinea din listă"))) continue;
			fail(what + " " + r + " over " + (btn ? "a button " : "text ") + z + " " + v.getClass().getSimpleName() + " " + (v instanceof TextView ? ((TextView) v).getText() : ""));
		}
	}

	/** The X of the card (its first row's last view). */
	private static View close(View card) {
		ViewGroup row = (ViewGroup) ((ViewGroup) card).getChildAt(0);
		return row.getChildAt(row.getChildCount() - 1);
	}

	private void checkTour(Tour t, int k) throws Exception {
		View card = (View) get(t, "card");
		Rect r = at(card);
		if (card.getVisibility() != View.VISIBLE) {
			fail("step " + k + ": no card");
			return;
		}
		if (r.left < barL || r.top < 0 || r.right > w - barR || r.bottom > h - barB) fail("step " + k + ": card off the screen " + r + " of " + w + "x" + h);
		for (String f : new String[] { "back", "next" }) {
			TextView b = (TextView) get(t, f);
			Rect z = at(b);
			if (!r.contains(z)) fail("step " + k + ": " + f + " outside the card " + z + " card " + r);
			if (b.getPaint().measureText(b.getText().toString()) > b.getWidth()) fail("step " + k + ": " + f + " text cut");
		}
		Rect cx = at(close(card));
		if (!r.contains(cx) || cx.width() < 44 * 3) fail("step " + k + ": X outside the card " + cx + " card " + r);
		checked++;
		RectF hole = (RectF) get(get(t, "dimView"), "hole");
		if (hole == null) fail("step " + k + ": no ring");
		else {
			int[] ov = new int[2], q = new int[2];
			((View) get(t, "ov")).getLocationInWindow(ov);
			top.getLocationInWindow(q);
			RectF o = new RectF(hole);
			o.offset(ov[0] - q[0], ov[1] - q[1]);
			tr("TOURRECT " + name + " " + k + " " + w + " " + h + " hole " + Math.round(o.left) + " " + Math.round(o.top) + " " + Math.round(o.right) + " " + Math.round(o.bottom) + " card " + r.left + " " + r.top + " " + r.right + " " + r.bottom);
			View bk = findBook(top);
			if (bk != null && bk.isShown()) {
				int[] bp = new int[2], tp = new int[2];
				bk.getLocationInWindow(bp);
				top.getLocationInWindow(tp);
				float pd = 6 * 3; // the drawing is 6 dp inside the view (density 3 in the probe)
				RectF art = new RectF(bp[0] - tp[0] + pd, bp[1] - tp[1] + pd, bp[0] - tp[0] + bk.getWidth() - pd, bp[1] - tp[1] + bk.getHeight() - pd);
				boolean onRing = RectF.intersects(art, o), onCard = RectF.intersects(art, new RectF(r));
				// v3.031: also a button, a field or a title of the page that the robot's drawing touches (the page's text under the dark is not counted)
				boolean onHeavy = false;
				try {
					Object comp = compOf(a);
					View lay = (View) get(comp, "layer");
					int[] lp = new int[2];
					lay.getLocationInWindow(lp);
					for (int[] ob : (List<int[]>) call(comp, "debugObstacles", new Class<?>[0])) {
						if (ob[4] < 300 || ob[4] >= 5000) continue;
						RectF q2 = new RectF(ob[0] + lp[0] - tp[0], ob[1] + lp[1] - tp[1], ob[2] + lp[0] - tp[0], ob[3] + lp[1] - tp[1]);
						if (RectF.intersects(art, q2)) onHeavy = true;
					}
				} catch (Throwable e) {
					// no companion in this window
				}
				tr("ROBOT " + name + " " + k + " art " + Math.round(art.left) + " " + Math.round(art.top) + " " + Math.round(art.right) + " " + Math.round(art.bottom) + (onRing ? " ON-RING" : "") + (onCard ? " ON-CARD" : "") + (onHeavy ? " ON-HEAVY" : ""));
			}
			else if (bk != null) tr("ROBOT-HIDDEN " + name + " " + k);
			// v3.031 (bubbles): a bubble shown now is whole on the screen, off the card and the ring, and its text is not smaller than the card's
			try {
				Object cm = compOf(a);
				TextView bb = (TextView) get(cm, "bubble");
				if (bb.getVisibility() == View.VISIBLE && bb.getWidth() > 0) {
					int[] bq = new int[2], tq = new int[2];
					bb.getLocationInWindow(bq);
					top.getLocationInWindow(tq);
					RectF br = new RectF(bq[0] - tq[0], bq[1] - tq[1], bq[0] - tq[0] + bb.getWidth(), bq[1] - tq[1] + bb.getHeight());
					boolean offScreen = br.left < barL || br.top < 0 || br.right > w - barR || br.bottom > h - barB;
					boolean onCardRing = RectF.intersects(br, new RectF(r)) || RectF.intersects(br, o);
					float bs = bb.getTextSize(), cs = ((TextView) ((ViewGroup) card).getChildAt(1)).getTextSize();
					bb.animate().cancel();
					bb.setAlpha(1f); // the probe does not wait for the fade-in
					ViewGroup lp0 = (ViewGroup) ((View) get(cm, "layer")).getParent();
					tr("ORDER " + name + " " + k + " layer " + lp0.indexOfChild((View) get(cm, "layer")) + " ov " + lp0.indexOfChild((View) get(t, "ov")) + " of " + lp0.getChildCount());
					tr("BUBBLE " + name + " " + k + " " + Math.round(br.left) + " " + Math.round(br.top) + " " + Math.round(br.right) + " " + Math.round(br.bottom) + " \"" + bb.getText() + "\"" + (offScreen ? " OFF-SCREEN" : "") + (onCardRing ? " ON-CARD-OR-RING" : ""));
					if (offScreen) fail("step " + k + ": the bubble is off the screen " + br);
					if (onCardRing) fail("step " + k + ": the bubble covers the card or the ring " + br);
				}
			} catch (Throwable e) {
				if (e instanceof AssertionError) throw (AssertionError) e;
			}
			// v3.031: touched in a tutorial the robot says goodbye (bubble + wave, 3 s), then goes away; a second touch meanwhile does nothing; no panel
			if (bk != null && bk.isShown() && System.getProperty("taptest") != null && k == 1) {
				Object cm2 = compOf(a);
				for (int n = 0; n < 2; n++) {
					long t0 = android.os.SystemClock.uptimeMillis();
					bk.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, bk.getWidth() / 2f, bk.getHeight() / 2f, 0));
					bk.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 30, android.view.MotionEvent.ACTION_UP, bk.getWidth() / 2f, bk.getHeight() / 2f, 0));
				}
				TextView bye = (TextView) get(cm2, "bubble");
				boolean said = bye.getVisibility() == View.VISIBLE && bye.getText().toString().length() > 0;
				String saidText = bye.getText().toString();
				boolean midShown = bk.isShown();
				ShadowLooper.idleMainLooper(3500, java.util.concurrent.TimeUnit.MILLISECONDS);
				boolean panelOpen = (Boolean) call(cm2, "isOpen", new Class<?>[0]);
				tr("TAPTEST " + name + " bubble=\"" + saidText + "\" said=" + said + " robotDuringBye=" + midShown + " robotAfter=" + bk.isShown() + " panelOpen=" + panelOpen);
				if (!midShown) fail("step " + k + ": touched in a tutorial the robot must stay on screen while it says goodbye");
				if (!said) tr("TAPNOTE " + name + " no free place for the goodbye bubble: the robot waves without words");
				if (bk.isShown() || panelOpen) fail("step " + k + ": after the goodbye the robot must go away without opening its panel");
			}
			if (RectF.intersects(o, new RectF(r))) fail("step " + k + ": ring " + o + " under the card " + r);
			if (o.width() < 40 || o.height() < 40) fail("step " + k + ": ring small " + o);
		}
		View body = (View) get(t, "bodyScroll"), text = (View) get(t, "body");
		if (body.getHeight() < text.getHeight()) System.out.println("DBG " + name + " step " + k + ": text scrolls (" + body.getHeight() + " of " + text.getHeight() + ")");
	}

	/** v2.355: the part explained is seen from its top in the ring, and whole unless it is higher than the room for it. */
	private void checkPart(Tour t, int k) throws Exception {
		RectF hole = (RectF) get(get(t, "dimView"), "hole");
		if (hole == null) return; // told by checkTour
		Tour.Step s = (Tour.Step) ((List<?>) get(t, "steps")).get(k);
		int[] ov = new int[2];
		((View) get(t, "ov")).getLocationInWindow(ov);
		RectF o = new RectF(hole), r = ((Tour.Driver) get(t, "drv")).rect(s, 1e6f);
		o.offset(ov[0], ov[1]);
		if (r == null) {
			View v = Tour.find((View) get(t, "root"), s.mark);
			if (v == null) {
				fail("step " + k + ": the part moves or is not there: " + s.mark);
				return;
			}
			int[] p = new int[2];
			v.getLocationInWindow(p);
			r = new RectF(p[0], p[1], p[0] + v.getWidth(), p[1] + v.getHeight());
		}
		int[] tp = new int[2];
		top.getLocationInWindow(tp);
		r.intersect(tp[0] + 6, tp[1] + 6, tp[0] + w - 6, tp[1] + h - 6); // a part as large as the screen
		float cutT = o.top - r.top, cutB = r.bottom - o.bottom;
		if (cutT > 3 && w < h && r.height() + at((View) get(t, "card")).height() > h - 200) System.out.println("DBG " + name + " step " + k + " " + s.mark + ": top cut by " + Math.round(cutT) + " of " + Math.round(r.height()) + ", no room for it and the card");
		else if (cutT > 3) fail("step " + k + " " + s.mark + ": the part's top is cut by " + cutT);
		if (cutB > 3) System.out.println("DBG " + name + " step " + k + " " + s.mark + ": bottom cut by " + Math.round(cutB) + " of " + Math.round(r.height()) + ", ring " + o + " card " + at((View) get(t, "card")));
	}

	/** -Dscroll=true: the page is at its end when the (?) is tapped, as on Viorel's phone (26.12). */
	private void scrollDown() throws Exception {
		if (!Boolean.getBoolean("scroll")) return;
		if (a instanceof MainActivity) {
			WeatherView v = (WeatherView) get(a, "view");
			v.screen.pageS.scroll = v.screen.pageS.max;
			v.invalidate();
		}
		List<android.widget.ScrollView> l = new ArrayList<android.widget.ScrollView>();
		all(top, android.widget.ScrollView.class, l);
		for (android.widget.ScrollView v : l) v.scrollTo(0, 1000000);
		settle(4);
		fabCheck();
	}

	/** v3.030.06: at the end of the page the (?) must not touch the last thing (a text or a button) under it. */
	/**
	 * v3.040.03 (Viorel 01.01: "the screens scroll up too much"), -Dendpage=true: every page and window that scrolls is taken to its very end, with the robot
	 * closed, open and turned off. There the last row is whole, no text and no button is under the (?) or the robot's button, and there is no
	 * empty strip: the page could not stop lower without one of them being covered.
	 */
	private void endPage(String mode) throws Exception {
		final String base0 = name;
		String[] tabs = mode.equals("stats") || mode.equals("mstats") ? new String[] { "Operațional", "Apă & Sol", "Sezon", "Riscuri" }
				: mode.equals("f3today") ? new String[] { "Azi", "Jurnal", "Producție", "Istoric" } : new String[] { "" };
		for (String tb : tabs) {
			if (tb.length() > 0) {
				List<TextView> l = new ArrayList<TextView>();
				all(top, TextView.class, l);
				for (TextView t : l) if (t.getText().toString().equals(tb) && t.isShown()) {
					View v = t;
					while (v != null && !v.hasOnClickListeners() && v.getParent() instanceof View) v = (View) v.getParent();
					if (v != null) v.performClick();
					break;
				}
				settle(4);
			}
			endStates(base0 + (tb.length() > 0 ? "-" + tb.replace(" ", "") : ""));
		}
		if (mode.equals("stats") || mode.equals("f3today")) {
			CropUi ui = (CropUi) get(a, "crops");
			Parcels.Parcel p = Parcels.get(a, mode.equals("stats") ? 7L : 880001L);
			for (String n : new String[] { "irrigation", "measure", "treatment", "note", "phase", "harvest", "lost", "history", "seasons", "data", "terrain" }) {
				if (n.equals("irrigation")) ui.irrigation(p, null);
				else if (n.equals("measure")) ui.measurement(p, null);
				else if (n.equals("treatment")) ui.treatment(p, null);
				else if (n.equals("note")) ui.note(p, null);
				else if (n.equals("phase")) ui.phase(p, 0);
				else if (n.equals("harvest")) ui.harvest(p, 0);
				else if (n.equals("lost")) ui.lost(p, 0);
				else if (n.equals("history")) ui.history(p);
				else if (n.equals("seasons")) ui.seasons(p, new ArrayList<Integer>());
				else if (n.equals("data")) ui.parcelData(p, (FrameLayout) get(a, "root"));
				else ui.terrain(p, (FrameLayout) get(a, "root"));
				settle(5);
				name = base0 + "-w-" + n;
				UiKit.Sheet sh = (UiKit.Sheet) get(n.equals("data") || n.equals("terrain") ? get(ui, "pd3") : ui, "sheet");
				front = (android.widget.ScrollView) get(sh, "scroll");
				ends("");
				front = null;
				ui.closeSheet();
				settle(2);
			}
		}
		name = base0;
	}

	private void endStates(String what) throws Exception {
		name = what;
		ends("");
		if (Companion.of(a) == null) return;
		Companion.set(a, false);
		RobotButton.refreshAll();
		settle(4);
		ends("-norobot");
		Companion.set(a, true);
		RobotButton.refreshAll();
		settle(4);
		if (!(a instanceof FarmActivity)) return;
		call(Companion.of(a), "outline", new Class<?>[0]);
		settle(6);
		ends("-open");
		call(Companion.of(a), "close", new Class<?>[0]);
		settle(6);
	}

	private static boolean in(View v, String cls) {
		for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (p.getClass().getName().contains(cls)) return true;
		return false;
	}

	/** The scroll of the window open (null: the page's). */
	private android.widget.ScrollView front;
	/** The parts that are touched: they stay clear of the 48 dp of the (?) and of the robot's button. */
	private final java.util.Set<Rect> touched = new java.util.HashSet<Rect>();

	/** The page in front, at its end: what is covered, and how much lower it could stop (dp). */
	private void ends(String state) throws Exception {
		List<android.widget.ScrollView> l = new ArrayList<android.widget.ScrollView>();
		all(top, android.widget.ScrollView.class, l);
		android.widget.ScrollView sv = null;
		for (android.widget.ScrollView v : l) if (v.isShown() && !in(v, "Companion") && v.getHeight() > h * 0.2f && v.getWidth() > w * 0.25f) sv = v; // the last one is in front
		if (front != null) sv = front;
		if (sv == null) {
			System.out.println("DBG ENDS " + name + state + " nothing scrolls");
			return;
		}
		sv.scrollTo(0, 1000000);
		settle(3);
		sv.scrollTo(0, 1000000);
		settle(1);
		float d = a.getResources().getDisplayMetrics().density;
		List<RectF> marks = new ArrayList<RectF>();
		List<HelpButton> hb = new ArrayList<HelpButton>();
		all(top, HelpButton.class, hb);
		for (HelpButton q : hb) if (q.isShown() && q.getAlpha() > 0 && !(q.getParent() instanceof android.widget.LinearLayout)) marks.add(square(q, d));
		List<RobotButton> rb = new ArrayList<RobotButton>();
		all(top, RobotButton.class, rb);
		for (RobotButton q : rb) if (q.isShown() && q.getAlpha() > 0 && !q.centered && !(q.getParent() instanceof android.widget.LinearLayout)) marks.add(square(q, d));
		if (a instanceof MainActivity && ((WeatherView) get(a, "view")).screen.helpArea[2] > 0) {
			WeatherView v = (WeatherView) get(a, "view");
			RectF q = v.part(v.screen.helpArea, false, 0);
			float in = q.width() * 10 / 72;
			q.inset(in, in);
			marks.add(q);
			if (Companion.on(a)) {
				RectF r = new RectF(q);
				r.offset(-q.width() * 66.3f / 52, 0);
				marks.add(r);
			}
		}
		Rect box = at(sv);
		int floor = box.bottom;
		// Cancel and Save (or the widget's pill) floating over the end
		View dock = null;
		for (Object p = sv.getParent(); p instanceof ViewGroup && dock == null; p = ((View) p).getParent()) {
			ViewGroup g = (ViewGroup) p;
			if (g instanceof FrameLayout) for (int i = 0; i < g.getChildCount(); i++) {
				View c = g.getChildAt(i);
				if (c instanceof android.widget.LinearLayout && c.isShown() && c.getHeight() > c.getPaddingTop() + c.getPaddingBottom() && c.getHeight() < h * 0.4f && at(c).bottom > box.bottom - 60 * d && at(c).top > box.top + box.height() / 2) {
					boolean mine = false;
					for (Object z = sv; z instanceof View; z = ((View) z).getParent()) if (z == c) mine = true;
					if (!mine) dock = c;
				}
			}
			if (p == top) break;
		}
		if (dock != null) floor = Math.min(floor, at(dock).top);
		List<Rect> parts = new ArrayList<Rect>();
		touched.clear();
		parts(sv.getChildAt(0), sv, d, parts);
		int low = 0;
		for (Rect r : parts) low = Math.max(low, r.bottom);
		// the end of the last card under the last text
		float gap = (floor - low) / d;
		String covered = "";
		for (RectF m : marks) for (Rect r : parts) if (RectF.intersects(touched.contains(r) ? new RectF(m.left - 9 * d, m.top - 13 * d, m.right + 9 * d, m.bottom + 5 * d) : m, new RectF(r)) && r.bottom > box.top && r.top < box.bottom) covered += " " + r.toShortString() + " under " + m.toShortString();
		// how much lower could everything stand: until the last part is 8 dp over the floor, or something comes under a button
		int spare = 0;
		for (int s = 1; s <= gap - 8; s++) {
			boolean ok = true;
			for (RectF m : marks) for (Rect r : parts) {
				RectF z = new RectF(r);
				z.offset(0, s * d);
				RectF mm = new RectF(m);
				mm.inset(-4 * d, -4 * d);
				if (touched.contains(r)) mm = new RectF(m.left - 9.5f * d, m.top - 13.5f * d, m.right + 9.5f * d, m.bottom + 5.5f * d);
				if (RectF.intersects(mm, z)) ok = false;
			}
			if (ok) spare = s;
		}
		boolean scrolls = sv.getChildAt(0).getHeight() > sv.getHeight();
		System.out.println("DBG ENDS " + name + state + (scrolls ? "" : " (fits)") + " gap " + Math.round(gap) + " dp, spare " + spare + " dp" + (covered.length() > 0 ? " COVERED" + covered : ""));
		shot("end" + state);
		if (Boolean.getBoolean("endlist")) return;
		if (covered.length() > 0) fail("at the end something is under a button:" + covered);
		if (scrolls && spare > 24) fail("an empty strip of " + spare + " dp at the end"); // the last text's own card: its padding and margins
	}

	private RectF square(View b, float d) {
		Rect v = at(b);
		float x = v.right - 24 * d, y = v.bottom - 20 * d, r = 14.5f * d;
		return new RectF(x - r, y - r, x + r, y + r);
	}

	/** The lines of text, the small buttons and the drawings of V, on the screen. */
	private void parts(View v, View sv, float d, List<Rect> to) {
		if (v.getVisibility() != View.VISIBLE || v.getWidth() == 0 || v.getHeight() == 0) return;
		boolean button = v.hasOnClickListeners() && (v.getHeight() <= 72 * d && v.getWidth() <= sv.getWidth() * 0.6f || v instanceof TextView && v.getBackground() != null) || v instanceof android.widget.EditText;
		if (v instanceof TextView && !button) {
			TextView t = (TextView) v;
			if (t.getLayout() == null || t.getText().length() == 0) return;
			Rect b = at(v);
			for (int i = 0; i < t.getLayout().getLineCount(); i++) {
				if (t.getLayout().getLineMax(i) <= 0) continue;
				int base = b.top + t.getTotalPaddingTop() + t.getLayout().getLineBaseline(i), x = b.left + t.getTotalPaddingLeft();
				to.add(new Rect(x + (int) t.getLayout().getLineLeft(i), base + t.getLayout().getLineAscent(i), x + (int) t.getLayout().getLineRight(i), base + t.getLayout().getLineDescent(i)));
			}
			return;
		}
		if (button || !(v instanceof ViewGroup)) {
			if (v.getClass() != View.class) to.add(at(v));
			if (button) touched.add(to.get(to.size() - 1));
			return;
		}
		for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) parts(((ViewGroup) v).getChildAt(i), sv, d, to);
	}

	private void endMeasure() {
		System.out.println("DBG END called " + name);
		View dec = a.getWindow().getDecorView();
		List<android.widget.ScrollView> svx = new ArrayList<android.widget.ScrollView>();
		all(dec, android.widget.ScrollView.class, svx);
		List<HelpButton> hbx = new ArrayList<HelpButton>();
		all(dec, HelpButton.class, hbx);
		int bt = -1, bl = Integer.MAX_VALUE;
		for (HelpButton f : hbx) if (f.isShown()) { int[] q = new int[2]; f.getLocationInWindow(q); bt = bt < 0 ? q[1] : Math.min(bt, q[1]); bl = Math.min(bl, q[0] - f.getWidth() - 24); }
		for (android.widget.ScrollView sx : svx) {
			if (!sx.isShown() || sx.getChildCount() == 0 || sx.getHeight() == 0) continue;
			int[] sp = new int[2];
			sx.getLocationInWindow(sp);
			View c = sx.getChildAt(0);
			int low = -1, lowR = 0;
			String lowT = "";
			List<TextView> tx = new ArrayList<TextView>();
			all(sx, TextView.class, tx);
			for (TextView t : tx) {
				if (t.getVisibility() != View.VISIBLE || t.getText().length() == 0 || t.getHeight() == 0) continue;
				int[] tq = new int[2];
				t.getLocationInWindow(tq);
				int b = tq[1] + t.getHeight() - t.getTotalPaddingBottom();
				if (b > low) { low = b; lowT = t.getText().toString(); lowR = t.getLayout() == null ? tq[0] + t.getWidth() : tq[0] + t.getTotalPaddingLeft() + (int) t.getLayout().getLineRight(t.getLayout().getLineCount() - 1); }
			}
			System.out.println("DBG END " + name + " sv@" + sp[1] + " viewH=" + sx.getHeight() + " contentH=" + c.getHeight() + " padB=" + c.getPaddingBottom() + " scrollY=" + sx.getScrollY() + " maxScroll=" + Math.max(0, c.getHeight() - sx.getHeight()) + " lastTextBottom=" + low + " \"" + lowT.substring(0, Math.min(24, lowT.length())) + "\" buttonsTop=" + bt + (low > 0 && bt > 0 && low > bt - 2 && lowR > bl ? "  <<< UNDER THE BUTTONS" : (low > bt - 2 ? "  (beside the buttons)" : "")));
		}
	}

	private void fabCheck() throws Exception {
		endMeasure();
		if (!(a instanceof FarmActivity)) return;
		List<HelpButton> hb = new ArrayList<HelpButton>();
		all(top, HelpButton.class, hb);
		for (HelpButton f : hb) {
			if (!f.isShown() || f.getParent() instanceof android.widget.LinearLayout) continue;
			int[] fp = new int[2];
			f.getLocationInWindow(fp);
			android.graphics.Rect fr = new android.graphics.Rect(fp[0], fp[1], fp[0] + f.getWidth(), fp[1] + f.getHeight());
			List<TextView> tv = new ArrayList<TextView>();
			all(top, TextView.class, tv);
			for (TextView t : tv) {
				if (!t.isShown() || t.getText().length() == 0 || t.getWidth() == 0) continue;
				int[] tp = new int[2];
				t.getLocationInWindow(tp);
				android.graphics.Rect r = new android.graphics.Rect(tp[0] + t.getTotalPaddingLeft(), tp[1] + t.getTotalPaddingTop(), tp[0] + t.getWidth() - t.getTotalPaddingRight(), tp[1] + t.getHeight() - t.getTotalPaddingBottom());
				android.graphics.Rect vis = new android.graphics.Rect();
				if (!t.getGlobalVisibleRect(vis)) continue;
				if (android.graphics.Rect.intersects(fr, r) && android.graphics.Rect.intersects(fr, vis)) System.out.println("DBG FAB " + a.getClass().getSimpleName() + " (?) " + fr + " touches \"" + t.getText().toString().replace('\n', ' ') + "\" " + r);
			}
		}
	}

	private Tour tour() throws Exception {
		if (a instanceof PlacesActivity || a instanceof WidgetConfig) return (Tour) get(a, "tour");
		if (a instanceof MainActivity) {
			DemoPage d = (DemoPage) get(a, "demo");
			if (d != null && d.touring()) return (Tour) get(d, "tour");
			Tour t = (Tour) get(a, "tour");
			StatsPage s = (StatsPage) get(a, "stats");
			return t != null && t.active() ? t : s == null ? null : (Tour) get(s, "tour");
		}
		Tour t = (Tour) get(a, "tour");
		if (t != null && t.active()) return t;
		StatsPage s = (StatsPage) get(a, "stats");
		if (s != null && s.touring()) return (Tour) get(s, "tour");
		DemoPage d = (DemoPage) get(a, "demo");
		return d == null ? null : (Tour) get(d, "tour");
	}

	/** The phone turned in the middle of a tour: it goes on at the same step, on the turned screen. */
	private ActivityController<? extends Activity> again;

	private void turn() throws Exception {
		settle(14);
		Tour t = tour();
		if (t == null) {
			fail("turn: no tour");
			return;
		}
		((TextView) get(t, "next")).performClick();
		settle(14);
		int was = tour().step(), k = w;
		w = h;
		h = k;
		RuntimeEnvironment.setQualifiers("+w" + w / 3 + "dp-h" + h / 3 + "dp-" + (w > h ? "land" : "port"));
		a.getWindow().setLayout(w, h); // Robolectric keeps the old window size by itself
		if (a instanceof WidgetConfig) { // this screen is made again at a turn
			again.recreate();
			a = again.get();
			top = (ViewGroup) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
		} else a.onConfigurationChanged(a.getResources().getConfiguration());
		settle(20);
		t = tour();
		if (t == null || !t.active()) fail("turn: the tour is gone");
		else {
			if (t.step() != was) fail("turn: step " + t.step() + " not " + was);
			checkTour(t, was);
			checkPart(t, was);
			shot("turned");
		}
		k = w;
		w = h;
		h = k;
		RuntimeEnvironment.setQualifiers("+w" + w / 3 + "dp-h" + h / 3 + "dp-" + (w > h ? "land" : "port"));
	}

	private void walk() throws Exception {
		if (Boolean.getBoolean("turn")) {
			turn();
			return;
		}
		for (int k = 0; k < 40; k++) {
			settle(14);
			Tour t = tour();
			if (t == null || !t.active()) {
				fail("no tour at " + k);
				return;
			}
			checkTour(t, k);
			checkPart(t, k);
			shot((k < 10 ? "0" : "") + k);
			steps++;
			TextView n = (TextView) get(t, "next");
			boolean last = n.getText().toString().equals(ro.meteoalarm.android.core.Tr.t("Done", "Gata"));
			n.performClick();
			if (last) {
				settle(3);
				if (t.active()) fail("the tour does not end");
				if (!a.isFinishing()) shot("end");
				return;
			}
		}
		fail("no end");
	}

	private void parcels(Activity app) throws Exception {
		String today = String.format(Locale.US, "%tF", new java.util.Date());
		String[] n = { "Parcela 7", "Parcela 4 det auto", "Lunca" }, c = { "wheat", "rapeseed", "maize" };
		for (int k = 0; k < 3; k++) {
			Parcels.Parcel p = new Parcels.Parcel();
			p.id = 7 + k;
			p.name = n[k];
			p.lat = 44.2 + k * 0.01;
			p.lon = 27.3 + k * 0.01;
			p.crop = c[k];
			p.ctype = Agro.crop(c[k]).type;
			p.sow = Agro.plus(today, -80);
			p.corners = new double[] { p.lat - 0.002, p.lon - 0.003, p.lat - 0.002, p.lon + 0.003, p.lat + 0.002, p.lon + 0.003, p.lat + 0.002, p.lon - 0.003 };
			Parcels.put(app, p);
			Fetcher.write(app, Parcels.dataFile(p.id), TodayShotTest.weatherJson());
			Fetcher.prefs(app).edit().putLong("pf_" + p.id, System.currentTimeMillis()).commit();
		}
	}

	/** The phone's bars and camera: only the pages under the app's own top band reach under them (the window ends above them on the others). */
	private void insets() throws Exception {
		if (((View) get(a, "topBand")).getVisibility() != View.VISIBLE) {
			barB = barL = 0;
			return;
		}
		barB = 3 * 20;
		WindowInsets in = new WindowInsets.Builder().setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, barB))
				.setInsets(WindowInsets.Type.displayCutout(), Insets.of(barL, 0, barR, 0)).build();
		((View) a.findViewById(android.R.id.content)).dispatchApplyWindowInsets(in);
	}

	private void farm(String mode, boolean land) throws Exception {
		Intent in = new Intent().putExtra("dark", dark);
		if (mode.equals("stats") || mode.equals("map")) in.putExtra("open", mode).putExtra("id", 7L);
		else if (mode.equals("water")) in.putExtra("open", "stats").putExtra("id", 7L);
		else if (mode.equals("pedit") || mode.equals("split") || mode.equals("corners")) in.putExtra("open", "edit").putExtra("id", 7L);
		else if (mode.equals("demo")) in.putExtra("tour", true);
		else if (mode.equals("f3sheets") || mode.equals("f3wait")) in.putExtra("open", "farm3").putExtra("id", 880001L).putExtra("tab", 0);
		else if (mode.equals("f3today")) in.putExtra("open", "farm3").putExtra("id", 880001L).putExtra("tab", 0);
		ActivityController<FarmActivity> ctl = Robolectric.buildActivity(FarmActivity.class, in);
		a = ctl.get();
		ctl.setup();
		top = (ViewGroup) get(a, "outerView");
		insets();
		settle(2);
		if (mode.equals("list") || mode.equals("new")) {
			call(a, "showList", new Class<?>[0]);
			settle(2);
			if (mode.equals("new")) call(a, "newParcel", new Class<?>[] { FrameLayout.class, MapView.class, boolean.class }, get(a, "listBox"), get(a, "listMap"), TextSize.tablet(a));
			insets();
		}
		if (mode.equals("split")) call(a, "showSplit", new Class<?>[] { Parcels.Parcel.class, ro.meteoalarm.android.core.Crops.State.class }, Parcels.get(a, 7), CropStore.state(a, Parcels.get(a, 7)));
		if (mode.equals("coords")) call(a, "coordsAsked", new Class<?>[] { Parcels.Parcel.class }, Parcels.get(a, 7));
		if (mode.equals("splitwin")) {
			call(a, "showPlot", new Class<?>[] { Parcels.Parcel.class, int.class }, Parcels.get(a, 7), 0);
			settle(3);
			Object pp = get(a, "plot");
			call(a, "openSplit", new Class<?>[] { PlotPage.class }, pp);
		}
		if (mode.equals("plot")) call(a, "showPlot", new Class<?>[] { Parcels.Parcel.class, int.class }, Parcels.get(a, 7), 0);
		settle(3);
		if (Boolean.getBoolean("endpage")) {
			endPage(mode);
			ctl.pause().stop().destroy();
			return;
		}
		if (mode.equals("f3sheets")) {
			sheets();
			ctl.pause().stop().destroy();
			return;
		}
		if (mode.equals("f3wait")) {
			terrainWait();
			ctl.pause().stop().destroy();
			return;
		}
		if (mode.equals("water")) {
			water();
			ctl.pause().stop().destroy();
			return;
		}
		if (!mode.equals("demo")) scrollDown();
		if (!mode.equals("demo")) {
			List<HelpButton> b = new ArrayList<HelpButton>();
			all(top, HelpButton.class, b);
			if (b.size() != 1) {
				fail("no (?)");
				shot("before");
				return;
			}
			Rect q = at(b.get(0));
			float d = a.getResources().getDisplayMetrics().density;
			q.set(Math.round(q.right - 39 * d), Math.round(q.bottom - 35 * d), Math.round(q.right - 9 * d), Math.round(q.bottom - 5 * d)); // the button drawn, not its touch area
			checkButton(q);
			checkRobot(q);
			if (System.getProperty("robottap") != null) { RobotButton rb0 = firstRobot(); if (rb0 != null) tapRobot(rb0, q); }
			tr("HELPQ " + name + " " + at(b.get(0)).flattenToString() + " dp " + a.getResources().getDisplayMetrics().density);
			if (System.getProperty("noguide") != null) { Object cc = compOf(a); if (cc != null) ((View) get(cc, "layer")).setVisibility(View.GONE); }
			shot("before");
			b.clear(); // the page may have been built again while the robot was tried
			all(top, HelpButton.class, b);
			b.get(0).performClick();
		}
		walk();
		if (!a.isFinishing()) ctl.pause().stop().destroy();
	}

	/** v3.023.03: the windows of Farmer mode have their (?) in the title row, and it explains them. */
	private void sheets() throws Exception {
		Object f3 = get(a, "farm3");
		Object pd = null;
		for (String which : new String[] { "note", "export", "terrain" }) {
			if (which.equals("note")) call(f3, "chooser", new Class<?>[] { Parcels.Parcel.class }, Parcels.get(a, 880001L));
			else if (which.equals("export")) call(f3, "exportSheet", new Class<?>[] { Parcels.Parcel.class }, Parcels.get(a, 880001L));
			else {
				pd = new ParcelData3(a, (UiKit) call(a, "kit", new Class<?>[0]));
				call(pd, "data", new Class<?>[] { Parcels.Parcel.class, FrameLayout.class }, Parcels.get(a, 880001L), get(a, "root"));
			}
			settle(4);
			List<HelpButton> b = new ArrayList<HelpButton>();
			all(top, HelpButton.class, b);
			HelpButton q = null;
			for (HelpButton x : b) if (x.isShown() && x.getParent() instanceof android.widget.LinearLayout) q = x;
			if (q == null) {
				fail("no (?) in window " + which);
				continue;
			}
			shot("sheet-" + which);
			// v3.031: the robot's button stands in the title row, left of the (?), the same size, and calls the robot
			{
				android.widget.LinearLayout row = (android.widget.LinearLayout) q.getParent();
				int iq = row.indexOfChild(q);
				View prev = iq > 0 ? row.getChildAt(iq - 1) : null;
				if (!(prev instanceof RobotButton) || !prev.isShown()) fail("window " + which + ": no robot button left of the (?)");
				else {
					float d3 = a.getResources().getDisplayMetrics().density;
					Rect rq = at(q), rr = at(prev);
					if (rr.right > rq.left + 1 || rr.width() != rq.width()) fail("window " + which + ": the robot button " + rr + " is not left of the (?) " + rq + " at its size");
					Rect qd = new Rect(Math.round(rq.right - 39 * d3), Math.round(rq.bottom - 35 * d3), Math.round(rq.right - 9 * d3), Math.round(rq.bottom - 5 * d3));
					tr("SHEETROBOT " + name + " " + which + " robot " + rr.flattenToString() + " (?) " + rq.flattenToString());
					if (System.getProperty("robottap") != null) tapRobot(prev, qd);
				}
			}
			Tour.current = null; // a tutorial of the window before (another activity of this run) is not this one's
			q.performClick();
			settle(2);
			if (Tour.current != null) {
				// v3.031: a tutorial of a window (Terrain...): the robot is there and keeps off its card and ring
				View bk2 = findBook(top);
				boolean shown = bk2 != null && bk2.isShown(), hit = false;
				if (shown) {
					int[] bp2 = new int[2];
					bk2.getLocationInWindow(bp2);
					float pd2 = 6 * 3;
					RectF art2 = new RectF(bp2[0] + pd2, bp2[1] + pd2, bp2[0] + bk2.getWidth() - pd2, bp2[1] + bk2.getHeight() - pd2);
					for (RectF z : Tour.current.zones()) if (RectF.intersects(art2, z)) hit = true;
				}
				tr("SHEETTOUR " + name + " " + which + " step " + Tour.current.step() + " robotShown=" + shown + " onZone=" + hit + (hit ? " zones=" + Tour.current.zones() + " bookXY=" + bk2.getX() + "," + bk2.getY() + " noRoom=" + dbgFlag(a, "tourNoRoom") : ""));
				if (hit) fail("window " + which + ": the robot is on the card or the ring of its tutorial");
			}
			android.app.AlertDialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
			if (Tour.current != null && Tour.current.active()) {
				// v3.030.06: the (?) of a window starts its tour; the robot's button is hidden meanwhile
				for (RobotButton rbx : firstRobots()) fail("window " + which + ": the robot button is shown during its tour");
				Tour.current.end();
				settle(2);
			} else if (d == null || !d.isShowing()) fail("(?) of " + which + " opened nothing");
			else {
				System.out.println("DBG window " + which + ": " + org.robolectric.Shadows.shadowOf(d).getTitle() + " | " + org.robolectric.Shadows.shadowOf(d).getMessage().toString().length() + " chars");
				d.dismiss();
			}
			// the window closes before the next one
			android.view.View x2 = top.findViewWithTag(null);
			call(a, "onBackPressed", new Class<?>[0]);
			settle(4);
		}
		// v3.031: the Terrain window's own tutorial, started the way its (?) starts it: the robot keeps off its card and ring
		try {
			Object pd2 = new ParcelData3(a, (UiKit) call(a, "kit", new Class<?>[0]));
			call(pd2, "terrain", new Class<?>[] { Parcels.Parcel.class, FrameLayout.class }, Parcels.get(a, 880001L), get(a, "root"));
			settle(4);
			Object sh = get(pd2, "sheet");
			Runnable hp = sh == null ? null : (Runnable) get(sh, "help");
			tr("TERRAINTOUR " + name + " sheet=" + (sh != null) + " help=" + (hp != null));
			if (hp != null) {
				hp.run();
				settle(4);
				Tour cur = Tour.current;
				tr("TERRAINTOUR " + name + " tour=" + (cur != null));
				for (int k2 = 0; cur != null && k2 < 12; k2++) {
					View bk3 = findBook(top);
					boolean shown3 = bk3 != null && bk3.isShown(), hit3 = false;
					if (shown3) {
						int[] bp3 = new int[2];
						bk3.getLocationInWindow(bp3);
						RectF art3 = new RectF(bp3[0] + 18, bp3[1] + 18, bp3[0] + bk3.getWidth() - 18, bp3[1] + bk3.getHeight() - 18);
						for (RectF z : cur.zones()) if (RectF.intersects(art3, z)) hit3 = true;
					}
					tr("TERRAINTOUR " + name + " step " + cur.step() + " robotShown=" + shown3 + " onZone=" + hit3 + (hit3 ? " zones=" + cur.zones() + " art=" + (bk3 == null ? "" : bk3.getX() + "," + bk3.getY()) + " noRoom=" + dbgFlag(a, "tourNoRoom") + " gone=" + dbgFlag(a, "tourGone") : ""));
					if (hit3) fail("Terrain tutorial step " + cur.step() + ": the robot is on the card or the ring");
					if (cur.step() + 1 >= ((List<?>) get(cur, "steps")).size()) break;
					call(cur, "go", new Class<?>[] { int.class }, cur.step() + 1);
					settle(3);
				}
			}
		} catch (Throwable e) {
			tr("TERRAINTOUR " + name + " not run: " + e);
		}
	}

	/** The screens shown while the relief is on its way (the downloader is held). */
	private void terrainWait() throws Exception {
		java.lang.reflect.Field held = TerrainLayer.class.getDeclaredField("running");
		held.setAccessible(true);
		held.setBoolean(null, true); // the downloader never starts
		TerrainLayer.auto = true;
		Object f3 = get(a, "farm3");
		Parcels.Parcel p = Parcels.get(a, 880001L);
		new java.io.File(a.getFilesDir(), ParcelData3.Terrain.file(p.id)).delete();
		ParcelData3 pd = new ParcelData3(a, (UiKit) call(a, "kit", new Class<?>[0]));
		call(pd, "terrain", new Class<?>[] { Parcels.Parcel.class, FrameLayout.class }, p, get(a, "root"));
		settle(3);
		shot("window");
		call(pd, "data", new Class<?>[] { Parcels.Parcel.class, FrameLayout.class }, p, get(a, "root"));
		settle(3);
		List<android.widget.TextView> t = new ArrayList<android.widget.TextView>();
		all(top, android.widget.TextView.class, t);
		for (android.widget.TextView x : t) if (x.getText().toString().startsWith("Se descarc")) x.requestRectangleOnScreen(new Rect(0, 0, x.getWidth(), x.getHeight()), true);
		settle(3);
		shot("data");
		new java.io.File(a.getFilesDir(), ParcelData3.Terrain.file(p.id)).delete(); // a download started before the hold may have brought it
		call(a, "exportStats", new Class<?>[] { Parcels.Parcel.class, int.class }, p, 0);
		android.app.AlertDialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
		if (d == null || !d.isShowing()) fail("no wait window before the PDF: ready=" + TerrainLayer.ready(a, p) + " dialog=" + (d == null ? "none" : String.valueOf(org.robolectric.Shadows.shadowOf(d).getMessage())));
		else {
			ViewGroup old = top;
			top = (ViewGroup) d.getWindow().getDecorView();
			settle(3);
			shot("pdfwait");
			d.dismiss();
			top = old;
		}
		steps++;
	}

	/** A panel shown as a window of its own. */
	private void dialog(String which) throws Exception {
		settle(4);
		android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
		ViewGroup old = top;
		top = (ViewGroup) d.getWindow().getDecorView();
		settle(3);
		asks(which);
		d.dismiss();
		top = old;
		settle(3);
	}

	/** The (?) of the window shown: a picture, a tap, and the explanation must open. */
	private void asks(String which) throws Exception {
		List<HelpButton> b = new ArrayList<HelpButton>();
		all(top, HelpButton.class, b);
		HelpButton q = null;
		for (HelpButton x : b) if (x.isShown() && x.getParent() instanceof android.widget.LinearLayout) q = x;
		shot(which);
		if (q == null) {
			fail("no (?) in " + which);
			return;
		}
		Tour.current = null;
		q.performClick();
		settle(2);
		android.app.AlertDialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
		if (Tour.current != null && Tour.current.active()) { // v3.030.06: the (?) starts its tutorial
			Tour.current.end();
			settle(2);
		} else if (d == null || !d.isShowing()) fail("(?) of " + which + " opened nothing");
		else {
			System.out.println("DBG window " + which + ": " + org.robolectric.Shadows.shadowOf(d).getTitle() + " | " + org.robolectric.Shadows.shadowOf(d).getMessage().toString().length() + " chars");
			d.dismiss();
		}
	}

	/** v2.356: Water & Soil by itself, then after 20 mm of irrigation, then turned: the estimated reserve grows and stays. */
	private void water() throws Exception {
		Fetcher.write(a, CropStore.logFile(7), ""); // the sizes before left their irrigation
		StatsPage st = (StatsPage) get(a, "stats");
		set(st, "tab", 1);
		redraw();
		int before = reserve();
		shot("page");
		ro.meteoalarm.android.core.Crops.Ev e = CropStore.ev(ro.meteoalarm.android.core.Crops.IRRIG, "");
		e.put("mm", "20");
		CropStore.add(a, 7, e);
		redraw();
		int after = reserve();
		System.out.println("DBG " + name + " reserve " + before + " mm -> with 20 mm of irrigation " + after + " mm");
		if (before < 0 || after - before < 1 || after - before > 20) fail("the reserve after the irrigation: " + before + " -> " + after);
		shot("irrigated");
		int k = w;
		w = h;
		h = k;
		RuntimeEnvironment.setQualifiers("+w" + w / 3 + "dp-h" + h / 3 + "dp-" + (w > h ? "land" : "port"));
		a.getWindow().setLayout(w, h);
		a.onConfigurationChanged(a.getResources().getConfiguration());
		bmp = null;
		redrawWait();
		if (reserve() != after) fail("the reserve after the turn: " + reserve());
		shot("turned");
		w = h;
		h = k;
		steps++;
	}

	private void redraw() throws Exception {
		call(a, "showStats", new Class<?>[] { long.class }, 7L);
		redrawWait();
	}

	private void redrawWait() throws Exception {
		insets();
		settle(8);
	}

	/** The mm of the estimated reserve shown on the page, -1 when not there. */
	private int reserve() {
		List<TextView> l = new ArrayList<TextView>();
		all(top, TextView.class, l);
		for (TextView t : l) {
			String x = String.valueOf(t.getText());
			if (x.matches("\\d+ mm · \\d+ %")) return Integer.parseInt(x.substring(0, x.indexOf(' ')));
		}
		return -1;
	}

	/** The (?) view of the screen: checked, photographed, tapped. */
	private boolean button() throws Exception {
		scrollDown();
		List<HelpButton> b = new ArrayList<HelpButton>();
		all(top, HelpButton.class, b);
		if (b.size() != 1) {
			fail("(?) buttons: " + b.size());
			shot("before");
			return false;
		}
		Rect q = at(b.get(0));
		q.set(q.right - 39 * 3, q.bottom - 35 * 3, q.right - 9 * 3, q.bottom - 5 * 3);
		checkButton(q);
		checkRobot(q);
		if (a instanceof MainActivity) {
			View c = (View) get(a, "compassPanel"), n = (View) get(a, "navPanel");
			List<RectF> l = new ArrayList<RectF>();
			if (c.getVisibility() == View.VISIBLE) l.add((RectF) get(c, "card"));
			else for (String f : new String[] { "box", "bZone", "bTrailDel", "bStopG", "bGuide", "bGet", "bOut", "bGoNav" }) l.add((RectF) get(n, f));
			for (RectF z : l) if (!z.isEmpty() && RectF.intersects(z, new RectF(q))) fail("(?) " + q + " over " + z);
		}
		tr("HELPQ " + name + " " + at(b.get(0)).flattenToString() + " dp " + a.getResources().getDisplayMetrics().density);
			if (System.getProperty("noguide") != null) { Object cc = compOf(a); if (cc != null) ((View) get(cc, "layer")).setVisibility(View.GONE); }
		shot("before");
		// the question about the maps ("Download the map for ...?") comes by itself, at a time that varies: with it open the (?) does nothing
		if (a instanceof PlacesActivity && get(a, "ask") != null) {
			call(a, "askDone", new Class<?>[] { boolean.class }, false);
			settle(2);
		}
		// the page may be built again by itself meanwhile (the list of towns): click the (?) that is there now
		settle(3);
		List<HelpButton> b2 = new ArrayList<HelpButton>();
		all(top, HelpButton.class, b2);
		if (!b2.isEmpty()) b = b2;
		b.get(0).performClick();
		settle(4);
		if (a instanceof PlacesActivity) tr("PLACESDBG " + name + " ask=" + get(a, "ask") + " tour=" + get(a, "tour") + " mode=" + get(a, "mode") + " btnShown=" + b.get(0).isShown() + " attached=" + b.get(0).isAttachedToWindow() + " clickable=" + b.get(0).hasOnClickListeners());
		return true;
	}

	private void other(String mode) throws Exception {
		barB = 0;
		barL = 0;
		ActivityController<? extends Activity> c;
		if (mode.equals("widget")) {
			c = Robolectric.buildActivity(WidgetConfig.class, new Intent().putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 5));
			a = c.setup().get();
		} else {
			Fetcher.prefs(RuntimeEnvironment.getApplication()).edit().putString("city", town("București")).putString("screens", town("Călărași") + "\n" + town("Brașov") + "\n" + town("Iași")).commit();
			c = Robolectric.buildActivity(PlacesActivity.class, new Intent().putExtra("dark", dark));
			a = c.setup().get();
			if (mode.equals("search")) call(a, "showMap", new Class<?>[0]);
			if (mode.equals("select")) {
				set(a, "mode", "select");
				call(a, "showList", new Class<?>[0]);
			}
		}
		top = (ViewGroup) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
		settle(6);
		again = c;
		if (Boolean.getBoolean("endpage")) endPage(mode);
		else if (button()) walk();
		c.pause().stop().destroy();
	}

	private String town(String n) throws Exception {
		return new ro.meteoalarm.android.core.Cities(Fetcher.readAll(RuntimeEnvironment.getApplication().getAssets().open("cities.txt"))).find(n).key();
	}

	private void main(String mode) throws Exception {
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
		m.invoke(c.get().getAssets(), System.getProperty("apk"));
		a = c.create().visible().get();
		top = (ViewGroup) get(a, "tourRoot");
		barB = 0;
		WeatherView view = (WeatherView) get(a, "view");
		Screen s = view.screen;
		s.dark = dark;
		s.city = ((ro.meteoalarm.android.core.Cities) get(a, "cities")).find("București");
		s.w = Weather.parse(new String(java.nio.file.Files.readAllBytes(new java.io.File(System.getProperty("forecast")).toPath()), "UTF-8"));
		s.warns = new ArrayList<ro.meteoalarm.android.core.Warnings.Warn>();
		s.batt = 82;
		if (Boolean.getBoolean("scroll")) for (int k = 0; k < 2; k++) { // the row on top of the page
			ro.meteoalarm.android.core.Warnings.Warn x = new ro.meteoalarm.android.core.Warnings.Warn();
			x.level = 2 - k;
			x.type = k == 0 ? "wind" : "rain";
			x.from = System.currentTimeMillis() - 3600000L;
			x.until = System.currentTimeMillis() + (9 + k) * 3600000L;
			s.warns.add(x);
		}
		s.fetched = System.currentTimeMillis();
		s.now = Calendar.getInstance();
		boolean farm = mode.equals("town") || mode.equals("parcel") || mode.equals("mstats");
		s.farmer = farm;
		Fetcher.prefs(a).edit().putBoolean("farmer", farm).commit();
		s.pages = farm ? 4 : 1;
		s.page = farm && !mode.equals("town") ? 1 : 0;
		s.tabNames = farm ? new String[] { "București", "Parcela 7", "Parcela 4 det auto", "Lunca" } : new String[] { "București" };
		if (farm && !mode.equals("town")) {
			s.parcel = "Parcela 7";
			s.farm = Farm.parse(TodayShotTest.weatherJson());
			s.crop = Agro.crop("wheat");
			set(a, "pageId", 7L);
		}
		if (mode.equals("mstats")) call(a, "openStats", new Class<?>[0]);
		if (mode.equals("quake")) { // the earthquake's information in the main screen
			ro.meteoalarm.android.core.Quakes.Quake q = new ro.meteoalarm.android.core.Quakes.Quake();
			q.mag = 5.1;
			q.lat = 45.6;
			q.lon = 26.5;
			q.depth = 120;
			q.dist = 140;
			q.region = "Vrancea";
			q.id = "q1";
			q.time = q.updated = System.currentTimeMillis() - 1800000L;
			q.felt = 4;
			s.quakes = new ArrayList<ro.meteoalarm.android.core.Quakes.Quake>(java.util.Arrays.asList(q));
			call(a, "openQuakeInfo", new Class<?>[0]);
		}
		view.invalidate();
		settle(6);
		if (Boolean.getBoolean("endpage")) {
			endPage(mode);
			return;
		}
		if (mode.equals("welcome")) {
			// v3.031: the farmer mode starts: the robot comes, waves, says the good wish and goes away after a few seconds; not with the guide off
			Companion.set(a, true);
			call(a, "toggleFarmer", new Class<?>[0]);
			settle(8);
			Object g = get(a, "guest");
			TextView bb = (TextView) get(g, "bubble");
			View bk = findBook(top);
			boolean on = bb.getVisibility() == View.VISIBLE && bb.getWidth() > 0 && bk != null && bk.isShown();
			tr("WELCOME " + name + " shown=" + on + " text=\"" + bb.getText() + "\"");
			if (!on) fail("welcome: no robot or no bubble when the farmer mode starts");
			else {
				int[] bq = new int[2], tq = new int[2];
				bb.getLocationInWindow(bq);
				top.getLocationInWindow(tq);
				RectF br = new RectF(bq[0] - tq[0], bq[1] - tq[1], bq[0] - tq[0] + bb.getWidth(), bq[1] - tq[1] + bb.getHeight());
				if (br.left < barL || br.top < 0 || br.right > w - barR || br.bottom > h - barB) fail("welcome: the bubble is off the screen " + br);
				if (!bb.getText().toString().equals(ro.meteoalarm.android.core.Tr.t("Welcome! Good luck with the harvest!", "Bine ai venit! Mult succes cu recolta!"))) fail("welcome: wrong text " + bb.getText());
				shot("welcome");
				float cx = bk.getX() + bk.getWidth() / 2f;
				if (cx > w * 0.35f && cx < w * 0.65f) fail("welcome: the robot is in the middle (" + cx + " of " + w + ")");
			}
			ShadowLooper.idleMainLooper(8, java.util.concurrent.TimeUnit.SECONDS);
			View lay = (View) get(g, "layer");
			if (lay.getVisibility() == View.VISIBLE) fail("welcome: the robot did not go away after the wish");
			shot("welcome-after");
			// with the guide off nothing shows
			call(a, "toggleFarmer", new Class<?>[0]);
			Companion.set(a, false);
			call(a, "toggleFarmer", new Class<?>[0]);
			settle(8);
			if (lay.getVisibility() == View.VISIBLE) fail("welcome: the robot came with the guide off");
			Companion.set(a, true);
			return;
		}
		if (mode.equals("meteo") || mode.equals("nav")) {
			call(a, "startDemo", new Class<?>[] { String.class }, mode.equals("nav") ? "navigation" : "weather");
			walk();
			return;
		}
		if (mode.equals("asks")) {
			// v3.023.03: the windows that got their (?): Earthquakes, Sources and the Log
			call(a, "quakesPage", new Class<?>[0]);
			settle(6);
			asks("quakes");
			call(a, "onBackPressed", new Class<?>[0]);
			settle(4);
			call(a, "sources", new Class<?>[0]);
			settle(6);
			asks("sources");
			WeatherView wv = (WeatherView) get(a, "view");
			android.graphics.Typeface reg = android.graphics.Typeface.createFromAsset(a.getAssets(), "fonts/LiberationSans-Regular.ttf");
			ListsPanel lp = new ListsPanel(a, dark, reg, reg, wv.screen);
			call(lp, "show", new Class<?>[0]);
			dialog("lists");
			Object bp = call(a, "backupPanel", new Class<?>[0]);
			call(bp, "log", new Class<?>[] { String.class, BackupPanel.Done.class }, "x", null);
			dialog("backup");
			ActivityController<LogActivity> lc = Robolectric.buildActivity(LogActivity.class);
			m.invoke(lc.get().getAssets(), System.getProperty("apk"));
			Activity log = lc.create().visible().get();
			top = (ViewGroup) ((ViewGroup) log.findViewById(android.R.id.content)).getChildAt(0);
			settle(4);
			asks("log");
			return;
		}
		if (mode.equals("settings")) {
			call(a, "onMenu", new Class<?>[0]);
			settle(4);
			shot("closed");
			set(a, "tutMore", true);
			call(a, "onMenu", new Class<?>[0]);
			settle(4);
			TextView nav = null;
			List<TextView> l = new ArrayList<TextView>();
			all(top, TextView.class, l);
			for (TextView v : l) if (v.getText().toString().equals(ro.meteoalarm.android.core.Tr.t("Navigation", "Navigare"))) nav = v;
			if (nav == null) {
				fail("no Navigation choice");
				return;
			}
			nav.requestRectangleOnScreen(new Rect(0, 0, nav.getWidth(), nav.getHeight() + 300), true);
			settle(4);
			shot("open");
			View b = nav;
			while (!b.hasOnClickListeners()) b = (View) b.getParent();
			b.performClick();
			settle(14);
			if (tour() == null || !tour().active()) fail("the Navigation tutorial did not start");
			shot("started");
			return;
		}
		if (mode.equals("compass") || mode.equals("position") || mode.equals("guide") || mode.equals("trail")) {
			if (mode.equals("compass")) call(a, "onCompass", new Class<?>[0]);
			else call(a, "openNav", new Class<?>[0]);
			settle(4);
			if (mode.equals("guide")) set(get(a, "navPanel"), "ordinary", false);
			if (mode.equals("trail")) set(get(a, "navPanel"), "scr", 1);
			((View) get(a, "navPanel")).invalidate();
			settle(4);
			button();
			walk();
			return;
		}
		scrollDown();
		if (s.helpArea[2] <= 0) {
			fail("no (?)");
			shot("before");
			return;
		}
		RectF q = view.part(s.helpArea, false, h);
		RectF b = view.part((float[]) get(s, "battArea"), false, h);
		System.out.println("DBG " + name + " (?) " + q + " battery " + b);
		for (float[] o : new float[][] { s.btnTowns, s.btnNav, s.btnCity, s.btnLocate, s.btnBright, s.btnSensor, s.btnMenu, s.updArea, (float[]) get(s, "battArea") }) {
			RectF z = o[2] > 0 ? view.part(o, false, h) : null;
			RectF in = new RectF(q);
			in.inset(q.width() * 10 / 72, q.width() * 10 / 72); // the button drawn, without the room around it
			if (z != null && RectF.intersects(in, z)) fail("(?) " + in + " over a main button " + z);
		}
		// v3.031: the robot button beside the canvas (?)
		View rmv = (View) get(a, "robotMain");
		if (Companion.on(a)) {
			if (rmv.getVisibility() != View.VISIBLE) fail("no robot button beside the (?)");
			else {
				float side = ((Number) get(rmv, "side")).floatValue(), step = (52 + 14.3f) / 72f * q.width();
				int[] pos = new int[2], top0 = new int[2];
				rmv.getLocationInWindow(pos);
				top.getLocationInWindow(top0);
				RectF rr = new RectF(pos[0] - top0[0] + rmv.getWidth() / 2f - side / 2, pos[1] - top0[1] + rmv.getHeight() / 2f - side / 2, pos[0] - top0[0] + rmv.getWidth() / 2f + side / 2, pos[1] - top0[1] + rmv.getHeight() / 2f + side / 2);
				RectF in = new RectF(q);
				in.inset(q.width() * 10 / 72, q.width() * 10 / 72);
				if (Math.abs(rr.left - (in.left - step)) > 4 || Math.abs(rr.top - in.top) > 4 || Math.abs(rr.width() - in.width()) > 4) fail("the robot button " + rr + " is not where it belongs " + in);
				if (RectF.intersects(rr, in)) fail("the robot button " + rr + " over the (?) " + in);
				for (float[] o : new float[][] { s.btnTowns, s.btnNav, s.btnCity, s.btnLocate, s.btnBright, s.btnSensor, s.btnMenu, s.updArea, (float[]) get(s, "battArea"), s.quakeArea, s.btnFarm }) {
					RectF z = o[2] > 0 ? view.part(o, false, h) : null;
					if (z != null && RectF.intersects(rr, z)) fail("the robot button " + rr + " over a main button " + z);
				}
				if (rr.left < barL || rr.right > w - barR) fail("the robot button off the screen " + rr);
				tr("ROBOTBTN " + name + " " + rr + " (?) " + in);
				if (System.getProperty("robottap") != null) tapRobot(rmv, new Rect(Math.round(in.left), Math.round(in.top), Math.round(in.right), Math.round(in.bottom)));
			}
		} else if (rmv.getVisibility() == View.VISIBLE) fail("the robot button is there with the guide off");
		shot("before");
		((WeatherView.Taps) a).onHelp();
		walk();
	}

	@Test
	public void run() throws Exception {
		AssetManager am = RuntimeEnvironment.getApplication().getAssets();
		Method m = AssetManager.class.getDeclaredMethod("addAssetPath", String.class);
		m.setAccessible(true);
		m.invoke(am, System.getProperty("apk"));
		dark = Boolean.getBoolean("dark");
		if (Boolean.getBoolean("fit")) ro.meteoalarm.android.core.Screen.fitLog = new ArrayList<String>();
		shots = !"false".equals(System.getProperty("shots"));
		for (String size : System.getProperty("sizes", "a54").split(",")) for (int land = 0; land < 2; land++) {
			// dp at xxhdpi, as Viorel's A54 shows the app (384 x 832), a small phone, a tablet
			int dw = size.equals("small") ? 320 : size.equals("tablet") ? 800 : 384, dh = size.equals("small") ? 568 : size.equals("tablet") ? 1280 : 832;
			w = 3 * (land == 1 ? dh : dw);
			h = 3 * (land == 1 ? dw : dh);
			barB = 3 * 20;
			barL = 0;
			String lang = System.getProperty("lang", "ro");
			Locale.setDefault(new Locale(lang));
			RuntimeEnvironment.setQualifiers(lang + "-w" + w / 3 + "dp-h" + h / 3 + "dp-" + (land == 1 ? "land" : "port") + "-xxhdpi");
			for (String mode : System.getProperty("modes", "plist").split(",")) {
				Activity app = Robolectric.buildActivity(Activity.class).setup().get();
				TextSize.set(app, Float.parseFloat(System.getProperty("ts", "1")), false);
				for (Parcels.Parcel p : new ArrayList<Parcels.Parcel>(Parcels.all(app))) if (mode.equals("empty")) Parcels.trash(app, p.id);
				if (!mode.equals("empty")) parcels(app);
				Demo3.set(app, false);
				Fetcher.prefs(app).edit().putBoolean("farmer", true).commit();
				if (mode.startsWith("f3")) Demo3.set(app, true);
				Fetcher.prefs(app).edit().putBoolean("dark", dark).commit();
				name = size + (land == 1 ? "-land-" : "-port-") + mode;
				bmp = null;
				try {
					if (",town,parcel,mstats,meteo,nav,settings,asks,normal,compass,position,guide,trail,welcome,quake,".contains("," + mode + ",")) main(mode);
					else if (",places,select,search,widget,".contains("," + mode + ",")) other(mode);
					else farm(mode, land == 1);
				} catch (Throwable t) {
					Throwable r = t.getCause() != null ? t.getCause() : t;
					fail("exception " + r);
					r.printStackTrace(System.out);
				}
			}
		}
		System.out.println("DBG steps " + steps + " (card, Back, Next and X measured " + checked + " times) problems " + bad);
		if (bad > 0) throw new AssertionError(bad + " problems");
		System.out.println("OK help");
	}
}
