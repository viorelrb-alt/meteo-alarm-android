package ro.meteoalarm.android;

import android.text.InputType;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Count;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Farm;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.020 (Fermier 3.0, faza 2): the farmer's page with four tabs: Today (what is to be done, parcel by parcel, and the notes
 * in a few taps), Journal (every record), Production (what the app knows about the harvest) and History (the seasons).
 * Frosted sheets that stay: the title on top and the tabs below on a phone upright; on its side the sheet is an L (the
 * title across the top, the tabs down the left) and the page scrolls in the window it leaves.
 */
final class Farm3Page {
	interface Host {
		void back();

		/** The Statistics page of the parcel (the weather tables, risks, PDF and CSV). */
		void stats(long id);

		/** The parcel's edit page (to choose another crop). */
		void edit(Parcels.Parcel p);

		/** The parcel's data (soil, yield in a good year). */
		void data(Parcels.Parcel p);

		/** Saves the parcel's statistics: 0 PDF, 1 CSV, 2 everything (ZIP of CSV files). */
		void export(Parcels.Parcel p, int kind);

		/** The row of tabs has its size. */
		void placed();
	}

	static final int TODAY = 0, JOURNAL = 1, PRODUCTION = 2, HISTORY = 3;

	private final FarmActivity act;
	private final UiKit k;
	private final FrameLayout root;
	private final CropUi crops;
	private final Host host;
	private int tab;
	private View barView;
	private long focus;
	private int filter;
	private boolean rest;
	UiKit.Sheet sheet;
	private ScrollView sv;
	/** v3.040: the windows of the field count. */
	private final CountUi count;

	Farm3Page(FarmActivity act, UiKit k, FrameLayout root, CropUi crops, Host host) {
		this.act = act;
		this.k = k;
		this.root = root;
		this.crops = crops;
		this.host = host;
		count = new CountUi(act, k, root, this);
	}

	/** The height the tabs under the page take (upright), 0 sideways. */
	int barRoom() {
		return barView == null || !barView.isAttachedToWindow() || barView.getHeight() == 0 ? 0 : barView.getHeight() + k.px(12);
	}

	int tab() {
		return tab;
	}

	boolean closeSheet() {
		if (sheet != null && sheet.open()) {
			UiKit.Sheet s = sheet;
			sheet = null; // first: a sample's window opens the list of samples again when it closes
			s.close();
			return true;
		}
		return crops.closeSheet();
	}

	/** Another window is about to open, or the page changes: the open one goes without what it does when the farmer closes it. */
	void drop() {
		if (sheet != null) sheet.onClose = null;
		closeSheet();
	}

	// --- The page ------------------------------------------------------------------------------

