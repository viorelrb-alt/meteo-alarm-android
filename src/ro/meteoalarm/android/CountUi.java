package ro.meteoalarm.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Count;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.040 (Fermier 3.0, faza 4; mockups approved by Viorel 01.01.2027): "Count in the field": what the Production card shows
 * of a crop's count, the window with its samples and the window of one sample. Every change is written in the parcel's log
 * at once, without internet.
 */
final class CountUi {
	private final FarmActivity act;
	private final UiKit k;
	private final FrameLayout root;
	private final Farm3Page page;

	/** The parcel and the piece whose count is open, its fact in the log (null: not written yet) and the count itself. */
	private Parcels.Parcel p;
	private int sub;
	private Crops.Ev ev;
	private Count c;
	/** Something was written since the list of samples opened: the page under it is out of date. */
	private boolean dirty;

	CountUi(FarmActivity act, UiKit k, FrameLayout root, Farm3Page page) {
		this.act = act;
		this.k = k;
		this.root = root;
		this.page = page;
	}

	private int amber() {
		return k.dark ? k.warnY : 0xFF9A5B00;
	}

	private int green() {
		return k.dark ? k.good : 0xFF15803D;
	}

	private int red() {
		return k.dark ? k.warnR : 0xFFB3261E;
	}

	private static String where(Crops.State st, int i) {
		return st.split() ? String.valueOf(st.subs.get(i).code) : "";
	}

	// --- On the Production card ------------------------------------------------------------------------

	/** The counts of the crops now on P, the last estimate beside its harvest, and "Count in the field" (only for crops it fits). */
	void card(LinearLayout to, final Parcels.Parcel p, Crops.State st, List<Crops.Season> seasons) {
		List<Crops.Ev> evs = CropStore.events(act, p.id);
		int first = -1;
		for (int i = 0; i < st.subs.size(); i++) {
			Crops.Sub s = st.subs.get(i);
			if (!Count.fits(s)) continue;
			if (first < 0) first = i;
			Crops.Ev e = Count.find(evs, where(st, i), s.crop, s.sow, "");
			if (e == null || Count.blank(e)) continue;
			LinearLayout z = k.col();
			z.addView(k.text(Tr.t("Counted in the field", "Numărat în câmp") + (st.split() ? " · " + s.code + " " + page.cropName(s) : ""), 12.5f, k.dim, false));
			result(z, Count.of(e), false);
			to.addView(z, k.lp(-1, -2, 12));
		}
		if (!seasons.isEmpty()) {
			Crops.Season s = seasons.get(0);
			Crops.Sub now = s.where.length() > 0 ? st.sub(s.where.charAt(0)) : st.subs.get(0);
			Count.Versus v = now == null || now.crop.length() > 0 ? null : Count.versus(s, evs);
			if (v != null) to.addView(versus(s, v), k.lp(-1, -2, 12));
		}
		if (first < 0) return;
		final int at = first;
		LinearLayout w = new LinearLayout(act);
		w.addView(Tour.mark(page.word("tally", Tr.t("Count in the field", "Numără în câmp"), true, new Runnable() {
			public void run() {
				page.drop();
				open(p, at);
			}
		}), "f3_count"), new LinearLayout.LayoutParams(-2, -2));
		to.addView(w, k.lp(-2, -2, 12));
	}

	private View versus(Crops.Season s, Count.Versus v) {
		LinearLayout z = k.col();
		String crop = s.agro() != null ? s.agro().name() : s.crop;
		z.addView(k.text(Tr.t("Estimated and harvested", "Estimat și recoltat") + " · " + crop + " " + s.harvest.substring(0, 4), 12.5f, k.dim, false));
		z.addView(pair(Tr.t("Estimated in the field", "Estimat în câmp"), Count.t(v.est) + " t/ha"), k.lp(-1, -2, 4));
		z.addView(pair(Tr.t("Harvested", "Recoltat"), (Double.isNaN(v.raw) ? Count.n(v.got, 2) : Count.t(v.got)) + " t/ha"), k.lp(-1, -2, 4));
		if (Double.isNaN(v.diff)) {
			z.addView(k.text(noMoisture(s), 13, k.dim, false), k.lp(-1, -2, 4));
			return z;
		}
		z.addView(pair(Tr.t("Difference", "Diferență"), Count.difference(v)), k.lp(-1, -2, 4));
		String t = Tr.t("Both at %s % moisture.", "Ambele la umiditatea de %s %.").replace("%s", Count.n(v.base, 1)).replace(" %", "\u00a0%");
		if (!Double.isNaN(v.raw)) t += " " + Tr.t("Written at the harvest: %a t/ha at %b %.", "Scris la recoltare: %a t/ha la %b %.").replace("%a", Count.n(v.raw, 2)).replace("%b", Count.n(v.rawMoist, 1)).replace(" %", "\u00a0%");
		z.addView(k.text(t, 13, k.dim, false), k.lp(-1, -2, 4));
		return z;
	}

