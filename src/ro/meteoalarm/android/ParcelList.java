package ro.meteoalarm.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Farm;
import ro.meteoalarm.android.core.Texts;
import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.Warnings;

/**
 * v2.280 (Viorel 01.12, mockup 04): the Parcels page as a list, like the Towns page. At the top:
 * + a new parcel, the map (the parcels' map as before), the bin (with restoring), the move sign
 * and Export / Import. A card: name, area, subparcels, the crops with their colours, the
 * temperature and whether to spray, the warning and "Have you harvested?". A tap opens the
 * parcel; a long press ticks it: move by dragging the sign at the right, Edit (one parcel) and
 * Delete (to the bin) in a frosted bar at the bottom. The order is the order of the parcels' tabs.
 */
final class ParcelList {
	interface Host {
		void back();

		void open(long id);

		void add();

		void map();

		void bin();

		int binCount();

		void porter();

		void edit(long id);

		void trash(List<Long> ids);

		void harvest(long id);
	}

	private final FarmActivity act;
	private final UiKit k;
	private final Host host;
	private final FrameLayout root;
	private final List<Parcels.Parcel> list = new ArrayList<Parcels.Parcel>();
	private final Set<Long> ticked = new HashSet<Long>();
	private boolean select;
	private CardGrid rows;
	private final boolean imp;
	private final Texts texts = new Texts(Tr.lang());
	private Cities.City home;

	ParcelList(FarmActivity act, UiKit k, FrameLayout root, Host host, boolean imp) {
		this.act = act;
		this.k = k;
		this.root = root;
		this.host = host;
		this.imp = imp;
		home = Cities.City.fromKey(Fetcher.prefs(act).getString("city", ""));
	}

	/** True when back was used here (leaving the ticking). */
	boolean back() {
		// v3.030.04: "Back" with the finger still on a card gives the card its place back; the ticking stays
		if (dragRow != null) {
			dragRow.cancelDrag();
			return true;
		}
		if (!select) return false;
		select = false;
		ticked.clear();
		show();
		return true;
	}

