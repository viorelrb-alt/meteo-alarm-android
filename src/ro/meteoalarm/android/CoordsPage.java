package ro.meteoalarm.android;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ro.meteoalarm.android.core.CoordSys;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.RomGrid;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.021 (Viorel 28.12, mockups 2, 6b and 7): the points of a parcel or of a subparcel in a window
 * of their own: read in the system of the country (or another one), exported (CSV, KML), edited.
 * The GPS error of the points taken with the phone stands beside them, their average at the bottom.
 */
final class CoordsPage {
	/** What the window shows and where its Save goes. */
	static final class What {
		String title, sub, name, country;
		/** lat, lon pairs. */
		double[] points;
		/** The parcel's outline (for the warning of a point far away); may be the points. */
		double[] around;
		Map<String, Double> gps = new LinkedHashMap<String, Double>();
		int min = 4, max = 7;
		/** Null: nothing to edit (a parcel without corners). */
		Save save;
	}

	interface Save {
		void save(double[] points, Map<String, Double> gps);
	}

	interface Host {
		/** Takes the window off the screen (the activity forgets it). */
		void closed();

		void export(byte[] bytes, String name, String mime);
	}

	private static final int DD = 1, DMS = 2, UTM = 3;
	/** Beyond this from the parcel a typed point is doubted (metres). */
	private static final double FAR = 5000;

	private static List<String> zones;

	private final FullPage page;
	private final What w;
	private final Host host;
	private final Context ctx;
	private final UiKit k;
	/** 0 the list, 1 editing, 2 choosing the system, 3 the national systems. */
	private int view;
	private int back = 0;
	private int sys;
	/** The rows being edited: the fields, the point as it was (NaN: new) and its first texts. */
	private final List<Row> rows = new ArrayList<Row>();
	private LinearLayout rowBox, sumBox;

	private static final class Row {
		double la = Double.NaN, lo = Double.NaN;
		EditText a, b;
		String a0 = "", b0 = "";
		TextView warn;
		/** What the fields held before the window was drawn again (null: from the point). */
		String at, bt;
	}

	CoordsPage(FarmActivity a, UiKit k, int topInset, What what, Host host) {
		this.w = what;
		this.host = host;
		this.ctx = a;
		this.k = k;
		grid(a);
		sys = a.getSharedPreferences("coords", 0).getInt("sys_" + w.country, national(w.country) != null ? national(w.country).code : DD);
		if (system(sys) == null && sys != DD && sys != DMS && sys != UTM) sys = DD;
		page = new FullPage(a, k, topInset, new Runnable() {
			public void run() {
				if (!back()) CoordsPage.this.host.closed();
			}
		});
		draw();
	}

	void attach(FrameLayout root) {
		page.attach(root);
	}

	void detach() {
		page.detach();
	}

	View view() {
		return page.scrim;
	}

	/** Back inside the window; false: the window itself closes. */
	boolean back() {
		if (view == 3) view = 2;
		else if (view == 2) view = back;
		else if (view == 1) {
			rows.clear();
			view = 0;
		} else return false;
		draw();
		return true;
	}

	/** The official Romanian grid, read once. */
	static synchronized void grid(Context c) {
		if (CoordSys.romGrid != null) return;
		try {
			CoordSys.romGrid = new RomGrid(asset(c, "geo/rom_grid3d_latest.json"));
		} catch (Exception e) {
			Log.e(c, "COORDONATE", "grila RomGEO nu s-a citit", e);
		}
	}

	private static String asset(Context c, String name) throws Exception {
		InputStream in = c.getAssets().open(name);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[65536];
		for (int n; (n = in.read(buf)) > 0;) out.write(buf, 0, n);
		in.close();
		return out.toString("UTF-8");
	}

	private List<String> zones() {
		if (zones == null) {
			List<String> l = new ArrayList<String>();
			try {
				BufferedReader r = new BufferedReader(new InputStreamReader(ctx.getAssets().open("geo/stateplane.txt"), "UTF-8"));
				for (String s; (s = r.readLine()) != null;) if (s.length() > 0 && !s.startsWith("#")) l.add(s);
				r.close();
			} catch (Exception e) {
				Log.e(ctx, "COORDONATE", "zonele US", e);
			}
			zones = l;
		}
		return zones;
	}

