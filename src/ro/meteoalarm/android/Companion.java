package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import ro.meteoalarm.android.core.Tr;

/**
 * v3.031 (Viorel 30.12): the companion of the farmer, for Fermier 2.0 and 3.0.
 * A robot (a 64 dp drawing), over every Farmer page, that the finger can move; a touch opens a small panel that asks what the
 * farmer wants, takes him to the right window, and answers "What does it mean?", "Where does the number come from?",
 * "When was it updated?". It never writes data: only the farmer saves. The panel is always inside the screen.
 * Stopped from the panel ("Oprește ghidul") or from Settings: the book disappears until it is switched on in Settings.
 */
final class Companion {
	/** What the Farmer page lets the companion do and know. */
	interface Host {
		String screen();

		/** The tab of Statistics (2.0) or Today/Journal/Production/History (3.0). */
		int tab();

		boolean f3();

		long curParcel();

		/** The parcels, sorted, as they are shown now. */
		List<Parcels.Parcel> parcels();

		void goParcels();

		void addParcel();

		void work(int kind, Parcels.Parcel p);

		void look(Parcels.Parcel p);

		void edit(Parcels.Parcel p);

		void backup();

		/** "Ies din Modul Fermier": the app stays open. */
		void exit();

		/** The time the data of the parcel was updated ("HH:MM") or "" if unknown. */
		String updated(Parcels.Parcel p);

		boolean keys();

		/** v3.031 (landscape phone): the open panel is a band at the bottom; the page makes room for it (0 = none). */
		void room(int bottomPx);

		/** v3.031: the card and the ring of a running tutorial, in window pixels (the robot keeps off them). */
		java.util.List<RectF> zones();
	}

	static final String PREF = "companion";
	/** The robot's drawing is a 64 dp square (the size agreed with Viorel); the view is 6 dp larger on every side for its shadow. It sits on the left or the right edge, never in the middle. */
	static final int BOOK_DP = 64, PAD_DP = 6, EDGE_DP = 2, MARGIN_DP = 10;

	/** A phone held sideways (a low screen). */
	static boolean sideways(Context c) {
		android.content.res.Configuration cf = c.getResources().getConfiguration();
		return cf.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE && cf.screenHeightDp < 500;
	}

	static boolean on(Context c) {
		return Fetcher.prefs(c).getBoolean(PREF, true);
	}

	static void set(Context c, boolean v) {
		Fetcher.prefs(c).edit().putBoolean(PREF, v).apply();
		RobotButton.refreshAll();
	}

	private final Context ctx;
	private final Host host;
	private final boolean dark;
	private final float dp;
	private final Layer layer;
	private final Book book;
	private final LinearLayout panel;
	private LinearLayout foot;
	private boolean footUsed;
	private LinearLayout into;
	private int snapLine, snapNext;
	private final TextView title;
	private final LinearLayout body;
	private final ScrollView scroll;
	private boolean open;
	/** The farmer has opened a window by the companion's way: after "Salvează" it asks what else. */
	boolean waiting;
	private LinearLayout headRow;
	private TextView minBtn;
	private boolean merged;
	private final int card, ink, dim, accent, line;
	private float fx, fy;
	/** A tutorial is shown: the robot keeps off its card and ring; touched there it goes away until the next tutorial. */
	private boolean tourGone, tourNoRoom;
	/** The panel shows option buttons (not text): its window ends at a whole option, and at least three show when they fit. */
	private boolean rows;
	private Tour.Watch myWatch;
	/** v3.031 (Viorel 30.12): the speech bubble beside the robot: greeting, short hints, goodbye. One at a time, never on a card or a ring. */
	private final TextView bubble;
	private final BubbleBg bubbleBg;
	private int bubL, bubT;
	private boolean saying, byeRunning, bubbleTour, bubbleStrict;
	private Tour greeted;
	/** The guest robot shows its welcome at the start of the farmer mode. */
	private boolean welcoming;
	private final Runnable bubbleOff = new Runnable() {
		public void run() {
			hideBubble();
		}
	};

	/** The activity goes away: its robot stops watching the tutorials. */
	void release() {
		Tour.watchers.remove(myWatch);
		BY.remove(ctx);
		layer.removeCallbacks(bubbleOff);
		if (layer.getParent() instanceof ViewGroup) ((ViewGroup) layer.getParent()).removeView(layer);
	}

	/** v3.031: the robot of an activity (the Farmer pages' or the weather screens' guest), for the button beside (?). */
	private static final java.util.Map<Context, Companion> BY = new java.util.WeakHashMap<Context, Companion>();

	static Companion of(Context c) {
		return BY.get(c);
	}

	boolean touring() {
		return tourOn();
	}

	/** The robot's face (hat and head), for the button beside (?). */
	private static Bitmap face;

	static synchronized Bitmap face(Context c) {
		if (face == null) {
			Bitmap[] r = robot(c);
			if (r != null) {
				Bitmap b = r[0];
				int w = b.getWidth(), h = b.getHeight();
				face = Bitmap.createBitmap(b, Math.round(w * 0.116f), Math.round(h * 0.055f), Math.round(w * 0.772f), Math.round(h * 0.566f));
			}
		}
		return face;
	}

	Companion(Context ctx, FrameLayout parent, boolean dark, Host host) {
		this(ctx, parent, dark, host, false);
	}

	/**
	 * v3.031: a GUEST robot on the weather screens (Viorel 30.12): it shows only while a tutorial runs there, and at the welcome of the farmer
	 * mode; no panel, no hints.
	 */
	static Companion guest(final android.app.Activity a, FrameLayout parent, boolean dark) {
		return new Companion(a, parent, dark, new Host() {
			public String screen() {
				return "main";
			}

			public int tab() {
				return 0;
			}

			public boolean f3() {
				return false;
			}

			public long curParcel() {
				return 0;
			}

			public List<Parcels.Parcel> parcels() {
				return new ArrayList<Parcels.Parcel>();
			}

			public void goParcels() {
			}

			public void addParcel() {
			}

			public void work(int kind, Parcels.Parcel p) {
			}

			public void look(Parcels.Parcel p) {
			}

			public void edit(Parcels.Parcel p) {
			}

			public void backup() {
			}

			public void exit() {
			}

			public String updated(Parcels.Parcel p) {
				return "";
			}

			public boolean keys() {
				return false;
			}

			public void room(int bottomPx) {
			}

			public List<RectF> zones() {
				Tour t = Tour.current;
				return t != null && t.activity() == a && t.active() ? t.zones() : null;
			}
		}, true);
	}

	private final boolean guest;

	private FrameLayout parent;

	/** A page that clears its root and builds again puts the robot's layer back. */
	void reattach() {
		if (layer.getParent() == null && parent != null) parent.addView(layer, new FrameLayout.LayoutParams(-1, -1));
	}

	boolean dark() {
		return dark;
	}

