package ro.meteoalarm.android;

import android.graphics.Bitmap;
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
 * v3.012 (Viorel 27.12, Fermier 3.0): the pencil opens the parcel on the map. One map, two ways of
 * working on it: the outline (the corners move with a finger, "+" on a side adds one) and the split
 * (a line drawn across the parcel). One Save keeps both.
 */
final class PlotPage {
	static final int OUTLINE = 0, SPLIT = 1;

	private final FarmActivity act;
	private final UiKit k;
	private final FrameLayout root;
	final long id;
	int mode;
	private final Parcels.Parcel p;
	private final Crops.State st0;
	Crops.State st;
	private double[] corners;

	/** One step back: the corners and the split as they were. */
	private static final class Snap {
		final double[] corners;
		final Crops.State st;

		Snap(double[] corners, Crops.State st) {
			this.corners = corners.clone();
			this.st = st.copy();
		}
	}

	private final List<Snap> undo = new ArrayList<Snap>();
	private Snap last;

	private MapView map;
	private LinearLayout panelBody;
	private TextView haText, countText;
	private View undoBtn;
	private ScaleBar scale;
	private LinearLayout panel;
	private FrameLayout page;
	private UiKit.Sheet sheet;
	private double keptLat = Double.NaN, keptLon, keptZoom;
	private int findRun;
	private boolean wasLand, sideways;
	/** The message under the hint (the edges not found), empty otherwise. */
	private String note = "";

	PlotPage(FarmActivity act, UiKit k, FrameLayout root, Parcels.Parcel src, int mode) {
		this.act = act;
		this.k = k;
		this.root = root;
		this.id = src.id;
		this.mode = mode;
		p = Parcels.Parcel.of(src.line());
		st = CropStore.state(act, src);
		st0 = st.copy();
		corners = src.corners.clone();
		last = new Snap(corners, st);
	}

	// The help's and the tutorial's words about the parcel maps (v3.012).

	static String helpPlot() {
		return Tr.t("In Fermier 3.0 the pencil opens the parcel on the map. Outline: drag a corner, + on a side adds one, a long press deletes it, Find the edges reads them from the satellite. Split: draw a line across the parcel, or take 2 equal parts; tap a part to choose its crop. One Save keeps both; ↶ undoes a step.",
				"În Fermier 3.0, creionul deschide parcela pe hartă. Contur: tragi de un colț, + pe o latură adaugă unul, apăsarea lungă îl șterge, „Găsește marginile” le citește din satelit. Împarte: tragi o linie peste parcelă sau alegi 2 părți egale; atingi o parte ca să-i alegi cultura. O singură salvare le păstrează pe amândouă; ↶ anulează un pas.");
	}

	static String helpScale() {
		return Tr.t("The line at the bottom left of the parcel maps is always 2 cm long; its numbers change with the zoom. Tap it to read what 1 cm on the screen means on the ground. The map zooms no closer than where its pictures stay clear.",
				"Linia din stânga jos a hărților cu parcele are mereu 2 cm; cifrele ei se schimbă când mărești. Atinge-o ca să vezi cât înseamnă 1 cm de pe ecran pe teren. Harta nu mărește mai mult decât are imagini clare.");
	}

	static String helpGround() {
		return Tr.t("In the layers' box, Terrain goes over the satellite or the map: green is lower, orange higher, the arrows point downhill and the hatched places may hold water (tap the warning). The relief downloads by itself; on the parcel's page, Terrain downloads it by hand.",
				"În caseta de straturi, Terenul se pune peste satelit sau hartă: verde e mai jos, portocaliu mai sus, săgețile arată încotro coboară, iar în locurile hașurate poate bălti apa (atinge avertizarea). Relieful se descarcă singur; pe pagina parcelei, Terenul îl descarcă manual.");
	}

	boolean back() {
		if (sheet != null && sheet.open()) {
			sheet.close();
			return true;
		}
		return false;
	}

	/** The parcel as it stands on this page (not saved yet). */
	Parcels.Parcel working() {
		Parcels.Parcel q = Parcels.Parcel.of(p.line());
		q.corners = corners.clone();
		return q;
	}

	private void commit() {
		undo.add(last);
		if (undo.size() > 30) undo.remove(0);
		last = new Snap(corners, st);
		note = "";
		if (undoBtn != null) {
			undoBtn.setAlpha(1f);
			undoBtn.setEnabled(true);
		}
	}

	private void stepBack() {
		if (undo.isEmpty()) return;
		Snap s = undo.remove(undo.size() - 1);
		corners = s.corners.clone();
		st.cuts.clear();
		st.cuts.addAll(s.st.copy().cuts);
		st.subs.clear();
		st.subs.addAll(s.st.copy().subs);
		last = new Snap(corners, st);
		undoBtn.setAlpha(undo.isEmpty() ? 0.4f : 1f);
		undoBtn.setEnabled(!undo.isEmpty());
		Log3.i(act, "CONTUR", p.name + ": înapoi un pas");
		refresh();
	}