	/** The US zones whose area holds the first point, the nearest middle first. */
	private List<String> zonesHere() {
		final double la = w.points[0], lo = w.points[1];
		List<String> out = new ArrayList<String>();
		for (String s : zones()) {
			String[] p = s.split("\\|");
			if (la >= d(p[10]) && la <= d(p[11]) && lo >= d(p[12]) && lo <= d(p[13])) out.add(s);
		}
		java.util.Collections.sort(out, new java.util.Comparator<String>() {
			public int compare(String a, String b) {
				return Double.compare(off(a, la, lo), off(b, la, lo));
			}
		});
		return out;
	}

	private static double off(String zone, double la, double lo) {
		String[] p = zone.split("\\|");
		return Math.hypot((d(p[10]) + d(p[11])) / 2 - la, ((d(p[12]) + d(p[13])) / 2 - lo) * Math.cos(Math.toRadians(la)));
	}

	private static double d(String s) {
		return Double.parseDouble(s);
	}

	private CoordSys national(String cc) {
		if ("us".equals(cc)) {
			List<String> l = zonesHere();
			return l.isEmpty() ? null : CoordSys.statePlane(l.get(0), false);
		}
		for (CoordSys s : CoordSys.NATIONAL) if (s.country.equals(cc)) {
			// Austria has three strips: the one of the parcel's longitude.
			if (cc.equals("at")) {
				double lo = w.points[1];
				int want = lo < 11.8333 ? 31254 : lo < 14.8333 ? 31255 : 31256;
				for (CoordSys q : CoordSys.NATIONAL) if (q.code == want) return q;
			}
			return s;
		}
		return null;
	}

	/** The projected system of CODE (null: degrees). */
	private CoordSys system(int code) {
		if (code == DD || code == DMS) return null;
		if (code == UTM) return CoordSys.utm(CoordSys.zoneOf(w.points[1]));
		for (CoordSys s : CoordSys.NATIONAL) if (s.code == code) return s;
		boolean feet = code > 100000;
		for (String z : zones()) if (z.startsWith((feet ? code - 100000 : code) + "|")) return CoordSys.statePlane(z, feet);
		return null;
	}

	private String sysName(int code) {
		if (code == DD) return Tr.t("GPS: decimal degrees", "GPS: grade zecimale");
		if (code == DMS) return Tr.t("GPS: degrees, minutes, seconds", "GPS: grade, minute, secunde");
		CoordSys s = system(code);
		if (code == UTM) return s.name;
		String cc = s.country;
		String land = cc.equals("us") ? "US State Plane" : new Locale(Tr.lang().equals("us") ? "en" : Tr.lang(), cc.toUpperCase(Locale.ROOT)).getDisplayCountry(new Locale(Tr.lang().equals("us") ? "en" : Tr.lang()));
		return s.name + " (" + land + ")";
	}

	/** Whether the system writes its points as words (degrees, minutes, seconds). */
	boolean degrees() {
		return sys == DMS;
	}

	// --- The text of a point ----------------------------------------------------------------------

	private static String dd(double v) {
		return String.format(Locale.US, "%.5f", v);
	}

	private static String dms(double v, char pos, char neg) {
		double s = Math.round(Math.abs(v) * 36000) / 10.0;
		int deg = (int) (s / 3600), min = (int) ((s - deg * 3600) / 60);
		return String.format(Locale.US, "%d\u00B0%02d\u2032%04.1f\u2033 %c", deg, min, s - deg * 3600 - min * 60, v < 0 ? neg : pos);
	}

	/** The two fields of a point in the system chosen. */
	String[] fields(double la, double lo) {
		if (sys == DD) return new String[] { dd(la), dd(lo) };
		if (sys == DMS) return new String[] { dms(la, 'N', 'S'), dms(lo, 'E', 'W') };
		CoordSys s = system(sys);
		double[] en = s.toXY(la, lo);
		String e = String.valueOf(Math.round(en[0])), n = String.valueOf(Math.round(en[1]));
		return s.northFirst ? new String[] { n, e } : new String[] { e, n };
	}

