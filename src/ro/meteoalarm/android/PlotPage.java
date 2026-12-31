package ro.meteoalarm.android;

import android.graphics.Bitmap;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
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
	/** Opened by "Split": the split window comes over the page once. */
	private boolean openSplit;

	private final FarmActivity act;
	private final UiKit k;
	private final FrameLayout root;
	final long id;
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
	// v3.021: "Point here": the phone followed while this page is open, after the target button.
	private boolean gpsWanted;
	private LocationListener gpsListener;
	private double fixLat = Double.NaN, fixLon;
	private float fixAcc;
	private long fixAt;
	/** The corner chosen by a tap (-1: none, "Point here" adds one). */
	private int pick = -1;
	/** What the last press did (empty: nothing to say). */
	private String pressed = "";
	private LinearLayout gpsBox;
	/** Above this error (metres) the fix is called weak. */
	private static final float WEAK = 20;
	/** The message under the hint (the edges not found), empty otherwise. */
	private String note = "";

	PlotPage(FarmActivity act, UiKit k, FrameLayout root, Parcels.Parcel src, int mode) {
		this.act = act;
		this.k = k;
		this.root = root;
		this.id = src.id;
		openSplit = mode == SPLIT;
		p = Parcels.Parcel.of(src.line());
		st = CropStore.state(act, src);
		st0 = st.copy();
		corners = src.corners.clone();
		last = new Snap(corners, st);
	}

	// The help's and the tutorial's words about the parcel maps (v3.012).

	static String helpPlot() {
		return Tr.t("In Fermier 3.0 the pencil opens the parcel on the map. Outline: drag a corner, + on a side adds one, a long press deletes it, Find the edges reads them from the satellite, Coordinates opens the points in a window. Split opens a window: choose lengthwise or widthwise and how many parts, type each area (the last takes the rest), tap a part to move or type its points, then the crop now and the next one. Save keeps both; on the outline, \u21B6 undoes a step.",
				"În Fermier 3.0, creionul deschide parcela pe hartă. Contur: tragi de un colț, + pe o latură adaugă unul, apăsarea lungă îl șterge, „Găsește marginile” le citește din satelit, „Coordonate” deschide punctele într-o fereastră. Împarte deschide o fereastră: alegi pe lungime sau pe lățime și în câte părți, scrii suprafața fiecăreia (ultima ia restul), atingi o parte ca să-i muți sau să-i scrii punctele, apoi alegi cultura de acum și pe cea care urmează. Salvează le păstrează pe amândouă; pe contur, ↶ anulează un pas.") + " " + Tr.t("Terrain opens the relief of the saved outline.", "Terenul deschide relieful conturului salvat.");
	}

	/** v3.021: the split window, the areas. */
	static String helpSplitAreas() {
		return Tr.t("Choose lengthwise or widthwise and in how many parts, then type each area in hectares. The sketch changes after each figure and the last part takes the rest. You are told when too little or too much is left, and stopped when the area is used up.",
				"Alegi pe lungime sau pe lățime și în câte părți, apoi scrii suprafața fiecăreia, în hectare. Schița se schimbă după fiecare cifră, iar ultima parte ia restul. Ești atenționat când rămâne prea puțin sau prea mult și oprit când suprafața s-a terminat.");
	}

	/** v3.021: the split window, the points of a part. */
	static String helpSplitPoints() {
		return Tr.t("Tap a part to make it exact: drag its points with a finger or type their coordinates. + Point adds one, Take the shared points copies the neighbour's, Point here puts one where you stand. A red point is outside the parcel or over another part, and it cannot be saved.",
				"Atinge o parte ca s-o faci exactă: tragi punctele cu degetul sau le scrii coordonatele. + Punct adaugă unul, „Ia punctele comune” le preia de la vecină, „Punct aici” pune unul unde stai. Un punct roșu e în afara parcelei sau peste altă parte și nu se poate salva.");
	}

	/** v3.021: the split window, crops, deleting, saving. */
	static String helpSplitCrops() {
		return Tr.t("Under the sketch, choose for each part the crop now and the next one. A part can be deleted: you split the freed area again, or the whole parcel; the history stays with the parcel. Save keeps the split.",
				"Sub schiță alegi, pentru fiecare parte, cultura de acum și pe cea care urmează. O parte se poate șterge: împarți din nou suprafața eliberată sau toată parcela, iar istoricul rămâne la parcelă. Salvează păstrează împărțirea.");
	}

	/** v3.021: the coordinates window, editing. */
	static String helpEditPoints() {
		return Tr.t("Edit the points: type the figures of each corner, add a point or delete one. You are warned if the two numbers look swapped or a point falls far from the parcel. Save puts the outline there.",
				"„Editează punctele”: scrii cifrele fiecărui colț, adaugi un punct sau ștergi unul. Ești avertizat dacă cele două numere par inversate sau un punct cade departe de parcelă. „Salvează” mută conturul acolo.");
	}

	/** v3.021: the folded cards of the Parcels map, and Coordinates. */
	static String helpCards() {
		return Tr.t("With two parcels or more, the cards are folded into a moving row of names: tap a name to open its card, tap the map to fold it back. The eye opens the parcel's main screen; a tap elsewhere on the card zooms the map on the parcel.",
				"Cu două parcele sau mai multe, casetele stau strânse într-un rând de nume care se mișcă: atingi un nume ca să-i deschizi caseta, atingi harta ca s-o strângi la loc. Ochiul deschide ecranul principal al parcelei; atingerea casetei în altă parte mărește harta pe parcelă.")
				+ " " + Tr.t("The mountain under the eye opens the parcel's terrain.", "Muntele de sub ochi deschide terenul parcelei.")
				+ " " + helpCoords();
	}

	static String helpHere() {
		return Tr.t("In the field: the target button shows where you are and the GPS error. Walk to a corner and press Point here; tap a corner first to move it there. The error stays beside each point; their average is at the bottom. For more precision, measure with specialised equipment and type the coordinates.",
				"În câmp: butonul cu țintă arată unde ești și eroarea GPS. Mergi într-un colț și apasă „Punct aici”; atinge întâi un colț ca să-l muți acolo. Eroarea rămâne lângă fiecare punct; media lor e jos. Pentru o precizie mai mare, măsoară cu un echipament specializat și scrie coordonatele.");
	}

	static String helpCoords() {
		return Tr.t("Coordinates, in the chosen parcel's card, opens a window with its points: choose the system (the country's, GPS degrees or UTM), export them as CSV (Excel) or KML (Google Earth), or edit them.",
				"„Coordonate”, din caseta parcelei alese, deschide o fereastră cu punctele ei: alegi sistemul (al țării, grade GPS sau UTM), le exporți ca CSV (Excel) sau KML (Google Earth) ori le editezi.");
	}

	static String helpScale() {
		return Tr.t("The line at the top right of the parcel maps, under the buttons, is always 2 cm long; its numbers change with the zoom. Tap it to read what 1 cm on the screen means on the ground. The map zooms no closer than where its pictures stay clear.",
				"Linia din dreapta sus a hărților cu parcele, sub butoane, are mereu 2 cm; cifrele ei se schimbă când mărești. Atinge-o ca să vezi cât înseamnă 1 cm de pe ecran pe teren. Harta nu mărește mai mult decât are imagini clare.");
	}

	/** v3.023.03 (Viorel 28.12): the window "Terrain" of a parcel: what it shows and the way to it. */
	static String helpTerrainWindow() {
		return Tr.t("Parcels › Statistics · PDF › the Operational tab › Terrain (or Parcel data › Terrain). The window shows the slope, the way the ground falls and where water may gather. The parcel needs its corners on the map; the relief downloads by itself (it needs internet once).",
				"Parcele › Statistică · PDF › fila Operațional › Terenul (sau Datele parcelei › Terenul). Fereastra arată panta, încotro coboară terenul și unde se poate aduna apa. Parcela are nevoie de colțuri pe hartă; relieful se descarcă singur (cu internet, o dată).");
	}

	/** v3.023.03: the drawing in the PDF report of a parcel. */
	static String helpPdfTerrain() {
		return Tr.t("Parcels › Statistics · PDF › PDF · CSV › PDF report. The first page has the drawing of the parcel's terrain. The drawing needs the parcel's corners; the app downloads the relief by itself and the report waits for it. In Fermier 3.0 the same report is under Export › PDF.",
				"Parcele › Statistică · PDF › PDF · CSV › Raport PDF. Prima pagină are desenul terenului parcelei. Desenul cere colțurile parcelei; aplicația descarcă singură relieful, iar raportul îl așteaptă. În Fermier 3.0, același raport e la Exportă › PDF.");
	}

	static String helpGround() {
		return Tr.t("In the layers' box, Terrain goes over the satellite or the map: green is lower, orange higher, the white lines join places of the same height, the arrows point downhill and the hatched places may hold water (tap the warning). The legend explains them; on the Parcels map it is a coloured line that opens with a tap. The relief downloads by itself; on the parcel's page, Terrain shows the same picture.",
				"În caseta de straturi, Terenul se pune peste satelit sau hartă: verde e mai jos, portocaliu mai sus, liniile albe unesc locurile de aceeași înălțime, săgețile arată încotro coboară, iar în locurile hașurate poate bălti apa (atinge avertizarea). Legenda le explică; pe harta Parcele e o linie colorată care se deschide cu o atingere. Relieful se descarcă singur; pe pagina parcelei, Terenul arată aceeași imagine.");
	}

	boolean back() {
		if (sheet != null && sheet.open()) {
			sheet.close();
			return true;
		}
		return false;
	}

	// What the split window takes from the page and gives back.

	String name() {
		return p.name;
	}

	double[] corners() {
		return corners.clone();
	}

	Crops.State state() {
		return st.copy();
	}

	SplitWindow.Host splitHost() {
		return new SplitWindow.Host() {
			public void cancelled() {
				act.closeSplit();
			}

			public void saved(Crops.State result) {
				st = result;
				act.closeSplit();
				save();
			}
		};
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
		st.polys.clear();
		st.polys.addAll(s.st.copy().polys);
		st.gps.clear();
		st.gps.putAll(s.st.gps);
		pick = -1;
		pressed = "";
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
				gpsWanted = true;
				gpsStart();
				refresh();
			}
		});
		LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(fb, fb);
		gl.leftMargin = k.px(6);
		cap.addView(Tour.mark(gps, "gps"), gl);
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
		foot.setPadding(0, 0, k.px(HelpButton.ROOM + (Companion.on(act) ? 37 : 0)), 0);
		page.addView(Tour.mark(panel, "plotpanel"), pl);

		scale = new ScaleBar(act, map, k.dark);
		// v3.013: at the top right, under the buttons.
		final FrameLayout.LayoutParams scl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
		scl.setMargins(0, mg + fb + k.px(16), land ? panelW + 2 * k.px(12) : mg, 0);
		page.addView(Tour.mark(scale, "scale"), scl);

		map.setOnTerrainTap(new MapView.TerrainTap() {
			public void tapped(TerrainLayer.Item item) {
				act.terrainDetails(item);
			}
		});
		refresh();
		if (openSplit) {
			openSplit = false;
			root.post(new Runnable() {
				public void run() {
					act.openSplit(PlotPage.this);
				}
			});
		}

		// The parcel in the free part of the map, fitted again if the screen's size settles later,
		// until the farmer moves or zooms the map.
		final boolean fit = Double.isNaN(keptLat);
		final Runnable place = new Runnable() {
			public void run() {
				int ph = panel.getHeight();
				if (ph <= 0 || map.getWidth() == 0) return;
				int bottom = land ? k.px(22) : ph + under + k.px(22);
				map.attLift(land ? 0 : ph + under + k.px(2));
				if (fit && !map.touched()) {
					if (land) map.fitCorners(corners, p.lat, p.lon, k.px(68), k.px(120), panelW + 2 * k.px(12) + k.px(16), k.px(40));
					else map.fitCorners(corners, p.lat, p.lon, k.px(68), k.px(124), k.px(24), ph + under + k.px(30));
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
		map.setEdgeAdd(null);
		{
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
			if (pick >= n()) pick = -1;
			map.setCornerTap(!gpsWanted ? null : new MapView.CornerTap() {
				public void tapped(int i) {
					pick = pick == i ? -1 : i;
					pressed = "";
					refresh();
				}
			}, gpsWanted ? pick : -1);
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
		}
		terrain();
		panel();
	}

	/** New corners: kept, the split lines and the parts moved onto the new edges. */
	private void setCorners(double[] c) {
		Crops.follow(st, corners, c);
		corners = c.clone();
		fitSubs();
		commit();
		refresh();
	}

	/** As many subparcels as pieces; the new ones without a crop, the extra ones dropped. */
	private void fitSubs() {
		if (!st.polys.isEmpty()) return;
		int n = Math.max(1, Crops.pieces(corners, st.cuts).size());
		while (st.subs.size() < n) st.subs.add(new Crops.Sub());
		while (st.subs.size() > n) st.subs.remove(st.subs.size() - 1);
		for (int i = 0; i < n; i++) st.subs.get(i).code = (char) ('A' + i);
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
			TextView t = k.text(names[i], 15.5f, i == OUTLINE ? k.onAcc : k.ink, true);
			t.setGravity(Gravity.CENTER);
			t.setMinHeight(k.px(44));
			t.setSingleLine(true);
			t.setPadding(k.px(14), 0, k.px(14), 0);
			if (i == OUTLINE) t.setBackground(k.round(k.accent, k.px(22), 0));
			t.setSelected(i == OUTLINE);
			t.setContentDescription(names[i] + (i == OUTLINE ? ", " + Tr.t("selected", "ales") : ""));
			t.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					if (m == OUTLINE) return;
					Log3.i(act, "ÎMPARTE", p.name + ": deschis");
					act.openSplit(PlotPage.this);
				}
			});
			seg.addView(t);
		}
		head.addView(Tour.mark(seg, "plotmode"));
		panelBody.addView(head, k.lp(-1, -2, 0));
		UiKit.Wrap chips = new UiKit.Wrap(act, k.px(8));
		TextView hint;
		LinearLayout r = k.row();
		haText = k.text(ha(hectares(corners)), 24, k.ink, true);
		r.addView(haText, k.weight(0));
		countText = k.text(Tr.t("%n corners", "%n colțuri").replace("%n", "" + n()), 14, k.dim, false);
		r.addView(countText);
		panelBody.addView(r, k.lp(-1, -2, 6));
		hint = TextSize.fixed(k.text(Tr.t("Drag a corner. Tap + on a side to add one; hold a corner to delete it.", "Trage de un colț. Atinge + pe latură ca să adaugi unul; ține apăsat pe un colț ca să-l ștergi."), 14, k.dim, false), 13);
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
		chips.addView(terrainChip());
		chips.addView(chip(Tr.t("Name and crop", "Nume și cultură"), new Runnable() {
			public void run() {
				act.plotForm();
			}
		}));
		gpsBox = null;
		if (gpsWanted) {
			gpsBox = k.col();
			panelBody.addView(gpsBox, k.lp(-1, -2, 2));
			gpsFill();
		}
		if (!sideways && gpsBox == null) panelBody.addView(hint, k.lp(-1, -2, 4));
		panelBody.addView(chips, k.lp(-1, -2, 8));
		if (TerrainLayer.on(act)) panelBody.addView(ScaleBar.legendRow(act, k), k.lp(-1, -2, 8));
		if (sideways && gpsBox == null) panelBody.addView(hint, k.lp(-1, -2, 8));
		if (note.length() > 0) panelBody.addView(k.text(note, 14, k.warnO, true), k.lp(-1, -2, 8));
	}

	// --- "Point here" (v3.021, mockup 6) ----------------------------------------------------------

	/** Follows the phone (when the target button asked for it and the permission is there). */
	void gpsStart() {
		if (!gpsWanted || gpsListener != null || !Locator.allowed(act)) return;
		final LocationManager lm = (LocationManager) act.getSystemService(android.content.Context.LOCATION_SERVICE);
		if (lm == null || !lm.getAllProviders().contains(LocationManager.GPS_PROVIDER)) return;
		gpsListener = new LocationListener() {
			public void onLocationChanged(Location l) {
				if (page == null || page.getParent() == null) {
					gpsStop();
					return;
				}
				fixLat = l.getLatitude();
				fixLon = l.getLongitude();
				fixAcc = l.hasAccuracy() ? l.getAccuracy() : 99;
				fixAt = android.os.SystemClock.elapsedRealtime();
				map.setMe(fixLat, fixLon, fixAcc, 0);
				gpsFill();
			}

			public void onStatusChanged(String p, int status, android.os.Bundle extras) {
			}

			public void onProviderEnabled(String p) {
			}

			public void onProviderDisabled(String p) {
				fixLat = Double.NaN;
				gpsFill();
			}
		};
		try {
			lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, gpsListener, android.os.Looper.getMainLooper());
			Log3.i(act, "CONTUR", p.name + ": GPS urmărit pentru „Punct aici”");
		} catch (Exception e) {
			gpsListener = null;
			Log.e(act, "CONTUR", "GPS", e);
		}
	}

	void gpsStop() {
		if (gpsListener == null) return;
		LocationManager lm = (LocationManager) act.getSystemService(android.content.Context.LOCATION_SERVICE);
		if (lm != null) lm.removeUpdates(gpsListener);
		gpsListener = null;
		fixLat = Double.NaN;
	}

	private boolean fresh() {
		return !Double.isNaN(fixLat) && android.os.SystemClock.elapsedRealtime() - fixAt < 10000;
	}

	/** The GPS part of the panel, drawn again at each fix (the rest of the panel stays). */
	private void gpsFill() {
		if (gpsBox == null) return;
		gpsBox.removeAllViews();
		boolean has = fresh(), weak = has && fixAcc > WEAK;
		String acc = has ? CoordsPage.metres(fixAcc) : "";
		String say;
		if (!Locator.allowed(act)) say = Tr.t("Allow the location to use \u201CPoint here\u201D.", "Permite localizarea ca să folosești „Punct aici”.");
		else if (!has) say = Tr.t("Waiting for the GPS\u2026 Keep the location on, under open sky.", "Aștept GPS-ul… Ține localizarea pornită, sub cer liber.");
		else if (weak) say = "\u26A0 " + Tr.t("Weak precision: \u00B1%s m. Stay still a moment, under open sky.", "Precizie slabă: ±%s m. Stai puțin pe loc, sub cer liber.").replace("%s", acc);
		else if (pick >= 0) say = Tr.t("Corner %1 chosen. GPS precision: \u00B1%2 m.", "Colțul %1 ales. Precizie GPS: ±%2 m.").replace("%1", "" + (pick + 1)).replace("%2", acc);
		else say = "\uD83D\uDCCD " + Tr.t("You are here. GPS precision: \u00B1%s m.", "Ești aici. Precizie GPS: ±%s m.").replace("%s", acc);
		if (pressed.length() > 0) gpsBox.addView(tinted(pressed, k.dark ? 0xFF17301F : 0xFFE9F0E6), k.lp(-1, -2, 4));
		gpsBox.addView(tinted(say, weak ? k.dark ? 0xFF4A3200 : 0xFFFFE7C2 : k.dark ? 0xFF17301F : 0xFFE9F0E6), k.lp(-1, -2, 6));
		UiKit.Wrap w = new UiKit.Wrap(act, k.px(8));
		TextView here = chip("\u2316 " + (pick >= 0 ? Tr.t("Point here (corner %s)", "Punct aici (colțul %s)").replace("%s", "" + (pick + 1)) : Tr.t("Point here", "Punct aici")), new Runnable() {
			public void run() {
				pointHere();
			}
		});
		here.setTextColor(k.onAcc);
		here.setBackground(k.round(k.accent, k.px(22), 0));
		here.setAlpha(has ? 1f : 0.45f);
		here.setEnabled(has);
		w.addView(here);
		if (pick >= 0) w.addView(chip(Tr.t("Drop the choice", "Renunță la alegere"), new Runnable() {
			public void run() {
				pick = -1;
				refresh();
			}
		}));
		if (pressed.length() > 0 && !undo.isEmpty()) w.addView(chip("\u21B6 " + Tr.t("Undo", "Anulează"), new Runnable() {
			public void run() {
				stepBack();
			}
		}));
		gpsBox.addView(w, k.lp(-1, -2, 8));
		gpsBox.addView(TextSize.fixed(k.text(pick >= 0 ? Tr.t("Walk to the field's corner, then press. \u21B6 takes it back.", "Mergi în colțul câmpului, apoi apeși. ↶ anulează.")
				: Tr.t("At each corner press \u201CPoint here\u201D. To correct a corner, tap it first.", "La fiecare colț apeși „Punct aici”. Ca să corectezi un colț, atinge-l întâi."), 13, k.dim, false), 13), k.lp(-1, -2, 6));
		View avg = CoordsPage.average(k, corners, st.gps);
		if (avg != null) gpsBox.addView(avg, k.lp(-1, -2, 8));
	}

	private TextView tinted(String s, int colour) {
		TextView t = k.text(s, 14.5f, k.ink, true);
		t.setPadding(k.px(12), k.px(9), k.px(12), k.px(9));
		t.setBackground(k.round(colour, k.px(12), 0));
		return t;
	}

	/** The phone's place becomes a corner: the chosen one moves there, else one more is added. */
	private void pointHere() {
		if (!fresh()) return;
		double la = fixLat, lo = fixLon;
		double[] c;
		int at;
		if (pick >= 0) {
			c = corners.clone();
			at = pick;
		} else {
			if (n() >= 7) {
				act.toast(Tr.t("At most 7 points. Tap a corner to move it here.", "Cel mult 7 puncte. Atinge un colț ca să-l muți aici."));
				return;
			}
			// between the two ends of the nearest side
			double cos = Math.cos(Math.toRadians(la)), best = Double.MAX_VALUE;
			int after = 0;
			for (int i = 0; i < n(); i++) {
				int j = (i + 1) % n();
				double dx = (corners[2 * j + 1] - corners[2 * i + 1]) * cos, dy = corners[2 * j] - corners[2 * i];
				double px = (lo - corners[2 * i + 1]) * cos, py = la - corners[2 * i], l2 = dx * dx + dy * dy;
				double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, (px * dx + py * dy) / l2)), d = Math.hypot(px - t * dx, py - t * dy);
				if (d < best) {
					best = d;
					after = i;
				}
			}
			at = after + 1;
			c = new double[corners.length + 2];
			System.arraycopy(corners, 0, c, 0, 2 * at);
			System.arraycopy(corners, 2 * at, c, 2 * at + 2, corners.length - 2 * at);
		}
		c[2 * at] = la;
		c[2 * at + 1] = lo;
		st.gps.put(Crops.gpsKey(la, lo), (double) fixAcc);
		pressed = "\u2713 " + Tr.t("Corner %1 put. Error at the moment of pressing: \u00B1%2 m.", "Colțul %1 pus. Eroarea în momentul apăsării: ±%2 m.").replace("%1", "" + (at + 1)).replace("%2", CoordsPage.metres(fixAcc));
		pick = -1;
		Log3.i(act, "CONTUR", p.name + ": punct aici (" + (at + 1) + ") ±" + Math.round(fixAcc) + " m");
		setCorners(c);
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

	/** v3.024 (Viorel 28.12): straight to the Terrain window from the outline's box. It shows the saved outline. */
	private View terrainChip() {
		TextView t = chip(Tr.t("Terrain", "Terenul"), new Runnable() {
			public void run() {
				Parcels.Parcel q = Parcels.get(act, p.id);
				if (q != null && q.corners != null && !java.util.Arrays.equals(q.corners, corners))
					android.widget.Toast.makeText(act, Tr.t("The terrain shows the saved outline.", "Terenul arată conturul salvat."), android.widget.Toast.LENGTH_LONG).show();
				act.crops().terrain(q != null ? q : p, root);
			}
		});
		android.graphics.drawable.Drawable ic = new android.graphics.drawable.Drawable() {
			public void draw(android.graphics.Canvas c) {
				UiKit.icon(c, "mountain", getBounds().exactCenterX(), getBounds().exactCenterY(), getBounds().width(), k.ink);
			}

			public void setAlpha(int x) {
			}

			public void setColorFilter(android.graphics.ColorFilter f) {
			}

			public int getOpacity() {
				return android.graphics.PixelFormat.TRANSLUCENT;
			}
		};
		ic.setBounds(0, 0, k.px(20), k.px(20));
		t.setCompoundDrawables(ic, null, null, null);
		t.setCompoundDrawablePadding(k.px(8));
		return t;
	}

	/** v3.021: the outline's points in their window; Save there changes the outline here (kept by Save). */
	private void coordinates() {
		CoordsPage.What w = new CoordsPage.What();
		w.name = p.name;
		w.sub = p.name + " \u00B7 " + ha(hectares(corners));
		w.points = corners.clone();
		w.country = Nav.country(act, null, corners[0], corners[1]);
		w.gps.putAll(st.gps);
		w.save = new CoordsPage.Save() {
			public void save(double[] points, java.util.Map<String, Double> gps) {
				st.gps.clear();
				st.gps.putAll(gps);
				setCorners(points);
				Log3.i(act, "CONTUR", p.name + ": coordonate scrise de mână");
				act.closeCoords();
			}
		};
		act.openCoords(w);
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

	static boolean inPoly(double[] c, double la, double lo) {
		boolean in = false;
		int n = c.length / 2;
		for (int i = 0, j = n - 1; i < n; j = i++) {
			double yi = c[2 * i], xi = c[2 * i + 1], yj = c[2 * j], xj = c[2 * j + 1];
			if ((yi > la) != (yj > la) && lo < (xj - xi) * (la - yi) / (yj - yi) + xi) in = !in;
		}
		return in;
	}
}
