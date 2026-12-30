package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * A small window at the bottom of the screen, over the weather: it slides up to open and down to
 * close (with "Renunță", a tap above it, or a downward swipe on its top). The buttons sit under
 * the title and the text scrolls under them, so they stay in reach however long the text is.
 * Used for the updates, the first-start message and About.
 */
final class BottomSheet extends FrameLayout implements Glass.Local {
	private final View scrim;
	private final LinearLayout sheet;
	private final TextView title, text;
	private LinearLayout head;
	private View about;

	/** v3.023.03: a (?) before the ✕ of the window now shown. */
	void about(android.app.Activity a, boolean dark, String title, String text) {
		about = SheetHelp.button(a, dark, title, text);
		head.addView(about, head.indexOfChild(closeX));
	}
	/** v3.030.06: the (?) starts a tour of the zones STEPS. */
	void about(android.app.Activity a, boolean dark, String title, String text, java.util.List<Tour.Step> steps) {
		about = SheetHelp.tourButton(a, dark, title, text, steps);
		head.addView(about, head.indexOfChild(closeX));
	}

	private final ScrollView scroll;
	private final Button primary, secondary, left;
	private final float dp;
	private boolean open, dark, cancelable = true;
	private Runnable onPrimary, onLeft, onClose;
	private float downY;
	/** The "Aa" button next to the right ones (Despre, Ce e nou): it shows the text-size bar (SizeOverlay). */
	private final Button size;
	private final View closeX;
	private SizeOverlay sizer;
	private boolean sized;
	/** v2.232: the box above the text (note()), hidden by show(). */
	private final LinearLayout note, noteCard;
	private final TextView noteStatus, noteHead, noteText;
	private final Button noteBtn;
	private Runnable onNote;
	/** v2.242 (Viorel's mockup 1): "Ce e nou" drawn as a summary box and areas with lines between them. */
	private final LinearLayout rich;
	private String newsLog, newsIntro;
	/** v3.029: "Ce e nou" shows the short text; "Detalii" adds the full list under it. */
	private boolean fullNews;
	/** v3.029: the version the phone had before the last update ("" unknown). */
	private String newsFrom = "";
	/** v3.029: "Detalii" / "Ascunde detaliile": in the buttons' row, or above it when the row is too narrow. */
	private final Button more;
	private final LinearLayout row, row2;
	private Runnable onMore;
	private Icons newsIcons;

	/** The icon of an area of "Ce e nou" (the key after @ in the change log). */
	interface Icons {
		android.graphics.Bitmap get(String key);
	}

