package ro.meteoalarm.android;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import ro.meteoalarm.android.core.Tr;

/**
 * v3.023.03 (audit of the tutorials): the Farmer tutorial draws the very thing each step speaks of
 * (the layers, the scale, the windows of Fermier 3.0 and their buttons), not one map for all of them.
 */
final class DemoFarm {
	static final int FIRST = 30, SWITCH = 30, EXAMPLES = 31, DATA = 32, PLOT = 33, COORDS = 34, HOW = 35, POINTS = 36, CROPS = 37, HERE = 38,
			TERRAIN = 39, SCALE = 40, CARDS = 41, TWIN = 42, PDF = 43, COUNT = 44;

	private final DemoPage d;
	private final LinearLayout c;

	private DemoFarm(DemoPage d, LinearLayout c) {
		this.d = d;
		this.c = c;
	}

	static void draw(DemoPage d, int k, LinearLayout c) {
		new DemoFarm(d, c).screen(k);
	}

	private void screen(int k) {
		String split = Tr.t("Split the parcel", "Împarte parcela");
		switch (k) {
		case SWITCH:
			head(Tr.t("Settings", "Setări"));
			LinearLayout icons = d.box();
			icons.addView(d.t(Tr.t("Icon theme", "Temă icon"), 16, true, d.ink));
			icons.addView(d.t("○  ○  ○  ○  ○  ○", 18, false, d.dim), d.gap(4));
			add(icons, 14);
			LinearLayout sw = d.box();
			LinearLayout r = row();
			r.addView(d.t(Tr.t("Fermier 3.0 · in progress", "Fermier 3.0 · în lucru"), 16, true, d.ink), weight(0));
			r.addView(pill("◯━●", false));
			sw.addView(r);
			add(mark(sw, "f3switch"), 10);
			break;
		case EXAMPLES:
			head(Tr.t("Parcels", "Parcele"));
			LinearLayout top = d.box();
			top.addView(d.t(Tr.t("Fermier 3.0 · in progress", "Fermier 3.0 · în lucru").toUpperCase(), 12.5f, true, d.dim));
			LinearLayout b = row();
			b.addView(pill(Tr.t("Start the examples again", "Reia exemplele"), false), weight(0));
			b.addView(mark(pill(Tr.t("Trial log", "Jurnal de probă"), false), "log"), weight(8));
			top.addView(b, d.gap(8));
			add(top, 14);
			LinearLayout list = d.col();
			for (int i = 1; i <= 5; i++) {
				LinearLayout p = d.box();
				p.setPadding(d.px(14), d.px(6), d.px(14), d.px(8));
				p.addView(d.t("SIM " + i, 16, true, d.ink));
				list.addView(p, d.gap(i == 1 ? 0 : 6));
			}
			add(mark(list, "examples"), 10);
			break;
		case DATA:
			head("SIM 1");
			LinearLayout two = row();
			two.addView(pill(Tr.t("Parcel data", "Datele parcelei"), false), weight(0));
			two.addView(pill(Tr.t("Terrain", "Terenul"), false), weight(8));
			add(mark(two, "f3data"), 14);
			break;
		case COUNT: {
			head(Tr.t("Production", "Producție"));
			LinearLayout n = d.box();
			n.addView(d.t(Tr.t("Counted in the field", "Numărat în câmp"), 12.5f, true, d.dim));
			n.addView(d.t(ro.meteoalarm.android.core.Count.t(7.1) + " t/ha", 22, true, d.ink), d.gap(4));
			String[] cnt = { "496", "512", "480", "528", "488" };
			double[] est = { 7.0, 6.8, 7.0, 8.0, 6.7 };
			for (int i = 0; i < cnt.length; i++)
				n.addView(line((i + 1) + "   " + Tr.t("%n ears/m²", "%n spice/m²").replace("%n", cnt[i]), ro.meteoalarm.android.core.Count.t(est[i])), d.gap(i == 0 ? 8 : 6));
			LinearLayout nb = row();
			nb.addView(pill(Tr.t("Count in the field", "Numără în câmp"), true));
			n.addView(nb, d.gap(10));
			add(mark(n, "f3count"), 14);
			break;
		}
		case PLOT:
			head(Tr.t("Outline and Split", "Contur și Împarte"));
			add(field(150), 10);
			LinearLayout panel = d.box();
			panel.addView(segments(Tr.t("Outline", "Contur"), Tr.t("Split", "Împarte")));
			LinearLayout a = row();
			a.addView(pill(Tr.t("Find the edges", "Găsește marginile"), false), weight(0));
			a.addView(pill(Tr.t("Coordinates", "Coordonate"), false), weight(8));
			panel.addView(a, d.gap(8));
			LinearLayout tr = row();
			tr.addView(pill(Tr.t("Terrain", "Terenul"), false), weight(0));
			panel.addView(tr, d.gap(8));
			LinearLayout z = row();
			z.addView(pill("↶", false), weight(0));
			z.addView(pill("✓ " + Tr.t("Save", "Salvează"), true), weight(8));
			panel.addView(z, d.gap(8));
			add(mark(panel, "plot"), 10);
			break;
		case COORDS:
			head(Tr.t("Coordinates", "Coordonate"));
			LinearLayout w = d.col();
			LinearLayout sys = d.box();
			sys.addView(d.t(Tr.t("Coordinate system", "Sistem de coordonate"), 12.5f, true, d.dim));
			sys.addView(d.t("Stereo 70  ▾", 16, true, d.ink));
			w.addView(sys);
			w.addView(line("1   X 302409   Y 683727", null), d.gap(6));
			w.addView(line("2   X 302423   Y 684206", null), d.gap(6));
			LinearLayout x = row();
			x.addView(pill(Tr.t("Export CSV", "Exportă CSV"), false), weight(0));
			x.addView(pill(Tr.t("Export KML", "Exportă KML"), false), weight(8));
			w.addView(x, d.gap(8));
			w.addView(pill("✎ " + Tr.t("Edit", "Editează"), true), d.gap(8));
			add(mark(w, "coords"), 10);
			break;
		case HOW:
			head(split);
			LinearLayout how = d.box();
			how.addView(d.t(Tr.t("How you split", "Cum împarți"), 13, true, d.dim));
			how.addView(segments(Tr.t("Lengthwise", "Pe lungime"), Tr.t("Widthwise", "Pe lățime")), d.gap(4));
			how.addView(d.t(Tr.t("In how many parts", "În câte părți"), 13, true, d.dim), d.gap(8));
			how.addView(segments("2", "3", "4"), d.gap(4));
			how.addView(line(part("A"), "6,2 ha"), d.gap(8));
			how.addView(line(part("B"), "6,2 ha"), d.gap(6));
			add(mark(how, "s_how"), 14);
			break;
		case POINTS:
			head(split);
			LinearLayout pts = d.col();
			pts.addView(field(140));
			LinearLayout q = row();
			q.addView(pill(Tr.t("+ Point", "+ Punct"), false), weight(0));
			q.addView(pill("⌖ " + Tr.t("Point here", "Punct aici"), false), weight(8));
			pts.addView(q, d.gap(8));
			pts.addView(pill(Tr.t("Take the shared points", "Ia punctele comune"), false), d.gap(8));
			pts.addView(line("1   44,20000, 27,30300", "✎"), d.gap(8));
			add(mark(pts, "s_points"), 10);
			break;
		case CROPS:
			head(split);
			LinearLayout all = d.col();
			LinearLayout pa = d.box();
			LinearLayout h = row();
			h.addView(d.t(part("A") + " · 6,2 ha", 16, true, d.ink), weight(0));
			h.addView(d.t("✕", 18, true, d.dim));
			pa.addView(h);
			pa.addView(line(Tr.t("Now", "Acum"), Tr.t("Choose the crop", "Alege cultura")), d.gap(8));
			pa.addView(line(Tr.t("Next", "Urmează"), Tr.t("Choose the crop", "Alege cultura")), d.gap(6));
			all.addView(pa);
			all.addView(pill("✓ " + Tr.t("Save", "Salvează"), true), d.gap(10));
			add(mark(all, "s_crop"), 14);
			break;
		case HERE:
			head(Tr.t("Point here", "Punct aici"));
			LinearLayout g = d.col();
			LinearLayout t = row();
			t.addView(d.t("± 4 m", 14, true, d.dim), weight(0));
			t.addView(pill("⌖", false));
			g.addView(t);
			g.addView(line("1   44,20000, 27,30300", "± 4 m"), d.gap(6));
			g.addView(line("2   44,20000, 27,29700", "± 6 m"), d.gap(6));
			g.addView(d.t("📍 ± 5 m", 14, true, d.ink), d.gap(8));
			g.addView(pill("⌖ " + Tr.t("Point here", "Punct aici"), true), d.gap(8));
			add(mark(g, "here"), 14);
			break;
		case TERRAIN: {
			head(Tr.t("Parcels", "Parcele"));
			FrameLayout m = overMap();
			LinearLayout col = d.col();
			col.addView(round("layers"));
			col.addView(round("map"), d.gap(6));
			FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(d.px(52), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
			lp.setMargins(d.px(8), d.px(8), 0, 0);
			m.addView(mark(col, "layers"), lp);
			add(m, 10);
			break;
		}
		case SCALE: {
			head(Tr.t("Parcels", "Parcele"));
			FrameLayout m = overMap();
			LinearLayout sc = d.box();
			sc.addView(d.t("0          100 m          200 m", 12, true, d.ink));
			sc.addView(d.t("┗━━━━━━━┻━━━━━━━┛", 12, true, d.ink));
			FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
			lp.setMargins(0, d.px(8), d.px(8), 0);
			m.addView(mark(sc, "scale"), lp);
			add(m, 10);
			break;
		}
		case TWIN: {
			head(Tr.t("Terrain", "Terenul"));
			LinearLayout win = d.col();
			win.addView(field(110));
			win.addView(line(Tr.t("Slope", "Pantă"), "1–3 %"), d.gap(8));
			win.addView(line(Tr.t("Falls towards", "Coboară spre"), Tr.t("south-east", "sud-est")), d.gap(6));
			win.addView(line(Tr.t("Where water may gather", "Unde se poate aduna apa"), "0,3 ha"), d.gap(6));
			add(mark(win, "twin"), 10);
			break;
		}
		case PDF: {
			head(Tr.t("PDF report", "Raport PDF"));
			add(mark(new PdfSample(d.a), "pdfpage"), 14);
			break;
		}
		default: {
			head(Tr.t("Parcels", "Parcele"));
			add(field(170), 10);
			LinearLayout card = d.box();
			LinearLayout h2 = row();
			h2.addView(d.t("P1", 18, true, d.ink), weight(0));
			h2.addView(d.t("👁", 18, false, d.ink));
			card.addView(h2);
			LinearLayout h3 = row();
			h3.addView(d.t("12,4 ha", 14, false, d.dim), weight(0));
			h3.addView(pill(Tr.t("Terrain", "Terenul"), false));
			card.addView(h3);
			card.addView(pill(Tr.t("Coordinates", "Coordonate"), false), d.gap(8));
			add(mark(card, "cards"), 10);
		}
		}
	}

	private static String part(String code) {
		return Tr.t("Part %s", "Partea %s").replace("%s", code);
	}

	private void head(String s) {
		FitText t = new FitText(d.a, 1000, 0.5f).one(0.5f);
		t.setText(s);
		t.setTextSize(22 * d.fs);
		t.setTypeface(Typeface.DEFAULT_BOLD);
		t.setTextColor(d.ink);
		c.addView(t, d.gap(0));
	}

	private void add(View v, int top) {
		c.addView(v, d.gap(top));
	}

	private static View mark(View v, String key) {
		return Tour.mark(v, key);
	}

	private LinearLayout row() {
		LinearLayout r = new LinearLayout(d.a);
		r.setGravity(Gravity.CENTER_VERTICAL);
		return r;
	}

	private LinearLayout.LayoutParams weight(int left) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		l.leftMargin = d.px(left);
		return l;
	}