	String[] heads() {
		if (sys == DD || sys == DMS) return new String[] { Tr.t("Latitude", "Latitudine"), Tr.t("Longitude", "Longitudine") };
		CoordSys s = system(sys);
		String unit = s.unit == 1 ? Tr.t("metres", "metri") : Tr.t("feet", "picioare");
		if (s.northFirst) return new String[] { Tr.t("X (north), %s", "X (nord), %s").replace("%s", unit), Tr.t("Y (east), %s", "Y (est), %s").replace("%s", unit) };
		return new String[] { Tr.t("E (east), %s", "E (est), %s").replace("%s", unit), Tr.t("N (north), %s", "N (nord), %s").replace("%s", unit) };
	}

	private String shown(double la, double lo) {
		String[] f = fields(la, lo);
		if (sys == DD) return f[0] + ", " + f[1];
		if (sys == DMS) return f[0] + ", " + f[1];
		return (system(sys).northFirst ? "X " + f[0] + "   Y " + f[1] : "E " + f[0] + "   N " + f[1]);
	}

	private static final Pattern NUM = Pattern.compile("\\d+(?:[.,]\\d+)?");

	/** Degrees written as "44.2523", "-27.1", "44 15 08.1 N"... NaN when not understood. */
	static double degrees(String s) {
		s = s.trim().toUpperCase(Locale.ROOT).replace('\u2212', '-');
		Matcher m = NUM.matcher(s);
		double[] v = new double[3];
		int n = 0;
		while (m.find()) {
			if (n == 3) return Double.NaN;
			v[n++] = Double.parseDouble(m.group().replace(',', '.'));
		}
		if (n == 0 || n > 1 && (v[1] >= 60 || v[2] >= 60)) return Double.NaN;
		double d = v[0] + v[1] / 60 + v[2] / 3600;
		return s.startsWith("-") || s.contains("S") || s.contains("W") ? -d : d;
	}

	private static double number(String s) {
		try {
			return Double.parseDouble(s.trim().replace(" ", "").replace(',', '.').replace('\u2212', '-'));
		} catch (Exception e) {
			return Double.NaN;
		}
	}

	/** The point of two field texts in the system chosen; null when not understood. */
	double[] point(String a, String b) {
		double[] p;
		if (sys == DD || sys == DMS) p = new double[] { degrees(a), degrees(b) };
		else {
			CoordSys s = system(sys);
			double x = number(a), y = number(b);
			if (Double.isNaN(x) || Double.isNaN(y)) return null;
			p = s.toLatLon(s.northFirst ? y : x, s.northFirst ? x : y);
		}
		return Double.isNaN(p[0]) || Double.isNaN(p[1]) || Math.abs(p[0]) > 85 || Math.abs(p[1]) > 180 ? null : p;
	}

	double metresOff(double[] p) {
		double[] c = Crops.centre(w.around != null ? w.around : w.points);
		return Math.hypot((p[0] - c[0]) * 111320, (p[1] - c[1]) * 111320 * Math.cos(Math.toRadians(c[0])));
	}

	// --- Drawing ----------------------------------------------------------------------------------

	private Double error(double la, double lo) {
		return Double.isNaN(la) ? null : w.gps.get(Crops.gpsKey(la, lo));
	}

	static String metres(double m) {
		String s = m >= 10 ? String.valueOf(Math.round(m)) : String.format(Locale.US, "%.1f", m).replaceAll("\\.0$", "");
		return Tr.lang().equals("us") || Tr.lang().equals("en") ? s : s.replace('.', ',');
	}

