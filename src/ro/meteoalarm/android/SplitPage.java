package ro.meteoalarm.android;

import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ro.meteoalarm.android.core.Agro;
import ro.meteoalarm.android.core.Crops;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.280 (Viorel 01.12, mockup 02): splitting a parcel. A dotted line between 2 points on the
 * parcel's edge, along its length or across it; "+ Second line" adds 2 more points, for at most 4
 * subparcels (4A–4D). Each point moves along the edge with a finger, or its coordinates are typed
 * (✎). The subparcels are coloured by their crop's type; their areas and shares are worked out
 * (the share can be corrected). Done goes back to the edit page, where each subparcel gets its
 * crop; Save keeps it all.
 */
final class SplitPage {
	interface Host {
		void done();

		void cancel();
	}

	private final FarmActivity act;
	private final UiKit k;
	private final FrameLayout root;
	private final Parcels.Parcel p;
	/** The crops being edited (changed here; the edit page saves them). */
	private final Crops.State st;
	private final Host host;
	/** The lines as moved here (copied into ST with Done). */
	private final List<double[]> cuts = new ArrayList<double[]>();
	private final List<Crops.Sub> subs = new ArrayList<Crops.Sub>();
	private MapView map;
	private LinearLayout pointsBox, legendBox;
	private TextView modeChip, lineChip, info;
	private boolean length = true;
	private UiKit.Sheet sheet;

	SplitPage(FarmActivity act, UiKit k, FrameLayout root, Parcels.Parcel p, Crops.State st, Host host) {
		this.act = act;
		this.k = k;
		this.root = root;
		this.p = p;
		this.st = st;
		this.host = host;
		for (double[] c : st.cuts) cuts.add(c.clone());
		for (Crops.Sub s : st.subs) subs.add(s);
		if (cuts.isEmpty()) {
			double[] c = Crops.firstCut(p.corners, true);
			if (c != null) cuts.add(c);
		}
		fitSubs();
	}

	boolean back() {
		if (sheet != null && sheet.open()) {
			sheet.close();
			return true;
		}
		return false;
	}

	/** As many subparcels as pieces; the new ones without a crop, the extra ones dropped. */
	private void fitSubs() {
		int n = Math.max(1, Crops.pieces(p.corners, cuts).size());
		while (subs.size() < n) {
			Crops.Sub s = new Crops.Sub();
			s.code = (char) ('A' + subs.size());
			subs.add(s);
		}
		while (subs.size() > n) subs.remove(subs.size() - 1);
		for (int i = 0; i < subs.size(); i++) subs.get(i).code = (char) ('A' + i);
	}

	private int[] colors() {
		Crops.State t = new Crops.State();
		t.subs.clear();
		t.subs.addAll(subs);
		return Crops.colors(t);
	}

	private String[] labels() {
		List<double[]> pcs = Crops.pieces(p.corners, cuts);
		Crops.State t = new Crops.State();
		t.subs.clear();
		t.subs.addAll(subs);
		double[] sh = Crops.shares(t, pcs);
		double all = !Double.isNaN(st.declared) ? st.declared : p.hectares();
		String[] l = new String[pcs.size()];
		for (int i = 0; i < l.length; i++) {
			Crops.Sub s = i < subs.size() ? subs.get(i) : null;
			Agro.Crop c = s != null ? s.crop() : null;
			String code = Crops.code(p.name, (char) ('A' + i), true);
			String ha = Double.isNaN(all) ? "" : String.format(Locale.ROOT, "%.2f", all * sh[i] / 100).replace('.', ',') + " ha · ";
			l[i] = code + (c != null ? " " + c.name() : "") + "\n" + ha + Math.round(sh[i]) + "%";
		}
		return l;
	}