	private int n() {
		return corners.length / 2;
	}

	private String ha(double v) {
		return Double.isNaN(v) ? "–" : String.format(Locale.ROOT, v >= 10 ? "%.1f" : "%.2f", v).replace('.', ',') + " ha";
	}

	private double hectares(double[] c) {
		Parcels.Parcel q = Parcels.Parcel.of(p.line());
		q.corners = c;
		return q.hectares();
	}

	// --- The page -------------------------------------------------------------------------------

	void show() {
		if (map != null && map.getWidth() > 0) {
			keptLat = map.lat();
			keptLon = map.lon();
			keptZoom = map.zoom();
		}
		root.removeAllViews();
		findRun++;
		android.util.DisplayMetrics dm = act.getResources().getDisplayMetrics();
		final boolean land = dm.widthPixels > dm.heightPixels, tab = TextSize.tablet(act);
		// Turned: the parcel is fitted again in the free part of the new screen.
		if (land != wasLand) keptLat = Double.NaN;
		wasLand = land;
		sideways = land;
		page = new FrameLayout(act);
		root.addView(page, new FrameLayout.LayoutParams(-1, -1));
		map = new MapView(act);
		map.setDark(k.dark);
		map.clean();
		map.centrePin = false;
		map.setStyle(Fetcher.prefs(act).getInt("mapStyle", 1));
		if (!Double.isNaN(keptLat)) {
			map.setZoom(keptZoom);
			map.center(keptLat, keptLon);
		} else {
			map.center(p.lat, p.lon);
			map.setZoom(16);
		}
		page.addView(map, new FrameLayout.LayoutParams(-1, -1));
		act.plotMap(map);

		final int fb = k.px(tab ? 46 : 42), mg = k.px(12);
		final int panelW = Math.min(k.px(tab ? 380 : 320), dm.widthPixels / 2);
		TextView back = round("‹", 26, Tr.t("Back without saving", "Înapoi fără salvare"));
		back.setPadding(0, 0, 0, k.px(4));
		back.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				act.onBackPressed();
			}
		});
		FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(fb + k.px(6), fb + k.px(6), Gravity.TOP | Gravity.LEFT);
		bl.setMargins(mg, mg, 0, 0);
		page.addView(back, bl);
		LinearLayout cap = k.row();
		cap.setBackground(Glass.pill(Glass.alpha(k.page, 0.86f), Glass.edge(k.dark), k.px(30), k.dp));
		cap.setElevation(k.px(3));
		cap.setPadding(k.px(4), k.px(4), k.px(4), k.px(4));
		TextView un = k.text("↶", 22, k.ink, true);
		un.setGravity(Gravity.CENTER);
		un.setBackground(Glass.pill(Glass.disc(k.dark), 0, k.px(30), k.dp));
		un.setContentDescription(Tr.t("One step back", "Înapoi un pas"));
		un.setAlpha(undo.isEmpty() ? 0.4f : 1f);
		un.setEnabled(!undo.isEmpty());
		un.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				stepBack();
			}
		});
		undoBtn = un;
		cap.addView(Tour.mark(un, "undo"), new LinearLayout.LayoutParams(fb, fb));
		View gps = act.crosshair();
		gps.setBackground(Glass.pill(Glass.disc(k.dark), 0, k.px(30), k.dp));
		gps.setContentDescription(Tr.t("Precise location (GPS)", "Localizare precisă (GPS)"));
		gps.setClickable(true);
		gps.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				act.gpsOnMap();
			}
		});
		LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(fb, fb);
		gl.leftMargin = k.px(6);
		cap.addView(gps, gl);
		FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
		cl.setMargins(0, mg, land ? panelW + 2 * mg : mg, 0);
		page.addView(cap, cl);
		act.plotFloats(page, map, tab, fb + k.px(14));

		// The panel: at the bottom in portrait, at the right in landscape; Save never scrolls away.
		final int maxH = land ? Integer.MAX_VALUE : Math.round(dm.heightPixels * (dm.heightPixels / dm.density < 700 ? 0.44f : 0.48f));
		panel = new LinearLayout(act) {
			@Override
			protected void onMeasure(int w, int h) {
				if (!land) h = MeasureSpec.makeMeasureSpec(Math.min(maxH, MeasureSpec.getSize(h)), MeasureSpec.AT_MOST);
				super.onMeasure(w, h);
			}
		};
		panel.setOrientation(LinearLayout.VERTICAL);
		panel.setBackground(Glass.pill(Glass.alpha(k.page, 0.93f), Glass.edge(k.dark), k.px(22), k.dp));
		panel.setElevation(k.px(5));
		panel.setClickable(true);
		panel.setPadding(k.px(16), k.px(10), k.px(16), k.px(10));
		final int under = mg;
		ScrollView sv = new ScrollView(act);
		sv.setScrollbarFadingEnabled(false);
		panelBody = k.col();
		sv.addView(panelBody);
		panel.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
		sv.setLayoutParams(new LinearLayout.LayoutParams(-1, -2, 0));
		((LinearLayout.LayoutParams) sv.getLayoutParams()).weight = 0;
		LinearLayout foot = k.row();
		foot.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
		TextView save = k.button("✓ " + Tr.t("Save", "Salvează"), true);
		save.setMinHeight(k.px(46));
		save.setPadding(k.px(22), 0, k.px(22), 0);
		save.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				save();
			}
		});
		foot.addView(Tour.mark(save, "plotsave"), new LinearLayout.LayoutParams(-2, -2));
		// The panel's scroll takes what Save leaves.
		panel.removeAllViews();
		LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
		sl.weight = 1;
		panel.addView(sv, sl);
		LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
		fl.topMargin = k.px(8);
		panel.addView(foot, fl);
		FrameLayout.LayoutParams pl = land ? new FrameLayout.LayoutParams(panelW, -2, Gravity.BOTTOM | Gravity.RIGHT) : new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
		pl.setMargins(mg, mg, mg, under);
		// The (?) button stands on the panel's corner: Save keeps left of it.
		foot.setPadding(0, 0, k.px(HelpButton.ROOM), 0);
		page.addView(Tour.mark(panel, "plotpanel"), pl);

		scale = new ScaleBar(act, map, k.dark);
		scale.withLegend = false;
		scale.topLimit = mg + fb + k.px(16);
		final FrameLayout.LayoutParams scl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT);
		scl.setMargins(mg, 0, 0, mg);
		page.addView(Tour.mark(scale, "scale"), scl);

		map.setOnTerrainTap(new MapView.TerrainTap() {
			public void tapped(TerrainLayer.Item item) {
				act.terrainDetails(item);
			}
		});
		refresh();

		// The parcel in the free part of the map, fitted again if the screen's size settles later,
		// until the farmer moves or zooms the map.
		final boolean fit = Double.isNaN(keptLat);
		final Runnable place = new Runnable() {
			public void run() {
				int ph = panel.getHeight();
				if (ph <= 0 || map.getWidth() == 0) return;
				int bottom = land ? k.px(22) : ph + under + k.px(22);
				// Where the layers' box comes down as far as the scale, the scale stands beside it.
				int boxEnd = k.px(12) + fb + k.px(14) + (land ? 1 : 2) * (fb + k.px(8)) + fb + k.px(30) + (TerrainLayer.on(act) ? fb : 0);
				int left = page.getHeight() - bottom - scale.getMeasuredHeight() < boxEnd ? k.px(12) + fb + k.px(10) : k.px(12);
				if (scl.bottomMargin != bottom || scl.leftMargin != left) {
					scl.leftMargin = left;
					scl.bottomMargin = bottom;
					scale.setLayoutParams(scl);
				}
				map.attLift(land ? 0 : ph + under + k.px(2));
				if (fit && !map.touched()) {
					if (land) map.fitCorners(corners, p.lat, p.lon, k.px(144), k.px(70), panelW + 2 * k.px(12) + k.px(16), k.px(70));
					else map.fitCorners(corners, p.lat, p.lon, k.px(68), k.px(72), k.px(24), ph + under + k.px(66));
				}
			}
		};
		View.OnLayoutChangeListener again = new View.OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
				if (r - l != or - ol || b - t != ob - ot) v.post(place);
			}
		};
		map.addOnLayoutChangeListener(again);
		// Only the first settling of the panel fits the map again: later its height follows the mode.
		panel.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
			boolean first = true;

			public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
				if (b - t == ob - ot) return;
				if (first) v.post(place);
				else v.post(new Runnable() {
					public void run() {
						int ph = panel.getHeight();
						if (!land) {
							scl.bottomMargin = ph + under + k.px(22);
							scale.setLayoutParams(scl);
							map.attLift(ph + under + k.px(2));
						}
					}
				});
				first = false;
			}
		});
	}

	private TextView round(String s, float sp, String say) {
		TextView t = k.text(s, sp, k.ink, true);
		t.setGravity(Gravity.CENTER);
		t.setContentDescription(say);
		t.setBackground(Glass.pill(Glass.alpha(k.page, 0.86f), Glass.edge(k.dark), k.px(30), k.dp));
		t.setElevation(k.px(3));
		return t;
	}

	/** The terrain of this parcel as it stands now, when the layer is on. */
	void terrain() {
		if (map == null) return;
		if (!TerrainLayer.on(act)) map.setTerrain(null);
		else {
			List<TerrainLayer.Item> l = new ArrayList<TerrainLayer.Item>();
			TerrainLayer.Item it = TerrainLayer.item(act, id, p.name, corners);
			if (it != null) l.add(it);
			map.setTerrain(l);
		}
		if (scale != null) {
			scale.requestLayout();
			scale.invalidate();
		}
	}

	/** The map and the panel drawn again from the page's state. */
	private void refresh() {
		fitSubs();
		map.setSplitDraw(null);
		map.setEdgeAdd(null);
		if (mode == OUTLINE) {
			map.setSplit(null, null, null, null, null);
			map.setCorners(corners, new MapView.CornersMoved() {
				public void moved(double[] c) {
					setCorners(c);
					Log3.i(act, "CONTUR", p.name + ": colț mutat · " + ha(hectares(corners)));
				}

				public void longPressed(int i) {
					if (n() <= 4) {
						act.toast(Tr.t("A parcel keeps at least 4 points.", "O parcelă păstrează cel puțin 4 puncte."));
						return;
					}
					double[] c = new double[corners.length - 2];
					for (int a = 0, b = 0; a < n(); a++)
						if (a != i) {
							c[2 * b] = corners[2 * a];
							c[2 * b + 1] = corners[2 * a + 1];
							b++;
						}
					setCorners(c);
					Log3.i(act, "CONTUR", p.name + ": punct șters (" + n() + ")");
				}
			});
			map.setOnDragging(new Runnable() {
				public void run() {
					if (haText != null) haText.setText(ha(hectares(map.cornersNow())));
				}
			});
			if (n() < 7) map.setEdgeAdd(new MapView.EdgeAdd() {
				public void add(int after) {
					int next = (after + 1) % n();
					double[] c = new double[corners.length + 2];
					for (int a = 0, b = 0; a < n(); a++) {
						c[2 * b] = corners[2 * a];
						c[2 * b + 1] = corners[2 * a + 1];
						b++;
						if (a == after) {
							c[2 * b] = (corners[2 * a] + corners[2 * next]) / 2;
							c[2 * b + 1] = (corners[2 * a + 1] + corners[2 * next + 1]) / 2;
							b++;
						}
					}
					setCorners(c);
					Log3.i(act, "CONTUR", p.name + ": punct adăugat (" + n() + ")");
				}
			});
		} else {
			map.setCorners(null, null);
			map.setSplit(corners, st.cuts, Crops.colors(st), st.cuts.isEmpty() ? null : labels(), new MapView.SplitMoved() {
				public void moved(boolean live) {
					fitSubs();
					map.splitLook(Crops.colors(st), labels());
					if (!live) {
						commit();
						panel();
						Log3.i(act, "ÎMPARTE", p.name + ": punct mutat pe margine");
					}
				}
			});
			map.setSplitDraw(new MapView.SplitDraw() {
				public void line(double[] from, double[] to) {
					double[] cut = lineCut(corners, from, to);
					if (cut == null) return;
					if (st.cuts.isEmpty()) st.cuts.add(cut);
					else st.cuts.set(st.cuts.size() - 1, cut);
					if (Crops.pieces(corners, st.cuts).size() < 2) {
						st.cuts.remove(st.cuts.size() - 1);
						return;
					}
					fitSubs();
					commit();
					refresh();
					Log3.i(act, "ÎMPARTE", p.name + ": linie trasă · " + st.subs.size() + " părți");
				}

				public void piece(int i) {
					if (i < st.subs.size() && st.split()) cropSheet(i);
				}
			});
		}
		terrain();
		panel();
	}

	/** New corners: kept, the split lines moved onto the new edges. */
	private void setCorners(double[] c) {
		corners = c.clone();
		for (double[] cut : st.cuts)
			for (int e = 0; e < 2; e++) {
				double[] on = Crops.onEdge(corners, cut[2 * e], cut[2 * e + 1]);
				cut[2 * e] = on[0];
				cut[2 * e + 1] = on[1];
			}
		fitSubs();
		commit();
		refresh();
	}

	/** As many subparcels as pieces; the new ones without a crop, the extra ones dropped. */
	private void fitSubs() {
		int n = Math.max(1, Crops.pieces(corners, st.cuts).size());
		while (st.subs.size() < n) st.subs.add(new Crops.Sub());
		while (st.subs.size() > n) st.subs.remove(st.subs.size() - 1);
		for (int i = 0; i < n; i++) st.subs.get(i).code = (char) ('A' + i);
	}

	private double[] shares() {
		return Crops.shares(st, Crops.pieces(corners, st.cuts));
	}

	private double all() {
		return !Double.isNaN(st.declared) ? st.declared : hectares(corners);
	}

	private String[] labels() {
		double[] sh = shares();
		String[] l = new String[sh.length];
		for (int i = 0; i < l.length; i++) l[i] = (char) ('A' + i) + " · " + ha(all() * sh[i] / 100) + "\n" + Math.round(sh[i]) + " %";
		return l;
	}

	// --- The panel ------------------------------------------------------------------------------

	private void panel() {
		panelBody.removeAllViews();
		haText = countText = null;
		// The name and the two ways on one row when there is room for both.
		UiKit.Wrap head = new UiKit.Wrap(act, k.px(10));
		TextView name = k.text(p.name, 19, k.ink, true);
		name.setMinHeight(k.px(50));
		name.setGravity(Gravity.CENTER_VERTICAL);
		head.addView(name);
		LinearLayout seg = k.row();
		seg.setBackground(Glass.pill(Glass.disc(k.dark), 0, k.px(26), k.dp));
		seg.setPadding(k.px(3), k.px(3), k.px(3), k.px(3));
		String[] names = { Tr.t("Outline", "Contur"), Tr.t("Split", "Împarte") };
		for (int i = 0; i < 2; i++) {
			final int m = i;
			TextView t = k.text(names[i], 15.5f, mode == i ? k.onAcc : k.ink, true);
			t.setGravity(Gravity.CENTER);
			t.setMinHeight(k.px(44));
			t.setPadding(k.px(20), 0, k.px(20), 0);
			if (mode == i) t.setBackground(k.round(k.accent, k.px(22), 0));
			t.setSelected(mode == i);
			t.setContentDescription(names[i] + (mode == i ? ", " + Tr.t("selected", "ales") : ""));
			t.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					if (mode == m) return;
					mode = m;
					note = "";
					Log3.i(act, m == OUTLINE ? "CONTUR" : "ÎMPARTE", p.name + ": deschis");
					refresh();
				}
			});
			seg.addView(t);
		}
		head.addView(Tour.mark(seg, "plotmode"));
		panelBody.addView(head, k.lp(-1, -2, 0));
		UiKit.Wrap chips = new UiKit.Wrap(act, k.px(8));
		TextView hint;
		if (mode == OUTLINE) {
			LinearLayout r = k.row();
			haText = k.text(ha(hectares(corners)), 24, k.ink, true);
			r.addView(haText, k.weight(0));
			countText = k.text(Tr.t("%n corners", "%n colțuri").replace("%n", "" + n()), 14, k.dim, false);
			r.addView(countText);
			panelBody.addView(r, k.lp(-1, -2, 6));
			hint = k.text(Tr.t("Drag a corner. Tap + on a side to add one; hold a corner to delete it.", "Trage de un colț. Atinge + pe latură ca să adaugi unul; ține apăsat pe un colț ca să-l ștergi."), 14, k.dim, false);
			chips.addView(chip(Tr.t("Find the edges", "Găsește marginile"), new Runnable() {
				public void run() {
					findEdges();
				}
			}));
			chips.addView(chip(Tr.t("Coordinates", "Coordonate"), new Runnable() {
				public void run() {
					coordinates();
				}
			}));
			chips.addView(chip(Tr.t("Name and crop", "Nume și cultură"), new Runnable() {
				public void run() {
					act.plotForm();
				}
			}));
		} else {
			hint = k.text(Tr.t("Draw a line across the parcel with your finger. Tap a part to choose its crop.", "Trage cu degetul o linie peste parcelă. Atinge o parte ca să-i alegi cultura."), 14, k.dim, false);
			if (st.split()) {
				double[] sh = shares();
				int[] cols = Crops.colors(st);
				for (int i = 0; i < st.subs.size(); i++) {
					final int idx = i;
					Agro.Crop c = st.subs.get(i).crop();
					TextView t = chip("", new Runnable() {
						public void run() {
							cropSheet(idx);
						}
					});
					android.text.SpannableString s = new android.text.SpannableString("■ " + (char) ('A' + i) + " · " + ha(all() * sh[i] / 100) + " · " + (c != null ? c.name() : Tr.t("choose the crop", "alege cultura")));
					s.setSpan(new android.text.style.ForegroundColorSpan(cols[i]), 0, 1, 0);
					t.setText(s);
					chips.addView(t);
				}
			}
			chips.addView(chip(Tr.t("2 equal parts", "2 părți egale"), new Runnable() {
				public void run() {
					equal();
				}
			}));
			if (st.cuts.size() == 1) chips.addView(chip(Tr.t("+ Second line", "+ A doua linie"), new Runnable() {
				public void run() {
					// across the first line, through the parcel's middle
					double[] f = st.cuts.get(0), mid = Crops.centre(corners);
					double cos = Math.cos(Math.toRadians(corners[0])), dx = (f[3] - f[1]) * cos, dy = f[2] - f[0], len = Math.max(1e-12, Math.hypot(dx, dy)) * 1000;
					double[] c = lineCut(corners, new double[] { mid[0] - dx / len, mid[1] + dy / len / cos }, new double[] { mid[0] + dx / len, mid[1] - dy / len / cos });
					if (c == null) return;
					st.cuts.add(c);
					fitSubs();
					commit();
					refresh();
					Log3.i(act, "ÎMPARTE", p.name + ": a doua linie");
				}
			}));
			if (!st.cuts.isEmpty()) chips.addView(chip(st.cuts.size() > 1 ? Tr.t("− Second line", "− A doua linie") : Tr.t("Join the parts", "Unește părțile"), new Runnable() {
				public void run() {
					st.cuts.remove(st.cuts.size() - 1);
					fitSubs();
					commit();
					refresh();
					Log3.i(act, "ÎMPARTE", p.name + ": linie ștearsă");
				}
			}));
			chips.addView(chip(Tr.t("Coordinates", "Coordonate"), new Runnable() {
				public void run() {
					coordinates();
				}
			}));
		}
		if (!sideways) panelBody.addView(hint, k.lp(-1, -2, 4));
		panelBody.addView(chips, k.lp(-1, -2, 8));
		if (TerrainLayer.on(act)) panelBody.addView(ScaleBar.legendRow(act, k), k.lp(-1, -2, 8));
		if (sideways) panelBody.addView(hint, k.lp(-1, -2, 8));
		if (note.length() > 0) panelBody.addView(k.text(note, 14, k.warnO, true), k.lp(-1, -2, 8));
	}

	private TextView chip(String s, final Runnable r) {
		TextView t = k.text(s, 15, k.ink, true);
		t.setGravity(Gravity.CENTER);
		t.setMinHeight(k.px(44));
		t.setPadding(k.px(16), k.px(6), k.px(16), k.px(6));
		t.setBackground(k.round(Glass.disc(k.dark), k.px(22), k.edge));
		t.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				r.run();
			}
		});
		return t;
	}

	private void cropSheet(final int i) {
		if (i >= st.subs.size()) return;
		final Crops.Sub s = st.subs.get(i);
		sheet = k.new Sheet(root, "note", Tr.t("Crop · part ", "Cultura · partea ") + s.code);
		sheet.compact = true;
		LinearLayout c = k.col();
		UiKit.Wrap w = new UiKit.Wrap(act, k.px(8));
		for (final Agro.Crop crop : Agro.CROPS) {
			TextView t = chip((s.crop.equals(crop.key) ? "✓ " : "") + crop.name(), new Runnable() {
				public void run() {
					if (!s.crop.equals(crop.key)) s.mat = 1;
					s.crop = crop.key;
					s.ctype = crop.type;
					sheet.close();
					commit();
					refresh();
					Log3.i(act, "ÎMPARTE", p.name + " " + s.code + ": " + crop.key);
				}
			});
			w.addView(t);
		}
		c.addView(w, k.lp(-1, -2, 4));
		c.addView(k.text(Tr.t("Another crop, the variety and the sowing date: Outline › Name and crop, after Save.", "Altă cultură, soiul și data semănatului: Contur › Nume și cultură, după Salvează."), 13, k.dim, false), k.lp(-1, -2, 10));
		sheet.show(c);
	}

	private void coordinates() {
		sheet = k.new Sheet(root, "pencil", Tr.t("Coordinates", "Coordonate"));
		sheet.compact = true;
		LinearLayout c = k.col();
		final boolean split = mode == SPLIT;
		if (split && st.cuts.isEmpty()) {
			c.addView(k.text(Tr.t("Draw a line first; its points are typed here.", "Trage întâi o linie; punctele ei se scriu aici."), 15, k.ink, false), k.lp(-1, -2, 4));
			sheet.show(c);
			return;
		}
		int count = split ? st.cuts.size() * 2 : n();
		final EditText[][] f = new EditText[count][2];
		for (int i = 0; i < count; i++) {
			double la = split ? st.cuts.get(i / 2)[2 * (i % 2)] : corners[2 * i], lo = split ? st.cuts.get(i / 2)[2 * (i % 2) + 1] : corners[2 * i + 1];
			c.addView(k.caps(Tr.t("Point ", "Punctul ") + (i + 1)));
			f[i][0] = k.field(c, Tr.t("Latitude", "Latitudine"), String.format(Locale.ROOT, "%.6f", la), "44.21437", true);
			f[i][1] = k.field(c, Tr.t("Longitude", "Longitudine"), String.format(Locale.ROOT, "%.6f", lo), "27.30562", true);
		}
		sheet.buttons(c, Tr.t("Done", "Gata"), new Runnable() {
			public void run() {
				double[] v = new double[2 * f.length];
				for (int i = 0; i < f.length; i++) {
					double a = UiKit.num(f[i][0]), b = UiKit.num(f[i][1]);
					if (Double.isNaN(a) || Double.isNaN(b) || Math.abs(a) > 85 || Math.abs(b) > 180) {
						f[i][0].setError(Tr.t("Check the numbers", "Verifică numerele"));
						return;
					}
					v[2 * i] = a;
					v[2 * i + 1] = b;
				}
				sheet.close();
				if (split) {
					for (int i = 0; i < f.length; i++) {
						double[] on = Crops.onEdge(corners, v[2 * i], v[2 * i + 1]);
						st.cuts.get(i / 2)[2 * (i % 2)] = on[0];
						st.cuts.get(i / 2)[2 * (i % 2) + 1] = on[1];
					}
					fitSubs();
					commit();
					refresh();
				} else setCorners(v);
				Log3.i(act, split ? "ÎMPARTE" : "CONTUR", p.name + ": coordonate scrise de mână");
			}
		});
		sheet.show(c);
	}

	/** The corners guessed from the satellite picture, around the parcel's middle. */
	private void findEdges() {
		if (map.style() != 1) {
			map.setStyle(1);
			Fetcher.prefs(act).edit().putInt("mapStyle", 1).apply();
		}
		final int run = ++findRun;
		final double[] mid = Crops.centre(corners);
		note = Tr.t("Looking for the parcel's edges…", "Caut marginile parcelei…");
		panel();
		map.setCorners(null, null);
		map.setEdgeAdd(null);
		map.setTerrain(null);
		final int[] tries = { 0 };
		map.postDelayed(new Runnable() {
			public void run() {
				if (run != findRun) return;
				final float sc = 0.5f;
				Bitmap b = map.bareShot(sc);
				if (b == null && ++tries[0] < 20) {
					map.postDelayed(this, 400);
					return;
				}
				final float[] pin = map.pixelOf(mid[0], mid[1]);
				final int bw = b != null ? b.getWidth() : 0, bh = b != null ? b.getHeight() : 0;
				final int[] px = new int[bw * bh];
				if (b != null) {
					b.getPixels(px, 0, bw, 0, 0, bw, bh);
					b.recycle();
				}
				new Thread() {
					public void run() {
						float[] found = null;
						try {
							if (bw > 0) found = ro.meteoalarm.android.core.FieldFind.find(px, bw, bh, Math.round(pin[0] * sc), Math.round(pin[1] * sc));
						} catch (Throwable e) {
							found = null;
						}
						final float[] q = found;
						map.post(new Runnable() {
							public void run() {
								if (run != findRun) return;
								if (q == null) {
									note = Tr.t("The edges do not stand out: move the corners with a finger.", "Marginile nu se văd clar: mută colțurile cu degetul.");
									String keep = note;
									refresh();
									note = keep;
									panel();
									Log3.i(act, "CONTUR", p.name + ": marginile nu s-au găsit");
									return;
								}
								double[] c = new double[8];
								for (int i = 0; i < 4; i++) {
									double[] ll = map.latLonAt(q[2 * i] / sc, q[2 * i + 1] / sc);
									c[2 * i] = ll[0];
									c[2 * i + 1] = ll[1];
								}
								setCorners(c);
								Log3.i(act, "CONTUR", p.name + ": margini găsite din satelit");
							}
						});
					}
				}.start();
			}
		}, 500);
	}

	/** Two parts of the same area, the line in the direction it has (else across the parcel). */
	private void equal() {
		double[] base = st.cuts.isEmpty() ? Crops.firstCut(corners, true) : st.cuts.get(0);
		if (base == null) return;
		double[] cut = equalCut(corners, base);
		if (cut == null) return;
		st.cuts.clear();
		st.cuts.add(cut);
		fitSubs();
		for (Crops.Sub s : st.subs) s.pct = Double.NaN;
		commit();
		refresh();
		Log3.i(act, "ÎMPARTE", p.name + ": 2 părți egale");
	}

	/** Where the line through FROM and TO crosses the parcel: the crossing around the middle of what was drawn. */
	static double[] lineCut(double[] q, double[] from, double[] to) {
		double cos = Math.cos(Math.toRadians(q[0]));
		double ax = from[1] * cos, ay = from[0], dx = to[1] * cos - ax, dy = to[0] - ay;
		List<Double> ts = new ArrayList<Double>();
		int n = q.length / 2;
		for (int i = 0; i < n; i++) {
			int j = (i + 1) % n;
			double px = q[2 * i + 1] * cos, py = q[2 * i], ex = q[2 * j + 1] * cos - px, ey = q[2 * j] - py;
			double den = dx * ey - dy * ex;
			if (Math.abs(den) < 1e-18) continue;
			double t = ((px - ax) * ey - (py - ay) * ex) / den, u = ((px - ax) * dy - (py - ay) * dx) / den;
			if (u >= 0 && u < 1) ts.add(t);
		}
		if (ts.size() < 2) return null;
		java.util.Collections.sort(ts);
		double t0 = ts.get(0), t1 = ts.get(ts.size() - 1);
		for (int i = 0; i + 1 < ts.size(); i += 2)
			if (ts.get(i) <= 0.5 && ts.get(i + 1) >= 0.5) {
				t0 = ts.get(i);
				t1 = ts.get(i + 1);
			}
		return new double[] { ay + t0 * dy, (ax + t0 * dx) / cos, ay + t1 * dy, (ax + t1 * dx) / cos };
	}

	/** The line parallel to BASE that leaves the same area on both sides. */
	static double[] equalCut(double[] q, double[] base) {
		double cos = Math.cos(Math.toRadians(q[0]));
		double dx = (base[3] - base[1]) * cos, dy = base[2] - base[0], len = Math.hypot(dx, dy);
		if (len == 0) return null;
		dx /= len;
		dy /= len;
		double nx = -dy, ny = dx, lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
		for (int i = 0; i < q.length / 2; i++) {
			double s = q[2 * i + 1] * cos * nx + q[2 * i] * ny;
			lo = Math.min(lo, s);
			hi = Math.max(hi, s);
		}
		double[] c = Crops.centre(q);
		double cs = c[1] * cos * nx + c[0] * ny;
		double[] best = null;
		for (int it = 0; it < 40; it++) {
			double mid = (lo + hi) / 2;
			double la = c[0] + (mid - cs) * ny, lon = (c[1] * cos + (mid - cs) * nx) / cos;
			double[] cut = lineCut(q, new double[] { la - dy * 0.001, lon - dx * 0.001 / cos }, new double[] { la + dy * 0.001, lon + dx * 0.001 / cos });
			if (cut == null) break;
			List<double[]> pcs = Crops.pieces(q, java.util.Collections.singletonList(cut));
			if (pcs.size() != 2) break;
			double[] a = pcs.get(0), b = pcs.get(1);
			double[] ca = Crops.centre(a);
			boolean aBelow = ca[1] * cos * nx + ca[0] * ny < mid;
			double below = Crops.hectares(aBelow ? a : b), above = Crops.hectares(aBelow ? b : a);
			best = cut;
			if (below < above) lo = mid;
			else hi = mid;
		}
		return best;
	}

	// --- Save -----------------------------------------------------------------------------------

	private void save() {
		Parcels.Parcel q = Parcels.get(act, id);
		if (q == null) {
			act.plotDone(id);
			return;
		}
		q.corners = corners.clone();
		boolean moved = false;
		// The pin (the weather's place) stays; if the new outline left it outside, it goes to the middle.
		if (!inPoly(corners, q.lat, q.lon)) {
			double[] mid = Crops.centre(corners);
			moved = Math.abs(q.lat - mid[0]) > 0.003 || Math.abs(q.lon - mid[1]) > 0.003;
			q.lat = mid[0];
			q.lon = mid[1];
		}
		Parcels.put(act, q);
		EditPage e = new EditPage(act, null, null, k.dark);
		e.p = q;
		e.st = st;
		e.st0 = st0;
		e.saveCrops();
		Log.i(act, "FERMIER", "contur salvat: " + q.name + " · " + n() + " colțuri · " + st.subs.size() + " părți");
		Log3.i(act, "CONTUR", q.name + ": salvat · " + ha(q.hectares()) + " · " + n() + " colțuri · " + st.subs.size() + " părți");
		act.toast(Tr.t("Saved: ", "Salvată: ") + q.name);
		if (moved) act.parcelMoved(q);
		act.plotDone(id);
	}

	private static boolean inPoly(double[] c, double la, double lo) {
		boolean in = false;
		int n = c.length / 2;
		for (int i = 0, j = n - 1; i < n; j = i++) {
			double yi = c[2 * i], xi = c[2 * i + 1], yj = c[2 * j], xj = c[2 * j + 1];
			if ((yi > la) != (yj > la) && lo < (xj - xi) * (la - yi) / (yj - yi) + xi) in = !in;
		}
		return in;
	}
}