	private static String noMoisture(Crops.Season s) {
		return Double.isNaN(s.moist) ? Tr.t("The moisture at the harvest is not written, so the two cannot be compared directly.", "Umiditatea la recoltare nu e scrisă, deci cele două nu se pot compara direct.")
				: Tr.t("The moisture of the grains weighed at the count is not written, so the two cannot be compared directly.",
						"Umiditatea boabelor cântărite la numărătoare nu e scrisă, deci cele două nu se pot compara direct.");
	}

	private View pair(String a, String b) {
		UiKit.Wrap w = new UiKit.Wrap(act, k.px(8));
		w.addView(k.text(a, 15.5f, k.ink, false));
		w.addView(k.text(b, 15.5f, k.ink, true));
		return w;
	}

	/** The line of a season in History; "" none. */
	static String versusLine(Count.Versus v) {
		if (v == null) return "";
		String s = Tr.t("estimated in the field %s t/ha", "estimat în câmp %s t/ha").replace("%s", Count.t(v.est));
		if (Double.isNaN(v.diff)) return s + " · " + Tr.t("not compared: the moisture is missing", "necomparat: lipsește umiditatea");
		return s + " · " + Tr.t("difference %a, at %b % moisture", "diferență %a, la %b % umiditate").replace("%b", Count.n(v.base, 1)).replace("%a", Count.difference(v)).replace(" %", "\u00a0%");
	}

	/** The estimate, or how many samples are still needed: on the card and at the top of the window. */
	private void result(LinearLayout to, Count c, boolean window) {
		int n = c.list.size(), left = Count.MIN - n;
		boolean ok = !Double.isNaN(c.mean());
		UiKit.Wrap r = new UiKit.Wrap(act, k.px(8));
		TextView big = k.text(ok ? Count.t(c.mean()) + " t/ha" : left > 0 ? Count.some(n) : Tr.t("%n samples", "%n probe").replace("%n", "" + n), 24, k.ink, true);
		big.setMaxLines(1);
		r.addView(big);
		LinearLayout hold = new LinearLayout(act);
		hold.setPadding(0, k.px(5), 0, k.px(3));
		hold.addView(page.chip(ok ? Tr.t("estimated from %n samples", "estimat din %n probe").replace("%n", "" + n) : Tr.t("no estimate yet", "încă fără estimare"), ok ? amber() : k.dim));
		r.addView(hold);
		to.addView(r, k.lp(-1, -2, window ? 0 : 6));
		if (!ok) {
			String t = left == Count.MIN ? Tr.t("Take 5 samples from different places of the parcel, not only from the edge.", "Ia 5 probe din locuri diferite ale parcelei, nu doar de la margine.")
					: left == 1 ? Tr.t("Take one more sample, from another place of the parcel, not only from the edge.", "Mai ia o probă din alt loc al parcelei, nu doar de la margine.")
							: left > 1 ? Tr.t("Take %n more samples from other places of the parcel, not only from the edge.", "Mai ia %n probe din alte locuri ale parcelei, nu doar de la margine.").replace("%n", "" + left)
									: Tr.t("Write the mass of 1000 grains to see the estimate.", "Scrie masa a 1000 de boabe ca să vezi estimarea.");
			to.addView(k.text(t, 14, k.ink, false), k.lp(-1, -2, 4));
			return;
		}
		double b = c.base();
		String at = Double.isNaN(b) ? Tr.t("the moisture of the grains weighed is not written", "umiditatea boabelor cântărite nu e scrisă")
				: Tr.t("at %s % moisture", "la umiditatea de %s %").replace("%s", Count.n(b, 1)).replace(" %", "\u00a0%");
		String tot = Double.isNaN(c.ha) ? "" : Tr.t("%a t on %b ha", "%a t pe %b ha").replace("%a", Count.n(c.mean() * c.ha, c.mean() * c.ha < 100 ? 1 : 0)).replace("%b", String.format(Locale.ROOT, "%.2f", c.ha).replace('.', Tr.dot())) + " · ";
		to.addView(k.text(tot + at, 14, k.ink, false), k.lp(-1, -2, 2));
		if (window) to.addView(new Dots(c), k.lp(-1, -2, 10));
		double[] e = c.ends();
		to.addView(k.text(Tr.t("The samples: from %a to %b t/ha", "Probele: de la %a la %b t/ha").replace("%a", Count.t(e[0])).replace("%b", Count.t(e[1])), 13, k.dim, false), k.lp(-1, -2, 2));
		if (c.crop.equals("sunflower") && !c.own) to.addView(unsure(), k.lp(-1, -2, 6));
	}

