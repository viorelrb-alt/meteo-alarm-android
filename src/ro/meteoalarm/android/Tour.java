package ro.meteoalarm.android;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.352 (Viorel 26.12): the tutorial. The screen is dimmed, the part being explained is ringed and a card says what it
 * is; Back and Next walk through the steps, X leaves. The parts are views marked with Tour.mark(view, key).
 * v2.353 (Viorel 26.12): the card is always whole on the screen, clear of the phone's bars. Phone upright: at the bottom
 * (at the top when the part is down there); sideways: two columns, the page at the left, the card at the right; a large
 * screen: in the middle, at its usual size. When the text does not fit, it gets smaller, then it scrolls in the card.
 */
final class Tour {
	/** The key of the mark on a view (an application resource id range, as View.setTag(int, Object) asks). */
	static final int KEY = 0x7f0f7001;

	static final class Step {
		final String title, label, text, mark;
		final int tab;

		/** TITLE over a small LABEL (may be ""), TEXT, the view marked MARK is ringed; TAB: the screen it belongs to. */
		Step(String title, String label, String text, String mark, int tab) {
			this.title = title;
			this.label = label;
			this.text = text;
			this.mark = mark;
			this.tab = tab;
		}
	}

	/** What the tour needs from the screen under it. */
	interface Driver {
		/** Shows what step S needs (another tab, say) and then runs READY (at once when there is nothing to do). */
		void prepare(Step s, Runnable ready);

		/** The part of S when it is drawn, not a view (window pixels; it should end above BOTTOM); null: find the marked view. */
		RectF rect(Step s, float bottom);

		/** The tour ended (X, Done or Back key). */
		void ended();
	}

	/** The text colour that reads on the accent colour (white on a dark accent, near black on the light accent of the dark theme). */
	static int onAccent(int accent) {
		double l = (0.299 * ((accent >> 16) & 255) + 0.587 * ((accent >> 8) & 255) + 0.114 * (accent & 255)) / 255;
		return l > 0.6 ? 0xFF111111 : 0xFFFFFFFF;
	}

	static View mark(View v, String key) {
		v.setTag(KEY, key);
		return v;
	}