	void show() {
		root.removeAllViews();
		LinearLayout col = k.col();
		root.addView(col, Tour.pageLp());
		LinearLayout hdr = k.row();
		hdr.setPadding(k.px(6), k.px(4), k.px(10), k.px(4));
		hdr.addView(k.iconBtn("back", Tr.t("Back without changes", "Înapoi fără schimbări"), new Runnable() {
			public void run() {
				host.cancel();
			}
		}));
		TextView t = k.line(Tr.t("Split ", "Împarte ") + p.name, 21, k.ink, true);
		t.setPadding(k.px(8), 0, k.px(8), 0);
		hdr.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
		TextView ok = k.button(Tr.t("Done", "Gata"), true);
		ok.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				done();
			}
		});
		hdr.addView(ok, new LinearLayout.LayoutParams(-2, -2));
		col.addView(hdr, new LinearLayout.LayoutParams(-1, k.px(64)));
		ScrollView sv = new ScrollView(act);
		col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
		LinearLayout body = k.col();
		body.setPadding(k.px(14), k.px(4), k.px(14), k.px(20 + HelpButton.ROOM)); // v3.032: the page runs to the edge, the (?) stands over the end of what scrolls
		FrameLayout centre = new FrameLayout(act);
		int w = Math.min(Tour.pageW(act), k.px(600));
		centre.addView(body, new FrameLayout.LayoutParams(w, -2, Gravity.CENTER_HORIZONTAL));
		sv.addView(centre);

		// The map with the parcel, its pieces, the lines and their points.
		FrameLayout box = new FrameLayout(act);
		box.setBackground(k.round(k.card, k.px(18), k.edge));
		box.setClipToOutline(true);
		map = new MapView(act);
		map.setDark(k.dark);
		map.clean();
		map.setStyle(1);
		map.setNight(false);
		map.center(p.lat, p.lon);
		map.setZoom(16);
		map.setSplit(p.corners, cuts, colors(), labels(), new MapView.SplitMoved() {
			public void moved(boolean live) {
				if (!live) {
					fitSubs();
					map.splitLook(colors(), labels());
					points();
					Log.i(act, "FERMIER", "împărțire: punct mutat pe margine");
				}
			}
		});
		box.addView(map, new FrameLayout.LayoutParams(-1, -1));
		map.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t2, int r, int b, int ol, int ot, int or, int ob) {
				if (r - l != or - ol || b - t2 != ob - ot) map.fitCorners(p.corners, p.lat, p.lon, k.px(30), k.px(70), k.px(30), k.px(30));
			}
		});
		LinearLayout chips = k.row();
		chips.setPadding(k.px(10), k.px(10), k.px(10), 0);
		modeChip = chip("", new View.OnClickListener() {
			public void onClick(View v) {
				// the first line along the length or across it (the second one is the other way)
				length = !length;
				double[] c = Crops.firstCut(p.corners, length);
				if (c != null) cuts.set(0, c);
				if (cuts.size() > 1) {
					double[] c2 = Crops.firstCut(p.corners, !length);
					if (c2 != null) cuts.set(1, c2);
				}
				refresh();
			}
		});
		chips.addView(modeChip);
		chips.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1));
		lineChip = chip("", new View.OnClickListener() {
			public void onClick(View v) {
				if (cuts.size() < 2) {
					double[] c2 = Crops.firstCut(p.corners, !length);
					if (c2 != null) cuts.add(c2);
					Log.i(act, "FERMIER", "împărțire: a doua linie");
				} else {
					cuts.remove(1);
					Log.i(act, "FERMIER", "împărțire: fără a doua linie");
				}
				refresh();
			}
		});
		chips.addView(lineChip);
		box.addView(chips, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
		ScaleBar scale = new ScaleBar(act, map, k.dark);
		FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT);
		sl.setMargins(k.px(8), 0, 0, k.px(22));
		box.addView(scale, sl);
		body.addView(Tour.mark(box, "box"), new LinearLayout.LayoutParams(-1, Math.round(Math.min(k.px(440), act.getResources().getDisplayMetrics().heightPixels * 0.5f))));
		legendBox = k.col();
		body.addView(Tour.mark(legendBox, "legend"));
		body.addView(k.caps(Tr.t("Split points", "Punctele de împărțire")));
		pointsBox = k.col();
		body.addView(pointsBox);
		info = TextSize.fixed(k.text(Tr.t("Drag a point along the edge, or type its coordinates (✎). The colours follow each subparcel's crop type.",
				"Tragi punctul pe margine sau îi scrii coordonatele (✎). Culorile urmează tipul culturii fiecărei subparcele."), 13, k.dim, false), 13);
		body.addView(info, k.lp(-1, -2, 8));
		body.addView(k.caps(Tr.t("Shares", "Procente")));
		sharesBox = k.col();
		body.addView(Tour.mark(sharesBox, "shares"));
		refresh();
	}

	private LinearLayout sharesBox;

	private TextView chip(String s, View.OnClickListener l) {
		TextView v = k.text(s, 14.5f, 0xFFFFFFFF, true);
		v.setGravity(Gravity.CENTER);
		v.setMinHeight(k.px(44));
		v.setPadding(k.px(16), 0, k.px(16), 0);
		v.setBackground(k.round(0xCC1A1A1A, k.px(22), 0x40FFFFFF));
		v.setOnClickListener(l);
		return v;
	}

	private void refresh() {
		fitSubs();
		modeChip.setText(cuts.size() > 1 ? Tr.t("Length + width", "Lungime + lățime") : length ? Tr.t("Along the length", "Pe lungime") : Tr.t("Across", "Pe lățime"));
		lineChip.setText(cuts.size() > 1 ? "− " + Tr.t("Second line", "A doua linie") : "+ " + Tr.t("Second line", "A doua linie"));
		map.splitLook(colors(), labels());
		points();
		legend();
	}

	private void legend() {
		legendBox.removeAllViews();
		UiKit.Wrap w = new UiKit.Wrap(act, k.px(10));
		int[] types = { Agro.WINTER, Agro.SPRING, Agro.VEG, Agro.TREES, Agro.FORAGE };
		String[] names = { Tr.t("winter cereals", "păioase"), Tr.t("row crops", "prășitoare"), Tr.t("vegetables", "legume"), Tr.t("orchard / vine", "pomi-vie"), Tr.t("forage", "furaje") };
		for (int i = 0; i < types.length; i++) {
			LinearLayout r = k.row();
			r.addView(k.swatch(Crops.color(types[i], 0), null), new LinearLayout.LayoutParams(k.px(14), k.px(14)));
			TextView t = k.text(" " + names[i], 13, k.dim, false);
			r.addView(t);
			w.addView(r);
		}
		legendBox.setPadding(k.px(4), k.px(8), 0, 0);
		legendBox.addView(w);
	}

	/** The points' coordinates, each with ✎ to type them. */
	private void points() {
		pointsBox.removeAllViews();
		LinearLayout card = k.cardBox();
		card.setPadding(k.px(12), k.px(4), k.px(8), k.px(4));
		for (int i = 0; i < cuts.size() * 2; i++) {
			final int idx = i;
			double[] c = cuts.get(i / 2);
			double la = c[(i % 2) * 2], lo = c[(i % 2) * 2 + 1];
			LinearLayout r = k.row();
			r.setMinimumHeight(k.px(52));
			TextView n = k.text(String.valueOf(i + 1), 14, 0xFF1A1A1A, true);
			n.setGravity(Gravity.CENTER);
			n.setBackground(k.round(0xFFFFFFFF, k.px(15), k.edge));
			r.addView(n, new LinearLayout.LayoutParams(k.px(30), k.px(30)));
			TextView v = k.text(String.format(Locale.ROOT, "%.5f, %.5f", la, lo), 15, k.ink, false);
			v.setTypeface(android.graphics.Typeface.MONOSPACE);
			r.addView(v, k.weight(12));
			r.addView(k.iconBtn("pencil", Tr.t("Type the coordinates of point ", "Scrie coordonatele punctului ") + (i + 1), new Runnable() {
				public void run() {
					typePoint(idx);
				}
			}));
			if (i > 0) {
				View line = new View(act);
				line.setBackgroundColor(k.edge);
				card.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, k.px(1))));
			}
			card.addView(r);
		}
		pointsBox.addView(card);
		shares();
	}

	/** The share of each subparcel: worked out from the lines; a tap lets the farmer correct it. */
	private void shares() {
		if (sharesBox == null) return;
		sharesBox.removeAllViews();
		List<double[]> pcs = Crops.pieces(p.corners, cuts);
		Crops.State t = new Crops.State();
		t.subs.clear();
		t.subs.addAll(subs);
		double[] sh = Crops.shares(t, pcs);
		int[] cols = colors();
		UiKit.Wrap w = new UiKit.Wrap(act, k.px(8));
		for (int i = 0; i < subs.size(); i++) {
			final int idx = i;
			final Crops.Sub s = subs.get(i);
			String code = Crops.code(p.name, s.code, true);
			LinearLayout r = k.row();
			r.setBackground(k.round(0, k.px(22), Double.isNaN(s.pct) ? k.edge : k.accent));
			r.setPadding(k.px(10), 0, k.px(14), 0);
			r.setMinimumHeight(k.px(44));
			r.addView(k.swatch(cols[i], null), new LinearLayout.LayoutParams(k.px(14), k.px(14)));
			r.addView(k.text(" " + code + " · " + Math.round(sh[i]) + "%" + (Double.isNaN(s.pct) ? "" : " ✎"), 14.5f, k.ink, true));
			r.setContentDescription(code + ", " + Math.round(sh[i]) + "%. " + Tr.t("Correct the share", "Corectează procentul"));
			r.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					typeShare(idx);
				}
			});
			w.addView(r);
		}
		sharesBox.addView(w);
	}

	private void typeShare(final int i) {
		final Crops.Sub s = subs.get(i);
		sheet = k.new Sheet(root, "split", Tr.t("Share of ", "Procentul pentru ") + Crops.code(p.name, s.code, true));
		LinearLayout c = k.col();
		final EditText e = k.field(c, Tr.t("Share of the parcel (%)", "Procent din parcelă (%)"), Double.isNaN(s.pct) ? "" : Crops.num(s.pct), Tr.t("empty: from the lines", "gol: din linii"), true);
		c.addView(TextSize.fixed(k.text(Tr.t("Leave it empty to work it out from the lines.", "Lasă gol ca să se calculeze din linii."), 13, k.dim, false), 13), k.lp(-1, -2, 6));
		sheet.buttons(c, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				double v = UiKit.num(e);
				s.pct = Double.isNaN(v) ? Double.NaN : Math.max(1, Math.min(99, v));
				sheet.close();
				refresh();
			}
		});
				Tour.mark((View) e.getTag(), "sh_pct");
		sheet.tour(WinTours.splitShare());
		sheet.show(c);
	}

	private void typePoint(final int i) {
		final double[] c = cuts.get(i / 2);
		sheet = k.new Sheet(root, "pencil", Tr.t("Point ", "Punctul ") + (i + 1));
		LinearLayout box = k.col();
		final EditText la = k.field(box, Tr.t("Latitude", "Latitudine"), String.format(Locale.ROOT, "%.6f", c[(i % 2) * 2]), "44.21437", true);
		final EditText lo = k.field(box, Tr.t("Longitude", "Longitudine"), String.format(Locale.ROOT, "%.6f", c[(i % 2) * 2 + 1]), "27.30562", true);
		box.addView(TextSize.fixed(k.text(Tr.t("The point is put on the parcel's edge, at the place nearest to these coordinates.", "Punctul se pune pe marginea parcelei, în locul cel mai apropiat de aceste coordonate."), 13, k.dim, false), 13), k.lp(-1, -2, 6));
		sheet.buttons(box, Tr.t("Save", "Salvează"), new Runnable() {
			public void run() {
				double a = UiKit.num(la), b = UiKit.num(lo);
				if (Double.isNaN(a) || Double.isNaN(b) || Math.abs(a) > 90 || Math.abs(b) > 180) {
					la.setError(Tr.t("Check the numbers", "Verifică numerele"));
					return;
				}
				double[] on = Crops.onEdge(p.corners, a, b);
				c[(i % 2) * 2] = on[0];
				c[(i % 2) * 2 + 1] = on[1];
				sheet.close();
				Log.i(act, "FERMIER", "împărțire: punctul " + (i + 1) + " scris de mână");
				refresh();
			}
		});
				Tour.mark((View) la.getTag(), "pt_lat");
		Tour.mark((View) lo.getTag(), "pt_lon");
		sheet.tour(WinTours.splitPoint());
		sheet.show(box);
	}

	private void done() {
		fitSubs();
		if (Crops.pieces(p.corners, cuts).size() < 2) {
			android.widget.Toast.makeText(act, Tr.t("The line does not cut the parcel: move its points onto two different sides.",
					"Linia nu taie parcela: mută punctele pe două laturi diferite."), android.widget.Toast.LENGTH_LONG).show();
			return;
		}
		st.cuts.clear();
		st.cuts.addAll(cuts);
		st.polys.clear();
		st.subs.clear();
		st.subs.addAll(subs);
		Log.i(act, "FERMIER", "împărțire gata: " + subs.size() + " subparcele (se salvează cu Salvează)");
		host.done();
	}
}