	void show(long focus, int tab) {
		this.focus = focus;
		this.tab = tab;
		final int keepY = sv != null && sv.isAttachedToWindow() ? sv.getScrollY() : 0;
		UiKit.clearPage(root);
		crops.attach(root);
		crops.onSaved = new CropUi.Saved() {
			public void saved(String what, Runnable undo) {
				showUndo(what, undo);
				if (changed != null) changed.run();
			}
		};
		boolean land = !Tour.robotSide() && act.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE; // on half a screen: as upright
		barView = null;
		final String[] ti = titles();
		View top = topSheet(ti[0], ti[1]);
		sv = new ScrollView(act);
		sv.setClipToPadding(false);
		LinearLayout inner = k.col();
		sv.addView(inner);
		if (land) {
			Plate plate = new Plate(act);
			plate.setOrientation(LinearLayout.VERTICAL);
			LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
			tl.setMargins(k.px(8), k.px(4), k.px(8), k.px(2));
			plate.addView(top, tl);
			LinearLayout below = k.row();
			below.setGravity(Gravity.TOP);
			View rail = rail();
			below.addView(rail, new LinearLayout.LayoutParams(-2, -2));
			LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -1, 1);
			sl.setMargins(k.px(4), k.px(2), k.px(8), k.px(8));
			below.addView(sv, sl);
			plate.addView(below, new LinearLayout.LayoutParams(-1, 0, 1));
			plate.hole = sv;
			plate.below = below;
			plate.dark = k.dark;
			plate.fill = Glass.alpha(k.card, 0.96f);
			plate.line = k.edge;
			plate.r = k.px(22);
			plate.setWillNotDraw(false);
			root.addView(plate, 0, Tour.pageLp());
			inner.setPadding(k.px(12), k.px(10), k.px(12), k.px(16));
		} else {
			LinearLayout col = k.col();
			LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
			tl.setMargins(k.px(8), k.px(4), k.px(8), k.px(4));
			col.addView(top, tl);
			col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
			LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
			bl.setMargins(k.px(8), k.px(4), k.px(8), k.px(8));
			barView = bar();
			barView.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
				public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
					if (b - t != ob - ot) v.post(new Runnable() {
						public void run() {
							host.placed();
						}
					});
				}
			});
			col.addView(barView, bl);
			Tour.put(root, col);
			inner.setPadding(k.px(12), k.px(8), k.px(12), k.px(HelpButton.ROOM)); // the (?) stands over its end
		}
		EndRoom.keep(sv, inner);
		int availW = Tour.pageW(act) - (land ? k.px(170) : 0);
		int cols = availW >= k.px(land ? 600 : 760) ? 2 : 1;
		List<View> items = content();
		if (tab == 0 && Demo3.on(act) && Crops.testDay().length() == 10) items.add(0, trialCard());
		int head = tab == JOURNAL || tab == HISTORY ? 1 : 0;
		for (int i = 0; i < head && i < items.size(); i++) inner.addView(items.get(i), k.lp(-1, -2, 0));
		items = new ArrayList<View>(items.subList(Math.min(head, items.size()), items.size()));
		if (tab == JOURNAL || tab == HISTORY) cols = 1;
		if (cols == 1) for (int i = 0; i < items.size(); i++) inner.addView(items.get(i), k.lp(-1, -2, i == 0 && head == 0 ? 0 : 10));
		else {
			LinearLayout two = k.row();
			two.setGravity(Gravity.TOP);
			LinearLayout a = k.col(), b = k.col();
			two.addView(a, new LinearLayout.LayoutParams(0, -2, 1));
			LinearLayout.LayoutParams br = new LinearLayout.LayoutParams(0, -2, 1);
			br.leftMargin = k.px(10);
			two.addView(b, br);
			for (int i = 0; i < items.size(); i++) (i % 2 == 0 ? a : b).addView(items.get(i), k.lp(-1, -2, i < 2 ? 0 : 10));
			inner.addView(two, k.lp(-1, -2, head > 0 ? 10 : 0));
		}
		UiKit.restoreY(sv, keepY);
	}

	private String[] titles() {
		java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("EEEE, d MMM", new Locale(Tr.lang().equals("us") ? "en" : Tr.lang()));
		String date = f.format(Crops.now().getTime());
		date = date.substring(0, 1).toUpperCase(Locale.ROOT) + date.substring(1);
		Parcels.Parcel p = Parcels.get(act, focus);
		switch (tab) {
		case JOURNAL:
			return new String[] { Tr.t("Journal", "Jurnal"), Tr.t("All the parcels", "Toate parcelele") };
		case PRODUCTION:
			return new String[] { Tr.t("Production", "Producție"), Tr.t("The harvest, and what it is made of", "Recolta și din ce e făcută") };
		case HISTORY:
			return new String[] { Tr.t("History", "Istoric"), p != null ? p.name + " · " + Tr.t("seasons", "sezoane") : Tr.t("seasons", "sezoane") };
		default:
			int n = tasks().size();
			return new String[] { Tr.t("Today", "Azi"), date + " · " + (n == 0 ? Tr.t("nothing to do", "nimic de făcut") : Tr.t("%n to do", "%n de făcut").replace("%n", "" + n).replace(' ', '\u00a0')) };
		}
	}

	private View topSheet(String title, String sub) {
		LinearLayout r = k.row();
		r.setPadding(k.px(8), k.px(8), k.px(12), k.px(8));
		r.setBackground(k.round(Glass.alpha(k.card, 0.96f), k.px(26), k.edge));
		r.addView(k.iconBtn("back", Tr.t("Back", "Înapoi"), new Runnable() {
			public void run() {
				host.back();
			}
		}));
		LinearLayout t = k.col();
		TextView h = k.line(title, 22, k.ink, true);
		if (android.os.Build.VERSION.SDK_INT >= 28) h.setAccessibilityHeading(true);
		t.addView(h);
		// v3.030.01: on as many rows as it needs (with large text the count of tasks was cut)
		TextView s = k.text(sub, 13, k.dim, false);
		t.addView(s);
		LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1);
		tl.leftMargin = k.px(4);
		r.addView(t, tl);
		LinearLayout note = word("plus", Tr.t("Note", "Notează"), true, new Runnable() {
			public void run() {
				chooser(null);
			}
		});
		r.addView(Tour.mark(note, "plus"), new LinearLayout.LayoutParams(-2, -2));
		return r;
	}

	private static final String[] ICONS = { "today", "list", "chart", "history" };

	private String[] tabNames() {
		return new String[] { Tr.t("Today", "Azi"), Tr.t("Journal", "Jurnal"), Tr.t("Production", "Producție"), Tr.t("History", "Istoric") };
	}

	/** The tabs under the page (upright): the icon with its word below. */
	private View bar() {
		LinearLayout r = k.row();
		r.setPadding(k.px(4), k.px(6), k.px(4), k.px(6));
		r.setBackground(k.round(Glass.alpha(k.card, 0.96f), k.px(26), k.edge));
		String[] n = tabNames();
		for (int i = 0; i < n.length; i++) {
			final int to = i;
			LinearLayout c = k.col();
			c.setGravity(Gravity.CENTER_HORIZONTAL);
			c.setPadding(0, k.px(2), 0, k.px(2));
			UiKit.IconView iv = k.new IconView(ICONS[i], i == tab ? k.onAcc : k.ink);
			iv.setBackground(i == tab ? k.round(k.accent, k.px(22), 0) : null);
			c.addView(iv, new LinearLayout.LayoutParams(k.px(44), k.px(44)));
			TextView w = k.line(n[i], 13, i == tab ? k.ink : k.dim, i == tab);
			w.setGravity(Gravity.CENTER);
			c.addView(w, new LinearLayout.LayoutParams(-1, -2));
			c.setContentDescription(n[i] + (i == tab ? ", " + Tr.t("open", "deschis") : ""));
			c.setClickable(true);
			c.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					go(to);
				}
			});
			r.addView(Tour.mark(c, ICONS[i]), new LinearLayout.LayoutParams(0, -2, 1));
		}
		return r;
	}

	/** The tabs down the left (sideways): the icon and its word on one row. */
	private View rail() {
		LinearLayout c = k.col();
		c.setPadding(k.px(6), k.px(6), k.px(6), k.px(6));
		String[] n = tabNames();
		for (int i = 0; i < n.length; i++) {
			final int to = i;
			LinearLayout r = k.row();
			r.setMinimumHeight(k.px(48));
			r.setPadding(k.px(10), k.px(4), k.px(14), k.px(4));
			if (i == tab) r.setBackground(k.round(k.accent, k.px(24), 0));
			UiKit.IconView iv = k.new IconView(ICONS[i], i == tab ? k.onAcc : k.ink);
			r.addView(iv, new LinearLayout.LayoutParams(k.px(30), k.px(30)));
			TextView w = k.text(n[i], 14.5f, i == tab ? k.onAcc : k.ink, true);
			w.setSingleLine(true);
			LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2);
			wl.leftMargin = k.px(8);
			r.addView(w, wl);
			r.setContentDescription(n[i] + (i == tab ? ", " + Tr.t("open", "deschis") : ""));
			r.setClickable(true);
			r.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					go(to);
				}
			});
			LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
			rl.topMargin = k.px(4);
			c.addView(Tour.mark(r, ICONS[i]), rl);
		}
		return c;
	}

	private void go(int to) {
		if (to == tab) return;
		sv = null;
		Log.i(act, "FERMIER", "fermier 3.0: fila " + tabNames()[to]);
		show(focus, to);
	}

	/** The sheet of an L: the page of a phone on its side. */
	static final class Plate extends LinearLayout {
		View hole, below;
		boolean dark;
		int fill, line, r;
		private final Path path = new Path();
		private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

		Plate(android.content.Context c) {
			super(c);
		}

		@Override
		protected void dispatchDraw(Canvas c) {
			if (hole != null && below != null && hole.getWidth() > 0) {
				float l = below.getLeft() + hole.getLeft(), t = below.getTop() + hole.getTop(), rr = below.getLeft() + hole.getRight(), b = below.getTop() + hole.getBottom();
				float m = getResources().getDisplayMetrics().density * 6;
				RectF all = new RectF(m, m * 0.4f, getWidth() - m, getHeight() - m);
				RectF win = new RectF(l, t, rr, b);
				path.reset();
				path.setFillType(Path.FillType.EVEN_ODD);
				path.addRoundRect(all, r * 1.2f, r * 1.2f, Path.Direction.CW);
				path.addRoundRect(win, r, r, Path.Direction.CW);
				p.setStyle(android.graphics.Paint.Style.FILL);
				p.setColor(fill);
				c.drawPath(path, p);
				p.setStyle(android.graphics.Paint.Style.STROKE);
				p.setStrokeWidth(Math.max(1, getResources().getDisplayMetrics().density));
				p.setColor(line);
				c.drawRoundRect(all, r * 1.2f, r * 1.2f, p);
				c.drawRoundRect(win, r, r, p);
			}
			super.dispatchDraw(c);
		}
	}

	// --- Small parts ----------------------------------------------------------------------------

	/** A button as wide as its word, with its icon. */
	LinearLayout word(String icon, String label, boolean filled, final Runnable run) {
		LinearLayout b = k.row();
		b.setGravity(Gravity.CENTER);
		b.setMinimumHeight(k.px(filled ? 44 : 48));
		if (filled) b.setBackground(k.round(k.accent, k.px(22), 0));
		else b.setBackground(k.inset(k.round(Glass.disc(k.dark), k.px(22), k.edge)));
		b.setPadding(k.px(filled ? 14 : 11), 0, k.px(filled ? 16 : 12), 0);
		int col = filled ? k.onAcc : k.ink;
		if (icon != null) {
			b.addView(k.new IconView(icon, col), new LinearLayout.LayoutParams(k.px(filled ? 22 : 18), k.px(filled ? 22 : 18)));
		}
		TextView t = k.line(label, filled ? 15 : UiKit.SMALL_SP, col, true); // v3.030.06: smaller instead of cut
		LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
		tl.leftMargin = icon != null ? k.px(6) : 0;
		b.addView(t, tl);
		b.setContentDescription(label);
		b.setClickable(true);
		b.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				run.run();
			}
		});
		return b;
	}

	private ViewGroup buttons(View... bs) {
		UiKit.Strip w = new UiKit.Strip(act, k.px(8));
		for (View b : bs) w.add(b);
		return w;
	}

	TextView chip(String t, int col) {
		TextView v = k.text(t, 11.5f, col, true);
		v.setPadding(k.px(9), k.px(2), k.px(9), k.px(2));
		v.setBackground(k.round(0, k.px(12), col));
		return v;
	}

	String cropName(Crops.Sub s) {
		Agro.Crop c = s.crop();
		return c != null ? c.name() : s.crop;
	}

	private String ha(double v) {
		return Double.isNaN(v) ? "" : String.format(Locale.ROOT, "%.2f ha", v).replace('.', Tr.dot());
	}

	private String dm(String iso) {
		if (iso == null || iso.length() != 10) return "";
		return iso.substring(8) + "." + iso.substring(5, 7);
	}

	// --- The tabs --------------------------------------------------------------------------------

	private List<View> content() {
		switch (tab) {
		case JOURNAL:
			return journal();
		case PRODUCTION:
			return production();
		case HISTORY:
			return history();
		default:
			return today();
		}
	}

	// ---- Today ----

	private static final class Task {
		Parcels.Parcel p;
		CropUi.Day day;
		/** 0 harvest, 1 sow, 2 spray, 3 do not spray. */
		int kind;
		String head = "", why = "";
		int level;
	}

	private List<Task> tasks;
	private List<Parcels.Parcel> idle;

	private List<Task> tasks() {
		tasks = new ArrayList<Task>();
		idle = new ArrayList<Parcels.Parcel>();
		for (Parcels.Parcel p : Parcels.sorted(act)) {
			CropUi.Day d = crops.day(p);
			Crops.State st = CropStore.state(act, p);
			Task t = new Task();
			t.p = p;
			t.day = d;
			String line = d.t.text.replaceFirst("^[^:]*: ", "");
			if (d.ripe >= 0) {
				t.kind = 0;
				t.head = Tr.t("Harvest: %s may be ripe", "Recoltare: %s poate fi copt").replace("%s", cropName(st.subs.get(d.ripe)).toLowerCase(Locale.ROOT));
				t.why = Tr.t("Ripening estimated from ", "Coacere estimată de pe ") + dm(d.ripeFrom) + ".";
				t.level = 0;
			} else if (d.sow >= 0) {
				t.kind = 1;
				Crops.Sub s = st.subs.get(d.sow);
				t.head = (d.sowToday ? Tr.t("Sow today: %s", "Seamănă azi: %s") : Tr.t("To sow: %s", "De semănat: %s")).replace("%s", cropName(s).toLowerCase(Locale.ROOT));
				t.why = d.sowToday ? line : Tr.t("Note the sowing when you do it.", "Notează semănatul când îl faci.");
				t.level = 0;
			} else if (d.risk >= 30 && d.spray == 0) {
				t.kind = 2;
				t.head = Tr.t("Spray %s", "Stropește %s").replace("%s", d.hours);
				t.why = line;
				t.level = d.risk >= 60 ? 2 : 1;
			} else if (d.risk >= 30 && d.spray > 0 || d.spray == 2 && d.t.level >= 1 && d.risk >= 30) {
				t.kind = 3;
				t.head = d.spray == 2 ? Tr.t("Do not spray today", "Nu stropi azi") : Tr.t("Spray only with care", "Stropește doar cu grijă");
				t.why = line;
				t.level = 2;
			} else {
				idle.add(p);
				continue;
			}
			tasks.add(t);
		}
		Collections.sort(tasks, new Comparator<Task>() {
			public int compare(Task a, Task b) {
				return a.kind - b.kind;
			}
		});
		return tasks;
	}

	private List<View> today() {
		List<View> out = new ArrayList<View>();
		if (tasks == null) tasks();
		for (Task t : tasks) out.add(taskCard(t));
		if (!idle.isEmpty()) out.add(idleCard());
		if (out.isEmpty()) {
			LinearLayout c = k.cardBox();
			c.addView(k.text(Tr.t("No parcels yet.", "Încă nu ai parcele."), 16, k.ink, true));
			out.add(c);
		}
		return out;
	}

	private View taskCard(final Task t) {
		LinearLayout card = k.row();
		card.setGravity(Gravity.TOP);
		card.setBackground(k.round(Glass.alpha(k.card, 0.96f), k.px(18), k.edge));
		card.setPadding(k.px(10), k.px(12), k.px(14), k.px(12));
		int col = t.level >= 2 ? k.warnR : t.level == 1 ? k.warnY : k.good;
		View bar = new View(act);
		bar.setBackground(k.round(col, k.px(3), 0));
		card.addView(bar, new LinearLayout.LayoutParams(k.px(5), -1));
		LinearLayout in = k.col();
		LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, -2, 1);
		il.leftMargin = k.px(10);
		card.addView(in, il);
		LinearLayout top = k.row();
		LinearLayout nm = k.col();
		nm.addView(k.text(t.p.name, 15.5f, k.ink, true));
		String sub = cropLine(t.p);
		if (sub.length() > 0) nm.addView(k.text(sub, 12.5f, k.dim, false));
		top.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
		int pc = t.kind == 3 ? k.warnR : col;
		top.addView(chip(t.kind == 3 ? Tr.t("do not spray", "nu stropi") : Tr.t("to do", "de făcut"), t.kind == 3 ? (k.dark ? k.warnR : 0xFFB3261E) : (k.dark ? k.good : 0xFF15803D)));
		in.addView(top);
		TextView h = k.text(t.head, 17, k.ink, true);
		in.addView(h, k.lp(-1, -2, 6));
		if (t.why.length() > 0) in.addView(k.text(t.why, 13, k.dim, false), k.lp(-1, -2, 2));
		List<View> bs = new ArrayList<View>();
		if (t.kind == 0) bs.add(word("wheat", Tr.t("Harvested", "Recoltat"), true, new Runnable() {
			public void run() {
				crops.attach(root);
				crops.harvest(t.p, t.day.ripe);
			}
		}));
		if (t.kind == 1) bs.add(word("sprout", Tr.t("Sown", "Semănat"), true, new Runnable() {
			public void run() {
				sowSheet(t.p, t.day.sow);
			}
		}));
		if (t.kind == 2) bs.add(word("spray", Tr.t("Sprayed", "Stropit"), true, new Runnable() {
			public void run() {
				spraySheet(t.p);
			}
		}));
		bs.add(word(null, Tr.t("Note", "Notează"), false, new Runnable() {
			public void run() {
				chooser(t.p);
			}
		}));
		bs.add(word(null, Tr.t("Statistics", "Statistici") + " ›", false, new Runnable() {
			public void run() {
				host.stats(t.p.id);
			}
		}));
		in.addView(buttons(bs.toArray(new View[0])), k.lp(-1, -2, 10));
		return card;
	}

	private String cropLine(Parcels.Parcel p) {
		Crops.State st = CropStore.state(act, p);
		StringBuilder b = new StringBuilder();
		for (Crops.Sub s : st.subs) {
			if (s.crop.length() == 0) continue;
			if (b.length() > 0) b.append(", ");
			b.append(cropName(s));
		}
		double h = p.hectares();
		String a = ha(h);
		return (b.length() > 0 ? b.toString() : Tr.t("no crop yet", "fără cultură încă")) + (a.length() > 0 ? " · " + a : "");
	}

	private View idleCard() {
		LinearLayout c = k.cardBox();
		c.setBackground(k.round(Glass.alpha(k.card, 0.96f), k.px(18), k.edge));
		LinearLayout r = k.row();
		LinearLayout t = k.col();
		t.addView(k.text(Tr.t("Nothing to do today", "Nimic de făcut azi"), 15.5f, k.ink, true));
		StringBuilder names = new StringBuilder();
		for (Parcels.Parcel p : idle) names.append(names.length() > 0 ? " · " : "").append(p.name);
		t.addView(k.text(names.toString(), 12.5f, k.dim, false));
		r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
		TextView more = k.text((rest ? Tr.t("Hide", "Ascunde") : Tr.t("Show", "Arată")) + (rest ? " ˄" : " ›"), 14.5f, k.accent, true);
		more.setMinHeight(k.px(44));
		more.setGravity(Gravity.CENTER_VERTICAL);
		more.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				rest = !rest;
				show(focus, tab);
			}
		});
		r.addView(more);
		c.addView(r);
		if (rest) for (final Parcels.Parcel p : idle) {
			View line = k.text(crops.day(p).t.text, 13, k.ink, false);
			line.setPadding(0, k.px(8), 0, k.px(6));
			line.setMinimumHeight(k.px(44));
			TextView nm = k.text(p.name, 13.5f, k.ink, true);
			nm.setPadding(0, k.px(8), 0, 0);
			c.addView(nm);
			c.addView(line);
			c.setClickable(false);
			nm.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					host.stats(p.id);
				}
			});
		}
		return c;
	}

	// ---- v3.030 (faza 3.d): the trial day ----

	/** "15 Apr 2027" in the app's language. */
	static String longDay(String iso) {
		return new java.text.SimpleDateFormat("d MMM yyyy", new Locale(Tr.lang().equals("us") ? "en" : Tr.lang()))
				.format(new java.util.Date(ro.meteoalarm.android.core.Agro.millis(iso)));
	}

	/** On "Today", while a trial day is on: which day, which weather, and the way back. */
	private View trialCard() {
		String day = Crops.testDay();
		LinearLayout b = k.cardBox();
		b.setBackground(k.round(Glass.alpha(k.accent, 0.12f), k.px(18), k.accent));
		b.addView(k.text(Tr.t("Trial date: %s", "Dată de probă: %s").replace("%s", longDay(day)), 16, k.ink, true));
		b.addView(TextSize.fixed(k.text(Tr.t("The weather is that of %s.", "Vremea este cea din %s.").replace("%s", longDay(Demo3.lastYear(day))), 13, k.dim, false), 13), k.lp(-1, -2, 2));
		UiKit.Strip w = new UiKit.Strip(act, k.px(8));
		w.add(word(null, Tr.t("Another day", "Altă dată"), false, new Runnable() {
			public void run() {
				act.trialDay(new Runnable() {
					public void run() {
						show(focus, tab);
					}
				});
			}
		}));
		w.add(word(null, Tr.t("Back to today", "Înapoi la azi"), false, new Runnable() {
			public void run() {
				Demo3.setDay(act, "");
				show(focus, tab);
				act.refetchExamples(new Runnable() {
					public void run() {
						show(focus, tab);
					}
				});
			}
		}));
		b.addView(w, k.lp(-1, -2, 8));
		return b;
	}

	// ---- Journal ----

	private static final String[] KINDS = { "", Crops.TREAT, Crops.SOW, Crops.HARVEST };

	private List<View> journal() {
		List<View> out = new ArrayList<View>();
		String[] names = { Tr.t("All", "Toate"), Tr.t("Sprayed", "Stropit"), Tr.t("Sown", "Semănat"), Tr.t("Harvested", "Recoltat"), Tr.t("Observations", "Observații"),
				Tr.t("Other", "Altele") };
		LinearLayout f = k.col();
		final android.widget.HorizontalScrollView hs = (android.widget.HorizontalScrollView) k.chips(names, filter, new UiKit.Pick() {
			public void pick(int i) {
				filter = Math.max(0, i);
				show(focus, JOURNAL);
			}
		});
		// v3.030: with six chips the picked one can be past the edge: it is brought into view
		hs.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
				if (r - l == or - ol) return;
				View on = ((ViewGroup) hs.getChildAt(0)).getChildAt(filter);
				if (on != null) hs.scrollTo(Math.max(0, on.getRight() - (r - l)), 0);
			}
		});
		f.addView(hs);
		out.add(f);
		final List<Object[]> rows = new ArrayList<Object[]>();
		for (Parcels.Parcel p : Parcels.sorted(act))
			for (Crops.Ev e : CropStore.events(act, p.id)) {
				if (e.kind.equals(Crops.CREATED) || e.kind.equals(Crops.SPLIT) || e.kind.equals(Crops.MERGE) || Count.blank(e)) continue;
				boolean main = e.kind.equals(Crops.TREAT) || e.kind.equals(Crops.SOW) || e.kind.equals(Crops.HARVEST);
				if (filter >= 1 && filter <= 3 && !e.kind.equals(KINDS[filter])) continue;
				if (filter == 4 && !e.kind.equals(Crops.OBS)) continue;
				if (filter == 5 && (main || e.kind.equals(Crops.OBS))) continue;
				rows.add(new Object[] { p, e });
			}
		Collections.sort(rows, new Comparator<Object[]>() {
			public int compare(Object[] a, Object[] b) {
				Crops.Ev x = (Crops.Ev) a[1], y = (Crops.Ev) b[1];
				int c = (y.date + y.time).compareTo(x.date + x.time);
				return c != 0 ? c : Long.compare(y.at, x.at);
			}
		});
		LinearLayout box = k.cardBox();
		box.setBackground(k.round(Glass.alpha(k.card, 0.96f), k.px(18), k.edge));
		box.setPadding(k.px(12), k.px(2), k.px(12), k.px(2));
		int n = 0;
		for (final Object[] r : rows) {
			if (n++ >= 80) break;
			final Parcels.Parcel p = (Parcels.Parcel) r[0];
			Crops.Ev e = (Crops.Ev) r[1];
			if (n > 1) {
				View rule = new View(act);
				rule.setBackgroundColor(k.edge);
				box.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, k.px(1))));
			}
			LinearLayout row = k.row();
			row.setMinimumHeight(k.px(56));
			row.setPadding(0, k.px(8), 0, k.px(8));
			row.addView(k.new IconView(kindIcon(e.kind), k.accent), new LinearLayout.LayoutParams(k.px(28), k.px(28)));
			LinearLayout tx = k.col();
			tx.addView(k.text(kindName(e.kind) + " · " + p.name, 15, k.ink, true));
			tx.addView(k.text(detail(p, e), 12.5f, k.dim, false));
			LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1);
			tl.leftMargin = k.px(12);
			row.addView(tx, tl);
			row.setClickable(true);
			row.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					host.stats(p.id);
				}
			});
			box.addView(row);
		}
		if (n == 0) box.addView(k.text(Tr.t("No records yet.", "Încă nu sunt înregistrări."), 14.5f, k.dim, false), k.lp(-1, -2, 12));
		out.add(box);
		return out;
	}

	private static String kindIcon(String kind) {
		if (kind.equals(Crops.COUNT)) return "tally";
		if (kind.equals(Crops.OBS)) return "eye";
		if (kind.equals(Crops.TREAT)) return "spray";
		if (kind.equals(Crops.SOW)) return "sprout";
		if (kind.equals(Crops.CROP)) return "crops";
		if (kind.equals(Crops.PHASE)) return "eye";
		if (kind.equals(Crops.HARVEST)) return "wheat";
		if (kind.equals(Crops.IRRIG)) return "drop";
		if (kind.equals(Crops.MEAS)) return "gauge";
		if (kind.equals(Crops.LOST)) return "lost";
		return "note";
	}

	private static String kindName(String kind) {
		if (kind.equals(Crops.COUNT)) return Tr.t("Field count", "Numărătoare");
		if (kind.equals(Crops.OBS)) return Tr.t("Observation", "Observație");
		if (kind.equals(Crops.TREAT)) return Tr.t("Sprayed", "Stropit");
		if (kind.equals(Crops.SOW)) return Tr.t("Sown", "Semănat");
		if (kind.equals(Crops.CROP)) return Tr.t("Crop", "Cultură");
		if (kind.equals(Crops.HARVEST)) return Tr.t("Harvested", "Recoltat");
		if (kind.equals(Crops.IRRIG)) return Tr.t("Irrigation", "Irigare");
		if (kind.equals(Crops.MEAS)) return Tr.t("Measurement", "Măsurătoare");
		if (kind.equals(Crops.LOST)) return Tr.t("Crop lost", "Cultură pierdută");
		if (kind.equals(Crops.PHASE)) return Tr.t("Phase", "Fază");
		return Tr.t("Note", "Notă");
	}

	/** What was written in the record E of the parcel P, in one line: as much as the history of Fermier 2.0 says (v3.040.03). */
	private String detail(Parcels.Parcel p, Crops.Ev e) {
		StringBuilder b = new StringBuilder();
		b.append(dm(e.date));
		if (e.time.length() == 5) b.append(", ").append(e.time);
		String x = "";
		if (e.kind.equals(Crops.TREAT)) {
			x = e.get("product");
			if (e.get("dose").length() > 0) x += " · " + whole(dec(e.get("dose")) + " " + e.get("unit"));
			if (!Double.isNaN(e.num("phi"))) {
				String w = Tr.t("Pre-harvest interval", "Timp de pauză");
				x += " · " + (Tr.lang().equals("de") ? w : w.toLowerCase(Locale.ROOT)) + " " + whole(Math.round(e.num("phi")) + " " + Tr.t("d", "z"));
			}
			if (e.get("wx").length() > 0) x += " · " + e.get("wx");
		} else if (e.kind.equals(Crops.SOW) || e.kind.equals(Crops.CROP) || e.kind.equals(Crops.HARVEST)) {
			Agro.Crop c = Agro.crop(e.get("crop"));
			x = c != null ? c.name() : e.get("crop");
			if (e.kind.equals(Crops.SOW) && e.get("variety").length() > 0) x += " · " + e.get("variety");
			if (e.kind.equals(Crops.HARVEST) && e.get("tha").length() > 0) x += " · " + whole(dec(e.get("tha")) + " t/ha");
			if (e.kind.equals(Crops.HARVEST) && !Double.isNaN(e.num("t"))) x += " · " + whole(dec(Crops.num(e.num("t"))) + " t");
			x += e.kind.equals(Crops.SOW) ? units(Crops.sowExtra(e)) : e.kind.equals(Crops.HARVEST) ? units(Crops.harvestExtra(e)) + more(e.get("note")) : "";
		} else if (e.kind.equals(Crops.IRRIG)) {
			x = whole(e.get("mm").length() > 0 ? dec(e.get("mm")) + " mm" : dec(e.get("m3")) + " m³") + more(e.get("note"));
		} else if (e.kind.equals(Crops.NOTE)) x = e.get("text");
		else if (e.kind.equals(Crops.MEAS)) x = Crops.measText(e);
		else if (e.kind.equals(Crops.PHASE)) x = e.get("name").toLowerCase(new Locale(Tr.lang().equals("us") ? "en" : Tr.lang()));
		else if (e.kind.equals(Crops.OBS)) x = Crops.seenText(e);
		else if (e.kind.equals(Crops.COUNT)) x = Count.line(e);
		else if (e.kind.equals(Crops.LOST)) {
			Agro.Crop c = Agro.crop(e.get("crop"));
			double pct = e.num("pct");
			x = (c != null ? c.name() : e.get("crop")) + more(Double.isNaN(pct) ? "" : pct >= 100 ? Tr.t("all", "tot") : dec(Crops.num(pct)) + "%") + more(Crops.causeName(e.get("cause")))
					+ more(whole(ha(e.num("ha")))) + more(e.get("note"));
			if (x.startsWith(" · ")) x = x.substring(3);
		}
		if (e.where.length() > 0) x += (x.length() > 0 ? " · " : "") + Crops.code(p.name, e.where.charAt(0), true);
		return b + (x.length() > 0 ? " · " + x : "");
	}

	private static String more(String s) {
		return s.length() > 0 ? " · " + s : "";
	}

	/** The same for the values inside a longer text. */
	private static String units(String s) {
		return s.replaceAll("(\\d) (?=%|kg|cm)", "$1\u00a0");
	}

	/** A value and its unit stay together on a line. */
	private static String whole(String s) {
		return s.replace(' ', '\u00a0').replace("/", "/\u2060"); // the word joiner: no break after "/" either
	}

	// ---- Production ----

	private List<View> production() {
		List<View> out = new ArrayList<View>();
		for (final Parcels.Parcel p : Parcels.sorted(act)) {
			Crops.State st = CropStore.state(act, p);
			Agro.Days days = CropStore.days(act, p.id);
			String today = Crops.today();
			LinearLayout c = k.cardBox();
			c.setBackground(k.round(Glass.alpha(k.card, 0.96f), k.px(18), k.edge));
			c.addView(k.text(p.name, 16, k.ink, true));
			c.addView(k.text(cropLine(p), 12.5f, k.dim, false));
			boolean any = false;
			for (Crops.Sub s : st.subs) {
				Agro.Crop cr = s.crop();
				if (cr == null || s.sow.length() != 10) continue;
				any = true;
				String est = Crops.harvestEst(cr, s.sow, today, days, p.lat, s.mat);
				String set = s.harvestSet.length() == 10 ? s.harvestSet : "";
				String when = set.length() > 0 ? set : est;
				if (cr.noGdd() && set.length() == 0) {
					c.addView(k.text(Tr.t("No estimated harvest date for this crop", "Fără dată de recoltare estimată la această cultură"), 15, k.ink, true), k.lp(-1, -2, 10));
					continue;
				}
				c.addView(k.text(Tr.t("Harvest expected %s", "Recoltă așteptată %s").replace("%s", dm(when)), 20, k.ink, true), k.lp(-1, -2, 10));
				ViewGroup tags = new UiKit.Wrap(act, k.px(6));
				tags.addView(chip(set.length() > 0 ? Tr.t("set by you", "stabilită de tine") : Tr.t("estimated", "estimat"), k.dark ? k.warnY : 0xFF9A5B00));
				c.addView(tags, k.lp(-2, -2, 4));
				String made = set.length() > 0 ? Tr.t("Date set by you.", "Data pusă de tine.")
						: Tr.t("From degree-days and the variety (%m).", "Din grade-zile și soi (%m).")
								.replace("%m", s.mat == 0 ? Tr.t("early", "timpurie") : s.mat == 2 ? Tr.t("late", "târzie") : Tr.t("medium", "medie"));
				c.addView(TextSize.fixed(k.text(made, 13, k.dim, false), 13), k.lp(-1, -2, 4));
				break;
			}
			if (!any) c.addView(k.text(Tr.t("No sowing date yet: the harvest cannot be estimated.", "Încă nu are dată de semănat: recolta nu se poate estima."), 14, k.dim, false), k.lp(-1, -2, 10));
			JSONObject d = ParcelData3.read(act, p.id);
			String good = d.optString("yield", "");
			LinearLayout y = k.col();
			y.addView(k.text(Tr.t("Yield in a good year", "Producția într-un an bun"), 12.5f, k.dim, false));
			LinearLayout yr = k.row();
			yr.addView(k.text(good.length() > 0 ? good.replace('.', Tr.dot()) + " t/ha" : "–", 17, k.ink, true));
			TextView src = chip(good.length() > 0 ? Tr.t("from you", "de la tine") : Tr.t("to fill in", "de completat"), good.length() > 0 ? (k.dark ? k.good : 0xFF15803D) : k.dim);
			LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
			sl.leftMargin = k.px(8);
			yr.addView(src, sl);
			y.addView(yr);
			c.addView(y, k.lp(-1, -2, 10));
			List<Crops.Season> ss = Crops.seasons(CropStore.events(act, p.id), days);
			if (!ss.isEmpty()) {
				Crops.Season s = ss.get(0);
				String t = Double.isNaN(s.tha) ? Tr.t("no yield written", "fără producție scrisă") : Count.n(s.tha, 2) + " t/ha";
				c.addView(k.text(Tr.t("Last harvest: %s", "Ultima recoltă: %s").replace("%s", (s.agro() != null ? s.agro().name() : s.crop) + " · " + dm(s.harvest) + " · " + t), 13.5f, k.ink, false), k.lp(-1, -2, 8));
			}
			count.card(c, p, st, ss);
			c.addView(buttons(word(null, Tr.t("Parcel data", "Datele parcelei"), false, new Runnable() {
				public void run() {
					host.data(p);
				}
			}), word(null, Tr.t("Statistics", "Statistici") + " ›", false, new Runnable() {
				public void run() {
					host.stats(p.id);
				}
			})), k.lp(-1, -2, 10));
			out.add(c);
		}
		return out;
	}

	// ---- History ----

	private List<View> history() {
		List<View> out = new ArrayList<View>();
		final List<Parcels.Parcel> all = Parcels.sorted(act);
		if (all.isEmpty()) return out;
		int on = 0;
		String[] names = new String[all.size()];
		for (int i = 0; i < all.size(); i++) {
			names[i] = all.get(i).name;
			if (all.get(i).id == focus) on = i;
		}
		LinearLayout f = k.col();
		f.addView(k.chips(names, on, new UiKit.Pick() {
			public void pick(int i) {
				if (i >= 0) show(all.get(i).id, HISTORY);
			}
		}));
		out.add(f);
		final Parcels.Parcel p = all.get(on);
		List<Crops.Ev> evs = CropStore.events(act, p.id);
		List<Crops.Season> ss = Crops.seasons(evs, CropStore.days(act, p.id));
		if (ss.isEmpty()) {
			LinearLayout c = k.cardBox();
			c.setBackground(k.round(Glass.alpha(k.card, 0.96f), k.px(18), k.edge));
			c.addView(k.text(Tr.t("No harvested crop yet.", "Nicio cultură recoltată încă."), 15, k.ink, false));
			out.add(c);
		}
		for (Crops.Season s : ss) {
			LinearLayout c = k.cardBox();
			c.setBackground(k.round(Glass.alpha(k.card, 0.96f), k.px(18), k.edge));
			LinearLayout r = k.row();
			LinearLayout t = k.col();
			String year = s.harvest.length() >= 4 ? s.harvest.substring(0, 4) : "";
			t.addView(k.text(year + " · " + (s.agro() != null ? s.agro().name() : s.crop), 16, k.ink, true));
			t.addView(k.text((s.sow.length() == 10 ? Tr.t("sown ", "semănat ") + dm(s.sow) + " · " : "") + (s.lost ? Tr.t("lost ", "pierdută ") : Tr.t("harvested ", "recoltat ")) + dm(s.harvest)
					+ (s.treats > 0 ? " · " + s.treats + " " + Tr.t("treatments", "tratamente") : ""), 12.5f, k.dim, false));
			String vs = CountUi.versusLine(Count.versus(s, evs));
			if (vs.length() > 0) t.addView(k.text(vs, 12.5f, k.dim, false));
			r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
			r.addView(k.text(s.lost ? Tr.t("lost", "pierdută") : Double.isNaN(s.tha) ? "–" : Count.n(s.tha, 2) + " t/ha", 16, k.ink, true));
			c.addView(r);
			out.add(c);
		}
		LinearLayout bc = k.cardBox();
		bc.setBackground(k.round(Glass.alpha(k.card, 0.96f), k.px(18), k.edge));
		bc.addView(buttons(word("history", Tr.t("Seasons and comparison", "Sezoane și comparare"), false, new Runnable() {
			public void run() {
				crops.attach(root);
				crops.seasons(p, new ArrayList<Integer>());
			}
		}), word("list", Tr.t("All the records", "Toate înregistrările"), false, new Runnable() {
			public void run() {
				crops.attach(root);
				crops.history(p);
			}
		}), word("upload", Tr.t("Export", "Exportă") + " ›", false, new Runnable() {
			public void run() {
				exportSheet(p);
			}
		})));
		out.add(bc);
		return out;
	}

	private void exportSheet(final Parcels.Parcel p) {
		drop();
		sheet = k.new Sheet(root, "upload", Tr.t("Export", "Exportă") + " · " + p.name);
		sheet.compact = true;
		LinearLayout c = k.col();
		c.addView(TextSize.fixed(k.text(Tr.t("Saved in Downloads.", "Se salvează în Descărcări."), 13, k.dim, false), 13));
		UiKit.Strip w = new UiKit.Strip(act, k.px(8));
		w.add(word(null, "PDF", false, new Runnable() {
			public void run() {
				drop();
				host.export(p, 0);
			}
		}));
		w.add(word(null, "Excel (CSV)", false, new Runnable() {
			public void run() {
				drop();
				host.export(p, 1);
			}
		}));
		w.add(word(null, Tr.t("Everything (ZIP)", "Tot (ZIP)"), false, new Runnable() {
			public void run() {
				drop();
				host.export(p, 2);
			}
		}));
		c.addView(w, k.lp(-1, -2, 10));
		Tour.mark(w.item(0), "ex_pdf");
		Tour.mark(w.item(1), "ex_csv");
		Tour.mark(w.item(2), "ex_all");
		sheet.tour(WinTours.export());
		sheet.show(c);
	}

	// --- Notes in a few taps -------------------------------------------------------------------------

	/** "Note": what kind of note, then its sheet; P is the parcel (null: the one in focus, with the choice of parcel). */
	private void chooser(final Parcels.Parcel p0) {
		drop();
		final List<Parcels.Parcel> all = Parcels.sorted(act);
		if (all.isEmpty()) return;
		final Parcels.Parcel[] cur = { p0 != null ? p0 : Parcels.get(act, focus) != null ? Parcels.get(act, focus) : all.get(0) };
		sheet = k.new Sheet(root, "plus", Tr.t("Note", "Notează"));
		sheet.compact = true;
		LinearLayout c = k.col();
		if (p0 == null && all.size() > 1) {
			String[] names = new String[all.size()];
			int on = 0;
			for (int i = 0; i < all.size(); i++) {
				names[i] = all.get(i).name;
				if (all.get(i).id == cur[0].id) on = i;
			}
			c.addView(k.text(Tr.t("Parcel", "Parcela"), 13, k.dim, false));
			c.addView(k.chips(names, on, new UiKit.Pick() {
				public void pick(int i) {
					if (i >= 0) cur[0] = all.get(i);
				}
			}), k.lp(-1, -2, 4));
		} else c.addView(k.text(cur[0].name, 15, k.dim, true));
		if (c.getChildCount() >= 2) Tour.mark(c.getChildAt(1), "n3_parcel");
		c.addView(k.text(Tr.t("What do you note?", "Ce notezi?"), 13, k.dim, false), k.lp(-1, -2, 12));
		final Runnable[] runs = new Runnable[7];
		String[][] opts = { { "spray", Tr.t("Sprayed", "Stropit") }, { "sprout", Tr.t("Sown", "Semănat") }, { "wheat", Tr.t("Harvested", "Recoltat") },
				{ "drop", Tr.t("Irrigation", "Irigare") }, { "gauge", Tr.t("Measurement", "Măsurătoare") }, { "eye", Tr.t("Observation", "Observație") }, { "note", Tr.t("Note", "Notă") } };
		UiKit.Strip w = new UiKit.Strip(act, k.px(8));
		for (int i = 0; i < opts.length; i++) {
			final int which = i;
			w.add(word(opts[i][0], opts[i][1], false, new Runnable() {
				public void run() {
					Parcels.Parcel p = cur[0];
					drop();
					crops.attach(root);
					if (which == 0) spraySheet(p);
					else if (which == 1) sowChoose(p);
					else if (which == 2) harvestChoose(p);
					else if (which == 3) crops.irrigation(p, null);
					else if (which == 4) crops.measurement(p, null);
					else if (which == 5) observe(p);
					else crops.note(p, null);
				}
			}));
		}
		c.addView(Tour.mark(w, "n3_kind"), k.lp(-1, -2, 6));
		sheet.tour(WinTours.chooser());
		sheet.show(c);
	}

	/** v3.031: the companion opens the window of one kind of note (the numbers of the "Note" sheet), on the parcel P. */
	void noteKind(int which, Parcels.Parcel p) {
		drop();
		crops.attach(root);
		if (which == 0) spraySheet(p);
		else if (which == 1) sowChoose(p);
		else if (which == 2) harvestChoose(p);
		else if (which == 3) crops.irrigation(p, null);
		else if (which == 4) crops.measurement(p, null);
		else if (which == 5) observe(p);
		else crops.note(p, null);
	}

	private void harvestChoose(Parcels.Parcel p) {
		Crops.State st = CropStore.state(act, p);
		int i = -1;
		for (int j = 0; j < st.subs.size() && i < 0; j++) if (st.subs.get(j).crop() != null && st.subs.get(j).sow.length() == 10) i = j;
		for (int j = 0; j < st.subs.size() && i < 0; j++) if (st.subs.get(j).crop() != null) i = j;
		if (i < 0) {
			act.toast(Tr.t("This parcel has no crop to harvest.", "Parcela nu are cultură de recoltat."));
			return;
		}
		crops.harvest(p, i);
	}

	private void sowChoose(Parcels.Parcel p) {
		Crops.State st = CropStore.state(act, p);
		int i = -1;
		for (int j = 0; j < st.subs.size() && i < 0; j++) if (st.subs.get(j).crop.length() > 0) i = j;
		if (i < 0) {
			host.edit(p);
			return;
		}
		sowSheet(p, i);
	}

	/** Sprayed: the product used last time is ticked, with its dose; one tap on Save. A product with no dose asks for it (v3.030.04, Viorel 30.12). */
	/** A number written with a point shows with the language's decimal sign (a comma, but in English). */
	private static String dec(String s) {
		String l = Tr.lang();
		return "en".equals(l) || "us".equals(l) ? s : s.replace('.', ',');
	}

	private void spraySheet(final Parcels.Parcel p) {
		drop();
		crops.attach(root);
		sheet = k.new Sheet(root, "spray", Tr.t("Sprayed", "Stropit") + " · " + p.name);
		sheet.compact = true;
		LinearLayout c = k.col();
		final List<String> used = CropStore.products(act);
		final String[] pick = { used.isEmpty() ? "" : used.get(0) };
		final TextView dose = k.text("", 14, k.ink, true);
		// the dose is written here when the product has none from before: a number and its unit, as in the full form
		final EditText doseIn = k.field(null, Tr.t("Dose (required)", "Doză (cerută)"), "", "0,8", true);
		final String[] unit = { "l/ha" };
		final LinearLayout doseRow = k.row();
		doseRow.addView((View) doseIn.getTag(), new LinearLayout.LayoutParams(0, -2, 1));
		LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, -2);
		ul.leftMargin = k.px(8);
		doseRow.addView(k.chips(new String[] { "l/ha", "kg/ha" }, 0, new UiKit.Pick() {
			public void pick(int i) {
				unit[0] = i == 1 ? "kg/ha" : "l/ha";
			}
		}), ul);
		final TextView need = k.text(Tr.t("Write the dose and its unit, to be able to save.", "Scrie doza și unitatea, ca să poți salva."), 13, k.dark ? k.warnR : 0xFFB3261E, false);
		final Box<Boolean> asks = new Box<Boolean>(false);
		final View[] doseLab = new View[1];
		final Runnable fill = new Runnable() {
			public void run() {
				Crops.Ev last = crops.lastTreat(p, pick[0]);
				boolean has = pick[0].length() > 0 && last != null && last.get("dose").length() > 0;
				asks.v = pick[0].length() > 0 && !has;
				dose.setVisibility(asks.v ? View.GONE : View.VISIBLE);
				doseRow.setVisibility(asks.v ? View.VISIBLE : View.GONE);
				need.setVisibility(asks.v ? View.VISIBLE : View.GONE);
				if (doseLab[0] != null) doseLab[0].setVisibility(asks.v ? View.GONE : View.VISIBLE);
				dose.setText(pick[0].length() == 0 ? "–" : has ? dec(last.get("dose")) + " " + last.get("unit") + " · " + Tr.t("as last time", "ca data trecută") : "");
			}
		};
		if (used.isEmpty()) {
			c.addView(k.text(Tr.t("No product written yet.", "Niciun produs scris încă."), 14.5f, k.ink, false));
		} else {
			c.addView(k.text(Tr.t("Product", "Produs"), 13, k.dim, false));
			final String[] names = new String[Math.min(3, used.size())];
			for (int i = 0; i < names.length; i++) names[i] = used.get(i);
			c.addView(k.chips(names, 0, new UiKit.Pick() {
				public void pick(int i) {
					pick[0] = i >= 0 ? names[i] : "";
					fill.run();
				}
			}), k.lp(-1, -2, 4));
			Tour.mark(c.getChildAt(c.getChildCount() - 1), "sp_product");
			LinearLayout box = k.cardBox();
			final TextView doseLabel = k.text(Tr.t("Dose", "Doză"), 12, k.dim, false);
			box.addView(doseLabel);
			box.addView(dose);
			doseLab[0] = doseLabel;
			box.addView(doseRow, k.lp(-1, -2, 4));
			box.addView(need, k.lp(-1, -2, 4));
			box.addView(k.text(Tr.t("When: now · all the parcel", "Când: acum · toată parcela"), 13.5f, k.ink, false), k.lp(-1, -2, 6));
			c.addView(Tour.mark(box, "sp_dose"), k.lp(-1, -2, 10));
			c.addView(TextSize.fixed(k.text(Tr.t("The pause and the weather are saved too.", "Se scriu și pauza și vremea."), 12.5f, k.dim, false), 12.5f), k.lp(-1, -2, 8));
			fill.run();
		}
		ViewGroup more = new UiKit.Wrap(act, k.px(8));
		more.addView(word(null, Tr.t("Another product, more details", "Alt produs, mai multe detalii") + " ›", false, new Runnable() {
			public void run() {
				drop();
				crops.attach(root);
				crops.treatment(p, null);
				// v3.032.01 (Viorel 31.12): the full form's Save notes the spraying; "Sprayed" does not come back (a second Save noted it twice)
			}
		}));
		c.addView(Tour.mark(more, "sp_more"), k.lp(-2, -2, 10));