	private TextView pill(String s, boolean main) {
		TextView t = d.t(s, 14, true, main ? Tour.onAccent(d.accent) : d.ink);
		t.setGravity(Gravity.CENTER);
		t.setPadding(d.px(10), d.px(9), d.px(10), d.px(9));
		t.setBackground(Glass.pill(main ? d.accent : d.card, main ? 0 : d.edge, d.px(22), d.dp));
		return t;
	}

	/** A round button of the map with its icon. */
	private View round(String icon) {
		FrameLayout f = new FrameLayout(d.a);
		f.setBackground(Glass.pill(d.card, d.edge, d.px(22), d.dp));
		View v = new View(d.a);
		v.setBackground(new LineIcon(icon, d.ink));
		f.addView(v, new FrameLayout.LayoutParams(d.px(24), d.px(24), Gravity.CENTER));
		f.setMinimumHeight(d.px(44));
		return f;
	}

	/** The options side by side, the first one chosen. */
	private View segments(String... n) {
		LinearLayout r = row();
		for (int i = 0; i < n.length; i++) r.addView(pill(n[i], i == 0), weight(i == 0 ? 0 : 8));
		return r;
	}

	/** A row of a list: LEFT, and RIGHT at the end (or null). */
	private View line(String left, String right) {
		LinearLayout r = row();
		r.setPadding(d.px(12), d.px(8), d.px(12), d.px(8));
		r.setBackground(Glass.pill(d.card, d.edge, d.px(14), d.dp));
		r.addView(d.t(left, 14, true, d.ink), weight(0));
		if (right != null) r.addView(d.t(right, 14, false, d.accent));
		return r;
	}

	private View field(int high) {
		FrameLayout f = new FrameLayout(d.a);
		f.addView(d.fieldMap(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d.px(high)));
		return f;
	}

	private FrameLayout overMap() {
		FrameLayout f = new FrameLayout(d.a);
		f.addView(d.fieldMap(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d.px(190)));
		return f;
	}
}