	/** Sunflower: the guide mass can be far from this crop's (the sources give 32 to 98 g). */
	private TextView unsure() {
		return k.text(Tr.t("%s g for 1000 seeds can be far from your crop: weigh 1000 seeds for a good estimate.", "%s g la 1000 de semințe poate greși mult: cântărește 1000 de semințe pentru o estimare bună.")
				.replace("%s", Count.n(Count.guide("sunflower"), 1)), 14, amber(), true);
	}

	/** A dot for each sample, from the lowest to the highest; the line is their mean. */
	private final class Dots extends View {
		private final Count c;
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final RectF r = new RectF();

		Dots(Count c) {
			super(act);
			this.c = c;
			setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the words under it say the same
		}

		@Override
		protected void onMeasure(int w, int h) {
			setMeasuredDimension(MeasureSpec.getSize(w), k.px(22));
		}

		private float x(double v, double[] e, float rad) {
			return e[1] - e[0] < 1e-9 ? getWidth() / 2f : rad + (float) ((v - e[0]) / (e[1] - e[0])) * (getWidth() - 2 * rad);
		}

		@Override
		protected void onDraw(Canvas g) {
			float rad = k.px(6), y = getHeight() / 2f;
			double[] e = c.ends();
			p.setColor(k.edge);
			r.set(0, y - k.px(3), getWidth(), y + k.px(3));
			g.drawRoundRect(r, k.px(3), k.px(3), p);
			p.setColor(k.dim);
			for (Count.Sample s : c.list) g.drawCircle(x(c.tha(s), e, rad), y, rad, p);
			p.setColor(k.ink);
			float m = x(c.mean(), e, rad);
			r.set(m - k.px(2), 0, m + k.px(2), getHeight());
			g.drawRoundRect(r, k.px(2), k.px(2), p);
		}
	}

	// --- The samples --------------------------------------------------------------------------------------

	/** Opens the count of piece I of parcel P (a new one when it has none). */
	void open(Parcels.Parcel p, int i) {
		this.p = p;
		sub = i;
		Crops.State st = CropStore.state(act, p);
		Crops.Sub s = st.subs.get(i);
		List<Crops.Ev> evs = CropStore.events(act, p.id);
		ev = Count.find(evs, where(st, i), s.crop, s.sow, "");
		c = ev != null ? Count.of(ev) : new Count();
		if (ev == null) {
			c.crop = s.crop;
			c.type = s.ctype;
			c.unit = c.named() ? Count.EAR : Count.unitOf(s.crop);
		}
		c.sow = s.sow;
		c.ha = CropStore.hectares(p, st, i);
		if (Double.isNaN(c.row)) c.row = Count.sownRow(evs, where(st, i), s.crop, s.sow);
		list();
	}

