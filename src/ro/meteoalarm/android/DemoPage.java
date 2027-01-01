package ro.meteoalarm.android;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.352 (Viorel 26.12): the tutorials: drawings of the screens (nothing is saved), walked through by the Tour. Here the
 * Farmer mode, from making a parcel to reading its data; v2.354: the Weather and the Navigation are in DemoScenes.
 */
final class DemoPage {
	final Activity a;
	private final FrameLayout root;
	final boolean dark;
	private final Runnable onEnd;
	final float dp, fs;
	final int ink, dim, accent, card, page, edge;
	private final FrameLayout screen;
	private Tour tour;
	private int shown = -1;
	/** v2.354 (Viorel 26.12): which tutorial: "weather", "farmer" or "navigation". */
	private final String topic;
	private final DemoScenes scenes;
	/** The height (px) at the top taken by the camera, when the page reaches under it. */
	interface Band {
		int px();
	}

	Band band;

	DemoPage(Activity a, FrameLayout root, boolean dark, String topic, Runnable onEnd) {
		this.topic = topic;
		this.a = a;
		this.root = root;
		this.dark = dark;
		this.onEnd = onEnd;
		dp = a.getResources().getDisplayMetrics().density;
		fs = TextSize.get(a);
		ink = Theme.ink(dark);
		dim = Theme.dim(dark);
		accent = Theme.accent(dark);
		card = Theme.card(dark);
		page = Theme.page(dark);
		edge = Glass.edge(dark);
		scenes = new DemoScenes(this);
		screen = new FrameLayout(a);
		screen.setBackgroundColor(page);
		screen.setClickable(true);
		screen.setTag(new UiKit.Turn() {
			public void turned() {
				DemoPage.this.turned();
			}
		});
	}

	int px(float v) {
		return Math.round(v * dp);
	}

	int band() {
		return band == null ? 0 : band.px();
	}

	/** The width (dp) for what is on the page. */
	int room() {
		int w = Tour.pageW(a);
		if (w >= a.getResources().getDisplayMetrics().widthPixels && root.getWidth() > 0) w = root.getWidth() - root.getPaddingLeft() - root.getPaddingRight();
		return Math.round(w / dp) - 32;
	}

	/** A low screen (a phone sideways). */
	boolean low() {
		return a.getResources().getDisplayMetrics().heightPixels < px(520);
	}

	/** The screen turned: the drawing again, for its new size. */
	void turned() {
		if (tour == null) return;
		Tour.makeRoom(root);
		int k = shown;
		shown = -1;
		draw(k);
		tour.again();
	}

	boolean touring() {
		return tour != null && tour.active();
	}

	void end() {
		if (tour != null) tour.end();
	}

