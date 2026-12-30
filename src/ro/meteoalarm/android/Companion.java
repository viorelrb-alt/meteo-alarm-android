package ro.meteoalarm.android;

import android.content.Context;
import android.content.SharedPreferences;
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
 * A round book of 64 dp, over every Farmer page, that the finger can move; a touch opens a small panel that asks what the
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
	}

	static final String PREF = "companion";
	static final int BOOK_DP = 64, MARGIN_DP = 10;

	static boolean on(Context c) {
		return Fetcher.prefs(c).getBoolean(PREF, true);
	}

	static void set(Context c, boolean v) {
		Fetcher.prefs(c).edit().putBoolean(PREF, v).apply();
	}

	private final Context ctx;
	private final Host host;
	private final boolean dark;
	private final float dp;
	private final Layer layer;
	private final Book book;
	private final LinearLayout panel;
	private final TextView title;
	private final LinearLayout body;
	private final ScrollView scroll;
	private boolean open;
	/** The farmer has opened a window by the companion's way: after "Salvează" it asks what else. */
	boolean waiting;
	private final int card, ink, dim, accent, line;
	private float fx, fy;

	Companion(Context ctx, FrameLayout parent, boolean dark, Host host) {
		this.ctx = ctx;
		this.host = host;
		this.dark = dark;
		dp = ctx.getResources().getDisplayMetrics().density;
		card = ro.meteoalarm.android.core.Theme.card(dark);
		ink = ro.meteoalarm.android.core.Theme.ink(dark);
		dim = ro.meteoalarm.android.core.Theme.dim(dark);
		accent = ro.meteoalarm.android.core.Theme.accent(dark);
		line = ro.meteoalarm.android.core.Theme.line(dark);
		SharedPreferences sp = Fetcher.prefs(ctx);
		fx = sp.getFloat("cmpX", 0f);
		fy = sp.getFloat("cmpY", 0.72f);
		layer = new Layer(ctx);
		layer.setClipChildren(false);
		panel = new LinearLayout(ctx);
		panel.setOrientation(LinearLayout.VERTICAL);
		GradientDrawable bg = new GradientDrawable();
		bg.setColor(card);
		bg.setCornerRadius(px(16));
		bg.setStroke(Math.max(1, px(1)), line);
		panel.setBackground(bg);
		panel.setPadding(px(14), px(10), px(14), px(12));
		panel.setElevation(px(8));
		LinearLayout head = new LinearLayout(ctx);
		head.setOrientation(LinearLayout.HORIZONTAL);
		head.setGravity(Gravity.CENTER_VERTICAL);
		title = text("", 15, ink, true);
		head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
		TextView min = button("–", false);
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
		panel.setVisibility(View.GONE);
		book = new Book(ctx);
		layer.addView(panel);
		layer.addView(book);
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

	/** The round book, 64 dp whatever the text size. */
	private final class Book extends View {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final Path path = new Path();
		private float dx, dy, downX, downY;
		private boolean moved, down;
		private long downAt;

		Book(Context c) {
			super(c);
			setContentDescription(Tr.t("Guide: touch to open, hold and drag to move", "Ghid: atinge ca să deschizi, ține apăsat și trage ca să muți"));
			setElevation(px(6));
		}

		@Override
		protected void onDraw(Canvas c) {
			float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2f - px(2);
			p.setStyle(Paint.Style.FILL);
			p.setColor(accent);
			c.drawCircle(w / 2, h / 2, r, p);
			// the open book, whole inside the circle: two pages and a spine
			int paper = dark ? 0xFF10161C : 0xFFFFFFFF;
			float bw = r * 1.15f, bh = r * 0.8f, l = w / 2 - bw / 2, t = h / 2 - bh / 2;
			RectF left = new RectF(l, t, w / 2 - px(1), t + bh), right = new RectF(w / 2 + px(1), t, l + bw, t + bh);
			p.setColor(paper);
			c.drawRoundRect(left, px(3), px(3), p);
			c.drawRoundRect(right, px(3), px(3), p);
			p.setColor(accent);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(Math.max(1.5f, px(1.5f)));
			for (int i = 1; i <= 3; i++) {
				float y = t + bh * i / 4f;
				c.drawLine(left.left + px(5), y, left.right - px(4), y, p);
				c.drawLine(right.left + px(4), y, right.right - px(5), y, p);
			}
			p.setStyle(Paint.Style.FILL);
		}

		@Override
		public boolean onTouchEvent(MotionEvent e) {
			switch (e.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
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
				if (moved) save();
				else if (open) close();
				else openMenu();
				return true;
			case MotionEvent.ACTION_CANCEL:
				down = false;
				if (moved) save();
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
			return px(BOOK_DP);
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
			return Math.max(left(), Math.min(x, right() - bookPx()));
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
			int pw = land ? Math.min(availW, Math.min(px(360), Math.round(availW * 0.5f))) : Math.min(availW, px(420));
			int ph = Math.round(availH * (land ? 1f : (big() ? 0.5f : 0.6f)));
			panel.measure(MeasureSpec.makeMeasureSpec(pw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ph, MeasureSpec.AT_MOST));
		}

		@Override
		protected void onLayout(boolean ch, int l, int t, int r, int b) {
			int w = r - l, h = b - t, bp = bookPx();
			float bx = clampX(book.getX() == 0 && book.getY() == 0 ? left() + fx * (w - left() - px(MARGIN_DP) - bp) : book.getX());
			float by = clampY(book.getX() == 0 && book.getY() == 0 ? top() + fy * (h - top() - px(MARGIN_DP) - bp) : book.getY());
			book.layout(0, 0, bp, bp);
			book.setX(bx);
			book.setY(by);
			if (panel.getVisibility() != View.VISIBLE) return;
			int pw = panel.getMeasuredWidth(), ph = panel.getMeasuredHeight();
			boolean land = w > h;
			int px0, py0;
			if (land) {
				// the free side: the panel in the half where the book is not
				px0 = (bx + bp / 2f < w / 2f) ? right() - pw : left();
				py0 = top();
			} else {
				px0 = Math.round(bx + bp / 2f - pw / 2f);
				// above the book when it is low, below when it is high
				py0 = (by + bp / 2f > h / 2f) ? Math.round(by) - px(8) - ph : Math.round(by) + bp + px(8);
			}
			px0 = Math.max(left(), Math.min(px0, right() - pw));
			py0 = Math.max(top(), Math.min(py0, bottom() - ph));
			panel.layout(px0, py0, px0 + pw, py0 + ph);
		}
	}

	/** The pages' bars and the keyboard: the layer follows the root's padding. */
	void pad(int l, int t, int r, int b) {
		layer.setPadding(l, t, r, b);
		layer.requestLayout();
	}

	private void save() {
		float w = layer.getWidth() - layer.left() - px(MARGIN_DP) - px(BOOK_DP), h = layer.getHeight() - layer.top() - px(MARGIN_DP) - px(BOOK_DP);
		if (w > 0) fx = Math.max(0f, Math.min(1f, (book.getX() - layer.left()) / w));
		if (h > 0) fy = Math.max(0f, Math.min(1f, (book.getY() - layer.top()) / h));
		Fetcher.prefs(ctx).edit().putFloat("cmpX", fx).putFloat("cmpY", fy).apply();
	}

	// --- life ------------------------------------------------------------------------------------

	/** The book is shown on the farmer's pages when the guide is on. */
	void sync(boolean pageOk) {
		boolean show = pageOk && on(ctx);
		layer.setVisibility(show ? View.VISIBLE : View.GONE);
		if (!show) {
			open = false;
			panel.setVisibility(View.GONE);
		} else if (host.keys() && open) close();
	}

	/** For the tests and the first start: the book at the place FX, FY (0..1 of the free space). */
	void place(float x, float y) {
		fx = x;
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
	}

	private void show(String head) {
		title.setText(head);
		open = true;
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
		body.addView(b, lp);
	}

	private void note(String s) {
		TextView t = text(s, 14, ink, false);
		t.setLineSpacing(0, 1.1f);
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
				set(ctx, false);
				waiting = false;
				close();
				layer.setVisibility(View.GONE);
				Log.i(ctx, "GHID", "oprit de fermier (se repornește din Setări)");
			}
		});
		body.addView(t, new LinearLayout.LayoutParams(-2, -2));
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
							fieldsHint(CompanionText.what("pedit", 0, null, false));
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
						fieldsHint(CompanionText.hint(k, host.f3()));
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
	private void fieldsHint(String hint) {
		body.removeAllViews();
		note(hint);
		option(Tr.t("Got it", "Am înțeles"), new Runnable() {
			public void run() {
				close();
			}
		});
		stopOption();
		show(Tr.t("In this window", "În această fereastră"));
		layer.postDelayed(new Runnable() {
			public void run() {
				outline();
			}
		}, 350);
	}

	/** The fields that can be filled get a thin outline, the one touched a thick one; the screen is not darkened. */
	void outline() {
		View top = layer.getParent() instanceof ViewGroup ? (View) layer.getParent() : null;
		if (top != null) outline(top);
	}

	private void outline(View v) {
		if (v == layer) return;
		if (v instanceof EditText && v.getVisibility() == View.VISIBLE && android.os.Build.VERSION.SDK_INT >= 23) {
			final EditText e = (EditText) v;
			e.setForeground(frame(e.hasFocus()));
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