	/** "The GPS error of this phone: on average ±X m..." (null without a point taken with the phone). */
	static View average(UiKit k, double[] points, Map<String, Double> gps) {
		double sum = 0;
		int n = 0;
		for (int i = 0; i + 1 < points.length; i += 2) {
			Double e = gps.get(Crops.gpsKey(points[i], points[i + 1]));
			if (e != null) {
				sum += e;
				n++;
			}
		}
		if (n == 0) return null;
		TextView t = k.text("\uD83D\uDCCD " + Tr.t("The GPS error of this phone: on average ±%s m. For more precision, measure with specialised equipment and type the coordinates.",
				"Eroarea GPS a acestui telefon: în medie ±%s m. Pentru o precizie mai mare, măsoară cu un echipament specializat și scrie coordonatele.").replace("%s", metres(sum / n)), 14, k.ink, false);
		t.setPadding(k.px(12), k.px(10), k.px(12), k.px(10));
		t.setBackground(k.round(k.dark ? 0xFF15233F : 0xFFEDF3FE, k.px(12), 0xFF2F6FE4));
		return t;
	}

	private double[] current() {
		return w.points;
	}

	/** v3.030.05 (Viorel 30.12): adding or deleting a point keeps the list where it is (the other changes of view go to the top). */
	private boolean stay;

	private void draw() {
		final int y = page.scroll.getScrollY();
		final boolean st = stay;
		stay = false;
		page.clear();
		if (view == 0) list();
		else if (view == 1) edit();
		else choose(view == 3);
		if (st) UiKit.restoreY(page.scroll, y);
		else page.scroll.scrollTo(0, 0);
	}