	static View find(View v, String key) {
		if (key.equals(v.getTag(KEY))) return v;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
			View f = find(((ViewGroup) v).getChildAt(i), key);
			if (f != null) return f;
		}
		return null;
	}

	private final Activity a;
	private final FrameLayout root;
	private final boolean dark;
	private final List<Step> steps;
	private final Driver drv;
	private final float dp, fs;
	private final int ink, dim, accent;
	private FrameLayout ov;
	/** v3.031: the farmer's robot watches every tutorial of its activity, whoever started it (Parcels, Statistics, Terrain...). */
	interface Watch {
		void started(Tour t);

		void placed(Tour t);

		void ended(Tour t);
	}

	static final java.util.List<Watch> watchers = new java.util.concurrent.CopyOnWriteArrayList<Watch>();
	/** Tells every watcher (the robot of each open activity). */
	static final Watch watch = new Watch() {
		public void started(Tour t) {
			for (Watch w : watchers) w.started(t);
		}

		public void placed(Tour t) {
			for (Watch w : watchers) w.placed(t);
		}

		public void ended(Tour t) {
			for (Watch w : watchers) w.ended(t);
		}
	};
	Activity activity() {
		return a;
	}
	private Dim dimView;
	private LinearLayout card;
	private TextView count, title, label, body, back, next;
	private ScrollView bodyScroll;
	private LinearLayout nav;
	private int at;
	private int tries;
	/** The page's scroll view that got more room at its end, so its last parts can rise above the card, and its own padding. */
	private ScrollView padded;
	/** The room (px) at the top of the root taken by a band over it (the day and the clock on the Parcels map). */
	int topRoom;
	/** The top (window px) of the buttons floating over the end of the page: no ring over them; 0: none. */
	/** For the probes: the zone of the step as it is (before the card takes room), as it is ringed, and the card, in window pixels. */
	RectF zoneTrue, zoneShown;
	/** The tour on show and what floats over its window (probes only). */
	static Tour current;
	static List<View> floatsProbe = new java.util.ArrayList<View>();

	RectF cardRect() {
		return card == null ? null : new RectF(card.getX() + cardOff()[0], card.getY() + cardOff()[1], card.getX() + cardOff()[0] + card.getWidth(), card.getY() + cardOff()[1] + card.getHeight());
	}

	private int[] cardOff() {
		int[] o = new int[2];
		ov.getLocationInWindow(o);
		return o;
	}

	float floor;
	/** The mark of a step for which FLOOR does not hold (the part is the floating bar itself). */
	String floorSkip;
	private int padWas;
	private final java.util.List<ScrollView> pages = new java.util.ArrayList<ScrollView>();
	private final java.util.List<Integer> pagesAt = new java.util.ArrayList<Integer>();

	Tour(Activity a, FrameLayout root, boolean dark, List<Step> steps, Driver drv) {
		this.a = a;
		this.root = root;
		this.dark = dark;
		// v3.030.06: a step on a button is named like the button ("Salvează", "Pornește", ...), whatever the window calls it
		List<Step> named = new java.util.ArrayList<Step>();
		for (Step st : steps) {
			View z = "save".equals(st.mark) ? find(root, "save") : null;
			CharSequence bt = z instanceof android.widget.TextView ? ((android.widget.TextView) z).getText() : null;
			if (bt != null && bt.toString().trim().length() > 0) named.add(new Step(bt.toString().trim(), st.label, st.text, st.mark, st.tab));
			else named.add(st);
		}
		this.steps = named;
		this.drv = drv;
		dp = a.getResources().getDisplayMetrics().density;
		fs = TextSize.get(a);
		ink = Theme.ink(dark);
		dim = Theme.dim(dark);
		accent = Theme.accent(dark);
	}

	private int px(float v) {
		return Math.round(v * dp);
	}

	boolean active() {
		return ov != null && ov.getParent() == root;
	}

	int step() {
		return at;
	}

	/** The mark of the step shown ("book": the step explains the robot itself, so its ring is not a place to keep off). */
	String stepMark() {
		return at >= 0 && at < steps.size() ? steps.get(at).mark : "";
	}

	/** v3.031: the card and the ring of the step shown, in window pixels (empty when no tour is shown). */
	java.util.List<RectF> zones() {
		java.util.List<RectF> z = new java.util.ArrayList<RectF>();
		if (!active() || ov == null) return z;
		int[] o = new int[2];
		ov.getLocationInWindow(o);
		if (card != null && card.getVisibility() == View.VISIBLE && card.getWidth() > 0)
			z.add(new RectF(o[0] + card.getTranslationX(), o[1] + card.getTranslationY(), o[0] + card.getTranslationX() + card.getWidth(), o[1] + card.getTranslationY() + card.getHeight()));
		RectF h = dimView == null ? null : dimView.hole();
		if (h != null && !"book".equals(stepMark())) z.add(new RectF(o[0] + h.left, o[1] + h.top, o[0] + h.right, o[1] + h.bottom));
		return z;
	}

	/** The ring of the step in window pixels, also when the step explains the robot (null: no ring). */
	RectF ring() {
		if (!active() || ov == null) return null;
		RectF h = dimView == null ? null : dimView.hole();
		if (h == null) return null;
		int[] o = new int[2];
		ov.getLocationInWindow(o);
		return new RectF(o[0] + h.left, o[1] + h.top, o[0] + h.right, o[1] + h.bottom);
	}

	/** Starts at step AT. */
	void start(int at) {
		end0();
		current = this;
		pages.clear();
		pagesAt.clear();
		collect(root); // v3.031: the pages go back to where they were when the tour ends (the farmer cannot scroll them meanwhile)
		if (watch != null) watch.started(this);
		build();
		root.addView(ov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		Log.i(a, "TUTORIAL", "pornit la pasul " + at);
		go(at);
	}

	/** Leaves the tutorial. */
	void end() {
		if (!active()) return;
		end0();
		Log.i(a, "TUTORIAL", "închis la pasul " + at);
		drv.ended();
	}

	/** Placed again: the screen turned or the page under it changed. */
	void again() {
		if (!active()) return;
		tries = 0;
		ov.post(new Runnable() {
			public void run() {
				place();
			}
		});
	}

	/** Gone without telling the page (it starts again on the turned screen). */
	void drop() {
		end0();
	}

	/** v3.031: C is the content of a scroll view to which the running tour has added room (the window leaves its bottom padding alone). */
	static boolean holds(View c) {
		Tour t = current;
		return t != null && t.padded != null && t.padded.getChildCount() > 0 && t.padded.getChildAt(0) == c;
	}

	private void unpad() {
		if (padded != null && padded.getChildCount() > 0) {
			View c = padded.getChildAt(0);
			c.setPadding(c.getPaddingLeft(), c.getPaddingTop(), c.getPaddingRight(), padWas);
		}
		padded = null;
	}

	private void collect(View v) {
		if (v == null || v == ov) return;
		if (v instanceof ScrollView && v.isShown()) {
			pages.add((ScrollView) v);
			pagesAt.add(((ScrollView) v).getScrollY());
		}
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i));
	}

	private void end0() {
		unpad();
		for (int i = 0; i < pages.size(); i++) {
			final ScrollView pg = pages.get(i);
			final int to = pagesAt.get(i);
			if (pg.isAttachedToWindow() && pg.getScrollY() != to) pg.post(new Runnable() {
				public void run() {
					pg.scrollTo(0, to);
				}
			});
		}
		pages.clear();
		pagesAt.clear();
		if (ov != null && ov.getParent() instanceof ViewGroup) ((ViewGroup) ov.getParent()).removeView(ov);
		if (current == this) {
			current = null;
			if (watch != null) watch.ended(this);
		}
	}

	private TextView text(float sp, boolean bold, int color) {
		TextView t = new TextView(a);
		t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * fs);
		t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
		t.setTextColor(color);
		return t;
	}

	private TextView pill(boolean main) {
		TextView t = text(15, true, main ? onAccent(accent) : ink);
		t.setGravity(Gravity.CENTER);
		t.setSingleLine(true);
		t.setPadding(px(10), 0, px(10), 0);
		t.setBackground(Glass.pill(main ? accent : Glass.disc(dark), main ? 0 : Glass.edge(dark), px(24), dp));
		return t;
	}

	// --- Where the card goes -------------------------------------------------------------------------

	/** A large screen (a tablet): the card in the middle, never smaller letters than chosen unless it cannot fit. */
	private static boolean large(int w, int h, float dp) {
		return Math.min(w, h) >= 600 * dp;
	}

	/** Two columns: a phone sideways. */
	private static boolean two(int w, int h, float dp) {
		return w > h && !large(w, h, dp);
	}

	/** The card's column on a phone sideways, W wide. */
	private static int column(int w, float dp) {
		return Math.round(Math.max(270 * dp, Math.min(420 * dp, w * 0.44f)));
	}

	/** The width of the page while a tour runs beside it (px); 0: the whole screen. */
	private static int beside;

	/** The page of ROOT is laid out in the left column from now on (a phone sideways); false: nothing changes. */
	static boolean makeRoom(FrameLayout root) {
		robot = false; // the tour's own column takes the place of the one beside the robot's phone
		inL = inR = 0;
		float dp = root.getResources().getDisplayMetrics().density;
		int w = root.getWidth() - root.getPaddingLeft() - root.getPaddingRight(), h = root.getHeight();
		if (w <= 0) {
			w = root.getResources().getDisplayMetrics().widthPixels;
			h = root.getResources().getDisplayMetrics().heightPixels;
		}
		beside = two(w, h, dp) ? w - column(w, dp) - Math.round(20 * dp) : 0;
		return beside > 0;
	}

	/** The width of the column a page has beside a tour; 0: the whole screen. */
	static int besideW() {
		return beside;
	}

	static void giveBack() {
		if (!robot) beside = 0;
	}

	/** v3.032 (Viorel 31.12): the page keeps to one half of a phone sideways while the robot's phone is open on the other; what is left and right of it. */
	private static boolean robot;
	private static int inL, inR;
	/** The title rows that keep the whole width meanwhile: the robot's phone stands under them. */
	private static final List<java.lang.ref.WeakReference<View>> heads = new ArrayList<java.lang.ref.WeakReference<View>>();

	static void robotRoom(int width, int left, int right) {
		robot = true;
		beside = width;
		inL = left;
		inR = right;
	}

	static void robotBack() {
		if (!robot) return;
		robot = false;
		beside = inL = inR = 0;
	}

	static boolean robotSide() {
		return robot;
	}

	static int insetLeft() {
		return robot ? inL : 0;
	}

	static int insetRight() {
		return robot ? inR : 0;
	}

	/** V (in a column) keeps to the page's half; its own side margins are put aside. */
	static void half(View v) {
		if (!(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
		ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
		if (lp.leftMargin == inL && lp.rightMargin == inR) return;
		lp.leftMargin = inL;
		lp.rightMargin = inR;
		v.setLayoutParams(lp);
	}

	/** Puts PAGE (a column: its title row first) under everything in ROOT; beside the robot's phone only the title row is as wide as the screen. */
	static void put(FrameLayout root, android.widget.LinearLayout page) {
		if (!robot) {
			root.addView(page, 0, pageLp());
			return;
		}
		for (int i = 1; i < page.getChildCount(); i++) half(page.getChildAt(i));
		root.addView(page, 0, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		head(page.getChildAt(0));
	}

	/** The page under everything in ROOT gets the whole width again, without being built again. */
	static void widen(FrameLayout root) {
		if (robot || root.getChildCount() == 0) return;
		View page = root.getChildAt(0);
		boolean titled = false;
		for (java.lang.ref.WeakReference<View> r : heads) titled |= r.get() != null && r.get().getParent() == page;
		if (titled) for (int i = 1; i < ((ViewGroup) page).getChildCount(); i++) half(((ViewGroup) page).getChildAt(i));
		else page.setLayoutParams(pageLp());
	}

	static void head(View v) {
		for (int i = heads.size() - 1; i >= 0; i--) if (heads.get(i).get() == null || !heads.get(i).get().isAttachedToWindow()) heads.remove(i);
		heads.add(new java.lang.ref.WeakReference<View>(v));
	}

	/** Where the whole-width title row of the page on top ends, in the window (px); 0: there is none. */
	static int headBottom(Context c) {
		int b = 0;
		int[] at = new int[2];
		for (java.lang.ref.WeakReference<View> r : heads) {
			View v = r.get();
			if (v == null || v.getContext() != c || !v.isShown() || v.getHeight() == 0) continue;
			v.getLocationInWindow(at);
			b = Math.max(b, at[1] + v.getHeight());
		}
		return b;
	}

	/** The width a page has: the screen's, or its column's beside a tour. */
	static int pageW(Activity a) {
		return beside > 0 ? beside : a.getResources().getDisplayMetrics().widthPixels;
	}

	/** The layout of a page that fills its root, or its column beside a tour. */
	static FrameLayout.LayoutParams pageLp() {
		FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(beside > 0 ? beside : ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.LEFT);
		lp.leftMargin = insetLeft();
		return lp;
	}

	private void build() {
		ov = new FrameLayout(a);
		ov.setClickable(true);
		ov.setElevation(px(16)); // over the round (?) button, which is raised too
		ov.setTag(new UiKit.Turn() {
			public void turned() {
				again();
			}
		});
		ov.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
				if (r - l != or - ol || b - t != ob - ot) again();
			}
		});
		dimView = new Dim(a);
		ov.addView(dimView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		card = new LinearLayout(a);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setBackground(Glass.pill(Theme.surface(dark), Glass.edge(dark), px(20), dp));
		card.setElevation(px(8));
		card.setPadding(px(16), px(8), px(12), px(12));
		card.setClickable(true);
		LinearLayout top = new LinearLayout(a);
		top.setGravity(Gravity.CENTER_VERTICAL);
		count = text(13, true, dim);
		top.addView(count, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		View x = new View(a);
		x.setBackground(Glass.closeIcon(dark, dp));
		x.setContentDescription(Tr.t("Close", "Închide"));
		x.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				end();
			}
		});
		top.addView(x, new LinearLayout.LayoutParams(px(44), px(44)));
		card.addView(top);
		title = text(19, true, ink);
		title.setMaxLines(2);
		title.setEllipsize(android.text.TextUtils.TruncateAt.END);
		card.addView(title);
		label = text(12.5f, true, accent);
		LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		ll.topMargin = px(6);
		card.addView(label, ll);
		body = text(14.5f, false, ink);
		bodyScroll = new ScrollView(a);
		bodyScroll.setScrollbarFadingEnabled(false); // seen at once that there is more to read
		bodyScroll.setVerticalFadingEdgeEnabled(true);
		bodyScroll.setFadingEdgeLength(px(22));
		body.setPadding(0, 0, px(10), 0);
		bodyScroll.addView(body);
		LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		bl.topMargin = px(4);
		bl.rightMargin = px(4);
		card.addView(bodyScroll, bl);
		nav = new LinearLayout(a);
		back = pill(false);
		back.setText("‹ " + Tr.t("Back", "Înapoi"));
		next = pill(true);
		back.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (at > 0) go(at - 1);
			}
		});
		next.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (at < steps.size() - 1) go(at + 1);
				else end();
			}
		});
		// v3.030.06 (Viorel 30.12): the two buttons only as wide as their words ("Back" on the left, "Next" on the right)
		back.setPadding(px(22), 0, px(22), 0);
		next.setPadding(px(22), 0, px(22), 0);
		nav.addView(back, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(48)));
		nav.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));
		nav.addView(next, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(48)));
		LinearLayout.LayoutParams nvl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		nvl.topMargin = px(10);
		nvl.rightMargin = px(4);
		card.addView(nav, nvl);
		ov.addView(card, new FrameLayout.LayoutParams(px(320), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
	}

	private void go(int i) {
		at = Math.max(0, Math.min(steps.size() - 1, i));
		final Step s = steps.get(at);
		Log.i(a, "TUTORIAL", "pasul " + (at + 1) + " din " + steps.size() + ": " + s.title);
		count.setText((at + 1) + " / " + steps.size());
		title.setText(s.title);
		label.setText(s.label);
		label.setVisibility(s.label.length() > 0 ? View.VISIBLE : View.GONE);
		body.setText(s.text);
		bodyScroll.scrollTo(0, 0);
		back.setVisibility(at > 0 ? View.VISIBLE : View.INVISIBLE);
		next.setText(at < steps.size() - 1 ? Tr.t("Next", "Înainte") + " ›" : Tr.t("Done", "Gata"));
		tries = 0;
		seen++;
		card.setVisibility(View.INVISIBLE);
		dimView.set(null, dark, accent, dp); // v2.355: no ring on the old place while the page moves
		drv.prepare(s, new Runnable() {
			public void run() {
				ov.post(new Runnable() {
					public void run() {
						place();
					}
				});
			}
		});
	}

	private void later(int ms) {
		tries++;
		ov.postDelayed(new Runnable() {
			public void run() {
				place();
			}
		}, ms);
	}

	/** The overlay's edges covered by the phone's bars or the camera (left, top, right, bottom). */
	private int[] covered(int w, int h) {
		int[] o = { 0, 0, 0, 0 };
		android.view.WindowInsets in = android.os.Build.VERSION.SDK_INT >= 23 ? ov.getRootWindowInsets() : null;
		if (in == null) return o;
		int l, t, r, b;
		if (android.os.Build.VERSION.SDK_INT >= 30) {
			android.graphics.Insets s = in.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
			l = s.left;
			t = s.top;
			r = s.right;
			b = s.bottom;
		} else {
			l = in.getSystemWindowInsetLeft();
			t = in.getSystemWindowInsetTop();
			r = in.getSystemWindowInsetRight();
			b = in.getSystemWindowInsetBottom();
		}
		int[] at = new int[2];
		ov.getLocationInWindow(at);
		View dv = ov.getRootView();
		o[0] = Math.max(0, l - at[0]);
		o[1] = Math.max(0, t - at[1]);
		o[2] = Math.max(0, at[0] + w - (dv.getWidth() - r));
		o[3] = Math.max(0, at[1] + h - (dv.getHeight() - b));
		return o;
	}

	private static void oneLine(TextView t, float size, int room) {
		t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
		float w = t.getPaint().measureText(t.getText().toString());
		if (w > room && room > 0) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * room / w);
	}

	/**
	 * The card CW wide and at most MAX high: the letters as chosen when it fits, else smaller (not under 12 sp, or 0.6 of
	 * the chosen size), then the text scrolls. The buttons keep their height. Returns the card's height.
	 */
	private int fit(int cw, int max) {
		float sp = a.getResources().getDisplayMetrics().scaledDensity * fs, min = Math.min(1, Math.max(0.6f, 12 / (14.5f * fs)));
		int wide = View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY), free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
		int room = (cw - card.getPaddingLeft() - card.getPaddingRight() - px(14)) / 2 - px(46), ch; // v3.030.06: the buttons have 22 dp of padding on each side
		ViewGroup.LayoutParams bl = bodyScroll.getLayoutParams();
		bl.height = ViewGroup.LayoutParams.WRAP_CONTENT;
		for (float k = 1;; k = Math.max(min, k - 0.05f)) {
			count.setTextSize(TypedValue.COMPLEX_UNIT_PX, 13 * sp * k);
			title.setTextSize(TypedValue.COMPLEX_UNIT_PX, 19 * sp * k);
			label.setTextSize(TypedValue.COMPLEX_UNIT_PX, 12.5f * sp * k);
			body.setTextSize(TypedValue.COMPLEX_UNIT_PX, 14.5f * sp * k);
			oneLine(back, 15 * sp * k, room);
			oneLine(next, 15 * sp * k, room);
			relay(card);
			card.measure(wide, free);
			ch = card.getMeasuredHeight();
			if (ch <= max || k <= min) break;
		}
		if (ch > max) {
			bl.height = Math.max(px(36), bodyScroll.getMeasuredHeight() - (ch - max));
			relay(card);
			card.measure(wide, free);
			ch = card.getMeasuredHeight();
		}
		return ch;
	}

	/** V and all in it are measured again (a measure with the same sizes is skipped otherwise). */
	private static void relay(View v) {
		v.forceLayout();
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) relay(((ViewGroup) v).getChildAt(i));
	}

	private int watchTok;

	/**
	 * v3.031: the page may move after the ring was placed (the window sets its own bottom room again on the next layout, and the
	 * page scrolls back). The part is looked at once more after the layout: if it moved, the ring is placed again.
	 */
	private void watchPart(final Step s, final View t, final float l, final float tp) {
		final int me = ++watchTok;
		final int[] o0 = new int[2];
		ov.getLocationInWindow(o0);
		ov.postDelayed(new Runnable() {
			public void run() {
				if (!active() || me != watchTok || steps.get(at) != s || !t.isAttachedToWindow()) return;
				int[] o = new int[2], r = new int[2];
				ov.getLocationInWindow(o);
				t.getLocationInWindow(r);
				if (Math.abs((r[0] - o[0]) - l) + Math.abs((r[1] - o[1]) - tp) > px(3)) {
					tries = 0;
					later(30);
				}
			}
		}, 220);
	}

	/** Rings the step's part (scrolled into view) and places the card, always whole on the screen and off the ring. */
	private void place() {
		if (!active()) return;
		int w = ov.getWidth(), h = ov.getHeight();
		if (w == 0 || h == 0) {
			if (tries < 20) later(50);
			return;
		}
		Step s = steps.get(at);
		float floor = this.floor > 0 && !(floorSkip != null && floorSkip.equals(s.mark)) ? this.floor : 0;
		int[] cv = covered(w, h);
		int L = cv[0] + px(12), T = Math.max(cv[1], topRoom) + px(8), R = w - cv[2] - px(12), B = h - cv[3] - px(10);
		boolean large = large(w, h, dp), two = two(w, h, dp);
		int cw = large ? px(480) : two ? Math.min(column(w, dp), R - L) : Math.min(px(560), R - L);
		if (large && fit(cw, B - T) > (B - T) * 0.4f) cw = Math.min(px(960), R - L); // up to twice as wide, so it is lower
		int ch = fit(cw, large || two ? B - T : Math.round((B - T) * 0.52f));
		// how far down the part may go: the card waits below it, on a phone upright and on a large screen
		float limit = two ? B : B - ch - px(12);
		RectF hole = null;
		zoneTrue = null;
		zoneShown = null;
		boolean moves = false; // the part is on a page that scrolls
		int[] r0 = new int[2];
		ov.getLocationInWindow(r0); // the root may have padding (the system bars): the ring is placed in the overlay's own frame
		if (floor > 0) limit = Math.min(limit, floor - r0[1] - px(6));
		RectF drawn = drv.rect(s, limit + r0[1] - px(6));
		if (drawn != null) {
			hole = new RectF(drawn);
			hole.offset(-r0[0], -r0[1]);
			hole.inset(-px(6), -px(6)); // v2.355: the ring goes around the part, not over its edges
		} else {
			View t = null;
			for (int i = 0; i < root.getChildCount() && t == null; i++) if (root.getChildAt(i) != ov && root.getChildAt(i).getVisibility() == View.VISIBLE) t = find(root.getChildAt(i), s.mark);
			if (t != null) UiKit.Strip.reveal(t);
			if (t == null || t.getWidth() == 0) {
				if (tries < 40) {
					later(50);
					return;
				}
			} else {
				ScrollView sv = scrollOf(t);
				moves = sv != null;
				if (sv != null && sv.getChildCount() > 0 && sv != padded) {
					unpad();
					padded = sv;
					View c = sv.getChildAt(0);
					padWas = c.getPaddingBottom();
					c.setPadding(c.getPaddingLeft(), c.getPaddingTop(), c.getPaddingRight(), padWas + h);
					later(40);
					return;
				}
				int[] t0 = new int[2];
				t.getLocationInWindow(t0);
				float l = t0[0] - r0[0], tp = t0[1] - r0[1];
				if (sv != null) {
					// scrolled to just under the top of its own scroll view (the header above it stays)
					int[] s0 = new int[2];
					sv.getLocationInWindow(s0);
					float svTop = s0[1] - r0[1];
					limit = Math.min(limit, svTop + sv.getHeight()); // v2.355: the page may end above the phone's bar
					int want = Math.round(tp - (svTop + px(12)));
					// v2.354: a part lower down comes up only as far as needed, so what is above it stays in sight
					if (want > 0) want = Math.min(want, Math.max(0, Math.round(tp + t.getHeight() + px(16) - limit)));
					if (tries < 6 && Math.abs(want) > px(4) && (tp < svTop + px(4) || tp + t.getHeight() + px(8) > limit) && sv.canScrollVertically(want)) {
						sv.scrollBy(0, want);
						later(60);
						return;
					}
				}
				watchPart(s, t, l, tp);
				hole = new RectF(l - px(6), tp - px(6), l + t.getWidth() + px(6), tp + t.getHeight() + px(6));
				if (sv != null) { // only what is seen of it
					int[] s0 = new int[2];
					sv.getLocationInWindow(s0);
					hole.top = Math.max(hole.top, s0[1] - r0[1] - px(2));
					hole.bottom = Math.min(hole.bottom, s0[1] - r0[1] + sv.getHeight() + px(2));
				}
			}
		}
		if (hole != null && floor > 0 && drawn == null) hole.bottom = Math.min(hole.bottom, floor - r0[1] - px(6));
		if (hole != null && !hole.intersect(cv[0] + px(2), cv[1] + px(2), w - cv[2] - px(2), h - cv[3] - px(2))) hole = null;
		zoneTrue = hole == null ? null : new RectF(hole.left + r0[0], hole.top + r0[1], hole.right + r0[0], hole.bottom + r0[1]);
		// v3.023.03: the text does not fit and the part is small: the card takes the room left, the last line is not cut
		if (hole != null && !large && !two && bodyScroll.getMeasuredHeight() < body.getMeasuredHeight()) {
			// only what is free under the part or over it: the part stays whole in its ring
			int room = Math.round(Math.max(B - hole.bottom, hole.top - T) - px(12));
			if (room > ch) ch = fit(cw, room);
		}
		float x, y;
		if (large && cw > px(480)) {
			// at the edge away from the part; under or over the part when it cannot stand beside it
			boolean left = hole != null && hole.centerX() > w / 2f;
			x = left ? L : R - cw;
			y = (T + B - ch) / 2f;
			if (hole != null && hole.left < x + cw + px(12) && hole.right > x - px(12)) {
				if (B - hole.bottom - px(12) >= ch) y = B - ch;
				else if (hole.top - px(12) - T >= ch) y = T;
				else {
					y = B - ch;
					hole.bottom = Math.min(hole.bottom, y - px(12));
				}
			}
		} else if (large) {
			// in the middle; moved off the ring: under it, over it, beside it
			x = (L + R - cw) / 2f;
			y = (T + B - ch) / 2f;
			if (hole != null && hole.top < y + ch + px(12) && hole.bottom > y - px(12) && hole.left < x + cw + px(12) && hole.right > x - px(12)) {
				if (B - hole.bottom - px(12) >= ch) y = hole.bottom + px(12);
				else if (hole.top - px(12) - T >= ch) y = hole.top - px(12) - ch;
				else if (R - hole.right - px(12) >= cw) x = hole.right + px(12);
				else if (hole.left - px(12) - L >= cw) x = hole.left - px(12) - cw;
				else {
					y = B - ch;
					if (hole.top < y - px(60)) hole.bottom = Math.min(hole.bottom, y - px(12));
				}
			}
		} else if (two) {
			// the column takes the height; at the left when the part is in the right half (pages that keep the whole width)
			boolean left = hole != null && hole.centerX() > w / 2f;
			int free = Math.round(hole == null ? cw : left ? hole.left - px(12) - L : R - hole.right - px(12));
			// over a wide part low on the screen: the card above it, the ring whole
			boolean over = hole != null && free < cw && hole.top - px(12) - T >= ch;
			if (!over && free < cw && free >= px(224)) {
				cw = free;
				ch = fit(cw, B - T);
			}
			x = left ? L : R - cw;
			y = T + Math.max(0, (B - T - ch) / 2f);
			if (over) y = Math.min(y, hole.top - px(12) - ch);
			else if (hole != null) {
				if (left) hole.left = Math.max(hole.left, x + cw + px(8));
				else hole.right = Math.min(hole.right, x - px(8));
			}
		} else {
			x = L + (R - L - cw) / 2f;
			boolean top = hole != null && hole.bottom > B - ch - px(8) && (hole.top > B - ch - px(60) || hole.top - px(12) - T >= ch);
			if (!top && !moves && hole != null) // v2.355: a part that stays where it is: the card where it hides less of it
				top = hole.bottom - Math.max(hole.top, T + ch + px(12)) > 1.2f * (Math.min(hole.bottom, B - ch - px(12)) - hole.top);
			if (hole != null) {
				// v2.355: a little lower a card, when that is all it takes to show the whole part
				float over = top ? T + ch + px(12) - hole.top : hole.bottom - (B - ch - px(12));
				if (over > 0 && over <= ch * 0.3f) {
					int all = ch;
					ch = fit(cw, (int) (ch - over));
					// the text matters more, unless the part is one small row: that one is always whole in its ring (v3.032.05), the text scrolls
					if (bodyScroll.getMeasuredHeight() < body.getMeasuredHeight() * 0.6f && hole.height() > px(80)) ch = fit(cw, all);
				}
			}
			y = top ? T : B - ch;
			if (hole != null) {
				if (top) hole.top = Math.max(hole.top, T + ch + px(12));
				else hole.bottom = Math.min(hole.bottom, y - px(12));
			}
		}
		zoneShown = hole == null ? null : new RectF(hole.left + r0[0], hole.top + r0[1], hole.right + r0[0], hole.bottom + r0[1]);
		dimView.set(hole != null && hole.width() > px(16) && hole.height() > px(16) ? hole : null, dark, accent, dp);
		if (!watchers.isEmpty()) ov.post(new Runnable() {
			public void run() {
				if (current == Tour.this) watch.placed(Tour.this);
			}
		});
		card.setLayoutParams(new FrameLayout.LayoutParams(cw, ch, Gravity.TOP | Gravity.LEFT));
		card.setTranslationX(x);
		card.setTranslationY(y);
		card.setVisibility(View.VISIBLE);
		card.setContentDescription(s.title + ". " + s.label + ". " + s.text);
		if (drawn != null || hole == null) again(s, drawn, limit + r0[1] - px(6));
	}

	/** The look at the part ringed that is waited for: an older one stops. */
	private int seen;

	/**
	 * v2.354: a page that draws itself may still have its old places right after a turn: a second look, a little later.
	 * v2.355: and on, while the step is shown: the weather that comes meanwhile moves the parts.
	 */
	private void again(final Step s, final RectF was, final float bottom) {
		final int me = ++seen;
		ov.postDelayed(new Runnable() {
			public void run() {
				if (!active() || steps.get(at) != s || me != seen) return;
				RectF now = drv.rect(s, bottom);
				if (now == null ? was != null : was == null || Math.abs(now.left - was.left) + Math.abs(now.top - was.top) + Math.abs(now.right - was.right) + Math.abs(now.bottom - was.bottom) > px(4)) {
					tries = 0;
					later(50);
				} else again(s, was, bottom);
			}
		}, 250);
	}

	private static ScrollView scrollOf(View v) {
		for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p instanceof ScrollView) return (ScrollView) p;
		return null;
	}

	/** The dimmed screen with a clear, ringed hole. */
	private static final class Dim extends View {
		private RectF hole;
		private boolean dark;
		private int ring;
		private float dp = 1;
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), clear = new Paint(Paint.ANTI_ALIAS_FLAG);

		Dim(Activity a) {
			super(a);
			clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
			setLayerType(LAYER_TYPE_HARDWARE, null);
		}

		RectF hole() {
			return hole;
		}

		void set(RectF hole, boolean dark, int ring, float dp) {
			this.hole = hole;
			this.dark = dark;
			this.ring = ring;
			this.dp = dp;
			invalidate();
		}

		@Override
		protected void onDraw(Canvas c) {
			int sc = c.saveLayer(0, 0, getWidth(), getHeight(), null);
			c.drawColor(dark ? 0xC8000000 : 0xB0101828);
			if (hole != null) {
				float r = 14 * dp;
				c.drawRoundRect(hole, r, r, clear);
			}
			c.restoreToCount(sc);
			if (hole != null) {
				float r = 14 * dp;
				p.setStyle(Paint.Style.STROKE);
				p.setStrokeWidth(3 * dp);
				p.setColor(0xFFFFFFFF);
				c.drawRoundRect(hole, r, r, p);
				p.setStrokeWidth(1.5f * dp);
				p.setColor(ring);
				RectF in = new RectF(hole);
				in.inset(2.2f * dp, 2.2f * dp);
				c.drawRoundRect(in, r - 2 * dp, r - 2 * dp, p);
			}
		}
	}
}
