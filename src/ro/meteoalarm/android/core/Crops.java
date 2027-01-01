package ro.meteoalarm.android.core;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * v2.280 (Viorel 01.12, phase 1 of the crops' history): a parcel's current crop on each of its
 * subparcels, the split lines, and the parcel's log of facts (sown, phase seen, irrigation,
 * measurement, treatment, note, harvest). Plain Java (no Android), so the PC preview and the tests
 * can use it; CropStore keeps it in the app's files.
 */
public final class Crops {
	private Crops() {
	}

	// --- A subparcel's crop ----------------------------------------------------------------------

	public static final class Sub {
		/** 'A', 'B'... ('A' alone: the whole parcel). */
		public char code = 'A';
		/** The crop (a key of Agro.CROPS or the farmer's own name), its type, the variety, the sowing date ("" none). */
		public String crop = "", variety = "", sow = "";
		public int ctype = -1;
		/** The harvest date set by hand ("" = from the degree-days), the phase seen (-1 none) and when. */
		public String harvestSet = "";
		public int seen = -1;
		public String seenOn = "";
		/** The share of the parcel in percent set by hand (NaN = from the corners). */
		public double pct = Double.NaN;
		/** "Have you harvested?": not asked again before this date ("" never asked). */
		public String askAfter = "";
		/** The variety's maturity: 0 early, 1 mid (the default), 2 late. */
		public int mat = 1;
		/** v3.021: the crop planned after this one ("" none) and its type. */
		public String next = "";
		public int nextType = -1;

		public Agro.Crop crop() {
			if (crop.length() == 0) return null;
			Agro.Crop c = Agro.crop(crop);
			return c != null ? c : Agro.own(crop, ctype);
		}

		public int type() {
			Agro.Crop c = crop();
			return c != null ? c.type : ctype;
		}

		public Sub copy() {
			Sub s = new Sub();
			s.code = code;
			s.crop = crop;
			s.variety = variety;
			s.sow = sow;
			s.ctype = ctype;
			s.harvestSet = harvestSet;
			s.seen = seen;
			s.seenOn = seenOn;
			s.pct = pct;
			s.askAfter = askAfter;
			s.mat = mat;
			s.next = next;
			s.nextType = nextType;
			return s;
		}
	}

	/** A parcel's state: the split lines (each lat1, lon1, lat2, lon2), the subparcels, the declared area. */
	public static final class State {
		public final List<double[]> cuts = new ArrayList<double[]>();
		public final List<Sub> subs = new ArrayList<Sub>();
		/**
		 * v3.021: each subparcel's own outline (lat, lon pairs), in the subparcels' order; empty when
		 * the parcel is split by lines. The share of each is in its pct, so the parts may leave ground
		 * free (one deleted).
		 */
		public final List<double[]> polys = new ArrayList<double[]>();
		/** v3.021: the GPS error (metres) of the points taken with the phone, by gpsKey(). */
		public final Map<String, Double> gps = new LinkedHashMap<String, Double>();
		/** The area declared by the farmer (ha), NaN: the one inside the corners. */
		public double declared = Double.NaN;

		public State() {
			subs.add(new Sub());
		}

		public boolean split() {
			return subs.size() > 1;
		}

		public Sub sub(char code) {
			for (Sub s : subs) if (s.code == code) return s;
			return null;
		}

		public State copy() {
			State o = new State();
			o.subs.clear();
			for (Sub s : subs) o.subs.add(s.copy());
			for (double[] c : cuts) o.cuts.add(c.clone());
			for (double[] c : polys) o.polys.add(c.clone());
			o.gps.putAll(gps);
			o.declared = declared;
			return o;
		}

		/** The state as lines of text: "area\t4.0", "cut\tlat1,lon1,lat2,lon2", "sub\tA\tcrop\ttype\tvariety\tsow\tharvest\tseen\tseenOn\tpct\taskAfter[\tmat]" (mat only when not 1). */
		public String text() {
			StringBuilder b = new StringBuilder("v\t1\n");
			if (!Double.isNaN(declared)) b.append("area\t").append(declared).append('\n');
			for (double[] c : cuts) b.append("cut\t").append(c[0]).append(',').append(c[1]).append(',').append(c[2]).append(',').append(c[3]).append('\n');
			for (Sub s : subs) {
				b.append("sub\t").append(s.code).append('\t').append(clean(s.crop)).append('\t').append(s.ctype).append('\t').append(clean(s.variety)).append('\t')
						.append(s.sow).append('\t').append(s.harvestSet).append('\t').append(s.seen).append('\t').append(s.seenOn).append('\t')
						.append(Double.isNaN(s.pct) ? "" : String.valueOf(s.pct)).append('\t').append(s.askAfter);
				if (s.mat != 1) b.append('\t').append(s.mat);
				b.append('\n');
			}
			for (int k = 0; k < subs.size() && polys.size() == subs.size(); k++) {
				b.append("poly\t").append(subs.get(k).code).append('\t');
				double[] q = polys.get(k);
				for (int i = 0; i + 1 < q.length; i += 2) b.append(i > 0 ? ";" : "").append(q[i]).append(',').append(q[i + 1]);
				b.append('\n');
			}
			for (Sub s : subs) if (s.next.length() > 0) b.append("next\t").append(s.code).append('\t').append(clean(s.next)).append('\t').append(s.nextType).append('\n');
			for (Map.Entry<String, Double> e : gps.entrySet()) b.append("gps\t").append(e.getKey()).append('\t').append(e.getValue()).append('\n');
			return b.toString();
		}

