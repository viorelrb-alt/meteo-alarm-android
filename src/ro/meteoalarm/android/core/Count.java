package ro.meteoalarm.android.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v3.040 (Fermier 3.0, faza 4): the field count of a crop before the harvest: samples counted on a length of row, turned
 * into units per m² by the space between rows, and the yield worked out from them. One count is one fact of the parcel's
 * log (Crops.COUNT); it holds all its samples. Plain Java (no Android).
 */
public final class Count {
	/** Fewer samples than this give no yield for the parcel. */
	public static final int MIN = 5;

	/** What is counted. */
	public static final String EAR = "ear", PANICLE = "panicle", COB = "cob", HEAD = "head", POD = "pod";
	/** What a farmer may choose for a crop with a name of their own. */
	public static final String[] UNITS = { EAR, COB, HEAD, POD };

	/** One sample: N counted (the plants, for pods) on LEN metres of row; A and B: see grains(). */
	public static final class Sample {
		public double n, len, a, b = Double.NaN;

		public Sample(double n, double len, double a, double b) {
			this.n = n;
			this.len = len;
			this.a = a;
			this.b = b;
		}
	}

	public String crop = "", sow = "", unit = "";
	public int type = -1;
	/** Between rows (cm), the mass of 1000 grains (g) with OWN: written by the farmer; losses (kg/ha), moisture of the grains weighed (%), area (ha). */
	public double row = Double.NaN, mass = Double.NaN, loss = Double.NaN, moist = Double.NaN, ha = Double.NaN;
	public boolean own;
	public final List<Sample> list = new ArrayList<Sample>();

	/** What is counted at crop KEY, "" when the method does not fit it (or the farmer named it: see fits()). */
	public static String unitOf(String key) {
		if (key.equals("wheat") || key.equals("barley") || key.equals("triticale")) return EAR;
		if (key.equals("oats")) return PANICLE;
		if (key.equals("maize")) return COB;
		if (key.equals("sunflower")) return HEAD;
		if (key.equals("rapeseed") || key.equals("soy")) return POD;
		return "";
	}

	/** True when S has a crop whose yield can be counted; not potato, beet, vegetables, vines, orchard, alfalfa. */
	public static boolean fits(Crops.Sub s) {
		if (s.crop.length() == 0) return false;
		if (Agro.crop(s.crop) != null) return unitOf(s.crop).length() > 0;
		return s.ctype != Agro.VEG && s.ctype != Agro.TREES && s.ctype != Agro.FORAGE;
	}

	/** The crop has a name written by the farmer: they choose what is counted and write the mass. */
	public boolean named() {
		return Agro.crop(crop) == null;
	}

	/** The guide mass of 1000 grains (g), NaN none. The sources are in guideSource(). */
	public static double guide(String key) {
		if (key.equals("wheat")) return 43;
		if (key.equals("triticale")) return 47;
		if (key.equals("barley")) return 46;
		if (key.equals("oats")) return 42;
		if (key.equals("maize")) return 280;
		if (key.equals("rapeseed")) return 5;
		if (key.equals("soy")) return 150;
		if (key.equals("sunflower")) return 60;
		return Double.NaN;
	}

	/** Where the guide mass comes from: "42–45 g (INCDA Fundulea)". */
	public static String guideSource(String key) {
		if (key.equals("wheat")) return "42–45 g (INCDA Fundulea)";
		if (key.equals("triticale")) return "46–48 g (INCDA Fundulea)";
		if (key.equals("barley")) return "46 g (AHDB)";
		if (key.equals("oats")) return "41–43 g (James Hutton Institute)";
		if (key.equals("maize")) return "280 g (Purdue University)";
		if (key.equals("rapeseed")) return "5 g (AHDB)";
		if (key.equals("soy")) return "150 g (Ohio State University)";
		if (key.equals("sunflower")) return "32–98 g (USAMV, IBN, Kulturpflanzenjournal)";
		return "";
	}

	/** The moisture (%) at which the yield of crop KEY is reckoned (Eurostat), NaN: a crop named by the farmer. */
	public static double standard(String key) {
		if (key.equals("rapeseed") || key.equals("sunflower")) return 9;
		return unitOf(key).length() > 0 ? 14 : Double.NaN;
	}

	/** The metres of row proposed for one sample. */
	public double length() {
		return unit.equals(COB) || unit.equals(HEAD) ? 10 : 1;
	}

	/** The mass used: the farmer's, else the guide. */
	public double mass() {
		return own ? mass : guide(crop);
	}

	/** The moisture (%) the yield is at; NaN: not known (the farmer weighed the grains and did not write it). */
	public double base() {
		if (!own) return standard(crop);
		if (Double.isNaN(moist)) return Double.NaN;
		double s = standard(crop);
		return Double.isNaN(s) ? moist : s;
	}