	private View selector() {
		LinearLayout box = k.col();
		Tour.mark(box, "c_sys");
		box.setPadding(k.px(14), k.px(9), k.px(14), k.px(9));
		box.setBackground(k.round(0, k.px(14), k.ink));
		box.addView(k.text(Tr.t("Coordinate system", "Sistem de coordonate"), 12.5f, k.dim, false));
		box.addView(k.text(sysName(sys) + "  \u25BE", 16, k.ink, true));
		box.setContentDescription(Tr.t("Coordinate system", "Sistem de coordonate") + ": " + sysName(sys));
		box.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				keep();
				back = view;
				view = 2;
				draw();
			}
		});
		return box;
	}

	private void list() {
		page.title(Tr.t("Coordinates", "Coordonate"), w.sub);
		page.body.addView(selector(), k.lp(-1, -2, 4));
		double[] p = current();
		boolean any = average(k, p, w.gps) != null;
		for (int i = 0; i + 1 < p.length; i += 2) {
			LinearLayout r = k.row();
			r.setPadding(k.px(12), k.px(9), k.px(12), k.px(9));
			r.setBackground(k.round(Glass.disc(k.dark), k.px(12), 0));
			r.addView(k.text(String.valueOf(i / 2 + 1), 14, k.dim, false), new LinearLayout.LayoutParams(k.px(26), -2));
			UiKit.Wrap vals = new UiKit.Wrap(page.a, k.px(10));
			vals.addView(k.text(shown(p[i], p[i + 1]), 16, k.ink, true));
			Double e = error(p[i], p[i + 1]);
			if (e != null) vals.addView(k.text("\uD83D\uDCCD ±" + metres(e) + " m", 15, 0xFF2F6FE4, true));
			else if (any) vals.addView(k.text(Tr.t("no error", "fără eroare"), 14, k.dim, false));
			r.addView(vals, k.weight(0));
			page.body.addView(r, k.lp(-1, -2, 8));
		}
		CoordSys s = system(sys);
		if (s != null && !s.country.equals("")) {
			String note = s.gridAt(p[0], p[1]) ? Tr.t("Stereo 70 converted with the official RomGEO data.", "Conversie Stereo 70 cu datele oficiale RomGEO.")
					: Tr.t("Precision of the conversion from %1: about %2 m.", "Precizia conversiei din %1: circa %2 m.").replace("%1", s.name).replace("%2", metres(s.accuracy));
			page.body.addView(TextSize.fixed(k.text(note, 13, k.dim, false), 13), k.lp(-1, -2, 8));
		}
		View avg = average(k, p, w.gps);
		if (avg != null) page.body.addView(avg, k.lp(-1, -2, 10));
		TextView csv = page.button(Tr.t("Export CSV", "Exportă CSV"), false, new Runnable() {
			public void run() {
				export(false);
			}
		});
		TextView kml = page.button(Tr.t("Export KML", "Exportă KML"), false, new Runnable() {
			public void run() {
				export(true);
			}
		});
		if (w.save == null) page.buttons(csv, kml);
		else page.buttons(csv, kml, mark(page.button("\u270E " + Tr.t("Edit", "Editează"), true, new Runnable() {
			public void run() {
				rows.clear();
				double[] q = current();
				for (int i = 0; i + 1 < q.length; i += 2) {
					Row r = new Row();
					r.la = q[i];
					r.lo = q[i + 1];
					rows.add(r);
				}
				view = 1;
				draw();
			}
		}), "c_points"));
	}

	private static TextView mark(TextView v, String key) {
		Tour.mark(v, key);
		return v;
	}

	private void choose(boolean all) {
		page.title(Tr.t("Coordinates", "Coordonate"), w.sub);
		if (!all) {
			CoordSys nat = national(w.country);
			if (nat != null) {
				option(nat.code, sysName(nat.code), Tr.t("proposed for the parcel's country", "propus după țara parcelei"));
				if (w.country.equals("us")) for (String z : zonesHere()) {
					int code = Integer.parseInt(z.substring(0, z.indexOf('|')));
					if (code != nat.code) option(code, sysName(code), null);
					option(code + 100000, sysName(code + 100000), null);
				}
			}
			option(DD, sysName(DD), dd(w.points[0]) + ", " + dd(w.points[1]));
			option(DMS, sysName(DMS), dms(w.points[0], 'N', 'S') + ", " + dms(w.points[1], 'E', 'W'));
			option(UTM, "UTM (" + system(UTM).name + ")", Tr.t("metres, by zones", "metri, pe zone"));
			row(Tr.t("Another national system…", "Alt sistem național…"), Tr.t("by country", "lista pe țări"), false, new Runnable() {
				public void run() {
					view = 3;
					draw();
				}
			});
		} else {
			for (CoordSys s : CoordSys.NATIONAL) option(s.code, sysName(s.code), null);
		}
	}

	private void option(final int code, String name, String note) {
		row(name, note, code == sys, new Runnable() {
			public void run() {
				use(code);
			}
		});
	}

	private void row(String name, String note, boolean on, final Runnable run) {
		LinearLayout r = k.col();
		r.setPadding(k.px(14), k.px(11), k.px(14), k.px(11));
		r.setBackground(k.round(on ? k.ink : Glass.disc(k.dark), k.px(14), 0));
		r.addView(k.text(name, 16, on ? k.page : k.ink, true));
		if (note != null) r.addView(k.text(note, 13, on ? k.page : k.dim, false));
		r.setSelected(on);
		r.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				run.run();
			}
		});
		page.body.addView(r, k.lp(-1, -2, 8));
	}

	/** Takes system CODE: kept for the parcel's country; what was typed is converted to it. */
	private void use(int code) {
		List<double[]> typed = new ArrayList<double[]>();
		if (back == 1) for (Row r : rows) typed.add(r.at == null || unchanged(r) ? null : point(r.at, r.bt));
		sys = code;
		ctx.getSharedPreferences("coords", 0).edit().putInt("sys_" + w.country, code).apply();
		Log.i(ctx, "COORDONATE", "sistem ales: " + code);
		if (back == 1) for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			double[] p = typed.get(i);
			if (p != null) {
				String[] f = fields(p[0], p[1]);
				r.at = f[0];
				r.bt = f[1];
				r.a0 = r.b0 = "";
			} else if (r.at == null || unchanged(r)) r.at = r.bt = null;
		}
		view = back;
		draw();
	}

	private static boolean unchanged(Row r) {
		return r.at != null && r.at.equals(r.a0) && r.bt.equals(r.b0);
	}

	/** Keeps what the fields hold, before the window is drawn again. */
	private void keep() {
		if (view != 1) return;
		for (Row r : rows) if (r.a != null) {
			r.at = r.a.getText().toString();
			r.bt = r.b.getText().toString();
		}
	}

	private void edit() {
		page.title(Tr.t("Edit the points", "Editezi punctele"), w.name);
		page.body.addView(selector(), k.lp(-1, -2, 4));
		String[] h = heads();
		LinearLayout hr = k.row();
		hr.setPadding(k.px(30), 0, k.px(10), 0);
		hr.addView(k.text(h[0], 13, k.dim, true), k.weight(0));
		hr.addView(k.text(h[1], 13, k.dim, true), k.weight(8));
		page.body.addView(hr, k.lp(-1, -2, 10));
		rowBox = k.col();
		page.body.addView(rowBox, k.lp(-1, -2, 0));
		for (int i = 0; i < rows.size(); i++) rowView(i);
		TextView add = page.button("+ " + Tr.t("Point", "Punct"), false, new Runnable() {
			public void run() {
				if (rows.size() >= w.max) {
					toast(Tr.t("At most %s points.", "Cel mult %s puncte.").replace("%s", "" + w.max));
					return;
				}
				keep();
				rows.add(new Row());
				stay = true;
				draw();
				page.scroll.post(new Runnable() {
					public void run() {
						Row r = rows.get(rows.size() - 1);
						r.a.requestFocus();
					}
				});
			}
		});
		LinearLayout one = k.row();
		one.addView(add, new LinearLayout.LayoutParams(-2, -2));
		page.body.addView(one, k.lp(-1, -2, 10));
		sumBox = k.col();
		page.body.addView(sumBox, k.lp(-1, -2, 0));
		check();
		page.buttons(page.button(Tr.t("Cancel", "Renunță"), false, new Runnable() {
			public void run() {
				back();
			}
		}), page.button("\u2713 " + Tr.t("Save", "Salvează"), true, new Runnable() {
			public void run() {
				save();
			}
		}));
	}

	private EditText field(String text, String hint) {
		EditText e = new EditText(page.a);
		e.setSingleLine(true);
		e.setInputType(sys == DMS ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
				: InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
		e.setText(text);
		e.setContentDescription(hint);
		e.setTextColor(k.ink);
		e.setTypeface(Fonts.bold(page.a));
		TextSize.size(e, sys == DMS ? 13 : 15.5f, k.ts);
		e.setPadding(k.px(10), k.px(10), k.px(8), k.px(10));
		e.setBackground(k.round(k.card, k.px(12), k.edge));
		e.addTextChangedListener(new TextWatcher() {
			public void beforeTextChanged(CharSequence s, int a, int b, int c) {
			}

			public void onTextChanged(CharSequence s, int a, int b, int c) {
			}

			public void afterTextChanged(Editable s) {
				check();
			}
		});
		return e;
	}

	private void rowView(final int i) {
		final Row r = rows.get(i);
		String[] f = Double.isNaN(r.la) ? new String[] { "", "" } : fields(r.la, r.lo);
		String[] h = heads();
		LinearLayout box = k.col();
		LinearLayout line = k.row();
		line.addView(k.text(String.valueOf(i + 1), 15, k.ink, true), new LinearLayout.LayoutParams(k.px(26), -2));
		r.a = field(r.at != null ? r.at : f[0], (i + 1) + ". " + h[0]);
		r.b = field(r.bt != null ? r.bt : f[1], (i + 1) + ". " + h[1]);
		if (r.at == null) {
			r.a0 = f[0];
			r.b0 = f[1];
		}
		line.addView(r.a, k.weight(4));
		line.addView(r.b, k.weight(8));
		box.addView(line);
		LinearLayout under = k.row();
		under.setPadding(k.px(30), 0, 0, 0);
		Double e = error(r.la, r.lo);
		under.addView(k.text(e != null ? "\uD83D\uDCCD ±" + metres(e) + " m" : "", 14, 0xFF2F6FE4, true), k.weight(0));
		TextView del = k.text("\uD83D\uDDD1 " + Tr.t("delete", "șterge"), 14, k.ink, false);
		del.setPadding(k.px(12), k.px(10), k.px(4), k.px(10));
		del.setContentDescription(Tr.t("Delete point %s", "Șterge punctul %s").replace("%s", "" + (i + 1)));
		del.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (rows.size() <= w.min) {
					toast(Tr.t("At least %s points.", "Cel puțin %s puncte.").replace("%s", "" + w.min));
					return;
				}
				keep();
				rows.remove(i);
				stay = true;
				draw();
			}
		});
		under.addView(del, new LinearLayout.LayoutParams(-2, -2));
		box.addView(under);
		r.warn = k.text("", 14, k.dark ? 0xFFFFDAD6 : 0xFF410002, false);
		r.warn.setPadding(k.px(12), k.px(8), k.px(12), k.px(8));
		r.warn.setBackground(k.round(k.dark ? 0xFF5C1D18 : 0xFFFFDAD6, k.px(10), 0xFFC0392B));
		r.warn.setVisibility(View.GONE);
		box.addView(r.warn, k.lp(-1, -2, 2));
		rowBox.addView(box, k.lp(-1, -2, 6));
	}

	/** The point of a row: the one it had while its fields are untouched, else what they say. */
	private double[] rowPoint(Row r) {
		String a = r.a.getText().toString(), b = r.b.getText().toString();
		if (!Double.isNaN(r.la) && a.equals(r.a0) && b.equals(r.b0)) return new double[] { r.la, r.lo };
		return point(a, b);
	}

	/** The warnings under the rows (inverted, far away) and the area from the points. */
	private void check() {
		if (sumBox == null || rows.isEmpty() || rows.get(rows.size() - 1).b == null) return;
		List<Double> pts = new ArrayList<Double>();
		boolean all = true;
		for (int i = 0; i < rows.size(); i++) {
			final Row r = rows.get(i);
			if (r.a == null || r.warn == null) return;
			double[] p = rowPoint(r);
			r.warn.setVisibility(View.GONE);
			r.warn.setOnClickListener(null);
			if (p == null) {
				all = false;
				if (r.a.length() > 0 && r.b.length() > 0) warn(r, Tr.t("Point %s: check the figures.", "Punctul %s: verifică cifrele.").replace("%s", "" + (i + 1)));
				continue;
			}
			pts.add(p[0]);
			pts.add(p[1]);
			double off = metresOff(p);
			if (off <= FAR) continue;
			double[] q = point(r.b.getText().toString(), r.a.getText().toString());
			if (q != null && metresOff(q) <= FAR) {
				warn(r, Tr.t("Point %s: the two numbers look swapped. Tap to swap them.", "Punctul %s: cele două cifre par inversate. Atinge ca să le inversezi.").replace("%s", "" + (i + 1)));
				r.warn.setOnClickListener(new View.OnClickListener() {
					public void onClick(View v) {
						String a = r.a.getText().toString();
						r.a.setText(r.b.getText().toString());
						r.b.setText(a);
					}
				});
			} else warn(r, Tr.t("Point %1 falls %2 km from the parcel. Check the figures and the system.", "Punctul %1 cade la %2 km de parcelă. Verifică cifrele și sistemul.")
					.replace("%1", "" + (i + 1)).replace("%2", "" + Math.round(off / 1000)));
		}
		sumBox.removeAllViews();
		double[] q = new double[pts.size()];
		for (int i = 0; i < q.length; i++) q[i] = pts.get(i);
		View avg = average(k, q, w.gps);
		if (avg != null) sumBox.addView(avg, k.lp(-1, -2, 10));
		boolean doubted = false;
		for (Row r : rows) doubted |= r.warn.getVisibility() == View.VISIBLE;
		if (all && !doubted && q.length >= 6) {
			TextView t = k.text(Tr.t("Area from the points: %1 (was %2)", "Suprafață din puncte: %1 (era %2)").replace("%1", ha(Crops.hectares(q))).replace("%2", ha(Crops.hectares(w.points))), 15, k.ink, true);
			t.setPadding(k.px(12), k.px(10), k.px(12), k.px(10));
			t.setBackground(k.round(k.dark ? 0xFF17301F : 0xFFE9F0E6, k.px(12), 0));
			sumBox.addView(t, k.lp(-1, -2, 10));
		}
	}

	private void warn(Row r, String s) {
		r.warn.setText(s);
		r.warn.setVisibility(View.VISIBLE);
	}

	static String ha(double v) {
		String s = String.format(Locale.US, "%.1f", v);
		return (Tr.lang().equals("us") || Tr.lang().equals("en") ? s : s.replace('.', ',')) + " ha";
	}

	private void save() {
		double[] q = new double[2 * rows.size()];
		for (int i = 0; i < rows.size(); i++) {
			double[] p = rowPoint(rows.get(i));
			if (p == null) {
				warn(rows.get(i), Tr.t("Point %s: check the figures.", "Punctul %s: verifică cifrele.").replace("%s", "" + (i + 1)));
				rows.get(i).a.requestFocus();
				return;
			}
			q[2 * i] = p[0];
			q[2 * i + 1] = p[1];
		}
		w.points = q;
		rows.clear();
		view = 0;
		draw();
		w.save.save(q, w.gps);
		Log.i(ctx, "COORDONATE", "puncte scrise de mână: " + w.name + " · " + q.length / 2);
	}

	/** The window's title and subtitle again, after a save changed the area. */
	void renamed(String sub) {
		w.sub = sub;
		draw();
	}

	private void toast(String s) {
		android.widget.Toast.makeText(ctx, s, android.widget.Toast.LENGTH_LONG).show();
	}

	// --- Export ------------------------------------------------------------------------------------

	private void export(boolean kml) {
		double[] p = current();
		StringBuilder b = new StringBuilder();
		String base = "MeteoAlarm-" + Tr.t("Coordinates", "Coordonate") + "-" + w.name.replaceAll("[^A-Za-z0-9ĂÂÎȘȚăâîșț_-]+", "-");
		if (kml) {
			b.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document>\n");
			String n = w.name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
			b.append("<Placemark><name>").append(n).append("</name><Polygon><outerBoundaryIs><LinearRing><coordinates>\n");
			for (int i = 0; i <= p.length; i += 2) {
				int j = i % p.length;
				b.append(String.format(Locale.US, "%.7f,%.7f,0\n", p[j + 1], p[j]));
			}
			b.append("</coordinates></LinearRing></outerBoundaryIs></Polygon></Placemark>\n</Document></kml>\n");
		} else {
			CoordSys s = system(sys);
			// A byte order mark: Excel reads the accents.
			b.append('\uFEFF').append(Tr.t("Point", "Punct")).append(';').append(Tr.t("Latitude", "Latitudine")).append(';').append(Tr.t("Longitude", "Longitudine"));
			String[] h = heads();
			if (sys != DD) b.append(';').append(h[0]).append(" [").append(sysName(sys)).append("];").append(h[1]);
			b.append(';').append(Tr.t("GPS error (m)", "Eroare GPS (m)")).append('\n');
			for (int i = 0; i + 1 < p.length; i += 2) {
				b.append(i / 2 + 1).append(';').append(String.format(Locale.US, "%.7f;%.7f", p[i], p[i + 1]));
				if (sys != DD) {
					String[] f = fields(p[i], p[i + 1]);
					if (s != null && s.unit == 1) {
						double[] en = s.toXY(p[i], p[i + 1]);
						f = new String[] { String.format(Locale.US, "%.2f", en[s.northFirst ? 1 : 0]), String.format(Locale.US, "%.2f", en[s.northFirst ? 0 : 1]) };
					}
					b.append(';').append(f[0]).append(';').append(f[1]);
				}
				Double e = error(p[i], p[i + 1]);
				b.append(';').append(e == null ? "" : metres(e)).append('\n');
			}
		}
		try {
			host.export(b.toString().getBytes("UTF-8"), base + (kml ? ".kml" : ".csv"), kml ? "application/vnd.google-earth.kml+xml" : "text/csv");
		} catch (java.io.UnsupportedEncodingException e) {
			Log.e(ctx, "COORDONATE", "export", e);
		}
	}

	/** The window itself (the (?) button is shown while it is on top). */
	View window() {
		return page.scrim;
	}
}