		public static State of(String text) {
			State st = new State();
			if (text == null || text.length() == 0) return st;
			st.subs.clear();
			for (String l : text.split("\n")) {
				String[] p = l.split("\t", -1);
				try {
					if (p[0].equals("area") && p.length > 1) st.declared = Double.parseDouble(p[1]);
					else if (p[0].equals("cut") && p.length > 1) {
						String[] v = p[1].split(",");
						if (v.length == 4 && st.cuts.size() < 2)
							st.cuts.add(new double[] { Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2]), Double.parseDouble(v[3]) });
					} else if (p[0].equals("poly") && p.length > 2) {
						String[] v = p[2].split(";");
						double[] q = new double[2 * v.length];
						for (int i = 0; i < v.length; i++) {
							String[] ll = v[i].split(",");
							q[2 * i] = Double.parseDouble(ll[0]);
							q[2 * i + 1] = Double.parseDouble(ll[1]);
						}
						if (q.length >= 6) st.polys.add(q);
					} else if (p[0].equals("next") && p.length > 3) {
						Sub u = st.sub(p[1].charAt(0));
						if (u != null) {
							u.next = p[2];
							u.nextType = parseInt(p[3], -1);
						}
					} else if (p[0].equals("gps") && p.length > 2) st.gps.put(p[1], Double.parseDouble(p[2]));
					else if (p[0].equals("sub") && p.length > 6 && st.subs.size() < MAX_PARTS) {
						Sub s = new Sub();
						s.code = p[1].length() > 0 ? p[1].charAt(0) : (char) ('A' + st.subs.size());
						s.crop = p[2];
						s.ctype = parseInt(p[3], -1);
						s.variety = p[4];
						s.sow = p[5].length() == 10 ? p[5] : "";
						s.harvestSet = p[6].length() == 10 ? p[6] : "";
						if (p.length > 8) {
							s.seen = parseInt(p[7], -1);
							s.seenOn = p[8];
						}
						if (p.length > 9 && p[9].length() > 0) s.pct = Double.parseDouble(p[9]);
						if (p.length > 10) s.askAfter = p[10];
						if (p.length > 11) s.mat = parseInt(p[11], 1);
						st.subs.add(s);
					}
				} catch (Exception e) {
					// a broken line is left out
				}
			}
			if (st.subs.isEmpty()) st.subs.add(new Sub());
			if (st.polys.size() != st.subs.size()) st.polys.clear();
			return st;
		}
	}

	private static int parseInt(String s, int def) {
		try {
			return Integer.parseInt(s.trim());
		} catch (Exception e) {
			return def;
		}
	}

	static String clean(String s) {
		return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('|', '/');
	}

	// --- The log of facts --------------------------------------------------------------------------

	/** The kinds of facts. */
	public static final String CREATED = "created", SPLIT = "split", MERGE = "merge", SOW = "sow", PHASE = "phase", IRRIG = "irrig", MEAS = "meas",
			TREAT = "treat", NOTE = "note", HARVEST = "harvest", CROP = "crop", LOST = "lost",
			OBS = "obs", COUNT = "count";

	// --- v3.030 (Fermier 3.0, faza 3): what the full journal adds ----------------------------------

	/** The crop's density is in germinable seeds per m² (the small grains) or plants per ha (maize, sunflower); "" not asked. */
	public static String densityUnit(String crop) {
		if (crop.equals("maize") || crop.equals("sunflower")) return "plants";
		if (crop.equals("wheat") || crop.equals("barley") || crop.equals("triticale") || crop.equals("oats")) return "seeds";
		return "";
	}

	public static String densityUnitName(String unit) {
		return unit.equals("plants") ? Tr.t("plants/ha", "plante/ha") : Tr.t("seeds/m²", "boabe/m²");
	}

	/** The observations: weeds, diseases, pests, plants per m². */
	public static final String[] SEEN = { "weeds", "disease", "pest", "plants" };

	public static String seenName(String key) {
		if (key.equals("weeds")) return Tr.t("Weeds", "Buruieni");
		if (key.equals("disease")) return Tr.t("Diseases", "Boli");
		if (key.equals("pest")) return Tr.t("Pests", "Dăunători");
		return Tr.t("Plants per m²", "Plante pe m²");
	}

	public static final String[] AMOUNTS = { "low", "mid", "high" };

	public static String amountName(String key) {
		if (key.equals("low")) return Tr.t("Little", "Puțin");
		if (key.equals("high")) return Tr.t("A lot", "Mult");
		return Tr.t("Medium", "Mediu");
	}

	/** "when" of a plant count: at emergence or after the winter. */
	public static String countName(String key) {
		return key.equals("winter") ? Tr.t("After winter", "După iarnă") : Tr.t("At emergence", "La răsărire");
	}

	private static String dec(String v) {
		return Tr.lang().equals("en") || Tr.lang().equals("us") ? v : v.replace('.', ',');
	}

	/** An observation in one line: "Diseases · yellow rust · medium" / "Plants per m²: 412 · after winter". */
	public static String seenText(Ev e) {
		String what = e.get("what");
		StringBuilder b = new StringBuilder(seenName(what));
		if (what.equals("plants")) {
			b.append(": ").append(dec(e.get("plants")));
			if (e.get("when").length() > 0) b.append(" · ").append(countName(e.get("when")).toLowerCase(java.util.Locale.ROOT));
		} else {
			if (e.get("name").length() > 0) b.append(" · ").append(e.get("name"));
			if (e.get("amount").length() > 0) b.append(" · ").append(amountName(e.get("amount")).toLowerCase(java.util.Locale.ROOT));
		}
		if (e.get("note").length() > 0) b.append(" · ").append(e.get("note"));
		return b.toString();
	}

	/** A measurement in one line: "rain 12.4 mm · min 3° · max 12° · soil 24% · hail" (only what was written). */
	public static String measText(Ev e) {
		StringBuilder b = new StringBuilder();
		meas(b, Tr.t("rain ", "ploaie "), e.num("rain"), " mm");
		meas(b, "min ", e.num("min"), "°");
		meas(b, "max ", e.num("max"), "°");
		meas(b, Tr.t("soil ", "sol "), e.num("soil"), "%");
		String sn = e.get("seen");
		String[] keys = { "frost", "hail", "ice", "pool" }, nm = { Tr.t("hoarfrost", "brumă"), Tr.t("hail", "grindină"), Tr.t("glaze ice", "polei"), Tr.t("pooling", "băltire") };
		for (int j = 0; j < 4; j++) if (sn.contains(keys[j])) b.append(b.length() > 0 ? " · " : "").append(nm[j]);
		return b.toString();
	}

	private static void meas(StringBuilder b, String what, double v, String unit) {
		if (!Double.isNaN(v)) b.append(b.length() > 0 ? " · " : "").append((what + dec(num(v)) + unit).replace(' ', '\u00a0')); // a value stays whole on its line
	}

	/** The density, row spacing and fertiliser written at sowing ("" none), each after " · ". */
	public static String sowExtra(Ev e) {
		StringBuilder b = new StringBuilder();
		if (e.get("dens").length() > 0) b.append(" · ").append(dec(e.get("dens"))).append(' ').append(densityUnitName(e.get("dunit")));
		if (e.get("row").length() > 0) b.append(" · ").append(Tr.t("rows %s cm", "rânduri %s cm").replace("%s", dec(e.get("row"))));
		if (e.get("fert").length() > 0 || e.get("fertkg").length() > 0) {
			b.append(" · ").append(e.get("fert").length() > 0 ? e.get("fert") : Tr.t("fertiliser", "îngrășământ"));
			if (e.get("fertkg").length() > 0) b.append(' ').append(dec(e.get("fertkg"))).append(" kg/ha");
		}
		return b.toString();
	}

	/** The grain moisture and the losses written at harvest ("" none), each after " · ". */
	public static String harvestExtra(Ev e) {
		StringBuilder b = new StringBuilder();
		if (e.get("moist").length() > 0) b.append(" · ").append(Tr.t("moisture %s %", "umiditate %s %").replace("%s", dec(e.get("moist"))));
		if (e.get("loss").length() > 0) b.append(" · ").append(Tr.t("losses %s kg/ha", "pierderi %s kg/ha").replace("%s", dec(e.get("loss"))));
		return b.toString();
	}

	/** v2.363: why a crop was lost (the keys kept in the log). */
	public static final String[] CAUSES = { "drought", "frost", "hail", "water", "pest", "other" };

	public static String causeName(String key) {
		if (key.equals("drought")) return Tr.t("drought", "secetă");
		if (key.equals("frost")) return Tr.t("frost", "îngheț");
		if (key.equals("hail")) return Tr.t("hail", "grindină");
		if (key.equals("water")) return Tr.t("waterlogging", "băltire");
		if (key.equals("pest")) return Tr.t("disease or pests", "boală sau dăunători");
		return Tr.t("other cause", "altă cauză");
	}

	/** One fact: its date ("yyyy-MM-dd") and time ("HH:mm" or ""), kind, where ("" the whole parcel, else 'A'..'D'), its fields. */
	public static final class Ev {
		public String date = "", time = "", kind = "", where = "";
		public final Map<String, String> f = new LinkedHashMap<String, String>();
		/** When it was written (ms), its id in the log. */
		public long at;

		public String get(String k) {
			String v = f.get(k);
			return v == null ? "" : v;
		}

		public double num(String k) {
			try {
				return Double.parseDouble(get(k).replace(',', '.'));
			} catch (Exception e) {
				return Double.NaN;
			}
		}

		public Ev put(String k, String v) {
			if (v != null && v.length() > 0) f.put(k, clean(v).replace('=', '-'));
			return this;
		}

		public Ev put(String k, double v) {
			if (!Double.isNaN(v)) f.put(k, Crops.num(v));
			return this;
		}

		public String line() {
			StringBuilder b = new StringBuilder();
			b.append(at).append('\t').append(date).append('\t').append(time).append('\t').append(kind).append('\t').append(where).append('\t');
			boolean first = true;
			for (Map.Entry<String, String> e : f.entrySet()) {
				if (!first) b.append('|');
				first = false;
				b.append(e.getKey()).append('=').append(e.getValue());
			}
			return b.toString();
		}

		public static Ev of(String l) {
			String[] p = l.split("\t", -1);
			if (p.length < 5) return null;
			Ev e = new Ev();
			try {
				e.at = Long.parseLong(p[0]);
			} catch (Exception x) {
				return null;
			}
			e.date = p[1];
			e.time = p[2];
			e.kind = p[3];
			e.where = p[4];
			if (p.length > 5 && p[5].length() > 0) for (String kv : p[5].split("\\|")) {
				int i = kv.indexOf('=');
				if (i > 0) e.f.put(kv.substring(0, i), kv.substring(i + 1));
			}
			return e.date.length() == 10 && e.kind.length() > 0 ? e : null;
		}
	}

	/** True when fact E ends the crop's season: a harvest, or a crop lost whole. */
	public static boolean ends(Ev e) {
		return e.kind.equals(HARVEST) || e.kind.equals(LOST) && e.num("pct") >= 100;
	}

	public static String num(double v) {
		if (Math.abs(v - Math.round(v)) < 1e-9) return String.valueOf(Math.round(v));
		return String.format(Locale.ROOT, "%.2f", v).replaceAll("0+$", "");
	}

	// --- The split ---------------------------------------------------------------------------------

	/** The most parts a parcel is split into (A to Z). */
	public static final int MAX_PARTS = 26;

	/** The key of a point in State.gps: moved by hand, a point loses its GPS error. */
	public static String gpsKey(double la, double lo) {
		return String.format(Locale.US, "%.6f,%.6f", la, lo);
	}

	/** v3.021: the subparcels' outlines: their own when they have them, else cut by the split lines. */
	public static List<double[]> pieces(double[] corners, State st) {
		if (st.polys.isEmpty() || st.polys.size() != st.subs.size()) return pieces(corners, st.cuts);
		List<double[]> out = new ArrayList<double[]>();
		for (double[] q : st.polys) out.add(q.clone());
		return out;
	}

	/** The pieces of polygon CORNERS (lat, lon pairs) cut by CUTS, in the order A, B, C, D (north to south, west to east). */
	public static List<double[]> pieces(double[] corners, List<double[]> cuts) {
		List<double[]> out = new ArrayList<double[]>();
		if (corners == null || corners.length < 6) return out;
		out.add(corners.clone());
		for (double[] c : cuts) {
			List<double[]> next = new ArrayList<double[]>();
			for (double[] p : out) {
				double[] a = clip(p, c, true), b = clip(p, c, false);
				if (a != null) next.add(a);
				if (b != null) next.add(b);
			}
			out = next;
		}
		order(out);
		return out;
	}

	/** The part of polygon P on one SIDE of the line through C (lat1, lon1, lat2, lon2); null when nothing is left. */
	static double[] clip(double[] p, double[] c, boolean side) {
		int n = p.length / 2;
		double cos = Math.cos(Math.toRadians(p[0]));
		List<Double> o = new ArrayList<Double>();
		for (int k = 0; k < n; k++) {
			int j = (k + 1) % n;
			double sk = sideOf(c, p[2 * k], p[2 * k + 1], cos), sj = sideOf(c, p[2 * j], p[2 * j + 1], cos);
			boolean ink = side ? sk >= 0 : sk <= 0, inj = side ? sj >= 0 : sj <= 0;
			if (ink) {
				o.add(p[2 * k]);
				o.add(p[2 * k + 1]);
			}
			if (ink != inj && sk != sj) {
				double t = sk / (sk - sj);
				o.add(p[2 * k] + t * (p[2 * j] - p[2 * k]));
				o.add(p[2 * k + 1] + t * (p[2 * j + 1] - p[2 * k + 1]));
			}
		}
		if (o.size() < 6) return null;
		double[] r = new double[o.size()];
		for (int k = 0; k < r.length; k++) r[k] = o.get(k);
		return area(r) < 1e-6 ? null : r;
	}

	private static double sideOf(double[] c, double la, double lo, double cos) {
		double x1 = c[1] * cos, y1 = c[0], x2 = c[3] * cos, y2 = c[2];
		return (x2 - x1) * (la - y1) - (y2 - y1) * (lo * cos - x1);
	}

	/** A, B (C, D): the northern half first, each half west to east; two pieces: west to east, or north to south for a cut across. */
	static void order(List<double[]> l) {
		final double[][] cen = new double[l.size()][];
		for (int k = 0; k < l.size(); k++) cen[k] = centre(l.get(k));
		List<Integer> idx = new ArrayList<Integer>();
		for (int k = 0; k < l.size(); k++) idx.add(k);
		if (l.size() == 2) {
			double cos = Math.cos(Math.toRadians(cen[0][0]));
			boolean across = Math.abs(cen[0][0] - cen[1][0]) > Math.abs((cen[0][1] - cen[1][1]) * cos);
			java.util.Collections.sort(idx, new java.util.Comparator<Integer>() {
				public int compare(Integer a, Integer b) {
					return Double.compare(cen[a][1], cen[b][1]);
				}
			});
			if (across) java.util.Collections.sort(idx, new java.util.Comparator<Integer>() {
				public int compare(Integer a, Integer b) {
					return -Double.compare(cen[a][0], cen[b][0]);
				}
			});
		} else if (l.size() > 2) {
			java.util.Collections.sort(idx, new java.util.Comparator<Integer>() {
				public int compare(Integer a, Integer b) {
					return -Double.compare(cen[a][0], cen[b][0]);
				}
			});
			int half = l.size() / 2;
			List<Integer> top = new ArrayList<Integer>(idx.subList(0, half)), bot = new ArrayList<Integer>(idx.subList(half, idx.size()));
			java.util.Comparator<Integer> we = new java.util.Comparator<Integer>() {
				public int compare(Integer a, Integer b) {
					return Double.compare(cen[a][1], cen[b][1]);
				}
			};
			java.util.Collections.sort(top, we);
			java.util.Collections.sort(bot, we);
			idx.clear();
			idx.addAll(top);
			idx.addAll(bot);
		}
		List<double[]> o = new ArrayList<double[]>();
		for (int k : idx) o.add(l.get(k));
		l.clear();
		l.addAll(o);
	}

	/**
	 * v3.021: the outline moved from WAS to NOW (typed points, moved corners): the lines go back onto
	 * its edges; the parts' points on an old edge stay at the same place along the new one.
	 */
	public static void follow(State st, double[] was, double[] now) {
		for (double[] cut : st.cuts)
			for (int e = 0; e < 2; e++) {
				double[] on = onEdge(now, cut[2 * e], cut[2 * e + 1]);
				cut[2 * e] = on[0];
				cut[2 * e + 1] = on[1];
			}
		if (st.polys.isEmpty()) return;
		int n = was.length / 2;
		double cos = Math.cos(Math.toRadians(was[0]));
		for (double[] q : st.polys)
			for (int i = 0; i + 1 < q.length; i += 2) {
				double best = 1.5 / 111320.0, at = 0;
				int edge = -1;
				for (int k = 0; k < n; k++) {
					int j = (k + 1) % n;
					double dx = (was[2 * j + 1] - was[2 * k + 1]) * cos, dy = was[2 * j] - was[2 * k];
					double px = (q[i + 1] - was[2 * k + 1]) * cos, py = q[i] - was[2 * k], l2 = dx * dx + dy * dy;
					double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, (px * dx + py * dy) / l2));
					double d = Math.hypot(px - t * dx, py - t * dy);
					if (d < best) {
						best = d;
						edge = k;
						at = t;
					}
				}
				if (edge < 0) continue;
				if (now.length == was.length) {
					int j = (edge + 1) % n;
					q[i] = now[2 * edge] + at * (now[2 * j] - now[2 * edge]);
					q[i + 1] = now[2 * edge + 1] + at * (now[2 * j + 1] - now[2 * edge + 1]);
				} else {
					double[] on = onEdge(now, q[i], q[i + 1]);
					q[i] = on[0];
					q[i + 1] = on[1];
				}
			}
		shareOut(st, now);
	}

	/** v3.021: each part's share of the parcel, from its outline. */
	public static void shareOut(State st, double[] corners) {
		double all = hectares(corners);
		if (st.polys.size() != st.subs.size() || !(all > 0)) return;
		for (int k = 0; k < st.subs.size(); k++) st.subs.get(k).pct = hectares(st.polys.get(k)) / all * 100;
	}

	public static double[] centre(double[] p) {
		double la = 0, lo = 0;
		int n = p.length / 2;
		for (int k = 0; k < n; k++) {
			la += p[2 * k];
			lo += p[2 * k + 1];
		}
		return new double[] { la / n, lo / n };
	}

	/** The area inside P (lat, lon pairs) in hectares. */
	public static double hectares(double[] p) {
		if (p == null || p.length < 6) return Double.NaN;
		return area(p) * 111320.0 * 111320.0 * Math.cos(Math.toRadians(p[0])) / 10000;
	}

	private static double area(double[] p) {
		int n = p.length / 2;
		double s = 0;
		for (int k = 0; k < n; k++) {
			int j = (k + 1) % n;
			s += p[2 * k + 1] * p[2 * j] - p[2 * j + 1] * p[2 * k];
		}
		return Math.abs(s) / 2;
	}

	/** The point of the edge of polygon P nearest to LA, LO. */
	public static double[] onEdge(double[] p, double la, double lo) {
		int n = p.length / 2;
		double cos = Math.cos(Math.toRadians(p[0]));
		double best = Double.MAX_VALUE;
		double[] r = { la, lo };
		for (int k = 0; k < n; k++) {
			int j = (k + 1) % n;
			double ax = p[2 * k + 1] * cos, ay = p[2 * k], bx = p[2 * j + 1] * cos, by = p[2 * j], px = lo * cos, py = la;
			double dx = bx - ax, dy = by - ay, l2 = dx * dx + dy * dy;
			double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / l2));
			double qx = ax + t * dx, qy = ay + t * dy, d = (qx - px) * (qx - px) + (qy - py) * (qy - py);
			if (d < best) {
				best = d;
				r = new double[] { qy, qx / cos };
			}
		}
		return r;
	}

	/**
	 * A first cut across the parcel: through its middle, along its length (LENGTH) or across it: the
	 * two points where that line meets the edge.
	 */
	public static double[] firstCut(double[] p, boolean length) {
		double[] c = centre(p);
		double cos = Math.cos(Math.toRadians(c[0]));
		// the parcel's long side: the longest edge's direction
		int n = p.length / 2;
		double bx = 1, by = 0, bl = -1;
		for (int k = 0; k < n; k++) {
			int j = (k + 1) % n;
			double dx = (p[2 * j + 1] - p[2 * k + 1]) * cos, dy = p[2 * j] - p[2 * k], l = Math.hypot(dx, dy);
			if (l > bl) {
				bl = l;
				bx = dx / l;
				by = dy / l;
			}
		}
		if (!length) {
			double t = bx;
			bx = -by;
			by = t;
		}
		double far = 10;
		double[] a = edgeHit(p, c, bx, by, far, cos), b = edgeHit(p, c, -bx, -by, far, cos);
		if (a == null || b == null) return null;
		return new double[] { a[0], a[1], b[0], b[1] };
	}

	private static double[] edgeHit(double[] p, double[] c, double dx, double dy, double far, double cos) {
		int n = p.length / 2;
		double ox = c[1] * cos, oy = c[0], bestT = Double.MAX_VALUE;
		double[] r = null;
		for (int k = 0; k < n; k++) {
			int j = (k + 1) % n;
			double ax = p[2 * k + 1] * cos, ay = p[2 * k], ex = p[2 * j + 1] * cos - ax, ey = p[2 * j] - ay;
			double den = dx * ey - dy * ex;
			if (Math.abs(den) < 1e-15) continue;
			double t = ((ax - ox) * ey - (ay - oy) * ex) / den, u = ((ax - ox) * dy - (ay - oy) * dx) / den;
			if (t > 0 && u >= 0 && u <= 1 && t < bestT) {
				bestT = t;
				r = new double[] { oy + t * dy, (ox + t * dx) / cos };
			}
		}
		return r;
	}

	/** The subparcels' shares (percent, summing to 100) of the pieces' areas, or the ones set by hand. */
	public static double[] shares(State st, List<double[]> pieces) {
		int n = st.subs.size();
		double[] s = new double[n];
		if (n == 1) {
			s[0] = 100;
			return s;
		}
		double tot = 0;
		for (int k = 0; k < n && k < pieces.size(); k++) tot += hectares(pieces.get(k));
		for (int k = 0; k < n; k++) {
			Sub u = st.subs.get(k);
			if (!Double.isNaN(u.pct)) s[k] = u.pct;
			else s[k] = tot > 0 && k < pieces.size() ? hectares(pieces.get(k)) / tot * 100 : 100.0 / n;
		}
		return s;
	}

	// --- The colours by the crop's type ---------------------------------------------------------------

	/** The subparcels' colours by crop type (the mockup 02): straw, green, orange, violet, teal; grey: no crop. */
	public static int color(int type, int nth) {
		switch (type) {
		case Agro.WINTER:
			return nth % 2 == 0 ? 0xFFE3C35B : 0xFFC9A640;
		case Agro.SPRING:
			return nth % 2 == 0 ? 0xFF5FB36A : 0xFF4E9A58;
		case Agro.VEG:
			return nth % 2 == 0 ? 0xFFE58A4A : 0xFFCC7638;
		case Agro.TREES:
			return nth % 2 == 0 ? 0xFF9B7BE0 : 0xFF8466CC;
		case Agro.FORAGE:
			return nth % 2 == 0 ? 0xFF3FB3A3 : 0xFF33998B;
		default:
			return nth % 2 == 0 ? 0xFFB0B0A8 : 0xFF98988F;
		}
	}

	/** The colours of the subparcels of ST, a darker shade for the second of the same type. */
	public static int[] colors(State st) {
		int[] c = new int[st.subs.size()];
		int[] seen = new int[6];
		for (int k = 0; k < c.length; k++) {
			int t = st.subs.get(k).type();
			int i = t < 0 || t > 4 ? 5 : t;
			c[k] = color(t, seen[i]++);
		}
		return c;
	}

	// --- Phases and the harvest from the degree-days --------------------------------------------------

	/** Typical daily high / low (°C) by month, Romania's plain (for the days not yet known). */
	static final double[] NORM_MAX = { 2, 5, 11, 18, 24, 28, 30, 30, 25, 18, 10, 4 }, NORM_MIN = { -6, -4, 0, 5, 10, 14, 16, 15, 11, 6, 1, -3 };

	/** The degree-days needed until ripening / harvest for a type (the last stage of Agro.stageGdd). */
	public static double total(int type) {
		double[] g = Agro.stageGdd(type);
		return g[g.length - 1];
	}

	/** The same for a variety of maturity MAT. */
	public static double total(int type, int mat) {
		return total(type) * Agro.maturity(mat);
	}

	/** The degree-days from SOW to TODAY from DAYS (NaN: none known). */
	public static double sum(Agro.Crop c, String sow, String today, Agro.Days days) {
		if (c == null || c.noGdd() || sow.length() != 10 || days == null) return Double.NaN;
		List<double[]> l = days.cum(sow, today, c.base, c.cap);
		return l.isEmpty() ? Double.NaN : l.get(l.size() - 1)[1];
	}

	/**
	 * The degree-days from SOW to TODAY with no day left out: a known day's, else the typical one of its month, as
	 * {@link #harvestEst} counts them. v3.030.01: the stage shown comes from this, so it agrees with the harvest
	 * estimate also when the season's weather is only partly kept. NaN: nothing to count.
	 */
	public static double sumFilled(Agro.Crop c, String sow, String today, Agro.Days days, double lat) {
		if (c == null || c.noGdd() || sow.length() != 10 || today.compareTo(sow) < 0) return Double.NaN;
		double[][] own = monthMeans(days, today);
		double s = 0;
		String d = sow;
		for (int k = 0; k < 800 && d.compareTo(today) <= 0; k++) {
			s += dayDegrees(c, d, today, days, lat, own);
			d = Agro.plus(d, 1);
		}
		return s;
	}

	/** Day D's degree-days: the known ones up to TODAY, else from the month's means (the parcel's own, else the plain's). */
	private static double dayDegrees(Agro.Crop c, String d, String today, Agro.Days days, double lat, double[][] own) {
		if (days != null && d.compareTo(today) <= 0) {
			int i = days.index(d);
			if (i >= 0) {
				double g = Agro.gdd(days.v.get(i)[0], days.v.get(i)[1], c.base, c.cap);
				if (!Double.isNaN(g)) return g;
			}
		}
		int m = Integer.parseInt(d.substring(5, 7)) - 1;
		if (own[m] != null) return Agro.gdd(own[m][0], own[m][1], c.base, c.cap);
		double shift = Double.isNaN(lat) ? 0 : -(lat - 45) * 0.6;
		return Agro.gdd(NORM_MAX[m] + shift, NORM_MIN[m] + shift, c.base, c.cap);
	}

	/**
	 * The date the crop reaches its last stage: the known days' degree-days, then the typical
	 * months' (the parcel's own means where DAYS has enough of that month, else the plain's, shifted by
	 * LAT: 0.6 °C less per degree north of 45°); "" when unknown.
	 */
	public static String harvestEst(Agro.Crop c, String sow, String today, Agro.Days days, double lat) {
		return harvestEst(c, sow, today, days, lat, 1);
	}

	/** The same for a variety of maturity MAT. */
	public static String harvestEst(Agro.Crop c, String sow, String today, Agro.Days days, double lat, int mat) {
		if (c == null || c.noGdd() || sow.length() != 10 || today.compareTo(sow) < 0 && days == null) return "";
		double need = total(c.type, mat), s = 0;
		double[][] own = monthMeans(days, today);
		String d = sow;
		for (int k = 0; k < 800; k++) {
			s += dayDegrees(c, d, today, days, lat, own);
			if (s >= need) return d;
			d = Agro.plus(d, 1);
		}
		return "";
	}

	/** A month needs this many known days for the parcel's own means to stand in for the typical ones. */
	static final int OWN_DAYS = 20;

	/** The parcel's own mean high / low by calendar month, from the days of DAYS up to TODAY; null: too few days. */
	private static double[][] monthMeans(Agro.Days days, String today) {
		double[][] out = new double[12][];
		if (days == null) return out;
		double[][] sum = new double[12][2];
		int[] n = new int[12];
		for (int k = 0; k < days.date.size(); k++) {
			String d = days.date.get(k);
			if (d.compareTo(today) > 0) break;
			int m = Integer.parseInt(d.substring(5, 7)) - 1;
			sum[m][0] += days.v.get(k)[0];
			sum[m][1] += days.v.get(k)[1];
			n[m]++;
		}
		for (int m = 0; m < 12; m++) if (n[m] >= OWN_DAYS) out[m] = new double[] { sum[m][0] / n[m], sum[m][1] / n[m] };
		return out;
	}

	/** The stage now: the one seen (when later than the estimate's) or the estimate; { index, seen? 1 : 0 }. */
	public static int[] stage(Sub s, double sum) {
		int est = Double.isNaN(sum) ? -1 : Agro.stage(s.type(), sum, s.mat);
		if (s.seen >= 0 && s.seen >= est) return new int[] { s.seen, 1 };
		return new int[] { est, 0 };
	}

	/** True when "Have you harvested?" is due for S on TODAY (ripe by the estimate, not asked again yet). */
	public static boolean harvestDue(Sub s, String est, String today) {
		if (s.sow.length() != 10 || s.crop.length() == 0) return false;
		String h = s.harvestSet.length() == 10 ? s.harvestSet : est;
		if (h.length() != 10 || today.compareTo(h) < 0) return false;
		return s.askAfter.length() != 10 || today.compareTo(s.askAfter) >= 0;
	}

	// --- Seasons (plan phase 9): a harvested crop is one season -------------------------------------

	/** One season of a parcel, read from its log and its kept days; nothing new is stored. */
	public static final class Season {
		/** The harvest's facts: the crop (key or own name), its type, variety, subparcel, sowing date ("" unknown), harvest date. */
		public String crop = "", variety = "", where = "", sow = "", harvest = "", note = "";
		public int type = -1;
		/** The yield (t/ha), its total (t) and the area; NaN unknown. */
		public double tha = Double.NaN, t = Double.NaN, ha = Double.NaN;
		/** The grain moisture (%) written at the harvest, NaN none. */
		public double moist = Double.NaN;
		/** Days from sowing to harvest (0 without a sowing date) and how many of them have kept weather. */
		public int days, known;
		/** The treatments and their products (each once), the irrigation (mm). */
		public int treats;
		public final List<String> products = new ArrayList<String>();
		public double irrig;
		/** The rain (mm) and the degree-days over the known days; NaN unknown. */
		public double rain = Double.NaN, gdd = Double.NaN;
		/** v2.363: the season ended with the crop lost whole (HARVEST is then the day of the loss). */
		public boolean lost;
		/** The losses of the season, the earliest first: the part ones and, last, the whole one. */
		public final List<Ev> losses = new ArrayList<Ev>();

		/** True when the weather is known for at least 80% of the season's days. */
		public boolean complete() {
			return days > 0 && known * 5 >= days * 4;
		}

		public Agro.Crop agro() {
			Agro.Crop c = Agro.crop(crop);
			return c != null ? c : crop.length() > 0 ? Agro.own(crop, type) : null;
		}
	}

	/** The seasons of the log EVS with the kept days DAYS (may be null), the latest harvest first. */
	public static List<Season> seasons(List<Ev> evs, Agro.Days days) {
		List<Season> out = new ArrayList<Season>();
		List<Ev> part = new ArrayList<Ev>();
		for (Ev h : evs) {
			if (h.kind.equals(LOST) && !ends(h)) part.add(h);
			if (!ends(h)) continue;
			Season s = new Season();
			s.lost = h.kind.equals(LOST);
			// the part losses of this crop on this piece since its last season ended
			for (java.util.Iterator<Ev> it = part.iterator(); it.hasNext();) {
				Ev l = it.next();
				if (!l.where.equals(h.where)) continue;
				if (l.get("crop").equals(h.get("crop"))) s.losses.add(l);
				it.remove();
			}
			if (s.lost) s.losses.add(h);
			s.crop = h.get("crop");
			s.variety = h.get("variety");
			s.where = h.where;
			s.harvest = h.date;
			s.note = h.get("note");
			double type = h.num("type");
			if (!Double.isNaN(type)) s.type = (int) type;
			s.tha = h.num("tha");
			s.t = h.num("t");
			s.ha = h.num("ha");
			s.moist = h.num("moist");
			String sow = h.get("sow");
			// an older harvest has no sowing date: the season is listed without the figures of its days
			if (sow.matches("\\d{4}-\\d{2}-\\d{2}") && h.date.compareTo(sow) >= 0) {
				s.sow = sow;
				season(s, evs, days);
			}
			out.add(s);
		}
		java.util.Collections.sort(out, new java.util.Comparator<Season>() {
			public int compare(Season a, Season b) {
				return b.harvest.compareTo(a.harvest);
			}
		});
		return out;
	}

	private static void season(Season s, List<Ev> evs, Agro.Days days) {
		s.days = Agro.between(s.sow, s.harvest) + 1;
		for (Ev e : evs) {
			if (e.date.compareTo(s.sow) < 0 || e.date.compareTo(s.harvest) > 0) continue;
			if (e.where.length() > 0 && s.where.length() > 0 && !e.where.equals(s.where)) continue;
			if (e.kind.equals(TREAT)) {
				s.treats++;
				String p = e.get("product");
				if (p.length() > 0 && !s.products.contains(p)) s.products.add(p);
			} else if (e.kind.equals(IRRIG) && !Double.isNaN(e.num("mm"))) s.irrig += e.num("mm");
		}
		if (days == null) return;
		double rain = 0;
		int wet = 0;
		for (int k = 0; k < days.date.size(); k++) {
			String d = days.date.get(k);
			if (d.compareTo(s.sow) < 0 || d.compareTo(s.harvest) > 0) continue;
			s.known++;
			double r = days.v.get(k)[2];
			if (!Double.isNaN(r)) {
				rain += r;
				wet++;
			}
		}
		if (wet > 0) s.rain = rain;
		if (s.agro() != null) s.gdd = sum(s.agro(), s.sow, s.harvest, days);
	}

	/** v3.030: the trial day of Fermier 3.0 ("yyyy-MM-dd", "" the real day); only the example parcels see it. */
	private static volatile String testDay = "";

	public static void setTestDay(String iso) {
		testDay = iso != null && iso.length() == 10 ? iso : "";
	}

	public static String testDay() {
		return testDay;
	}

	/** The moment the parcel screens live in: now, or the trial day at the present time. */
	public static Calendar now() {
		Calendar c = Calendar.getInstance();
		String t = testDay;
		if (t.length() == 10) c.set(Integer.parseInt(t.substring(0, 4)), Integer.parseInt(t.substring(5, 7)) - 1, Integer.parseInt(t.substring(8, 10)));
		return c;
	}

	public static String today() {
		return testDay.length() == 10 ? testDay : realToday();
	}

	/** The phone's day, whatever the trial day is (for the farmer's real parcels). */
	public static String realToday() {
		Calendar c = Calendar.getInstance();
		return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
	}

	/** The subparcel's name: the parcel's (its number when it ends in one, "Tarla 4" → "4") and the letter. */
	public static String code(String parcel, char c, boolean split) {
		if (!split) return parcel;
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\s*$").matcher(parcel);
		return (m.find() ? m.group(1) : "") + c;
	}
}