	/** Units on a square metre: ears, panicles, cobs, heads, pods. */
	public double perM2(Sample s) {
		double u = s.n / (s.len * row / 100);
		return unit.equals(POD) ? u * s.a : u;
	}

	/** Grains in one unit: cob: rows × grains on a row; pod: B; the others: A. */
	public double grains(Sample s) {
		return unit.equals(COB) ? s.a * s.b : unit.equals(POD) ? s.b : s.a;
	}

	/** t/ha of a sample: units per m² × grains × mass of 1000 grains / 100000, at base(), less the losses. */
	public double tha(Sample s) {
		double t = perM2(s) * grains(s) * mass() / 100000;
		if (own && !Double.isNaN(moist)) t = at(t, moist, base());
		return Math.max(0, t - (Double.isNaN(loss) ? 0 : loss / 1000));
	}

	/** T tonnes at moisture FROM (%) reckoned at moisture TO. */
	public static double at(double t, double from, double to) {
		return t * (100 - from) / (100 - to);
	}

	/** The estimate (t/ha): the mean of the samples; NaN: fewer than MIN, or something is missing. */
	public double mean() {
		if (list.size() < MIN) return Double.NaN;
		double t = 0;
		for (Sample s : list) t += tha(s);
		return t / list.size();
	}

	/** The lowest and the highest sample. */
	public double[] ends() {
		double a = Double.POSITIVE_INFINITY, b = Double.NEGATIVE_INFINITY;
		for (Sample s : list) {
			a = Math.min(a, tha(s));
			b = Math.max(b, tha(s));
		}
		return new double[] { a, b };
	}

	// --- In the log -----------------------------------------------------------------------------------

