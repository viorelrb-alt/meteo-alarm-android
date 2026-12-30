package ro.meteoalarm.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Farm;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.001 (Viorel's strategy file: "a discreet button for exporting the summary as PDF or CSV,
 * for the record of the treatments"): the Statistics of the parcel on show as an A4 report or a
 * table (the next 72 hours and the days), from the same numbers as the screen.
 * v2.357: the PDF ends with the parcel's treatment register, on pages of its own.
 */
final class StatsExport {
	private final Context ctx;
	private final StatsPage s;

	StatsExport(Context ctx, StatsPage s, boolean dark) {
		this.ctx = ctx;
		this.s = s;
	}

	/** v3.023.03: why the report has no drawing of the terrain. */
	static String missing() {
		return Tr.t("The terrain drawing is missing: the relief could not be downloaded. With internet it downloads by itself; then save the report again.",
				"Lipsește desenul terenului: relieful nu s-a putut descărca. Cu internet se descarcă singur; apoi salvează raportul din nou.");
	}

	/**
	 * v3.023.03 (Viorel 28.12): the PDF waits for the parcel's relief. GO saves the report, at once when nothing is
	 * missing; Cancel saves nothing.
	 */
	static void withTerrain(final android.app.Activity a, Parcels.Parcel p, boolean dark, final Runnable go) {
		if (p == null || p.corners == null || p.corners.length < 6 || TerrainLayer.ready(a, p)) {
			go.run();
			return;
		}
		final boolean[] over = { false };
		android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(a,
				dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
		b.setMessage(Tr.t("Downloading the relief…", "Se descarcă relieful…"));
		b.setCancelable(false);
		b.setNegativeButton(Tr.t("Cancel", "Renunță"), new android.content.DialogInterface.OnClickListener() {
			public void onClick(android.content.DialogInterface d, int w) {
				over[0] = true;
			}
		});
		final android.app.AlertDialog wait = b.create();
		Dlg.show(wait);
		TerrainLayer.need(a, p, new Runnable() {
			public void run() {
				if (over[0] || a.isFinishing()) return;
				over[0] = true;
				wait.dismiss();
				go.run();
			}
		}, new Runnable() {
			public void run() {
				if (over[0] || a.isFinishing()) return;
				over[0] = true;
				wait.dismiss();
				android.widget.Toast.makeText(a, missing(), android.widget.Toast.LENGTH_LONG).show();
				go.run();
			}
		});
	}

	/** The summary: { section title, then label / value pairs }. */
	private List<String[]> summary() {
		List<String[]> out = new ArrayList<String[]>();
		Farm.Data d = s.d;
		int cur = s.cur;
		Object[] ac = s.action();
		out.add(new String[] { Tr.t("Action of the day", "Acțiunea zilei") });
		out.add(new String[] { (String) ac[0], ac[2] + "/100" });
		if (((String) ac[1]).length() > 0) out.add(new String[] { (String) ac[1], "" });
		if (((String) ac[5]).length() > 0) out.add(new String[] { (String) ac[5], "" });
		if (((String) ac[4]).length() > 0) out.add(new String[] { (String) ac[4], "" });
		if (cur < 0) return out;
		out.add(new String[] { Tr.t("Operational", "Operațional") });
		double dt = Agro.deltaT(d, cur);
		out.add(new String[] { Tr.t("Drop drying (ΔT) now", "Uscare picături (ΔT) acum"), s.degDelta(dt) });
		out.add(new String[] { Tr.t("Wind / gusts now", "Vânt / rafale acum"), s.kmh(d.wind[cur]) + " / " + s.kmh(d.gust[cur]) });
		int[] w = Agro.wetNow(d, cur);
		out.add(new String[] { Tr.t("Wet leaf now", "Frunză umedă acum"), w[0] + " h" });
		int good = 0;
		for (int k = cur; k < Math.min(d.size(), cur + 72); k++) if (Agro.level(Agro.score(d, k)) == 0) good++;
		out.add(new String[] { Tr.t("Good spray hours in 72 h", "Ore bune de stropit în 72 h"), String.valueOf(good) });

		out.add(new String[] { Tr.t("Water & Soil", "Apă & Sol") });
		int t = d.dayIndex(s.today);
		double r7 = t >= 0 ? s.sum(d.dRain, t - 6, t) : Double.NaN, r28 = t >= 0 ? s.sum(d.dRain, t - 27, t) : Double.NaN, e7 = 0;
		if (t >= 0) for (int k = Math.max(0, t - 6); k <= t; k++) e7 += nz(Agro.et0(d, k, s.p.lat));
		out.add(new String[] { Tr.t("Rain 7 days / 28 days", "Ploi 7 zile / 28 zile"), s.mm(r7) + " / " + s.mm(r28) });
		out.add(new String[] { Tr.t("Evaporation (ET₀) 7 days", "Evaporare (ET₀) 7 zile"), s.mm(e7) });
		out.add(new String[] { Tr.t("Balance 7 days", "Bilanț 7 zile"), (r7 - e7 >= 0 ? "+" : "−") + s.mm(Math.abs(r7 - e7)) });
		out.add(new String[] { Tr.t("Soil temperature 6 / 18 cm", "Temperatura solului 6 / 18 cm"), s.degU(d.soilT6[cur]) + " / " + s.degU(d.soilT18[cur]) });
		out.add(new String[] { Tr.t("Surface moisture 0–1 cm", "Umiditate suprafață 0–1 cm"), Double.isNaN(d.soilM1[cur]) ? "–" : Math.round(d.soilM1[cur] * 100) + " %" });

		if (s.crop != null && !s.crop.noGdd() && s.p.sow.length() == 10) {
			out.add(new String[] { Tr.t("Season", "Sezon") });
			List<double[]> now = s.days.cum(s.seasonStart, s.today, s.crop.base, s.crop.cap);
			List<double[]> last = s.days.cum(Agro.plus(s.seasonStart, -365), Agro.plus(s.today, -365), s.crop.base, s.crop.cap);
			double gs = now.isEmpty() ? Double.NaN : now.get(now.size() - 1)[1], gl = last.isEmpty() ? Double.NaN : last.get(last.size() - 1)[1];
			out.add(new String[] { Tr.t("GDD since ", "GDD de la ") + s.dayMonth(s.seasonStart), Double.isNaN(gs) ? "–" : Math.round(gs) + " °C·" + Tr.t("days", "zile") });
			out.add(new String[] { Tr.t("Last year on the same date", "Anul trecut la aceeași dată"), Double.isNaN(gl) ? "–" : String.valueOf(Math.round(gl)) });
			double sg = s.stageSum(s.today, gs);
			int st = Agro.stage(s.crop.type, Double.isNaN(sg) ? 0 : sg, s.mat());
			out.add(new String[] { Tr.t("Estimated stage", "Stadiul estimat"), st < 0 ? "–" : Agro.stageNames(s.crop.type)[st] });
		}

		out.add(new String[] { Tr.t("Risks 72 h", "Riscuri 72 h") });
		Object[][] rk = s.risks();
		for (int k = 0; k < 4; k++)
			out.add(new String[] { Tr.t(StatsPage.RISK_EN[k], StatsPage.RISK_RO[k]),
					Math.max(0, (Integer) rk[k][0]) + "% · " + rk[k][1] + (((String) rk[k][2]).length() > 0 ? " · " + rk[k][2] : "") });
		List<Object[]> ev = s.events();
		if (!ev.isEmpty()) {
			out.add(new String[] { Tr.t("Coming up", "Urmează") });
			for (Object[] e : ev) out.add(new String[] { (String) e[2] + " · " + e[3], (String) e[4] });
		}
		return out;
	}

	private String[] hourHead() {
		return new String[] { Tr.t("Hour", "Ora"), Tr.t("Temp.", "Temp."), Tr.t("RH", "UR"), Tr.t("Wind", "Vânt"), Tr.t("Gusts", "Rafale"), "ΔT", Tr.t("Score", "Scor"),
				Tr.t("Rain", "Ploaie"), "mm", Tr.t("Wet leaf", "Frunză udă") };
	}

	private List<String[]> hours() {
		List<String[]> out = new ArrayList<String[]>();
		Farm.Data d = s.d;
		if (s.cur < 0) return out;
		for (int k = s.cur; k < Math.min(d.size(), s.cur + 72); k++)
			out.add(new String[] { s.dayMonth(d.dateOf(k)) + " " + s.clock(k), s.deg(d.temp[k]), Math.round(nz(d.hum[k])) + "%", s.kmh(d.wind[k]), s.kmh(d.gust[k]),
					s.f1(Agro.deltaT(d, k)), String.valueOf(Math.max(0, Agro.score(d, k))), Double.isNaN(d.prob[k]) ? "–" : Math.round(d.prob[k]) + "%", s.f1(nz(d.precip[k])),
					Agro.wet(d, k) ? Tr.t("yes", "da") : "–" });
		return out;
	}

	private String[] dayHead() {
		return new String[] { Tr.t("Date", "Data"), "Max", "Min", Tr.t("Rain", "Ploaie"), "ET₀", "GDD" };
	}

	private List<String[]> dayRows() {
		List<String[]> out = new ArrayList<String[]>();
		Farm.Data d = s.d;
		double base = s.crop != null ? s.crop.base : 10, cap = s.crop != null ? s.crop.cap : 30;
		for (int k = 0; k < d.dDate.length; k++) {
			String date = d.dDate[k];
			if (date == null || date.compareTo(Agro.plus(s.today, 7)) > 0) continue;
			out.add(new String[] { s.dayMonth(date) + (date.compareTo(s.today) > 0 ? " *" : ""), s.deg(d.dMax[k]), s.deg(d.dMin[k]), s.mm(d.dRain[k]), s.f1(Agro.et0(d, k, s.p.lat)),
					s.crop != null && s.crop.noGdd() ? "–" : s.f1(Agro.gdd(d.dMax[k], d.dMin[k], base, cap)) });
		}
		return out;
	}

	private String title() {
		return Tr.t("Statistics · ", "Statistici · ") + s.p.name + (s.crop != null ? " · " + s.crop.name() : "");
	}

	private String info() {
		StringBuilder b = new StringBuilder();
		if (s.p.sow.length() == 10) b.append(Tr.t("sown ", "semănat ")).append(s.longDate(s.p.sow)).append(" · ");
		double ha = s.p.hectares();
		if (!Double.isNaN(ha)) b.append(s.hectares(ha)).append(" · ");
		b.append(String.format(Locale.US, "%.5f, %.5f", s.p.lat, s.p.lon));
		return b.toString();
	}

	private String made() {
		Calendar c = Calendar.getInstance();
		return Tr.t("Made on ", "Făcut pe ") + s.longDate(Farm.date(c, 0)) + String.format(Locale.US, " %02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
				+ Tr.t(" · source Open-Meteo (models; the soil and the risks are estimates) · Meteo Alarm Android", " · sursa Open-Meteo (modele; solul și riscurile sunt estimări) · Meteo Alarm Android");
	}

	// --- CSV ------------------------------------------------------------------------------------

	String csv() {
		StringBuilder b = new StringBuilder("﻿");
		line(b, new String[] { title() });
		line(b, new String[] { info() });
		line(b, new String[] { made() });
		b.append("\r\n");
		for (String[] r : summary()) line(b, r);
		b.append("\r\n");
		line(b, new String[] { Tr.t("Next 72 hours", "Următoarele 72 de ore") });
		line(b, hourHead());
		for (String[] r : hours()) line(b, r);
		b.append("\r\n");
		line(b, new String[] { Tr.t("Days (* = forecast)", "Zile (* = prognoză)") });
		line(b, dayHead());
		for (String[] r : dayRows()) line(b, r);
		return b.toString();
	}

	private static void line(StringBuilder b, String[] r) {
		for (int k = 0; k < r.length; k++) {
			String v = r[k] == null ? "" : r[k];
			if (k > 0) b.append(';');
			if (v.indexOf(';') >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0) v = "\"" + v.replace("\"", "\"\"") + "\"";
			b.append(v);
		}
		b.append("\r\n");
	}

	// --- PDF ------------------------------------------------------------------------------------

	private PdfDocument doc;
	private PdfDocument.Page page;
	private Canvas c;
	private int pageNo;
	private float y;
	private static final int W = 595, H = 842, M = 40;
	/** The size of the page being written (the register's pages are A4 sideways). */
	private int pw = W, ph = H;
	private final Paint t = new Paint(Paint.ANTI_ALIAS_FLAG), b = new Paint(Paint.ANTI_ALIAS_FLAG), l = new Paint(Paint.ANTI_ALIAS_FLAG);

	private void newPage() {
		if (page != null) doc.finishPage(page);
		page = doc.startPage(new PdfDocument.PageInfo.Builder(pw, ph, ++pageNo).create());
		c = page.getCanvas();
		y = M;
		t.setTextSize(7.5f);
		t.setColor(0xFF666666);
		c.drawText(title() + " · " + pageNo, M, ph - 20, t);
		t.setColor(0xFF000000);
	}

	private void room(float h) {
		if (y + h > ph - M) newPage();
	}

	/** TEXT wrapped in WIDTH, with PAINT; returns the lines. */
	private static List<String> wrap(String text, Paint p, float width) {
		List<String> out = new ArrayList<String>();
		for (String para : text.split("\n")) {
			String[] w = para.split(" ");
			StringBuilder line = new StringBuilder();
			for (String x : w) {
				String tryL = line.length() == 0 ? x : line + " " + x;
				if (p.measureText(tryL) > width && line.length() > 0) {
					out.add(line.toString());
					line = new StringBuilder(x);
				} else line = new StringBuilder(tryL);
			}
			out.add(line.toString());
		}
		return out;
	}

	private void para(String s, Paint p, float size, float width, float x) {
		p.setTextSize(size);
		for (String ln : wrap(s, p, width)) {
			room(size * 1.35f);
			c.drawText(ln, x, y + size, p);
			y += size * 1.35f;
		}
	}

	byte[] pdf() throws Exception {
		doc = new PdfDocument();
		pageNo = 0;
		page = null;
		pw = W;
		ph = H;
		t.setColor(0xFF000000);
		b.setColor(0xFF000000);
		b.setTypeface(Fonts.bold());
		l.setColor(0xFF999999);
		l.setStrokeWidth(0.6f);
		newPage();
		para(title(), b, 17, W - 2 * M, M);
		y += 2;
		para(info(), t, 9.5f, W - 2 * M, M);
		para(made(), t, 8, W - 2 * M, M);
		for (String g : gddLines()) para(g, t, 8, W - 2 * M, M);
		// v3.014: the relief of the parcel, in colour, near the top (Fermier 3.0)
		if (PdfTerrain.has(ctx, s.p)) {
			y += 8;
			room(345);
			y += PdfTerrain.draw(ctx, s.p, c, M, y, W - 2 * M, t, b, l);
			t.setColor(0xFF000000);
			b.setColor(0xFF000000);
			l.setStyle(Paint.Style.FILL);
		} else if (s.p != null && s.p.corners != null && s.p.corners.length >= 6) {
			y += 6;
			para(missing(), t, 9.5f, W - 2 * M, M);
		}
		history(); // at the top: what happened to the crops
		y += 8;
		float kw = 250;
		for (String[] r : summary()) {
			if (r.length == 1) {
				y += 6;
				room(30);
				para(r[0].toUpperCase(Locale.getDefault()), b, 10.5f, W - 2 * M, M);
				c.drawLine(M, y, W - M, y, l);
				y += 4;
				continue;
			}
			float y0 = y;
			t.setTextSize(9.5f);
			List<String> a = wrap(r[0], t, r[1].length() == 0 ? W - 2 * M : kw - 8);
			b.setTextSize(9.5f);
			List<String> v = wrap(r[1], b, W - 2 * M - kw);
			int n = Math.max(a.size(), v.size());
			room(n * 13);
			y0 = y;
			for (int k = 0; k < a.size(); k++) c.drawText(a.get(k), M, y0 + 10 + k * 13, t);
			for (int k = 0; k < v.size(); k++) c.drawText(v.get(k), M + kw, y0 + 10 + k * 13, b);
			y = y0 + n * 13 + 2;
		}
		y += 10;
		table(Tr.t("Next 72 hours", "Următoarele 72 de ore"), hourHead(), hours());
		y += 10;
		table(Tr.t("Days (* = forecast)", "Zile (* = prognoză)"), dayHead(), dayRows());
		register(treatments());
		doc.finishPage(page);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		doc.writeTo(out);
		doc.close();
		return out.toByteArray();
	}

	private void table(String title, String[] head, List<String[]> rows) {
		room(50);
		para(title.toUpperCase(Locale.getDefault()), b, 10.5f, W - 2 * M, M);
		y += 2;
		float size = 8;
		t.setTextSize(size);
		b.setTextSize(size);
		float[] w = new float[head.length];
		for (int k = 0; k < head.length; k++) w[k] = b.measureText(head[k]);
		for (String[] r : rows) for (int k = 0; k < r.length && k < w.length; k++) w[k] = Math.max(w[k], t.measureText(r[k]));
		float total = 0;
		for (float x : w) total += x;
		float gap = Math.max(6, (W - 2 * M - total) / Math.max(1, head.length - 1));
		if (total + gap * (head.length - 1) > W - 2 * M) gap = 4;
		head(head, w, gap, size);
		for (String[] r : rows) {
			if (y + size * 1.6f > H - M) {
				newPage();
				head(head, w, gap, size);
			}
			float x = M;
			for (int k = 0; k < r.length && k < w.length; k++) {
				c.drawText(r[k], x, y + size, t);
				x += w[k] + gap;
			}
			y += size * 1.6f;
		}
	}

	private void head(String[] head, float[] w, float gap, float size) {
		float x = M;
		for (int k = 0; k < head.length; k++) {
			c.drawText(head[k], x, y + size, b);
			x += w[k] + gap;
		}
		y += size * 1.5f;
		c.drawLine(M, y, W - M, y, l);
		y += 3;
	}

	// --- What happened on the parcel, year by year (v2.363: only when a crop was lost) ------------

	private void history() {
		if (s.whole == null || s.cst == null) return;
		String only = s.sub >= 0 ? String.valueOf(s.cst.subs.get(s.sub).code) : "";
		List<Crops.Ev> evs = new ArrayList<Crops.Ev>();
		boolean lost = false;
		java.util.Map<String, Crops.Ev> sown = new java.util.HashMap<String, Crops.Ev>();
		for (Crops.Ev e : CropStore.events(ctx, s.whole.id)) {
			if (only.length() > 0 && e.where.length() > 0 && !e.where.equals(only)) continue;
			if (!e.kind.equals(Crops.SOW) && !e.kind.equals(Crops.HARVEST) && !e.kind.equals(Crops.LOST)) continue;
			lost |= e.kind.equals(Crops.LOST);
			// a sowing date corrected writes a second "sown": the last one written stands
			if (e.kind.equals(Crops.SOW)) {
				Crops.Ev old = sown.get(e.where);
				if (old != null && old.get("crop").equals(e.get("crop"))) {
					if (old.at > e.at) continue;
					evs.remove(old);
				}
				sown.put(e.where, e);
			} else if (Crops.ends(e)) sown.remove(e.where);
			evs.add(e);
		}
		if (!lost) return;
		y += 8;
		room(60);
		para(Tr.t("Crops, year by year", "Culturile, pe ani").toUpperCase(Locale.getDefault()), b, 10.5f, pw - 2 * M, M);
		String year = "";
		for (Crops.Ev e : evs) {
			if (year.length() == 0 || !e.date.startsWith(year)) {
				year = e.date.substring(0, 4);
				y += 4;
				room(30);
				para(year, b, 9.5f, pw - 2 * M, M);
			}
			String crop = e.get("crop");
			Agro.Crop c = Agro.crop(crop);
			StringBuilder line = new StringBuilder(date(e.date)).append(" · ");
			line.append(c != null ? c.name() : crop);
			if (e.get("variety").length() > 0) line.append(" (").append(e.get("variety")).append(")");
			if (e.where.length() > 0) line.append(" · ").append(Crops.code(s.whole.name, e.where.charAt(0), true));
			if (e.kind.equals(Crops.SOW)) line.append(" · ").append(Tr.t("sown", "semănat"));
			else if (e.kind.equals(Crops.HARVEST)) {
				line.append(" · ").append(Tr.t("harvested", "recoltat"));
				if (!Double.isNaN(e.num("tha"))) line.append(" · ").append(Crops.num(e.num("tha")).replace('.', Tr.dot())).append(" t/ha");
			} else {
				double pct = e.num("pct");
				line.append(" · ").append(Tr.t("CROP LOST", "CULTURĂ PIERDUTĂ")).append(" · ").append(pct >= 100 ? Tr.t("all", "tot") : Crops.num(pct).replace('.', Tr.dot()) + "%")
						.append(" · ").append(Crops.causeName(e.get("cause")));
				if (!Double.isNaN(e.num("ha"))) line.append(" · ").append(Crops.num(e.num("ha")).replace('.', Tr.dot())).append(" ha");
			}
			if (e.get("note").length() > 0) line.append(" · ").append(e.get("note"));
			para(line.toString(), e.kind.equals(Crops.LOST) ? b : t, 9, pw - 2 * M, M);
		}
	}

	// --- The treatment register (v2.357) ---------------------------------------------------------

	/** The degree-days since sowing of every subparcel with a crop, a line each. */
	private List<String> gddLines() {
		List<String> out = new ArrayList<String>();
		if (s.cst == null || s.days == null) return out;
		for (int k = 0; k < s.cst.subs.size(); k++) {
			if (s.sub >= 0 && k != s.sub) continue;
			Parcels.Parcel q = CropStore.asParcel(s.whole, s.cst, k);
			Agro.Crop crop = q.crop();
			String start = Parcels.seasonStart(q, s.today);
			if (crop == null || crop.noGdd() || start.length() == 0) continue;
			double g = Crops.sum(crop, start, s.today, s.days);
			String who = s.cst.split() ? q.subCode + " · " + crop.name() : crop.name();
			out.add(who + ": " + Tr.t("GDD since ", "GDD de la ") + s.longDate(start) + " " + (Double.isNaN(g) ? "—" : Math.round(g) + " °C·" + Tr.t("days", "zile")));
		}
		return out;
	}

	/**
	 * Every treatment recorded on the parcel (or on the subparcel shown, with those on the whole parcel), the oldest first:
	 * date and time, subparcel, type, product, dose, pre-harvest interval, the weather kept with it. A missing field is "—".
	 */
	private List<String[]> treatments() {
		List<String[]> out = new ArrayList<String[]>();
		if (s.whole == null || s.cst == null) return out;
		String only = s.sub >= 0 ? String.valueOf(s.cst.subs.get(s.sub).code) : "";
		for (Crops.Ev e : CropStore.events(ctx, s.whole.id)) {
			if (!e.kind.equals(Crops.TREAT)) continue;
			if (only.length() > 0 && e.where.length() > 0 && !e.where.equals(only)) continue;
			String when = date(e.date) + (e.time.length() > 0 ? " " + e.time : "");
			String where = e.where.length() > 0 ? Crops.code(s.whole.name, e.where.charAt(0), true) : Tr.t("whole", "toată");
			String product = e.get("product").length() > 0 ? e.get("product") : "—";
			if (e.get("subst").length() > 0) product += " (" + e.get("subst") + ")";
			String dose = Double.isNaN(e.num("dose")) ? "—" : (Crops.num(e.num("dose")).replace('.', Tr.dot()) + " " + e.get("unit")).trim();
			String phi = Double.isNaN(e.num("phi")) ? "—" : String.valueOf(Math.round(e.num("phi")));
			out.add(new String[] { when, where, type(e.get("type")), product, dose, phi, weather(e) });
		}
		return out;
	}

	private static String date(String iso) {
		if (iso.length() != 10) return "—";
		return iso.substring(8) + "." + iso.substring(5, 7) + "." + iso.substring(0, 4);
	}

	private static String type(String key) {
		if (key.equals("fungicide")) return Tr.t("Fungicide", "Fungicid");
		if (key.equals("insecticide")) return Tr.t("Insecticide", "Insecticid");
		if (key.equals("herbicide")) return Tr.t("Herbicide", "Erbicid");
		if (key.equals("foliar")) return Tr.t("Foliar", "Foliar");
		return "—";
	}

	/** The numbers kept with the treatment (v2.347); an older one has only its verdict; else "—". */
	private String weather(Crops.Ev e) {
		StringBuilder b = new StringBuilder();
		if (!Double.isNaN(e.num("wT"))) add(b, "T " + s.deg(e.num("wT")));
		if (!Double.isNaN(e.num("wW"))) add(b, Tr.t("wind ", "vânt ") + s.kmh(e.num("wW")));
		if (!Double.isNaN(e.num("wH"))) add(b, Tr.t("RH", "UR") + " " + Math.round(e.num("wH")) + "%");
		if (!Double.isNaN(e.num("wD"))) add(b, "ΔT " + s.f1(e.num("wD")));
		if (b.length() > 0) return b.toString();
		return e.get("wx").length() > 0 ? e.get("wx") : "—";
	}

	private static void add(StringBuilder b, String part) {
		if (b.length() > 0) b.append(" · ");
		b.append(part);
	}

	/** TEXT, cut with "…" when wider than WIDTH. */
	private static String cut(String text, Paint p, float width) {
		if (p.measureText(text) <= width) return text;
		int n = p.breakText(text, true, Math.max(0, width - p.measureText("…")), null);
		return text.substring(0, n).trim() + "…";
	}

	/** The register on pages of its own, A4 sideways; nothing when there is no treatment. */
	private void register(List<String[]> rows) {
		if (rows.isEmpty()) return;
		pw = H;
		ph = W;
		newPage();
		String[] head = { Tr.t("Date and time", "Data și ora"), Tr.t("Subparcel", "Subparcelă"), Tr.t("Type", "Tip"), Tr.t("Product", "Produs"),
				Tr.t("Dose", "Doză"), Tr.t("PHI (days)", "PHI (zile)"), Tr.t("Weather at application", "Meteo la aplicare") };
		float size = 8, gap = 10, width = pw - 2 * M;
		t.setTextSize(size);
		b.setTextSize(size);
		// every column as wide as its longest text; the product gets what is left
		float[] w = new float[head.length];
		float others = gap * (head.length - 1);
		for (int k = 0; k < head.length; k++) {
			if (k == 3) continue;
			w[k] = b.measureText(head[k]);
			for (String[] r : rows) w[k] = Math.max(w[k], t.measureText(r[k]));
			w[k] = Math.min(w[k], k == 6 ? 220 : 90);
			others += w[k];
		}
		w[3] = width - others;
		registerTop(head, w, gap, size);
		for (String[] r : rows) {
			if (y + size * 1.9f > ph - M) {
				newPage();
				registerTop(head, w, gap, size);
			}
			t.setTextSize(size);
			float x = M;
			for (int k = 0; k < r.length; k++) {
				c.drawText(cut(r[k], t, w[k]), x, y + size, t);
				x += w[k] + gap;
			}
			y += size * 1.6f;
			c.drawLine(M, y, pw - M, y, l);
			y += size * 0.3f;
		}
	}

	/** On each of the register's pages: its name, the parcel, the columns' names. */
	private void registerTop(String[] head, float[] w, float gap, float size) {
		para(Tr.t("Treatment register", "Registru tratamente").toUpperCase(Locale.getDefault()), b, 10.5f, pw - 2 * M, M);
		para(info(), t, 8, pw - 2 * M, M);
		y += 6;
		b.setTextSize(size);
		float x = M;
		for (int k = 0; k < head.length; k++) {
			c.drawText(cut(head[k], b, w[k]), x, y + size, b);
			x += w[k] + gap;
		}
		y += size * 1.5f;
		c.drawLine(M, y, pw - M, y, l);
		y += 3;
	}

	private static double nz(double v) {
		return Double.isNaN(v) ? 0 : v;
	}
}