	/** v3.010: the card of Fermier 3.0 on the Parcels page: what this is, "Start the examples again" and the trial log. */
	private View demoCard() {
		LinearLayout b = k.cardBox();
		TextView tag = k.text("FERMIER 3.0 · " + Tr.t("IN PROGRESS", "ÎN LUCRU"), 12, k.accent, true);
		tag.setLetterSpacing(0.06f);
		b.addView(tag);
		b.addView(k.text(Tr.t("These are example parcels. Yours are safe and come back when you turn Fermier 3.0 off.", "Vezi parcele de exemplu. Ale tale sunt în siguranță și revin când oprești Fermier 3.0."), 14, k.ink, false), k.lp(-1, -2, 4));
		android.view.ViewGroup r = new UiKit.Wrap(act, k.px(8));
		TextView again = k.button(Tr.t("Start the examples again", "Reia exemplele"), false);
		again.setMinHeight(k.px(44));
		again.setPadding(k.px(18), 0, k.px(18), 0);
		again.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Ask.show(act, k.dark, Tr.t("Start the examples again?", "Reiei exemplele?"), Tr.t("The 5 example parcels go back to how they were at the start. Your own parcels are not touched.", "Cele 5 parcele de exemplu revin cum au fost la început. Parcelele tale nu se ating."), null,
						Tr.t("Start again", "Reia"), Tr.t("Cancel", "Anulează"), false, -1, true, new Ask.Pick() {
							public void pick(int bt) {
								if (bt == 1) {
									Demo3.reset(act);
									show();
								}
							}
						});
			}
		});
		TextView log = k.button(Tr.t("Trial log", "Jurnal de probă"), false);
		log.setMinHeight(k.px(44));
		log.setPadding(k.px(18), 0, k.px(18), 0);
		log.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				act.jurnal3();
			}
		});
		TextView trial = k.button(Tr.t("Trial date", "Data de probă"), false);
		trial.setMinHeight(k.px(44));
		trial.setPadding(k.px(18), 0, k.px(18), 0);
		trial.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				act.trialDay(new Runnable() {
					public void run() {
						show();
					}
				});
			}
		});
		r.addView(again);
		r.addView(trial);
		r.addView(log);
		b.addView(r, k.lp(-1, -2, 10));
		String day = Demo3.day(act);
		if (day.length() == 10) b.addView(k.text(Tr.t("Trial date: %s", "Dată de probă: %s").replace("%s", Farm3Page.longDay(day)), 14, k.accent, true), k.lp(-1, -2, 8));
		return b;
	}

	/** v2.328 (Viorel 24.12): the page stays where it is when a parcel is ticked. */
	private ScrollView listSv;
	private Row dragRow;

	/** v3.030.04: the list scrolls by itself when the dragged card's finger is near its top or bottom edge. */
	private int edgeScroll(float rawY, Row r) {
		if (listSv == null) return 0;
		int[] at = new int[2];
		listSv.getLocationOnScreen(at);
		int zone = k.px(72), step = k.px(14), d = 0;
		if (rawY < at[1] + zone) d = -step;
		else if (rawY > at[1] + listSv.getHeight() - zone) d = step;
		if (d == 0) return 0;
		int before = listSv.getScrollY();
		listSv.scrollBy(0, d);
		return listSv.getScrollY() - before;
	}

	void show() {
		final int keepY = listSv != null && listSv.isAttachedToWindow() ? listSv.getScrollY() : -1;
		list.clear();
		list.addAll(Parcels.sorted(act));
		ticked.retainAll(ids());
		// v2.360: a window open over the page stays (the phone turned); the page goes under it
		UiKit.clearPage(root);
		LinearLayout col = k.col();
		LinearLayout hdr = k.row();
		hdr.setPadding(k.px(6), k.px(4), k.px(6), k.px(4));
		col.addView(hdr, new LinearLayout.LayoutParams(-1, k.px(60)));
		if (select) {
			hdr.addView(k.iconBtn("x", Tr.t("Cancel", "Anulează"), new Runnable() {
				public void run() {
					back();
				}
			}));
			hdr.addView(title(ticked.size() == 0 ? Tr.t("Select parcels", "Selectează parcele") : ticked.size() == 1 ? Tr.t("1 selected", "1 selectată") : ticked.size() + " " + Tr.t("selected", "selectate")),
					new LinearLayout.LayoutParams(0, -2, 1));
			final boolean all = ticked.size() == list.size() && list.size() > 0;
			TextView a = k.text((all ? "☑ " : "☐ ") + Tr.t("All", "Toate"), 15, k.ink, true);
			a.setGravity(Gravity.CENTER);
			a.setMinHeight(k.px(48));
			a.setPadding(k.px(10), 0, k.px(10), 0);
			a.setContentDescription(Tr.t("Select all", "Selectează toate") + (all ? ", " + Tr.t("ticked", "bifat") : ""));
			a.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					if (all) ticked.clear();
					else ticked.addAll(ids());
					show();
				}
			});
			hdr.addView(a);
		} else {
			hdr.addView(k.iconBtn("back", Tr.t("Back", "Înapoi"), new Runnable() {
				public void run() {
					host.back();
				}
			}));
			hdr.addView(title(Tr.t("Parcels", "Parcele")), new LinearLayout.LayoutParams(0, -2, 1));
			hdr.addView(Tour.mark(k.iconBtn("plus", Tr.t("New parcel", "Parcelă nouă"), new Runnable() {
				public void run() {
					host.add();
				}
			}), "plus"));
			hdr.addView(Tour.mark(k.iconBtn("map", Tr.t("The parcels on the map", "Parcelele pe hartă"), new Runnable() {
				public void run() {
					host.map();
				}
			}), "map"));
			View bin = k.iconBtn("trash", Tr.t("Bin: deleted parcels, restore", "Coș: parcele șterse, restaurare"), new Runnable() {
				public void run() {
					host.bin();
				}
			});
			((UiKit.IconView) bin).badge = host.binCount();
			hdr.addView(Tour.mark(bin, "bin"));
			View mv = k.iconBtn("move", Tr.t("Edit the parcels: move, edit, delete", "Editează parcelele: mută, editează, șterge"), new Runnable() {
				public void run() {
					select = true;
					ticked.clear();
					show();
				}
			});
			mv.setEnabled(list.size() > 0);
			hdr.addView(Tour.mark(mv, "move"));
			hdr.addView(Tour.mark(k.iconBtn("transfer", Tr.t("Backup copy, Export / Import", "Copie de rezervă, Export / Import"), new Runnable() {
				public void run() {
					host.porter();
				}
			}), "transfer"));
		}
		// v2.344: on a narrow phone the five buttons left no room for "Parcele": they stand a little closer.
		if (!select && act.getResources().getConfiguration().screenWidthDp < 410)
			for (int i = 0; i < hdr.getChildCount(); i++)
				if (hdr.getChildAt(i) instanceof UiKit.IconView) hdr.getChildAt(i).getLayoutParams().width = k.px(44);
		final ScrollView sv = new ScrollView(act);
		listSv = sv;
		// v3.030.02 (Viorel 30.12): while ticking, the buttons float over the list, so the list sits in a frame
		final FrameLayout area = new FrameLayout(act);
		area.addView(sv, new FrameLayout.LayoutParams(-1, -1));
		col.addView(area, new LinearLayout.LayoutParams(-1, 0, 1));
		LinearLayout inner = k.col();
		inner.setPadding(k.px(16), k.px(4), k.px(16), k.px(16));
		sv.addView(inner);
		if (keepY > 0) sv.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
			private int passes;

			public void onGlobalLayout() { // Viorel 30.12: again after each layout until it holds (sideways the list jumped to the top)
				if (sv.getChildCount() == 0 || sv.getChildAt(0).getHeight() <= 0) return;
				sv.scrollTo(0, keepY);
				int room = sv.getChildAt(0).getHeight() - sv.getHeight();
				if (++passes >= 6 || sv.getScrollY() == keepY || (room > 0 && sv.getScrollY() == room)) sv.getViewTreeObserver().removeOnGlobalLayoutListener(this);
			}
		});
		if (keepY > 0) sv.post(new Runnable() {
			public void run() {
				sv.scrollTo(0, keepY);
			}
		});
		if (keepY > 0) sv.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
			public boolean onPreDraw() {
				sv.getViewTreeObserver().removeOnPreDrawListener(this);
				sv.scrollTo(0, keepY);
				return true;
			}
		});
		// v2.290 (Viorel): in landscape the cards are in TWO columns, as on the Towns page; portrait unchanged.
		boolean two = Tour.pageW(act) >= k.px(560) && act.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		int maxW = two ? k.px(1292) : k.px(640);
		// v3.026.01 (Viorel 29.12): the width comes from the room the page really has (the camera's side and the bars
		// taken out), not from the screen's: sideways the cards were cut at both edges.
		rows = new CardGrid(act, two ? 2 : 1, k.px(12), maxW);
		// v2.360: the automatic copy of the parcels did not work
		if (Fetcher.prefs(act).getString(ParcelCopy.ERR, "").length() > 0) {
			TextView fail = k.text(Tr.t("The automatic backup copy failed ›", "Copia de rezervă automată nu a reușit ›"), 15, k.dark ? k.warnR : 0xFFB3261E, true);
			fail.setMinHeight(k.px(48));
			fail.setGravity(Gravity.CENTER);
			fail.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					host.porter();
				}
			});
			inner.addView(fail);
		}
		// v3.010 (Fermier 3.0, faza 1.a): while it is on, a card says these are examples; the farmer's own are safe.
		if (Demo3.on(act) && !select) {
			FrameLayout dc = new FrameLayout(act);
			dc.setPadding(0, 0, 0, k.px(10));
			dc.addView(CardGrid.capped(Tour.mark(demoCard(), "f3card"), maxW), new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL));
			inner.addView(dc, k.lp(-1, -2, 4));
		}
		// v3.026 (Viorel 28.12): the card that invites to the map, as large as a parcel's card; folded it is a thin line.
		if (!select) {
			final boolean none = list.isEmpty();
			final Runnable go = new Runnable() {
				public void run() {
					if (none) host.add();
					else host.map();
				}
			};
			if (!none && ParcelMapCard.folded(act)) {
				FrameLayout lf = new FrameLayout(act);
				lf.addView(CardGrid.capped(Tour.mark(ParcelMapCard.line(act, k, go, new Runnable() {
					public void run() {
						ParcelMapCard.fold(act, false);
						show();
					}
				}), "mapcard"), maxW), new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL));
				lf.setPadding(0, 0, 0, k.px(12));
				inner.addView(lf, k.lp(-1, -2, 4));
			} else {
				rows.lead = 1;
				rows.addView(Tour.mark(ParcelMapCard.open(act, k, none, go, new Runnable() {
					public void run() {
						ParcelMapCard.fold(act, true);
						show();
					}
				}), "mapcard"));
			}
		}
		FrameLayout centre = new FrameLayout(act);
		if (list.isEmpty()) centre.setPadding(0, 0, 0, k.px(12));
		centre.addView(rows, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL));
		inner.addView(centre);
		for (int i = 0; i < list.size(); i++) rows.addView(i == 0 ? Tour.mark(new Row(i), "row") : new Row(i));
		if (list.isEmpty()) {
			LinearLayout e = k.cardBox();
			e.addView(k.text(Tr.t("No parcels yet. Add your first parcel: its place on the map, its corners, then its crop.",
					"Încă nu ai parcele. Adaugă prima parcelă: locul ei pe hartă, colțurile, apoi cultura."), 15, k.ink, false));
			TextView add = k.button("+ " + Tr.t("New parcel", "Parcelă nouă"), true);
			add.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					host.add();
				}
			});
			// v2.344 (Viorel 25.12): in landscape the button is as wide as its words.
			android.content.res.Configuration cf = add.getResources().getConfiguration();
			boolean wide = cf.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
			LinearLayout.LayoutParams al = k.lp(wide ? -2 : -1, -2, 12);
			if (wide) {
				al.gravity = android.view.Gravity.CENTER_HORIZONTAL;
				add.setPadding(add.getPaddingLeft() * 2, add.getPaddingTop(), add.getPaddingRight() * 2, add.getPaddingBottom());
			}
			e.addView(add, al);
			inner.addView(e);
		}
		TextView note = k.text(select ? Tr.t("Tap a parcel to tick it. Hold the move sign at the right and drag up or down: the order of the list is the order of the parcels' screens.",
				"Atinge o parcelă ca s-o bifezi. Ține apăsat semnul de mutare din dreapta și trage în sus sau în jos: ordinea din listă este ordinea ecranelor parcelelor.")
				: Tr.t("Tap a parcel to open it; hold it to move, edit or delete parcels.", "Atinge o parcelă ca s-o deschizi; ține apăsat ca să muți, să editezi sau să ștergi parcele."), 12, k.dim, false);
		TextSize.fixed(note, 12);
		// v3.032.01 (Viorel 31.12): upright it takes the whole width at the very bottom, the (?) button and the robot's float over it; sideways they stand at its right
		boolean upright = act.getResources().getConfiguration().orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		note.setPadding(k.px(upright ? 4 : 20), k.px(6), k.px(upright ? 4 : HelpButton.SIZE + 4 + 37), k.px(upright ? 4 : 14));
		if (!select && act.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) { // fixed at the bottom edge: two lines at most, the text shrinks to fit
			note.setMaxLines(2);
			note.setEllipsize(android.text.TextUtils.TruncateAt.END);
			note.setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
		}
		boolean sideways = act.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
		// v3.027 (Viorel 29.12): upright the explanation is the last row of the list (low on the screen when the parcels are few, after the last one when they scroll);
		// sideways it stays fixed at the bottom edge, on one or two lines, and does not scroll with the cards.
		sv.setFillViewport(true);
		if (!list.isEmpty()) { // only once there are parcels
			if (sideways && !select) col.addView(note);
			else {
				inner.addView(new View(act), new LinearLayout.LayoutParams(-1, 0, 1));
				inner.addView(note);
				if (upright) inner.setPadding(inner.getPaddingLeft(), inner.getPaddingTop(), inner.getPaddingRight(), 0); // it ends at the edge
			}
		}
		// no strip is kept at the bottom sideways, so the cards keep clear of the (?) button at the right (equal sides)
		if (Tour.robotSide()) inner.setPadding(k.px(10), k.px(4), k.px(10), k.px(16)); // half a screen beside the robot's phone
		else if (sideways && !select) inner.setPadding(k.px(HelpButton.SIZE + 4), k.px(4), k.px(HelpButton.SIZE + 4), k.px(16));
		if (select) {
			// v3.030.02 (Viorel 30.12): smaller buttons on a frosted glass floating over the list, like the (?); no strip under
			LinearLayout bar = k.row();
			bar.setGravity(Gravity.CENTER);
			bar.setClickable(true);
			bar.setPadding(k.px(8), k.px(4), k.px(8), k.px(4));
			bar.setBackground(new LiveFrost(bar, sv));
			final boolean one = ticked.size() == 1;
			bar.addView(footBtn("pencil", Tr.t("Edit", "Editează"), one, k.ink, new Runnable() {
				public void run() {
					if (ticked.size() == 1) host.edit(ticked.iterator().next());
				}
			}, Tr.t("Tick one parcel to edit it.", "Bifează o singură parcelă ca s-o editezi.")), new LinearLayout.LayoutParams(-2, -2));
			final boolean ok = ticked.size() > 0;
			bar.addView(footBtn("trash", Tr.t("Delete", "Șterge") + (ok ? " (" + ticked.size() + ")" : ""), ok, k.dark ? k.warnR : 0xFFB3261E, new Runnable() {
				public void run() {
					List<Long> l = new ArrayList<Long>(ticked);
					ticked.clear();
					select = false;
					host.trash(l);
				}
			}, Tr.t("Tick the parcels to delete.", "Bifează parcelele de șters.")), new LinearLayout.LayoutParams(-2, -2));
			FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
			bl.bottomMargin = k.px(6);
			area.addView(bar, bl);
			// the end of the list comes up just over the buttons, however tall they are
			bar.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
			note.setPadding(note.getPaddingLeft(), note.getPaddingTop(), note.getPaddingRight(), k.px(2));
			inner.setPadding(inner.getPaddingLeft(), inner.getPaddingTop(), inner.getPaddingRight(), bar.getMeasuredHeight() + k.px(8));
		}
		Tour.put(root, col);
	}

	/** v3.030.02: frosted glass that follows the list under it: a small copy of what is behind, drawn large and veiled. */
	private final class LiveFrost extends android.graphics.drawable.Drawable {
		private final View bar;
		private final ScrollView under;
		private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
		private android.graphics.Bitmap small;

		LiveFrost(final View bar, ScrollView under) {
			this.bar = bar;
			this.under = under;
			under.getViewTreeObserver().addOnScrollChangedListener(new android.view.ViewTreeObserver.OnScrollChangedListener() {
				public void onScrollChanged() {
					bar.invalidate();
				}
			});
		}

		@Override
		public void draw(android.graphics.Canvas c) {
			android.graphics.RectF r = new android.graphics.RectF(getBounds());
			float rad = Math.min(r.height() / 2, k.px(28));
			int w = Math.max(1, getBounds().width() / 12), h = Math.max(1, getBounds().height() / 12);
			if (small == null || small.getWidth() != w || small.getHeight() != h)
				small = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
			small.eraseColor(k.page);
			android.graphics.Canvas s = new android.graphics.Canvas(small);
			s.scale(w / r.width(), h / r.height());
			s.translate(under.getLeft() - bar.getLeft(), under.getTop() - bar.getTop() - under.getScrollY());
			if (under.getChildCount() > 0) under.getChildAt(0).draw(s);
			android.graphics.Path clip = new android.graphics.Path();
			clip.addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW);
			c.save();
			c.clipPath(clip);
			c.drawBitmap(small, null, r, p);
			c.restore();
			p.setStyle(android.graphics.Paint.Style.FILL);
			p.setColor(solid(k.card, k.page)); // v3.030.04 (Viorel 30.12): matte, the cards under it no longer show through
			c.drawRoundRect(r, rad, rad, p);
			p.setStyle(android.graphics.Paint.Style.STROKE);
			p.setStrokeWidth(k.px(2));
			p.setColor(Glass.alpha(k.ink, 0.45f));
			r.inset(k.px(1), k.px(1));
			c.drawRoundRect(r, rad, rad, p);
			p.setStyle(android.graphics.Paint.Style.FILL);
			p.setColor(0xFF000000);
		}

		/** FRONT (maybe translucent) over BACK, as one opaque colour. */
		private int solid(int front, int back) {
			int a = front >>> 24;
			int r = ((front >> 16 & 255) * a + (back >> 16 & 255) * (255 - a)) / 255;
			int g = ((front >> 8 & 255) * a + (back >> 8 & 255) * (255 - a)) / 255;
			int b = ((front & 255) * a + (back & 255) * (255 - a)) / 255;
			return 0xFF000000 | r << 16 | g << 8 | b;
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

	/** The parcels are being ticked. */
	boolean selecting() {
		return select;
	}

	private List<Long> ids() {
		List<Long> l = new ArrayList<Long>();
		for (Parcels.Parcel p : list) l.add(p.id);
		return l;
	}

	private TextView title(String t) {
		TextView v = k.line(t, 22, k.ink, true);
		v.setPadding(k.px(2), 0, k.px(2), 0);
		if (Build.VERSION.SDK_INT >= 28) v.setAccessibilityHeading(true);
		return v;
	}

	/** A round icon with its name under it, for the frosted bar (greyed and explaining WHY when not ON). */
	private View footBtn(String icon, String name, final boolean on, int col, final Runnable r, final String why) {
		LinearLayout c = k.col();
		c.setGravity(Gravity.CENTER_HORIZONTAL);
		c.setPadding(k.px(6), k.px(2), k.px(6), k.px(2));
		c.setMinimumWidth(k.px(84));
		c.setMinimumHeight(k.px(48));
		UiKit.IconView iv = k.new IconView(icon, on ? col : k.dim);
		iv.disc = true;
		c.addView(iv, new LinearLayout.LayoutParams(k.px(36), k.px(36)));
		TextView t = k.text(name, 13, on ? col : k.dim, true); // v3.030.04: bolder, the colour of its icon
		t.setGravity(Gravity.CENTER);
		c.addView(t, k.lp(-2, -2, 2));
		c.setAlpha(on ? 1f : 0.8f);
		c.setContentDescription(name);
		c.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (on) r.run();
				else android.widget.Toast.makeText(act, why, android.widget.Toast.LENGTH_SHORT).show();
			}
		});
		return c;
	}

	/** Moves the parcel at FROM to TO and keeps the order. */
	private void move(int from, int to) {
		if (from == to || to < 0 || to >= list.size()) return;
		Parcels.Parcel p = list.remove(from);
		list.add(to, p);
		rows.reorder(from + rows.lead, to + rows.lead);
		for (int i = rows.lead; i < rows.getChildCount(); i++) {
			Row r = (Row) rows.getChildAt(i);
			r.idx = i - rows.lead;
		}
		rows.settle();
	}

	private void saveOrder() {
		Parcels.order(act, ids());
	}

	// --- What a card shows -----------------------------------------------------------------------

	static final boolean SHOW_ASK = false; // v3.027: "Ai recoltat?" is not in the cards
	static final boolean SHOW_WARN = false; // v3.027: the warning codes are not in the cards

	static final class Look {
		String temp = "", verdict = "", warn = "", line2 = "";
		boolean good;
		boolean hasCrop = true; // v3.027: the rectangle only shows when the parcel has a crop and there are values
		int tl = 2; // v3.027: traffic light of the pill: 0 green, 1 yellow, 2 red
		int level;
		final List<String> crops = new ArrayList<String>();
		final List<Integer> cols = new ArrayList<Integer>();
		/** The subparcel waiting for "Have you harvested?" (its index), -1 none. */
		int due = -1;
		/** v3.027: the parcel's shape (polygons) and the colour of each. */
		float[][] shape;
		int[] shapeCols;
	}

	private Look look(Parcels.Parcel p) {
		Look o = new Look();
		try {
			Crops.State st = CropStore.state(act, p);
			double ha = CropStore.hectares(p, st);
			StringBuilder l2 = new StringBuilder();
			if (!Double.isNaN(ha)) l2.append(ha(ha));
			if (st.split()) l2.append(l2.length() > 0 ? " · " : "").append(st.subs.size()).append(Tr.t(" subparcels", " subparcele"));
			o.line2 = l2.toString();
			String today = Crops.today();
			Agro.Days days = CropStore.days(act, p.id);
			int[] cols = Crops.colors(st);
			for (int i = 0; i < st.subs.size(); i++) {
				Crops.Sub s = st.subs.get(i);
				Agro.Crop c = s.crop();
				String name = c != null ? c.name() : Tr.t("no crop", "fără cultură");
				if (st.split()) name = Crops.code(p.name, s.code, true) + " " + name;
				else if (c != null && s.sow.length() == 10) {
					int[] stg = Crops.stage(s, Crops.sumFilled(c, s.sow, today, days, p.lat));
					if (stg[0] >= 0) name += " · " + Agro.stageNames(c.type)[stg[0]].toLowerCase(new java.util.Locale(Tr.lang().equals("us") ? "en" : Tr.lang()));
				}
				o.crops.add(name);
				if (c == null) o.hasCrop = false;
				o.cols.add(cols[i]);
				if (o.due < 0 && c != null && Crops.harvestDue(s, Crops.harvestEst(c, s.sow, today, days, p.lat, s.mat), today)) o.due = i;
			}
			// v3.027 (Viorel 29.12): the parcel's own shape, drawn faintly behind the texts (each subparcel in its colour)
			if (p.corners != null && p.corners.length >= 6) {
				java.util.List<double[]> pcs = st.split() ? Crops.pieces(p.corners, st) : java.util.Collections.singletonList(p.corners);
				if (pcs.size() == (st.split() ? st.subs.size() : 1)) {
					double kx = Math.cos(Math.toRadians(p.lat));
					o.shape = new float[pcs.size()][];
					o.shapeCols = new int[pcs.size()];
					for (int q = 0; q < pcs.size(); q++) {
						double[] g = pcs.get(q);
						float[] xy = new float[g.length];
						for (int j = 0; j + 1 < g.length; j += 2) {
							xy[j] = (float) (g[j + 1] * kx);
							xy[j + 1] = (float) -g[j];
						}
						o.shape[q] = xy;
						o.shapeCols[q] = cols[Math.min(q, cols.length - 1)];
					}
				}
			}
			Farm.Data d = Parcels.data(act, p.id);
			if (d != null) {
				int cur = d.nowIndex(Crops.now());
				double t = cur >= 0 && d.has(cur) ? d.temp[cur] : d.cTemp;
				if (!Double.isNaN(t)) o.temp = Math.round(imp ? t * 9 / 5 + 32 : t) + "°";
				if (cur >= 0) {
					int[] w = Agro.window(d, cur, 24);
					if (w != null && Agro.level(w[2]) == 0) {
						o.good = true;
						String a = d.hourOf(w[0]), b = Agro.windowEnd(d, w);
						o.verdict = Tr.t("Good", "Bun");
						o.tl = 0;
					} else {
						int[] n = new int[7];
						for (int i = cur; i < Math.min(d.size(), cur + 24); i++) {
							int bl = Agro.block(d, i);
							if (bl > 0) n[bl]++;
						}
						int best = 0;
						for (int i = 1; i < 7; i++) if (n[i] > n[best]) best = i;
						String why = best == 1 ? Tr.t("rain", "ploaie") : best == 2 ? Tr.t("wind", "vânt") : best == 3 ? (!Double.isNaN(t) && t <= 0 ? Tr.t("frost", "ger") : Tr.t("cold", "frig"))
								: best == 4 ? Tr.t("heat", "caniculă") : best >= 5 ? "ΔT" : "";
						boolean care = w != null && Agro.level(w[2]) == 1;
						o.tl = care ? 1 : 2;
						o.verdict = care ? Tr.t("Caution", "Atenție") : Tr.t("No spraying", "Nu stropi");
					}
				}
			}
			if (home != null) {
				List<Warnings.Warn> ws = Fetcher.parcelWarnings(act, p.id, home);
				if (ws != null && !ws.isEmpty()) {
					Warnings.Warn w = ws.get(0);
					for (Warnings.Warn x : ws) if (x.level > w.level) w = x;
					o.level = w.level;
					String code = w.level >= 3 ? Tr.t("RED CODE", "COD ROȘU") : w.level == 2 ? Tr.t("ORANGE CODE", "COD PORTOCALIU") : Tr.t("YELLOW CODE", "COD GALBEN");
					if (w.nws) code = w.type;
					o.warn = (code + (w.nws || w.type == null || w.type.length() == 0 ? "" : " · " + texts.warnType(w.type))).toUpperCase();
				}
			}
		} catch (Exception e) {
			Log.e(act, "FERMIER", "lista parcelelor: " + p.name, e);
		}
		return o;
	}

	private static String hh(String hm) {
		return hm.length() >= 2 && hm.endsWith(":00") ? String.valueOf(Integer.parseInt(hm.substring(0, 2))) : hm;
	}

	String ha(double v) {
		return String.format(java.util.Locale.ROOT, "%.2f", v).replace('.', ',') + " ha";
	}

	// --- A card ----------------------------------------------------------------------------------

	private final class Row extends View {
		int idx;
		final Look o;
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private float dragY, startTop, dragX, startX;
		private boolean dragging;
		private int from0 = -1;
		private boolean cancelled;

		/** v3.030.04: the drag is called off (Back with the finger down): the card returns, nothing is saved. */
		void cancelDrag() {
			if (!dragging) return;
			dragging = false;
			dragRow = null;
			cancelled = true;
			if (from0 >= 0 && from0 < list.size() && from0 != idx) move(idx, from0);
			animate().translationX(0).translationY(0).scaleX(1f).scaleY(1f).setDuration(0).start();
			if (Build.VERSION.SDK_INT >= 21) setElevation(0);
			invalidate();
		}
		/** The "Have you harvested?" pill's place (for the tap). */
		private final RectF duePill = new RectF();

		Row(int i) {
			super(act);
			idx = i;
			o = look(list.get(i));
			setClickable(true);
			setFocusable(true);
			setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					long id = list.get(idx).id;
					if (select) {
						if (!ticked.remove(id)) ticked.add(id);
						show();
					} else host.open(id);
				}
			});
			setOnLongClickListener(new View.OnLongClickListener() {
				public boolean onLongClick(View v) {
					if (select) return false;
					select = true;
					ticked.clear();
					ticked.add(list.get(idx).id);
					show();
					return true;
				}
			});
			if (Build.VERSION.SDK_INT >= 21) setAccessibilityDelegate(new View.AccessibilityDelegate() {
				public void onInitializeAccessibilityNodeInfo(View h, AccessibilityNodeInfo n) {
					super.onInitializeAccessibilityNodeInfo(h, n);
					n.setContentDescription(speak());
					if (select) {
						if (idx > 0) n.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.widget_root + 1, Tr.t("Move up", "Mută mai sus")));
						if (idx < list.size() - 1) n.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.widget_root + 2, Tr.t("Move down", "Mută mai jos")));
						n.setCheckable(true);
						n.setChecked(ticked.contains(list.get(idx).id));
					} else if (o.due >= 0) n.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.widget_root + 3, Tr.t("Have you harvested?", "Ai recoltat?")));
				}

				public boolean performAccessibilityAction(View h, int action, Bundle args) {
					if (action == R.id.widget_root + 1 || action == R.id.widget_root + 2) {
						int to = idx + (action == R.id.widget_root + 1 ? -1 : 1);
						move(idx, to);
						saveOrder();
						announceForAccessibility(list.get(to).name + ", " + (to + 1));
						return true;
					}
					if (action == R.id.widget_root + 3) {
						host.harvest(list.get(idx).id);
						return true;
					}
					return super.performAccessibilityAction(h, action, args);
				}
			});
		}

		String speak() {
			StringBuilder b = new StringBuilder(list.get(idx).name);
			if (o.line2.length() > 0) b.append(", ").append(o.line2);
			for (String c : o.crops) b.append(", ").append(c);
			if (o.temp.length() > 0) b.append(", ").append(o.temp.replace("°", " " + Tr.t("degrees", "grade")));
			if (o.verdict.length() > 0) b.append(", ").append(o.verdict);
			if (o.warn.length() > 0) b.append(", ").append(o.warn.toLowerCase());
			if (o.due >= 0) b.append(", ").append(Tr.t("Have you harvested?", "Ai recoltat?"));
			return b.toString();
		}

		private float sp(float s) {
			return s * k.ts * getResources().getDisplayMetrics().scaledDensity;
		}

		/** The texts broken into lines on words; a single word too long is cut across lines, never shortened. */
		private java.util.List<String> wrap(String s, float max, boolean bold, float size) {
			p.setTypeface(Fonts.of(act, bold));
			p.setTextSize(size);
			java.util.List<String> out = new java.util.ArrayList<String>();
			String line = "";
			for (String word : s.split(" ")) {
				String t = line.length() == 0 ? word : line + " " + word;
				if (p.measureText(t) <= max) {
					line = t;
					continue;
				}
				if (line.length() > 0) out.add(line);
				line = word;
				while (line.length() > 1 && p.measureText(line) > max) {
					int n = Math.max(1, p.breakText(line, true, Math.max(1, max), null));
					out.add(line.substring(0, n));
					line = line.substring(n);
				}
			}
			if (line.length() > 0) out.add(line);
			return out;
		}

		private float widest(java.util.List<String> l) {
			float m = 0;
			for (String s : l) m = Math.max(m, p.measureText(s));
			return m;
		}

		@Override
		protected void onMeasure(int wm, int hm) {
			int w = MeasureSpec.getSize(wm);
			setMeasuredDimension(w, (int) Math.ceil(lay(null, w, 0)));
		}

		/**
		 * v3.012 (the approved mockup): every text is seen in full. One pass places everything, for measuring
		 * (c == null) and for drawing, so the two cannot differ. Returns the card's height.
		 */
		private float lay(Canvas c, float w, float h) {
			float x = k.px(18) + (select ? k.px(28) + k.px(12) : 0);
			float top = k.px(12);
			final float tile = 0;
			if (o.shape != null && c != null) ParcelShape.draw(c, p, w / 2 - Math.min(w * 0.42f, k.px(170)) / 2, k.px(10), Math.min(w * 0.42f, k.px(170)), h - k.px(20), o.shape, o.shapeCols, k.px(1.4f), 0.34f);
			if (o.verdict.length() > 0 && o.hasCrop && c != null) { // v3.027: the traffic light, same size everywhere, no text
				int bg = o.tl == 0 ? k.good : o.tl == 1 ? k.warnY : k.warnR;
				RectF tr = new RectF(w - k.px(16) - k.px(72), k.px(8), w - k.px(16), k.px(24)); // top-right, 72 dp wide
				p.setStyle(Paint.Style.FILL);
				p.setColor(bg);
				c.drawRoundRect(tr, k.px(3), k.px(3), p);
				p.setStyle(Paint.Style.STROKE);
				p.setStrokeWidth(k.px(1));
				p.setColor(UiKit.mix(bg, 0xFF000000, 0.45f));
				c.drawRoundRect(tr, k.px(3), k.px(3), p);
				p.setStyle(Paint.Style.FILL);
			}

			float right = select ? w - k.px(64) : w - k.px(16);
			float full = right, under = 0;
			// the right column: the verdict on two lines, the temperature under it
			if (!select && (o.temp.length() > 0 || o.verdict.length() > 0)) {
				float tsz = sp(34), rw = 0, ry = top - k.px(3);
				// v3.027: no pill in the right column; the traffic light is a small coloured rectangle in the top-left corner (below)
				if (o.temp.length() > 0) {
					float base = ry + tsz * (o.verdict.length() > 0 ? 0.9f : 0.82f) + (o.verdict.length() > 0 ? 0 : k.px(3));
					if (c != null) text(c, true, tsz, o.temp, full, h / 2 + tsz * 0.36f, k.ink, Paint.Align.RIGHT); // v3.027: centred vertically, right-aligned
					p.setTypeface(Fonts.bold(act));
					p.setTextSize(tsz);
					rw = Math.max(rw, p.measureText(o.temp));
					ry = base + k.px(2);
				}
				under = ry;
				right -= rw + k.px(10);
			}
			float ns = sp(20) * (k.ts > 1f ? 0.82f : 1f); // v3.027: a little smaller when the text is enlarged
			float y = top + ns * 0.95f;
			String nm = list.get(idx).name;
			java.util.List<String> name = wrap(nm, right - x, true, ns);
			if (name.size() > 2) { // v3.027: at most 2 lines, the rest cut with …
				String l2 = name.get(1);
				p.setTypeface(Fonts.of(act, true));
				p.setTextSize(ns);
				while (l2.length() > 1 && p.measureText(l2 + "…") > right - x) l2 = l2.substring(0, l2.length() - 1);
				name = new java.util.ArrayList<String>(name.subList(0, 1));
				name.add(l2.trim() + "…");
			}
			for (int i = 0; i < name.size(); i++) {
				if (i > 0) y += ns * 1.12f;
				if (c != null) text(c, true, ns, name.get(i), x, y, k.ink, Paint.Align.LEFT);
			}
			y += sp(14) * 1.4f;
			if (o.line2.length() > 0) {
				java.util.List<String> l2 = wrap(o.line2, right - x, false, sp(14));
				for (int i = 0; i < l2.size(); i++) {
					if (i > 0) y += sp(14) * 1.3f;
					if (c != null) text(c, false, sp(14), l2.get(i), x, y, k.dim, Paint.Align.LEFT);
				}
			}
			final java.util.List<String> cr = o.crops.size() > 1 ? java.util.Arrays.asList(Tr.t("Several crops", "Mai multe culturi")) : o.crops; // v3.027
			final boolean multi = o.crops.size() > 1;
			if (!cr.isEmpty()) {
				float fs = sp(14.5f), sw = fs * 0.85f, cx = x;
				y += fs * 1.5f;
				for (int i = 0; i < cr.size(); i++) {
					p.setTypeface(Fonts.reg(act));
					p.setTextSize(fs);
					float tw = p.measureText(cr.get(i));
					// under the right column a row has the whole card
					float end = y - fs > under ? full : right;
					if (cx > x && cx + sw + k.px(6) + tw > end) {
						cx = x;
						y += fs * 1.45f;
						end = y - fs > under ? full : right;
					}
					boolean noSwatch = multi;
					if (noSwatch) sw = -k.px(6);
					if (c != null && !noSwatch) {
						p.setColor(o.cols.get(i));
						c.drawRoundRect(new RectF(cx, y - sw * 0.95f, cx + sw, y - sw * 0.95f + sw), k.px(3), k.px(3), p);
					}
					cx += sw + k.px(6);
					java.util.List<String> cl = wrap(cr.get(i), end - cx, false, fs);
					for (int j = 0; j < cl.size(); j++) {
						if (j > 0) y += fs * 1.3f;
						if (c != null) text(c, false, fs, cl.get(j), cx, y, k.ink, Paint.Align.LEFT);
					}
					cx += (cl.size() > 1 ? full : tw) + k.px(14);
				}
			}
			float bottom = Math.max(Math.max(y + k.px(5) + top, under + k.px(10)), tile > 0 ? top + tile + k.px(14) : 0);
			// v3.027: every card has the same size, as the towns' cards
			// v3.028 (Viorel 29.12): the same height as a town's card (its minimum 104 dp, or what its texts need when enlarged)
			float fixedH = Math.max(k.px(104), Math.max(k.px(16) + sp(21) + sp(14) * 1.35f + sp(13) * 1.45f + sp(6) + k.px(14), sp(34) * 1.2f + sp(14) * 1.4f + k.px(30)));
			bottom = Math.max(fixedH, y + k.px(9)); // enlarged, a card grows just enough to show all its texts
			if (c != null) duePill.setEmpty();
			boolean due = SHOW_ASK && o.due >= 0 && !select;
			if (SHOW_WARN || due) {
				float fs = sp(13), by = bottom - k.px(6), bx = x;
				float lineEnd = bx;
				float boxBottom = by;
				if (SHOW_WARN) {
					java.util.List<String> wl = wrap(o.warn, w - x - k.px(32), true, fs);
					float tw = widest(wl), bh = wl.size() * fs * 1.3f + fs * 0.55f;
					if (c != null) {
						int bg = o.level >= 3 ? k.warnR : o.level == 2 ? k.warnO : k.warnY;
						p.setColor(dark() ? Glass.alpha(bg, 0.22f) : bg);
						c.drawRoundRect(new RectF(bx, by, bx + tw + k.px(16), by + bh), k.px(10), k.px(10), p);
						int ink = dark() ? UiKit.mix(bg, 0xFFFFFFFF, 0.35f) : 0xFF111111;
						for (int i = 0; i < wl.size(); i++) text(c, true, fs, wl.get(i), bx + k.px(8), by + fs * 1.3f * i + fs * 1.22f, ink, Paint.Align.LEFT);
					}
					boxBottom = by + bh;
					lineEnd = bx + tw + k.px(24);
				}
				if (due) {
					String t = Tr.t("Have you harvested? ›", "Ai recoltat? ›");
					java.util.List<String> dl = wrap(t, w - x - k.px(32), true, fs);
					float tw = widest(dl), bh = dl.size() * fs * 1.3f + fs * 0.55f;
					float py = by;
					if (SHOW_WARN && lineEnd + tw + k.px(16) <= w - k.px(16)) bx = lineEnd;
					else if (SHOW_WARN) py = boxBottom + k.px(8);
					if (c != null) {
						p.setColor(Glass.alpha(k.warnY, dark() ? 0.25f : 0.35f));
						RectF pr = new RectF(bx, py, bx + tw + k.px(16), py + bh);
						c.drawRoundRect(pr, k.px(10), k.px(10), p);
						p.setStyle(Paint.Style.STROKE);
						p.setStrokeWidth(k.px(1));
						p.setColor(k.warnY);
						c.drawRoundRect(pr, k.px(10), k.px(10), p);
						p.setStyle(Paint.Style.FILL);
						for (int i = 0; i < dl.size(); i++) text(c, true, fs, dl.get(i), bx + k.px(8), py + fs * 1.3f * i + fs * 1.22f, k.ink, Paint.Align.LEFT);
						duePill.set(pr.left - k.px(6), pr.top - k.px(10), pr.right + k.px(6), h);
					}
					boxBottom = Math.max(boxBottom, py + bh);
				}
				bottom = boxBottom + top;
			}
			return Math.max(k.px(96), bottom);
		}

		private boolean onHandle(float x) {
			return x > getWidth() - k.px(64);
		}

		@Override
		public boolean onTouchEvent(MotionEvent e) {
			if (!select) {
				if (e.getActionMasked() == MotionEvent.ACTION_UP && o.due >= 0 && duePill.contains(e.getX(), e.getY())) {
					host.harvest(list.get(idx).id);
					return true;
				}
				return super.onTouchEvent(e);
			}
			if (cancelled) { // the rest of a called-off drag is swallowed until the finger is lifted
				int a = e.getActionMasked();
				if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) cancelled = false;
				return true;
			}
			switch (e.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				if (!onHandle(e.getX())) return super.onTouchEvent(e);
				dragging = true;
				dragRow = this;
				from0 = idx;
				dragY = e.getRawY();
				dragX = e.getRawX();
				startTop = 0;
				startX = 0;
				getParent().requestDisallowInterceptTouchEvent(true);
				if (Build.VERSION.SDK_INT >= 21) setElevation(k.px(8));
				// v3.030.05: no enlarging: the container cut the edge of the outline
				invalidate();
				return true;
			case MotionEvent.ACTION_MOVE:
				if (!dragging) return super.onTouchEvent(e);
				if (rows.cols > 1) {
					// Two columns: the card goes where the finger is (the cell under it), in reading order.
					int x0 = getLeft(), y0 = getTop();
					placeX((e.getRawX() - dragX + startX));
					placeY((e.getRawY() - dragY + startTop));
					int to = rows.cellAt(getLeft() + getWidth() / 2f + getTranslationX(), getTop() + getHeight() / 2f + getTranslationY());
					if (to >= 0 && to != idx && to < list.size()) {
						move(idx, to);
						startX -= getLeft() - x0;
						startTop -= getTop() - y0;
						placeX((e.getRawX() - dragX + startX));
						placeY((e.getRawY() - dragY + startTop));
					}
					startTop += edgeScroll(e.getRawY(), this); // Viorel 30.12: near the top or bottom edge the list scrolls
					placeY((e.getRawY() - dragY + startTop));
					return true;
				}
				float dy = e.getRawY() - dragY + startTop;
				placeY((dy));
				float step = getHeight() + k.px(12);
				// v3.030.04 (Viorel 30.12): as long as the finger is down, the card passes over as many places as it goes
				while (dy < -step / 2 && idx > 0) {
					move(idx, idx - 1);
					startTop += step;
					dy = e.getRawY() - dragY + startTop;
				}
				while (dy > step / 2 && idx < list.size() - 1) {
					move(idx, idx + 1);
					startTop -= step;
					dy = e.getRawY() - dragY + startTop;
				}
				placeY((dy));
				startTop += edgeScroll(e.getRawY(), this);
				placeY((e.getRawY() - dragY + startTop));
				return true;
			case MotionEvent.ACTION_UP:
			case MotionEvent.ACTION_CANCEL:
				if (!dragging) return super.onTouchEvent(e);
				dragging = false;
				dragRow = null;
				if (e.getActionMasked() == MotionEvent.ACTION_CANCEL && from0 >= 0 && from0 < list.size() && from0 != idx) {
					// v3.030.04: a cancelled touch gives the card back its old place, nothing is saved
					move(idx, from0);
					animate().translationX(0).translationY(0).scaleX(1f).scaleY(1f).setDuration(0).start();
					if (Build.VERSION.SDK_INT >= 21) setElevation(0);
					invalidate();
					return true;
				}
				animate().translationX(0).translationY(0).scaleX(1f).scaleY(1f).setDuration(Motion.off(act) ? 0 : 150).start();
				if (Build.VERSION.SDK_INT >= 21) setElevation(0);
				saveOrder();
				Log.i(act, "FERMIER", "lista parcelelor: " + list.get(idx).name + " mutată pe locul " + (idx + 1));
				invalidate();
				return true;
			default:
				return super.onTouchEvent(e);
			}
		}

		/** v3.030.05: the lifted card stops inside the list (top of the first card, bottom of the last one, the sides). */
		private float rawTy, rawTx;

		private void placeY(float ty) {
			rawTy = ty;
			setTranslationY(limitY(ty));
		}

		private void placeX(float tx) {
			rawTx = tx;
			setTranslationX(limitX(tx));
		}

		/** After a move the card is laid out at its new place: the stop is worked out again from there. */
		@Override
		protected void onLayout(boolean changed, int l, int t, int r, int b) {
			super.onLayout(changed, l, t, r, b);
			if (dragging) {
				setTranslationY(limitY(rawTy));
				if (rows.cols > 1) setTranslationX(limitX(rawTx));
			}
		}

		private float limitY(float ty) {
			float lo = -getTop(), hi = rows.getHeight() - getBottom();
			return Math.max(lo, Math.min(hi, ty));
		}

		private float limitX(float tx) {
			float lo = -getLeft(), hi = rows.getWidth() - getRight();
			return Math.max(lo, Math.min(hi, tx));
		}

		private int solidOver(int c) {
			return (c >>> 24) == 255 ? c : UiKit.mix(k.page, c | 0xFF000000, (c >>> 24) / 255f);
		}

		@Override
		protected void onDraw(Canvas c) {
			float w = getWidth(), h = getHeight(), r = k.px(16);
			boolean sel = select && ticked.contains(list.get(idx).id);
			RectF rf = new RectF(k.px(1), k.px(1), w - k.px(1), h - k.px(1));
			p.setStyle(Paint.Style.FILL);
			p.setColor(solidOver(sel ? k.sel : k.card)); // v3.030.05: the lifted card keeps its colour
			c.drawRoundRect(rf, r, r, p);
			if (SHOW_WARN && o.warn.length() > 0) { // v3.027: no coloured edge band
				c.save();
				Path clip = new Path();
				clip.addRoundRect(rf, r, r, Path.Direction.CW);
				c.clipPath(clip);
				p.setColor(o.level >= 3 ? k.warnR : o.level == 2 ? k.warnO : k.warnY);
				c.drawRect(0, 0, k.px(5), h, p);
				c.restore();
			}
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(sel || dragging ? k.px(2) : k.px(1));
			p.setColor(sel || dragging ? k.accent : k.edge);
			c.drawRoundRect(rf, r, r, p);
			p.setStyle(Paint.Style.FILL);
			if (select) {
				float cr = k.px(14), cx = k.px(18) + cr, cy = h / 2;
				if (sel) {
					p.setColor(k.pastel);
					c.drawCircle(cx, cy, cr, p);
					UiKit.icon(c, "check", cx, cy, k.px(18), k.onPastel);
				} else {
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(k.px(2));
					p.setColor(k.dim);
					c.drawCircle(cx, cy, cr - k.px(1), p);
					p.setStyle(Paint.Style.FILL);
				}
				UiKit.icon(c, "move", w - k.px(36), h / 2, k.px(28), dragging ? k.accent : k.dim);
			}
			lay(c, w, h);
		}

		private boolean dark() {
			return k.dark;
		}

		private void text(Canvas c, boolean bold, float size, String s, float x, float base, int color, Paint.Align a) {
			p.setTypeface(Fonts.of(act, bold));
			p.setTextSize(size);
			p.setColor(color);
			p.setTextAlign(a);
			c.drawText(s, x, base, p);
			p.setTextAlign(Paint.Align.LEFT);
		}
	}
}
