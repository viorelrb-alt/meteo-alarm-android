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

		/** v3.032 (a phone sideways): the page takes the width Tour gives it now, beside the robot's phone or the whole screen; TYPING: a field has just been touched. */
		void side(boolean typing);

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
	private final TextView title;
	private final LinearLayout body;
	private final ScrollView scroll;
	private boolean open;
	/** The farmer has opened a window by the companion's way: after "Salvează" it asks what else. */
	boolean waiting;
	private LinearLayout headRow;
	/** The robot's phone (v3.032): its place and size, the shrinking of its text where a small screen leaves no room, and the place it was measured for. */
	private int phX, phY, phW, phH;
	private float fit = 1f;
	private boolean flying, flyHome;
	private android.animation.ValueAnimator flight;
	/** The colours of the robot's phone (orange, Viorel 31.12). */
	private final int pBody, pHead, pInk, pFill, pFillInk, pPlain;
	private final int card, ink, dim, accent, line;
	private float fx, fy;
	/** A tutorial is shown: the robot keeps off its card and ring; touched there it goes away until the next tutorial. */
	private boolean tourGone, tourNoRoom;
	/** The panel shows option buttons (not text): its window ends at a whole option, and at least three show when they fit. */
	private boolean rows;
	private Tour.Watch myWatch;
	/** v3.031 (Viorel 30.12): the speech bubble beside the robot: greeting, short hints, goodbye. One at a time, never on a card or a ring. */
	private final TextView bubble;
	private static final float BUBBLE_DP = 14;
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
		if (!guest) Tour.robotBack();
		land();
		layer.removeCallbacks(settleRun);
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

			public void side(boolean typing) {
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
		// v3.032.05 (Viorel 31.12): the phone takes the colour of the app's theme, with a pale bar on top; every text at 4.5:1 or more
		int white = 0xFFFFFFFF, sw = ro.meteoalarm.android.core.Theme.swatch(ro.meteoalarm.android.core.Theme.pal, dark);
		pBody = dark ? card : ro.meteoalarm.android.core.Theme.mix(white, sw, 0.03f);
		pHead = dark ? ro.meteoalarm.android.core.Theme.mix(card, sw, 0.22f) : ro.meteoalarm.android.core.Theme.mix(white, sw, 0.16f);
		pInk = ink;
		pFill = dark ? sw : ro.meteoalarm.android.core.Theme.atLeast(sw, white, 0xFF000000, 4.6);
		pFillInk = dark ? ro.meteoalarm.android.core.Theme.onAcc(true) : white;
		pPlain = dark ? ro.meteoalarm.android.core.Theme.elev(true) : white;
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
			// the head and the foot (Got it, Stop the guide) keep their place; only the text or the options between them scroll
			@Override
			protected void onMeasure(int wm, int hm) {
				int w = MeasureSpec.getSize(wm), hMode = MeasureSpec.getMode(hm), hSize = MeasureSpec.getSize(hm);
				int inner = MeasureSpec.makeMeasureSpec(Math.max(0, w - getPaddingLeft() - getPaddingRight()), MeasureSpec.EXACTLY);
				int unspec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
				headRow.measure(inner, unspec);
				int used = getPaddingTop() + getPaddingBottom() + headRow.getMeasuredHeight();
				if (foot.getVisibility() != View.GONE) {
					foot.measure(inner, unspec);
					used += foot.getMeasuredHeight();
				}
				int room = hMode == MeasureSpec.UNSPECIFIED ? 1 << 24 : Math.max(0, hSize - used);
				scroll.measure(inner, MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST));
				// the text that does not fit scrolls, but the window shows whole lines (never half a line at the edge)
				View inside = scroll.getChildAt(0);
				if (inside != null && inside.getMeasuredHeight() > scroll.getMeasuredHeight()) {
					int vh = scroll.getMeasuredHeight();
					if (rows) {
						int k = 1;
						for (int i = 1; i <= body.getChildCount(); i++) if (rowsHeight(i) <= vh) k = i;
						vh = Math.min(vh, rowsHeight(k));
					} else vh = Math.min(vh, wholeLines(vh));
					scroll.measure(inner, MeasureSpec.makeMeasureSpec(vh, MeasureSpec.EXACTLY));
				}
				int total = used + scroll.getMeasuredHeight();
				setMeasuredDimension(w, hMode == MeasureSpec.EXACTLY ? hSize : hMode == MeasureSpec.AT_MOST ? Math.min(total, hSize) : total);
			}

			@Override
			protected void onLayout(boolean ch, int l, int t, int r, int b) {
				int x = getPaddingLeft(), y = getPaddingTop();
				headRow.layout(x, y, x + headRow.getMeasuredWidth(), y + headRow.getMeasuredHeight());
				y += headRow.getMeasuredHeight();
				scroll.layout(x, y, x + scroll.getMeasuredWidth(), y + scroll.getMeasuredHeight());
				int e = b - t - getPaddingBottom();
				if (foot.getVisibility() != View.GONE) foot.layout(x, e - foot.getMeasuredHeight(), x + foot.getMeasuredWidth(), e);
			}
		};
		panel.setOrientation(LinearLayout.VERTICAL);
		panel.setBackground(new PhoneBg());
		panel.setClickable(true); // a touch between its buttons does not reach the page under it
		panel.setElevation(px(8));
		LinearLayout head = headRow = new LinearLayout(ctx);
		head.setOrientation(LinearLayout.HORIZONTAL);
		head.setGravity(Gravity.CENTER_VERTICAL);
		title = ptext("", 15, pInk, true);
		head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
		View min = new View(ctx) {
			@Override
			protected void onDraw(Canvas c) {
				Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
				q.setColor(pInk);
				q.setStyle(Paint.Style.STROKE);
				q.setStrokeWidth(px(1.5f));
				float cx = getWidth() / 2f, cy = getHeight() / 2f, h = px(10);
				c.drawRoundRect(new RectF(cx - h, cy - h, cx + h, cy + h), px(5), px(5), q);
				q.setStrokeWidth(px(2));
				c.drawLine(cx - px(5), cy, cx + px(5), cy, q);
			}
		};
		min.setContentDescription(Tr.t("Minimize", "Micșorează"));
		min.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				close();
			}
		});
		head.addView(min, new LinearLayout.LayoutParams(px(44), px(42)));
		panel.addView(head);
		lie(false);
		body = new LinearLayout(ctx);
		body.setOrientation(LinearLayout.VERTICAL);
		body.setPadding(px(7), px(3), px(7), 0);
		scroll = new ScrollView(ctx);
		scroll.addView(body);
		panel.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
		foot = new LinearLayout(ctx);
		foot.setOrientation(LinearLayout.VERTICAL);
		foot.setPadding(px(7), 0, px(7), 0);
		foot.setVisibility(View.GONE);
		panel.addView(foot, new LinearLayout.LayoutParams(-1, -2));
		panel.setVisibility(View.GONE);
		book = new Book(ctx);
		book.setElevation(px(9)); // over the edge of its phone
		book.setOutlineProvider(null);
		bubble = text("", BUBBLE_DP, ink, false);
		// v3.032.03 (Viorel 31.12): one size, whatever the text size of the app or of the phone, so it covers little of the page
		bubble.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, BUBBLE_DP);
		bubble.setLineSpacing(0, 1.1f);
		bubbleBg = new BubbleBg(card, line, ink);
		bubble.setBackground(bubbleBg);
		bubble.setElevation(px(10));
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

	/** The part of its size the text of the robot's phone has: 70%, like a small phone's, but never under 11 sp on a button (Viorel 31.12). */
	private float small() {
		return Math.max(0.7f, MIN_SP / (BTN_SP * scale()));
	}

	/** The smallest further shrinking that still leaves 11 sp on the buttons. */
	private float leastFit() {
		return Math.min(1f, MIN_SP / (BTN_SP * scale() * small()));
	}

	private static final float MIN_SP = 11f, BTN_SP = 14f;

	/** A text of the robot's phone; its size follows the phone's scale (resize). */
	private TextView ptext(String s, float sp, int color, boolean bold) {
		TextView t = text(s, sp, color, bold);
		t.setTag(Float.valueOf(sp));
		t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp * TextSize.get(ctx) * small() * fit);
		return t;
	}

	private void resize(View v) {
		if (v instanceof TextView && v.getTag() instanceof Float) ((TextView) v).setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, (Float) v.getTag() * TextSize.get(ctx) * small() * fit);
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) resize(((ViewGroup) v).getChildAt(i));
	}

	/** A button of the robot's phone: as wide as the phone, drawn 34 dp high, touched on 48 dp. */
	private TextView button(String s, boolean primary) {
		TextView t = ptext(s, BTN_SP, primary ? pFillInk : pInk, true);
		t.setGravity(Gravity.CENTER);
		t.setMinHeight(px(48));
		GradientDrawable g = new GradientDrawable();
		g.setCornerRadius(px(8));
		g.setColor(primary ? pFill : pPlain);
		g.setStroke(px(1.5f), pFill);
		t.setBackground(new android.graphics.drawable.InsetDrawable(g, 0, px(7), 0, px(7)));
		t.setPadding(px(8), px(10), px(8), px(10));
		t.setClickable(true);
		return t;
	}

	/** The robot's phone lies on its side (beside the page of a phone held sideways): the camera is at its left, the side buttons on top. */
	private boolean lying;

	/** The room the frame, the camera and the row of the clock take round the phone's texts. */
	private void lie(boolean on) {
		lying = on;
		if (on) panel.setPadding(px(21), px(8.5f), px(6), px(15));
		else panel.setPadding(px(8.5f), px(6), px(8.5f), px(16));
		headRow.setPadding(px(9), px(on ? 5 : 20), 0, 0); // on its side the clock stands over the left of the title, clear of it
	}

	/** The battery of the farmer's phone, 0..1, read when the robot's phone opens. */
	private float battery = 1f;

	private boolean clk12;

	private void readBattery() {
		android.content.Intent i = ctx.registerReceiver(null, new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
		int l = i == null ? -1 : i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1), n = i == null ? 0 : i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
		battery = l < 0 || n <= 0 ? 1f : Math.min(1f, l / (float) n);
	}

	/** The clock of the robot's phone goes on while it is open. */
	private final Runnable tick = new Runnable() {
		public void run() {
			if (open) panel.invalidate();
		}
	};

	private static final float PHONE_R = 36;

	/** The robot's phone (v3.032.05, chosen by Viorel 31.12): a metal frame with side buttons, black glass, the camera's island, the clock and the battery, the page, and the line at the bottom. */
	private final class PhoneBg extends android.graphics.drawable.Drawable {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

		private void pill(Canvas c, float l, float t, float r, float b, float q) {
			c.drawRoundRect(new RectF(l, t, r, b), q, q, p);
		}

		@Override
		public void draw(Canvas c) {
			RectF o = new RectF(getBounds()), b = new RectF(o);
			float r = PHONE_R * dp, out = 2.5f * dp, k = 2 * dp;
			b.top += lying ? out : 0;
			b.left += lying ? 0 : out;
			b.right -= lying ? 0 : out;
			p.setStyle(Paint.Style.FILL);
			p.setColor(dark ? 0xFF767B84 : 0xFF858B95);
			if (lying) {
				pill(c, b.left + b.width() * 0.24f, o.top, b.left + b.width() * 0.38f, b.top + 2 * k, k);
				pill(c, b.left + b.width() * 0.43f, o.top, b.left + b.width() * 0.51f, b.top + 2 * k, k);
			} else {
				float h = b.height();
				pill(c, b.right - 2 * k, b.top + h * 0.26f, o.right, b.top + h * 0.40f, k);
				pill(c, o.left, b.top + h * 0.17f, b.left + 2 * k, b.top + h * 0.215f, k);
				pill(c, o.left, b.top + h * 0.25f, b.left + 2 * k, b.top + h * 0.33f, k);
				pill(c, o.left, b.top + h * 0.35f, b.left + 2 * k, b.top + h * 0.43f, k);
			}
			int metal = dark ? 0xFF8E939C : 0xFF9AA0AA, shine = dark ? 0xFF5B6068 : 0xFFD9DCE2;
			p.setColor(metal);
			p.setShader(new android.graphics.LinearGradient(b.left, b.top, b.right, b.bottom, new int[] { shine, metal, shine, metal }, null, android.graphics.Shader.TileMode.CLAMP));
			c.drawRoundRect(b, r, r, p);
			p.setShader(null);
			b.inset(2 * dp, 2 * dp);
			r -= 2 * dp;
			p.setColor(dark ? 0xFF000000 : 0xFF111318);
			c.drawRoundRect(b, r, r, p);
			b.inset(3.2f * dp, 3.2f * dp);
			r -= 3.2f * dp;
			p.setColor(pBody);
			c.drawRoundRect(b, r, r, p);
			// the bar: round on top, straight at the bottom
			android.graphics.Path bar = new android.graphics.Path();
			bar.addRoundRect(new RectF(b.left, b.top, b.right, o.top + headRow.getBottom()), new float[] { r, r, r, r, 0, 0, 0, 0 }, android.graphics.Path.Direction.CW);
			p.setColor(pHead);
			c.drawPath(bar, p);
			// the camera's island
			float cx = lying ? b.left + 9 * dp : b.centerX(), cy = lying ? b.centerY() : b.top + 10 * dp, a = 19 * dp, e = 5 * dp;
			p.setColor(0xFF0B0C10);
			if (lying) pill(c, cx - e, cy - a, cx + e, cy + a, e);
			else pill(c, cx - a, cy - e, cx + a, cy + e, e);
			p.setColor(0xFF2C3E63);
			c.drawCircle(lying ? cx : cx + a - e, lying ? cy + a - e : cy, 1.8f * dp, p);
			// the clock, the signal, the battery
			float y = b.top + (lying ? 8 : 10) * dp, right = b.right - 16 * dp;
			long now = System.currentTimeMillis();
			p.setColor(pInk);
			p.setTypeface(Fonts.of(ctx, true));
			p.setTextSize(9.5f * dp);
			c.drawText(new java.text.SimpleDateFormat(clk12 ? "h:mm" : "HH:mm", java.util.Locale.US).format(new java.util.Date(now)), b.left + (lying ? 26 : 17) * dp, y + 3.4f * dp, p);
			for (int i = 0; i < 4; i++) pill(c, right - (28 - i * 2.9f) * dp, y + (1.6f - i * 1.7f) * dp, right - (26 - i * 2.9f) * dp, y + 3.5f * dp, 0.6f * dp);
			c.drawRect(right - dp, y - 1.3f * dp, right + 0.6f * dp, y + 1.3f * dp, p);
			pill(c, right - 12.3f * dp, y - 1.9f * dp, right - (12.3f - 9.6f * Math.max(0.1f, battery)) * dp, y + 1.9f * dp, dp);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(dp);
			pill(c, right - 14 * dp, y - 3.5f * dp, right - dp, y + 3.5f * dp, 2 * dp);
			p.setStyle(Paint.Style.FILL);
			// the line at the bottom
			float w = (lying ? 34 : 29) * dp;
			pill(c, b.centerX() - w, b.bottom - 6 * dp, b.centerX() + w, b.bottom - 3.4f * dp, 1.3f * dp);
			layer.removeCallbacks(tick);
			layer.postDelayed(tick, 60000 - now % 60000 + 50);
		}

		@Override
		public void getOutline(android.graphics.Outline o) {
			o.setRoundRect(getBounds(), px(PHONE_R));
		}

		@Override
		public void setAlpha(int a) {
		}

		@Override
		public void setColorFilter(android.graphics.ColorFilter f) {
		}

		@Override
		public int getOpacity() {
			return android.graphics.PixelFormat.TRANSLUCENT;
		}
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
				if (flying) land();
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
				if (open) panel.setVisibility(View.INVISIBLE); // the phone waits until the robot stands
				setX(layer.clampX(e.getRawX() + dx));
				setY(layer.clampY(e.getRawY() + dy));
				return true;
			case MotionEvent.ACTION_UP:
				down = false;
				if (moved) {
					if (open) dropped();
					else {
						book.snap();
						save();
					}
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
					if (open) dropped();
					else {
						book.snap();
						save();
					}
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
			if (panel.getVisibility() != View.GONE && phW > 0) panel.measure(MeasureSpec.makeMeasureSpec(phW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(phH, MeasureSpec.EXACTLY));
		}

		private int lastW, lastH;

		/** A phone held sideways (a low screen): the robot's phone takes one half of it, the page the other. */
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
			boolean turned = (Math.abs(w - lastW) > px(4) || Math.abs(h - lastH) > px(4)) && lastW != 0;
			boolean unplaced = book.getX() == 0 && book.getY() == 0;
			boolean own = open || flying || flyHome; // beside its phone or on its way: not on an edge
			float bx = unplaced || turned ? sideX(fx >= 0.5f) : own ? book.getX() : clampX(book.getX());
			float by = unplaced || turned || !own ? clampY(unplaced || turned ? top() + fy * Math.max(0, h - top() - px(MARGIN_DP) - bp) : book.getY()) : book.getY();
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
			if (turned && open) {
				// the screen has been turned with the phone open: the page and the phone take their new places
				panel.setVisibility(View.INVISIBLE);
				phW = 0;
				post(new Runnable() {
					public void run() {
						if (!open) return;
						makeSide();
						relight();
						settleSoon(400);
					}
				});
			} else if (turned || unplaced) dodgeSoon();
			applyBook();
			if (panel.getVisibility() != View.GONE && phW > 0) panel.layout(phX, phY, phX + phW, phY + phH);
		}
	}

	// --- the robot's phone (v3.032, Viorel 31.12) -------------------------------------------------------

	/** A place of the phone and of the robot beside it (the robot's view, with its shadow). */
	private static final class Spot {
		int x, y, w, h, rx, ry;
		/** What it covers of the lit parts and of Save (dp², weighted), and in all. */
		double heavy, cost;
	}

	private final Runnable settleRun = new Runnable() {
		public void run() {
			settle();
		}
	};

	private void settleSoon(long ms) {
		layer.removeCallbacks(settleRun);
		layer.postDelayed(settleRun, ms);
	}

	private static boolean still(Context c) {
		return System.getProperty("companion.nowave") != null || android.provider.Settings.Global.getFloat(c.getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
	}

	/** Android remembers the sizes it measured: without this a text measured at another width in between would keep that width's rows. */
	private static void fresh(View v) {
		v.forceLayout();
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) fresh(((ViewGroup) v).getChildAt(i));
	}

	/** The height of the phone when K rows of text or K options show (its texts measured at width W). */
	private int heightFor(int w, int k) {
		fresh(panel);
		panel.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
		int fixed = panel.getMeasuredHeight() - scroll.getMeasuredHeight();
		return fixed + (rows ? rowsHeight(Math.min(k, body.getChildCount())) : wholeHeight(k));
	}

	/** The height of the phone at width W follows what it holds (Viorel 31.12): short texts get a lower phone, a list the tall one. */
	private int wanted(int w) {
		int need = heightFor(w, 4), all = panel.getMeasuredHeight();
		return all > w * 1.7f ? Math.max(need, 2 * w) : Math.max(all, Math.round(w * (w >= px(280) ? 1.1f : 1.5f))); // the wide phone of a tablet is lower, so a short text leaves no large gap
	}

	/** The height that shows the first K rows of the text, over its paragraphs, as wholeLines counts them. */
	private int wholeHeight(int k) {
		int y = body.getPaddingTop(), lh = px(16);
		for (int i = 0; i < body.getChildCount(); i++) {
			View v = body.getChildAt(i);
			LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
			android.text.Layout l = v instanceof TextView ? ((TextView) v).getLayout() : null;
			if (l != null) {
				lh = ((TextView) v).getLineHeight();
				if (l.getLineCount() >= k) return y + lp.topMargin + v.getPaddingTop() + l.getLineBottom(k - 1) + px(2);
				k -= l.getLineCount();
			}
			y += lp.topMargin + v.getMeasuredHeight() + lp.bottomMargin;
		}
		return y + k * lh + px(2);
	}

	/** Of VH pixels, those that show whole lines of the text. */
	private int wholeLines(int vh) {
		int best = 0;
		for (int i = 0; i < body.getChildCount(); i++) {
			View v = body.getChildAt(i);
			if (!(v instanceof TextView) || ((TextView) v).getLayout() == null) continue;
			android.text.Layout l = ((TextView) v).getLayout();
			int top = v.getTop() > 0 ? v.getTop() : body.getPaddingTop() + ((LinearLayout.LayoutParams) v.getLayoutParams()).topMargin;
			for (int k = 0; k < l.getLineCount(); k++) if (top + v.getPaddingTop() + l.getLineBottom(k) <= vh) best = Math.max(best, top + v.getPaddingTop() + l.getLineBottom(k));
		}
		return best > 0 ? best : vh;
	}

	private boolean oneLineButtons(View v) {
		if (v instanceof TextView && v.hasOnClickListeners()) return ((TextView) v).getLineCount() <= 1;
		if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) if (!oneLineButtons(((ViewGroup) v).getChildAt(i))) return false;
		return true;
	}

	/** The top of the open window that does not fill the screen, 0 when there is none. */
	private int windowTop() {
		if (!(layer.getParent() instanceof ViewGroup)) return 0;
		return sheetTop((ViewGroup) layer.getParent());
	}

	private int sheetTop(ViewGroup g) {
		for (int i = g.getChildCount() - 1; i >= 0; i--) {
			View v = g.getChildAt(i);
			if (v == layer || !(v instanceof ViewGroup)) continue;
			if (v.getTag() instanceof UiKit.Sheet) {
				int[] me = new int[2];
				layer.getLocationInWindow(me);
				return ((UiKit.Sheet) v.getTag()).full ? 0 : ((UiKit.Sheet) v.getTag()).top() - me[1];
			}
			int t = sheetTop((ViewGroup) v);
			if (t > 0) return t;
		}
		return 0;
	}

	/** The buttons under the text side by side (ON) or one under the other. */
	private void flatFoot(boolean on) {
		if ((foot.getOrientation() == LinearLayout.HORIZONTAL) == on) return;
		foot.setOrientation(on ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
		for (int i = 0; i < foot.getChildCount(); i++) {
			LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(on ? 0 : -1, -2, on ? 1 : 0);
			if (on && i > 0) l.leftMargin = px(6);
			foot.getChildAt(i).setPadding(px(on ? 4 : 8), px(10), px(on ? 4 : 8), px(10)); // side by side the words need the room
			foot.getChildAt(i).setLayoutParams(l);
		}
	}

	/** What of the robot stands out of its phone: nearly all of it, so its feet do not cover the clock. */
	private static final float STANDS = 0.96f;

	/** The best place at the present size of the text. */
	private Spot spot() {
		int W = layer.getWidth(), H = layer.getHeight(), bp = layer.bookPx(), pd = px(PAD_DP);
		Spot s = new Spot();
		lie(layer.band(W, H));
		if (lying) {
			int[] at = new int[2];
			layer.getLocationInWindow(at);
			int hb = Tour.headBottom(ctx) - at[1];
			boolean right = fx >= 0.5f;
			s.w = sideWidth(W - layer.getPaddingLeft() - layer.getPaddingRight());
			s.y = Math.max(layer.getPaddingTop() + px(6), hb + px(4));
			s.h = H - layer.getPaddingBottom() - px(8) - s.y;
			flatFoot(false);
			heightFor(s.w, 4);
			if (!rows && panel.getMeasuredHeight() > s.h) {
				// the text does not fit: its two buttons side by side leave it more rows
				flatFoot(true);
				heightFor(s.w, 4);
				if (!oneLineButtons(foot)) {
					flatFoot(false);
					heightFor(s.w, 4);
				}
			}
			int low = Math.min(s.h, Math.max(panel.getMeasuredHeight(), s.w / 2)); // a short text: a lower phone, in the middle
			s.y += (s.h - low) / 2;
			s.h = low;
			s.x = right ? W - layer.getPaddingRight() - px(8) - s.w : layer.getPaddingLeft() + px(8);
			s.rx = right ? s.x - bp : s.x + s.w;
			s.ry = s.y + (s.h - bp) / 2;
			int need = heightFor(s.w, rows ? 3 : 4); // a shorter text needs only its own height
			s.heavy = Math.min(need, panel.getMeasuredHeight()) > s.h ? 1 : 0;
			return s;
		}
		flatFoot(false);
		if (windowTop() > 0) {
			int ww = px(Math.min(W, H) >= px(600) ? 280 : 204), dr = bp - 2 * pd, ov = Math.round(dr * STANDS), wt = windowTop();
			int min = layer.getPaddingTop() + px(8) + ov, hh = Math.max(heightFor(ww, 4), Math.min(wanted(ww), wt - px(8) - min));
			boolean right = fx >= 0.5f;
			s.w = ww;
			s.h = hh;
			s.x = right ? W - layer.getPaddingRight() - px(8) - ww : layer.getPaddingLeft() + px(8);
			s.y = Math.max(min, wt - px(8) - hh);
			s.rx = (right ? s.x + ww - dr - px(4) : s.x + px(4)) - pd;
			s.ry = s.y - ov - pd;
			int top = layer.getPaddingTop() + px(8), room = wt - px(8) - top;
			if (wt - px(8) - min < heightFor(ww, 4)) {
				// no room for the robot on top of the phone: it stands beside it, at the top of the screen
				s.y = top;
				int least = heightFor(ww, 4);
				if (least > room) {
					// v3.032.04: a wider, lower phone, its two buttons side by side, so the title of the window stays free
					int wide = Math.max(ww, Math.min(px(330), W - layer.getPaddingLeft() - layer.getPaddingRight() - px(20) - dr));
					boolean found = false;
					for (int k = 4; k >= 2 && !found; k--) for (int f = 0; f < 2 && !found; f++) { // as many rows of the text as there is room for
						flatFoot(f == 1);
						if (heightFor(wide, k) <= room && oneLineButtons(foot)) {
							ww = wide;
							least = heightFor(wide, k);
							found = true;
						}
					}
					if (!found) flatFoot(false);
				}
				s.w = ww;
				s.x = right ? W - layer.getPaddingRight() - px(8) - ww : layer.getPaddingLeft() + px(8);
				s.h = Math.max(least, Math.min(room, wanted(ww)));
				if (s.y + s.h > wt) {
					// a tall window: the phone comes a little over it, at the left, where only the title is; the ✕ and the (?) stay free
					right = false;
					s.x = layer.getPaddingLeft() + px(8);
				}
				s.rx = (right ? s.x - dr - px(4) : s.x + ww + px(4)) - pd;
				s.ry = s.y - pd;
			}
			return s;
		}
		boolean big = Math.min(W, H) >= px(600);
		int w = px(big ? 280 : W < px(350) ? 170 : 204), draw = bp - 2 * pd, m = px(8);
		int need = heightFor(w, 4), all = panel.getMeasuredHeight(), most = Math.round(H * 0.62f);
		// as tall as what it holds asks; lower only where that phone would cover a lit part
		int[] hs = { Math.min(wanted(w), most), Math.min(Math.max(need, all), most), Math.min(need, most) };
		List<Obs> obs = obstacles();
		buttonObs(layer.getParent() instanceof ViewGroup ? (ViewGroup) layer.getParent() : null, obs);
		int top = layer.getPaddingTop() + m, end = H - layer.getPaddingBottom() - m;
		int over = Math.round(draw * STANDS); // what of the robot stands out of the phone
		Spot best = null;
		for (int h : hs) for (int side = 0; side < 2 && (h == hs[0] || best == null || best.heavy > 0); side++) for (int under = 0; under < 2; under++) {
			boolean right = side == 1;
			int x = right ? W - layer.getPaddingRight() - m - w : layer.getPaddingLeft() + m;
			int y0 = top + (under == 0 ? over : 0), y1 = end - h - (under == 1 ? over : 0);
			if (y1 < y0) continue;
			for (int y = y1; ; y -= px(8)) {
				int cy = Math.max(y, y0);
				Spot c = new Spot();
				c.x = x;
				c.y = cy;
				c.w = w;
				c.h = h;
				int dx = right ? x + w - draw - px(4) : x + px(4), dy = under == 0 ? cy - over : cy + h - (draw - over);
				c.rx = dx - pd;
				c.ry = dy - pd;
				for (Obs o : obs) {
					double a = overlap(x, cy, x + w, cy + h, o.l, o.t, o.r, o.b) + overlap(dx, dy, dx + draw, dy + draw, o.l, o.t, o.r, o.b);
					if (a <= 0) continue;
					a = a * o.w / (dp * dp);
					c.cost += a;
					if (o.w >= 600) {
						c.cost += 1e7 + a * 100;
						c.heavy += a;
					}
				}
				c.cost += (y1 - cy) / dp * 300 + (right == (fx >= 0.5f) ? 0 : dragged ? 1e12 : 60000) + under * 20000 + (hs[0] - h) / dp * 1500;
				if (panel.getVisibility() == View.VISIBLE && Math.abs(c.x - phX) < 2 && Math.abs(c.y - phY) < 2) c.cost -= 80000; // it stays where it is unless another place is clearly better
				if (best == null || c.cost < best.cost) best = c;
				if (cy <= y0) break;
			}
		}
		return best != null ? best : s;
	}

	/** The phone's width on a phone held sideways, of the W pixels it has. */
	private int sideWidth(int w) {
		return Math.max(px(200), Math.min(Math.min(px(390), Math.round(w * 0.486f)), w - px(376)));
	}

	/**
	 * The phone takes its place: the window is away while the robot flies there, and shows again only when the robot has arrived (Viorel 31.12).
	 * On a small screen with a large text the text shrinks, never under 11 sp, until the words of the buttons are whole and the lit part is free.
	 */
	private void settle() {
		if (!open || !visible() || layer.getWidth() == 0 || (book.down && book.moved)) return;
		if (Tour.robotSide() != layer.band(layer.getWidth(), layer.getHeight()) && !guest) {
			makeSide();
			settleSoon(260); // once the page has been laid out on its half
			return;
		}
		fit = 1f;
		resize(panel);
		Spot s = spot();
		float least = leastFit();
		while ((s.heavy > 0 || !oneLineButtons(panel)) && fit > least + 0.001f) {
			fit = Math.max(least, fit - 0.04f);
			resize(panel);
			s = spot();
		}
		if (s.w <= 0) return;
		boolean shown = panel.getVisibility() == View.VISIBLE;
		boolean same = Math.abs(book.getX() - s.rx) < px(3) && Math.abs(book.getY() - s.ry) < px(3);
		phX = s.x;
		phY = s.y;
		phW = s.w;
		phH = s.h;
		fresh(panel);
		if (!same) panel.setVisibility(View.INVISIBLE);
		layer.requestLayout();
		final boolean says = !shown || !same;
		fly(s.rx, s.ry, new Runnable() {
			public void run() {
				if (!open) return;
				panel.setVisibility(View.VISIBLE);
				layer.requestLayout();
				if (says) panel.announceForAccessibility(title.getText());
			}
		});
	}

	/** The robot flies to X, Y in a low arch, leaning a little; at once when the phone has animations off. */
	private void fly(final float x, final float y, final Runnable then) {
		if (flight != null) flight.cancel();
		final float x0 = book.getX(), y0 = book.getY();
		double far = Math.hypot(x - x0, y - y0);
		if (far < px(3) || still(ctx) || !visible()) {
			book.setX(x);
			book.setY(y);
			flyHome = false;
			if (then != null) then.run();
			return;
		}
		flying = true;
		final float arch = (float) Math.min(px(48), far * 0.18), lean = x > x0 ? 9 : -9;
		flight = android.animation.ValueAnimator.ofFloat(0f, 1f);
		flight.setDuration(Math.round(Math.min(700, 300 + far / dp)));
		flight.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
		flight.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
			public void onAnimationUpdate(android.animation.ValueAnimator v) {
				float t = (Float) v.getAnimatedValue(), up = (float) Math.sin(Math.PI * t);
				book.setX(x0 + (x - x0) * t);
				book.setY(Math.max(layer.getPaddingTop(), y0 + (y - y0) * t - arch * up));
				book.setRotation(lean * up);
			}
		});
		flight.addListener(new android.animation.AnimatorListenerAdapter() {
			private boolean off;

			@Override
			public void onAnimationCancel(android.animation.Animator v) {
				off = true;
			}

			@Override
			public void onAnimationEnd(android.animation.Animator v) {
				flight = null;
				flying = false;
				flyHome = false;
				book.setRotation(0);
				if (off) return;
				book.setX(x);
				book.setY(y);
				if (then != null) then.run();
			}
		});
		flight.start();
	}

	/** The flight ends where the robot is now (it has been caught). */
	private void land() {
		if (flight != null) flight.cancel();
	}

	/** The farmer has just put the phone on this side: it stays there until its next page. */
	private boolean dragged;

	/** Let go with the phone open: the phone goes to the side where the robot was put. */
	private void dropped() {
		dragged = true;
		float mid = book.getX() + layer.bookPx() / 2f, w = layer.getWidth();
		if (layer.band(layer.getWidth(), layer.getHeight())) {
			if (mid < w * 0.3f) fx = 0f;
			else if (mid > w * 0.7f) fx = 1f;
		} else fx = mid >= w / 2 ? 1f : 0f;
		Fetcher.prefs(ctx).edit().putFloat("cmpX", fx).putBoolean("cmpMoved", true).apply();
		makeSide();
		relight();
		settleSoon(layer.band(layer.getWidth(), layer.getHeight()) ? 260 : 60);
	}

	/** Sideways on a phone: the page goes to the half the robot's phone leaves it (built again only when that changes). */
	private void makeSide() {
		int w = layer.getWidth(), h = layer.getHeight();
		android.util.DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
		if (w == 0 || (w > h) != sidewaysNow()) { // not laid out yet, or just turned
			w = dm.widthPixels;
			h = dm.heightPixels;
		}
		if (!open || guest || !layer.band(w, h)) {
			wide(false);
			return;
		}
		int in = w - layer.getPaddingLeft() - layer.getPaddingRight(), strip = in - px(8) - sideWidth(in) - layer.bookPx() + px(PAD_DP);
		boolean right = fx >= 0.5f;
		boolean changed = !Tour.robotSide() || Math.abs(Tour.besideW() - strip) > px(4) || (Tour.insetLeft() == 0) != right;
		Tour.robotRoom(strip, right ? 0 : in - strip, right ? in - strip : 0);
		HelpButton.covered(ctx, right);
		if (changed) host.side(false);
	}

	private boolean sidewaysNow() {
		return ctx.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
	}

	/** Before the pages are built again for a turned screen. */
	void turning() {
		HelpButton.covered(ctx, false);
		Tour.robotBack();
		if (open) panel.setVisibility(View.INVISIBLE);
	}

	/** The page was made wider under the keyboard: it is built again (two columns) once the typing is over. */
	private boolean widened;

	/** The page has the whole screen again. */
	private void wide(boolean typing) {
		if (!Tour.robotSide() || guest) return;
		Tour.robotBack();
		HelpButton.covered(ctx, false);
		widened = typing;
		host.side(typing);
		if (!typing) relight();
	}

	/** The page has been built again: the parts the hint named get their outline back and come into view. */
	private void relight() {
		if (hintMarks.length > 0 && waiting) layer.postDelayed(new Runnable() {
			public void run() {
				if (visible()) outline();
			}
		}, 140);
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
		bubble.setText(BubbleMarks.of(text, dark, dp, bubble.getCurrentTextColor()));
		bubbleBg.tail(leftOfRobot, 0);
		android.graphics.Rect pad = new android.graphics.Rect();
		bubbleBg.getPadding(pad);
		bubble.setPadding(pad.left, pad.top, pad.right, pad.bottom);
		bubble.measure(View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
		// only as wide as its longest row
		android.text.Layout rows = bubble.getLayout();
		if (rows != null && rows.getLineCount() > 1) {
			float wide = 0;
			for (int i = 0; i < rows.getLineCount(); i++) wide = Math.max(wide, rows.getLineWidth(i));
			bubble.measure(View.MeasureSpec.makeMeasureSpec(Math.min(maxW, (int) Math.ceil(wide) + pad.left + pad.right + 1), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
		}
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
		if (isOpen()) for (String m : hintMarks) {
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
			// only the part that is on the screen
			int vb = Math.min(y + v.getHeight(), H), vt = Math.max(y, 0);
			if (vb > vt) out.add(new Obs(x, vt, x + v.getWidth(), vb, 600));
		}
		return out;
	}

	private void collect(View v, int ox, int oy, int[] clip, List<Obs> out, boolean inTouch) {
		if (v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.05f || v.getWidth() <= 0 || v.getHeight() <= 0) return;
		int l = ox + v.getLeft() + Math.round(v.getTranslationX()), t = oy + v.getTop() + Math.round(v.getTranslationY()), r = l + v.getWidth(), b = t + v.getHeight();
		int cl = Math.max(l, clip[0]), ct = Math.max(t, clip[1]), cr = Math.min(r, clip[2]), cb = Math.min(b, clip[3]);
		if (cr <= cl || cb <= ct) return;
		if (v.getTag() == Farm3Page.UNDO) { // "Saved · Undo", there for a few seconds
			out.add(new Obs(cl, ct, cr, cb, 5000));
			return;
		}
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
		} else if (!(v instanceof ViewGroup) && touch) // the ✕ of a window is kept free like Save
			out.add(new Obs(cl, ct, cr, cb, v.getContentDescription() != null && Tr.t("Close", "Închide").contentEquals(v.getContentDescription()) ? 4000 : 300));
		if (v instanceof ViewGroup) {
			ViewGroup g = (ViewGroup) v;
			int[] nc = { cl, ct, cr, cb };
			// what is under an open window is not seen or touched: only the window counts
			int from = 0;
			for (int i = 1; i < g.getChildCount(); i++) if (g.getChildAt(i).getTag() instanceof UiKit.Sheet && g.getChildAt(i).getVisibility() == View.VISIBLE) from = i;
			for (int i = from; i < g.getChildCount(); i++) collect(g.getChildAt(i), l - g.getScrollX(), t - g.getScrollY(), nc, out, touch);
		}
	}

	private final Runnable dodgeRun = new Runnable() {
		public void run() {
			dodge();
		}
	};

	/** The page on its half of the screen scrolls so that the part the hint names last (the sowing date) is whole; the first stays in view when both fit. */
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

	/** The robot's visibility: away after a touch in a tutorial, or when a tutorial step leaves it no free place. */
	private void applyBook() {
		book.setVisibility(tourOn() && (tourGone || tourNoRoom) ? View.INVISIBLE : View.VISIBLE);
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
		if (open || flying) return; // beside its phone, or on its way
		int bp = layer.bookPx(), w = layer.getWidth(), h = layer.getHeight();
		List<Obs> obs = obstacles();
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
		if (flyHome && !tourOn()) {
			fly(bx, by, new Runnable() {
				public void run() {
					dodge();
				}
			});
			if (flying) return;
		}
		flyHome = false;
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
		if (saying) {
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
		if (windowOver()) {
			// an open window: nothing about the page under it (v3.032.04)
		} else if ("main".equals(sc)) {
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
		if (!show) {
			open = false;
			land();
			panel.setVisibility(View.GONE);
			if (Tour.robotSide() && !guest) {
				// another page is coming: it has the whole screen
				Tour.robotBack();
				HelpButton.covered(ctx, false);
				layer.post(new Runnable() {
					public void run() {
						if (!open) host.side(false);
					}
				});
			}
		} else {
			if (host.keys() && open) close(true);
			if (widened && !open && !host.keys()) {
				widened = false;
				layer.postDelayed(new Runnable() {
					public void run() {
						if (!open && !host.keys()) host.side(false);
						else widened = !open;
					}
				}, 1200); // the keyboard may still be on its way up
			}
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
				if (!visible() || tourOn() || isOpen() || saying || byeRunning || windowOver() || book.getVisibility() != View.VISIBLE) return;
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
		return open;
	}

	/**
	 * v3.032.03 (Viorel 31.12): a window that opens has the screen to itself: the phone folds into the robot. The hint a
	 * window gets after the farmer chose its work from the phone comes after it and is shown.
	 */
	void windowOpened() {
		if (open) close();
		// a hint about the page (the tabs) does not stay over the window
		if (saying && !byeRunning && !tourOn()) hideBubbleNow();
	}

	/** A window is open over the page: the hints about the page wait. */
	private boolean windowOver() {
		return layer.getParent() instanceof ViewGroup && hasSheet((ViewGroup) layer.getParent());
	}

	private static boolean hasSheet(ViewGroup g) {
		for (int i = 0; i < g.getChildCount(); i++) {
			View v = g.getChildAt(i);
			if (v.getVisibility() != View.VISIBLE || !(v instanceof ViewGroup)) continue;
			if (v.getTag() instanceof UiKit.Sheet || hasSheet((ViewGroup) v)) return true;
		}
		return false;
	}

	/** Back closes the panel first. */
	boolean back() {
		if (!isOpen()) return false;
		close();
		return true;
	}

	void close() {
		close(false);
	}

	/** TYPING: a field has just been touched; the page is not built again under the keyboard. */
	private void close(boolean typing) {
		fold();
		wide(typing);
	}

	/** The phone goes away and the robot flies back to its edge; the page keeps its half (another window with a hint comes at once). */
	private void fold() {
		if (open) flyHome = true;
		open = false;
		layer.removeCallbacks(settleRun);
		panel.setVisibility(View.GONE);
		land();
		layer.requestLayout();
		dodgeSoon();
	}

	/** The height of the first K options of the panel's list, with their margins (they are measured already). */
	private int rowsHeight(int k) {
		int h = body.getPaddingTop();
		for (int i = 0; i < k && i < body.getChildCount(); i++) {
			View c = body.getChildAt(i);
			LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) c.getLayoutParams();
			h += lp.topMargin + c.getMeasuredHeight() + lp.bottomMargin;
		}
		return h;
	}

	private void show(String head) {
		if (!byeRunning) hideBubbleNow(); // v3.031: a hint of the window before does not stay over the options of the panel
		title.setText(head);
		readBattery();
		clk12 = Region.clk12(ctx, ro.meteoalarm.android.core.Cities.City.fromKey(Fetcher.prefs(ctx).getString("city", "")));
		open = true;
		foot.setVisibility(footUsed ? View.VISIBLE : View.GONE);
		boolean footUsed0 = footUsed;
		footUsed = false;
		rows = body.getChildCount() > 1;
		for (int i = 0; rows && i < body.getChildCount(); i++) if (!body.getChildAt(i).hasOnClickListeners()) rows = false;
		if (rows) {
			// the first choice is the filled one
			TextView f = (TextView) body.getChildAt(0);
			TextView main = button("", true);
			f.setBackground(main.getBackground());
			f.setPadding(main.getPaddingLeft(), main.getPaddingTop(), main.getPaddingRight(), main.getPaddingBottom());
			f.setTextColor(pFillInk);
		}
		dragged = false;
		if (panel.getVisibility() == View.GONE) panel.setVisibility(View.INVISIBLE); // it shows when the robot has come to its place
		scroll.scrollTo(0, 0);
		makeSide();
		// after the page has taken its place: a window that has just been opened has come up, a named part has been brought up (outline)
		settleSoon(!footUsed0 ? 90 : hintMarks.length > 0 ? 520 : 380);
	}

	// --- what the panel says ---------------------------------------------------------------------

	private Parcels.Parcel cur() {
		return Parcels.get(ctx, host.curParcel());
	}

	private void option(String label, final Runnable r) {
		TextView b = button(label, into != null && into.getChildCount() == 0);
		b.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				r.run();
			}
		});
		(into != null ? into : body).addView(b, new LinearLayout.LayoutParams(-1, -2));
	}

	/** The buttons that follow stand under the text, always in view, one under the other. */
	private void startFoot() {
		foot.removeAllViews();
		foot.setOrientation(LinearLayout.VERTICAL);
		footUsed = true;
		into = foot;
	}

	private void note(String s) {
		TextView t = ptext(s, 15, pInk, false);
		t.setLineSpacing(0, 1.1f);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
		lp.topMargin = px(3);
		lp.leftMargin = lp.rightMargin = px(3);
		body.addView(t, lp);
	}

	private void stopOption() {
		TextView t = button(Tr.t("Stop the guide", "Oprește ghidul"), false);
		t.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				waiting = false;
				close();
				flyHome = false; // it says goodbye from its edge
				applyBook();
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
		(into != null ? into : body).addView(t, new LinearLayout.LayoutParams(-1, -2));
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
							fold();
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
						fold();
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
		note(hint);
		startFoot();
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
			// the robot chooses its place only once the page has been scrolled to the lit part, also on a phone that is slow to build the page
			if (open && !dragged) settleSoon(170);
			// the page has half a screen: scrolled to the first part, it goes on to the last one if both do not fit
			if (Tour.robotSide()) layer.postDelayed(new Runnable() {
				public void run() {
					reveal();
				}
			}, 80);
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
					if (f && isOpen()) close(true);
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
		hintMarks = new String[0];
		note(text);
		startFoot();
		option(big() ? Tr.t("Other questions", "Alte întrebări") : Tr.t("Back", "Înapoi"), new Runnable() {
			public void run() {
				openMenu();
			}
		});
		stopOption();
		into = null;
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