	private static List<Tour.Step> farmer() {
		List<Tour.Step> st = new ArrayList<Tour.Step>();
		String no = " " + Tr.t("Nothing is saved on your phone.", "Nu se salvează nimic în telefon.");
		st.add(new Tour.Step(Tr.t("Farmer", "Fermier"), Tr.t("Tutorial", "Tutorial"), Tr.t("Start here: ⚙︎ › System & support (the bar at the bottom), the first icon is Farmer. A tap turns Farmer mode on; the same icon turns it off. Nothing else of the app changes when it is off.",
				"Începe de aici: ⚙︎ › Sistem & Suport (bara de jos), prima pictogramă e Fermier. O atingere pornește modul Fermier; aceeași pictogramă îl oprește. Cât e oprit, restul aplicației nu se schimbă."), "farmer", 7));
		st.add(new Tour.Step(Tr.t("Parcels", "Parcele"), Tr.t("Tutorial", "Tutorial"), Tr.t("You have no parcel yet. On the Parcels screen the round + (New parcel) starts one. This is a demonstration with drawings of the screens.", "Nu ai încă nicio parcelă. Pe ecranul Parcele, butonul rotund + (Parcelă nouă) începe una. Aceasta e o demonstrație cu desene ale ecranelor.") + no, "plus", 0));
		st.add(new Tour.Step(Tr.t("Export / Import", "Export / Import"), Tr.t("Tutorial", "Tutorial"), "" + Tr.t("Export / Import", "Export / Import") + ": " + Tr.t("Moves your towns, favourites, parcels and settings to another device through a file.",
				"Mută localitățile, favoritele, parcelele și setările pe alt dispozitiv, printr-un fișier."), "transfer", 0));
		st.add(new Tour.Step(Tr.t("Parcel coordinates", "Coordonatele parcelei"), Tr.t("Tutorial", "Tutorial"), Tr.t("The map opens at your position (the blue dot). Put the corners of the field with a finger; the area and the perimeter are worked out. Then Save.",
				"Harta se deschide la poziția ta (punctul albastru). Pune colțurile câmpului cu degetul; suprafața și perimetrul se calculează. Apoi Salvează."), "map", 1));
		st.add(new Tour.Step(Tr.t("Terrain", "Terenul"), Tr.t("Tutorial", "Tutorial"), PlotPage.helpGround(), "layers", DemoFarm.TERRAIN));
		st.add(new Tour.Step(Tr.t("Terrain: slope and water", "Terenul: panta și apa"), Tr.t("Tutorial", "Tutorial"), PlotPage.helpTerrainWindow(), "twin", DemoFarm.TWIN));
		st.add(new Tour.Step(Tr.t("Map scale", "Scara hărții"), Tr.t("Tutorial", "Tutorial"), PlotPage.helpScale(), "scale", DemoFarm.SCALE));
		st.add(new Tour.Step(Tr.t("The parcels on the map", "Parcelele pe hartă"), Tr.t("Tutorial", "Tutorial"), PlotPage.helpCards(), "cards", DemoFarm.CARDS));
		st.add(new Tour.Step(Tr.t("Name", "Nume"), Tr.t("Tutorial", "Tutorial"), Tr.t("Give the parcel a name you will recognise. The weather comes from the parcel's centre.",
				"Dă parcelei un nume pe care îl recunoști. Vremea vine din centrul parcelei."), "name", 2));
		st.add(new Tour.Step(Tr.t("Crop", "Cultura"), Tr.t("Tutorial", "Tutorial"), Tr.t("In Edit parcel (the pencil) choose the crop from a list and the sowing date. Without them the Season screen and the disease risks cannot work.",
				"În Editează parcela (creionul) alegi cultura dintr-o listă și data semănatului. Fără ele ecranul Sezon și riscurile de boală nu pot funcționa."), "crop", 2));
		st.add(new Tour.Step(Tr.t("Record", "Înregistrează"), Tr.t("Tutorial", "Tutorial"), Tr.t("In Statistics, under RECORD, you add Irrigation, Measurement, Treatment and Note, each with its date. They feed the water balance and the pre-harvest interval.",
				"În Statistici, sub ÎNREGISTREAZĂ, adaugi Irigare, Măsurătoare, Tratament și Notă, fiecare cu data ei. Ele intră în bilanțul apei și în timpul de pauză."), "record", 3));
		String[] tn = { Tr.t("Operational", "Operațional"), Tr.t("Water & Soil", "Apă & Sol"), Tr.t("Season", "Sezon"), Tr.t("Risks", "Riscuri") };
		String[][] tx = StatsPage.texts();
		for (int i = 0; i < 4; i++) {
			st.add(new Tour.Step(tn[i], Tr.t("What you see", "Ce vezi"), tx[0][i], "see", 3 + i));
			if (i == 1) st.add(new Tour.Step(tn[i], Tr.t("Estimated reserve", "Rezervă estimată"), StatsPage.reserveText(), "reserve", 3 + i));
		}
		st.add(new Tour.Step("PDF · CSV", Tr.t("Tutorial", "Tutorial"), Tr.t("PDF · CSV saves the summary, the next 72 hours and the days in Downloads; the PDF also has the treatment register.", "PDF · CSV salvează rezumatul, următoarele 72 de ore și zilele în Descărcări; PDF-ul are și registrul de tratamente.") + " " + Tr.t("Export all (CSV, ZIP) saves all of the parcel's data in one archive: the log, the treatments, the irrigation, the weather days, the harvests and the seasons, as tables for Excel.", "Export tot (CSV, ZIP) salvează toate datele parcelei într-o arhivă: jurnalul, tratamentele, irigările, vremea pe zile, recoltele și sezoanele, ca tabele pentru Excel."), "pdf", 3));
		st.add(new Tour.Step(Tr.t("The terrain in the PDF", "Terenul în raportul PDF"), Tr.t("Tutorial", "Tutorial"), PlotPage.helpPdfTerrain(), "pdfpage", DemoFarm.PDF));
		st.add(new Tour.Step(Tr.t("Statistics", "Statistici"), Tr.t("Tutorial", "Tutorial"), Tr.t("Then the four screens fill with data: Operational, Water & Soil, Season, Risks. On a real parcel's Statistics the round (?) explains the screen you are on.",
				"Apoi cele patru ecrane se umplu cu date: Operațional, Apă & Sol, Sezon, Riscuri. La Statisticile unei parcele adevărate, butonul rotund (?) explică ecranul pe care ești."), "tabs", 3));
		st.add(new Tour.Step(Tr.t("Statistics", "Statistici"), Tr.t("Tutorial", "Tutorial"), Tr.t("Reading the screens: green is good, yellow asks for care, red is a warning. A tap on a box explains it. The numbers are estimates from weather models: check them in the field.",
				"Cum citești ecranele: verde e bine, galben cere grijă, roșu e avertizare. Atingerea unei casete o explică. Cifrele sunt estimări din modele meteo: verifică-le în câmp."), "see", 3));
		// v3.011 (Viorel 26.12 22:51): Fermier 3.0, Phase 1, in the same tutorial
		String t3 = Tr.t("Fermier 3.0 · in progress", "Fermier 3.0 · în lucru");
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), Tr.t("New functions are being worked on. In Settings, under Icon theme, the Fermier 3.0 section has a switch, off at the start. It shows only with Farmer mode on.",
				"Se lucrează la funcții noi. În Setări, sub Temă icon, secțiunea Fermier 3.0 are un comutator, oprit la început. Apare doar cu Modul Fermier pornit.") + " " + Tr.t("Below it, “Trial parcels” adds 3 parcels with several years of history.", "Dedesubt, „Parcele de probă” adaugă 3 parcele cu istoric pe mai mulți ani.") + no, "f3switch", DemoFarm.SWITCH));
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), Tr.t("With the switch on, Parcels shows 5 example parcels near Călărași. Your own parcels are hidden, not touched. The examples send no notifications and are not in the backup.",
				"Cu comutatorul pornit, Parcele arată 5 parcele de exemplu lângă Călărași. Parcelele tale sunt ascunse, neatinse. Exemplele nu trimit notificări și nu intră în copia de rezervă.") + no, "examples", DemoFarm.EXAMPLES));
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), Tr.t("On an example parcel, Parcel data holds the soil, the sowing and the irrigation: what you type comes first, the rest is marked as an estimate. Terrain shows the slope and the lower places, downloaded only for the parcel's area.",
				"La o parcelă de exemplu, Datele parcelei țin solul, semănatul și irigarea: ce scrii tu are prioritate, restul e marcat estimat. Terenul arată panta și locurile mai joase, descărcate doar pentru zona parcelei.") + no, "f3data", DemoFarm.DATA));
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), PlotPage.helpPlot() + no, "plot", DemoFarm.PLOT));
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), PlotPage.helpCoords() + " " + PlotPage.helpEditPoints() + no, "coords", DemoFarm.COORDS));
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), PlotPage.helpSplitAreas() + no, "s_how", DemoFarm.HOW));
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), PlotPage.helpSplitPoints() + no, "s_points", DemoFarm.POINTS));
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), PlotPage.helpSplitCrops() + no, "s_crop", DemoFarm.CROPS));
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), PlotPage.helpHere(), "here", DemoFarm.HERE));
		// v3.030 (Fermier 3.0, faza 3): the full journal and the trial date
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), Tr.t("The full journal: at sowing you can add the density, the rows and the fertiliser; “Note” has Observation, for weeds, diseases, pests and plants per m²; at harvest you can write the moisture and the losses. Oats are in the crop list.",
				"Jurnalul complet: la semănat poți adăuga densitatea, rândurile și îngrășământul; „Notează” are Observație, pentru buruieni, boli, dăunători și plante pe m²; la recoltare poți scrie umiditatea și pierderile. Ovăzul e în lista de culturi."), "examples", DemoFarm.EXAMPLES));
		// v3.040 (faza 4): the count in the field
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), countText(), "f3count", DemoFarm.COUNT));
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), Tr.t("“Trial date”, on the example parcels screen: choose a day and the examples behave as if it were that day, with the weather of the same day of the year before. “Back to today” ends it.",
				"„Data de probă”, pe ecranul parcelelor de exemplu: alegi o zi și exemplele se poartă ca atunci, cu vremea din aceeași zi a anului trecut. „Înapoi la azi” o încheie."), "examples", DemoFarm.EXAMPLES));
		st.add(new Tour.Step(t3, Tr.t("Tutorial", "Tutorial"), Tr.t("The Trial log, opened from the example parcels screen, records only what Fermier 3.0 does. Save it on the phone and send it for analysis.",
				"Jurnalul de probă, deschis din ecranul parcelelor de exemplu, notează doar ce face Fermier 3.0. Îl salvezi în telefon și îl trimiți pentru analiză."), "log", DemoFarm.EXAMPLES));
		return st;
	}

	/** MARK: the step to open at ("mark" or "mark/n", the n-th step so marked, from 0); "": the start. */
	void start(String mark) {
		root.addView(screen, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		List<Tour.Step> st = topic.equals("weather") ? DemoScenes.weather() : topic.equals("navigation") ? DemoScenes.navigation() : farmer();
		tour = new Tour(a, root, dark, st, new Tour.Driver() {
			public void prepare(Tour.Step s, Runnable ready) {
				draw(s.tab);
				ready.run();
			}

			public RectF rect(Tour.Step s, float bottom) {
				return s.tab == DemoScenes.MAIN ? scenes.rect(s, bottom) : null;
			}

			public void ended() {
				Tour.giveBack();
				root.removeView(screen);
				if (onEnd != null) onEnd.run();
			}
		});
		Tour.makeRoom(root);
		int at = indexOf(st, mark);
		draw(st.get(at).tab);
		tour.start(at);
	}

	private static int indexOf(List<Tour.Step> st, String mark) {
		if (mark == null || mark.length() == 0) return 0;
		int n = 0, slash = mark.indexOf('/');
		if (slash > 0) {
			n = Integer.parseInt(mark.substring(slash + 1));
			mark = mark.substring(0, slash);
		}
		for (int i = 0; i < st.size(); i++) if (st.get(i).mark.equals(mark) && n-- == 0) return i;
		return 0;
	}

	// --- the drawings --------------------------------------------------------------------------------

	TextView t(String s, float sp, boolean bold, int color) {
		TextView v = new TextView(a);
		v.setText(s);
		v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * fs);
		v.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
		v.setTextColor(color);
		return v;
	}

	LinearLayout col() {
		LinearLayout c = new LinearLayout(a);
		c.setOrientation(LinearLayout.VERTICAL);
		return c;
	}

	LinearLayout box() {
		LinearLayout c = col();
		c.setBackground(Glass.pill(card, edge, px(16), dp));
		c.setPadding(px(14), px(10), px(14), px(12));
		return c;
	}

	LinearLayout.LayoutParams gap(int top) {
		LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		l.topMargin = px(top);
		return l;
	}

	/** v2.360: the four records on one row; on two when a word would be cut (a small phone, large text). */
	private View records(LinearLayout row) {
		float cell = (Tour.pageW(a) - px(32) - 3 * px(8)) / 4f;
		boolean fit = true;
		for (int i = 0; i < row.getChildCount(); i++) {
			TextView x = (TextView) row.getChildAt(i);
			fit &= x.getPaint().measureText(x.getText().toString()) + px(6) <= cell;
		}
		if (fit) return row;
		LinearLayout two = col();
		LinearLayout line = null;
		for (int i = 0; row.getChildCount() > 0; i++) {
			View x = row.getChildAt(0);
			row.removeViewAt(0);
			if (i % 2 == 0) {
				line = new LinearLayout(a);
				two.addView(line, gap(i == 0 ? 0 : 8));
			}
			LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			if (i % 2 > 0) l.leftMargin = px(8);
			line.addView(x, l);
		}
		return two;
	}

	/** A field with its corners and the blue dot, drawn. */
	View fieldMap() {
		return new View(a) {
				final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

				@Override
				protected void onDraw(Canvas cv) {
					float w = getWidth(), h = getHeight();
					p.setStyle(Paint.Style.FILL);
					p.setColor(dark ? 0xFF2E3A2C : 0xFFCFE3C2);
					cv.drawRoundRect(0, 0, w, h, 16 * dp, 16 * dp, p);
					p.setColor(dark ? 0xFF3C4F38 : 0xFFB9D6A8);
					Path f = new Path();
					f.moveTo(w * 0.22f, h * 0.30f);
					f.lineTo(w * 0.74f, h * 0.22f);
					f.lineTo(w * 0.80f, h * 0.68f);
					f.lineTo(w * 0.30f, h * 0.78f);
					f.close();
					cv.drawPath(f, p);
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(3 * dp);
					p.setColor(accent);
					cv.drawPath(f, p);
					p.setStyle(Paint.Style.FILL);
					float[][] q = { { 0.22f, 0.30f }, { 0.74f, 0.22f }, { 0.80f, 0.68f }, { 0.30f, 0.78f } };
					for (float[] z : q) {
						p.setColor(0xFFFFFFFF);
						cv.drawCircle(w * z[0], h * z[1], 8 * dp, p);
						p.setColor(accent);
						cv.drawCircle(w * z[0], h * z[1], 5 * dp, p);
					}
					p.setColor(0xFFFFFFFF);
					cv.drawCircle(w * 0.5f, h * 0.52f, 11 * dp, p);
					p.setColor(0xFF1E88E5);
					cv.drawCircle(w * 0.5f, h * 0.52f, 8 * dp, p);
				}
			};
	}

	/** The tab bar with tab SEL chosen. */
	private View tabBar(int sel) {
		LinearLayout tabs = new LinearLayout(a);
		tabs.setBackground(Glass.pill(Glass.disc(dark), 0, px(22), dp));
		tabs.setPadding(px(4), px(4), px(4), px(4));
		String[] n = { Tr.t("Operational", "Operațional"), Tr.t("Water & Soil", "Apă & Sol"), Tr.t("Season", "Sezon"), Tr.t("Risks", "Riscuri") };
		for (int i = 0; i < 4; i++) {
			FitText x = new FitText(a, 1000, 0.45f).one(0.45f); // the names shrink to the width instead of being cut
			x.setText(n[i]);
			x.setTextSize(13 * fs);
			x.setTypeface(Typeface.DEFAULT_BOLD);
			x.setTextColor(i == sel ? Theme.onPastel(dark) : dim);
			x.setGravity(Gravity.CENTER);
			x.setPadding(px(2), px(8), px(2), px(8));
			if (i == sel) x.setBackground(Glass.pill(Theme.pastel(dark), 0, px(18), dp));
			tabs.addView(x, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		}
		return Tour.mark(tabs, "tabs");
	}

	private LinearLayout kpi(String label, String value, int color) {
		LinearLayout b = box();
		b.addView(t(label, 12.5f, true, dim));
		b.addView(t(value, 19, true, color));
		return b;
	}

	/** The mock-up of the Statistics tab SEL (1 Water & Soil, 2 Season, 3 Risks): a few boxes with the real names and made-up values. */
	private void tabScreen(LinearLayout c, int sel) {
		c.addView(tabBar(sel), gap(10));
		int green = dark ? 0xFF22C55E : 0xFF16A34A, amber = dark ? 0xFFF59E0B : 0xFFD97706, red = dark ? 0xFFEF4444 : 0xFFDC2626, blue = dark ? 0xFF38BDF8 : 0xFF0284C7;
		LinearLayout g = new LinearLayout(a);
		if (sel == 1) {
			LinearLayout.LayoutParams w = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), w2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			w2.leftMargin = px(8);
			g.addView(kpi(Tr.t("Rain 7 days", "Ploi 7 zile"), "12 mm", ink), w);
			g.addView(kpi(Tr.t("Evaporation", "Evaporare"), "−18 mm", ink), w2);
			LinearLayout.LayoutParams w3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			w3.leftMargin = px(8);
			g.addView(kpi(Tr.t("Balance", "Bilanț"), "−6 mm", amber), w3);
		} else if (sel == 2) {
			LinearLayout.LayoutParams w = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), w2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			w2.leftMargin = px(8);
			g.addView(kpi(Tr.t("Growing degree days (GDD)", "Grade-zile utile (GDD)"), "812 °C·" + Tr.t("days", "zile"), blue), w);
			g.addView(kpi(Tr.t("Estimated stage", "Stadiul estimat"), "—", ink), w2);
		} else {
			String[] rn = { Tr.t("Fungal diseases", "Boli fungice"), Tr.t("Ground frost", "Îngheț la sol"), Tr.t("Heat stress", "Stres termic"), Tr.t("Wind · hail", "Vânt · grindină") };
			String[] pc = { "62%", "0%", "5%", "33%" };
			int[] cl = { amber, green, green, amber };
			g.setOrientation(LinearLayout.VERTICAL);
			for (int r = 0; r < 2; r++) {
				LinearLayout row = new LinearLayout(a);
				for (int q = 0; q < 2; q++) {
					LinearLayout.LayoutParams w = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
					if (q > 0) w.leftMargin = px(8);
					row.addView(kpi(rn[r * 2 + q], pc[r * 2 + q], cl[r * 2 + q]), w);
				}
				g.addView(row, gap(r == 0 ? 0 : 8));
			}
		}
		if (sel == 1 || sel == 2) {
			// the chart the text speaks of
			LinearLayout all = col();
			all.addView(g);
			LinearLayout chart = box();
			chart.addView(t(sel == 1 ? Tr.t("Soil temperature 6 / 18 cm", "Temperatura solului 6 / 18 cm") : Tr.t("Growing degree days (GDD)", "Grade-zile utile (GDD)"), 12.5f, true, dim));
			chart.addView(t("▁▂▃▄▅▆▇", 22, false, sel == 1 ? blue : green), gap(4));
			all.addView(chart, gap(8));
			c.addView(Tour.mark(all, "see"), gap(12));
		} else c.addView(Tour.mark(g, "see"), gap(12));
		if (sel == 1) c.addView(Tour.mark(kpi(Tr.t("Estimated reserve", "Rezervă estimată"), "42 mm · 42 %", amber), "reserve"), gap(8));
	}

	/** The mock-up of screen K: 0 Parcels, 1 map, 2 Edit parcel, 3 Statistics. */
	private void draw(int k) {
		if (shown == k) return;
		shown = k;
		screen.removeAllViews();
		if (k == DemoScenes.MAIN) {
			scenes.draw(k, screen, null);
			return;
		}
		boolean wide = Tour.pageW(a) >= px(600) || a.getResources().getDisplayMetrics().heightPixels < px(520);
		// v2.353: the drawing scrolls (the tour brings each part above its card) and stays in its column beside the card
		FrameLayout sheet = new FrameLayout(a);
		screen.addView(sheet, Tour.pageLp());
		ScrollView sv = new ScrollView(a);
		sv.setVerticalScrollBarEnabled(false);
		sheet.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		LinearLayout c = col();
		c.setPadding(px(16), px(14) + band(), px(16), px(90));
		if (k >= DemoFarm.FIRST) {
			DemoFarm.draw(this, k, c);
			sv.addView(c, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			return;
		}
		if (k > DemoScenes.MAIN) {
			scenes.draw(k, screen, c);
			sv.addView(c, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			return;
		}
		String[] heads = { Tr.t("Parcels", "Parcele"), Tr.t("Parcel coordinates", "Coordonatele parcelei"), Tr.t("Edit parcel", "Editează parcela"), Tr.t("Statistics", "Statistici"), "", "", "", Tr.t("Settings", "Setări") };
		LinearLayout hd = new LinearLayout(a);
		hd.setGravity(Gravity.CENTER_VERTICAL);
		FitText title = new FitText(a, 1000, 0.5f).one(0.5f); // phase 11: the title shrinks instead of breaking a word
		title.setText(heads[k >= 4 && k <= 6 ? 3 : k]);
		title.setTextSize(22 * fs);
		title.setTypeface(Typeface.DEFAULT_BOLD);
		title.setTextColor(ink);
		hd.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		if (k == 7) {
			LinearLayout sb = box();
			sb.addView(t(Tr.t("System & support", "Sistem & Suport").toUpperCase(), 13, true, dim));
			LinearLayout ic = new LinearLayout(a);
			ic.setGravity(Gravity.CENTER_VERTICAL);
			for (int i = 0; i < 7; i++) {
				final boolean first = i == 0;
				View d = new View(a) {
					final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

					@Override
					protected void onDraw(Canvas cv) {
						float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2 - 2 * dp;
						p.setStyle(first ? Paint.Style.FILL : Paint.Style.STROKE);
						p.setStrokeWidth(2 * dp);
						p.setColor(first ? ink : dim);
						cv.drawCircle(w / 2, h / 2, r, p);
						p.setStyle(Paint.Style.STROKE);
						p.setStrokeCap(Paint.Cap.ROUND);
						p.setColor(first ? page : dim);
						if (first) {
							cv.drawLine(w / 2, h * 0.68f, w / 2, h * 0.42f, p);
							cv.drawArc(w * 0.32f, h * 0.30f, w * 0.52f, h * 0.52f, 180, 160, false, p);
							cv.drawArc(w * 0.48f, h * 0.26f, w * 0.70f, h * 0.50f, 20, 160, false, p);
						} else cv.drawCircle(w / 2, h / 2, r * 0.35f, p);
					}
				};
				LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, px(46), 1);
				if (i > 0) dl.leftMargin = px(4);
				ic.addView(first ? Tour.mark(d, "farmer") : d, dl);
			}
			sb.addView(ic, gap(10));
			c.addView(hd);
			c.addView(sb, gap(16));
			sv.addView(c, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			return;
		}
		if (k == 0 || k >= 3) {
			TextView pl = t(k == 0 ? "" : "PDF · CSV", 15, true, ink);
			if (k == 0) {
				android.graphics.drawable.Drawable tr = new LineIcon("transfer", ink);
				tr.setBounds(0, 0, px(22), px(22));
				pl.setCompoundDrawables(tr, null, null, null);
			}
			pl.setGravity(Gravity.CENTER);
			pl.setPadding(px(14), px(8), px(14), px(8));
			pl.setBackground(Glass.pill(Glass.disc(dark), edge, px(22), dp));
			LinearLayout.LayoutParams pll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			pll.leftMargin = px(10);
			if (k == 0) hd.addView(Tour.mark(pl, "transfer"), pll);
			else {
				LinearLayout ex = new LinearLayout(a);
				ex.addView(pl);
				TextView zip = t("ZIP", 15, true, ink);
				zip.setPadding(px(14), px(8), px(14), px(8));
				zip.setBackground(Glass.pill(Glass.disc(dark), edge, px(22), dp));
				LinearLayout.LayoutParams zl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				zl.leftMargin = px(6);
				ex.addView(zip, zl);
				hd.addView(Tour.mark(ex, "pdf"), pll);
			}
		}
		c.addView(hd);
		if (k == 0) {
			LinearLayout e = box();
			e.addView(t("—", 16, false, dim));
			c.addView(e, gap(14));
			FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(56), px(56), Gravity.BOTTOM | Gravity.END);
			lp.setMargins(0, 0, px(20), px(24));
			TextView plus = t("+", 30, true, Tour.onAccent(accent));
			plus.setGravity(Gravity.CENTER);
			plus.setBackground(Glass.pill(accent, 0, px(28), dp));
			plus.setElevation(px(6));
			plus.setContentDescription(Tr.t("New parcel", "Parcelă nouă"));
			sv.addView(c, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			sheet.addView(Tour.mark(plus, "plus"), lp);
			return;
		}
		if (k == 1) {
			View map = fieldMap();
			c.addView(Tour.mark(map, "map"), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(wide ? 220 : 340)));
			((LinearLayout.LayoutParams) map.getLayoutParams()).topMargin = px(14);
			TextView save = t("✓ " + Tr.t("Save", "Salvează"), 15, true, Tour.onAccent(accent));
			save.setGravity(Gravity.CENTER);
			save.setPadding(px(18), px(10), px(18), px(10));
			save.setBackground(Glass.pill(accent, 0, px(22), dp));
			LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			sl.topMargin = px(12);
			c.addView(save, sl);
		} else if (k == 2) {
			LinearLayout n = box();
			n.addView(t(Tr.t("Name", "Nume"), 12.5f, true, dim));
			n.addView(t("P1", 18, true, ink));
			c.addView(Tour.mark(n, "name"), gap(14));
			LinearLayout ar = box();
			ar.addView(t(Tr.t("Area from the corners", "Suprafață din colțuri"), 12.5f, true, dim));
			ar.addView(t("12,4 ha", 18, true, ink));
			c.addView(ar, gap(10));
			LinearLayout cr = col();
			LinearLayout a1 = box();
			a1.addView(t(Tr.t("Crop", "Cultura"), 12.5f, true, dim));
			a1.addView(t(Tr.t("choose…", "alege…"), 17, true, accent));
			cr.addView(a1);
			LinearLayout a2 = box();
			a2.addView(t(Tr.t("Sowing date", "Data semănatului"), 12.5f, true, dim));
			a2.addView(t(Tr.t("choose…", "alege…"), 17, true, accent));
			cr.addView(a2, gap(10));
			c.addView(Tour.mark(cr, "crop"), gap(10));
		} else if (k >= 4) {
			LinearLayout p0 = box();
			p0.addView(t("P1", 18, true, ink));
			c.addView(p0, gap(12));
			tabScreen(c, k - 3);
		} else {
			LinearLayout p0 = box();
			p0.addView(t("P1", 18, true, ink));
			c.addView(p0, gap(12));
			c.addView(tabBar(0), gap(10));
			LinearLayout hs = new LinearLayout(a);
			hs.setBackground(Glass.pill(card, edge, px(16), dp));
			hs.setPadding(px(10), px(14), px(10), px(14));
			int[] hc = { 0xFFD97706, 0xFFD97706, 0xFF16A34A, 0xFF16A34A, 0xFF16A34A, 0xFFDC2626, 0xFFDC2626, 0xFFD97706 };
			for (int i = 0; i < hc.length; i++) {
				View cell = new View(a);
				cell.setBackground(Glass.pill(hc[i], 0, px(8), dp));
				LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, px(44), 1);
				if (i > 0) cl.leftMargin = px(4);
				hs.addView(cell, cl);
			}
			LinearLayout all = col();
			LinearLayout act = box();
			act.addView(t(Tr.t("Action of the day", "Acțiunea zilei"), 12.5f, true, dim));
			act.addView(t("06:00–10:00 · 82/100", 16, true, ink));
			all.addView(act);
			LinearLayout crop = box();
			crop.addView(t(Tr.t("Current crop", "Cultura actuală"), 12.5f, true, dim));
			crop.addView(t("P1", 16, true, ink));
			all.addView(crop, gap(8));
			all.addView(hs, gap(8));
			c.addView(Tour.mark(all, "see"), gap(12));
			c.addView(t(Tr.t("Record", "Înregistrează").toUpperCase(), 13, true, dim), gap(18));
			LinearLayout r = new LinearLayout(a);
			String[] b = { Tr.t("Irrigation", "Irigare"), Tr.t("Measurement", "Măsurătoare"), Tr.t("Treatment", "Tratament"), Tr.t("Note", "Notă") };
			for (int i = 0; i < 4; i++) {
				TextView x = t(b[i], 13, false, ink);
				x.setGravity(Gravity.CENTER);
				x.setSingleLine(true);
				x.setPadding(px(2), px(26), px(2), px(14));
				x.setBackground(Glass.pill(card, edge, px(16), dp));
				LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
				if (i > 0) l.leftMargin = px(8);
				r.addView(x, l);
			}
			c.addView(Tour.mark(records(r), "record"), gap(6));
		}
		sv.addView(c, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
	}

	/** v3.040: what "Count in the field" is for (the tutorials). */
	static String countText() {
		return Tr.t("“Count in the field”, on the Production tab: before the harvest you count at least 5 samples in different places, and the app estimates the yield in t/ha and in tonnes. Each sample is saved at once, without internet.", "„Numără în câmp”, în fila Producție: înainte de recoltare numeri cel puțin 5 probe în locuri diferite, iar aplicația estimează producția în t/ha și în tone. Fiecare probă se salvează imediat, fără internet.");
	}
}