sheet.tour(WinTours.spray());
				if (used.isEmpty()) sheet.show(c);
		else {
			sheet.buttons(c, Tr.t("Save", "Salvează"), new Runnable() {
				public void run() {
					if (pick[0].length() == 0) return;
					double dv = Double.NaN;
					String un = null;
					if (asks.v) {
						double d = UiKit.num(doseIn);
						if (Double.isNaN(d) || d <= 0) {
							doseIn.setError(Tr.t("Write the dose", "Scrie doza"));
							need.setVisibility(View.VISIBLE);
							return;
						}
						dv = d;
						un = unit[0];
					}
					done(Tr.t("Sprayed: noted in the journal", "Stropit: notat în jurnal"), crops.quickTreat(p, pick[0], dv, un));
				}
			});
			sheet.show(c);
		}
	}

	/** A value a closure can change. */
	private static final class Box<T> {
		T v;

		Box(T v) {
			this.v = v;
		}
	}

	/** Sown today: the crop as planned; one tap on Save. */
	private void sowSheet(final Parcels.Parcel p, final int sub) {
		drop();
		crops.attach(root);
		final Crops.State st = CropStore.state(act, p);
		if (sub < 0 || sub >= st.subs.size() || st.subs.get(sub).crop.length() == 0) {
			host.edit(p);
			return;
		}
		Crops.Sub s = st.subs.get(sub);
		sheet = k.new Sheet(root, "sprout", Tr.t("Sown", "Semănat") + " · " + p.name);
		sheet.compact = true;
		LinearLayout c = k.col();
		LinearLayout box = k.cardBox();
		box.addView(k.text(Tr.t("Crop", "Cultura"), 12, k.dim, false));
		box.addView(k.text(cropName(s) + (s.variety.length() > 0 ? " · " + s.variety : ""), 17, k.ink, true));
		double h = CropStore.hectares(p, st, sub);
		box.addView(k.text(Tr.t("Area: %a · When: today", "Suprafață: %a · Când: azi").replace("%a", Double.isNaN(h) ? "–" : ha(h)), 13.5f, k.ink, false), k.lp(-1, -2, 6));
		c.addView(Tour.mark(box, "sw_crop"));
		// v3.030 (faza 3.a): what was sown, in more detail, only for who wants to write it
		final String unit = Crops.densityUnit(s.crop);
		final EditText dens = k.field(null, Tr.t("Density, %s", "Densitate, %s").replace("%s", Crops.densityUnitName(unit)), "", unit.equals("plants") ? "70000" : "500", true);
		final EditText gap = k.field(null, Tr.t("Between rows, cm", "Între rânduri, cm"), "", unit.equals("plants") ? "70" : "12,5", true);
		final EditText fert = k.field(null, Tr.t("Fertiliser (optional)", "Îngrășământ (opțional)"), "", "DAP 18-46-0", false);
		fert.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		final EditText fertKg = k.field(null, Tr.t("Amount, kg/ha", "Cantitate, kg/ha"), "", "150", true);
		final LinearLayout rows = k.col(), manure = k.col();
		if (unit.length() > 0) {
			LinearLayout r = k.row();
			r.setBaselineAligned(false);
			r.addView((View) dens.getTag(), new LinearLayout.LayoutParams(0, -1, 1));
			LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -1, 1);
			l.leftMargin = k.px(10);
			r.addView((View) gap.getTag(), l);
			rows.addView(r, k.lp(-1, -2, 8));
		} else rows.addView((View) gap.getTag(), k.lp(-1, -2, 8));
		manure.addView((View) fert.getTag(), k.lp(-1, -2, 8));
		manure.addView((View) fertKg.getTag(), k.lp(-1, -2, 8));
		rows.setVisibility(View.GONE);
		manure.setVisibility(View.GONE);
		c.addView(Tour.mark(rows, "sw_density"));
		c.addView(Tour.mark(manure, "sw_fert"));
		UiKit.Strip add = new UiKit.Strip(act, k.px(8));
		final View[] plus = new View[2];
		plus[0] = word("plus", unit.length() > 0 ? Tr.t("Density and rows", "Densitate și rând") : Tr.t("Between rows", "Între rânduri"), false, new Runnable() {
			public void run() {
				rows.setVisibility(View.VISIBLE);
				plus[0].setVisibility(View.GONE);
			}
		});
		plus[1] = word("plus", Tr.t("Fertiliser", "Îngrășământ"), false, new Runnable() {
			public void run() {
				manure.setVisibility(View.VISIBLE);
				plus[1].setVisibility(View.GONE);
			}
		});
		add.add(plus[0]);
		add.add(plus[1]);
		c.addView(Tour.mark(add, "sw_more"), k.lp(-1, -2, 10));
		LinearLayout more = word(null, Tr.t("Another crop or date", "Altă cultură sau dată") + "\u00a0›", false, new Runnable() {
			public void run() {
				drop();
				host.edit(p);
			}
		});
		add.add(Tour.mark(more, "sw_other"));
		pin(c, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				java.util.Map<String, String> x = new java.util.LinkedHashMap<String, String>();
				if (unit.length() > 0 && number(dens).length() > 0) {
					x.put("dens", number(dens));
					x.put("dunit", unit);
				}
				x.put("row", number(gap));
				x.put("fert", fert.getText().toString().trim());
				x.put("fertkg", number(fertKg));
				done(Tr.t("Sown: noted in the journal", "Semănat: notat în jurnal"), crops.quickSow(p, sub, x));
			}
		});
