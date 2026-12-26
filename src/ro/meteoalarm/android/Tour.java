package ro.meteoalarm.android;

import android.app.Activity;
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
import java.util.List;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.352 (Viorel 26.12): the tutorial. The screen is dimmed, the part being explained is ringed and a card under (or over)
 * it says what it is; Back and Next walk through the steps, X leaves. The parts are views marked with Tour.mark(view, key).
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
	private Dim dimView;
	private LinearLayout card;
	private TextView count, title, label, body, back, next;
	private ScrollView bodyScroll;
	private int at;
	private int tries;
	/** The tallest the text of the card may be (px); smaller when the card has to fit between the ring and the edge of a low screen. */
	private int bodyCap;

	Tour(Activity a, FrameLayout root, boolean dark, List<Step> steps, Driver drv) {
		this.a = a;
		this.root = root;
		this.dark = dark;
		this.steps = steps;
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

	/** Starts at step AT. */
	void start(int at) {
		end0();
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

	private void end0() {
		if (ov != null && ov.getParent() instanceof ViewGroup) ((ViewGroup) ov.getParent()).removeView(ov);
	}

	private TextView text(float sp, boolean bold, int color) {
		TextView t = new TextView(a);
		t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * fs);
		t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
		t.setTextColor(color);
		return t;
	}

	private TextView pill(String s, boolean main) {
		TextView t = text(15, true, main ? onAccent(accent) : ink);
		t.setGravity(Gravity.CENTER);
		t.setPadding(px(16), px(10), px(16), px(10));
		t.setMinHeight(px(44));
		t.setBackground(Glass.pill(main ? accent : Glass.disc(dark), main ? 0 : Glass.edge(dark), px(22), dp));
		t.setText(s);
		return t;
	}

	private void build() {
		ov = new FrameLayout(a);
		ov.setClickable(true);
		ov.setElevation(px(16)); // over the round (?) button, which is raised too
		ov.setTag(new UiKit.Turn() {
			public void turned() {
				if (ov != null) {
					tries = 0;
					ov.post(new Runnable() {
						public void run() {
							place();
						}
					});
				}
			}
		});
		dimView = new Dim(a);
		ov.addView(dimView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		card = new LinearLayout(a);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setBackground(Glass.pill(Theme.surface(dark), Glass.edge(dark), px(20), dp));
		card.setElevation(px(8));
		card.setPadding(px(16), px(10), px(12), px(14));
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
		top.addView(x, new LinearLayout.LayoutParams(px(40), px(40)));
		card.addView(top);
		title = text(19, true, ink);
		card.addView(title);
		label = text(12.5f, true, accent);
		LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		ll.topMargin = px(6);
		card.addView(label, ll);
		body = text(14.5f, false, ink);
		bodyScroll = new ScrollView(a) {
			@Override
			protected void onMeasure(int w, int h) {
				int cap = bodyCap > 0 ? bodyCap : Math.round(root.getHeight() * 0.36f);
				super.onMeasure(w, MeasureSpec.makeMeasureSpec(cap > 0 ? cap : px(200), MeasureSpec.AT_MOST));
			}
		};
		bodyScroll.addView(body);
		LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		bl.topMargin = px(4);
		bl.rightMargin = px(4);
		card.addView(bodyScroll, bl);
		LinearLayout nav = new LinearLayout(a);
		back = pill("‹ " + Tr.t("Back", "Înapoi"), false);
		next = pill(Tr.t("Next", "Înainte") + " ›", true);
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
		nav.addView(back, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		nl.leftMargin = px(10);
		nav.addView(next, nl);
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
		card.setVisibility(View.INVISIBLE);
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

	/** Rings the step's part (scrolled into view) and puts the card under it, or over it when there is no room. */
	private void place() {
		if (!active()) return;
		int w = ov.getWidth(), h = ov.getHeight();
		if (w == 0 || h == 0) {
			if (tries++ < 20) ov.postDelayed(new Runnable() {
				public void run() {
					place();
				}
			}, 50);
			return;
		}
		Step s = steps.get(at);
		View t = null;
		for (int i = 0; i < root.getChildCount() && t == null; i++) if (root.getChildAt(i) != ov) t = find(root.getChildAt(i), s.mark);
		int[] r0 = new int[2], t0 = new int[2];
		ov.getLocationInWindow(r0); // the root may have padding (the system bars): the ring is placed in the overlay's own frame
		RectF hole = null;
		if (t != null && t.getWidth() > 0) {
			t.getLocationInWindow(t0);
			float l = t0[0] - r0[0], tp = t0[1] - r0[1];
			// scrolled into view: its top at about a fifth of the height (the card needs the rest)
			ScrollView sv = scrollOf(t);
			if (sv != null) {
				// the part is scrolled to just under the top of its own scroll view (the header above it stays); the card needs the room below
				int[] s0 = new int[2];
				sv.getLocationInWindow(s0);
				float svTop = s0[1] - r0[1];
				if (tries < 3 && (tp < svTop + px(4) || tp + Math.min(t.getHeight(), h * 0.4f) > h * 0.62f)) {
					int want = Math.round(tp - (svTop + px(12)));
					if (Math.abs(want) > px(4)) {
						tries++;
						sv.scrollBy(0, want);
						ov.postDelayed(new Runnable() {
							public void run() {
								place();
							}
						}, 60);
						return;
					}
				}
			}
			hole = new RectF(l - px(6), tp - px(6), l + t.getWidth() + px(6), tp + t.getHeight() + px(6));
			hole.intersect(0, 0, w, h);
		}
		dimView.set(hole, dark, accent, dp);
		int cw = Math.min(px(420), w - px(24));
		card.setLayoutParams(new FrameLayout.LayoutParams(cw, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
		bodyCap = 0;
		card.measure(View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
		int ch = card.getMeasuredHeight();
		float y;
		if (hole == null) y = (h - ch) / 2f;
		else {
			float below = h - px(8) - (hole.bottom + px(12)), above = hole.top - px(12) - px(8);
			if (below < ch && above < ch && Math.max(below, above) >= px(190)) {
				// not enough room for the whole card: the text gets a scroll of its own, as tall as the room left
				bodyCap = Math.max(px(60), bodyScroll.getMeasuredHeight() - (ch - Math.round(Math.max(below, above))) - px(24));
				card.measure(View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
				ch = card.getMeasuredHeight();
				below = h - px(8) - (hole.bottom + px(12));
				above = hole.top - px(20);
			}
			if (below >= ch) y = hole.bottom + px(12);
			else if (above >= ch) y = hole.top - px(12) - ch;
			else if (Math.max(below, above) >= px(190)) y = below >= above ? hole.bottom + px(12) : hole.top - px(12) - ch;
			else y = h - ch - px(8);
		}
		float x = hole == null ? (w - cw) / 2f : Math.max(px(12), Math.min(w - cw - px(12), hole.centerX() - cw / 2f));
		card.setTranslationX(x);
		card.setTranslationY(Math.max(px(8), y));
		card.setVisibility(View.VISIBLE);
		card.setContentDescription(s.title + ". " + s.label + ". " + s.text);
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
