package ro.meteoalarm.android;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.ParcelToday;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Farm;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.280 (Viorel 01.12, mockups 01 and 03): the parcel's current crop on its page: a card for
 * each subparcel (crop, variety, area, sowing date, day, phase and its bar, the estimated
 * harvest), the phase sheet ("Have you seen another phase?"), the four records (Irrigation,
 * Measurement, Treatment, Note) as sheets from the bottom, the last records with "All the
 * history", and "Have you harvested?" when the crop is ripe by its degree-days. Everything goes
 * into the parcel's history (CropStore).
 */
final class CropUi {
	private final Activity a;
	private final UiKit k;
	/** Draws the parcel's page again after a change. */
	private final Runnable redraw;
	private UiKit.Sheet sheet;
	private FrameLayout root;

	CropUi(Activity a, UiKit k, Runnable redraw) {
		this.a = a;
		this.k = k;
		this.redraw = redraw;
	}

	/** v3.020: told after a NEW fact is saved from a sheet, with what takes it back (the Fermier 3.0 page shows "Undo"). */
	interface Saved {
		void saved(String what, Runnable undo);
	}

	Saved onSaved;
	private Runnable stateUndo;

	private ParcelData3 pd3;

	// v3.030.02: the windows fill the screen in Farmer 2.0 only; Farmer 3.0 keeps its own look
	private boolean wholeScreen() {
		return !(a instanceof FarmActivity && ((FarmActivity) a).onFarm3());
	}

	boolean closeSheet() {
		if (pd3 != null && pd3.closeSheet()) return true;
		if (sheet != null && sheet.open()) {
			sheet.close();
			sheet = null;
			thenSpray = null;
			return true;
		}
		return false;
	}

	private String today() {
		return Crops.today();
	}

	private Locale loc() {
		return new Locale(Tr.lang().equals("us") ? "en" : Tr.lang());
	}

	/** "25.09" (or "9/25" in English) of a date. */
	private String dm(String iso) {
		if (iso == null || iso.length() != 10) return "";
		return Tr.lang().equals("us") ? Integer.parseInt(iso.substring(5, 7)) + "/" + Integer.parseInt(iso.substring(8)) : iso.substring(8) + "." + iso.substring(5, 7);
	}

	/** "20 Jun" / "20 iun." of a date. */
	private String dMon(String iso) {
		if (iso == null || iso.length() != 10) return "";
		Calendar c = Calendar.getInstance();
		c.setTimeInMillis(Agro.millis(iso));
		return new java.text.SimpleDateFormat("d MMM", loc()).format(c.getTime());
	}

	/** "today, 1 December" / the date in full. */
	private String nice(String iso) {
		if (iso.equals(today())) return Tr.t("today, ", "azi, ") + new java.text.SimpleDateFormat("d MMMM", loc()).format(new java.util.Date(Agro.millis(iso)));
		return new java.text.SimpleDateFormat("d MMMM yyyy", loc()).format(new java.util.Date(Agro.millis(iso)));
	}