sheet.tour(WinTours.sow());
				sheet.show(c);
	}

	/** The number written in E ("" none or not a number). */
	private static String number(EditText e) {
		double v = UiKit.num(e);
		return Double.isNaN(v) ? "" : Crops.num(v);
	}

	/** Cancel / Save: held at the bottom of a small phone or with large text, so it is seen without scrolling. */
	void pin(LinearLayout c, String label, Runnable run) {
		android.util.DisplayMetrics m = act.getResources().getDisplayMetrics();
		boolean tight = m.widthPixels < k.px(600) && (m.heightPixels < k.px(700) || TextSize.get(act) * act.getResources().getConfiguration().fontScale > 1);
		if (!tight) {
			sheet.buttons(c, label, run);
			return;
		}
		LinearLayout f = k.col();
		sheet.buttons(f, label, run);
		sheet.footer = f;
	}

	// ---- v3.030 (faza 3.b): an observation: weeds, diseases, pests, plants per square metre ----

	private void observe(final Parcels.Parcel p) {
		drop();
		crops.attach(root);
		sheet = k.new Sheet(root, "eye", Tr.t("Observation", "Observație") + " · " + p.name);
		sheet.compact = true;
		LinearLayout c = k.col();
		final int[] what = { 1 }, amount = { 1 }, when = { 0 };
		final String[] seen = new String[Crops.SEEN.length];
		for (int i = 0; i < seen.length; i++) seen[i] = Crops.seenName(Crops.SEEN[i]);
		final LinearLayout some = k.col(), count = k.col();
		LinearLayout g = k.col();
		g.addView(k.text(Tr.t("What did you see?", "Ce ai văzut?"), 13, k.dim, false));
		boolean[] on = new boolean[seen.length];
		on[what[0]] = true;
		g.addView(k.chipsWrap(seen, on, false, new UiKit.Pick() {
			public void pick(int i) {
				if (i < 0) return;
				what[0] = i;
				some.setVisibility(i == 3 ? View.GONE : View.VISIBLE);
				count.setVisibility(i == 3 ? View.VISIBLE : View.GONE);
			}
		}), k.lp(-1, -2, 4));
		c.addView(Tour.mark(g, "ob_what"));
		final EditText name = k.field(null, Tr.t("Which one (optional)", "Care anume (opțional)"), "", "", false);
		name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		some.addView((View) name.getTag(), k.lp(-1, -2, 8));
		some.addView(k.text(Tr.t("How much?", "Cât de mult?"), 13, k.dim, false), k.lp(-1, -2, 12));
		String[] much = new String[Crops.AMOUNTS.length];
		for (int i = 0; i < much.length; i++) much[i] = Crops.amountName(Crops.AMOUNTS[i]);
		some.addView(k.chipsWrap(much, new boolean[] { false, true, false }, false, new UiKit.Pick() {
			public void pick(int i) {
				if (i >= 0) amount[0] = i;
			}
		}), k.lp(-1, -2, 4));
		c.addView(Tour.mark(some, "ob_how"));
		count.addView(k.text(Tr.t("When did you count?", "Când ai numărat?"), 13, k.dim, false), k.lp(-1, -2, 12));
		String[] times = { Crops.countName("emerge"), Crops.countName("winter") };
		count.addView(k.chipsWrap(times, new boolean[] { true, false }, false, new UiKit.Pick() {
			public void pick(int i) {
				if (i >= 0) when[0] = i;
			}
		}), k.lp(-1, -2, 4));
		final EditText plants = k.field(null, Tr.t("Plants per m²", "Plante pe m²"), "", "", true);
		count.addView((View) plants.getTag(), k.lp(-1, -2, 8));
		count.setVisibility(View.GONE);
		c.addView(Tour.mark(count, "ob_count"));
		final String[] date = { Crops.today() };
		c.addView(Tour.mark(crops.dateBox(date, Tr.t("Date", "Data")), "date"), k.lp(-1, -2, 10));
		final EditText note = k.field(c, Tr.t("Note (optional)", "Notă (opțional)"), "", "", false);
		Tour.mark((View) note.getTag(), "note");
		note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		pin(c, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				Crops.Ev e = CropStore.ev(Crops.OBS, "");
				e.date = date[0];
				e.put("what", Crops.SEEN[what[0]]);
				if (what[0] == 3) {
					if (number(plants).length() == 0) {
						act.toast(Tr.t("Write the number of plants.", "Scrie numărul de plante."));
						return;
					}
					e.put("plants", number(plants)).put("when", when[0] == 1 ? "winter" : "emerge");
				} else e.put("name", name.getText().toString().trim()).put("amount", Crops.AMOUNTS[amount[0]]);
				e.put("note", note.getText().toString().trim());
				final long id = p.id, at;
				CropStore.add(act, id, e);
				at = e.at;
				Log.i(act, "FERMIER", "observație notată pe " + p.name + ": " + e.get("what"));
				done(Tr.t("Observation: noted in the journal", "Observație: notată în jurnal"), new Runnable() {
					public void run() {
						CropStore.delete(act, id, at);
					}
				});
			}
		});
		sheet.tour(WinTours.observe());
		sheet.show(c);
	}

	private View undoBar;
	/** The tag of the "Saved · Undo" bar: the robot's phone never covers it. */
	static final Object UNDO = new Object();
	private String undoMsg;
	private Runnable undoRun;
	private long undoEnd;

	/** v3.031: the farmer saved a record here (the companion asks what else). */
	Runnable changed;

	private void done(String msg, final Runnable undo) {
		if (sheet != null) sheet.close();
		sheet = null;
		show(focus, tab);
		showUndo(msg, undo);
		if (changed != null) changed.run();
	}

	void showUndo(String msg, Runnable undo) {
		dropUndo();
		if (undo != null) undoBar(msg, undo, android.os.SystemClock.uptimeMillis() + 8000);
	}

	/** The bar, until END; a page built again meanwhile (refresh) puts it back. */
	private void undoBar(String msg, final Runnable undo, long end) {
		undoMsg = msg;
		undoRun = undo;
		undoEnd = end;
		final LinearLayout r = k.row();
		r.setGravity(Gravity.CENTER_VERTICAL);
		r.setPadding(k.px(16), k.px(6), k.px(8), k.px(6));
		r.setBackground(k.round(k.dark ? 0xFF3A3A37 : 0xFF2B2B29, k.px(24), 0));
		TextView t = k.text(msg, 14.5f, 0xFFFFFFFF, false);
		r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
		TextView u = k.text(Tr.t("Undo", "Anulează"), 14.5f, 0xFFFFB38A, true);
		u.setMinHeight(k.px(44));
		u.setGravity(Gravity.CENTER);
		u.setPadding(k.px(14), 0, k.px(14), 0);
		u.setContentDescription(Tr.t("Undo", "Anulează"));
		u.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				dropUndo();
				undo.run();
				show(focus, tab);
			}
		});
		r.addView(u);
		// in the middle of the part of the page that is free (half of it beside the robot's phone)
		final FrameLayout hold = new FrameLayout(act);
		hold.addView(r, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL));
		FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
		lp.bottomMargin = k.px(!Tour.robotSide() && act.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 24 : 96);
		lp.leftMargin = Tour.insetLeft() + k.px(16);
		lp.rightMargin = Tour.insetRight() + k.px(16);
		r.setTag(UNDO);
		undoBar = hold;
		root.addView(hold, lp);
		hold.postDelayed(new Runnable() {
			public void run() {
				if (undoBar == hold) dropUndo();
			}
		}, Math.max(0, end - android.os.SystemClock.uptimeMillis()));
	}

	void dropUndo() {
		if (undoBar != null && undoBar.getParent() == root) root.removeView(undoBar);
		undoBar = null;
	}

	/** v3.040: a count changed and its window is closed: the page shows it, the companion asks what else. */
	void counted() {
		refresh();
		if (changed != null) changed.run();
	}

	/** Redraws the page (a record was saved elsewhere). */
	void refresh() {
		// v3.032.01: "Saved · Undo" stays when the page is built again (sideways, the robot's "What else?" took it away at once)
		boolean told = undoBar != null && undoBar.getParent() == root && android.os.SystemClock.uptimeMillis() < undoEnd;
		show(focus, tab);
		if (told) undoBar(undoMsg, undoRun, undoEnd);
	}
}