	private Companion(Context ctx, FrameLayout parent, boolean dark, Host host, boolean guest) {
		this.guest = guest;
		this.ctx = ctx;
		BY.put(ctx, this);
		this.host = host;
		this.dark = dark;
		dp = ctx.getResources().getDisplayMetrics().density;
		card = ro.meteoalarm.android.core.Theme.card(dark);
		ink = ro.meteoalarm.android.core.Theme.ink(dark);
		dim = ro.meteoalarm.android.core.Theme.dim(dark);
		accent = ro.meteoalarm.android.core.Theme.accent(dark);
		line = ro.meteoalarm.android.core.Theme.line(dark);
		SharedPreferences sp = Fetcher.prefs(ctx);
		fx = sp.getFloat("cmpX", 1f); // the right edge, everywhere, until the farmer moves it
		fy = sp.getFloat("cmpY", 0.72f);
		layer = new Layer(ctx);
		myWatch = new Tour.Watch() {
			public void started(Tour t) {
				if (t.activity() != Companion.this.ctx) return;
				if (guest) {
					if (!on(Companion.this.ctx)) return;
					layer.setVisibility(View.VISIBLE);
					layer.bringToFront();
				}
				tourGone = false;
				tourNoRoom = false;
				if (!byeRunning) hideBubbleNow(); // a bubble of before does not stay under a new tutorial
				close(); // the robot's panel does not stay open under a tutorial's card
				dodgeSoon();
			}

			public void placed(Tour t) {
				if (t.activity() != Companion.this.ctx) return;
				if (guest && visible()) layer.bringToFront(); // above the tutorial's dark
				// a new step: the bubble of before waits out of sight until the robot has found its place off the new card (dodge)
				if (saying && !byeRunning) bubble.setVisibility(View.INVISIBLE);
				dodge(); // at once (the robot does not stay on the new card), and once more when the layout has settled
				dodgeSoon();
			}

			public void ended(Tour t) {
				if (t.activity() != Companion.this.ctx) return;
				tourGone = false;
				tourNoRoom = false;
				hideBubble();
				if (guest && !welcoming) layer.setVisibility(View.GONE);
				dodgeSoon();
			}
		};
		Tour.watchers.add(myWatch);
		layer.setClipChildren(false);
		panel = new LinearLayout(ctx) {
			// the head and the foot (Got it, Stop the guide) keep their place; only the text between them scrolls
			@Override
			protected void onMeasure(int wm, int hm) {
				int w = MeasureSpec.getSize(wm), hMode = MeasureSpec.getMode(hm), hSize = MeasureSpec.getSize(hm);
				int inner = MeasureSpec.makeMeasureSpec(Math.max(0, w - getPaddingLeft() - getPaddingRight()), MeasureSpec.EXACTLY);
				int unspec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
				View hd = getChildAt(0);
				if (hd.getVisibility() != View.GONE) hd.measure(inner, unspec);
				int used = getPaddingTop() + getPaddingBottom() + (hd.getVisibility() == View.GONE ? 0 : hd.getMeasuredHeight());
				if (foot.getVisibility() != View.GONE) {
					foot.measure(inner, unspec);
					used += foot.getMeasuredHeight();
				}
				int room = hMode == MeasureSpec.UNSPECIFIED ? 1 << 24 : Math.max(0, hSize - used);
				scroll.measure(inner, MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST));
				// the text that does not fit scrolls, but the window shows whole lines (never half a line at the edge)
				View inside = scroll.getChildAt(0);
				if (snapLine > 0 && inside != null && inside.getMeasuredHeight() > scroll.getMeasuredHeight()) {
					int lead = px(4), vh = scroll.getMeasuredHeight();
					int lines = Math.max(1, (vh - lead) / snapLine);
					int wh = lead + lines * snapLine;
					// the window ends where a whole line ends (the text's own line bottom, which counts the line spacing)
					View lastText = body.getChildAt(body.getChildCount() - 1);
					if (lastText instanceof TextView && ((TextView) lastText).getLayout() != null && lines <= ((TextView) lastText).getLineCount())
						wh = Math.max(wh, ((LinearLayout.LayoutParams) lastText.getLayoutParams()).topMargin + ((TextView) lastText).getLayout().getLineBottom(lines - 1));
					scroll.measure(inner, MeasureSpec.makeMeasureSpec(wh, MeasureSpec.EXACTLY));
				}
				// v3.031: a list of options ends at a whole option (never one cut at the edge)
				if (rows && inside != null && inside.getMeasuredHeight() > scroll.getMeasuredHeight()) {
					int vh = scroll.getMeasuredHeight(), k = 1;
					for (int i = 1; i <= body.getChildCount(); i++) if (rowsHeight(i) <= vh) k = i;
					scroll.measure(inner, MeasureSpec.makeMeasureSpec(rowsHeight(k), MeasureSpec.EXACTLY));
				}
				int total = used + scroll.getMeasuredHeight();
				setMeasuredDimension(w, hMode == MeasureSpec.EXACTLY ? hSize : hMode == MeasureSpec.AT_MOST ? Math.min(total, hSize) : total);
			}
		};
		panel.setOrientation(LinearLayout.VERTICAL);
		GradientDrawable bg = new GradientDrawable();
		bg.setColor(card);
		bg.setCornerRadius(px(16));
		bg.setStroke(Math.max(1, px(1)), line);
		panel.setBackground(bg);
		panel.setPadding(px(14), px(10), px(14), px(12));
		panel.setClipToPadding(false); // the foot's buttons are never cut at the inner edge
		panel.setElevation(px(8));
		LinearLayout head = headRow = new LinearLayout(ctx);
		head.setOrientation(LinearLayout.HORIZONTAL);
		head.setGravity(Gravity.CENTER_VERTICAL);
		title = text("", 15, ink, true);
		head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
		TextView min = minBtn = button("–", false);
		min.setContentDescription(Tr.t("Minimize", "Micșorează"));
		min.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				close();
			}
		});
		head.addView(min, new LinearLayout.LayoutParams(-2, px(48)));
		panel.addView(head);
		body = new LinearLayout(ctx);
		body.setOrientation(LinearLayout.VERTICAL);
		scroll = new ScrollView(ctx);
		scroll.addView(body);
		panel.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
		foot = new LinearLayout(ctx);
		foot.setOrientation(LinearLayout.VERTICAL);
		foot.setVisibility(View.GONE);
		panel.addView(foot, new LinearLayout.LayoutParams(-1, -2));
		panel.setVisibility(View.GONE);
		book = new Book(ctx);
		bubble = text("", 15, ink, false); // not smaller than the tutorial card (14.5)
		bubble.setLineSpacing(0, 1.1f);
		bubbleBg = new BubbleBg(card, line, ink);
		bubble.setBackground(bubbleBg);
		bubble.setElevation(px(8));
		bubble.setClickable(false); // touches go through it
		bubble.setFocusable(false);
		bubble.setVisibility(View.GONE);
		layer.addView(panel);
		layer.addView(book);
		layer.addView(bubble);
		this.parent = parent;
		parent.addView(layer, new FrameLayout.LayoutParams(-1, -1));
		layer.setVisibility(View.GONE);
	}

	// --- looks -----------------------------------------------------------------------------------

	private int px(float v) {
		return Math.round(v * dp);
	}

	/** The text of the panel at the farmer's text size. */
	private float scale() {
		return TextSize.get(ctx) * ctx.getResources().getConfiguration().fontScale;
	}

	boolean big() {
		return scale() >= 1.4f;
	}

	private TextView text(String s, float sp, int color, boolean bold) {
		TextView t = new TextView(ctx);
		t.setText(s);
		t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp * TextSize.get(ctx));
		t.setTextColor(color);
		t.setTypeface(Fonts.of(ctx, bold));
		return t;
	}

	/** A button as wide as its text (touch height 48 dp). */
	private TextView button(String s, boolean primary) {
		TextView t = text(s, 14, primary ? (dark ? 0xFF10161C : 0xFFFFFFFF) : ink, true);
		t.setGravity(Gravity.CENTER);
		t.setMinHeight(px(48));
		t.setPadding(px(12), px(6), px(12), px(6));
		GradientDrawable g = new GradientDrawable();
		g.setCornerRadius(px(12));
		if (primary) g.setColor(accent);
		else {
			g.setColor(card);
			g.setStroke(Math.max(1, px(1)), line);
		}
		t.setBackground(g);
		t.setClickable(true);
		return t;
	}

	// --- the book and the layer ------------------------------------------------------------------

	/** The robot, 64 dp whatever the text size. */
	/** The farmer's robot (the drawing Viorel chose, 30.12): body, waving arm, shadow (light page) and halo (dark page). One decode for the whole app. */
	private static Bitmap[] robot;

	private static synchronized Bitmap[] robot(Context c) {
		if (robot == null) {
			String[] n = { "body", "arm", "shadow", "halo" };
			Bitmap[] b = new Bitmap[n.length];
			try {
				for (int k = 0; k < n.length; k++) {
					java.io.InputStream in = c.getAssets().open("robot/" + n[k] + ".png");
					try {
						b[k] = android.graphics.BitmapFactory.decodeStream(in);
					} finally {
						in.close();
					}
				}
			} catch (java.io.IOException e) {
				return null;
			}
			robot = b;
		}
		return robot;
	}

	/** Where the arm turns: the shoulder, as a part of the picture. */
	private static final float ARM_X = 0.3586f, ARM_Y = 0.6266f, WAVE_DEG = 9f, WAVE_MS = 3000;

	private final class Book extends View {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
		private float dx, dy, downX, downY, wave;
		private boolean moved, down;
		private long downAt, waved;
		private android.animation.ValueAnimator waving;

		Book(Context c) {
			super(c);
			setContentDescription(Tr.t("Guide: touch to open, hold and drag to move", "Ghid: atinge ca să deschizi, ține apăsat și trage ca să muți"));
		}

		/** The robot waves for 3 seconds when it appears (not again within 10 seconds; not at all when the phone has animations off). */
		void wave() {
			wave(false);
		}

		/** FORCE: for the greeting and the goodbye (the 10 seconds between two waves do not apply). */
		void wave(boolean force) {
			if (System.getProperty("companion.nowave") != null || waving != null) return;
			long now = android.os.SystemClock.uptimeMillis();
			if (!force && waved != 0 && now - waved < 10000) return;
			if (android.provider.Settings.Global.getFloat(getContext().getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return;
			waved = now;
			waving = android.animation.ValueAnimator.ofFloat(0f, 1f);
			waving.setDuration((long) WAVE_MS);
			waving.setInterpolator(new android.view.animation.LinearInterpolator());
			waving.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
				@Override
				public void onAnimationUpdate(android.animation.ValueAnimator a) {
					float t = (Float) a.getAnimatedValue();
					wave = (float) (WAVE_DEG * Math.sin(4 * Math.PI * t) * Math.sqrt(Math.sin(Math.PI * t)));
					invalidate();
				}
			});
			waving.addListener(new android.animation.AnimatorListenerAdapter() {
				@Override
				public void onAnimationEnd(android.animation.Animator a) {
					waving = null;
					wave = 0;
					invalidate();
				}
			});
			waving.start();
		}

		@Override
		protected void onAttachedToWindow() {
			super.onAttachedToWindow();
			if (getVisibility() == VISIBLE && layer.getVisibility() == VISIBLE) wave();
		}

		@Override
		protected void onVisibilityChanged(View v, int vis) {
			super.onVisibilityChanged(v, vis);
			if (vis == VISIBLE && isAttachedToWindow() && layer.getVisibility() == VISIBLE) wave();
		}

		@Override
		protected void onDetachedFromWindow() {
			if (waving != null) waving.cancel();
			super.onDetachedFromWindow();
		}

		@Override
		protected void onDraw(Canvas c) {
			Bitmap[] r = robot(getContext());
			if (r == null) return;
			android.graphics.Rect to = new android.graphics.Rect(0, 0, getWidth(), getHeight());
			if (dark) c.drawBitmap(r[3], null, to, p);
			c.drawBitmap(r[2], null, to, p);
			c.drawBitmap(r[0], null, to, p);
			c.save();
			c.rotate(wave, ARM_X * getWidth(), ARM_Y * getHeight());
			c.drawBitmap(r[1], null, to, p);
			c.restore();
		}

		/** Let go: the robot goes to the nearer edge (left or right), never stays in the middle. */
		void snap() {
			boolean rightSide = getX() + getWidth() / 2f >= layer.getWidth() / 2f;
			animate().x(layer.sideX(rightSide)).setDuration(140).start();
		}

		@Override
		public boolean onTouchEvent(MotionEvent e) {
			switch (e.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				animate().cancel();
				down = true;
				moved = false;
				downX = e.getRawX();
				downY = e.getRawY();
				dx = getX() - downX;
				dy = getY() - downY;
				downAt = e.getEventTime();
				getParent().requestDisallowInterceptTouchEvent(true);
				return true;
			case MotionEvent.ACTION_MOVE:
				if (!down) return true;
				float slop = px(8);
				if (!moved && Math.abs(e.getRawX() - downX) < slop && Math.abs(e.getRawY() - downY) < slop) return true;
				moved = true;
				setX(layer.clampX(e.getRawX() + dx));
				setY(layer.clampY(e.getRawY() + dy));
				if (open) layer.requestLayout();
				return true;
			case MotionEvent.ACTION_UP:
				down = false;
				if (moved) {
					book.snap();
					save();
				} else if (open) close();
				else if (tourOn()) {
					// in a tutorial the robot says goodbye and gets out of the way; it is back with the next tutorial
					bye(new Runnable() {
						public void run() {
							tourGone = true;
							applyBook();
						}
					});
				} else if (!guest) openMenu();
				return true;
			case MotionEvent.ACTION_CANCEL:
				down = false;
				if (moved) {
					book.snap();
					save();
				}
				return true;
			}
			return true;
		}

		@Override
		public boolean performClick() {
			return super.performClick();
		}
	}

	/** Places the book inside the screen and the panel inside the screen, always. */
	private final class Layer extends ViewGroup {
		Layer(Context c) {
			super(c);
		}

		int bookPx() {
			return px(BOOK_DP + 2 * PAD_DP);
		}

		/** The view's x on the left edge / the right edge (the drawing sits PAD_DP inside the view). */
		int edgeL() {
			return getPaddingLeft() + px(EDGE_DP);
		}

		int edgeR() {
			return getWidth() - getPaddingRight() - px(EDGE_DP) - bookPx();
		}

		float sideX(boolean rightSide) {
			return rightSide ? edgeR() : edgeL();
		}

		int left() {
			return getPaddingLeft() + px(MARGIN_DP);
		}

		int top() {
			return getPaddingTop() + px(MARGIN_DP);
		}

		int right() {
			return getWidth() - getPaddingRight() - px(MARGIN_DP);
		}

		int bottom() {
			return getHeight() - getPaddingBottom() - px(MARGIN_DP);
		}

		float clampX(float x) {
			return Math.max(edgeL(), Math.min(x, edgeR()));
		}

		float clampY(float y) {
			return Math.max(top(), Math.min(y, bottom() - bookPx()));
		}

		@Override
		protected void onMeasure(int wm, int hm) {
			int w = MeasureSpec.getSize(wm), h = MeasureSpec.getSize(hm);
			setMeasuredDimension(w, h);
			book.measure(MeasureSpec.makeMeasureSpec(bookPx(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bookPx(), MeasureSpec.EXACTLY));
			if (panel.getVisibility() != View.VISIBLE) return;
			boolean land = w > h;
			// from the size asked, not from the laid out one: the first question comes before the first layout
			int availW = w - getPaddingLeft() - getPaddingRight() - 2 * px(MARGIN_DP), availH = h - getPaddingTop() - getPaddingBottom() - 2 * px(MARGIN_DP);
			if (band(w, h)) {
				// v3.031: a band at the bottom, left of the (?) button; the text beyond the cap scrolls, in whole lines
				int bw = Math.max(px(160), availW - px(HelpButton.SIZE + 14 + 37)), cap = Math.round(h * (scale() >= 1.8f ? 0.38f : 0.42f));
				panel.measure(MeasureSpec.makeMeasureSpec(bw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
				// never lower than the head, the foot and two whole lines of text (the text scrolls between them)
				int fixedH = panel.getPaddingTop() + panel.getPaddingBottom() + headH() + (foot.getVisibility() != View.GONE ? foot.getMeasuredHeight() : 0);
				int minH = Math.min(panel.getMeasuredHeight(), fixedH + (snapLine > 0 ? px(4) + (scale() >= 1.4f ? 1 : 2) * snapLine + px(4) : px(60)));
				int cah = Math.max(cap, minH);
				for (int k = 0; k < 3; k++) {
					panel.measure(MeasureSpec.makeMeasureSpec(bw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(cah, MeasureSpec.AT_MOST));
					int need = panel.getPaddingTop() + panel.getPaddingBottom() + headH() + (foot.getVisibility() != View.GONE ? foot.getMeasuredHeight() : 0) + scroll.getMeasuredHeight();
					if (need <= panel.getMeasuredHeight()) break;
					cah = need; // the window of whole lines needs a little more than asked: never cut the foot
				}
				return;
			}
			int pw = land ? Math.min(availW, Math.min(px(360), Math.round(availW * 0.5f))) : Math.min(availW, px(420));
			int ph = Math.round(availH * (land ? 0.92f : (big() ? 0.5f : 0.6f)));
			panel.measure(MeasureSpec.makeMeasureSpec(pw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ph, MeasureSpec.AT_MOST));
		}

		private int lastW, lastH;

		/** A phone held sideways (a low screen): the open panel is a band at the bottom and the book hides while it is open. */
		boolean band(int w, int h) {
			return w > h && h < px(500);
		}

		@Override
		protected void onLayout(boolean ch, int l, int t, int r, int b) {
			layoutMain(ch, l, t, r, b);
			if (bubble.getVisibility() == View.VISIBLE && bubble.getMeasuredWidth() > 0)
				bubble.layout(bubL, bubT, bubL + bubble.getMeasuredWidth(), bubT + bubble.getMeasuredHeight());
		}

		private void layoutMain(boolean ch, int l, int t, int r, int b) {
			int w = r - l, h = b - t, bp = bookPx();
			boolean turned = (w != lastW || h != lastH) && lastW != 0;
			boolean unplaced = book.getX() == 0 && book.getY() == 0;
			float bx = unplaced || turned ? sideX(fx >= 0.5f) : clampX(book.getX());
			float by = clampY(unplaced || turned ? top() + fy * Math.max(0, h - top() - px(MARGIN_DP) - bp) : book.getY());
			// held sideways and not moved by the farmer: the book starts in the gap of the window's top row
			if ((unplaced || turned) && band(w, h) && !Fetcher.prefs(ctx).getBoolean("cmpMoved", false)) {
				float[] hm = home();
				if (hm != null) {
					bx = hm[0];
					by = hm[1];
				}
			}
			lastW = w;
			lastH = h;
			book.layout(0, 0, bp, bp);
			book.setX(bx);
			book.setY(by);
			if (turned || unplaced) dodgeSoon();
			boolean bandOpen = band(w, h) && panel.getVisibility() == View.VISIBLE;
			bandHead(bandOpen && foot.getVisibility() != View.GONE);
			applyBook();
			if (panel.getVisibility() != View.VISIBLE) {
				applyRoom(0);
				return;
			}
			int pw = panel.getMeasuredWidth(), ph = panel.getMeasuredHeight();
			boolean land = w > h;
			if (band(w, h)) {
				int bl = left(), bb = bottom(), bt = bb - ph;
				panel.layout(bl, bt, bl + pw, bb);
				applyRoom(h - bt + px(4));
				return;
			}
			applyRoom(0);
			// the place where the panel covers least of what the farmer touches or reads (the Save button, the fields, the part the
			// hint speaks of, the labels), near the book; always inside the screen. When no place of the full size touches none of the
			// buttons, fields and named parts, the panel is made narrower and lower (its text scrolls) until one does.
			List<Obs> obs = obstacles();
			buttonObs(layer.getParent() instanceof ViewGroup ? (ViewGroup) layer.getParent() : null, obs); // (?) and the robot's button stay free to touch
			int gap = px(6), step = px(12);
			int natW = pw, natH = ph;
			int bestX = left(), bestY = top(), bestW = natW, bestH = natH;
			double best = Double.MAX_VALUE;
			float[] wf = { 1f };
			float[] hf = { 1f, 0.8f, 0.65f, 0.5f, 0.4f };
			// never lower than the head, the foot and two whole lines of text (the text scrolls between them)
			int fixedH = panel.getPaddingTop() + panel.getPaddingBottom() + headH() + (foot.getVisibility() != View.GONE ? foot.getMeasuredHeight() : 0);
			int minH = Math.min(natH, fixedH + (snapLine > 0 ? px(4) + 2 * snapLine : rows ? rowsHeight(Math.min(3, body.getChildCount())) : px(80)));
			for (float fw : wf) {
				for (float fh : hf) {
					int cw = Math.round(natW * fw), chh = Math.max(minH, Math.round(natH * fh));
					panel.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(chh, MeasureSpec.AT_MOST));
					int tw = panel.getMeasuredWidth(), th = panel.getMeasuredHeight();
					int x0 = left(), x1 = Math.max(left(), right() - tw), y0 = top(), y1 = Math.max(top(), bottom() - th);
					// less room = a small cost, so the biggest panel that touches nothing wins
					double lessRoom = ((natW * (double) natH) - tw * (double) th) / (dp * dp) * 0.5;
					for (int y = y0; ; y += step) {
						int cy = Math.min(y, y1);
						for (int x = x0; ; x += step) {
							int cx = Math.min(x, x1);
							double sc = score(obs, cx - gap, cy - gap, cx + tw + gap, cy + th + gap);
							for (Obs o : obs) if (o.w >= 300 && overlap(cx, cy, cx + tw, cy + th, o.l, o.t, o.r, o.b) > 0) sc += o.w >= 600 ? 1000000.0 : 100000.0; // the part the hint names and Save weigh most
							// the book itself: a little, so the panel does not sit on it
							sc += overlap(Math.round(bx), Math.round(by), Math.round(bx) + bp, Math.round(by) + bp, cx, cy, cx + tw, cy + th) * 20.0 / (dp * dp); // less than touching one button: the book moves away afterwards
							sc += lessRoom;
							// near the book
							sc += Math.hypot(cx + tw / 2.0 - (bx + bp / 2.0), cy + th / 2.0 - (by + bp / 2.0)) / dp * 0.05;
							if (sc < best) {
								best = sc;
								bestX = cx;
								bestY = cy;
								bestW = tw;
								bestH = th;
							}
							if (cx >= x1) break;
						}
						if (cy >= y1) break;
					}
				}
			}
			panel.measure(MeasureSpec.makeMeasureSpec(bestW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bestH, MeasureSpec.EXACTLY));
			panel.layout(bestX, bestY, bestX + bestW, bestY + bestH);
		}
	}

	// --- the speech bubble (v3.031, Viorel 30.12) -----------------------------------------------------

	/** The bubble's drawing: a rounded card with a small tail towards the robot (on its left or right edge). */
	private final class BubbleBg extends android.graphics.drawable.Drawable {
		private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
		private boolean tailRight;
		private float tailY;

		BubbleBg(int card, int line, int ink) {
			fill.setColor(card);
			edge.setColor(0xFF78AA8C);
			edge.setStyle(Paint.Style.STROKE);
			edge.setStrokeWidth(Math.max(2, px(1.2f)));
		}

		void tail(boolean right, float y) {
			tailRight = right;
			tailY = y;
			invalidateSelf();
		}

		@Override
		public void draw(Canvas c) {
			int tw = px(9);
			android.graphics.Rect b = getBounds();
			RectF r = new RectF(b.left + (tailRight ? 0 : tw), b.top, b.right - (tailRight ? tw : 0), b.bottom);
			c.drawRoundRect(r, px(12), px(12), fill);
			c.drawRoundRect(r, px(12), px(12), edge);
			float y = Math.max(r.top + px(14), Math.min(b.top + tailY, r.bottom - px(14)));
			android.graphics.Path p = new android.graphics.Path();
			float x0 = tailRight ? r.right : r.left, x1 = tailRight ? r.right + tw : r.left - tw;
			p.moveTo(x0, y - tw);
			p.lineTo(x1, y);
			p.lineTo(x0, y + tw);
			c.drawPath(p, fill);
			Paint e = new Paint(edge);
			c.drawLine(x0, y - tw, x1, y, e);
			c.drawLine(x1, y, x0, y + tw, e);
			Paint cover = new Paint(fill);
			cover.setStrokeWidth(edge.getStrokeWidth() + 2);
			c.drawLine(x0, y - tw + px(1), x0, y + tw - px(1), cover);
		}

		@Override
		public void setAlpha(int a) {
			fill.setAlpha(a);
			edge.setAlpha(a);
		}

		@Override
		public void setColorFilter(android.graphics.ColorFilter f) {
		}

		@Override
		public int getOpacity() {
			return android.graphics.PixelFormat.TRANSLUCENT;
		}

		@Override
		public boolean getPadding(android.graphics.Rect out) {
			int tw = px(9);
			out.set(px(12) + (tailRight ? 0 : tw), px(10), px(12) + (tailRight ? tw : 0), px(10));
			return true;
		}
	}

	boolean saying() {
		return saying;
	}

	/** Sets the bubble's text and puts it beside the robot where it touches nothing it must not; false when there is no such place. */
	private boolean placeBubble(String text, boolean tour) {
		if (!visible() || book.getVisibility() != View.VISIBLE || layer.getWidth() == 0) return false;
		int W = layer.getWidth(), H = layer.getHeight(), bp = layer.bookPx(), pd = px(PAD_DP), air = px(6);
		float ax = book.getX() + pd, ay = book.getY() + pd, aw = bp - 2 * pd;
		boolean leftOfRobot = ax + aw / 2f > W / 2f;
		int tailW = px(9);
		int avail = leftOfRobot ? Math.round(ax) - air - tailW - px(10) : W - Math.round(ax + aw) - air - tailW - px(10);
		// the guest robot on the weather screens, and a tip laid over the page: narrower (about 3 lines), so it covers little
		int maxW = Math.min((guest || relaxPlace) && !tour ? px(150) + (scale() >= 1.5f ? px(30) : 0) : px(230) + (scale() >= 1.5f ? px(30) : 0), avail);
		if (maxW < px(130)) return false;
		bubble.setText(text);
		bubbleBg.tail(leftOfRobot, 0);
		android.graphics.Rect pad = new android.graphics.Rect();
		bubbleBg.getPadding(pad);
		bubble.setPadding(pad.left, pad.top, pad.right, pad.bottom);
		bubble.measure(View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
		int bw = bubble.getMeasuredWidth(), bh = bubble.getMeasuredHeight();
		int x = leftOfRobot ? Math.round(ax) - air - bw : Math.round(ax + aw) + air;
		List<Obs> obs = obstacles();
		// v3.031: a tip from the button may lie over the page's text for its few seconds (Viorel 30.12), never over the buttons, Save or a tutorial's card
		if (relaxPlace) {
			List<Obs> keep = new ArrayList<Obs>();
			for (Obs o : obs) if (o.w >= 4000) keep.add(o);
			obs = keep;
			buttonObs(layer.getParent() instanceof ViewGroup ? (ViewGroup) layer.getParent() : null, obs);
		}
		if (panel.getVisibility() == View.VISIBLE && panel.getWidth() > 0) obs.add(new Obs(panel.getLeft(), panel.getTop(), panel.getRight(), panel.getBottom(), 5000));
		// the ring of the step, also the one round the robot itself (the bubble never covers it)
		if (tourOn()) {
			RectF rg = Tour.current.ring();
			if (rg != null) {
				int[] at = new int[2];
				layer.getLocationInWindow(at);
				obs.add(new Obs(Math.round(rg.left) - at[0], Math.round(rg.top) - at[1], Math.round(rg.right) - at[0], Math.round(rg.bottom) - at[1], 5000));
			}
		}
		int cy = Math.round(ay + aw / 2f), top = layer.top(), bot = layer.bottom() - bh;
		if (bot < top) return false;
		int best = Integer.MIN_VALUE;
		double bestD = Double.MAX_VALUE;
		for (int y = top; y <= bot; y += px(6)) {
			boolean ok = true;
			for (Obs o : obs) {
				boolean zone = o.w == 5000;
				// in a tutorial only the card and the ring count (the page under the dark does not); outside one the buttons, fields and Save too
				if (!(zone || (!tour && o.w >= 300))) continue;
				if (overlap(x - (zone ? air : 0), y - (zone ? air : 0), x + bw + (zone ? air : 0), y + bh + (zone ? air : 0), o.l, o.t, o.r, o.b) > 0) {
					ok = false;
					break;
				}
			}
			if (!ok) continue;
			double d = Math.abs(y + bh / 2.0 - cy);
			if (d < bestD) {
				bestD = d;
				best = y;
			}
		}
		if (best == Integer.MIN_VALUE) return false;
		bubL = x;
		bubT = best;
		bubbleBg.tail(leftOfRobot, cy - best);
		bubble.measure(View.MeasureSpec.makeMeasureSpec(bw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(bh, View.MeasureSpec.EXACTLY));
		return true;
	}

	private boolean relaxPlace;

	/** The (?) and the robot's button: a tip never covers them. */
	private void buttonObs(ViewGroup g, List<Obs> out) {
		if (g == null) return;
		int[] at = new int[2];
		layer.getLocationInWindow(at);
		for (int i = 0; i < g.getChildCount(); i++) {
			View c = g.getChildAt(i);
			if (c instanceof ViewGroup) buttonObs((ViewGroup) c, out);
			if ((c instanceof HelpButton || c instanceof RobotButton) && c.getVisibility() == View.VISIBLE && c.getWidth() > 0) {
				int[] cl = new int[2];
				c.getLocationInWindow(cl);
				int g2 = px(6);
				out.add(new Obs(cl[0] - at[0] - g2, cl[1] - at[1] - g2, cl[0] - at[0] + c.getWidth() + g2, cl[1] - at[1] + c.getHeight() + g2, 5000));
			}
		}
	}

	/** Says TEXT for MS milliseconds; WAVE: the robot waves meanwhile. False (nothing shown) when another bubble is showing or there is no place. */
	boolean say(String text, boolean tour, long ms, boolean waveToo) {
		if (saying || byeRunning && !waveToo) return false;
		bubbleTour = tour;
		if (!placeBubble(text, tour)) return false;
		saying = true;
		bubble.setAlpha(0f);
		bubble.setVisibility(View.VISIBLE);
		bubble.setContentDescription(text);
		layer.requestLayout();
		bubble.animate().alpha(1f).setDuration(150).start();
		bubble.announceForAccessibility(text);
		if (waveToo) book.wave(true);
		layer.removeCallbacks(bubbleOff);
		layer.postDelayed(bubbleOff, ms);
		return true;
	}

	/** The bubble goes at once, without the fade. */
	private void hideBubbleNow() {
		layer.removeCallbacks(bubbleOff);
		saying = false;
		bubble.animate().cancel();
		bubble.setVisibility(View.GONE);
	}

	void hideBubble() {
		layer.removeCallbacks(bubbleOff);
		if (!saying) return;
		saying = false;
		bubble.animate().cancel();
		bubble.animate().alpha(0f).setDuration(200).withEndAction(new Runnable() {
			public void run() {
				if (!saying) bubble.setVisibility(View.GONE);
			}
		}).start();
	}

	/** The goodbye: the bubble and the waving, then AFTER. A second touch meanwhile does nothing. */
	private void bye(final Runnable after) {
		if (byeRunning) return;
		byeRunning = true;
		layer.removeCallbacks(bubbleOff);
		saying = false; // a hint on screen gives way
		bubble.animate().cancel();
		bubble.setVisibility(View.GONE);
		boolean animated = System.getProperty("companion.nowave") == null && android.provider.Settings.Global.getFloat(ctx.getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f;
		long ms = animated ? 3000 : 1800;
		byeAfter = after;
		boolean shown = say(Tr.t("See you later!", "Ne revedem mai târziu!"), tourOn(), ms, true);
		// no free place for the bubble (a big card and ring): the robot still waves, without the words, then goes
		if (!shown) book.wave(true);
		layer.postDelayed(byeEnd, ms + 20);
	}

	private Runnable byeAfter;
	private final Runnable byeEnd = new Runnable() {
		public void run() {
			byeEnds(byeAfter);
		}
	};

	private void byeEnds(Runnable after) {
		layer.removeCallbacks(byeEnd);
		hideBubble();
		byeRunning = false;
		byeAfter = null;
		if (after != null) after.run();
	}

	// --- what is under the companion ----------------------------------------------------------------

	/** A thing the farmer touches or reads, in the layer's coordinates, with its weight (a field or a button counts more than a label). */
	private static final class Obs {
		final int l, t, r, b, w;

		Obs(int l, int t, int r, int b, int w) {
			this.l = l;
			this.t = t;
			this.r = r;
			this.b = b;
			this.w = w;
		}
	}

	private static long overlap(int al, int at, int ar, int ab, int bl, int bt, int br, int bb) {
		long w = Math.min(ar, br) - Math.max(al, bl), h = Math.min(ab, bb) - Math.max(at, bt);
		return w > 0 && h > 0 ? w * h : 0;
	}

	/** The overlap with what is under, in dp² times the weight. */
	private double score(List<Obs> obs, int l, int t, int r, int b) {
		double s = 0;
		for (Obs o : obs) s += overlap(l, t, r, b, o.l, o.t, o.r, o.b) * (double) o.w;
		return s / (dp * dp);
	}

	/** For the book: touching a button, a field or the open panel at all costs far more than any amount of text. */
	private double bookScore(List<Obs> obs, int l, int t, int r, int b) {
		int pd = px(PAD_DP); // the view is larger than the drawing: the drawing's square counts
		l += pd;
		t += pd;
		r -= pd;
		b -= pd;
		double s = score(obs, l, t, r, b);
		for (Obs o : obs) if (o.w >= 300 && overlap(l, t, r, b, o.l, o.t, o.r, o.b) > 0) s += 100000.0;
		return s;
	}

	List<int[]> debugObstacles() {
		List<int[]> l = new ArrayList<int[]>();
		for (Obs o : obstacles()) l.add(new int[] { o.l, o.t, o.r, o.b, o.w });
		return l;
	}

	private List<Obs> obstacles() {
		List<Obs> out = new ArrayList<Obs>();
		if (!(layer.getParent() instanceof ViewGroup)) return out;
		ViewGroup p = (ViewGroup) layer.getParent();
		int W = layer.getWidth(), H = layer.getHeight();
		for (int i = 0; i < p.getChildCount(); i++) {
			View c = p.getChildAt(i);
			if (c != layer) collect(c, 0, 0, new int[] { 0, 0, W, H }, out, false);
		}
		// a tutorial is running: the robot stays on the dark part, off its card and its ring
		java.util.List<RectF> zs = host.zones();
		if (zs != null && !zs.isEmpty()) {
			int[] at = new int[2];
			layer.getLocationInWindow(at);
			int g = px(10);
			for (RectF z : zs) out.add(new Obs(Math.round(z.left) - at[0] - g, Math.round(z.top) - at[1] - g, Math.round(z.right) - at[0] + g, Math.round(z.bottom) - at[1] + g, 5000));
		}
		// the parts the hint speaks of (the crop, the sowing date): the panel must not cover them
		if (isOpen() || panel.getVisibility() == View.VISIBLE) for (String m : hintMarks) {
			View v = Tour.find(p, m);
			if (v == null || v.getVisibility() != View.VISIBLE || v.getWidth() <= 0) continue;
			int x = 0, y = 0;
			View c = v;
			while (c != null && c != p) {
				x += c.getLeft() + Math.round(c.getTranslationX());
				y += c.getTop() + Math.round(c.getTranslationY());
				View par = c.getParent() instanceof View ? (View) c.getParent() : null;
				if (par instanceof ViewGroup && par != p) {
					x -= par.getScrollX();
					y -= par.getScrollY();
				}
				c = par;
			}
			// only the part that is on the screen above the band (the page scrolls under it)
			int vb = Math.min(y + v.getHeight(), H - roomNow), vt = Math.max(y, 0);
			if (vb > vt) out.add(new Obs(x, vt, x + v.getWidth(), vb, 600));
		}
		return out;
	}

	private void collect(View v, int ox, int oy, int[] clip, List<Obs> out, boolean inTouch) {
		if (v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.05f || v.getWidth() <= 0 || v.getHeight() <= 0) return;
		int l = ox + v.getLeft() + Math.round(v.getTranslationX()), t = oy + v.getTop() + Math.round(v.getTranslationY()), r = l + v.getWidth(), b = t + v.getHeight();
		int cl = Math.max(l, clip[0]), ct = Math.max(t, clip[1]), cr = Math.min(r, clip[2]), cb = Math.min(b, clip[3]);
		if (cr <= cl || cb <= ct) return;
		boolean own = v.isClickable() || v.hasOnClickListeners();
		boolean touch = own || inTouch;
		// a pill or a card that is a button: all of it counts (its text is inside)
		if (own && v instanceof ViewGroup && (long) (cr - cl) * (cb - ct) < (long) clip[2] * clip[3] / 6) out.add(new Obs(cl, ct, cr, cb, 300));
		// a text button: the whole button counts, not only its text (the book must not sit on its edge or on its "+")
		else if (own && v instanceof TextView && !(v instanceof EditText) && (long) (cr - cl) * (cb - ct) < (long) clip[2] * clip[3] / 6) out.add(new Obs(cl, ct, cr, cb, 300));
		if (v instanceof EditText) out.add(new Obs(cl, ct, cr, cb, 400));
		else if (v instanceof TextView) {
			TextView tv = (TextView) v;
			if (tv.getText().length() > 0) {
				int tl = l, tr = r;
				android.text.Layout lay = tv.getLayout();
				if (lay != null) {
					float mx = 0;
					for (int i = 0; i < lay.getLineCount(); i++) mx = Math.max(mx, lay.getLineWidth(i));
					int tw = Math.round(mx) + tv.getPaddingLeft() + tv.getPaddingRight();
					int g = tv.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK;
					if (g == Gravity.CENTER_HORIZONTAL) {
						tl = l + (v.getWidth() - tw) / 2;
						tr = tl + tw;
					} else if (g == Gravity.RIGHT || g == Gravity.END) {
						tl = r - tw;
					} else tr = Math.min(r, l + tw);
				}
				tl = Math.max(tl, cl);
				tr = Math.min(tr, cr);
				// Save is never covered: it weighs most
				String tx = tv.getText().toString();
				boolean save = tx.endsWith(Tr.t("Save", "Salvează")) && tx.length() < 20;
				if (tr > tl) out.add(new Obs(tl, ct, tr, cb, save ? 4000 : touch ? 400 : 12));
			}
		} else if (!(v instanceof ViewGroup) && touch) out.add(new Obs(cl, ct, cr, cb, 300));
		if (v instanceof ViewGroup) {
			ViewGroup g = (ViewGroup) v;
			int[] nc = { cl, ct, cr, cb };
			for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), l - g.getScrollX(), t - g.getScrollY(), nc, out, touch);
		}
	}

	private final Runnable dodgeRun = new Runnable() {
		public void run() {
			dodge();
		}
	};

	/** Soon, once the page under has been laid out. */
	private int roomNow;

	/** Sideways, with a hint: the title row goes away and the minimize button joins the foot row, so the band is lower. */
	private void bandHead(boolean on) {
		if (on == merged || headRow == null || minBtn == null) return;
		if (on) {
			if (foot.getChildCount() == 0 || !(foot.getChildAt(0) instanceof LinearLayout)) return;
			merged = true;
			headRow.setVisibility(View.GONE);
			if (minBtn.getParent() instanceof ViewGroup) ((ViewGroup) minBtn.getParent()).removeView(minBtn);
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, px(48));
			lp.leftMargin = px(12);
			((LinearLayout) foot.getChildAt(0)).addView(minBtn, lp);
		} else {
			merged = false;
			headRow.setVisibility(View.VISIBLE);
			if (minBtn.getParent() instanceof ViewGroup) ((ViewGroup) minBtn.getParent()).removeView(minBtn);
			headRow.addView(minBtn, new LinearLayout.LayoutParams(-2, px(48)));
		}
	}

	private int headH() {
		return headRow == null || headRow.getVisibility() == View.GONE ? 0 : headRow.getMeasuredHeight();
	}

	/** The page above the band: the host shrinks its pages by the height of the band (0 when there is no band). */
	private void applyRoom(final int bottom) {
		if (bottom == roomNow) return;
		roomNow = bottom;
		layer.post(new Runnable() {
			public void run() {
				host.room(roomNow);
				// after the page has been laid out smaller, so that the scrolling counts the new height
				if (roomNow > 0) {
					final android.view.ViewTreeObserver vo = layer.getViewTreeObserver();
					vo.addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
						public void onGlobalLayout() {
							if (layer.getViewTreeObserver().isAlive()) layer.getViewTreeObserver().removeOnGlobalLayoutListener(this);
							reveal();
						}
					});
				}
			}
		});
	}

	/** The page above the band scrolls so that the part the hint names last (the sowing date) is whole above the band; the first stays in view when both fit. */
	private void reveal() {
		if (!(layer.getParent() instanceof ViewGroup) || hintMarks.length == 0) return;
		ViewGroup p = (ViewGroup) layer.getParent();
		View last = Tour.find(p, hintMarks[hintMarks.length - 1]), first = Tour.find(p, hintMarks[0]);
		if (last == null || !last.isShown() || last.getWidth() <= 0) return;
		View q = (View) last.getParent();
		while (q != null && !(q instanceof android.widget.ScrollView)) q = q.getParent() instanceof View ? (View) q.getParent() : null;
		if (q == null) return;
		int[] sl = new int[2], ll = new int[2], fl = new int[2];
		q.getLocationOnScreen(sl);
		last.getLocationOnScreen(ll);
		int svTop = sl[1], svBottom = sl[1] + q.getHeight(), over = ll[1] + last.getHeight() + px(6) - svBottom;
		if (over > 0) {
			int dy = over;
			// when the first part and the last both fit, keep the first in view too (scroll no further than its top)
			if (first != null && first != last && first.isShown()) {
				first.getLocationOnScreen(fl);
				int room = fl[1] - px(4) - svTop;
				if (ll[1] + last.getHeight() + px(6) - fl[1] + px(4) <= q.getHeight()) dy = Math.min(dy, Math.max(0, room));
			}
			q.scrollBy(0, dy);
		}
	}

	/**
	 * The robot's own place on a phone held sideways, until the farmer moves it: always on an edge. Fermier 2.0: the left edge, in the middle of
	 * its height (the window's side margins are free there); Fermier 3.0: the right edge above the (?).
	 */
	private float[] home() {
		int bp = layer.bookPx();
		// Fermier 3.0: the right edge, above the (?) (the sheet's top row has no free gap); Fermier 2.0: the left edge, in the middle of its height (the window's side margins are free there)
		if (host.f3()) return new float[] { layer.sideX(true), layer.clampY(layer.bottom() - bp - px(HelpButton.SIZE + 12)) };
		return new float[] { layer.sideX(true), layer.clampY((layer.top() + layer.bottom() - bp) / 2f) };
	}

	/** A tutorial of this activity is shown now. */
	private boolean tourOn() {
		Tour t = Tour.current;
		return t != null && t.activity() == ctx && t.active();
	}

	/** The robot's visibility: away while the band is open, after a touch in a tutorial, or when a tutorial step leaves it no free place. */
	private void applyBook() {
		int w = layer.getWidth(), h = layer.getHeight();
		boolean bandOpen = layer.band(w, h) && panel.getVisibility() == View.VISIBLE;
		book.setVisibility(bandOpen || (tourOn() && (tourGone || tourNoRoom)) ? View.INVISIBLE : View.VISIBLE);
	}

	void dodgeSoon() {
		layer.removeCallbacks(dodgeRun);
		layer.postDelayed(dodgeRun, 160);
	}

	/**
	 * The book goes to the side of the buttons, fields and labels of the window (it does not stay on them): its place is the one the farmer
	 * chose when that is free, else the nearest free one. The farmer's own place is not changed.
	 */
	void dodge() {
		if (!visible() || layer.getWidth() == 0) return;
		int bp = layer.bookPx(), w = layer.getWidth(), h = layer.getHeight();
		List<Obs> obs = obstacles();
		// with the panel open, the book keeps out of the panel too
		if (panel.getVisibility() == View.VISIBLE && panel.getWidth() > 0) obs.add(new Obs(panel.getLeft(), panel.getTop(), panel.getRight(), panel.getBottom(), 5000));
		float sx = layer.sideX(fx >= 0.5f), sy = layer.clampY(layer.top() + fy * Math.max(0, h - layer.top() - px(MARGIN_DP) - bp));
		boolean homed = false;
		// v3.031: held sideways and not moved by the farmer yet: the book starts in the gap of the top row
		if (layer.band(w, h) && !Fetcher.prefs(ctx).getBoolean("cmpMoved", false)) {
			float[] hm = home();
			if (hm != null) {
				sx = hm[0];
				sy = hm[1];
				homed = true;
			}
		}
		double now = bookScore(obs, Math.round(sx), Math.round(sy), Math.round(sx) + bp, Math.round(sy) + bp);
		// the place in the top row stays unless it touches a button or a field (a little plain text under the book does not move it)
		if (homed) {
			boolean heavy = false;
			int air = px(12);
			for (Obs o : obs) if (o.w >= 300 && overlap(Math.round(sx) - air, Math.round(sy) - air, Math.round(sx) + bp + air, Math.round(sy) + bp + air, o.l, o.t, o.r, o.b) > 0) heavy = true;
			if (!heavy) now = 0;
		}
		float bx = sx, by = sy;
		if (now > 0) {
			double best = now;
			int step = px(8);
			// only the two edges: the robot is never in the middle
			for (int y = layer.top(); y <= layer.bottom() - bp; y += step)
				for (int x : new int[] { Math.round(layer.edgeL()), Math.round(layer.edgeR()) }) {
					double sc = bookScore(obs, x, y, x + bp, y + bp) + Math.hypot(x - sx, y - sy) / dp * 0.0005;
					if (sc < best) {
						best = sc;
						bx = x;
						by = y;
					}
				}
		}
		boolean movedNow = Math.abs(book.getX() - bx) > 1 || Math.abs(book.getY() - by) > 1;
		book.setX(bx);
		book.setY(by);
		// the step that explains the robot: its ring follows it where it stands (the card has been placed already)
		if (movedNow && tourOn() && "book".equals(Tour.current.stepMark())) Tour.current.again();
		// a tutorial step that leaves no free place at an edge off the card and the ring: no robot at that step
		boolean aboutBook = tourOn() && "book".equals(Tour.current.stepMark());
		// (the page's own buttons under the dark do not count: only the card and the ring are places the robot must never touch)
		boolean noRoom = false;
		if (tourOn() && !aboutBook) {
			int pd = px(PAD_DP);
			for (Obs o : obs)
				if (o.w == 5000 && overlap(Math.round(bx) + pd, Math.round(by) + pd, Math.round(bx) + bp - pd, Math.round(by) + bp - pd, o.l, o.t, o.r, o.b) > 0) noRoom = true;
		}
		if (noRoom != tourNoRoom) {
			tourNoRoom = noRoom;
			applyBook();
		}
		if (panel.getVisibility() == View.VISIBLE) layer.requestLayout();
		else if (saying) {
			// the robot moved (a rotation, the next step): the bubble follows or goes
			if (!placeBubble(bubble.getText().toString(), bubbleTour)) hideBubbleNow();
			else {
				bubble.setVisibility(View.VISIBLE);
				layer.requestLayout();
			}
		}
		greetNow();
	}

	/** The greeting of a tutorial: at the first step where the robot has room (once for each tutorial). */
	private void greetNow() {
		Tour t = Tour.current;
		if (!tourOn() || tourNoRoom || tourGone || byeRunning || saying || isOpen() || book.getVisibility() != View.VISIBLE || greeted == t) return;
		if (say(Tr.t("Hi! The tutorial shows you what you can do.", "Bună! Tutorialul îți arată ce poți face."), true, 4500, true)) greeted = t;
	}

	/**
	 * The welcome when the farmer mode starts (the guest robot on the weather screen): the robot appears, waves, says the good wish, and
	 * after a few seconds goes away. Not in a tutorial, not when the guide is off, never two bubbles at once.
	 */
	void welcome() {
		if (!guest || !on(ctx) || tourOn() || welcoming || saying) return;
		welcoming = true;
		layer.setVisibility(View.VISIBLE);
		layer.bringToFront();
		book.setVisibility(View.VISIBLE);
		layer.postDelayed(new Runnable() {
			public void run() {
				dodge();
				String wish = Tr.t("Welcome! Good luck with the harvest!", "Bine ai venit! Mult succes cu recolta!");
				// the first appearance must be seen: where buttons leave no place, the wish may lie over the page (never over a tutorial card)
				boolean ok = say(wish, false, 4500, true) || say(wish, true, 4500, true);
				layer.postDelayed(new Runnable() {
					public void run() {
						welcoming = false;
						hideBubble();
						if (!tourOn()) layer.setVisibility(View.GONE);
					}
				}, ok ? 5600 : 600);
			}
		}, 300);
	}

	/** Where the tips go round, for each place; each call of the button says the next one. */
	private int tipNo;

	/** v3.031 (Viorel 30.12): the short tips of the robot button: the first one always the same, then those of the place. */
	private String nextTip() {
		String sc = host.screen();
		java.util.ArrayList<String> l = new java.util.ArrayList<String>();
		l.add(Tr.t("Don't know what to do? Touch (?)", "Nu știi ce să faci? Apasă (?)"));
		if ("main".equals(sc)) {
			l.add(Tr.t("Touch (?) to find out what you can do here.", "Atinge (?) ca să afli ce poți face aici."));
			l.add(Tr.t("You can turn the guide off in Settings › Guide for the farmer.", "Poți opri ghidul din Setări › Ghid pentru fermier."));
		} else if ("farm3".equals(sc) && host.tab() == 0) {
			l.add(Tr.t("Touch \"%1\" to add a work.", "Atinge „%1” ca să adaugi o lucrare.").replace("%1", Tr.t("Note", "Notează")));
		} else if ("stats".equals(sc) && !host.f3()) {
			l.add(Tr.t("Touch a tab to see another part.", "Atinge o filă ca să vezi altă parte."));
		} else if ("plist".equals(sc) || "list".equals(sc)) {
			l.add(Tr.t("Touch a parcel to open it.", "Atinge o parcelă ca s-o deschizi."));
			l.add(Tr.t("Choose \"Note a work\" to add a work.", "Alege „Notez o lucrare” ca să adaugi o lucrare."));
		}
		if (hintMarks.length > 0) l.add(Tr.t("Touch a lit field to fill it in.", "Atinge un câmp luminat ca să-l completezi."));
		return l.get(tipNo++ % l.size());
	}

	/**
	 * v3.031 (Viorel 30.12, the button beside (?)): the robot comes to the front, waves and says a short tip for 4-5 seconds. The guest robot
	 * (the weather screens) shows for the while and goes away again. A small phone on its side with a very large text has no room for a
	 * bubble: the robot only waves.
	 */
	void summon() {
		if (!on(ctx) || tourOn() || saying || byeRunning || welcoming) return;
		final String tip = nextTip();
		final boolean noBubble = layer.getWidth() > layer.getHeight() && layer.getHeight() < px(420) && scale() >= 1.8f;
		welcoming = guest;
		layer.setVisibility(View.VISIBLE);
		layer.bringToFront();
		book.setVisibility(View.VISIBLE);
		layer.postDelayed(new Runnable() {
			public void run() {
				dodge();
						boolean ok = !noBubble && say(tip, false, 4500, true);
				if (!ok && !noBubble) {
					relaxPlace = true;
					try {
						ok = say(tip, false, 4500, true);
					} finally {
						relaxPlace = false;
					}
				}
				if (!ok) book.wave(true);
				if (guest) layer.postDelayed(new Runnable() {
					public void run() {
						welcoming = false;
						hideBubble();
						if (!tourOn()) layer.setVisibility(View.GONE);
					}
				}, ok ? 5600 : 3400);
			}
		}, 300);
	}

	/** The pages' bars and the keyboard: the layer follows the root's padding. */
	void pad(int l, int t, int r, int b) {
		if (layer.getPaddingLeft() == l && layer.getPaddingTop() == t && layer.getPaddingRight() == r && layer.getPaddingBottom() == b) return; // nothing new: no layout pass
		layer.setPadding(l, t, r, b);
		layer.requestLayout();
	}

	private void save() {
		float h = layer.getHeight() - layer.top() - px(MARGIN_DP) - layer.bookPx();
		fx = book.getX() + layer.bookPx() / 2f >= layer.getWidth() / 2f ? 1f : 0f;
		if (h > 0) fy = Math.max(0f, Math.min(1f, (book.getY() - layer.top()) / h));
		Fetcher.prefs(ctx).edit().putFloat("cmpX", fx).putFloat("cmpY", fy).putBoolean("cmpMoved", true).apply();
	}

	// --- life ------------------------------------------------------------------------------------

	/** The book is shown on the farmer's pages when the guide is on. */
	void sync(boolean pageOk) {
		if (byeRunning) return; // the goodbye is on its way: it ends by itself
		boolean show = pageOk && on(ctx);
		layer.setVisibility(show ? View.VISIBLE : View.GONE);
		if (!show) applyRoom(0);
		if (!show) {
			open = false;
			panel.setVisibility(View.GONE);
		} else {
			if (host.keys() && open) close();
			dodgeSoon();
			String sc = host.screen();
			if ("farm3".equals(sc) && host.tab() == 0)
				hintOnce("today", Tr.t("Touch \"%1\" to add a work.", "Atinge „%1” ca să adaugi o lucrare.").replace("%1", Tr.t("Note", "Notează")), 1100);
			else if ("stats".equals(sc) && !host.f3()) hintOnce("stats", Tr.t("Touch a tab to see another part.", "Atinge o filă ca să vezi altă parte."), 1100);
		}
	}

	/** A short hint, once for each place, never in a tutorial, never over the panel or another bubble (Viorel 30.12). */
	private void hintOnce(final String id, final String text, long delay) {
		if (guest) return;
		if (Fetcher.prefs(ctx).getBoolean("cmpHint_" + id, false)) return;
		layer.postDelayed(new Runnable() {
			public void run() {
				if (!visible() || tourOn() || isOpen() || saying || byeRunning || book.getVisibility() != View.VISIBLE) return;
				if (say(text, false, 4500, false)) Fetcher.prefs(ctx).edit().putBoolean("cmpHint_" + id, true).apply();
			}
		}, delay);
	}

	/** For the tests and the first start: the book at the place FX, FY (0..1 of the free space). */
	void place(float x, float y) {
		fx = x >= 0.5f ? 1f : 0f;
		fy = y;
		book.setX(0);
		book.setY(0);
		layer.requestLayout();
	}

	/** The book in window pixels, for the tutorial's ring. */
	android.graphics.RectF bookRect() {
		int[] at = new int[2];
		book.getLocationInWindow(at);
		return new android.graphics.RectF(at[0], at[1], at[0] + book.getWidth(), at[1] + book.getHeight());
	}

	boolean visible() {
		return layer.getVisibility() == View.VISIBLE;
	}

	boolean isOpen() {
		return open && panel.getVisibility() == View.VISIBLE;
	}

	/** Back closes the panel first. */
	boolean back() {
		if (!isOpen()) return false;
		close();
		return true;
	}

	void close() {
		open = false;
		panel.setVisibility(View.GONE);
		layer.requestLayout();
		dodgeSoon();
	}

	/** The height of the first K options of the panel's list, with their margins (they are measured already). */
	private int rowsHeight(int k) {
		int h = body.getPaddingTop() + px(4);
		for (int i = 0; i < k && i < body.getChildCount(); i++) {
			View c = body.getChildAt(i);
			LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) c.getLayoutParams();
			h += lp.topMargin + c.getMeasuredHeight() + lp.bottomMargin;
		}
		return h;
	}

	private void show(String head) {
		if (!byeRunning) hideBubbleNow(); // v3.031: a hint of the window before does not stay over the options of the panel
		bandHead(false);
		title.setText(head);
		open = true;
		foot.setVisibility(footUsed ? View.VISIBLE : View.GONE);
		footUsed = false;
		snapLine = snapNext;
		snapNext = 0;
		rows = snapLine == 0 && body.getChildCount() > 1;
		for (int i = 0; rows && i < body.getChildCount(); i++) if (!body.getChildAt(i).hasOnClickListeners()) rows = false;
		panel.setVisibility(View.VISIBLE);
		scroll.scrollTo(0, 0);
		layer.requestLayout();
	}

	// --- what the panel says ---------------------------------------------------------------------

	private Parcels.Parcel cur() {
		return Parcels.get(ctx, host.curParcel());
	}

	private void option(String label, final Runnable r) {
		TextView b = button(label, false);
		b.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				r.run();
			}
		});
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
		lp.topMargin = px(6);
		if (into != null) lp.bottomMargin = px(4); // the foot row is a little lower than its button, so the button's edge is never cut
		(into != null ? into : body).addView(b, lp);
	}

	private void note(String s) {
		TextView t = text(s, 14, ink, false);
		t.setLineSpacing(0, 1.1f);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
		lp.topMargin = px(4);
		body.addView(t, lp);
	}

	/**
	 * What the window is for. Held sideways at the largest text the band is short: the first sentence and "more ›" (v3.031, the drawing Viorel
	 * accepted 30.12); touching it shows the whole text.
	 */
	private void noteHint(final String hint) {
		int cut = hint.indexOf(". ");
		if (!Companion.sideways(ctx) || scale() < 1.8f || cut < 0) {
			note(hint);
			return;
		}
		final String first = hint.substring(0, cut + 1), more = Tr.t("more ›", "mai mult ›");
		final TextView t = text("", 14, ink, false);
		t.setLineSpacing(0, 1.1f);
		android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(first + " ");
		int from = sb.length();
		sb.append(more);
		sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), from, sb.length(), 0);
		sb.setSpan(new android.text.style.ClickableSpan() {
			@Override
			public void onClick(View v) {
				t.setText(hint);
				snapNext = t.getLineHeight();
				snapLine = snapNext;
				layer.requestLayout();
			}

			@Override
			public void updateDrawState(android.text.TextPaint ds) {
				ds.setUnderlineText(false);
				ds.setColor(ink);
			}
		}, from, sb.length(), 0);
		t.setText(sb);
		t.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
		lp.topMargin = px(4);
		body.addView(t, lp);
	}

	private void stopOption() {
		TextView t = text(Tr.t("Stop the guide", "Oprește ghidul"), 13, dim, true);
		t.setMinHeight(px(48));
		t.setGravity(Gravity.CENTER_VERTICAL);
		t.setClickable(true);
		t.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				waiting = false;
				close();
				applyRoom(0);
				applyBook(); // the robot comes back at once (a band over the page hid it) to say goodbye
				dodge();
				bye(new Runnable() {
					public void run() {
						set(ctx, false); // the guide is off only after the goodbye (a page change meanwhile must not take the robot away)
						layer.setVisibility(View.GONE);
					}
				});
				Log.i(ctx, "GHID", "oprit de fermier (se repornește din Setări)");
			}
		});
		LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(into != null ? 0 : -2, -2, into != null ? 1f : 0f);
		if (into != null) slp.leftMargin = px(12);
		(into != null ? into : body).addView(t, slp);
	}

	/** "Ce vrei să faci acum?": the choices, from what exists in the app now. */
	void ask(String head) {
		body.removeAllViews();
		List<Parcels.Parcel> all = host.parcels();
		boolean f3 = host.f3();
		if (all.isEmpty()) {
			option(Tr.t("Add a parcel", "Adaug o parcelă"), new Runnable() {
				public void run() {
					close();
					host.addParcel();
				}
			});
		} else {
			option(Tr.t("Note a work", "Notez o lucrare"), new Runnable() {
				public void run() {
					workList();
				}
			});
			option(Tr.t("Add a parcel", "Adaug o parcelă"), new Runnable() {
				public void run() {
					close();
					host.addParcel();
				}
			});
			boolean noCrop = false;
			for (Parcels.Parcel p : all) if (cropOf(p) == null) noCrop = true;
			if (noCrop) option(Tr.t("Choose a crop", "Aleg cultura"), new Runnable() {
				public void run() {
					pickParcel(false, new ParcelPick() {
						public void pick(Parcels.Parcel p) {
							close();
							waiting = true;
							host.edit(p);
							fieldsHint(CompanionText.what("pedit", 0, null, false), "crop", "sowdate");
						}
					});
				}
			});
			option(f3 ? Tr.t("Look at \"Today\"", "Mă uit la „Azi”") : Tr.t("Look at the Statistics", "Mă uit la Statistici"), new Runnable() {
				public void run() {
					pickParcel(true, new ParcelPick() {
						public void pick(Parcels.Parcel p) {
							close();
							host.look(p);
						}
					});
				}
			});
		}
		option(Tr.t("Copy and export", "Copie și export"), new Runnable() {
			public void run() {
				close();
				host.backup();
			}
		});
		option(Tr.t("Exit Farmer mode", "Ies din Modul Fermier"), new Runnable() {
			public void run() {
				close();
				host.exit();
			}
		});
		stopOption();
		show(head);
	}

	private void workList() {
		body.removeAllViews();
		int[] kinds = host.f3() ? new int[] { CompanionText.SPRAY, CompanionText.SOW, CompanionText.HARVEST, CompanionText.IRRIG, CompanionText.MEAS, CompanionText.OBS, CompanionText.NOTE }
				: new int[] { CompanionText.SOW, CompanionText.HARVEST, CompanionText.IRRIG, CompanionText.MEAS, CompanionText.TREAT, CompanionText.NOTE };
		for (final int k : kinds) option(CompanionText.workName(k), new Runnable() {
			public void run() {
				pickParcel(false, new ParcelPick() {
					public void pick(Parcels.Parcel p) {
						close();
						waiting = true;
						host.work(k, p);
						if (k == CompanionText.SOW && !host.f3()) fieldsHint(CompanionText.hint(k, false), "crop", "sowdate");
						else fieldsHint(CompanionText.hint(k, host.f3()));
					}
				});
			}
		});
		option(Tr.t("Back", "Înapoi"), new Runnable() {
			public void run() {
				ask(Tr.t("What do you want to do now?", "Ce vrei să faci acum?"));
			}
		});
		stopOption();
		show(Tr.t("Which work?", "Ce lucrare?"));
	}

	private interface ParcelPick {
		void pick(Parcels.Parcel p);
	}

	/** One parcel: no question when there is only one; else the names. */
	private void pickParcel(boolean any, final ParcelPick done) {
		List<Parcels.Parcel> all = host.parcels();
		if (all.size() == 1) {
			done.pick(all.get(0));
			return;
		}
		body.removeAllViews();
		for (final Parcels.Parcel p : all) option(p.name, new Runnable() {
			public void run() {
				done.pick(p);
			}
		});
		option(Tr.t("Back", "Înapoi"), new Runnable() {
			public void run() {
				ask(Tr.t("What do you want to do now?", "Ce vrei să faci acum?"));
			}
		});
		stopOption();
		show(Tr.t("Which parcel?", "Pe ce parcelă?"));
	}

	/** The window is open: what it is for; then the panel folds into the book while the farmer writes. */
	private void fieldsHint(String hint, final String... marks) {
		hintMarks = marks;
		body.removeAllViews();
		if (marks.length == 0) hintMarks = new String[0];
		noteHint(hint);
		snapNext = ((TextView) body.getChildAt(body.getChildCount() - 1)).getLineHeight();
		foot.removeAllViews();
		footUsed = true;
		// Got it and Stop the guide on one row, always in view (the text above scrolls); on a narrow panel the second wraps
		LinearLayout row = new LinearLayout(ctx);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		foot.addView(row, new LinearLayout.LayoutParams(-1, -2));
		into = row;
		option(Tr.t("Got it", "Am înțeles"), new Runnable() {
			public void run() {
				boolean lit = hintMarks.length > 0;
				close();
				if (lit) hintOnce("fields", Tr.t("Touch a lit field to fill it in.", "Atinge un câmp luminat ca să-l completezi."), 900);
			}
		});
		stopOption();
		into = null;
		show(Tr.t("In this window", "În această fereastră"));
		layer.postDelayed(new Runnable() {
			public void run() {
				outline();
			}
		}, 350);
	}

	private String[] hintMarks = new String[0];

	/** The parts of the page named by the Tour's marks: the page scrolls to the first, each gets the thick outline. */
	private void highlight(String[] marks) {
		if (!(layer.getParent() instanceof View)) return;
		View first = null;
		for (String m : marks) {
			View v = Tour.find((View) layer.getParent(), m);
			if (v == null || android.os.Build.VERSION.SDK_INT < 23) continue;
			v.setForeground(frame(true));
			if (first == null) first = v;
		}
		if (first == null) return;
		int top = 0;
		View c = first;
		ScrollView sv = null;
		while (c.getParent() instanceof View) {
			top += c.getTop();
			c = (View) c.getParent();
			if (c instanceof ScrollView) {
				sv = (ScrollView) c;
				break;
			}
		}
		if (sv != null) {
			// the top of the first part, in the scrolled content, a little under the top of the window
			final ScrollView s = sv;
			final int y = Math.max(0, top - px(16));
			s.post(new Runnable() {
				public void run() {
					s.scrollTo(0, y);
				}
			});
		}
	}

	/** The fields that can be filled get a thin outline, the one touched a thick one; the screen is not darkened. */
	void outline() {
		if (hintMarks.length > 0) {
			highlight(hintMarks);
			dodge();
			// the band is open: the page, scrolled to the first part, goes on to the last one if both do not fit above the band
			if (roomNow > 0) layer.postDelayed(new Runnable() {
				public void run() {
					reveal();
				}
			}, 120);
			return;
		}
		View top = layer.getParent() instanceof ViewGroup ? (View) layer.getParent() : null;
		if (top != null) outline(top);
		dodge();
	}

	private void outline(View v) {
		if (v == layer) return;
		if (v instanceof EditText && v.getVisibility() == View.VISIBLE && android.os.Build.VERSION.SDK_INT >= 23) {
			final EditText e = (EditText) v;
			e.setForeground(frame(e.hasFocus()));
			// v3.031: the frame is drawn over the edge of the field: the text keeps clear of it (the first letter was cut)
			e.setPadding(Math.max(e.getPaddingLeft(), px(8)), Math.max(e.getPaddingTop(), px(4)), Math.max(e.getPaddingRight(), px(8)), Math.max(e.getPaddingBottom(), px(4)));
			e.setOnFocusChangeListener(new View.OnFocusChangeListener() {
				public void onFocusChange(View x, boolean f) {
					e.setForeground(frame(f));
					if (f && isOpen()) close();
				}
			});
		}
		if (v instanceof ViewGroup) {
			ViewGroup g = (ViewGroup) v;
			for (int i = 0; i < g.getChildCount(); i++) outline(g.getChildAt(i));
		}
	}

	private GradientDrawable frame(boolean focus) {
		GradientDrawable g = new GradientDrawable();
		g.setColor(0);
		g.setCornerRadius(px(6));
		g.setStroke(px(focus ? 3 : 1.5f), focus ? 0xFFF5B800 : accent);
		return g;
	}

	/** The question on entering the Parcels: "What else?" after a record saved in a window that went back to the list. */
	String entryHead() {
		String h = waiting ? Tr.t("What else do you want?", "Ce mai dorești?") : Tr.t("What do you want to do now?", "Ce vrei să faci acum?");
		waiting = false;
		return h;
	}

	/** A record was saved (by the farmer): what else. */
	void saved() {
		if (!waiting || !on(ctx)) return;
		waiting = false;
		layer.postDelayed(new Runnable() {
			public void run() {
				if (visible()) ask(Tr.t("What else do you want?", "Ce mai dorești?"));
			}
		}, 250);
	}

	/** A touch on the book with the panel closed: the questions for this screen. */
	void openMenu() {
		body.removeAllViews();
		final String screen = host.screen();
		final Parcels.Parcel p = cur();
		option(Tr.t("What does it mean?", "Ce înseamnă?"), new Runnable() {
			public void run() {
				answer(Tr.t("What does it mean?", "Ce înseamnă?"), CompanionText.what(screen, host.tab(), p == null ? null : cropOf(p), p != null && sown(p)));
			}
		});
		option(Tr.t("Where does the number come from?", "De unde vine cifra?"), new Runnable() {
			public void run() {
				answer(Tr.t("Where does the number come from?", "De unde vine cifra?"), CompanionText.source(screen));
			}
		});
		option(Tr.t("When was it updated?", "Când s-a actualizat?"), new Runnable() {
			public void run() {
				String t = p == null ? "" : host.updated(p);
				answer(Tr.t("When was it updated?", "Când s-a actualizat?"), t.length() == 0 ? CompanionText.noTime() : CompanionText.updated(t));
			}
		});
		option(Tr.t("Take me to…", "Du-mă la…"), new Runnable() {
			public void run() {
				goTo();
			}
		});
		option(Tr.t("What do I want to do?", "Ce vreau să fac?"), new Runnable() {
			public void run() {
				ask(Tr.t("What do you want to do now?", "Ce vrei să faci acum?"));
			}
		});
		stopOption();
		show(Tr.t("How can I help?", "Cu ce te ajut?"));
	}

	private void answer(String head, String text) {
		body.removeAllViews();
		note(text);
		option(big() ? Tr.t("Other questions", "Alte întrebări") : Tr.t("Back", "Înapoi"), new Runnable() {
			public void run() {
				openMenu();
			}
		});
		stopOption();
		show(head);
	}

	private void goTo() {
		body.removeAllViews();
		option(Tr.t("The parcels", "Parcelele"), new Runnable() {
			public void run() {
				close();
				host.goParcels();
			}
		});
		final Parcels.Parcel p = cur();
		if (p != null) {
			option(host.f3() ? Tr.t("\"Today\" of this parcel", "„Azi” al parcelei") : Tr.t("Statistics of this parcel", "Statisticile parcelei"), new Runnable() {
				public void run() {
					close();
					host.look(p);
				}
			});
			option(Tr.t("Edit this parcel", "Editez parcela"), new Runnable() {
				public void run() {
					close();
					host.edit(p);
				}
			});
		}
		option(Tr.t("Back", "Înapoi"), new Runnable() {
			public void run() {
				openMenu();
			}
		});
		stopOption();
		show(Tr.t("Take me to…", "Du-mă la…"));
	}

	// --- the crop of a parcel, read from the same place as the pages ------------------------------

	private ro.meteoalarm.android.core.Agro.Crop cropOf(Parcels.Parcel p) {
		ro.meteoalarm.android.core.Crops.State st = CropStore.state(ctx, p);
		for (int j = 0; j < st.subs.size(); j++) if (st.subs.get(j).crop() != null) return st.subs.get(j).crop();
		return null;
	}

	private boolean sown(Parcels.Parcel p) {
		ro.meteoalarm.android.core.Crops.State st = CropStore.state(ctx, p);
		for (int j = 0; j < st.subs.size(); j++) if (st.subs.get(j).crop() != null && st.subs.get(j).sow.length() == 10) return true;
		return false;
	}
}