	BottomSheet(Context c) {
		super(c);
		dp = c.getResources().getDisplayMetrics().density;
		setVisibility(GONE);
		scrim = new View(c);
		scrim.setBackgroundColor(0); // v5.00: the blur and darkening come from Glass.Backdrop
		scrim.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				if (cancelable) cancel();
			}
		});
		addView(scrim, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

		sheet = new LinearLayout(c);
		sheet.setOrientation(LinearLayout.VERTICAL);
		int pad = (int) (22 * dp);
		sheet.setPadding(pad, (int) (10 * dp), pad, 0);
		sheet.setClickable(true);
		// Handle: a short bar on top, the usual sign that the window can be swiped.
		View handle = new View(c);
		LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams((int) (40 * dp), (int) (4 * dp));
		hp.gravity = Gravity.CENTER_HORIZONTAL;
		hp.bottomMargin = (int) (14 * dp);
		handle.setTag("handle");
		handle.setVisibility(View.GONE); // v3.030.04 (Viorel 30.12): no grip line, the window has its ✕
		sheet.addView(handle, hp);
		title = new TextView(c);
		title.setTextSize(20);
		title.setTypeface(Fonts.bold(title.getContext()));
		// v5.04 (Viorel): the title on one line, smaller when it does not fit.
		title.setMaxLines(2);
		title.addOnLayoutChangeListener(new OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
				int room = r - l - title.getCompoundPaddingLeft() - title.getCompoundPaddingRight();
				if (room <= 0) return;
				float base = 20 * getResources().getDisplayMetrics().scaledDensity;
				android.graphics.Paint p = new android.graphics.Paint(title.getPaint());
				p.setTextSize(base);
				float need = p.measureText(title.getText().toString()) + 2;
				final float want = need > room ? Math.max(base * 0.5f, base * room / need) : base;
				if (Math.abs(title.getTextSize() - want) > 0.5f) title.post(new Runnable() {
					public void run() {
						title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, want);
					}
				});
			}
		});
		// v5.00 (Viorel): X at the right of the title closes; a lone "Close" button is gone.
		LinearLayout head = new LinearLayout(c);
		head.setGravity(Gravity.CENTER_VERTICAL);
		head.addView(title, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
		closeX = new View(c);
		closeX.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				if (cancelable) cancel();
			}
		});
		LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams((int) (40 * dp), (int) (40 * dp));
		xl.leftMargin = (int) (10 * dp);
		head.addView(closeX, xl);
		sheet.addView(head);
		this.head = head;
		// v3.61 (Viorel): with three buttons (Settings · Don't show again · Continue) the row was wider
		// than the screen and the left button went off the left edge: the labels now get smaller
		// (and the buttons narrower) until the whole row fits.
		row = new LinearLayout(c) {
			@Override
			protected void onMeasure(int ws, int hs) {
				fitRow(this, MeasureSpec.getSize(ws));
				super.onMeasure(ws, hs);
			}
		};
		row.setGravity(Gravity.END);
		left = button(c);
		left.setVisibility(GONE);
		row.addView(left);
		// Free room between the left button and the ones on the right.
		row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
		more = button(c);
		more.setVisibility(GONE);
		row.addView(more, moreParams());
		row2 = new LinearLayout(c);
		row2.setGravity(Gravity.END);
		row2.setPadding(0, 0, 0, (int) (8 * dp));
		row2.setVisibility(GONE);
		size = button(c);
		size.setText("Aa");
		size.setVisibility(GONE);
		// v3.01: narrow, so the left button ("Ce e nou") is not pushed off the edge (Viorel).
		size.setMinWidth(0);
		size.setMinimumWidth(0);
		size.setPadding((int) (10 * dp), 0, (int) (10 * dp), 0);
		LinearLayout.LayoutParams zp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
		zp.leftMargin = (int) (6 * dp);
		zp.rightMargin = (int) (8 * dp);
		row.addView(size, zp);
		secondary = button(c);
		primary = button(c);
		Tour.mark(primary, "bs_ok");
		row.addView(secondary);
		LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
		pp.leftMargin = (int) (12 * dp);
		row.addView(primary, pp);
		LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
		rp.topMargin = (int) (12 * dp);
		rp.bottomMargin = 0;
		text = new TextView(c);
		text.setTypeface(Fonts.reg(c));
		text.setTextSize(16);
		text.setLineSpacing(0, 1.15f);
		// The text scrolls; at most about two thirds of the screen high.
		scroll = new ScrollView(c) {
			{
				Tour.mark(this, "bs_text");
			}

			@Override
			protected void onMeasure(int wSpec, int hSpec) {
				int fixed = getLayoutParams().height;
				if (fixed > 0) {
					super.onMeasure(wSpec, MeasureSpec.makeMeasureSpec(fixed, MeasureSpec.EXACTLY));
					return;
				}
				int max = (int) (getResources().getDisplayMetrics().heightPixels * 0.62f);
				super.onMeasure(wSpec, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
			}
		};
		// v2.232 (Viorel, as KoLib 3.6): a box above the text (update not installed: Samsung's Auto Blocker).
		LinearLayout body = new LinearLayout(c);
		body.setOrientation(LinearLayout.VERTICAL);
		note = new LinearLayout(c);
		note.setOrientation(LinearLayout.VERTICAL);
		note.setVisibility(GONE);
		noteStatus = new TextView(c);
		noteStatus.setTypeface(Fonts.bold(c));
		note.addView(noteStatus);
		noteCard = new LinearLayout(c);
		noteCard.setOrientation(LinearLayout.VERTICAL);
		noteCard.setPadding((int) (16 * dp), (int) (14 * dp), (int) (8 * dp), (int) (4 * dp));
		noteHead = new TextView(c);
		noteHead.setTypeface(Fonts.bold(c));
		noteHead.setPadding(0, 0, (int) (8 * dp), 0);
		noteCard.addView(noteHead);
		noteText = new TextView(c);
		noteText.setTypeface(Fonts.reg(c));
		noteText.setLineSpacing(0, 1.15f);
		noteText.setPadding(0, (int) (4 * dp), (int) (8 * dp), 0);
		noteCard.addView(noteText);
		noteBtn = new Button(c);
		noteBtn.setTypeface(Fonts.bold(c));
		noteBtn.setAllCaps(false);
		noteBtn.setBackgroundColor(0);
		noteBtn.setMinHeight((int) (48 * dp));
		noteBtn.setPadding((int) (12 * dp), 0, (int) (12 * dp), 0);
		LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
		bl.gravity = Gravity.END;
		noteCard.addView(noteBtn, bl);
		noteBtn.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				if (onNote != null) onNote.run();
			}
		});
		LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
		cl.topMargin = (int) (8 * dp);
		cl.bottomMargin = (int) (14 * dp);
		note.addView(noteCard, cl);
		body.addView(note, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
		body.addView(text, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
		rich = new LinearLayout(c);
		rich.setOrientation(LinearLayout.VERTICAL);
		rich.setVisibility(GONE);
		body.addView(rich, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
		scroll.addView(body);
		// v2.341 (Viorel): the text goes down to the lower edge of the window and fades out there; the buttons float over it.
		FrameLayout mid = new FrameLayout(c);
		scroll.setClipToPadding(false);
		mid.addView(scroll, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
		fadeV = new View(c);
		fadeV.setClickable(false);
		mid.addView(fadeV, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, (int) (84 * dp), Gravity.BOTTOM));
		FrameLayout.LayoutParams rfl = new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
		rfl.bottomMargin = (int) (18 * dp);
		final LinearLayout bar = new LinearLayout(c);
		bar.setOrientation(LinearLayout.VERTICAL);
		bar.addView(row2, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
		bar.addView(row, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
		mid.addView(bar, rfl);
		bar.addOnLayoutChangeListener(new OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
				int want = (b - t) + (int) (36 * dp);
				if (scroll.getPaddingBottom() != want) scroll.post(new Runnable() {
					public void run() {
						scroll.setPadding(0, 0, 0, want0(bar));
						fadeV.getLayoutParams().height = bar.getHeight() + (int) (40 * dp);
						fadeV.requestLayout();
						fade();
					}
				});
			}
		});
		LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
		sl.topMargin = (int) (12 * dp);
		sheet.addView(mid, sl);
		size.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				if (sizer == null) return;
				// Always shows it (a second tap no longer hides it: A70 v2.20).
				sizer.show(new SizeOverlay.Listener() {
					public void sized(float s, boolean save) {
						if (sized) text.setTextSize(16 * s);
						if (sized && side != null) for (int k = 0; k < side.getChildCount(); k++) ((TextView) side.getChildAt(k)).setTextSize(16 * s);
						else if (sized && rich.getVisibility() == VISIBLE) buildNews(newsLog, newsIcons, s);
					}
				});
			}
		});
		secondary.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				cancel();
			}
		});
		primary.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				if (onPrimary != null) onPrimary.run();
			}
		});
		more.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				if (onMore != null) onMore.run();
			}
		});
		left.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				if (onLeft != null) onLeft.run();
			}
		});
		// Swiping down on the top part (handle, title, buttons' row) closes; the text scrolls.
		sheet.setOnTouchListener(new OnTouchListener() {
			public boolean onTouch(View v, MotionEvent e) {
				return swipe(e);
			}
		});
		LayoutParams sp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
		addView(sheet, sp);
		setDark(false);
	}

	/** Set by the Robolectric probe only. */
	static boolean probe;

	private View fadeV;

	/** The text fades out under the buttons; under two rows of them (v3.029) it is covered sooner. */
	private void fade() {
		int solid = ro.meteoalarm.android.core.Theme.surface(dark) | 0xFF000000, none = solid & 0x00FFFFFF;
		fadeV.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
				row2.getVisibility() == VISIBLE ? new int[] { none, solid, solid, solid } : new int[] { none, solid }));
	}

	private int want0(View row) {
		return row.getHeight() + (int) (36 * dp);
	}

	/** The buttons of ROW in one size, 16 sp or smaller, so that together they fit WIDTH pixels. */
	private void fitRow(LinearLayout row, int width) {
		if (width <= 0) return;
		float sd = getResources().getDisplayMetrics().scaledDensity;
		for (float sp = 16; ; sp -= 0.5f) {
			int pad = (int) ((sp >= 14 ? 18 : 10) * dp);
			float need = 0;
			android.graphics.Paint p = new android.graphics.Paint(primary.getPaint());
			p.setTextSize(sp * sd);
			for (int k = 0; k < row.getChildCount(); k++) {
				View v = row.getChildAt(k);
				if (v.getVisibility() == GONE || !(v instanceof Button)) continue;
				LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
				Button b = (Button) v;
				need += lp.leftMargin + lp.rightMargin + (b == size ? b.getPaddingLeft() + b.getPaddingRight() + p.measureText("Aa")
						: Math.max(p.measureText(b.getText().toString()) + 2 * pad, 0));
			}
			if (need <= width || sp <= 10) {
				for (int k = 0; k < row.getChildCount(); k++) {
					View v = row.getChildAt(k);
					if (!(v instanceof Button)) continue;
					Button b = (Button) v;
					if (Math.abs(b.getTextSize() - sp * sd) > 0.5f) b.setTextSize(sp);
					b.setMinWidth(0);
					b.setMinimumWidth(0);
					if (probe) b.setMaxLines(1); // only the Robolectric probe: it draws a single-line Button's text off its box
					else b.setSingleLine(true);
					if (b != size && b.getPaddingLeft() != pad) b.setPadding(pad, 0, pad, 0);
				}
				return;
			}
		}
	}

	private Button button(Context c) {
		Button b = new Button(c);
		b.setTypeface(Fonts.bold(c));
		b.setAllCaps(false);
		b.setTextSize(16);
		b.setTypeface(Fonts.bold(b.getContext()));
		b.setMinHeight((int) (44 * dp));
		b.setPadding((int) (18 * dp), 0, (int) (18 * dp), 0);
		return b;
	}

	private static GradientDrawable shape(int fill, int stroke, float r, float dp, boolean topOnly) {
		GradientDrawable d = new GradientDrawable();
		d.setColor(fill);
		if (stroke != 0) d.setStroke((int) (2 * dp), stroke);
		if (topOnly) d.setCornerRadii(new float[] { r, r, r, r, 0, 0, 0, 0 });
		else d.setCornerRadius(r);
		return d;
	}

	/** v5.24: the frosted glass shows the screen under the sheet's place, so it is redrawn while it moves. */
	private final android.animation.ValueAnimator.AnimatorUpdateListener redraw = new android.animation.ValueAnimator.AnimatorUpdateListener() {
		public void onAnimationUpdate(android.animation.ValueAnimator a) {
			sheet.invalidate();
		}
	};

	/** Kindle black and white, or the Claude dark colours. */
	void setDark(boolean dark) {
		this.dark = dark;
		int bg = ro.meteoalarm.android.core.Theme.surface(dark), ink = ro.meteoalarm.android.core.Theme.ink(dark), line = ro.meteoalarm.android.core.Theme.pal == 0 ? (dark ? 0xFF4A4A4A : 0xFF000000) : ro.meteoalarm.android.core.Theme.grid(dark);
		int accent = ro.meteoalarm.android.core.Theme.accent(dark);
		// v5.00 (Viorel): frosted glass, rounded top, no hard outline.
		line = Glass.edge(dark);
		bg = ro.meteoalarm.android.core.Theme.surface(dark) | 0xFF000000; // v2.341: the buttons float over the fading text, so they are solid
		// v5.24 (Viorel): the window itself is frosted glass; the screen behind it stays sharp.
		final int solid = ro.meteoalarm.android.core.Theme.surface(dark) | 0xFF000000;
		final int edge = line;
		final float rad = 26 * dp, dd = dp;
		sheet.setBackground(new android.graphics.drawable.Drawable() {
			final android.graphics.Paint pp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

			public void draw(android.graphics.Canvas c) {
				android.graphics.Rect b = getBounds();
				android.graphics.RectF r = new android.graphics.RectF(b.left, b.top, b.right, b.bottom + rad + 200 * dd);
				pp.setStyle(android.graphics.Paint.Style.FILL);
				pp.setColor(solid);
				c.drawRoundRect(r, rad, rad, pp);
				pp.setStyle(android.graphics.Paint.Style.STROKE);
				pp.setStrokeWidth(Math.max(1, dd));
				pp.setColor(edge);
				c.drawRoundRect(new android.graphics.RectF(r.left + dd / 2, r.top + dd / 2, r.right - dd / 2, r.bottom), rad, rad, pp);
			}

			public void setAlpha(int a) {
			}

			public void setColorFilter(android.graphics.ColorFilter f) {
			}

			public int getOpacity() {
				return android.graphics.PixelFormat.OPAQUE;
			}
		});
		fade();
		sheet.findViewWithTag("handle").setBackground(shape(ro.meteoalarm.android.core.Theme.veil(dark, 0.3f), 0, 2 * dp, dp, false));
		title.setTextColor(ink);
		closeX.setBackground(Glass.closeIcon(dark, dp));
		text.setTextColor(ro.meteoalarm.android.core.Theme.dim(dark)); // v2.220: the theme's colour
		scroll.setBackgroundColor(0);
		primary.setBackground(shape(ro.meteoalarm.android.core.Theme.pastel(dark), 0, 22 * dp, dp, false)); // v2.150 (Viorel): pastel
		primary.setTextColor(ro.meteoalarm.android.core.Theme.onPastel(dark));
		secondary.setBackground(shape(bg, line, 22 * dp, dp, false));
		secondary.setTextColor(ink);
		left.setBackground(shape(bg, line, 22 * dp, dp, false));
		left.setTextColor(ink);
		more.setBackground(shape(bg, line, 22 * dp, dp, false));
		more.setTextColor(ink);
		size.setBackground(shape(bg, line, 22 * dp, dp, false));
		size.setTextColor(ink);
		// v2.288 (Viorel, A54 11.12: the text above the card unreadable): the colours of "Ce e nou" are chosen when it is built, so a change of theme builds it again.
		if (rich != null && side == null && newsLog != null && rich.getVisibility() == VISIBLE) buildNews(newsLog, newsIcons, sized ? TextSize.get(getContext()) : 1);
	}

	/** The text-size bar over every window (made by MainActivity). */
	void setSizer(SizeOverlay o) {
		sizer = o;
	}

	/**
	 * The "Aa" button (Viorel 2026-11-04, v2.12) next to the right buttons, which shows the
	 * text-size bar on the left of the screen, or none; the text in the saved size, or the usual one.
	 */
	void sizeBar(boolean on) {
		sized = on;
		size.setVisibility(on ? VISIBLE : GONE);
		text.setTextSize(16 * (on ? TextSize.get(getContext()) : 1));
		if (!on && sizer != null) sizer.hide();
	}

	boolean isOpen() {
		return open;
	}

	private int taps;
	private long tapAt;

	/** RUN after 7 taps on the title within a few seconds (null: none; the title then swipes like the rest). */
	void titleTaps(final Runnable run) {
		taps = 0;
		if (run == null) {
			title.setOnClickListener(null);
			title.setClickable(false);
			return;
		}
		title.setOnClickListener(new OnClickListener() {
			public void onClick(View v) {
				long now = System.currentTimeMillis();
				taps = now - tapAt < 1500 ? taps + 1 : 1;
				tapAt = now;
				if (taps >= 7) {
					taps = 0;
					run.run();
				}
			}
		});
	}

	boolean isCancelable() {
		return cancelable;
	}

	/**
	 * Opens (sliding up) or updates the window. PRIMARY null: only the close button. CLOSE null:
	 * only the primary button, and the window closes only through it (no tap above, swipe or Back).
	 */
	void show(String t, String msg, String primaryLabel, Runnable action, String closeLabel) {
		show(t, msg, primaryLabel, action, closeLabel, null);
	}

	/**
	 * As above; CLOSED runs when the window is closed without the primary button (the close
	 * button, a tap above, a swipe or Back), instead of closing it: it usually shows another text.
	 */
	void show(String t, String msg, String primaryLabel, Runnable action, String closeLabel, Runnable closed) {
		if (about != null) head.removeView(about);
		about = null;
		onClose = closed;
		title.setText(t);
		titleTaps(null);
		text.setText(msg);
		text.setVisibility(VISIBLE);
		rich.setVisibility(GONE);
		side = null;
		scroll.scrollTo(0, 0);
		scroll.getLayoutParams().height = LayoutParams.WRAP_CONTENT;
		scroll.requestLayout();
		left.setVisibility(GONE);
		onLeft = null;
		noDetails();
		note.setVisibility(GONE);
		onNote = null;
		sizeUp(false);
		sizeBar(false);
		cancelable = closeLabel != null;
		closeX.setContentDescription(closeLabel);
		closeX.setVisibility(cancelable ? VISIBLE : GONE);
		// Only "Close": the X does it (v5.00); with an action the Close button stays next to it.
		secondary.setVisibility(closeLabel == null || primaryLabel == null ? GONE : VISIBLE);
		if (closeLabel != null) secondary.setText(closeLabel);
		onPrimary = action;
		((LinearLayout.LayoutParams) size.getLayoutParams()).rightMargin = secondary.getVisibility() == VISIBLE || primaryLabel != null ? (int) (8 * dp) : 0; // the Aa lines up with the X above
		primary.setVisibility(primaryLabel == null ? GONE : VISIBLE);
		if (primaryLabel != null) primary.setText(primaryLabel);
		if (open) return;
		open = true;
		setVisibility(VISIBLE);
		bringToFront(); // v5.00: above the Settings window too
		scrim.setAlpha(0);
		scrim.animate().alpha(1).setDuration(220).start();
		sheet.post(new Runnable() {
			public void run() {
				sheet.setTranslationY(sheet.getHeight());
				sheet.animate().translationY(0).setDuration(260).setUpdateListener(redraw).start();
			}
		});
	}

	void setMessage(String msg) {
		text.setText(msg);
	}

	/**
	 * v2.232 (Viorel 2026-11-30, as KoLib 3.6): above the text, STATUS in bold and a box with HEAD,
	 * TEXT and a button BUTTON on its right (ACTION); after show, which removes it. STATUS or the
	 * box may be null. The colours are the theme's (the button in its own colour), the sizes the Aa's.
	 */
	void note(String status, String head, String body, String button, Runnable action) {
		Context c = getContext();
		float z = TextSize.get(c);
		int ink = ro.meteoalarm.android.core.Theme.ink(dark), dim = ro.meteoalarm.android.core.Theme.dim(dark);
		noteStatus.setVisibility(status == null ? GONE : VISIBLE);
		noteStatus.setText(status);
		noteStatus.setTextColor(ink);
		TextSize.size(noteStatus, 17, z);
		noteCard.setVisibility(head == null ? GONE : VISIBLE);
		noteCard.setBackground(shape(ro.meteoalarm.android.core.Theme.card(dark), Glass.edge(dark), 16 * dp, dp, false));
		noteHead.setText(head);
		noteHead.setTextColor(ink);
		TextSize.size(noteHead, 17, z);
		noteText.setText(body);
		noteText.setTextColor(dim);
		TextSize.size(noteText, 15, z);
		noteBtn.setText(button);
		noteBtn.setTextColor(ro.meteoalarm.android.core.Theme.swatch(ro.meteoalarm.android.core.Theme.pal, dark));
		TextSize.size(noteBtn, 16, z);
		noteBtn.setVisibility(button == null ? GONE : VISIBLE);
		onNote = action;
		note.setVisibility(VISIBLE);
	}

	/** v2.349: after show, PARTS side by side instead of the text (one part: a plain column). */
	void columns(CharSequence[] parts) {
		Context c = getContext();
		float z = sized ? TextSize.get(c) : 1;
		text.setVisibility(GONE);
		rich.removeAllViews();
		rich.setVisibility(VISIBLE);
		side = new LinearLayout(c);
		side.setBaselineAligned(false);
		for (int k = 0; k < parts.length; k++) {
			TextView t = new TextView(c);
			t.setTypeface(Fonts.reg(c));
			t.setTextSize(16 * z);
			t.setLineSpacing(0, 1.15f);
			t.setTextColor(ro.meteoalarm.android.core.Theme.dim(dark));
			t.setText(parts[k]);
			LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
			if (k > 0) p.leftMargin = (int) (24 * dp);
			side.addView(t, p);
		}
		rich.addView(side, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
	}

	/** The columns of columns() while they show (null otherwise). */
	private LinearLayout side;

	/** Takes the box of note() away (the change log is shown in the same window). */
	void noNote() {
		note.setVisibility(GONE);
	}

	/** A button on the left of the row (after show, which removes it). */
	void setLeft(String label, Runnable action) {
		left.setText(label);
		left.setVisibility(VISIBLE);
		onLeft = action;
		placeMore();
	}

	/** v3.029: the button "Detalii" (OPEN: "Ascunde detaliile"), which runs TOGGLE; after show, which removes it. */
	void details(boolean open, Runnable toggle) {
		more.setText(open ? ro.meteoalarm.android.core.Tr.t("Hide details", "Ascunde detaliile") : ro.meteoalarm.android.core.Tr.t("Details", "Detalii"));
		more.setVisibility(VISIBLE);
		onMore = toggle;
		placeMore();
	}

	private void noDetails() {
		more.setVisibility(GONE);
		row2.setVisibility(GONE);
		onMore = null;
	}

	private LinearLayout.LayoutParams moreParams() {
		LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
		p.rightMargin = (int) (8 * dp);
		return p;
	}

	/**
	 * "Detalii" goes with the other buttons when they all fit at 13 sp or more, else on a line of its own above
	 * them; the left button joins it there when the rest still do not fit (German "Diese Version überspringen", 320 dp).
	 */
	private void placeMore() {
		placeMore(getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels);
	}

	private void placeMore(int window) {
		if (window <= 0) return;
		int width = window - sheet.getPaddingLeft() - sheet.getPaddingRight();
		boolean details = more.getVisibility() == VISIBLE, leftOn = left.getVisibility() == VISIBLE;
		// The longer of the two labels, so the button does not jump when tapped.
		float detailsNeed = !details ? 0 : Math.max(width13(ro.meteoalarm.android.core.Tr.t("Hide details", "Ascunde detaliile"), 13),
				width13(ro.meteoalarm.android.core.Tr.t("Details", "Detalii"), 13)) + 30 * dp;
		boolean moreUp = details && need(13, leftOn) + detailsNeed > width;
		boolean leftUp = leftOn && need(11, true) > width;
		if (leftUp) moreUp = details;
		move(left, leftUp ? row2 : row, 0, leftUp ? moreParams() : new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
		move(more, moreUp ? row2 : row, moreUp ? row2.getChildCount() - (more.getParent() == row2 ? 1 : 0) : -1, moreParams());
		// Both up there and too wide side by side: one under the other.
		int way = leftUp && moreUp && width13(left.getText().toString(), 16) + detailsNeed + 40 * dp > width ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL;
		if (row2.getOrientation() != way) row2.setOrientation(way);
		((LinearLayout.LayoutParams) left.getLayoutParams()).bottomMargin = leftUp && way == LinearLayout.VERTICAL ? (int) (8 * dp) : 0;
		((LinearLayout.LayoutParams) left.getLayoutParams()).rightMargin = leftUp && way == LinearLayout.HORIZONTAL ? (int) (8 * dp) : 0;
		if (leftUp) ((LinearLayout.LayoutParams) left.getLayoutParams()).gravity = Gravity.END;
		((LinearLayout.LayoutParams) more.getLayoutParams()).gravity = way == LinearLayout.VERTICAL ? Gravity.END : -1;
		int up = moreUp && details || leftUp ? VISIBLE : GONE;
		if (row2.getVisibility() != up) row2.setVisibility(up);
	}

	private void move(Button b, LinearLayout to, int at, LinearLayout.LayoutParams p) {
		if (b.getParent() == to) return;
		((LinearLayout) b.getParent()).removeView(b);
		to.addView(b, at < 0 ? to.indexOfChild(size) : at, p);
	}

	private float width13(String label, int sp) {
		android.graphics.Paint p = new android.graphics.Paint(primary.getPaint());
		p.setTextSize(sp * getResources().getDisplayMetrics().scaledDensity);
		return p.measureText(label);
	}

	/** The width the buttons of the row need at SP, without "Detalii" (LEFT_TOO: with the left one). */
	private float need(int sp, boolean leftToo) {
		float need = 0;
		for (Button b : new Button[] { left, size, secondary, primary }) {
			if (b.getVisibility() != VISIBLE || b == left && !leftToo || b == size && b.getParent() != row) continue;
			LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) b.getLayoutParams();
			need += lp.leftMargin + lp.rightMargin + (b == size ? width13("Aa", sp) + 20 * dp : width13(b.getText().toString(), sp) + (sp >= 13 ? 22 : 20) * dp);
		}
		return need;
	}

	/** Before the children are measured: a turned screen puts "Detalii" where it fits. */
	@Override
	protected void onMeasure(int ws, int hs) {
		placeMore(MeasureSpec.getSize(ws));
		super.onMeasure(ws, hs);
	}

	/** v3.029.01 (Viorel): in About › What's new "Aa" sits at the top, opposite the title, so the two buttons below fit on one line. */
	private void sizeUp(boolean up) {
		if (size.getParent() == (up ? head : row)) return;
		((android.view.ViewGroup) size.getParent()).removeView(size);
		LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, up ? (int) (40 * dp) : LayoutParams.WRAP_CONTENT);
		p.leftMargin = (int) ((up ? 10 : 6) * dp);
		p.rightMargin = up ? 0 : (int) (8 * dp);
		if (up) {
			size.setTextSize(16);
			size.setMinHeight(0);
			size.setMinimumHeight(0);
			head.addView(size, head.indexOfChild(closeX), p);
		} else {
			size.setMinHeight((int) (44 * dp));
			row.addView(size, row.indexOfChild(secondary), p);
		}
	}

	/** v3.029: the version before the last update, for the short text of "Ce e nou". */
	void newsSince(String from) {
		newsFrom = from;
	}

	/** Other text and title in the same window: its size stays, the new text scrolls from the top. */
	void replace(String t, String msg) {
		int h = scroll.getHeight();
		if (h > 0) scroll.getLayoutParams().height = h;
		title.setText(t);
		text.setText(msg);
		text.setVisibility(VISIBLE);
		rich.setVisibility(GONE);
		side = null;
		noDetails();
		sizeUp(false);
		scroll.scrollTo(0, 0);
		scroll.requestLayout();
	}

	/** As replace, for the change log: the current version drawn as in mockup 1, the older ones as rows that open. */
	void replaceNews(String t, String log, Icons icons) {
		int h = scroll.getHeight();
		if (h > 0) scroll.getLayoutParams().height = h;
		title.setText(t);
		newsIntro = null;
		fullNews = false;
		sizeUp(true);
		buildNews(log, icons, sized ? TextSize.get(getContext()) : 1);
		scroll.scrollTo(0, 0);
		scroll.requestLayout();
	}

	/** After show (with the Aa bar): INTRO, then LOG drawn as in replaceNews. */
	void news(String intro, String log, Icons icons) {
		newsIntro = intro;
		fullNews = false;
		buildNews(log, icons, sized ? TextSize.get(getContext()) : 1);
	}

	/**
	 * v2.242: the first block of LOG: line 1 the version, "» " the short summary (in a box with a
	 * line in the theme's colour), "@key AREA" an area with its icon, "- " its items, "= " the
	 * closing line; lines between the areas. Each older block is a row that opens its text.
	 */
	private void buildNews(String log, Icons icons, float z) {
		newsLog = log;
		newsIcons = icons;
		side = null;
		String[] blocks = log.split("\n\\s*\n");
		String[] first = blocks[0].split("\n");
		ro.meteoalarm.android.core.News.Short brief = ro.meteoalarm.android.core.News.shortText(first, newsFrom);
		if (brief != null) first = brief.rest;
		if (first.length < 2 || !first[1].startsWith("» ")) {
			text.setText(log);
			text.setVisibility(VISIBLE);
			rich.setVisibility(GONE);
			return;
		}
		Context c = getContext();
		text.setVisibility(GONE);
		rich.removeAllViews();
		rich.setVisibility(VISIBLE);
		int dim = ro.meteoalarm.android.core.Theme.dim(dark);
		int dd = -1;
		for (int k = 2; k < first.length; k++) if (first[k].startsWith("»» ")) {
			dd = k;
			break;
		}
		if (brief != null) {
			buildShort(c, first[0], brief, icons, z);
			details(fullNews, new Runnable() {
				public void run() {
					fullNews = !fullNews;
					buildNews(newsLog, newsIcons, sized ? TextSize.get(getContext()) : 1);
					if (!fullNews) scroll.scrollTo(0, 0);
					// Opened: the full list comes into view (the short card can fill a small screen).
					else scroll.post(new Runnable() {
						public void run() {
							if (rich.getChildCount() > 1) scroll.smoothScrollTo(0, Math.max(0, rich.getTop() + rich.getChildAt(1).getTop() - (int) (48 * dp)));
						}
					});
				}
			});
		} else noDetails();
		// v3.029: with the short text, the hint about updates comes last, so the full list starts right under the card.
		if (brief == null) intro(c, z);
		else if (!fullNews) {
			intro(c, z);
			return;
		}
		// v2.284 (Viorel 01.12, machete-ce-e-nou-v2284): "»@key Name|text" lines after the summary are its rows.
		int n1 = 2;
		while (n1 < first.length && first[n1].startsWith("»@")) n1++;
		String[] rows = new String[n1 - 2];
		System.arraycopy(first, 2, rows, 0, rows.length);
		LinearLayout sb = summary(c, brief != null ? null : first[0], first[1].substring(2), z, rows, icons);
		LinearLayout.LayoutParams sp0 = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
		sp0.bottomMargin = (int) (8 * dp);
		rich.addView(sb, sp0);
		if (dd > 0) buildDetails(c, first, dd, icons, z);
		else areas(c, rich, first, n1, icons, z);
		olderBlocks(c, blocks, icons, z, dim);
		if (brief != null) intro(c, z);
	}

	private void intro(Context c, float z) {
		if (newsIntro == null) return;
		// v2.288: ink at 80%, not the "dim" colour of the theme before it was applied (contrast about 2:1 on the dark sheet).
		int ink0 = ro.meteoalarm.android.core.Theme.ink(dark);
		TextView in = label(c, newsIntro, (ink0 & 0xFFFFFF) | 0xCC000000, 16 * z, false);
		in.setPadding(0, (int) (6 * dp), 0, (int) (14 * dp));
		rich.addView(in);
	}

	private void olderBlocks(Context c, String[] blocks, Icons icons, float z, int dim) {
		// v2.250: the older versions: a row each (at least 48 dp high), a tap opens or closes the
		// same layout as above (summary box, areas with icons, items, closing line).
		for (int k = 1; k < blocks.length; k++) {
			String b = blocks[k].trim();
			if (b.length() == 0) continue;
			String[] ls = b.split("\n");
			final String name = ls[0].replace(" (", " · ").replace(")", "");
			rich.addView(rule(c));
			final TextView row = label(c, name + "  ›", dim, 16 * z, false);
			row.setMinHeight((int) (48 * dp));
			row.setGravity(Gravity.CENTER_VERTICAL);
			final LinearLayout more = new LinearLayout(c);
			more.setOrientation(LinearLayout.VERTICAL);
			more.setPadding(0, 0, 0, (int) (12 * dp));
			int from = 1;
			if (ls.length > 1 && ls[1].startsWith("» ")) {
				more.addView(summary(c, null, ls[1].substring(2), z, null, null), new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
				from = 2;
			}
			areas(c, more, ls, from, icons, z);
			more.setVisibility(GONE);
			row.setOnClickListener(new OnClickListener() {
				public void onClick(View v) {
					boolean open = more.getVisibility() != VISIBLE;
					more.setVisibility(open ? VISIBLE : GONE);
					row.setText(name + (open ? "  ⌄" : "  ›"));
				}
			});
			rich.addView(row, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
			rich.addView(more, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
		}
	}

	/** v3.029: the short text: the version, at most three new functions and the generic lines. */
	private void buildShort(Context c, String head, ro.meteoalarm.android.core.News.Short brief, Icons icons, float z) {
		int ink = ro.meteoalarm.android.core.Theme.ink(dark), tint = ro.meteoalarm.android.core.Theme.tint(dark);
		String[] rows = new String[brief.features.size()];
		for (int k = 0; k < rows.length; k++) rows[k] = "»" + brief.features.get(k);
		String lead = rows.length > 0 ? ro.meteoalarm.android.core.Tr.t("New features", "Funcții noi") : ro.meteoalarm.android.core.Tr.t("Improvements", "Îmbunătățiri");
		LinearLayout sb;
		if (rows.length > 0) sb = summary(c, head, lead, z, rows, icons);
		else sb = summary(c, head, lead, z, new String[0], icons);
		if (rows.length > 0) {
			TextView t = (TextView) sb.getChildAt(1);
			t.setTypeface(Fonts.bold(c));
			t.setTextColor(tint);
			t.setTextSize(16.5f * z);
			if (!brief.improvements.isEmpty()) {
				sb.addView(rule(c));
				TextView h = label(c, ro.meteoalarm.android.core.Tr.t("Improvements", "Îmbunătățiri"), tint, 16.5f * z, true);
				h.setPadding(0, (int) (10 * dp), 0, 0);
				sb.addView(h);
			}
		}
		for (String line : brief.improvements) {
			TextView d = label(c, "• " + line, ink, 15.5f * z, false);
			d.setPadding(0, (int) (6 * dp), 0, 0);
			sb.addView(d);
		}
		LinearLayout.LayoutParams sp0 = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
		sp0.bottomMargin = (int) (8 * dp);
		rich.addView(sb, sp0);
	}

	/** v2.288: the details: what moved ("»~ Name|Before: …|Now: …"), then everything new since the last big version. */
	private void buildDetails(Context c, String[] first, int dd, Icons icons, float z) {
		int ink = ro.meteoalarm.android.core.Theme.ink(dark), dim = ro.meteoalarm.android.core.Theme.dim(dark), acc = ro.meteoalarm.android.core.Theme.tint(dark);
		// What moved, was removed or was made better: a card with "Before → now" lines.
		java.util.List<String[]> moves = new java.util.ArrayList<String[]>();
		for (int k = 2; k < dd; k++) if (first[k].startsWith("»~ ")) moves.add(first[k].substring(3).split("\\|", -1));
		if (!moves.isEmpty()) {
			LinearLayout box = new LinearLayout(c);
			box.setOrientation(LinearLayout.VERTICAL);
			android.graphics.drawable.LayerDrawable bg = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[] {
					shape(ro.meteoalarm.android.core.Theme.swatch(ro.meteoalarm.android.core.Theme.pal, dark), 0, 16 * dp, dp, false), shape(ro.meteoalarm.android.core.Theme.card(dark), 0, 16 * dp, dp, false) });
			bg.setLayerInset(1, (int) (4 * dp), 0, 0, 0);
			box.setBackground(bg);
			box.setPadding((int) (20 * dp), (int) (8 * dp), (int) (14 * dp), (int) (8 * dp));
			for (int k = 0; k < moves.size(); k++) {
				String[] m = moves.get(k);
				if (k > 0) box.addView(rule(c));
				LinearLayout col = new LinearLayout(c);
				col.setOrientation(LinearLayout.VERTICAL);
				col.setPadding(0, (int) (9 * dp), 0, (int) (9 * dp));
				col.addView(label(c, m[0], ink, 16 * z, true));
				for (int j = 1; j < m.length; j++) {
					TextView t = label(c, m[j], ink, 15 * z, false);
					t.setPadding(0, (int) (2 * dp), 0, 0);
					col.addView(t);
				}
				box.addView(col);
			}
			LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
			bp.bottomMargin = (int) (12 * dp);
			rich.addView(box, bp);
		}
		int n1 = dd + 1;
		while (n1 < first.length && first[n1].startsWith("»»@")) n1++;
		String[] rows = new String[n1 - dd - 1];
		for (int k = 0; k < rows.length; k++) rows[k] = first[dd + 1 + k].substring(1);
		LinearLayout sb = summary(c, null, first[dd].substring(3), z, rows, icons);
		LinearLayout.LayoutParams sp0 = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
		sp0.bottomMargin = (int) (8 * dp);
		rich.addView(sb, sp0);
		areas(c, rich, first, n1, icons, z);
	}

	/**
	 * The summary box: a rounded card over a slightly larger one in the theme's colour (the line on its left).
	 * v2.284 (Viorel 01.12): with ROWS ("»@key Name|text"), HEAD "Version… · date" shows the version in bold
	 * with the date in a pill at the right, SUM is a short dim lead and each row is an icon, the area's name
	 * in bold and one plain sentence, with thin lines between them.
	 */
	private LinearLayout summary(Context c, String head, String sum, float z, String[] rows, Icons icons) {
		int ink = ro.meteoalarm.android.core.Theme.ink(dark), dim = ro.meteoalarm.android.core.Theme.dim(dark);
		int acc = ro.meteoalarm.android.core.Theme.swatch(ro.meteoalarm.android.core.Theme.pal, dark);
		int tint = ro.meteoalarm.android.core.Theme.tint(dark);
		LinearLayout box = new LinearLayout(c);
		box.setOrientation(LinearLayout.VERTICAL);
		android.graphics.drawable.LayerDrawable bg = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[] {
				shape(acc, 0, 16 * dp, dp, false), shape(ro.meteoalarm.android.core.Theme.card(dark), 0, 16 * dp, dp, false) });
		bg.setLayerInset(1, (int) (4 * dp), 0, 0, 0);
		box.setBackground(bg);
		box.setPadding((int) (20 * dp), (int) (12 * dp), (int) (14 * dp), (int) (14 * dp));
		if (rows == null) {
			if (head != null) box.addView(label(c, head, dim, 14 * z, false));
			TextView t = label(c, sum, ink, (head != null ? 18 : 16.5f) * z, true);
			if (head != null) t.setPadding(0, (int) (4 * dp), 0, 0);
			box.addView(t);
			return box;
		}
		if (head != null) {
			int dot = head.lastIndexOf(" · ");
			LinearLayout hr = new LinearLayout(c);
			hr.setGravity(Gravity.CENTER_VERTICAL);
			TextView v = label(c, dot > 0 ? head.substring(0, dot) : head, ink, 17 * z, true);
			hr.addView(v, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
			if (dot > 0) {
				TextView d = label(c, head.substring(dot + 3), dim, 13 * z, false);
				d.setPadding((int) (9 * dp), (int) (2 * dp), (int) (9 * dp), (int) (2 * dp));
				d.setBackground(shape(ro.meteoalarm.android.core.Theme.mix(ro.meteoalarm.android.core.Theme.card(dark), dim, 0.16f), 0, 10 * dp, dp, false));
				LinearLayout.LayoutParams dp0 = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
				dp0.leftMargin = (int) (8 * dp);
				hr.addView(d, dp0);
			}
			box.addView(hr);
		}
		TextView lead = label(c, sum, dim, 14 * z, false);
		lead.setPadding(0, (int) (4 * dp), 0, (int) (8 * dp));
		box.addView(lead);
		for (String r : rows) {
			String l = r.substring(2).trim();
			int sp = l.indexOf(' '), bar = l.indexOf('|');
			String key = sp < 0 ? l : l.substring(0, sp);
			String name = sp < 0 ? "" : bar > sp ? l.substring(sp + 1, bar).trim() : l.substring(sp + 1).trim();
			String txt = bar > 0 ? l.substring(bar + 1).trim() : "";
			box.addView(rule(c));
			LinearLayout row = new LinearLayout(c);
			row.setPadding(0, (int) (9 * dp), 0, (int) (9 * dp));
			android.widget.ImageView ic = new android.widget.ImageView(c);
			android.graphics.Bitmap b = icons == null ? null : icons.get(key);
			if (b != null) ic.setImageBitmap(b);
			ic.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
			int pad = (int) (7 * dp);
			ic.setPadding(pad, pad, pad, pad);
			GradientDrawable disc = new GradientDrawable();
			disc.setShape(GradientDrawable.OVAL);
			disc.setColor(ro.meteoalarm.android.core.Theme.mix(ro.meteoalarm.android.core.Theme.card(dark), tint, 0.14f));
			ic.setBackground(disc);
			LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams((int) (34 * dp), (int) (34 * dp));
			ip.rightMargin = (int) (12 * dp);
			row.addView(ic, ip);
			LinearLayout col = new LinearLayout(c);
			col.setOrientation(LinearLayout.VERTICAL);
			col.addView(label(c, name, tint, 15.5f * z, true));
			if (txt.length() > 0) {
				TextView t = label(c, txt, ink, 15 * z, false);
				t.setPadding(0, (int) (2 * dp), 0, 0);
				col.addView(t);
			}
			row.addView(col, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
			box.addView(row);
		}
		return box;
	}

	/** LINES from FROM into INTO: "@key AREA" (icon + title), "- " items (under the area, or in a plain column), "= " the closing line. */
	private void areas(Context c, LinearLayout into, String[] lines, int from, Icons icons, float z) {
		int ink = ro.meteoalarm.android.core.Theme.ink(dark), dim = ro.meteoalarm.android.core.Theme.dim(dark);
		int head = ro.meteoalarm.android.core.Theme.tint(dark);
		LinearLayout col = null;
		boolean area = false;
		for (int k = from; k < lines.length; k++) {
			String line = lines[k].trim();
			if (line.startsWith("@")) {
				int sp = line.indexOf(' ');
				if (area || col != null) into.addView(rule(c));
				area = true;
				LinearLayout row = new LinearLayout(c);
				row.setPadding(0, (int) (12 * dp), 0, (int) (12 * dp));
				android.widget.ImageView ic = new android.widget.ImageView(c);
				android.graphics.Bitmap b = icons == null ? null : icons.get(line.substring(1, sp < 0 ? line.length() : sp));
				if (b != null) ic.setImageBitmap(b);
				ic.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
				int pad = (int) (9 * dp);
				ic.setPadding(pad, pad, pad, pad);
				GradientDrawable ring = new GradientDrawable();
				ring.setShape(GradientDrawable.OVAL);
				ring.setStroke((int) (1.5f * dp), head);
				ic.setBackground(ring);
				LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams((int) (44 * dp), (int) (44 * dp));
				ip.rightMargin = (int) (14 * dp);
				row.addView(ic, ip);
				col = new LinearLayout(c);
				col.setOrientation(LinearLayout.VERTICAL);
				TextView h = label(c, sp < 0 ? "" : line.substring(sp + 1), head, 13.5f * z, true);
				h.setLetterSpacing(0.1f);
				col.addView(h);
				row.addView(col, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
				into.addView(row);
			} else if (line.startsWith("- ")) {
				if (col == null) {
					col = new LinearLayout(c);
					col.setOrientation(LinearLayout.VERTICAL);
					col.setPadding(0, (int) (9 * dp), 0, (int) (9 * dp));
					into.addView(col);
				}
				TextView it = label(c, (area ? "" : "• ") + line.substring(2), ink, 16 * z, false);
				it.setPadding(0, (int) (3 * dp), 0, 0);
				col.addView(it);
			} else if (line.startsWith("= ")) {
				into.addView(rule(c));
				TextView g = label(c, line.substring(2), dim, 15 * z, false);
				g.setPadding(0, (int) (12 * dp), 0, (int) (12 * dp));
				into.addView(g);
			} else if (line.length() > 0) {
				// An older line in no known form: kept as plain text.
				into.addView(label(c, line, dim, 15 * z, false));
			}
		}
	}

	private TextView label(Context c, String s, int colour, float sp, boolean bold) {
		TextView t = new TextView(c);
		t.setText(s);
		t.setTextColor(colour);
		t.setTextSize(sp);
		t.setTypeface(bold ? Fonts.bold(c) : Fonts.reg(c));
		t.setLineSpacing(0, 1.15f);
		return t;
	}

	/** A thin line between the areas. */
	private View rule(Context c) {
		View v = new View(c);
		v.setBackgroundColor(Glass.edge(dark));
		v.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Math.max(1, (int) dp)));
		return v;
	}

	/** Closed by the user (not through the primary button): CLOSED if set, else it slides down. */
	void cancel() {
		Runnable r = onClose;
		onClose = null;
		if (r != null) {
			sheet.animate().translationY(0).setDuration(120).setUpdateListener(redraw).start();
			r.run();
		} else hide();
	}

	/** Closes, sliding down. */
	void hide() {
		onClose = null;
		if (!open) return;
		open = false;
		if (sizer != null) sizer.hide();
		scrim.animate().alpha(0).setDuration(200).start();
		sheet.animate().translationY(sheet.getHeight()).setDuration(220).setUpdateListener(redraw).withEndAction(new Runnable() {
			public void run() {
				setVisibility(GONE);
			}
		}).start();
	}

	/** The window follows a downward swipe; past a quarter of its height it closes, else it springs back. */
	private boolean swipe(MotionEvent e) {
		switch (e.getActionMasked()) {
		case MotionEvent.ACTION_DOWN:
			downY = e.getRawY();
			return cancelable;
		case MotionEvent.ACTION_MOVE:
			sheet.setTranslationY(Math.max(0, e.getRawY() - downY));
			sheet.invalidate();
			return true;
		case MotionEvent.ACTION_UP:
		case MotionEvent.ACTION_CANCEL:
			if (sheet.getTranslationY() > sheet.getHeight() / 4f) cancel();
			else sheet.animate().translationY(0).setDuration(150).setUpdateListener(redraw).start();
			return true;
		}
		return false;
	}
}