	/** Writes the count in the parcel's log now. */
	private void keep(boolean dated) {
		boolean fresh = ev == null;
		if (fresh) ev = CropStore.ev(Crops.COUNT, where(CropStore.state(act, p), sub));
		else if (dated) {
			Crops.Ev now = CropStore.ev(Crops.COUNT, ev.where);
			ev.date = now.date;
			ev.time = now.time;
		}
		c.into(ev);
		if (fresh) CropStore.add(act, p.id, ev);
		else CropStore.change(act, p.id, ev);
		dirty = true;
	}

	private LinearLayout box() {
		LinearLayout b = k.cardBox();
		b.setBackground(k.round(k.card, k.px(16), k.edge));
		return b;
	}

	private static void put(LinearLayout field, TextView chip) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
		l.bottomMargin = field.getResources().getDisplayMetrics().densityDpi * 6 / 160;
		field.addView(chip, l);
	}

	private abstract static class Typed implements TextWatcher {
		abstract void typed();

		public void beforeTextChanged(CharSequence s, int a, int b, int c) {
		}

		public void onTextChanged(CharSequence s, int a, int b, int c) {
		}

		public void afterTextChanged(Editable s) {
			typed();
		}
	}

	private static String shown(double v) {
		return Double.isNaN(v) ? "" : Count.n(v, 2);
	}

	private void list() {
		page.drop();
		final Crops.State st = CropStore.state(act, p);
		final UiKit.Sheet sheet = k.new Sheet(root, "tally", Tr.t("Samples", "Probe") + " · " + p.name);
		page.sheet = sheet;
		sheet.compact = true;
		sheet.full = true;
		LinearLayout v = k.col();
		if (st.split()) {
			final List<Integer> at = new ArrayList<Integer>();
			List<String> names = new ArrayList<String>();
			for (int i = 0; i < st.subs.size(); i++) if (Count.fits(st.subs.get(i))) {
				at.add(i);
				names.add(st.subs.get(i).code + " " + page.cropName(st.subs.get(i)));
			}
			v.addView(Tour.mark(k.chips(names.toArray(new String[0]), at.indexOf(sub), new UiKit.Pick() {
				public void pick(int i) {
					open(p, i < 0 ? sub : at.get(i));
				}
			}), "ct_sub"), k.lp(-1, -2, 0));
		}
		if (c.named() && c.list.isEmpty()) {
			LinearLayout q = k.col();
			q.addView(k.text(Tr.t("What do you count at “%s”?", "Ce numeri la „%s”?").replace("%s", c.crop), 13, k.dim, false));
			String[] names = new String[Count.UNITS.length];
			int on = 0;
			for (int i = 0; i < names.length; i++) {
				names[i] = Count.unitName(Count.UNITS[i]);
				if (Count.UNITS[i].equals(c.unit)) on = i;
			}
			q.addView(k.chips(names, on, new UiKit.Pick() {
				public void pick(int i) {
					if (i >= 0) c.unit = Count.UNITS[i];
					if (i >= 0 && ev != null) keep(false);
					list();
				}
			}), k.lp(-1, -2, 4));
			v.addView(Tour.mark(q, "ct_unit"), k.lp(-1, -2, 0));
		}
		final LinearLayout res = box(), rows = box();
		v.addView(Tour.mark(res, "ct_result"), k.lp(-1, -2, 8));
		v.addView(Tour.mark(rows, "ct_list"), k.lp(-1, -2, 8));
		final EditText mass = k.field(null, Tr.t("Mass of 1000 grains, g", "Masa a 1000 de boabe, g"), shown(c.mass()), shown(Count.guide(c.crop)), true);
		final LinearLayout mb = (LinearLayout) mass.getTag();
		final TextView chip = page.chip("", k.dim);
		put(mb, chip);
		final EditText loss = k.field(null, Tr.t("Losses, kg/ha (optional)", "Pierderi, kg/ha (opțional)"), shown(c.loss), "", true);
		v.addView(two(Tour.mark(mb, "ct_mass"), Tour.mark((View) loss.getTag(), "ct_loss")), k.lp(-1, -2, 8));
		final EditText moist = k.field(null, Tr.t("Moisture of the grains weighed, % (optional)", "Umiditatea boabelor cântărite, % (opțional)"), shown(c.moist), "", true);
		v.addView(Tour.mark((View) moist.getTag(), "ct_moist"), k.lp(-1, -2, 8));
		Agro.Crop known = Agro.crop(c.crop);
		final TextView src = TextSize.fixed(k.text(known == null ? "" : Tr.t("Guide value", "Valoare orientativă") + " · " + known.name() + ": " + Count.guideSource(c.crop), 13, k.dim, false), 13);
		v.addView(src, k.lp(-1, -2, 8));
		final Runnable draw = new Runnable() {
			public void run() {
				res.removeAllViews();
				result(res, c, true);
				rows(rows);
				String t = c.own ? Tr.t("from you", "de la tine") : c.named() ? Tr.t("to fill in", "de completat") : Tr.t("estimated", "estimat");
				int col = c.own ? green() : c.named() ? k.dim : amber();
				chip.setText(t);
				chip.setTextColor(col);
				chip.setBackground(k.round(0, k.px(12), col));
				chip.setPadding(k.px(9), k.px(2), k.px(9), k.px(2));
				((View) moist.getTag()).setVisibility(c.own ? View.VISIBLE : View.GONE);
				src.setVisibility(c.own || c.named() ? View.GONE : View.VISIBLE);
			}
		};
		draw.run();
		mass.addTextChangedListener(new Typed() {
			void typed() {
				double x = UiKit.num(mass);
				c.own = x > 0;
				c.mass = c.own ? x : Double.NaN;
				keep(false);
				draw.run();
			}
		});
		loss.addTextChangedListener(new Typed() {
			void typed() {
				double x = UiKit.num(loss);
				c.loss = x > 0 ? x : Double.NaN;
				keep(false);
				draw.run();
			}
		});
		moist.addTextChangedListener(new Typed() {
			void typed() {
				double x = UiKit.num(moist);
				c.moist = x > 0 && x < 100 ? x : Double.NaN;
				keep(false);
				draw.run();
			}
		});
		sheet.onClose = new Runnable() {
			public void run() {
				if (page.sheet == sheet) page.sheet = null;
				if (!dirty) return;
				dirty = false;
				Log.i(act, "FERMIER", "numărătoare pe " + p.name + ": " + c.list.size() + " probe" + (Double.isNaN(c.mean()) ? "" : ", " + Crops.num(c.mean()) + " t/ha"));
				page.counted();
			}
		};
		sheet.tour(WinTours.samples());
		sheet.show(v);
	}

	/** The samples, one on a row (a tap corrects it), and "Sample N" for the next one. */
	private void rows(LinearLayout b) {
		b.removeAllViews();
		b.addView(k.text(Tr.t("Samples", "Probe"), 13, k.dim, false));
		boolean yields = !Double.isNaN(c.mass());
		for (int i = 0; i < c.list.size(); i++) {
			final int at = i;
			Count.Sample s = c.list.get(i);
			LinearLayout r = k.row();
			r.setMinimumHeight(k.px(48));
			r.setPadding(0, k.px(6), 0, k.px(6));
			r.addView(k.text("" + (i + 1), 15, k.dim, true), new LinearLayout.LayoutParams(k.px(24 * Math.max(1, k.ts * 0.8f)), -2));
			UiKit.Wrap w = new UiKit.Wrap(act, k.px(5));
			String d = c.density(s), g = Tr.t("%n grains", "%n boabe").replace("%n", Count.n(c.grains(s), c.unit.equals(Count.POD) ? 1 : 0));
			for (String part : new String[] { d, "· " + g }) {
				TextView t = k.line(part, 15, k.ink, false);
				t.setPadding(0, k.px(1), 0, k.px(1));
				w.addView(t);
			}
			r.addView(w, new LinearLayout.LayoutParams(0, -2, 1));
			String y = yields ? Count.t(c.tha(s)) + " t/ha" : "–";
			r.addView(k.text(y, 15, k.ink, true));
			LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(k.px(18), k.px(18));
			pl.leftMargin = k.px(12);
			r.addView(k.new IconView("pencil", k.dim), pl);
			r.setContentDescription(title(i) + ": " + d + ", " + g + ", " + y + ". " + Tr.t("Edit", "Editează"));
			r.setClickable(true);
			r.setOnClickListener(new View.OnClickListener() {
				public void onClick(View x) {
					sample(at);
				}
			});
			b.addView(r);
			View rule = new View(act);
			rule.setBackgroundColor(k.edge);
			b.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, k.px(1))));
		}
		LinearLayout add = new LinearLayout(act);
		add.addView(Tour.mark(page.word("plus", title(c.list.size()), true, new Runnable() {
			public void run() {
				sample(c.list.size());
			}
		}), "ct_add"), new LinearLayout.LayoutParams(-2, -2));
		b.addView(add, k.lp(-2, -2, 10));
	}

	private static String title(int i) {
		return Tr.t("Sample %n", "Proba %n").replace("%n", "" + (i + 1));
	}

	private View two(View a, View b) {
		LinearLayout r = k.row();
		r.setBaselineAligned(false);
		r.addView(a, new LinearLayout.LayoutParams(0, -1, 1));
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -1, 1);
		l.leftMargin = k.px(10);
		r.addView(b, l);
		return r;
	}

	// --- One sample ----------------------------------------------------------------------------------------

	/** Sample I: a new one after the last, or one to correct. */
	private void sample(final int i) {
		page.drop();
		page.dropUndo();
		final Count.Sample old = i < c.list.size() ? c.list.get(i) : null;
		final UiKit.Sheet sheet = k.new Sheet(root, "tally", title(i) + " · " + p.name);
		page.sheet = sheet;
		sheet.compact = true;
		sheet.full = true;
		final LinearLayout v = k.col();
		final boolean cob = c.unit.equals(Count.COB), head = c.unit.equals(Count.HEAD), pod = c.unit.equals(Count.POD), pan = c.unit.equals(Count.PANICLE);

		// between rows: from the sowing or an earlier sample, else asked here once
		final boolean miss = Double.isNaN(c.row);
		final EditText row = k.field(null, Tr.t("Between rows, cm", "Între rânduri, cm"), shown(c.row), cob || head ? "70" : Tr.dot() == ',' ? "12,5" : "12.5", true);
		final LinearLayout rowBox = (LinearLayout) row.getTag();
		final FrameLayout rowAt = new FrameLayout(act);
		if (miss) {
			put(rowBox, page.chip(Tr.t("not written at sowing", "nu e scrisă la semănat"), red()));
			rowAt.addView(rowBox);
		} else {
			Crops.State st = CropStore.state(act, p);
			boolean sown = c.row == Count.sownRow(CropStore.events(act, p.id), where(st, sub), c.crop, c.sow);
			rowAt.addView(k.tapBox(sown ? Tr.t("Between rows, written at sowing", "Între rânduri, scrisă la semănat") : Tr.t("Between rows", "Între rânduri"), Count.n(c.row, 2) + " cm",
					Tr.t("change", "schimbă"), new View.OnClickListener() {
						public void onClick(View x) {
							rowAt.removeAllViews();
							rowAt.addView(rowBox);
							row.requestFocus();
							row.setSelection(row.getText().length());
						}
					}));
		}
		v.addView(Tour.mark(rowAt, "cs_row"), k.lp(-1, -2, 0));

		final EditText len = k.field(null, Tr.t("Row counted, m", "Rând numărat, m"), shown(old != null ? old.len : c.length()), "", true);
		final EditText n = k.field(null, cob ? Tr.t("Cobs counted", "Știuleți numărați") : head ? Tr.t("Flower heads counted", "Capitule numărate") : pod ? Tr.t("Plants on the row", "Plante pe rând")
				: pan ? Tr.t("Panicles counted", "Panicule numărate") : Tr.t("Ears counted", "Spice numărate"), old != null ? shown(old.n) : "", "", true);
		v.addView(Tour.mark(two((View) len.getTag(), (View) n.getTag()), "cs_count"), k.lp(-1, -2, 8));
		final EditText a = k.field(null, cob ? Tr.t("Rows on a cob", "Rânduri pe știulete") : head ? Tr.t("Seeds in a flower head, average", "Semințe într-un capitul, media")
				: pod ? Tr.t("Pods on a plant", "Păstăi pe o plantă") : pan ? Tr.t("Grains in a panicle, average", "Boabe într-un panicul, media") : Tr.t("Grains in an ear, average", "Boabe într-un spic, media"),
				old != null ? shown(old.a) : "", "", true);
		final EditText b = cob || pod ? k.field(null, cob ? Tr.t("Grains on one row of the cob", "Boabe pe un rând") : Tr.t("Grains in a pod", "Boabe în păstaie"), old != null ? shown(old.b) : "", "", true) : null;
		v.addView(Tour.mark(b == null ? (View) a.getTag() : two((View) a.getTag(), (View) b.getTag()), "cs_grains"), k.lp(-1, -2, 8));

		final LinearLayout per = box();
		v.addView(Tour.mark(per, "cs_per"), k.lp(-1, -2, 8));
		final Runnable draw = new Runnable() {
			public void run() {
				Count q = new Count();
				q.crop = c.crop;
				q.unit = c.unit;
				q.row = UiKit.num(row);
				Count.Sample s = new Count.Sample(UiKit.num(n), UiKit.num(len), pod ? UiKit.num(a) : 1, 1);
				double d = q.perM2(s);
				boolean ok = q.row > 0 && s.len > 0 && d > 0;
				per.removeAllViews();
				per.addView(k.text(Tr.t("Per m²", "Pe m²"), 12.5f, k.dim, false));
				per.addView(k.text(ok ? q.density(s) : "–", 18, k.ink, true));
				if (q.row > 0) per.addView(k.text(Tr.t("1 m² = %s m of row", "1 m² = %s m de rând").replace("%s", Count.n(100 / q.row, 2)), 13, k.dim, false), k.lp(-1, -2, 2));
			}
		};
		draw.run();
		Typed typed = new Typed() {
			void typed() {
				draw.run();
			}
		};
		for (EditText e : new EditText[] { row, len, n, a }) e.addTextChangedListener(typed);

		if (old != null) {
			LinearLayout d = new LinearLayout(act);
			d.addView(page.word("trash", Tr.t("Delete the sample", "Șterge proba"), false, new Runnable() {
				public void run() {
					delete(i);
				}
			}), new LinearLayout.LayoutParams(-2, -2));
			v.addView(Tour.mark(d, "cs_del"), k.lp(-2, -2, 8));
		}
		page.pin(v, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				if (miss && !(UiKit.num(row) > 0) || rowBox.getParent() == rowAt && !(UiKit.num(row) > 0)) {
					wrong(row, Tr.t("Write the space between rows", "Scrie distanța dintre rânduri"));
					return;
				}
				for (EditText e : new EditText[] { len, n, a, b }) if (e != null && !(UiKit.num(e) > 0)) {
					wrong(e, Tr.t("Write a number above 0", "Scrie un număr mai mare ca 0"));
					return;
				}
				if (rowBox.getParent() == rowAt) c.row = UiKit.num(row);
				Count.Sample s = new Count.Sample(UiKit.num(n), UiKit.num(len), UiKit.num(a), b != null ? UiKit.num(b) : Double.NaN);
				if (old != null) c.list.set(i, s);
				else c.list.add(s);
				keep(old == null);
				Log.i(act, "FERMIER", "proba " + (i + 1) + (old != null ? " corectată" : " salvată") + " pe " + p.name);
				list();
			}
		});
		// closed without Save: back to the samples
		sheet.onClose = new Runnable() {
			public void run() {
				list();
			}
		};
		sheet.tour(WinTours.sample());
		sheet.show(v);
	}

	private static void wrong(EditText e, String what) {
		e.setError(what);
		e.requestFocus();
	}

	private void delete(final int i) {
		final Count.Sample gone = c.list.remove(i);
		final Parcels.Parcel q = p;
		final int s = sub;
		keep(false);
		Log.i(act, "FERMIER", "proba " + (i + 1) + " ștearsă pe " + p.name);
		list();
		page.showUndo(Tr.t("Sample %n deleted", "Proba %n a fost ștearsă").replace("%n", "" + (i + 1)), new Runnable() {
			public void run() {
				page.drop();
				open(q, s);
				c.list.add(Math.min(i, c.list.size()), gone);
				keep(false);
				list();
			}
		});
	}
}