	private static String n1(double v) {
		return Double.isNaN(v) ? "–" : (Math.abs(v - Math.round(v)) < 0.05 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v)).replace('.', ',');
	}

	private String ha(double v) {
		return Double.isNaN(v) ? "" : String.format(Locale.ROOT, "%.2f", v).replace('.', ',') + " ha";
	}

	/** v3.020: the parcel's data window, from the Fermier 3.0 page. */
	void parcelData(Parcels.Parcel p, FrameLayout rt) {
		if (pd3 == null) pd3 = new ParcelData3(a, k);
		pd3.data(p, rt);
	}

	/** v3.024: the Terrain window over another page (the parcel's outline). */
	void terrain(Parcels.Parcel p, FrameLayout rt) {
		if (pd3 == null) pd3 = new ParcelData3(a, k);
		pd3.terrain(p, rt);
	}

	interface OnMap {
		void show(Parcels.Parcel p);
	}

	OnMap onMap;

	/** v3.010: "Parcel data" and "Terrain" (Fermier 3.0, faza 1.b and 1.c). */
	private View f3Row(final Parcels.Parcel p, final FrameLayout rt) {
		if (pd3 == null) pd3 = new ParcelData3(a, k);
		android.view.ViewGroup r = new UiKit.Wrap(a, k.px(8));
		TextView d = k.button(Tr.t("Parcel data", "Datele parcelei"), false);
		d.setMinHeight(k.px(44));
		d.setPadding(k.px(18), 0, k.px(18), 0);
		d.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				pd3.data(p, rt);
			}
		});
		TextView t = k.button(Tr.t("Terrain", "Terenul"), false);
		t.setMinHeight(k.px(44));
		t.setPadding(k.px(18), 0, k.px(18), 0);
		t.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				pd3.terrain(p, rt);
			}
		});
		// v3.012: "Terrain" is in Fermier 2.0 too; "Parcel data" stays with 3.0.
		if (Demo3.on(a)) r.addView(d);
		r.addView(t);
		// v3.013 (Viorel 27.12): straight to the map, on this parcel.
		if (onMap != null) {
			TextView om = k.button(Tr.t("On the map", "Pe hartă"), false);
			android.graphics.drawable.Drawable ic = new LineIcon("map", k.ink);
			ic.setBounds(0, 0, k.px(20), k.px(20));
			om.setCompoundDrawables(ic, null, null, null);
			om.setCompoundDrawablePadding(k.px(8));
			om.setMinHeight(k.px(44));
			om.setPadding(k.px(16), 0, k.px(18), 0);
			om.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					onMap.show(p);
				}
			});
			r.addView(om);
		}
		return r;
	}

	// --- The block on the parcel's page ----------------------------------------------------------

	/** The block of parcel P on its page (ROOT gets the sheets). */
	View block(final Parcels.Parcel p, FrameLayout root) {
		this.root = root;
		final Crops.State st = CropStore.state(a, p);
		LinearLayout b = k.col();
		String today = today();
		Agro.Days days = CropStore.days(a, p.id);
		int[] cols = Crops.colors(st);
		// "Have you harvested?" (mockup 03, screen 10)
		for (int i = 0; i < st.subs.size(); i++) {
			Crops.Sub s = st.subs.get(i);
			Agro.Crop c = s.crop();
			if (c == null) continue;
			String est = Crops.harvestEst(c, s.sow, today, days, p.lat, s.mat);
			if (Crops.harvestDue(s, est, today)) {
				b.addView(harvestBanner(p, st, i, s.harvestSet.length() == 10 ? s.harvestSet : est), k.lp(-1, -2, 8));
				break;
			}
		}
		// v3.010 (Fermier 3.0, faza 1): the parcel's data and its terrain, as two buttons as wide as their words
		b.addView(Tour.mark(f3Row(p, root), "f3row"), k.lp(-1, -2, 4));
		b.addView(k.caps(Tr.t("Current crop", "Cultura actuală") + (st.split() ? " · " + st.subs.size() + Tr.t(" subparcels", " subparcele") : "")));
		// v2.350: the "Today" line; a split parcel has one for each subparcel only when their pre-harvest intervals differ
		Farm.Data wx = Parcels.data(a, p.id);
		boolean apart = false;
		for (int i = 1; i < st.subs.size(); i++) apart |= !phiUntil(p, st, i).equals(phiUntil(p, st, 0));
		if (st.split() && !apart) {
			View line = todayLine(p, st, -1, wx);
			line.setTag(Columns.KEEP);
			LinearLayout.LayoutParams ll = k.lp(-1, -2, 0);
			ll.bottomMargin = k.px(10);
			b.addView(line, ll);
		}
		for (int i = 0; i < st.subs.size(); i++) b.addView(subCard(p, st, i, cols[i], days, !st.split() || apart ? todayLine(p, st, i, wx) : null), k.lp(-1, -2, i == 0 ? 0 : 10));
		b.addView(k.caps(Tr.t("Record", "Înregistrează")));
		android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
		boolean sideways = dm.widthPixels > dm.heightPixels;
		ViewGroup r = sideways ? new UiKit.Wrap(a, k.px(8)) : k.row();
		String[][] bt = { { "drop", Tr.t("Irrigation", "Irigare") }, { "gauge", Tr.t("Measurement", "Măsurătoare") }, { "spray", Tr.t("Treatment", "Tratament") },
				{ "note", Tr.t("Note", "Notă") } };
		for (int i = 0; i < bt.length; i++) {
			final int w = i;
			LinearLayout c = k.col();
			c.setGravity(Gravity.CENTER);
			c.setBackground(k.round(k.card, k.px(16), k.edge));
			c.setPadding(k.px(sideways ? 16 : 4), k.px(10), k.px(sideways ? 16 : 4), k.px(10));
			c.setMinimumHeight(k.px(76));
			c.setMinimumWidth(k.px(64));
			UiKit.IconView iv = k.new IconView(bt[i][0], k.accent);
			c.addView(iv, new LinearLayout.LayoutParams(k.px(26), k.px(26)));
			// sideways the button is as wide as its word; upright the word shrinks into its quarter
			TextView t = sideways ? k.text(bt[i][1], 13.5f, k.ink, false) : k.line(bt[i][1], 13.5f, k.ink, false);
			t.setGravity(Gravity.CENTER);
			c.addView(t, k.lp(sideways ? -2 : -1, -2, 6)); // a match-parent label would not widen the button
			c.setContentDescription(bt[i][1]);
			c.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					if (w == 0) irrigation(p, null);
					else if (w == 1) measurement(p, null);
					else if (w == 2) treatment(p, null);
					else note(p, null);
				}
			});
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			if (i > 0) lp.leftMargin = k.px(8);
			if (sideways) r.addView(c);
			else r.addView(c, lp);
		}
		b.addView(Tour.mark(r, "record"));
		List<Crops.Ev> evs = CropStore.events(a, p.id);
		List<Crops.Ev> shown = new ArrayList<Crops.Ev>();
		for (int i = evs.size() - 1; i >= 0 && shown.size() < 3; i--) if (!evs.get(i).kind.equals(Crops.CREATED)) shown.add(evs.get(i));
		if (!shown.isEmpty()) {
			b.addView(k.caps(Tr.t("Last records", "Ultimele înregistrări")));
			LinearLayout list = k.cardBox();
			list.setPadding(k.px(12), k.px(4), k.px(12), k.px(4));
			for (int i = 0; i < shown.size(); i++) {
				if (i > 0) list.addView(rule());
				list.addView(evRow(p, st, shown.get(i)));
			}
			list.setTag(Columns.KEEP); // v2.348: "All the history" stays under its records
			b.addView(list);
		}
		TextView all = k.text(Tr.t("All the history ›", "Tot istoricul ›"), 15, k.accent, true);
		all.setGravity(Gravity.CENTER);
		all.setMinHeight(k.px(48));
		all.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				history(p);
			}
		});
		b.addView(all);
		// v2.347 (Viorel): sideways and on a tablet the page's parts sit in columns
		Columns.spread(b, Math.round(k.px(300) * Math.max(1f, k.ts * 0.85f)), k.px(14));
		return b;
	}

	private View rule() {
		View line = new View(a);
		line.setBackgroundColor(k.edge);
		return line;
	}

	private String phiUntil(Parcels.Parcel p, Crops.State st, int i) {
		return CropStore.phiUntil(a, p.id, st.split() ? String.valueOf(st.subs.get(i).code) : "", today());
	}

	/**
	 * The disease whose risk the "Today" line shows for subparcel I: its crop's when it is in the field; "fungal diseases"
	 * on a parcel without a crop; none before sowing or while the field rests after a harvest.
	 */
	private String disease(Parcels.Parcel p, Crops.State st, int i) {
		Crops.Sub s = st.subs.get(i);
		Agro.Crop c = s.crop();
		if (c != null) {
			boolean sown = s.sow.length() == 10 ? s.sow.compareTo(today()) <= 0 : c.from == 0;
			return sown ? c.disease() : null;
		}
		String where = st.split() ? String.valueOf(s.code) : "";
		for (Crops.Ev e : CropStore.events(a, p.id))
			if (Crops.ends(e) && (e.where.length() == 0 || e.where.equals(where))) return null;
		return anyDisease();
	}

	private static String anyDisease() {
		return Tr.t("fungal disease", "boli fungice");
	}

	/** The "Today" line of subparcel I, or (I = -1) of a whole split parcel. */
	private TextView todayLine(Parcels.Parcel p, Crops.State st, int i, Farm.Data w) {
		String today = today(), dis = null;
		// the crop whose own disease rule applies: the one of the subparcel, or of a whole split parcel when all its crops are the same
		Agro.Crop rule = null;
		boolean mixed = false;
		if (i >= 0) {
			dis = disease(p, st, i);
			if (dis != null) rule = st.subs.get(i).crop();
		} else for (int j = 0; j < st.subs.size(); j++) {
			String one = disease(p, st, j);
			if (one != null) {
				dis = dis == null || dis.equals(one) ? one : anyDisease();
				Agro.Crop c = st.subs.get(j).crop();
				if (c == null || rule != null && !rule.key.equals(c.key)) mixed = true;
				else rule = c;
			}
		}
		if (mixed) rule = null;
		String where = i >= 0 && st.split() ? String.valueOf(st.subs.get(i).code) : "";
		String until = phiUntil(p, st, Math.max(0, i));
		double irrig = CropStore.irrigated(a, p.id, where.length() > 0 ? where : null, Agro.plus(today, -6));
		boolean clk12 = Region.clk12(a, Cities.City.fromKey(Fetcher.prefs(a).getString("city", "")));
		ParcelToday t = ParcelToday.of(w, w == null ? -1 : w.nowIndex(ro.meteoalarm.android.core.Crops.now()), today, dis, rule, irrig, until.length() > 0 ? dMon(until) : "", clk12);
		int col = t.level == 0 ? k.good : t.level == 1 ? (k.dark ? k.warnY : 0xFFCA8A04) : t.level == 2 ? k.warnR : k.dim;
		TextView v = k.text(t.text, 13.5f, t.level < 0 ? k.dim : k.ink, false);
		v.setPadding(k.px(12), k.px(9), k.px(12), k.px(9));
		android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
		bg.setColor(Glass.alpha(col, 0.16f));
		bg.setCornerRadius(k.px(14));
		bg.setStroke(k.px(2), col); // thick enough for the yellow to show on a light page
		v.setBackground(bg);
		return v;
	}

	/** A subparcel's card: crop, variety, area, sowing, day, phase with its bar, estimated harvest; a tap opens the phase. */
	private View subCard(final Parcels.Parcel p, final Crops.State st, final int i, int col, Agro.Days days, TextView now) {
		final Crops.Sub s = st.subs.get(i);
		final Agro.Crop c = s.crop();
		LinearLayout card = k.cardBox();
		LinearLayout top = k.row();
		top.addView(k.swatch(col, null), new LinearLayout.LayoutParams(k.px(16), k.px(16)));
		String code = st.split() ? Crops.code(p.name, s.code, true) + " · " : "";
		TextView t = k.line(code + (c != null ? c.name() : Tr.t("no crop yet", "fără cultură încă")), 18, k.ink, true);
		top.addView(t, k.weight(8));
		card.addView(top);
		String today = today();
		StringBuilder l = new StringBuilder();
		if (s.variety.length() > 0) l.append(Tr.t("variety ", "soi ")).append(s.variety);
		double ha = CropStore.hectares(p, st, i);
		if (st.split() && !Double.isNaN(ha)) l.append(l.length() > 0 ? " · " : "").append(ha(ha));
		if (c != null && s.sow.length() == 10 && s.sow.compareTo(today) <= 0) {
			l.append(l.length() > 0 ? " · " : "").append(Tr.t("sown ", "semănat ")).append(dm(s.sow)).append(" · ").append(Tr.t("day ", "ziua ")).append(Agro.between(s.sow, today) + 1);
		} else if (c != null && s.sow.length() == 10) {
			l.append(l.length() > 0 ? " · " : "").append(Tr.t("to be sown ", "de semănat ")).append(dm(s.sow));
		} else if (c != null) {
			l.append(l.length() > 0 ? " · " : "").append(Tr.t("not sown yet", "nesemănată încă"));
			if (c.from > 0) l.append(" · ").append(Tr.t("sown in ", "se seamănă în ")).append(month(c.from));
		} else l.append(l.length() > 0 ? " · " : "").append(Tr.t("choose it with the pencil (Edit)", "o alegi cu creionul (Editează)"));
		TextView sub = k.text(l.toString(), 14, k.dim, false);
		card.addView(sub, k.lp(-1, -2, 4));
		String until = CropStore.phiUntil(a, p.id, st.split() ? String.valueOf(s.code) : "", today);
		TextView warn = until.length() > 0 ? phiLine(until) : null;
		if (c != null && s.sow.length() == 10 && s.sow.compareTo(today) <= 0) {
			double sum = Crops.sumFilled(c, s.sow, today, days, p.lat);
			final int[] stg = Crops.stage(s, sum);
			String[] names = Agro.stageNames(c.type);
			String est = Crops.harvestEst(c, s.sow, today, days, p.lat, s.mat);
			String h = s.harvestSet.length() == 10 ? s.harvestSet : est;
			LinearLayout pr = k.row();
			pr.setPadding(0, k.px(8), 0, 0);
			// v2.347: on as many rows as it needs (with large text it was cut)
			TextView ph = k.text(Tr.t("Phase: ", "Faza: ") + (stg[0] >= 0 ? names[stg[0]].toLowerCase(loc()) : Tr.t("before emergence", "înainte de răsărire")), 15, k.ink, true);
			pr.addView(ph, new LinearLayout.LayoutParams(0, -2, 1));
			if (stg[1] == 1) {
				View dot = k.swatch(0xFF3B82F6, null);
				dot.setContentDescription(Tr.t("seen in the field", "observată în câmp"));
				pr.addView(dot, new LinearLayout.LayoutParams(k.px(9), k.px(9)));
			}
			if (h.length() == 10) {
				TextView hv = k.text("   " + Tr.t("harvest ~", "recoltare ~") + dMon(h), 13, k.dim, false);
				pr.addView(hv);
			}
			// v3.030: oats have no estimated phases, so no phase line, bar or phase window
			if (!c.noGdd()) card.addView(pr);
			else if (h.length() == 10) card.addView(k.text(Tr.t("harvest ~", "recoltare ~") + dMon(h), 13, k.dim, false), k.lp(-1, -2, 8));
			double total = Crops.total(c.type, s.mat);
			double f = Double.isNaN(sum) ? 0 : Math.max(0, Math.min(1, sum / total));
			if (stg[1] == 1 && stg[0] >= 0) f = Math.max(f, Agro.stageGdd(c.type, s.mat)[stg[0]] / total);
			if (!c.noGdd()) card.addView(bar((float) f), k.lp(-1, k.px(10), 8));
			if (!c.noGdd()) card.setContentDescription(t.getText() + ". " + sub.getText() + ". " + ph.getText() + ". " + (now != null ? now.getText() + ". " : "") + (warn != null ? warn.getText() + ". " : "") + Tr.t("Tap for the phase", "Atinge pentru fază"));
			if (!c.noGdd()) card.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					phase(p, i);
				}
			});
		}
		if (now != null) card.addView(now, k.lp(-1, -2, 8));
		if (warn != null) card.addView(warn, k.lp(-1, -2, 8));
		// v2.363: the crop is in the field: it can be recorded as lost, whole or in part
		if (c != null && (s.sow.length() == 10 ? s.sow.compareTo(today) <= 0 : c.from == 0)) {
			TextView lost = k.pill(Tr.t("Crop lost", "Cultură pierdută"), false);
			lost.setContentDescription(Tr.t("Crop lost", "Cultură pierdută") + (st.split() ? " · " + Crops.code(p.name, s.code, true) : ""));
			lost.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					lost(p, i);
				}
			});
			LinearLayout.LayoutParams ll = k.lp(-2, -2, 10);
			ll.gravity = Gravity.CENTER_HORIZONTAL;
			card.addView(lost, ll);
		}
		return card;
	}

	private String month(int m) {
		Calendar c = Calendar.getInstance();
		c.set(Calendar.DAY_OF_MONTH, 1);
		c.set(Calendar.MONTH, m - 1);
		return new java.text.SimpleDateFormat("LLLL", loc()).format(c.getTime());
	}

	/** The phase bar: green to the theme's accent, filled to F (0..1). */
	private View bar(final float f) {
		View v = new View(a) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float w = getWidth(), h = getHeight(), r = h / 2;
				pt.setShader(null);
				pt.setColor(Glass.alpha(k.ink, 0.12f));
				c.drawRoundRect(new RectF(0, 0, w, h), r, r, pt);
				if (f <= 0) return;
				pt.setShader(new android.graphics.LinearGradient(0, 0, w, 0, 0xFF4CAF50, k.accent, android.graphics.Shader.TileMode.CLAMP));
				c.drawRoundRect(new RectF(0, 0, Math.max(h, w * f), h), r, r, pt);
				pt.setShader(null);
			}
		};
		v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		return v;
	}

	/** "Have you harvested the barley on 4A?" with Yes · Not yet · Later. */
	private View harvestBanner(final Parcels.Parcel p, final Crops.State st, final int i, String ripe) {
		final Crops.Sub s = st.subs.get(i);
		Agro.Crop c = s.crop();
		LinearLayout b = k.col();
		b.setBackground(k.round(Glass.alpha(k.warnY, k.dark ? 0.12f : 0.18f), k.px(16), k.warnY));
		b.setPadding(k.px(14), k.px(12), k.px(14), k.px(12));
		String where = st.split() ? Tr.t(" on ", " de pe ") + Crops.code(p.name, s.code, true) : "";
		b.addView(k.text(Tr.t("Have you harvested the ", "Ai recoltat ") + c.name().toLowerCase(loc()) + where + "?", 17, k.ink, true));
		b.addView(k.text(Tr.t("Ripening estimated from ", "Coacere estimată de pe ") + dMon(ripe), 13.5f, k.dim, false), k.lp(-1, -2, 2));
		LinearLayout r = k.row();
		TextView yes = k.pill(Tr.t("Yes", "Da"), true);
		yes.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				harvest(p, i);
			}
		});
		r.addView(yes);
		TextView no = k.pill(Tr.t("Not yet", "Încă nu"), false);
		no.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				snooze(p, i, 7);
			}
		});
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
		l.leftMargin = k.px(8);
		r.addView(no, l);
		TextView later = k.pill(Tr.t("Later", "Mai târziu"), false);
		later.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				snooze(p, i, 1);
			}
		});
		r.addView(later, new LinearLayout.LayoutParams(l));
		b.addView(r, k.lp(-1, -2, 10));
		return b;
	}

	private void snooze(Parcels.Parcel p, int i, int days) {
		Crops.State st = CropStore.state(a, p);
		if (i >= st.subs.size()) return;
		st.subs.get(i).askAfter = Agro.plus(today(), days);
		CropStore.save(a, p, st);
		Log.i(a, "FERMIER", "„Ai recoltat?” pe " + p.name + (st.split() ? " " + st.subs.get(i).code : "") + ": întreb din nou peste " + days + " zile");
		redraw.run();
	}

	/** From the list or a notice: "Have you harvested?" for subparcel I (-1: the first one due, else the first with a crop). */
	void harvestAsk(Parcels.Parcel p, int i) {
		if (p == null) return;
		Crops.State st = CropStore.state(a, p);
		if (i < 0) {
			Agro.Days days = CropStore.days(a, p.id);
			for (int j = 0; j < st.subs.size() && i < 0; j++) {
				Crops.Sub s = st.subs.get(j);
				if (s.crop() != null && Crops.harvestDue(s, Crops.harvestEst(s.crop(), s.sow, today(), days, p.lat, s.mat), today())) i = j;
			}
			for (int j = 0; j < st.subs.size() && i < 0; j++) if (st.subs.get(j).crop() != null) i = j;
		}
		if (i >= 0) harvest(p, i);
	}

	// --- The sheets ------------------------------------------------------------------------------

	/** "Where": the whole parcel or a subparcel; returns the chips and keeps the choice in WHERE[0]. */
	private View where(LinearLayout into, Parcels.Parcel p, Crops.State st, final String[] where, boolean wholeToo) {
		if (!st.split()) {
			where[0] = "";
			return null;
		}
		into.addView(k.caps(Tr.t("Where", "Unde")));
		final List<String> codes = new ArrayList<String>();
		List<String> l = new ArrayList<String>();
		if (wholeToo) {
			codes.add("");
			l.add(Tr.t("Whole parcel", "Toată parcela"));
		}
		for (Crops.Sub s : st.subs) {
			codes.add(String.valueOf(s.code));
			l.add(Crops.code(p.name, s.code, true));
		}
		int on = codes.indexOf(where[0]);
		if (on < 0) {
			on = 0;
			where[0] = codes.get(0);
		}
		boolean[] picked = new boolean[l.size()];
		if (on >= 0 && on < picked.length) picked[on] = true;
		View v = k.chipsWrap(l.toArray(new String[0]), picked, false, new UiKit.Pick() {
			public void pick(int i) {
				where[0] = i < 0 ? codes.get(0) : codes.get(i);
			}
		});
		into.addView(v);
		return v;
	}

	/** A date box: today unless the fact's; tapping picks another. */
	LinearLayout dateBox(final String[] date, String label) {
		final LinearLayout[] box = new LinearLayout[1];
		box[0] = k.tapBox(label, nice(date[0]), Tr.t("change", "schimbă"), new View.OnClickListener() {
			public void onClick(View v) {
				int y = Integer.parseInt(date[0].substring(0, 4)), m = Integer.parseInt(date[0].substring(5, 7)) - 1, d = Integer.parseInt(date[0].substring(8, 10));
				DatePickerDialog dp = new DatePickerDialog(a, new DatePickerDialog.OnDateSetListener() {
					public void onDateSet(android.widget.DatePicker v, int yy, int mm, int dd) {
						date[0] = String.format(Locale.US, "%04d-%02d-%02d", yy, mm + 1, dd);
						UiKit.setValue(box[0], nice(date[0]));
					}
				}, y, m, d);
				dp.getDatePicker().setMaxDate(ro.meteoalarm.android.core.Crops.now().getTimeInMillis() + 2 * 86400000L);
				Dlg.show(dp);
			}
		});
		return box[0];
	}

	private LinearLayout timeBox(final String[] time) {
		final LinearLayout[] box = new LinearLayout[1];
		box[0] = k.tapBox(Tr.t("Time", "Ora"), time[0], null, new View.OnClickListener() {
			public void onClick(View v) {
				int h = Integer.parseInt(time[0].substring(0, 2)), m = Integer.parseInt(time[0].substring(3, 5));
				TimePickerDialog tp = new TimePickerDialog(a, new TimePickerDialog.OnTimeSetListener() {
					public void onTimeSet(android.widget.TimePicker v, int hh, int mm) {
						time[0] = String.format(Locale.US, "%02d:%02d", hh, mm);
						UiKit.setValue(box[0], time[0]);
					}
				}, h, m, true);
				Dlg.show(tp);
			}
		});
		return box[0];
	}

	private LinearLayout two(View a1, View b1) {
		LinearLayout r = k.row();
		r.setBaselineAligned(false);
		r.addView(a1, new LinearLayout.LayoutParams(0, -2, 1));
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1);
		l.leftMargin = k.px(10);
		r.addView(b1, l);
		return r;
	}

	/** The field's box (a field made with into = null). */
	private static EditText mk(EditText e, String key) {
		Tour.mark(boxOf(e), key);
		return e;
	}

	private static View boxOf(EditText e) {
		return (View) e.getTag();
	}

	/** A fact saved (new or changed) and the page again. */
	private void keep(Parcels.Parcel p, Crops.Ev e, boolean isNew, String what) {
		if (isNew) CropStore.add(a, p.id, e);
		else CropStore.change(a, p.id, e);
		Log.i(a, "FERMIER", (isNew ? "înregistrare nouă" : "înregistrare schimbată") + " pe " + p.name + ": " + what);
		if (sheet != null) sheet.close();
		sheet = null;
		final Saver sv = onSaved != null && isNew ? new Saver(p, e, stateUndo) : null;
		stateUndo = null;
		if (sv == null) android.widget.Toast.makeText(a, Tr.t("Saved in the parcel's history", "Salvat în istoricul parcelei"), android.widget.Toast.LENGTH_SHORT).show();
		redraw.run();
		if (sv != null) onSaved.saved(Tr.t("Saved in the parcel's history", "Salvat în istoricul parcelei"), sv);
	}

	/** Takes a fact saved from a sheet back: deleted from the log, and the parcel's crops as they were. */
	private final class Saver implements Runnable {
		final Parcels.Parcel p;
		final long at;
		final Runnable state;

		Saver(Parcels.Parcel p, Crops.Ev e, Runnable state) {
			this.p = p;
			this.at = e.at;
			this.state = state;
		}

		public void run() {
			CropStore.delete(a, p.id, at);
			if (state != null) state.run();
			Log.i(a, "FERMIER", "înregistrare anulată pe " + p.name);
		}
	}

	/** Delete (to the bin of the facts) under a changed fact's form. */
	private void deleteButton(LinearLayout into, final Parcels.Parcel p, final Crops.Ev e) {
		if (e == null) return;
		// v2.347: a darker red on the light theme, the pale one was hard to read on white
		TextView d = k.text(Tr.t("Delete this record", "Șterge înregistrarea"), 15, k.dark ? k.warnR : 0xFFB3261E, true);
		d.setGravity(Gravity.CENTER);
		d.setMinHeight(k.px(48));
		d.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				CropStore.delete(a, p.id, e.at);
				Log.i(a, "FERMIER", "înregistrare ștearsă (în coșul istoricului): " + e.kind + " " + e.date);
				if (sheet != null) sheet.close();
				sheet = null;
				android.widget.Toast.makeText(a, Tr.t("Deleted; it can be brought back from the history's bin.", "Ștearsă; o poți aduce înapoi din coșul istoricului."), android.widget.Toast.LENGTH_LONG).show();
				redraw.run();
			}
		});
		into.addView(d, k.lp(-1, -2, 6));
	}

	/** Irrigation (mockup 03, 7): the date, mm or m³ (m³ turned into mm by the area), where, "the same as last time", a note. */
	void irrigation(final Parcels.Parcel p, final Crops.Ev old) {
		closeSheet();
		final Crops.State st = CropStore.state(a, p);
		sheet = k.new Sheet(root, "drop", Tr.t("Irrigation", "Irigare"));
		sheet.full = wholeScreen();
		LinearLayout c = k.col();
		final String[] date = { old != null ? old.date : today() }, where = { old != null ? old.where : "" };
		final boolean[] m3 = { false };
		Crops.Ev last = null;
		for (Crops.Ev e : CropStore.events(a, p.id)) if (e.kind.equals(Crops.IRRIG)) last = e;
		final LinearLayout dBox = dateBox(date, Tr.t("Date", "Data"));
		LinearLayout amt = k.col();
		final EditText q = k.field(null, Tr.t("Amount", "Cantitate"), old != null ? Crops.num(old.num("mm")).replace('.', ',') : "", "25", true);
		final TextView conv = k.text("", 13, k.dim, false);
		LinearLayout qr = k.row();
		qr.addView(boxOf(q), new LinearLayout.LayoutParams(0, -2, 1));
		final View unit = k.chips(new String[] { "mm", "m³" }, 0, new UiKit.Pick() {
			public void pick(int i) {
				m3[0] = i == 1;
				convert(p, st, where[0], q, m3[0], conv);
			}
		});
		LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, -2);
		ul.leftMargin = k.px(8);
		qr.addView(unit, ul);
		amt.addView(qr);
		amt.addView(conv, k.lp(-1, -2, 4));
		q.addTextChangedListener(new android.text.TextWatcher() {
			public void beforeTextChanged(CharSequence s, int a1, int b1, int c1) {
			}

			public void onTextChanged(CharSequence s, int a1, int b1, int c1) {
				convert(p, st, where[0], q, m3[0], conv);
			}

			public void afterTextChanged(android.text.Editable s) {
			}
		});
		final EditText note = k.field(null, Tr.t("Note (optional)", "Notă (opțional)"), old != null ? old.get("note") : "", Tr.t("drip, 6 hours", "picurare, 6 ore"), false);
		note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		if (old == null && last != null) {
			final Crops.Ev l = last;
			LinearLayout same = k.row();
			same.setBackground(k.round(Glass.alpha(k.accent, 0.10f), k.px(14), k.accent));
			same.setPadding(k.px(12), k.px(10), k.px(12), k.px(10));
			UiKit.IconView iv = k.new IconView("restore", k.accent);
			same.addView(iv, new LinearLayout.LayoutParams(k.px(24), k.px(24)));
			LinearLayout st2 = k.col();
			st2.addView(k.text(Tr.t("The same as last time", "La fel ca data trecută"), 15, k.ink, true));
			st2.addView(k.text(n1(l.num("mm")) + " mm · " + (l.where.length() == 0 ? Tr.t("whole parcel", "toată parcela") : Crops.code(p.name, l.where.charAt(0), true)) + " · " + dMon(l.date),
					13, k.dim, false));
			same.addView(st2, k.weight(10));
			same.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					q.setText(Crops.num(l.num("mm")).replace('.', ','));
					note.setText(l.get("note"));
					where[0] = l.where;
					m3[0] = false;
					Log.i(a, "FERMIER", "irigare: la fel ca data trecută");
					save(p, null, date[0], where[0], q, false, note);
				}
			});
			c.addView(Tour.mark(same, "same"), k.lp(-1, -2, 4));
		}
		c.addView(Tour.mark(dBox, "date"), k.lp(-1, -2, 10));
		c.addView(Tour.mark(amt, "amount"), k.lp(-1, -2, 8));
		where(c, p, st, where, true);
		c.addView(Tour.mark(boxOf(note), "note"), k.lp(-1, -2, 10));
		convert(p, st, where[0], q, false, conv);
		deleteButton(c, p, old);
		sheet.buttons(c, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				save(p, old, date[0], where[0], q, m3[0], note);
			}
		});
		sheet.tour(WinTours.irrigation());
		sheet.show(c);
	}

	private double areaOf(Parcels.Parcel p, Crops.State st, String where) {
		if (where.length() == 0 || !st.split()) return CropStore.hectares(p, st);
		for (int i = 0; i < st.subs.size(); i++) if (st.subs.get(i).code == where.charAt(0)) return CropStore.hectares(p, st, i);
		return CropStore.hectares(p, st);
	}

	private void convert(Parcels.Parcel p, Crops.State st, String where, EditText q, boolean m3, TextView conv) {
		double v = UiKit.num(q), ha = areaOf(p, st, where);
		if (Double.isNaN(v) || Double.isNaN(ha) || ha <= 0) {
			conv.setText(Tr.t("1 mm on 1 ha = 10 m³ of water.", "1 mm pe 1 ha = 10 m³ de apă."));
			return;
		}
		double mm = m3 ? v / (ha * 10) : v, cub = mm * ha * 10;
		conv.setText(n1(mm) + " mm" + Tr.t(" on ", " pe ") + ha(ha) + " = " + Math.round(cub) + " m³");
	}

	private void save(Parcels.Parcel p, Crops.Ev old, String date, String where, EditText q, boolean m3, EditText note) {
		Crops.State st = CropStore.state(a, p);
		double v = UiKit.num(q);
		if (Double.isNaN(v) || v <= 0) {
			q.setError(Tr.t("Write the amount", "Scrie cantitatea"));
			return;
		}
		double ha = areaOf(p, st, where);
		double mm = m3 ? (Double.isNaN(ha) || ha <= 0 ? Double.NaN : v / (ha * 10)) : v;
		if (Double.isNaN(mm)) {
			q.setError(Tr.t("m³ needs the parcel's area; write mm", "m³ cere suprafața parcelei; scrie în mm"));
			return;
		}
		Crops.Ev e = old != null ? old : CropStore.ev(Crops.IRRIG, where);
		e.date = date;
		e.where = where;
		e.f.clear();
		e.put("mm", Math.round(mm * 10) / 10.0);
		if (!Double.isNaN(ha)) e.put("m3", (double) Math.round(mm * ha * 10));
		e.put("note", note.getText().toString().trim());
		keep(p, e, old == null, "irigare " + n1(mm) + " mm");
	}

	/** Measurement (mockup 03, 8): only what was measured: rain, low, high, soil moisture; what was seen. */
	void measurement(final Parcels.Parcel p, final Crops.Ev old) {
		closeSheet();
		final Crops.State st = CropStore.state(a, p);
		sheet = k.new Sheet(root, "gauge", Tr.t("Measurement", "Măsurătoare"));
		sheet.full = wholeScreen();
		LinearLayout c = k.col();
		final String[] date = { old != null ? old.date : today() }, where = { old != null ? old.where : "" };
		c.addView(Tour.mark(dateBox(date, Tr.t("Date", "Data")), "date"), k.lp(-1, -2, 4));
		final EditText rain = k.field(null, Tr.t("Rain (gauge), mm", "Ploaie (pluviometru), mm"), old != null ? fmtNum(old, "rain") : "", "—", true);
		final EditText soil = k.field(null, Tr.t("Soil moisture, %", "Umiditate sol, %"), old != null ? fmtNum(old, "soil") : "", "—", true);
		final EditText mn = k.field(null, Tr.t("Low temp., °C", "Temp. minimă, °C"), old != null ? fmtNum(old, "min") : "", "—", true);
		final EditText mx = k.field(null, Tr.t("High temp., °C", "Temp. maximă, °C"), old != null ? fmtNum(old, "max") : "", "—", true);
		c.addView(two(Tour.mark(boxOf(rain), "m_rain"), Tour.mark(boxOf(soil), "m_soil")), k.lp(-1, -2, 8));
		c.addView(two(Tour.mark(boxOf(mn), "m_tmin"), Tour.mark(boxOf(mx), "m_tmax")), k.lp(-1, -2, 8));
		c.addView(k.caps(Tr.t("You saw", "Ai văzut")));
		final String[] seenKeys = { "frost", "hail", "ice", "pool" };
		final String[] seenNames = { Tr.t("Hoarfrost", "Brumă"), Tr.t("Hail", "Grindină"), Tr.t("Glaze ice", "Polei"), Tr.t("Pooling", "Băltire") };
		final boolean[] seen = new boolean[4];
		if (old != null) for (int i = 0; i < 4; i++) seen[i] = old.get("seen").contains(seenKeys[i]);
		c.addView(Tour.mark(k.chipsWrap(seenNames, seen, true, new UiKit.Pick() {
			public void pick(int i) {
				if (i >= 0) seen[i] = !seen[i];
			}
		}), "m_seen"));
		where(c, p, st, where, true);
		Farm.Data d = Parcels.data(a, p.id);
		if (d != null && old == null) {
			int t = d.dayIndex(today());
			if (t >= 0) c.addView(Tour.mark(k.text(Tr.t("The estimate for today: rain ", "Estimarea pentru azi: ploaie ") + n1(d.dRain[t]) + " mm, " + Tr.t("low ", "minima ") + n1(d.dMin[t]) + " °C.", 13, k.dim, false), "m_est"), k.lp(-1, -2, 8));
		}
		c.addView(k.text(Tr.t("Fill in only what you measured. Your values replace the estimate of that day in the statistics and show as \"measured\".",
				"Completezi doar ce ai măsurat. Valorile tale înlocuiesc estimarea zilei în statistici și apar marcate „măsurat”."), 13, k.dim, false), k.lp(-1, -2, 6));
		deleteButton(c, p, old);
		sheet.buttons(c, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				double r = UiKit.num(rain), so = UiKit.num(soil), lo = UiKit.num(mn), hi = UiKit.num(mx);
				StringBuilder sn = new StringBuilder();
				for (int i = 0; i < 4; i++) if (seen[i]) sn.append(sn.length() > 0 ? "," : "").append(seenKeys[i]);
				if (Double.isNaN(r) && Double.isNaN(so) && Double.isNaN(lo) && Double.isNaN(hi) && sn.length() == 0) {
					rain.setError(Tr.t("Fill in at least one value", "Completează cel puțin o valoare"));
					return;
				}
				Crops.Ev e = old != null ? old : CropStore.ev(Crops.MEAS, where[0]);
				e.date = date[0];
				e.where = where[0];
				e.f.clear();
				e.put("rain", r).put("soil", so).put("min", lo).put("max", hi).put("seen", sn.toString());
				Farm.Data d2 = Parcels.data(a, p.id);
				int t = d2 == null ? -1 : d2.dayIndex(date[0]);
				if (t >= 0 && !Double.isNaN(r)) e.put("est", Math.round(d2.dRain[t] * 10) / 10.0);
				keep(p, e, old == null, "măsurătoare");
			}
		});
		sheet.tour(WinTours.measurement());
		sheet.show(c);
	}

	private static String fmtNum(Crops.Ev e, String key) {
		double v = e.num(key);
		return Double.isNaN(v) ? "" : Crops.num(v).replace('.', ',');
	}

	/** Treatment (mockup 03, 9): date and time, the product (from the "used" list), type, dose, where, and whether the weather was right. */
	/** v3.030.04: run after the next treatment is saved (the quick "Sprayed" sheet comes back with the new product); cleared when the window is closed. */
	Runnable thenSpray;

	void treatment(final Parcels.Parcel p, final Crops.Ev old) {
		closeSheet();
		final Crops.State st = CropStore.state(a, p);
		sheet = k.new Sheet(root, "spray", Tr.t("Treatment", "Tratament"));
		sheet.full = wholeScreen();
		final LinearLayout c = k.col();
		Calendar now = Calendar.getInstance();
		final String[] date = { old != null ? old.date : today() }, where = { old != null ? old.where : "" },
				time = { old != null && old.time.length() == 5 ? old.time : String.format(Locale.US, "%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)) };
		// v2.347: date and time side by side when both fit whole
		c.addView(Tour.mark(new Pair(a, dateBox(date, Tr.t("Date", "Data")), timeBox(time), k.px(8)), "date"), k.lp(-1, -2, 4));
		final EditText prod = mk(k.field(c, Tr.t("Product", "Produs"), old != null ? old.get("product") : "", Tr.t("e.g. Fungicide X", "ex. Fungicid X"), false), "tr_product");
		prod.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		List<String> used = CropStore.products(a);
		if (!used.isEmpty()) {
			final String[] us = used.toArray(new String[0]);
			TextView ub = k.text(Tr.t("Used before:", "Folosite:"), 12.5f, k.dim, false);
			// v2.348: the word and the products on one row (sideways the types no longer fall under the edge)
			ViewGroup products = (ViewGroup) k.chipsWrap(us, null, false, new UiKit.Pick() {
				public void pick(int i) {
					if (i >= 0) prod.setText(us[i]);
				}
			});
			ub.setGravity(Gravity.CENTER_VERTICAL);
			ub.setMinHeight(k.px(44));
			products.addView(ub, 0);
			c.addView(products, k.lp(-1, -2, 8));
		}
		// v2.360: the active substance, from the label; the treatment register of the PDF prints it after the product
		final EditText subst = mk(k.field(c, Tr.t("Active substance (optional)", "Substanță activă (opțional)"), old != null ? old.get("subst") : "", Tr.t("from the label", "de pe etichetă"), false), "tr_active");
		subst.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		final String[] typeKeys = { "fungicide", "insecticide", "herbicide", "foliar" };
		final String[] typeNames = { Tr.t("Fungicide", "Fungicid"), Tr.t("Insecticide", "Insecticid"), Tr.t("Herbicide", "Erbicid"), Tr.t("Foliar", "Foliar") };
		final int[] type = { old != null ? java.util.Arrays.asList(typeKeys).indexOf(old.get("type")) : -1 };
		boolean[] typeOn = new boolean[typeNames.length];
		if (type[0] >= 0) typeOn[type[0]] = true;
		c.addView(Tour.mark(k.chipsWrap(typeNames, typeOn, false, new UiKit.Pick() {
			public void pick(int i) {
				type[0] = i;
			}
		}), "tr_type"), k.lp(-1, -2, 10));
		final boolean[] kg = { old != null && old.get("unit").equals("kg/ha") };
		final EditText dose = k.field(null, Tr.t("Dose (optional)", "Doză (opțional)"), old != null ? fmtNum(old, "dose") : "", "0,8", true);
		LinearLayout dr = k.row();
		dr.addView(boxOf(dose), new LinearLayout.LayoutParams(0, -2, 1));
		LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, -2);
		ul.leftMargin = k.px(8);
		dr.addView(k.chips(new String[] { "l/ha", "kg/ha" }, kg[0] ? 1 : 0, new UiKit.Pick() {
			public void pick(int i) {
				kg[0] = i == 1;
			}
		}), ul);
		c.addView(Tour.mark(dr, "tr_dose"), k.lp(-1, -2, 8));
		// v2.347: the pre-harvest interval, from the product's label (the app does not know it)
		final EditText phi = mk(k.field(c, Tr.t("Pre-harvest interval (days)", "Timp de pauză (zile până la recoltare)"), old != null ? old.get("phi") : "", "14", true), "tr_phi");
		phi.setInputType(InputType.TYPE_CLASS_NUMBER);
		where(c, p, st, where, true);
		final TextView verdict = k.text("", 14, k.ink, false);
		verdict.setPadding(k.px(12), k.px(10), k.px(12), k.px(10));
		c.addView(Tour.mark(verdict, "tr_verdict"), k.lp(-1, -2, 10));
		final Runnable check = new Runnable() {
			public void run() {
				sprayCheck(p, date[0], time[0], verdict);
			}
		};
		check.run();
		// the verdict follows the date and the time picked
		c.getViewTreeObserver().addOnGlobalFocusChangeListener(new android.view.ViewTreeObserver.OnGlobalFocusChangeListener() {
			public void onGlobalFocusChanged(View o, View n) {
				check.run();
			}
		});
		final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
		h.post(new Runnable() {
			String was = "";

			public void run() {
				if (sheet == null || !sheet.open()) return;
				if (!was.equals(date[0] + time[0])) {
					was = date[0] + time[0];
					check.run();
				}
				h.postDelayed(this, 700);
			}
		});
		deleteButton(c, p, old);
		sheet.buttons(c, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				String pr = prod.getText().toString().trim();
				if (pr.length() == 0) {
					prod.setError(Tr.t("Write the product", "Scrie produsul"));
					return;
				}
				String days = phi.getText().toString().trim();
				if (days.length() > 0 && (days.length() > 3 || !days.matches("[0-9]+") || Integer.parseInt(days) > 365)) {
					phi.setError(Tr.t("From 0 to 365 days", "De la 0 la 365 de zile"));
					return;
				}
				Crops.Ev e = old != null ? old : CropStore.ev(Crops.TREAT, where[0]);
				// the same hour as before: what was recorded then stays when that hour's data is no longer kept
				boolean sameHour = old != null && old.date.equals(date[0]) && old.time.equals(time[0]);
				java.util.Map<String, String> was = new java.util.LinkedHashMap<String, String>(e.f);
				e.date = date[0];
				e.time = time[0];
				e.where = where[0];
				e.f.clear();
				e.put("product", pr).put("subst", subst.getText().toString().trim()).put("type", type[0] >= 0 ? typeKeys[type[0]] : "").put("dose", UiKit.num(dose));
				if (!Double.isNaN(UiKit.num(dose))) e.put("unit", kg[0] ? "kg/ha" : "l/ha");
				String v = verdict.getTag() instanceof String ? (String) verdict.getTag() : "";
				e.put("wx", v);
				if (days.length() > 0) e.put("phi", String.valueOf(Integer.parseInt(days)));
				int hi = sprayHour(p, date[0], time[0]);
				if (hi >= 0) sprayValues(Parcels.data(a, p.id), hi, e);
				else if (sameHour) for (String key : new String[] { "wx", "wT", "wW", "wH", "wD", "wR" }) if (was.containsKey(key)) e.f.put(key, was.get(key));
				CropStore.used(a, pr);
				Runnable back = thenSpray;
				thenSpray = null;
				keep(p, e, old == null, "tratament " + pr);
				if (back != null) back.run();
			}
		});
		sheet.tour(WinTours.treatment());
		sheet.show(c);
	}

	/** Was the weather right at that hour: wind, ΔT, rain in the 12 hours after (from the parcel's data). */
	private void sprayCheck(Parcels.Parcel p, String date, String time, TextView out) {
		Farm.Data d = Parcels.data(a, p.id);
		int i = sprayHour(p, date, time);
		if (i < 0) {
			out.setText(Tr.t("No hourly weather kept for that time.", "Nu e vremea pe ore pentru momentul acela."));
			out.setTag("");
			out.setBackground(k.round(Glass.disc(k.dark), k.px(14), k.edge));
			return;
		}
		double rain12 = rain12(d, i);
		double dt = Agro.deltaT(d, i);
		int lv = Agro.level(Agro.score(d, i));
		boolean imp = false;
		String wind = Math.round(d.wind[i]) + " km/h";
		String line = Tr.t("At ", "La ") + time + ": " + Tr.t("wind ", "vânt ") + wind + ", ΔT " + n1(dt) + ", "
				+ (rain12 < 0.2 ? Tr.t("no rain in 12 h", "fără ploaie 12 h") : Tr.t("rain in 12 h: ", "ploaie în 12 h: ") + n1(rain12) + " mm");
		String verdict = lv == 0 && rain12 < 1 ? Tr.t("good for spraying", "bun de stropit") : lv <= 1 && rain12 < 2 ? Tr.t("only with care", "doar cu grijă") : Tr.t("not good for spraying", "nepotrivit pentru stropit");
		int col = lv == 0 && rain12 < 1 ? k.good : lv <= 1 && rain12 < 2 ? k.warnO : k.warnR;
		out.setText(line + " · " + verdict);
		out.setTag(verdict);
		out.setBackground(k.round(Glass.alpha(col, 0.12f), k.px(14), col));
		if (imp) out.setText(line);
	}

	/** The index of that hour in the parcel's weather, -1 when it is not kept. */
	private int sprayHour(Parcels.Parcel p, String date, String time) {
		Farm.Data d = Parcels.data(a, p.id);
		int i = d == null ? -1 : d.index(date + "T" + time.substring(0, 2) + ":00");
		return i >= 0 && d.has(i) ? i : -1;
	}

	/** The rain (mm) in the 12 hours after hour I. */
	private static double rain12(Farm.Data d, int i) {
		double mm = 0;
		for (int j = i + 1; j <= i + 12 && j < d.size(); j++) mm += Double.isNaN(d.precip[j]) ? 0 : d.precip[j];
		return mm;
	}

	/** v2.347: the weather of the hour of a treatment, kept as numbers with it (temperature, wind, humidity, ΔT, rain in 12 h). */
	private static void sprayValues(Farm.Data d, int i, Crops.Ev e) {
		if (!Double.isNaN(d.temp[i])) e.put("wT", Math.round(d.temp[i] * 10) / 10.0);
		if (!Double.isNaN(d.wind[i])) e.put("wW", (double) Math.round(d.wind[i]));
		if (!Double.isNaN(d.hum[i])) e.put("wH", (double) Math.round(d.hum[i]));
		double dt = Agro.deltaT(d, i);
		if (!Double.isNaN(dt)) e.put("wD", Math.round(dt * 10) / 10.0);
		e.put("wR", Math.round(rain12(d, i) * 10) / 10.0);
	}

	/** "Pre-harvest interval active: harvest after …" (v2.347); a warning only, nothing is blocked. */
	private TextView phiLine(String until) {
		TextView t = k.text(Tr.t("Pre-harvest interval active: harvest after ", "Timp de pauză activ: recoltare după ") + dMon(until), 14, k.ink, true);
		t.setPadding(k.px(12), k.px(10), k.px(12), k.px(10));
		t.setBackground(k.round(Glass.alpha(k.warnY, 0.18f), k.px(14), k.warnY));
		return t;
	}

	/** A note: free text with a date. */
	void note(final Parcels.Parcel p, final Crops.Ev old) {
		closeSheet();
		final Crops.State st = CropStore.state(a, p);
		sheet = k.new Sheet(root, "note", Tr.t("Note", "Notă"));
		sheet.full = wholeScreen();
		LinearLayout c = k.col();
		final String[] date = { old != null ? old.date : today() }, where = { old != null ? old.where : "" };
		c.addView(Tour.mark(dateBox(date, Tr.t("Date", "Data")), "date"), k.lp(-1, -2, 4));
		final EditText t = mk(k.field(c, Tr.t("Note", "Notă"), old != null ? old.get("text") : "", Tr.t("what you saw or did", "ce ai văzut sau ai făcut"), false), "note");
		t.setSingleLine(false);
		t.setMinLines(3);
		t.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
		where(c, p, st, where, true);
		deleteButton(c, p, old);
		sheet.buttons(c, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				String s = t.getText().toString().trim();
				if (s.length() == 0) {
					t.setError(Tr.t("Write the note", "Scrie nota"));
					return;
				}
				Crops.Ev e = old != null ? old : CropStore.ev(Crops.NOTE, where[0]);
				e.date = date[0];
				e.where = where[0];
				e.f.clear();
				e.put("text", s.replace('\n', ' '));
				keep(p, e, old == null, "notă");
			}
		});
		sheet.tour(WinTours.note());
		sheet.show(c);
	}

	/** The phase (mockup 01, 3): the estimate from the degree-days, "Have you seen another phase?", the date seen. */
	void phase(final Parcels.Parcel p, final int i) {
		closeSheet();
		final Crops.State st = CropStore.state(a, p);
		final Crops.Sub s = st.subs.get(i);
		final Agro.Crop cr = s.crop();
		if (cr == null || cr.noGdd()) return;
		String code = st.split() ? Crops.code(p.name, s.code, true) + " " : "";
		sheet = k.new Sheet(root, "eye", Tr.t("Phase · ", "Faza · ") + code + cr.name());
		sheet.full = wholeScreen();
		LinearLayout c = k.col();
		Agro.Days days = CropStore.days(a, p.id);
		double sum = Crops.sumFilled(cr, s.sow, today(), days, p.lat), total = Crops.total(cr.type, s.mat);
		int est = Double.isNaN(sum) ? -1 : Agro.stage(cr.type, sum, s.mat);
		final String[] names = Agro.stageNames(cr.type);
		c.addView(Tour.mark(k.text(Tr.t("Estimated: ", "Estimată: ") + (est >= 0 ? names[est].toLowerCase(loc()) : Tr.t("before emergence", "înainte de răsărire"))
				+ (Double.isNaN(sum) ? "" : " · " + Math.round(sum) + Tr.t(" of ", " din ") + String.format(Locale.ROOT, "%,d", Math.round(total)).replace(',', ' ') + " °C·" + Tr.t("days", "zile")), 15, k.ink, false), "ph_est"), k.lp(-1, -2, 4));
		c.addView(bar((float) (Double.isNaN(sum) ? 0 : Math.min(1, sum / total))), k.lp(-1, k.px(10), 8));
		c.addView(k.caps(Tr.t("Have you seen another phase?", "Ai observat altă fază?")));
		final int[] pick = { s.seen >= 0 ? s.seen : est };
		boolean[] on = new boolean[names.length];
		if (pick[0] >= 0 && pick[0] < on.length) on[pick[0]] = true;
		String[] low = new String[names.length];
		for (int j = 0; j < names.length; j++) low[j] = names[j].toLowerCase(loc());
		c.addView(Tour.mark(k.chipsWrap(low, on, false, new UiKit.Pick() {
			public void pick(int j) {
				pick[0] = j;
			}
		}), "ph_seen"));
		final String[] date = { s.seenOn.length() == 10 ? s.seenOn : today() };
		c.addView(Tour.mark(dateBox(date, Tr.t("Date seen", "Data observării")), "date"), k.lp(-1, -2, 10));
		c.addView(k.text(Tr.t("The phase you saw shows with a blue dot and goes into the history; the next estimates start from it.",
				"Faza observată apare cu punct albastru și intră în istoric; estimările următoare pornesc de la ea."), 13, k.dim, false), k.lp(-1, -2, 8));
		sheet.buttons(c, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				if (pick[0] < 0) {
					closeSheet();
					return;
				}
				s.seen = pick[0];
				s.seenOn = date[0];
				CropStore.save(a, p, st);
				Crops.Ev e = CropStore.ev(Crops.PHASE, st.split() ? String.valueOf(s.code) : "");
				e.date = date[0];
				e.put("phase", String.valueOf(pick[0])).put("name", names[pick[0]]).put("crop", s.crop);
				keep(p, e, true, "fază observată " + names[pick[0]]);
			}
		});
		sheet.tour(WinTours.phase());
		sheet.show(c);
	}

	/** Harvest (mockup 03, 10): the date, the yield (t/ha, optional) with its total by the area, a note; the crop goes into the history. */
	void harvest(final Parcels.Parcel p, final int i) {
		closeSheet();
		final Crops.State st = CropStore.state(a, p);
		if (i >= st.subs.size()) return;
		final Crops.Sub s = st.subs.get(i);
		final Agro.Crop cr = s.crop();
		String code = st.split() ? " · " + Crops.code(p.name, s.code, true) : "";
		sheet = k.new Sheet(root, "wheat", Tr.t("Harvest", "Recoltare") + code);
		sheet.full = wholeScreen();
		LinearLayout c = k.col();
		final String[] date = { today() };
		String until = CropStore.phiUntil(a, p.id, st.split() ? String.valueOf(s.code) : "", today());
		if (until.length() > 0) c.addView(phiLine(until), k.lp(-1, -2, 4));
		c.addView(Tour.mark(dateBox(date, Tr.t("Harvest date", "Data recoltării")), "date"), k.lp(-1, -2, 4));
		final double area = CropStore.hectares(p, st, i);
		final EditText y = k.field(null, Tr.t("Yield (optional), t/ha", "Producție (opțional), t/ha"), "", "6,2", true);
		final LinearLayout tot = k.tapBox(Tr.t("Total", "Total"), "–", null, null);
		tot.setClickable(false);
		c.addView(two(Tour.mark(boxOf(y), "hv_yield"), Tour.mark(tot, "hv_total")), k.lp(-1, -2, 8));
		y.addTextChangedListener(new android.text.TextWatcher() {
			public void beforeTextChanged(CharSequence q, int a1, int b1, int c1) {
			}

			public void onTextChanged(CharSequence q, int a1, int b1, int c1) {
				double v = UiKit.num(y);
				UiKit.setValue(tot, Double.isNaN(v) || Double.isNaN(area) ? "–" : n1(v * area) + " t");
			}

			public void afterTextChanged(android.text.Editable q) {
			}
		});
		// v3.030 (faza 3.c): moisture and losses, as numbers
		final boolean full = Demo3.on(a);
		final EditText moist = k.field(null, Tr.t("Moisture, % (optional)", "Umiditate, % (opțional)"), "", "14", true);
		final EditText loss = k.field(null, Tr.t("Losses, kg/ha (optional)", "Pierderi, kg/ha (opțional)"), "", "", true);
		if (full) {
			c.addView(Tour.mark(boxOf(moist), "hv_moist"), k.lp(-1, -2, 8));
			c.addView(boxOf(loss), k.lp(-1, -2, 8));
		}
		final EditText note = mk(k.field(c, Tr.t("Note (optional)", "Notă (opțional)"), "", full ? Tr.t("crop lodged at the edge", "lan culcat pe margine") : Tr.t("moisture 14%", "umiditate 14%"), false), "note");
		note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		String others = st.split() && st.subs.size() > 1 ? Tr.t(" The other subparcels keep their crops.", " Celelalte subparcele își continuă cultura.") : "";
		c.addView(k.text(Tr.t("After saving, the crop goes into the parcel's history and the field rests until the next crop.",
				"După salvare, cultura intră în istoricul parcelei, iar terenul rămâne în pauză până la cultura următoare.") + others, 13, k.dim, false), k.lp(-1, -2, 8));
		LinearLayout into = c;
		android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
		if (full && dm.widthPixels < k.px(600) && (dm.heightPixels < k.px(700) || TextSize.get(a) * a.getResources().getConfiguration().fontScale > 1))
			sheet.footer = into = k.col();
		sheet.buttons(into, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				double v = UiKit.num(y);
				Crops.Ev e = CropStore.ev(Crops.HARVEST, st.split() ? String.valueOf(s.code) : "");
				e.date = date[0];
				e.put("crop", s.crop).put("type", String.valueOf(s.ctype)).put("variety", s.variety).put("sow", s.sow).put("tha", v);
				if (!Double.isNaN(v) && !Double.isNaN(area)) e.put("t", Math.round(v * area * 10) / 10.0);
				if (!Double.isNaN(area)) e.put("ha", Math.round(area * 100) / 100.0);
				double m = UiKit.num(moist), lost = UiKit.num(loss);
				if (full && !Double.isNaN(m)) e.put("moist", ro.meteoalarm.android.core.Crops.num(m));
				if (full && !Double.isNaN(lost)) e.put("loss", ro.meteoalarm.android.core.Crops.num(lost));
				e.put("note", note.getText().toString().trim());
				// the crop closes: the subparcel rests (phase 2 follows the pause)
				Crops.Sub fresh = new Crops.Sub();
				fresh.code = s.code;
				fresh.pct = s.pct;
				st.subs.set(i, fresh);
				CropStore.save(a, p, st);
				stateUndo = new Runnable() {
					public void run() {
						Crops.State q = CropStore.state(a, p);
						if (i < q.subs.size()) {
							q.subs.set(i, s);
							CropStore.save(a, p, q);
						}
					}
				};
				keep(p, e, true, "recoltat " + (cr != null ? cr.key : s.crop) + (Double.isNaN(v) ? "" : " " + n1(v) + " t/ha"));
			}
		});
		sheet.tour(WinTours.harvest());
		sheet.show(c);
	}

	// --- A lost crop (v2.363) -------------------------------------------------------------------

	/** Opens the new crop's choice for subparcel CODE of parcel P (set by the screen that holds the page). */
	interface Resow {
		void resow(Parcels.Parcel p, char code);
	}

	Resow resow;

	/** The date, the cause, how much was lost (whole or a part) and a note; a whole loss closes the crop. */
	void lost(final Parcels.Parcel p, final int i) {
		closeSheet();
		final Crops.State st = CropStore.state(a, p);
		if (i >= st.subs.size()) return;
		final Crops.Sub s = st.subs.get(i);
		final Agro.Crop cr = s.crop();
		if (cr == null) return;
		// an orchard or a vineyard stays after its year's fruit is lost
		final boolean stays = cr.type == Agro.TREES;
		String code = st.split() ? " · " + Crops.code(p.name, s.code, true) : "";
		sheet = k.new Sheet(root, "lost", Tr.t("Crop lost", "Cultură pierdută") + code);
		sheet.full = wholeScreen();
		LinearLayout c = k.col();
		c.addView(k.text(cr.name() + (s.variety.length() > 0 ? " · " + s.variety : ""), 16, k.ink, true), k.lp(-1, -2, 4));
		final String[] date = { today() };
		c.addView(Tour.mark(dateBox(date, Tr.t("Date of the loss", "Data pierderii")), "date"), k.lp(-1, -2, 8));
		LinearLayout why = k.col();
		why.addView(k.caps(Tr.t("Cause", "Motivul")));
		final int[] cause = { -1 };
		String[] names = new String[Crops.CAUSES.length];
		for (int j = 0; j < names.length; j++) names[j] = Crops.causeName(Crops.CAUSES[j]);
		why.addView(k.chipsWrap(names, null, false, new UiKit.Pick() {
			public void pick(int j) {
				cause[0] = j;
			}
		}));
		c.addView(Tour.mark(why, "lost_why"));
		final double area = CropStore.hectares(p, st, i);
		final boolean[] whole = { true };
		LinearLayout how = k.col();
		how.addView(k.caps(Tr.t("How much was lost", "Cât s-a pierdut")));
		final LinearLayout part = k.col();
		final EditText pc = k.field(null, Tr.t("Percent lost", "Procent pierdut"), "", "30", true);
		final LinearLayout hit = k.tapBox(Tr.t("Area affected", "Suprafață afectată"), "–", null, null);
		hit.setClickable(false);
		part.addView(two(boxOf(pc), hit), k.lp(-1, -2, 8));
		part.setVisibility(View.GONE);
		how.addView(k.chipsWrap(new String[] { Tr.t("All", "Tot"), Tr.t("A part", "O parte") }, new boolean[] { true, false }, false, new UiKit.Pick() {
			public void pick(int j) {
				whole[0] = j != 1;
				part.setVisibility(whole[0] ? View.GONE : View.VISIBLE);
			}
		}));
		how.addView(part);
		c.addView(Tour.mark(how, "lost_how"));
		pc.addTextChangedListener(new android.text.TextWatcher() {
			public void beforeTextChanged(CharSequence q, int a1, int b1, int c1) {
			}

			public void onTextChanged(CharSequence q, int a1, int b1, int c1) {
				double v = UiKit.num(pc);
				UiKit.setValue(hit, !(v > 0 && v <= 100) || Double.isNaN(area) ? "–" : ha(area * v / 100));
			}

			public void afterTextChanged(android.text.Editable q) {
			}
		});
		final EditText note = mk(k.field(c, Tr.t("Note (optional)", "Notă (opțional)"), "", "", false), "note");
		note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		c.addView(k.text(stays ? Tr.t("The loss goes into the parcel's history. The orchard or vineyard stays on the parcel.", "Pierderea intră în istoricul parcelei. Livada sau via rămâne pe parcelă.")
				: Tr.t("The loss goes into the parcel's history. If all was lost, you can sow again or leave the field free; if only a part, the crop goes on.",
						"Pierderea intră în istoricul parcelei. Dacă s-a pierdut tot, poți reînsămânța sau lași terenul liber; dacă doar o parte, cultura continuă."), 13, k.dim, false), k.lp(-1, -2, 8));
		sheet.buttons(c, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				if (cause[0] < 0) {
					android.widget.Toast.makeText(a, Tr.t("Choose the cause", "Alege motivul"), android.widget.Toast.LENGTH_SHORT).show();
					return;
				}
				double pct = whole[0] ? 100 : UiKit.num(pc);
				if (!(pct > 0 && pct <= 100)) {
					pc.setError(Tr.t("Write a percent from 1 to 100", "Scrie un procent de la 1 la 100"));
					pc.requestFocus();
					return;
				}
				if (s.sow.length() == 10 && date[0].compareTo(s.sow) < 0) {
					android.widget.Toast.makeText(a, Tr.t("The date is before the sowing", "Data e înaintea semănatului"), android.widget.Toast.LENGTH_SHORT).show();
					return;
				}
				final boolean all = pct >= 100;
				Crops.Ev e = CropStore.ev(Crops.LOST, st.split() ? String.valueOf(s.code) : "");
				e.date = date[0];
				e.put("cause", Crops.CAUSES[cause[0]]).put("pct", pct);
				if (!Double.isNaN(area)) e.put("ha", Math.round(area * pct) / 100.0);
				e.put("crop", s.crop).put("type", String.valueOf(s.ctype)).put("variety", s.variety).put("sow", s.sow);
				e.put("note", note.getText().toString().trim());
				if (all && !stays) {
					Crops.Sub fresh = new Crops.Sub();
					fresh.code = s.code;
					fresh.pct = s.pct;
					st.subs.set(i, fresh);
					CropStore.save(a, p, st);
				} else if (all) {
					// no fruit left: "Have you harvested?" waits for the next year
					s.askAfter = Agro.plus(date[0], 250);
					s.harvestSet = "";
					CropStore.save(a, p, st);
				}
				keep(p, e, true, "cultură pierdută " + cr.key + " " + Crops.num(pct) + "% " + Crops.CAUSES[cause[0]]);
				if (all && !stays && resow != null) resowAsk(p, s.code);
			}
		});
		sheet.tour(WinTours.lost());
		sheet.show(c);
	}

	private void resowAsk(final Parcels.Parcel p, final char code) {
		Ask.show(a, k.dark, Tr.t("Sow again?", "Reînsămânțezi?"), Tr.t("Choose the new crop now, or leave the field free.", "Alegi acum cultura nouă sau lași terenul liber."), null,
				Tr.t("Sow again", "Reînsămânțez"), Tr.t("Leave it free", "Rămâne liber"), false, -1, new Ask.Pick() {
					public void pick(int b) {
						if (b == 1) resow.resow(Parcels.get(a, p.id), code);
					}
				});
	}

	/** "Rapeseed, all lost: drought" of the loss E. */
	private String lossText(Crops.Ev e) {
		double pct = e.num("pct");
		return (pct >= 100 ? Tr.t("all", "tot") : Crops.num(pct).replace('.', ',') + "%") + " · " + Crops.causeName(e.get("cause"))
				+ (Double.isNaN(e.num("ha")) ? "" : " · " + ha(e.num("ha"))) + (e.get("note").length() > 0 ? " · " + e.get("note") : "");
	}

	// --- The history ----------------------------------------------------------------------------

	/** The icon and the line of fact E. */
	private String[] describe(Parcels.Parcel p, Crops.State st, Crops.Ev e) {
		String where = e.where.length() > 0 ? " · " + Crops.code(p.name, e.where.charAt(0), true) : "";
		String crop = e.get("crop");
		Agro.Crop cr = crop.length() > 0 ? (Agro.crop(crop) != null ? Agro.crop(crop) : Agro.own(crop, -1)) : null;
		String cn = cr != null ? cr.name() : crop;
		switch (e.kind) {
		case Crops.IRRIG:
			return new String[] { "drop", Tr.t("Irrigation", "Irigare"), n1(e.num("mm")) + " mm" + (Double.isNaN(e.num("m3")) ? "" : " (" + Math.round(e.num("m3")) + " m³)") + where + (e.get("note").length() > 0 ? " · " + e.get("note") : "") };
		case Crops.MEAS: {
			StringBuilder b = new StringBuilder();
			if (!Double.isNaN(e.num("rain"))) b.append(Tr.t("rain ", "ploaie ")).append(n1(e.num("rain"))).append(" mm").append(Double.isNaN(e.num("est")) ? "" : " (" + Tr.t("estimated ", "estimat ") + n1(e.num("est")) + ")");
			if (!Double.isNaN(e.num("min"))) b.append(b.length() > 0 ? " · " : "").append("min ").append(n1(e.num("min"))).append("°");
			if (!Double.isNaN(e.num("max"))) b.append(b.length() > 0 ? " · " : "").append("max ").append(n1(e.num("max"))).append("°");
			if (!Double.isNaN(e.num("soil"))) b.append(b.length() > 0 ? " · " : "").append(Tr.t("soil ", "sol ")).append(n1(e.num("soil"))).append("%");
			String sn = e.get("seen");
			if (sn.length() > 0) {
				String[] keys = { "frost", "hail", "ice", "pool" }, nm = { Tr.t("hoarfrost", "brumă"), Tr.t("hail", "grindină"), Tr.t("glaze ice", "polei"), Tr.t("pooling", "băltire") };
				for (int j = 0; j < 4; j++) if (sn.contains(keys[j])) b.append(b.length() > 0 ? " · " : "").append(nm[j]);
			}
			return new String[] { "gauge", Tr.t("Measured", "Măsurat"), b + where };
		}
		case Crops.TREAT:
			return new String[] { "spray", Tr.t("Treatment", "Tratament"), e.get("product") + (Double.isNaN(e.num("dose")) ? "" : " " + n1(e.num("dose")) + " " + e.get("unit"))
					+ (Double.isNaN(e.num("phi")) ? "" : " · PHI " + Math.round(e.num("phi")) + " " + Tr.t("d", "z")) + where
					+ (e.time.length() > 0 ? " · " + e.time : "") + (e.get("wx").length() > 0 ? " · " + e.get("wx") : "") };
		case Crops.NOTE:
			return new String[] { "note", Tr.t("Note", "Notă"), e.get("text") + where };
		case Crops.OBS:
			return new String[] { "eye", Tr.t("Observation", "Observație"), ro.meteoalarm.android.core.Crops.seenText(e) + where };
		case Crops.PHASE:
			return new String[] { "eye", Tr.t("Phase seen", "Fază observată"), e.get("name").toLowerCase(loc()) + where };
		case Crops.SOW:
			return new String[] { "sprout", Tr.t("Sown", "Semănat"), cn + (e.get("variety").length() > 0 ? " · " + e.get("variety") : "") + ro.meteoalarm.android.core.Crops.sowExtra(e) + where };
		case Crops.CROP:
			return new String[] { "crops", Tr.t("Crop chosen", "Cultură aleasă"), cn + where };
		case Crops.LOST:
			return new String[] { "lost", Tr.t("Crop lost", "Cultură pierdută"), cn + " · " + lossText(e) + where };
		case Crops.HARVEST:
			return new String[] { "wheat", Tr.t("Harvested", "Recoltat"), cn + (Double.isNaN(e.num("tha")) ? "" : " · " + n1(e.num("tha")) + " t/ha") + (Double.isNaN(e.num("t")) ? "" : " · " + n1(e.num("t")) + " t") + ro.meteoalarm.android.core.Crops.harvestExtra(e) + where };
		case Crops.SPLIT:
			return new String[] { "split", Tr.t("Parcel split", "Parcelă împărțită"), e.get("n") + Tr.t(" subparcels", " subparcele") };
		case Crops.MERGE:
			return new String[] { "split", Tr.t("Parcel joined back", "Parcelă unită la loc"), "" };
		case Crops.CREATED:
			return new String[] { "flag", Tr.t("History started", "Istoric început"), e.get("migrated").equals("1") ? Tr.t("from the parcel's earlier data", "din datele de dinainte ale parcelei") : "" };
		default:
			return new String[] { "note", e.kind, "" };
		}
	}

	private View evRow(final Parcels.Parcel p, final Crops.State st, final Crops.Ev e) {
		String[] d = describe(p, st, e);
		LinearLayout r = k.row();
		r.setPadding(0, k.px(8), 0, k.px(8));
		r.setMinimumHeight(k.px(52));
		UiKit.IconView iv = k.new IconView(d[0], k.accent);
		iv.disc = true;
		r.addView(iv, new LinearLayout.LayoutParams(k.px(40), k.px(40)));
		LinearLayout c = k.col();
		TextView t = k.text(d[1] + (d[2].length() > 0 ? " · " + d[2] : ""), 14.5f, k.ink, false);
		t.setMaxLines(2);
		t.setEllipsize(android.text.TextUtils.TruncateAt.END);
		c.addView(t);
		c.addView(k.text(dMon(e.date), 12.5f, k.dim, false));
		r.addView(c, k.weight(12));
		r.setContentDescription(t.getText() + ", " + dMon(e.date));
		r.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				edit(p, e);
			}
		});
		return r;
	}

	/** A fact opened from the history: its form to change it (or delete it). */
	private void edit(Parcels.Parcel p, Crops.Ev e) {
		if (e.kind.equals(Crops.IRRIG)) irrigation(p, e);
		else if (e.kind.equals(Crops.MEAS)) measurement(p, e);
		else if (e.kind.equals(Crops.TREAT)) treatment(p, e);
		else if (e.kind.equals(Crops.NOTE)) note(p, e);
		else dateOnly(p, e);
	}

	/** The other facts (sown, phase, harvest, split): their date can be changed, or they can be deleted. */
	private void dateOnly(final Parcels.Parcel p, final Crops.Ev e) {
		closeSheet();
		final Crops.State st = CropStore.state(a, p);
		String[] d = describe(p, st, e);
		sheet = k.new Sheet(root, d[0], d[1]);
		sheet.full = wholeScreen();
		LinearLayout c = k.col();
		if (d[2].length() > 0) c.addView(k.text(d[2], 15, k.ink, false), k.lp(-1, -2, 4));
		final String[] date = { e.date };
		c.addView(Tour.mark(dateBox(date, Tr.t("Date", "Data")), "date"), k.lp(-1, -2, 10));
		deleteButton(c, p, e);
		Tour.mark(c.getChildAt(c.getChildCount() - 1), "del");
		sheet.buttons(c, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				e.date = date[0];
				keep(p, e, false, e.kind + " " + e.date);
			}
		});
		sheet.tour(WinTours.editRecord());
		sheet.show(c);
	}

	/** All the history of parcel P, the newest first, by year; the bin of the deleted facts at the end. */
	void history(final Parcels.Parcel p) {
		closeSheet();
		final Crops.State st = CropStore.state(a, p);
		sheet = k.new Sheet(root, "history", Tr.t("History · ", "Istoric · ") + p.name);
		sheet.full = wholeScreen();
		LinearLayout c = k.col();
		List<Crops.Ev> evs = CropStore.events(a, p.id);
		// v2.360 (plan phase 9): the harvested crops, one season each
		TextView seasons = link(Tr.t("Seasons ›", "Sezoane ›"), new Runnable() {
			public void run() {
				seasons(p, new ArrayList<Integer>());
			}
		});
		seasons.setTag(Columns.KEEP);
		c.addView(Tour.mark(seasons, "hi_seasons"));
		final boolean[] firstBox = { false };
		String year = "";
		LinearLayout box = null;
		for (int i = evs.size() - 1; i >= 0; i--) {
			Crops.Ev e = evs.get(i);
			String y = e.date.substring(0, 4);
			if (!y.equals(year)) {
				year = y;
				c.addView(k.caps(y));
				box = k.cardBox();
				box.setPadding(k.px(12), k.px(2), k.px(12), k.px(2));
				c.addView(box);
				if (!firstBox[0]) {
					firstBox[0] = true;
					Tour.mark(box, "hi_list");
				}
			} else if (box != null) box.addView(rule());
			if (box != null) box.addView(evRow(p, st, e));
		}
		if (evs.isEmpty()) c.addView(Tour.mark(k.text(Tr.t("Nothing recorded yet.", "Nimic înregistrat încă."), 15, k.dim, false), "hi_empty"), k.lp(-1, -2, 8));
		final List<Object[]> bin = CropStore.bin(a, p.id);
		if (!bin.isEmpty()) {
			c.addView(k.caps(Tr.t("Deleted · tap to bring back", "Șterse · atinge ca să le aduci înapoi")));
			LinearLayout bb = k.cardBox();
			bb.setPadding(k.px(12), k.px(2), k.px(12), k.px(2));
			for (int i = 0; i < bin.size() && i < 10; i++) {
				final Crops.Ev e = (Crops.Ev) bin.get(i)[1];
				String[] d = describe(p, st, e);
				if (i > 0) bb.addView(rule());
				LinearLayout r = k.row();
				r.setMinimumHeight(k.px(48));
				r.addView(k.new IconView("restore", k.dim), new LinearLayout.LayoutParams(k.px(26), k.px(26)));
				TextView t = k.text(d[1] + (d[2].length() > 0 ? " · " + d[2] : "") + " · " + dMon(e.date), 14, k.dim, false);
				t.setMaxLines(2);
				r.addView(t, k.weight(10));
				r.setOnClickListener(new View.OnClickListener() {
					public void onClick(View v) {
						CropStore.restore(a, p.id, e.at);
						Log.i(a, "FERMIER", "înregistrare adusă înapoi din coșul istoricului: " + e.kind + " " + e.date);
						history(p);
						redraw.run();
						history(p);
					}
				});
				bb.addView(r);
			}
			c.addView(Tour.mark(bb, "hi_deleted"));
		}
		c.addView(k.text(Tr.t("A tap on a record changes its date or values, or deletes it.", "O atingere pe o înregistrare îi schimbă data sau valorile, sau o șterge."), 12.5f, k.dim, false), k.lp(-1, -2, 10));
		Log.i(a, "FERMIER", "istoricul parcelei " + p.name + " (" + evs.size() + " fapte)");
		sheet.tour(WinTours.history());
		sheet.show(c);
	}

	// --- The seasons (plan phase 9, v2.360) -------------------------------------------------------

	/** A text button as "All the history ›". */
	private TextView link(String text, final Runnable run) {
		TextView t = k.text(text, 15, k.accent, true);
		t.setGravity(Gravity.CENTER);
		t.setMinHeight(k.px(48));
		t.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				run.run();
			}
		});
		return t;
	}

	/** The amber and the red and green that read as text on both themes. */
	private int amber() {
		return k.dark ? k.warnO : 0xFF9A4D00;
	}

	/** "11.09.2025" (or "9/11/2025" in English). */
	private String full(String iso) {
		return iso.length() != 10 ? "" : dm(iso) + (Tr.lang().equals("us") ? "/" : ".") + iso.substring(0, 4);
	}

	private static String cropName(Crops.Season s) {
		Agro.Crop c = s.agro();
		return c != null ? c.name() : Tr.t("Crop", "Cultură");
	}

	private String seasonTitle(Parcels.Parcel p, Crops.Season s) {
		return s.harvest.substring(0, 4) + " · " + cropName(s) + (s.variety.length() > 0 ? " · " + s.variety : "")
				+ (s.where.length() > 0 ? " · " + Crops.code(p.name, s.where.charAt(0), true) : "") + (s.lost ? " · " + Tr.t("lost", "pierdută") : "");
	}

	private static String treats(int n) {
		return n == 1 ? Tr.t("1 treatment", "1 tratament") : n + " " + Tr.t("treatments", "tratamente");
	}

	/** "~340" when the season's days are not all but known, "?" when nothing is known. */
	private static String weatherNum(Crops.Season s, double v) {
		return Double.isNaN(v) ? "?" : (s.complete() ? "" : "~") + Math.round(v);
	}

	/** All the seasons of parcel P; PICKED (positions in the list, the first picked first) are compared. */
	void seasons(final Parcels.Parcel p, final List<Integer> picked) {
		closeSheet();
		final List<Crops.Season> list = Crops.seasons(CropStore.events(a, p.id), CropStore.days(a, p.id));
		sheet = k.new Sheet(root, "history", Tr.t("Seasons · ", "Sezoane · ") + p.name);
		sheet.full = wholeScreen();
		LinearLayout c = k.col();
		if (list.size() < 2) {
			TextView none = k.text(Tr.t("Comparison appears after the second harvest.", "Compararea apare după a doua recoltă."), 15, k.ink, false);
			none.setTag(Columns.KEEP);
			c.addView(Tour.mark(none, "se_empty"), k.lp(-1, -2, 4));
		} else {
			TextView how = k.text(Tr.t("Tick two seasons, then Compare.", "Bifează două sezoane, apoi Compară."), 14, k.dim, false);
			how.setTag(Columns.KEEP);
			c.addView(Tour.mark(how, "se_hint"), k.lp(-1, -2, 4));
		}
		final List<LinearLayout> cards = new ArrayList<LinearLayout>();
		final List<TextView> ticks = new ArrayList<TextView>();
		final Runnable[] show = new Runnable[1];
		// v2.363: after a lost crop, what grows now is shown above the seasons
		boolean anyLost = false;
		for (Crops.Season s : list) anyLost |= s.lost;
		if (anyLost) {
			Crops.State st = CropStore.state(a, p);
			for (Crops.Sub u : st.subs) {
				Agro.Crop now = u.crop();
				if (now == null || u.sow.length() != 10) continue;
				LinearLayout card = k.cardBox();
				card.addView(k.text(u.sow.substring(0, 4) + " · " + now.name() + (u.variety.length() > 0 ? " · " + u.variety : "")
						+ (st.split() ? " · " + Crops.code(p.name, u.code, true) : ""), 16, k.ink, true));
				card.addView(k.text((u.sow.compareTo(today()) <= 0 ? Tr.t("sown ", "semănat ") : Tr.t("to be sown ", "de semănat ")) + full(u.sow) + " · "
						+ Tr.t("in the field", "în câmp"), 13.5f, k.dim, false), k.lp(-1, -2, 4));
				c.addView(card, k.lp(-1, -2, 8));
			}
		}
		for (int i = 0; i < list.size(); i++) {
			final Crops.Season s = list.get(i);
			final LinearLayout card = k.cardBox();
			LinearLayout top = k.row();
			final TextView title = k.text(seasonTitle(p, s), 16, k.ink, true);
			top.addView(title, k.weight(0));
			if (list.size() > 1) {
				TextView tick = k.text("", 17, k.onAcc, true);
				tick.setGravity(Gravity.CENTER);
				ticks.add(tick);
				LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(k.px(28), k.px(28));
				l.leftMargin = k.px(8);
				top.addView(tick, l);
			}
			card.addView(top);
			String yield = Double.isNaN(s.tha) ? Tr.t("yield unknown", "producție necunoscută") : n1(s.tha) + " t/ha" + (Double.isNaN(s.t) ? "" : " · " + n1(s.t) + " t");
			if (!s.lost) card.addView(k.text(yield + (Double.isNaN(s.ha) ? "" : " · " + ha(s.ha)), 14.5f, k.ink, false), k.lp(-1, -2, 4));
			for (Crops.Ev e : s.losses)
				card.addView(k.text((e.num("pct") >= 100 ? Tr.t("lost on ", "pierdută pe ") : Tr.t("loss on ", "pierdere pe ")) + full(e.date) + " · " + lossText(e), 14.5f, amber(), true), k.lp(-1, -2, 4));
			String ended = s.lost ? Tr.t("lost ", "pierdută ") : Tr.t("harvested ", "recoltat ");
			if (s.sow.length() == 0) {
				card.addView(k.text(ended + full(s.harvest) + " · " + Tr.t("no sowing date", "fără dată de semănat"), 13.5f, k.dim, false), k.lp(-1, -2, 4));
			} else {
				card.addView(k.text(Tr.t("sown ", "semănat ") + full(s.sow) + " → " + ended + full(s.harvest) + " (" + s.days + " " + Tr.t("days", "zile") + ")", 13.5f, k.dim, false), k.lp(-1, -2, 4));
				card.addView(k.text(treats(s.treats) + " · " + Tr.t("irrigated ", "irigat ") + Math.round(s.irrig) + " mm · " + Tr.t("rain ", "ploaie ")
						+ weatherNum(s, s.rain) + " mm · " + weatherNum(s, s.gdd) + " GDD", 13.5f, k.ink, false), k.lp(-1, -2, 4));
				if (s.products.size() > 0) card.addView(k.text(android.text.TextUtils.join(", ", s.products), 13, k.dim, false), k.lp(-1, -2, 2));
				if (!s.complete()) card.addView(k.text(Tr.t("incomplete data: weather kept for {1} of {2} days", "date incomplete: vremea păstrată pentru {1} din {2} zile")
						.replace("{1}", String.valueOf(s.known)).replace("{2}", String.valueOf(s.days)), 13, amber(), true), k.lp(-1, -2, 4));
			}
			cards.add(card);
			if (list.size() > 1) {
				final int at = i;
				card.setFocusable(true);
				card.setOnClickListener(new View.OnClickListener() {
					public void onClick(View v) {
						if (!picked.remove(Integer.valueOf(at))) {
							if (picked.size() == 2) picked.remove(0);
							picked.add(at);
						}
						show[0].run();
					}
				});
			}
			if (i == 0) Tour.mark(card, "se_card");
			c.addView(card, k.lp(-1, -2, 8));
		}
		if (list.size() > 1) {
			sheet.buttons(c, Tr.t("Compare", "Compară"), new Runnable() {
				public void run() {
					if (picked.size() == 2) compare(p, picked);
					else android.widget.Toast.makeText(a, Tr.t("Tick two seasons, then Compare.", "Bifează două sezoane, apoi Compară."), android.widget.Toast.LENGTH_SHORT).show();
				}
			});
			final TextView go = sheet.saveButton();
			show[0] = new Runnable() {
				public void run() {
					for (int i = 0; i < cards.size(); i++) {
						boolean on = picked.contains(i);
						android.graphics.drawable.GradientDrawable bg = k.round(k.card, k.px(16), on ? 0 : k.edge);
						if (on) bg.setStroke(k.px(2), k.accent);
						cards.get(i).setBackground(bg);
						ticks.get(i).setText(on ? "✓" : "");
						android.graphics.drawable.GradientDrawable box = k.round(on ? k.accent : k.card, k.px(8), 0);
						if (!on) box.setStroke(k.px(2), k.dim);
						ticks.get(i).setBackground(box);
						cards.get(i).setSelected(on);
						if (android.os.Build.VERSION.SDK_INT >= 30) cards.get(i).setStateDescription(on ? Tr.t("ticked", "bifat") : Tr.t("not ticked", "nebifat"));
					}
					// Viorel 30.12: matte also when it waits: an opaque pill and the dimmer words, nothing shows through
					boolean ready = picked.size() == 2;
					go.setBackground(ready ? k.round(k.accent, k.px(25), 0) : k.round(UiKit.solid(Glass.disc(k.dark), k.page), k.px(25), k.edge));
					go.setTextColor(ready ? k.onAcc : k.dim);
				}
			};
			show[0].run();
		}
		Log.i(a, "FERMIER", "sezoanele parcelei " + p.name + " (" + list.size() + ")");
		sheet.tour(WinTours.seasons());
		sheet.show(c);
	}

	/** v3.030.05 (Viorel 30.12): two seasons compared: a card for each, the yield first and big, then a pair of bars for each other figure. */
	private void compare(final Parcels.Parcel p, final List<Integer> picked) {
		closeSheet();
		List<Crops.Season> list = Crops.seasons(CropStore.events(a, p.id), CropStore.days(a, p.id));
		// the list is newest first: the larger position is the earlier season
		final Crops.Season x = list.get(Math.max(picked.get(0), picked.get(1))), y = list.get(Math.min(picked.get(0), picked.get(1)));
		sheet = k.new Sheet(root, "history", Tr.t("Compare seasons", "Compară sezoanele"));
		sheet.full = wholeScreen();
		LinearLayout c = k.col();
		boolean wx = x.sow.length() > 0, wy = y.sow.length() > 0;
		boolean same = x.harvest.substring(0, 4).equals(y.harvest.substring(0, 4));
		// the name of each bar: the year, or the harvest date when both are of one year
		String lx = same ? full(x.harvest) : x.harvest.substring(0, 4), ly = same ? full(y.harvest) : y.harvest.substring(0, 4);
		LinearLayout both = k.col(); // the two seasons: one zone for the tutorial
		both.addView(seasonCard(p, x, false), k.lp(-1, -2, 0));
		both.addView(seasonCard(p, y, true), k.lp(-1, -2, 8));
		c.addView(Tour.mark(both, "cmp-seasons"), k.lp(-1, -2, 4));
		// the yield, first
		LinearLayout yc = k.cardBox();
		LinearLayout head = k.row();
		head.addView(k.text(Tr.t("Yield", "Producție"), 14, k.dim, false), k.weight(1));
		if (!Double.isNaN(x.tha) && !Double.isNaN(y.tha) && x.tha != 0) {
			long pc = Math.round((y.tha - x.tha) / Math.abs(x.tha) * 100);
			head.addView(k.text(change(pc), 17, pc == 0 ? k.dim : pc > 0 ? k.good : k.dark ? k.warnR : 0xFFB3261E, true));
		}
		yc.addView(head);
		// v3.030.05 (coordinator 30.12): the figures and their unit on ONE line, smaller if need be, never "t/" and "ha" apart
		yc.addView(k.line(d1(x.tha) + "\u00A0→\u00A0" + d1(y.tha) + "\u00A0t/\u2060ha", 26, k.ink, true), k.lp(-1, -2, 2));
		if (!Double.isNaN(x.tha) && !Double.isNaN(y.tha)) {
			double diff = Math.abs(y.tha - x.tha);
			String more = Tr.t("{1} t/ha more in {2}", "cu {1} t/ha mai mult în {2}"), less = Tr.t("{1} t/ha less in {2}", "cu {1} t/ha mai puțin în {2}");
			yc.addView(k.text(Math.round(diff * 10) == 0 ? Tr.t("the same yield in both seasons", "aceeași producție în ambele sezoane")
					: (y.tha > x.tha ? more : less).replace("{1}", d1(diff)).replace("{2}", same ? full(y.harvest) : y.harvest.substring(0, 4)).replace("t/ha", "t/\u2060ha"), 14, k.dim, false), k.lp(-1, -2, 2));
		}
		c.addView(Tour.mark(yc, "cmp-yield"), k.lp(-1, -2, 8));
		// the other figures: a pair of bars each; the same figure on both: one line
		LinearLayout t = k.cardBox();
		t.addView(k.text(Tr.t("Comparison", "Comparare"), 14, k.dim, false));
		addFigure(t, Tr.t("Rain, mm", "Ploaie, mm"), weatherNum(x, x.rain), weatherNum(y, y.rain), x.rain, y.rain, lx, ly, "", "cmp-rain");
		addFigure(t, Tr.t("Growing degrees (GDD)", "Căldură adunată (GDD)"), weatherNum(x, x.gdd), weatherNum(y, y.gdd), x.gdd, y.gdd, lx, ly, "", "cmp-gdd");
		addFigure(t, Tr.t("Irrigation", "Irigare"), wx ? String.valueOf(Math.round(x.irrig)) : "?", wy ? String.valueOf(Math.round(y.irrig)) : "?",
				wx ? x.irrig : Double.NaN, wy ? y.irrig : Double.NaN, lx, ly, " mm", "cmp-irrig");
		addFigure(t, Tr.t("Treatments", "Tratamente"), wx ? String.valueOf(x.treats) : "?", wy ? String.valueOf(y.treats) : "?",
				wx ? x.treats : Double.NaN, wy ? y.treats : Double.NaN, lx, ly, "", "cmp-treat");
		addFigure(t, Tr.t("Days", "Zile"), wx ? String.valueOf(x.days) : "?", wy ? String.valueOf(y.days) : "?", wx ? x.days : Double.NaN, wy ? y.days : Double.NaN, lx, ly, "", "cmp-days");
		c.addView(t, k.lp(-1, -2, 8));
		// v2.363: the losses under the figures, a line each
		for (Crops.Season one : new Crops.Season[] { x, y })
			for (Crops.Ev e : one.losses)
				c.addView(k.text(seasonTitle(p, one) + ": " + full(e.date) + " · " + lossText(e), 14, amber(), true), k.lp(-1, -2, 8));
		if (!wx || !wy) c.addView(k.text(Tr.t("? = no sowing date saved for that harvest.", "? = recolta aceea nu are data semănatului."), 13, k.dim, false), k.lp(-1, -2, 8));
		if (wx && !x.complete() || wy && !y.complete()) c.addView(k.text(Tr.t("~ = incomplete data: not all the days have weather kept.", "~ = date incomplete: nu toate zilele au vremea păstrată."), 13, amber(), true), k.lp(-1, -2, 8));
		c.addView(link(Tr.t("‹ Seasons", "‹ Sezoane"), new Runnable() {
			public void run() {
				seasons(p, picked);
			}
		}), k.lp(-1, -2, 4));
		Log.i(a, "FERMIER", "compar două sezoane pe " + p.name + ": " + x.harvest + " și " + y.harvest);
		sheet.tour(WinTours.compare());
		sheet.show(c);
	}

	/** A season of the comparison: a dot (open for the earlier, filled for the later), its name and its dates. */
	private View seasonCard(Parcels.Parcel p, Crops.Season s, boolean later) {
		LinearLayout card = k.cardBox();
		LinearLayout row = k.row();
		row.setGravity(Gravity.CENTER_VERTICAL);
		android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
		dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
		dot.setColor(later ? k.accent : 0);
		dot.setStroke(k.px(2), k.accent);
		View d = new View(a);
		d.setBackground(dot);
		LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(k.px(14), k.px(14));
		dl.rightMargin = k.px(10);
		row.addView(d, dl);
		LinearLayout col = k.col();
		col.addView(k.text(seasonTitle(p, s), 16, k.ink, true));
		String ended = s.lost ? Tr.t("lost ", "pierdută ") : Tr.t("harvested ", "recoltat ");
		// the dot stays with the date before it, and the number with its unit: a row never starts with the dot
		col.addView(k.text(s.sow.length() == 0 ? ended + full(s.harvest) + "\u00A0· " + Tr.t("no sowing date", "fără dată de semănat")
				: full(s.sow) + "\u00A0– " + full(s.harvest) + "\u00A0· " + s.days + "\u00A0" + Tr.t("days", "zile"), 13.5f, k.dim, false), k.lp(-1, -2, 2));
		row.addView(col, k.weight(1));
		card.addView(row);
		card.setContentDescription((later ? Tr.t("later season: ", "sezonul mai nou: ") : Tr.t("earlier season: ", "sezonul mai vechi: ")) + seasonTitle(p, s));
		return card;
	}

	/** A decimal with one place, the comma outside English. */
	private static String d1(double v) {
		if (Double.isNaN(v)) return "–";
		String t = Math.abs(v - Math.round(v)) < 0.05 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
		return Tr.lang().equals("en") || Tr.lang().equals("us") ? t : t.replace('.', ',');
	}

	private static String change(long pc) {
		return (pc > 0 ? "+" : pc < 0 ? "−" : "") + Math.abs(pc) + "%";
	}

	/** One figure of the comparison: its name and the change at the right, a bar for each season with its value (or, when both are the same, one line). */
	private void addFigure(LinearLayout into, String name, String sx, String sy, double vx, double vy, String lx, String ly, String unit, String key) {
		LinearLayout fig = k.col(); // one zone for the tutorial
		Tour.mark(fig, key);
		into.addView(fig);
		into = fig;
		into.addView(rule(), k.lp(-1, 1, 10));
		boolean known = !Double.isNaN(vx) && !Double.isNaN(vy);
		if (known && Math.round(vx) == Math.round(vy)) {
			String both = Math.round(vx) == 0 && (unit.length() > 0 || name.equals(Tr.t("Treatments", "Tratamente"))) ? Tr.t("none", "fără") : sx + unit;
			if (name.equals(Tr.t("Irrigation", "Irigare")) && Math.round(vx) == 0) both = Tr.t("none", "fără");
			TextView one = k.text(name + ": " + both + Tr.t(", in both seasons", ", în ambele sezoane"), 15, k.ink, false);
			one.setPadding(0, k.px(8), 0, 0);
			one.setContentDescription(one.getText().toString());
			into.addView(one);
			return;
		}
		LinearLayout head = k.row();
		head.setPadding(0, k.px(8), 0, k.px(2));
		head.addView(k.text(name, 14, k.dim, false), k.weight(1));
		if (known && vx != 0) head.addView(k.text(change(Math.round((vy - vx) / Math.abs(vx) * 100)), 15, k.ink, true));
		into.addView(head);
		double top = Math.max(known || !Double.isNaN(vx) ? vx : 0, !Double.isNaN(vy) ? vy : 0);
		int len = Math.max(lx.length(), ly.length());
		// a figure that is not known for one of the seasons: no bars (a lone full bar would say it is the larger)
		into.addView(barLine(lx, sx + unit, Double.isNaN(vx) || top <= 0 ? 0 : vx / top, false, len, known));
		into.addView(barLine(ly, sy + unit, Double.isNaN(vy) || top <= 0 ? 0 : vy / top, true, len, known));
		head.setContentDescription(name + ": " + lx + " " + sx + unit + ", " + ly + " " + sy + unit);
	}

	private View barLine(String label, String value, double frac, boolean later, int len, boolean bar) {
		LinearLayout r = k.row();
		r.setGravity(Gravity.CENTER_VERTICAL);
		r.setPadding(0, k.px(3), 0, k.px(3));
		TextView l = k.text(label, 13.5f, k.dim, false);
		l.setMinEms(len > 6 ? 7 : 3);
		l.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		r.addView(l);
		LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, k.px(14), 1f);
		bl.leftMargin = k.px(6);
		bl.rightMargin = k.px(8);
		if (bar) r.addView(new Bar(a, frac, later, k.accent, k.edge), bl);
		else r.addView(new View(a), bl);
		TextView v = k.text(value, 15, k.ink, true);
		v.setGravity(Gravity.END);
		v.setMinEms(4);
		v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		r.addView(v);
		return r;
	}

	/** A horizontal bar: its length is FRAC of the track; open (outline) for the earlier season, filled for the later one. */
	private static final class Bar extends View {
		private final double frac;
		private final boolean filled;
		private final int color, track;
		private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

		Bar(android.content.Context c, double frac, boolean filled, int color, int track) {
			super(c);
			this.frac = Math.max(0, Math.min(1, frac));
			this.filled = filled;
			this.color = color;
			this.track = track;
			setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
		}

		@Override
		protected void onDraw(android.graphics.Canvas c) {
			float w = getWidth(), h = getHeight(), r = h / 2, s = getResources().getDisplayMetrics().density;
			p.setStyle(android.graphics.Paint.Style.FILL);
			p.setColor(track);
			p.setAlpha(110);
			c.drawRoundRect(new android.graphics.RectF(0, 0, w, h), r, r, p);
			if (frac <= 0) return;
			float len = Math.max(h, (float) (w * frac));
			android.graphics.RectF f = new android.graphics.RectF(s, s, len - s, h - s);
			p.setColor(color);
			if (filled) {
				p.setAlpha(255);
				c.drawRoundRect(f, r, r, p);
			} else {
				p.setAlpha(60);
				c.drawRoundRect(f, r, r, p);
				p.setStyle(android.graphics.Paint.Style.STROKE);
				p.setStrokeWidth(2 * s);
				p.setAlpha(255);
				c.drawRoundRect(f, r, r, p);
			}
		}
	}

	// --- v3.020 (Fermier 3.0, faza 2): notes made in a few taps from the "Today" page --------------

	/** The page that holds the sheets (the sheets open over it). */
	void attach(FrameLayout r) {
		root = r;
	}

	/** The last treatment of PRODUCT on parcel P (any product when PRODUCT is empty); null when there is none. */
	Crops.Ev lastTreat(Parcels.Parcel p, String product) {
		List<Crops.Ev> evs = CropStore.events(a, p.id);
		for (int i = evs.size() - 1; i >= 0; i--) {
			Crops.Ev e = evs.get(i);
			if (e.kind.equals(Crops.TREAT) && (product == null || product.length() == 0 || e.get("product").equals(product))) return e;
		}
		return null;
	}

	/** Writes a treatment of PRODUCT now on the whole parcel P: the dose, type, substance and pause as last time; the weather of that hour. */
	Runnable quickTreat(final Parcels.Parcel p, String product) {
		return quickTreat(p, product, Double.NaN, null);
	}

	/** v3.030.04 (Viorel 30.12): the same, with the dose written now when the product has none from before. */
	Runnable quickTreat(final Parcels.Parcel p, String product, double dose, String unit) {
		Crops.Ev last = lastTreat(p, product);
		Crops.Ev e = CropStore.ev(Crops.TREAT, "");
		e.put("product", product);
		if (last != null) for (String key : new String[] { "subst", "type", "dose", "unit", "phi" }) if (last.get(key).length() > 0) e.put(key, last.get(key));
		if (!Double.isNaN(dose) && unit != null) {
			e.put("dose", dose);
			e.put("unit", unit);
		}
		int hi = sprayHour(p, e.date, e.time);
		if (hi >= 0) sprayValues(Parcels.data(a, p.id), hi, e);
		CropStore.used(a, product);
		CropStore.add(a, p.id, e);
		Log.i(a, "FERMIER", "înregistrare nouă (notare rapidă) pe " + p.name + ": tratament " + product);
		final long at = e.at;
		return new Runnable() {
			public void run() {
				CropStore.delete(a, p.id, at);
				Log.i(a, "FERMIER", "notare rapidă anulată pe " + p.name + ": tratament");
			}
		};
	}

	/** Sowing of subparcel I today (its crop as planned): the date goes into the state and into the log. */
	Runnable quickSow(final Parcels.Parcel p, final int i, java.util.Map<String, String> more) {
		Crops.State st = CropStore.state(a, p);
		if (i >= st.subs.size()) return null;
		Crops.Sub u = st.subs.get(i);
		if (u.crop.length() == 0) return null;
		final String was = u.sow;
		u.sow = today();
		u.seen = -1;
		u.seenOn = "";
		u.askAfter = "";
		Crops.Ev e = CropStore.ev(Crops.SOW, st.split() ? String.valueOf(u.code) : "");
		e.date = u.sow;
		e.put("crop", u.crop).put("type", String.valueOf(u.ctype)).put("variety", u.variety);
		if (more != null) for (java.util.Map.Entry<String, String> x : more.entrySet()) e.put(x.getKey(), x.getValue());
		CropStore.add(a, p.id, e);
		CropStore.save(a, p, st);
		Log.i(a, "FERMIER", "înregistrare nouă (notare rapidă) pe " + p.name + ": semănat " + u.crop);
		final long at = e.at;
		return new Runnable() {
			public void run() {
				CropStore.delete(a, p.id, at);
				Crops.State q = CropStore.state(a, p);
				if (i < q.subs.size()) {
					q.subs.get(i).sow = was;
					q.subs.get(i).seen = -1;
					q.subs.get(i).seenOn = "";
					CropStore.save(a, p, q);
				}
				Log.i(a, "FERMIER", "notare rapidă anulată pe " + p.name + ": semănat");
			}
		};
	}

	/** What a parcel needs today (v3.020): the "Today" line and the tasks the page of Fermier 3.0 turns into buttons. */
	static final class Day {
		ParcelToday t;
		/** The crop to harvest (sub index, -1 none) with the day the ripening was estimated from. */
		int ripe = -1;
		String ripeFrom = "";
		/** The crop to sow (sub index, -1 none) and whether its date is today. */
		int sow = -1;
		boolean sowToday;
		/** Spraying: -1 unknown, 0 a good window, 1 only with care, 2 no window; its hours; the fungal risk in percent (0 none). */
		int spray = -1, risk;
		String hours = "";
		String disease = "";
	}

	Day day(Parcels.Parcel p) {
		Crops.State st = CropStore.state(a, p);
		Farm.Data w = Parcels.data(a, p.id);
		Day r = new Day();
		String today = today();
		int one = st.split() ? -1 : 0, probe = Math.max(0, one);
		String dis = null;
		Agro.Crop rule = null;
		boolean mixed = false;
		if (one >= 0) {
			dis = disease(p, st, 0);
			if (dis != null) rule = st.subs.get(0).crop();
		} else for (int j = 0; j < st.subs.size(); j++) {
			String o = disease(p, st, j);
			if (o != null) {
				dis = dis == null || dis.equals(o) ? o : anyDisease();
				Agro.Crop c = st.subs.get(j).crop();
				if (c == null || rule != null && !rule.key.equals(c.key)) mixed = true;
				else rule = c;
			}
		}
		if (mixed) rule = null;
		String where = one >= 0 ? "" : "";
		String until = phiUntil(p, st, probe);
		double irrig = CropStore.irrigated(a, p.id, null, Agro.plus(today, -6));
		boolean clk12 = Region.clk12(a, Cities.City.fromKey(Fetcher.prefs(a).getString("city", "")));
		int now = w == null ? -1 : w.nowIndex(ro.meteoalarm.android.core.Crops.now());
		r.t = ParcelToday.of(w, now, today, dis, rule, irrig, until.length() > 0 ? dMon(until) : "", clk12);
		Agro.Days days = CropStore.days(a, p.id);
		for (int i = 0; i < st.subs.size() && r.ripe < 0; i++) {
			Crops.Sub s = st.subs.get(i);
			Agro.Crop c = s.crop();
			if (c == null) continue;
			String est = Crops.harvestEst(c, s.sow, today, days, p.lat, s.mat);
			if (Crops.harvestDue(s, est, today)) {
				r.ripe = i;
				r.ripeFrom = s.harvestSet.length() == 10 ? s.harvestSet : est;
			}
		}
		List<Crops.Ev> evs = CropStore.events(a, p.id);
		for (int i = 0; i < st.subs.size() && r.sow < 0; i++) {
			Crops.Sub u = st.subs.get(i);
			if (u.crop.length() == 0 || r.ripe == i) continue;
			String wh = st.split() ? String.valueOf(u.code) : "";
			boolean done = false;
			for (Crops.Ev e : evs) if (e.kind.equals(Crops.SOW) && e.date.equals(today) && (e.where.equals(wh) || e.where.length() == 0 && wh.length() == 0)) done = true;
			boolean ended = false;
			for (Crops.Ev e : evs) if (Crops.ends(e) && (e.where.length() == 0 || e.where.equals(wh)) && e.date.compareTo(u.sow.length() == 10 ? u.sow : "0000") >= 0 && u.sow.length() == 10) ended = true;
			if (u.sow.length() == 0 || u.sow.equals(today) && !done && !ended) {
				r.sow = i;
				r.sowToday = u.sow.equals(today);
			}
		}
		r.disease = dis == null ? "" : dis;
		if (w != null && now >= 0 && w.has(now) && w.size() - now >= 6) {
			boolean known = false;
			for (int j = now; j < Math.min(w.size(), now + 24) && !known; j++) known = Agro.score(w, j) >= 0;
			if (known) {
				int[] win = Agro.window(w, now, 24);
				if (win == null) r.spray = 2;
				else {
					r.spray = Agro.level(win[2]) == 0 ? 0 : 1;
					int end = Math.min(w.size() - 1, win[1]);
					boolean later = !w.dateOf(win[0]).equals(today);
					if (win[1] - win[0] >= 23) r.hours = Tr.t("in the next 24 h", "în următoarele 24 h");
					else r.hours = (later ? Tr.t("tomorrow ", "mâine ") : "") + ro.meteoalarm.android.core.Texts.clock(w.hourOf(win[0]), clk12) + "–"
							+ (w.dateOf(end).equals(w.dateOf(win[0])) || later ? "" : Tr.t("tomorrow ", "mâine ")) + ro.meteoalarm.android.core.Texts.clock(Agro.windowEnd(w, win), clk12);
				}
			}
			if (dis != null) r.risk = Agro.diseasePct(rule, w, now, 48, Agro.fungalRun(w, now, 48));
		}
		return r;
	}
}