	/** The count kept in fact E. */
	public static Count of(Crops.Ev e) {
		Count c = new Count();
		c.crop = e.get("crop");
		c.sow = e.get("sow");
		double t = e.num("type");
		c.type = Double.isNaN(t) ? -1 : (int) t;
		c.unit = e.get("unit");
		c.row = e.num("row");
		c.own = e.get("own").equals("1");
		if (c.own) c.mass = e.num("mass");
		c.loss = e.num("loss");
		c.moist = e.num("moist");
		c.ha = e.num("ha");
		for (String s : e.get("smp").split(";")) {
			String[] v = s.split(":");
			if (v.length < 3) continue;
			try {
				c.list.add(new Sample(Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2]), v.length > 3 ? Double.parseDouble(v[3]) : Double.NaN));
			} catch (NumberFormatException x) {
				// a broken sample is left out
			}
		}
		return c;
	}

	/** Writes the count into E, with the yield worked out now (for the journal and the export). */
	public void into(Crops.Ev e) {
		e.f.clear();
		e.put("crop", crop).put("type", String.valueOf(type)).put("sow", sow).put("unit", unit).put("row", exact(row));
		StringBuilder b = new StringBuilder();
		for (Sample s : list) {
			if (b.length() > 0) b.append(';');
			b.append(exact(s.n)).append(':').append(exact(s.len)).append(':').append(exact(s.a));
			if (!Double.isNaN(s.b)) b.append(':').append(exact(s.b));
		}
		e.put("smp", b.toString()).put("cnt", String.valueOf(list.size()));
		e.put("mass", exact(mass()));
		if (own) e.put("own", "1").put("moist", exact(moist));
		e.put("loss", exact(loss)).put("tha", mean());
		if (!Double.isNaN(ha)) {
			e.put("t", Double.isNaN(mean()) ? Double.NaN : Math.round(mean() * ha * 10) / 10.0);
			e.put("ha", Math.round(ha * 100) / 100.0);
		}
	}

	private static String exact(double v) {
		return Double.isNaN(v) ? "" : v == Math.rint(v) && Math.abs(v) < 1e9 ? String.valueOf((long) v) : String.valueOf(v);
	}

	/** A count with no sample yet (only its mass or losses written): it is not shown as a record. */
	public static boolean blank(Crops.Ev e) {
		return e.kind.equals(Crops.COUNT) && !(e.num("cnt") > 0);
	}

	/**
	 * The last count of crop CROP, sown on SOW ("" unknown), on piece WHERE ("" the whole parcel): the present crop's with
	 * HARVEST "", else of the season harvested that day; null none. A sowing date corrected after the count does not lose it.
	 */
	public static Crops.Ev find(List<Crops.Ev> evs, String where, String crop, String sow, String harvest) {
		Crops.Ev r = null;
		boolean closed = false;
		for (Crops.Ev e : evs) {
			if (!e.where.equals(where)) continue;
			if (Crops.ends(e) && !closed) {
				if (harvest.length() > 0 && e.date.equals(harvest) && e.get("crop").equals(crop)) closed = true;
				else r = null;
			}
			if (!e.kind.equals(Crops.COUNT) || !e.get("crop").equals(crop)) continue;
			if (sow.length() == 10 && e.get("sow").equals(sow)) r = e;
			else if (!closed && (sow.length() != 10 || e.date.compareTo(sow) >= 0)) r = e;
		}
		return r;
	}

	/** The space between rows (cm) written at the sowing of this crop, NaN none. */
	public static double sownRow(List<Crops.Ev> evs, String where, String crop, String sow) {
		double r = Double.NaN;
		for (Crops.Ev e : evs)
			if (e.kind.equals(Crops.SOW) && (e.where.equals(where) || e.where.length() == 0) && e.get("crop").equals(crop) && e.date.equals(sow) && e.num("row") > 0) r = e.num("row");
		return r;
	}

	// --- In words --------------------------------------------------------------------------------------

	/** A number with at most D decimals and the language's decimal sign. */
	public static String n(double v, int d) {
		String x = String.format(Locale.ROOT, "%." + d + "f", v);
		if (x.indexOf('.') >= 0) x = x.replaceAll("0+$", "").replaceAll("\\.$", "");
		return x.replace('.', Tr.dot());
	}

	/** The same, always with one decimal: a yield. */
	public static String t(double v) {
		return String.format(Locale.ROOT, "%.1f", v).replace('.', Tr.dot());
	}

	public static String unitName(String u) {
		if (u.equals(COB)) return Tr.t("Cobs", "Știuleți");
		if (u.equals(HEAD)) return Tr.t("Flower heads", "Capitule");
		if (u.equals(POD)) return Tr.t("Pods", "Păstăi");
		return u.equals(PANICLE) ? Tr.t("Panicles", "Panicule") : Tr.t("Ears", "Spice");
	}

	/** "496 ears/m²". */
	public String density(Sample s) {
		String f = unit.equals(COB) ? Tr.t("%n cobs/m²", "%n știuleți/m²") : unit.equals(HEAD) ? Tr.t("%n heads/m²", "%n capitule/m²")
				: unit.equals(POD) ? Tr.t("%n pods/m²", "%n păstăi/m²") : unit.equals(PANICLE) ? Tr.t("%n panicles/m²", "%n panicule/m²") : Tr.t("%n ears/m²", "%n spice/m²");
		double v = perM2(s);
		return f.replace("%n", n(v, v >= 50 ? 0 : 1));
	}

	/** "Wheat · 5 samples · 7.1 t/ha" / "Wheat · 3 of 5 samples" of the count in E. */
	public static String line(Crops.Ev e) {
		Agro.Crop c = Agro.crop(e.get("crop"));
		int k = (int) e.num("cnt");
		String s = c != null ? c.name() : e.get("crop");
		s += " · " + (k < MIN ? some(k) : Tr.t("%n samples", "%n probe").replace("%n", "" + k));
		return Double.isNaN(e.num("tha")) ? s : s + " · " + t(e.num("tha")) + " t/ha";
	}

	/** "3 of 5 samples". */
	public static String some(int k) {
		return Tr.t("%n of 5 samples", "%n din 5 probe").replace("%n", "" + k);
	}

	/** The estimate beside the harvest: what the screen may say about the two. */
	public static final class Versus {
		/** The estimate and the harvest (t/ha); their difference, NaN when they are not at the same known moisture. */
		public double est, got, diff = Double.NaN;
		/** The moisture both are at, NaN not known. */
		public double base = Double.NaN;
		/** The harvest as written, when it had to be reckoned at BASE (NaN: it is the one written), and its moisture. */
		public double raw = Double.NaN, rawMoist = Double.NaN;
	}

	/** The count of season S and its harvest; null: no count, no estimate, no yield, or a crop lost whole. */
	public static Versus versus(Crops.Season s, List<Crops.Ev> evs) {
		Crops.Ev e = s.lost || Double.isNaN(s.tha) ? null : find(evs, s.where, s.crop, s.sow, s.harvest);
		if (e == null || Double.isNaN(of(e).mean())) return null;
		Count c = of(e);
		Versus v = new Versus();
		v.est = c.mean();
		v.got = s.tha;
		double b = c.base();
		if (Double.isNaN(b) || Double.isNaN(s.moist)) return v;
		v.base = b;
		if (Math.abs(s.moist - b) > 0.01) {
			v.raw = s.tha;
			v.rawMoist = s.moist;
			v.got = at(s.tha, s.moist, b);
		}
		// the two as shown, so that the difference is the one the farmer works out from them
		v.diff = Math.round(v.got * 10) / 10.0 - Math.round(v.est * 10) / 10.0;
		return v;
	}

	/** "−0.3 t/ha (−4 %)". */
	public static String difference(Versus v) {
		String sg = v.diff > 0.049 ? "+" : v.diff < -0.049 ? "−" : "";
		return sg + t(Math.abs(v.diff)) + " t/ha" + (v.est > 0 ? " (" + sg + Math.round(Math.abs(v.diff) / v.est * 100) + "\u00a0%)" : "");
	}
}
