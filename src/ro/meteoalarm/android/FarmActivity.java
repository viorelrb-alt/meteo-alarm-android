package ro.meteoalarm.android;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Farm;
import ro.meteoalarm.android.core.Screen;
import ro.meteoalarm.android.core.Texts;
import ro.meteoalarm.android.core.Tr;

/**
 * Farmer mode (v2.50, Viorel 2026-11-07), ⚙︎ › Parcels: the farmer's saved places. "Save the place
 * here" takes the phone's position, then the map (OpenStreetMap) shows it with a pin to move and a
 * name to give ("parcel 96/5"). A parcel's page has its weather in separate boxes (wind, wind
 * direction, chance of rain, air humidity, soil moisture, soil temperature, air temperature), its
 * alerts on or off, and its statistics for a chosen period of the last 28 days, which can be saved
 * as a PDF in Downloads. Everything stays on this phone.
 */
public final class FarmActivity extends Activity implements UiKit.Banded {
	private static final int ASK_LOC = 11, ASK_NOTIFY = 12, SAVE_PDF = 13;
	/** A parcel's data are downloaded again when older than this. */
	private static final long FRESH_MS = 30 * 60000L;

	private boolean dark, imp, clk12;
	private int page, ink, dim, band, bandInk, card, btn, accent;
	private float dp;
	private FrameLayout root;
	private final Handler ui = new Handler(Looper.getMainLooper());
	/** What is shown: "list", "parcel" (v3.30: with its statistics), "map". */
	private String screen = "list";
	private long curId;
	/** The map: the parcel moved (its id) or a new one (-1); where to go back. */
	private long mapId = -1;
	private String mapBack = "list";
	private String from, to;
	private byte[] pdfBytes;
	private String pdfName;
	private Runnable afterLoc;
	private LocationManager lm;
	private LocationListener locListener;
	private TextView status;
	/**
	 * Opened from the parcel's name on the main screen (v2.60): "parcel", "stats" or "map" for
	 * parcel ENTRY_ID; back from that page closes this window. Null: opened from ⚙︎ › Parcele.
	 */
	private String entry;
	/** The parcels ticked for deleting (v2.60). */
	private final java.util.Set<Long> ticked = new java.util.HashSet<Long>();

	@Override
	protected void onCreate(Bundle b) {
		MainActivity.subs++;
		Demo3.on(this); // v3.030: the trial day holds from the first screen
		orient = getResources().getConfiguration().orientation;
		dark = getIntent().getBooleanExtra("dark", false);
		ro.meteoalarm.android.core.Theme.pal = Fetcher.prefs(this).getInt("palette", 0);
		ro.meteoalarm.android.core.WxIcon.set = Fetcher.iconTheme(Fetcher.prefs(this));
		setTheme(dark ? android.R.style.Theme_DeviceDefault_NoActionBar : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
		super.onCreate(b);
		Fonts.init(this);
		Lang.apply(this);
		dp = getResources().getDisplayMetrics().density;
		// The app's colours: the Kindle's black and white, or Claude's dark ones.
		// v3.60: the colours of the theme in use.
		page = ro.meteoalarm.android.core.Theme.page(dark);
		ink = ro.meteoalarm.android.core.Theme.ink(dark);
		dim = ro.meteoalarm.android.core.Theme.dim(dark);
		band = ro.meteoalarm.android.core.Theme.band(dark);
		bandInk = ro.meteoalarm.android.core.Theme.bandInk(dark);
		card = ro.meteoalarm.android.core.Theme.card(dark);
		btn = ro.meteoalarm.android.core.Theme.surface(dark);
		accent = ro.meteoalarm.android.core.Theme.accent(dark);
		Cities.City c = Cities.City.fromKey(Fetcher.prefs(this).getString("city", ""));
		imp = Region.imperial(this, c);
		clk12 = Region.clk12(this, c);
		getWindow().getDecorView().setBackgroundColor(page);
		getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
		root = new FrameLayout(this);
		root.setBackgroundColor(page);
		// v2.130 (Viorel): the camera's band of the main screen, floating over the Parcels page.
		FrameLayout outer = new FrameLayout(this);
		outer.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		Typeface fr = Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Regular.ttf"), fbd = Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Bold.ttf");
		topBand = new TopBand(this, null, new ro.meteoalarm.android.core.Texts(Tr.lang()), clk12, dark, fr, fbd, 0, 0, true);
		topBand.setVisibility(View.GONE);
		outer.addView(topBand, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, TopBand.height(this, null), Gravity.TOP));
		if (Build.VERSION.SDK_INT >= 28) {
			WindowManager.LayoutParams wl = getWindow().getAttributes();
			wl.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30 ? 3 : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
			getWindow().setAttributes(wl);
		}
		outerView = outer;
		// v2.353 (Viorel, mockup v4): the (?) button, at the same place on every page, over it and not moving with it
		fab = new HelpButton(this, dark);
		fab.setVisibility(View.GONE);
		fab.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(FarmActivity.this, "TUTORIAL", "butonul (?) pe " + screen);
				help(0);
			}
		});
		int fs = px(HelpButton.SIZE);
		FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(fs, fs, Gravity.BOTTOM | Gravity.RIGHT);
		fl.rightMargin = px(4);
		outer.addView(fab, fl);
		// v3.031 (Viorel 30.12): the companion, the robot that guides the farmer (Fermier 2.0 and 3.0)
		companion = new Companion(this, outer, dark, new Companion.Host() {
			public String screen() {
				return screen;
			}

			public int tab() {
				return screen.equals("farm3") && farm3 != null ? farm3.tab() : stats != null ? stats.tab : 0;
			}

			public boolean f3() {
				return Demo3.on(FarmActivity.this);
			}

			public java.util.List<android.graphics.RectF> zones() {
				// v3.031: every tutorial of this window (Parcels, Statistics, Terrain...), not only the page's own
				Tour t = Tour.current;
				return t != null && t.activity() == FarmActivity.this ? t.zones() : null;
			}

			public void side(boolean typing) {
				if (isFinishing()) return;
				if (typing) {
					// a field has just been touched: the page only gets wider, it is not built again under the keyboard
					Tour.widen(root);
				} else if (screen.equals("plist") && plist != null) plist.show();
				else if (screen.equals("stats")) showStats(curId);
				else if (screen.equals("farm3") && farm3 != null) farm3.refresh();
				else if (screen.equals("pedit") && editor != null) editor.show(root, editor.p);
				if (!typing) { // the whole windows stay on top of the page that has been built again
					if (coords != null) coords.attach(root);
					if (split != null) split.attach(root);
				}
				UiKit.turnAll(root);
			}

			public long curParcel() {
				return curId;
			}

			public List<Parcels.Parcel> parcels() {
				return Parcels.sorted(FarmActivity.this);
			}

			public void goParcels() {
				home();
			}

			public void addParcel() {
				newOpen = true;
				showList();
				centerMe = false;
				locate();
			}

			public void work(int kind, Parcels.Parcel p) {
				companionWork(kind, p);
			}

			public void look(Parcels.Parcel p) {
				if (Demo3.on(FarmActivity.this)) showFarm3(p.id, Farm3Page.TODAY);
				else showStats(p.id);
			}

			public void edit(Parcels.Parcel p) {
				editBack = 0;
				showEdit(p);
			}

			public void backup() {
				FarmActivity.this.porter().backup(kit(), root);
			}

			public void exit() {
				Log.i(FarmActivity.this, "GHID", "„Ies din Modul Fermier”");
				finish();
			}

			public String updated(Parcels.Parcel p) {
				long f = Parcels.fetched(FarmActivity.this, p.id);
				return f > 0 ? time(f) : "";
			}

			public boolean keys() {
				return keys;
			}
		});
		root.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
			public void onChildViewAdded(View p, View c) {
				fabSync();
			}

			public void onChildViewRemoved(View p, View c) {
				fabSync();
			}
		});
		root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
				fabSync();
			}
		});
		setContentView(outer);
		// v2.130: with the band (the page under the camera) the navigation bar and the keyboard are
		// kept free by hand: the page ends above them.
		if (Build.VERSION.SDK_INT >= 30) outer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
			public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets in) {
				keys = in.isVisible(android.view.WindowInsets.Type.ime());
				if (topBand.getVisibility() == View.VISIBLE) {
					android.graphics.Insets nav = in.getInsets(android.view.WindowInsets.Type.navigationBars()), ime = in.getInsets(android.view.WindowInsets.Type.ime()),
							cut = in.getInsets(android.view.WindowInsets.Type.displayCutout());
					sideL = Math.max(nav.left, cut.left);
					sideR = Math.max(nav.right, cut.right);
					// v2.140 (Viorel): on the Parcels page the map goes under the camera; only the buttons and the cards move.
					if ("list".equals(screen)) {
						root.setPadding(0, 0, 0, Math.max(nav.bottom, ime.bottom));
						applySides();
					} else root.setPadding(sideL, zoneH, sideR, Math.max(nav.bottom, ime.bottom));
					topBand.setPadding(Math.max(nav.left, cut.left), 0, Math.max(nav.right, cut.right), 0);
				} else if (Build.VERSION.SDK_INT >= 35) {
					// v2.240 (targetSdk 36): edge to edge is forced; without the band the page stays clear of the bars.
					android.graphics.Insets s = in.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout()), ime = in.getInsets(android.view.WindowInsets.Type.ime());
					root.setPadding(s.left, s.top, s.right, Math.max(s.bottom, ime.bottom));
				}
				return in;
			}
		});
		// v2.352: the tutorial (⚙︎ › Tutorial): the Statistics of the first parcel with data, or a demonstration
		if (getIntent().getBooleanExtra("tour", false)) {
			startTutorial();
			return;
		}
		entry = getIntent().getStringExtra("open");
		long id = getIntent().getLongExtra("id", -1);
		Parcels.Parcel p = id >= 0 ? Parcels.get(this, id) : null;
		if ("onmap".equals(entry) && p != null) {
			showOnMap(id);
			return;
		}
		if (entry != null && p != null) {
			Log.i(this, "FERMIER", "parcela " + p.name + ": " + entry);
			curId = id;
			if (entry.equals("map")) showMap(id, p.name, p.lat, p.lon, 17, "finish");
			else if (entry.equals("edit")) {
				// v2.020: from the Statistics of the main screen; back or Save return there.
				editBack = 2;
				if (Demo3.on(this) && getIntent().getStringExtra("resow") == null && p.corners != null && p.corners.length >= 6) showPlot(p, PlotPage.OUTLINE);
				else showEdit(p);
				// v2.363: sowing again after a lost crop, from the main screen
				String resow = getIntent().getStringExtra("resow");
				if (resow != null && resow.length() == 1 && editor != null) editor.resow(resow.charAt(0));
			} else if (entry.equals("farm3") && Demo3.on(this)) showFarm3(id, getIntent().getIntExtra("tab", 0));
			else showStats(id);
			return;
		}
		boolean wantCopy = "backup".equals(entry);
		entry = null;
		Log.i(this, "FERMIER", "pagina Parcele deschisă (" + Parcels.all(this).size() + " parcele)");
		// v5.50 (Viorel): the farmer's "+" tab opens the new parcel's box at once.
		newOpen = getIntent().getBooleanExtra("add", false);
		// v2.280: the list of parcels first; the map (with the GPS) only for a new parcel.
		if (newOpen) {
			showList();
			centerMe = false;
			locate();
		} else home();
		if (wantCopy) porter().backup(kit(), root);
	}

	private DemoPage demo;
	/** v3.031: the farmer's companion. */
	private Companion companion;
	private HelpButton fab;
	private FrameLayout outerView;
	/** The keyboard is open: no (?) over it. */
	private boolean keys;

	/** v3.030.02: the height of the day-and-clock band over the page (0: none). */
	public int bandRoom() {
		return topBand != null && topBand.getVisibility() == View.VISIBLE ? zoneH : 0;
	}

	private void scr(String name) {
		if (!"plist".equals(name)) askedPlist = false;
		screen = name;
		fabSync();
	}

	/** v2.353: the (?) button: on every page, under the windows opened over it, clear of the phone's bars. */
	private void fabSync() {
		if (fab == null) return;
		boolean on = (windowOnTop() || ("plist list map pedit split stats plot farm3".indexOf(screen) >= 0) && screen.length() > 0 && root.getChildCount() == 1) && !keys;
		fab.setVisibility(on ? View.VISIBLE : View.GONE);
		// v3.031: the book follows the same pages as (?) and the bars' padding; it folds when the keyboard opens
		if (companion != null) {
			companion.pad(root.getPaddingLeft(), root.getPaddingTop(), root.getPaddingRight(), root.getPaddingBottom());
			companion.sync("plist stats pedit farm3 demo".indexOf(screen) >= 0 && screen.length() > 0); // v3.031: also the full tutorial (simulation)
		}
		fab.setTranslationX(-Math.max(root.getPaddingRight(), screen.equals("list") ? sideR : 0));
		// v3.023.03: on the Today page upright, above its row of tabs (it covered "History")
		int over = screen.equals("farm3") && farm3 != null && !windowOnTop() ? farm3.barRoom() : 0;
		fab.setTranslationY(-root.getPaddingBottom() - over);
	}

	boolean onFarm3() {
		return screen.equals("farm3");
	}

	/** v3.021: the coordinates or the split window is the top thing on the screen. */
	private boolean windowOnTop() {
		View top = root.getChildCount() > 0 ? root.getChildAt(root.getChildCount() - 1) : null;
		return top != null && (coords != null && top == coords.window() || split != null && top == split.window());
	}

	// --- v2.353: the help of the page shown ----------------------------------------------------------

	private Tour tour;
	/** The help opened a parcel's card: it folds it back at its end. */
	private boolean helpOpened;
	/** The page was laid out in the left column for the tour (a phone sideways). */
	private boolean tourSide;

	private static Tour.Step step(String title, String text, String mark) {
		return new Tour.Step(title, "", text, mark, 0);
	}

	/** What the page shown can do, part by part (the texts of the Help menu). */
	private List<Tour.Step> helpSteps() {
		List<Tour.Step> l = new java.util.ArrayList<Tour.Step>();
		String corners = Tr.t("The map opens at your position (the blue dot). Put the corners of the field with a finger; the area and the perimeter are worked out. Then Save.",
				"Harta se deschide la poziția ta (punctul albastru). Pune colțurile câmpului cu degetul; suprafața și perimetrul se calculează. Apoi Salvează.");
		String coords = Tr.t("Parcel coordinates", "Coordonatele parcelei"), parcels = Tr.t("Parcels", "Parcele");
		if (split != null) {
			// v3.021: the windows over the screens have their own (?)
			l.add(step(Tr.t("How you split", "Cum împarți"), PlotPage.helpSplitAreas(), "s_how"));
			l.add(step(Tr.t("Edit the points", "Editezi punctele"), PlotPage.helpSplitPoints(), "s_points"));
			// no part has its crop boxes yet: the sketch, under which they appear
			l.add(step(Tr.t("Crop", "Cultura"), PlotPage.helpSplitCrops(), Tour.find(root, "s_crop") != null ? "s_crop" : "s_points"));
		} else if (this.coords != null) {
			l.add(step(Tr.t("Coordinate system", "Sistem de coordonate"), PlotPage.helpCoords(), "c_sys"));
			l.add(step(Tr.t("Edit the points", "Editezi punctele"), PlotPage.helpEditPoints(), "c_points"));
		} else if (screen.equals("plot")) {
			l.add(step(Tr.t("Outline and Split", "Contur și Împarte"), PlotPage.helpPlot(), "plotmode"));
			l.add(step(Tr.t("Point here", "Punct aici"), PlotPage.helpHere(), "gps"));
			l.add(step(Tr.t("One step back", "Înapoi un pas"), Tr.t("↶ undoes the last change. Back leaves without saving.", "↶ anulează ultima schimbare. Înapoi iese fără salvare."), "undo"));
			l.add(step(Tr.t("Save", "Salvează"), Tr.t("One Save keeps the outline and the split together.", "O singură salvare păstrează și conturul, și împărțirea."), "plotsave"));
			l.add(step(Tr.t("Terrain", "Terenul"), PlotPage.helpGround(), "layers"));
			l.add(step(Tr.t("Map scale", "Scara hărții"), PlotPage.helpScale(), "scale"));
		} else if (screen.equals("farm3")) {
			// v3.020 (Fermier 3.0, faza 2)
			l.add(step(Tr.t("Today", "Azi"), Tr.t("What there is to do today, parcel by parcel: harvest, sowing, spraying or no spraying. The button with a word writes it in the journal in a few taps.",
					"Ce e de făcut azi, pe parcele: recoltare, semănat, stropit sau nu stropi. Butonul cu cuvânt îl scrie în jurnal în câteva atingeri."), "today"));
			l.add(step(Tr.t("Note", "Notează"), Tr.t("At the top, on every tab: choose the parcel and what you note (spraying, sowing, harvest, irrigation, measurement, note). Right after saving, Undo takes it back.",
					"Sus, pe toate filele: alegi parcela și ce notezi (stropit, semănat, recoltat, irigare, măsurătoare, notă). Imediat după salvare, Anulează îl ia înapoi.") + " " + Tr.t("Observation holds the weeds, diseases, pests and plants per m² you saw.", "La Observație scrii buruienile, bolile, dăunătorii și plantele pe m² pe care le-ai văzut."), "plus"));
			l.add(step(Tr.t("Journal", "Jurnal"), Tr.t("Every record of every parcel, newest first. The chips filter by kind.",
					"Toate înregistrările tuturor parcelelor, cele noi primele. Butoanele de sus filtrează după fel."), "list"));
			l.add(step(Tr.t("Production", "Producție"), Tr.t("The expected harvest day and what it is made of; the yield in a good year from Parcel data. A yield forecast as a range comes in a later phase.",
					"Ziua de recoltă așteptată și din ce e făcută; producția dintr-un an bun din Datele parcelei. Prognoza producției, ca interval, vine într-o fază următoare."), "chart"));
			l.add(step(Tr.t("History", "Istoric"), Tr.t("The seasons of the parcel, the comparison between them, all the records and the exports.",
					"Sezoanele parcelei, compararea lor, toate înregistrările și exporturile."), "history"));
		} else if (screen.equals("plist")) {
			// v3.010 (Fermier 3.0, faza 1): the card of the examples, first
			if (Demo3.on(this) && !plist.selecting()) l.add(step("Fermier 3.0", Tr.t("While Fermier 3.0 is on, you see 5 example parcels near Călărași. Yours are hidden and safe, and come back when you turn it off in Settings. “Start the examples again” puts the examples back as they were; the Trial log holds only what Fermier 3.0 does, to be saved and sent.",
					"Cât Fermier 3.0 e pornit, vezi 5 parcele de exemplu lângă Călărași. Ale tale sunt ascunse și în siguranță, și revin când îl oprești din Setări. „Reia exemplele” le pune la loc cum erau; Jurnalul de probă ține doar ce face Fermier 3.0, ca să-l salvezi și să-l trimiți.") + " " + Tr.t("“Trial date” lets the examples live on a day you choose.", "„Data de probă” le face pe exemple să trăiască într-o zi aleasă de tine."), "f3card"));
			if (!plist.selecting()) l.add(step(Tr.t("The map card", "Cardul hărții"), Tr.t("The drawing of a parcel opens the map. Tap its white line or drag it up to fold the card into a thin line; tap the line to unfold it. With no parcel, the card stays open and starts your first parcel.", "Desenul unei parcele deschide harta. Atinge linia albă sau trage-o în sus ca să strângi cardul într-o linie subțire; atinge linia ca să-l desfaci. Fără nicio parcelă, cardul rămâne deschis și pornește prima ta parcelă.") + " " + Tr.t("The map opens on the parcel you opened last, or where you are.", "Harta se deschide pe parcela deschisă ultima dată sau pe locul unde ești."), "mapcard"));
			// v3.031: the robot (the farmer's guide)
			if (!plist.selecting() && companion != null && companion.visible()) l.add(step(Tr.t("The guide (farmer robot)", "Ghidul (robotul fermier)"),
					Tr.t("The robot asks what you want to do and takes you to the right window. Touch it for its panel; hold and drag to move it. “Stop the guide” turns it off; ⚙︎ › Guide for the farmer brings it back.",
							"Robotul te întreabă ce vrei să faci și te duce la fereastra potrivită. Atinge-l pentru panoul lui; ține-l apăsat și trage ca să-l muți. „Oprește ghidul” îl oprește; ⚙︎ › Ghid pentru fermier îl aduce înapoi.")
							+ " " + Tr.t("Its window looks like a small phone. When its place changes, the robot flies there and the phone opens again. Drag the robot to the other side to move the phone too.",
							"Fereastra lui arată ca un telefon mic. Când își schimbă locul, robotul zboară acolo și telefonul se deschide din nou. Trage robotul pe partea cealaltă ca să muți și telefonul."), "book"));
			if (!Parcels.all(this).isEmpty()) l.add(step(parcels, Tr.t("Tap a parcel to open it; hold it to move, edit or delete parcels.", "Atinge o parcelă ca s-o deschizi; ține apăsat ca să muți, să editezi sau să ștergi parcele."), "row"));
			if (!plist.selecting()) {
				l.add(step(Tr.t("New parcel", "Parcelă nouă"), Tr.t("＋ adds a parcel on the map.", "＋ adaugă o parcelă pe hartă."), "plus"));
				l.add(step(Tr.t("The parcels on the map", "Parcelele pe hartă"), Tr.t("The map button on the Parcels page: the map with the parcels' cards (portrait a row at the bottom, landscape a column at the right). Kept only on this phone.",
						"Butonul hartă de pe pagina Parcele: harta cu casetele parcelelor (în portret un rând jos, în peisaj o coloană la dreapta). Rămân doar în acest telefon."), "map"));
				l.add(step(Tr.t("Bin", "Coș de gunoi"), Tr.t("The bin keeps deleted parcels 15 days; its red dot counts them.", "Coșul păstrează parcelele șterse 15 zile; bulina roșie le numără."), "bin"));
				l.add(step(Tr.t("Edit", "Editează"), Tr.t("The move sign, or a long press on a card, opens the editing: tick parcels, drag a card up or down, Edit and Delete at the bottom.",
						"Semnul de mutare, sau apăsarea lungă pe o casetă, deschide editarea: bifezi parcele, tragi o casetă în sus sau în jos, Editează și Șterge jos.") + " " + Tr.t("Keep your finger down while you drag: the card passes over as many places as you want; it is saved when you lift your finger, and Back puts it where it was.", "Cât ții degetul jos, caseta trece peste oricâte locuri vrei; se salvează când ridici degetul, iar „Înapoi” o pune la loc."), "move"));
				l.add(step(Tr.t("Backup copy", "Copie de rezervă"), Tr.t("📲: a backup copy of the parcels, by hand or by itself, and Export / Import.",
						"📲: copie de rezervă a parcelelor, cu mâna sau singură, și Export / Import."), "transfer"));
			}
		} else if (screen.equals("pedit")) {
			l.add(step(Tr.t("Name", "Nume"), Tr.t("Give the parcel a name you will recognise. The weather comes from the parcel's centre.", "Dă parcelei un nume pe care îl recunoști. Vremea vine din centrul parcelei."), "name"));
			l.add(step(Tr.t("Declared area", "Suprafață declarată"), Tr.t("The statistics use the declared area when there is one.", "Statisticile folosesc suprafața declarată, dacă există."), "area"));
			l.add(step(Tr.t("Split into subparcels", "Împărțire în subparcele"), Tr.t("Pencil › SPLIT: up to 4 subparcels (e.g. 4A–4D), each with its crop, variety, sowing date and estimated harvest.",
					"Creion › ÎMPĂRȚIRE: până la 4 subparcele (de ex. 4A–4D), fiecare cu cultura, soiul, data semănatului și recolta estimată."), "split"));
			l.add(step(Tr.t("Crop", "Cultura"), Tr.t("In Edit parcel (the pencil) choose the crop from a list and the sowing date. Without them the Season screen and the disease risks cannot work.",
					"În Editează parcela (creionul) alegi cultura dintr-o listă și data semănatului. Fără ele ecranul Sezon și riscurile de boală nu pot funcționa."), "crop"));
			l.add(step(coords, Tr.t("On the map the corners move with a finger; + Point, Circle and the long press work there too. The weather comes from the parcel's centre.",
					"Pe hartă colțurile se mută cu degetul; + Punct, Cerc și apăsarea lungă merg tot acolo. Vremea vine din centrul parcelei."), "coords"));
		} else if (screen.equals("split")) {
			l.add(step(Tr.t("Split into subparcels", "Împărțire în subparcele"), Tr.t("On the satellite view, drag the 2 points of a line along the edge; Along / Across turns it, ± Second line adds a third and fourth piece; ✎ types the points.",
					"Pe vederea din satelit tragi cele 2 puncte ale liniei pe margine; Pe lungime / Pe lățime o rotește, ± A doua linie adaugă a treia și a patra bucată; ✎ scrie punctele."), "box"));
			l.add(step(Tr.t("Crop", "Cultura"), Tr.t("Each piece takes the colour of its crop type (cereals gold, row crops green, vegetables orange, orchards and vines violet, fodder teal).",
					"Fiecare bucată ia culoarea tipului culturii (păioase auriu, prășitoare verde, legume portocaliu, pomi și vie violet, furaje turcoaz)."), "legend"));
			l.add(step(Tr.t("Shares", "Procente"), Tr.t("The shares can be corrected by hand; the declared area is shared out by them.", "Procentele se pot corecta de mână; suprafața declarată se împarte după ele."), "shares"));
		} else if (screen.equals("list") && newBox == null) {
			l.add(step(Tr.t("New parcel", "Parcelă nouă"), Tr.t("＋ adds a parcel on the map.", "＋ adaugă o parcelă pe hartă.") + " "
					+ Tr.t("The GPS button takes the map, and the new parcel's pin, where you are.", "Butonul GPS duce harta, și acul parcelei noi, unde ești."), "sheet"));
			if (!Parcels.all(this).isEmpty()) {
				l.add(step(parcels, PlotPage.helpCards(), "cards"));
				l.add(step(parcels, "✎  " + Tr.t("The pencil edits the parcel: name, sowing date, area, crop; the GPS of each point is typed in; a tap on the satellite view opens the parcel on the map, where its points move and the floppy saves them.",
						"Creionul editează parcela: numele, data semănatului, suprafața, cultura; coordonatele GPS ale fiecărui punct se scriu; atingerea vederii din satelit deschide parcela pe hartă, unde punctele se mută, iar discheta le salvează.") + "\n"
						+ Tr.t("The bars open its Statistics.", "Barele deschid Statisticile ei.") + "\n" + Tr.t("The bell turns its notifications on or off.", "Clopoțelul pornește sau oprește notificările ei.") + "\n"
						+ Tr.t("The bin deletes it; it stays 15 days in the bin with ↺ next to the GPS button.", "Coșul o șterge; stă 15 zile în coșul cu ↺ de lângă butonul GPS."), "cards"));
			}
			l.add(step(Tr.t("Map views", "Vederile hărții"), Tr.t("On the Parcels map, under ＋ and − (in landscape the two are on one row). One layer at a time; data: Open-Meteo.",
					"Pe harta Parcele, sub ＋ și − (în peisaj cei doi stau pe un rând). Un singur strat odată; date: Open-Meteo."), "layers"));
			l.add(step(Tr.t("Terrain", "Terenul"), PlotPage.helpGround(), "layers"));
			l.add(step(Tr.t("Map scale", "Scara hărții"), PlotPage.helpScale(), "scale"));
		} else {
			// a parcel's corners: a new one, or one that exists (its box, or the page with the map)
			if (newEditId < 0 && !mapCornersOn()) l.add(step(coords, corners, "newbox"));
			l.add(step(coords, Tr.t("In the satellite view the 4 corners are found from the picture and move with a finger; + Point adds one (up to 7), a long press deletes one.",
					"În vederea din satelit cele 4 colțuri se găsesc din imagine și se mută cu degetul; + Punct adaugă unul (până la 7), apăsarea lungă șterge unul.") + " " + Tr.t("Circle puts the points evenly on a circle.", "Cerc așază punctele la distanțe egale pe un cerc."), "newbox"));
			l.add(step(Tr.t("Save", "Salvează"), Tr.t("Save and ✕, above the new parcel's box, keep it or close the box.", "Salvează și ✕, deasupra casetei parcelei noi, o păstrează sau închid caseta."), "newcaps"));
		}
		return l;
	}

	private boolean mapCornersOn() {
		return screen.equals("map") && mapCorners;
	}

	/** Starts the help of the page shown at its step AT. */
	private void help(int at) {
		if (root.getChildCount() != 1 && !windowOnTop()) return;
		hideKeys(root);
		if (screen.equals("stats") && !windowOnTop()) {
			if (stats == null) return;
			if (at > 0) stats.startAt(at);
			else stats.startTour();
			return;
		}
		boolean map = windowOnTop() || screen.equals("list") || screen.equals("map") || screen.equals("plot"); // the map keeps the whole width, the card goes over its free side
		List<Tour.Step> l = helpSteps();
		tourSide = !map && Tour.makeRoom(root);
		if (tourSide) helpRedraw();
		tour = new Tour(this, root, dark, l, new Tour.Driver() {
			public void prepare(Tour.Step s, Runnable ready) {
				// the steps about a parcel's card: with the cards folded to names, one is opened for them
				if (s.mark.equals("cards") && screen.equals("list") && listOpen < 0 && Parcels.all(FarmActivity.this).size() > 1) {
					tourOpen(Parcels.all(FarmActivity.this).get(0).id);
					helpOpened = true;
				}
				ready.run();
			}

			public android.graphics.RectF rect(Tour.Step s, float bottom) {
				// v3.031: the robot is not in the page: its place on the window
				if ("book".equals(s.mark) && companion != null) return companion.bookRect();
				return null;
			}

			public void ended() {
				if (helpOpened) closeCards();
				helpOpened = false;
				helpBack();
			}
		});
		tour.topRoom = topIn;
		tour.start(at);
	}

	/** The page takes its whole width again. */
	private void helpBack() {
		Tour.giveBack();
		if (tourSide) {
			tourSide = false;
			helpRedraw();
		}
	}

	private void helpRedraw() {
		if (screen.equals("plist") && plist != null) plist.show();
		else if (screen.equals("pedit") && editor != null) editor.show(root, editor.p);
		else if (screen.equals("split") && splitPage != null) splitPage.show();
	}

	/** The tutorial's drawings over the screen; nothing is read or saved. */
	private void startDemo() {
		if (demo != null && demo.touring()) return;
		demo = new DemoPage(this, root, dark, "farmer", new Runnable() {
			public void run() {
				finish();
			}
		});
		demo.start(getIntent().getStringExtra("tourAt"));
	}

	/** v2.352: the whole tutorial (⚙︎ › Tutorial): a step-by-step simulation on drawings of the screens; nothing is read or saved. */
	private void startTutorial() {
		entry = "tour";
		screen = "demo";
		Log.i(this, "TUTORIAL", "tutorialul complet (simulare)");
		startDemo();
	}

	private boolean leaving;

	/** v3.030.04 (Viorel 30.12): when the farmer's page is the only one left (the app's main page closed itself
	 *  while the screen was off), "Back" opens the main page instead of dropping out of the app. */
	@Override
	public void finish() {
		if (!leaving && isTaskRoot()) {
			leaving = true;
			try {
				startActivity(new android.content.Intent(this, MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
			} catch (RuntimeException e) {
				Log3.i(this, "FERMIER", "pagina principală nu s-a deschis: " + e);
			}
		}
		super.finish();
	}

	@Override
	public void onBackPressed() {
		if (companion != null && companion.back()) return;
		if (stats != null && stats.touring()) {
			stats.endTour();
			return;
		}
		if (demo != null && demo.touring()) {
			demo.end();
			return;
		}
		if (tour != null && tour.active()) {
			tour.end();
			return;
		}
		if (coords != null) {
			if (!coords.back()) closeCoords();
			return;
		}
		if (split != null) {
			if (!split.back()) closeSplit();
			return;
		}
		if (trialSheet != null && trialSheet.open()) {
			trialSheet.close();
			return;
		}
		if (screen.equals("list") && crops != null && crops.closeSheet()) return;
		if (closeOverlay()) return;
		// v2.001: the Statistics and the parcel's edit page.
		if (screen.equals("farm3")) {
			if (farm3 != null && farm3.closeSheet()) return;
			f3 = -1;
			home();
			return;
		}
		if (screen.equals("stats")) {
			if (crops != null && crops.closeSheet()) return;
			if (stats != null && stats.closeSheet()) return;
			if (f3 >= 0) {
				showFarm3(curId, f3);
				return;
			}
			if (entry != null) finish();
			else home();
			return;
		}
		if (screen.equals("plot")) {
			if (crops != null && crops.closeSheet()) return;
			if (plot != null && plot.back()) return;
			Log3.i(this, "CONTUR", "închis fără salvare");
			plot = null;
			if (editBack == 2) finish();
			else if (editBack == 3) showFarm3(curId, Math.max(0, f3));
			else if (editBack == 1) showStats(curId);
			else home();
			return;
		}
		if (screen.equals("pedit")) {
			if (editor != null && editor.closeSheet()) return;
			editor = null;
			if (plotBehind && plot != null) {
				plotBehind = false;
				scr("plot");
				bandOn(false);
				plot.show();
			} else if (editBack == 2) finish();
			else if (editBack == 3) showFarm3(curId, Math.max(0, f3));
			else if (editBack == 1) showStats(curId);
			else home();
			return;
		}
		if (screen.equals("split")) {
			if (splitPage != null && splitPage.back()) return;
			splitPage = null;
			showEdit(Parcels.get(this, curId));
			return;
		}
		if (screen.equals("list") && closeNew()) return;
		// v2.280: the parcels' map goes back to the list of parcels; the list closes the page.
		if (screen.equals("plist")) {
			if (ParcelCopy.closeSheet()) return;
			if (plist != null && plist.back()) return;
			super.onBackPressed();
			return;
		}
		if (screen.equals("list")) {
			if (entry != null) finish();
			else home();
			return;
		}
		if (screen.equals("map")) {
			stopLoc();
			if (mapBack.equals("finish")) finish();
			else if (mapBack.equals("parcel")) showStats(curId);
			else if (mapBack.equals("pedit")) showEdit(Parcels.get(this, curId));
			else showList();
		} else if (screen.equals("parcel")) {
			if (entry != null) finish();
			else home();
		} else if (screen.equals("delete") || screen.equals("edit")) home();
		else super.onBackPressed();
	}

	/** v2.280 (Viorel 01.12): Export / Import on the Parcels page (was in ⚙︎ › Sistem și suport). */
	private DataPorter porter;

	private DataPorter porter() {
		if (porter == null) porter = new DataPorter(this, dark, 31, 32, new Runnable() {
			public void run() {
				// the main screen starts again with the file's data when it comes back
				setResult(RESULT_OK, new android.content.Intent().putExtra("imported", true));
				CropStore.migrate(FarmActivity.this);
				showParcels();
			}
		});
		return porter;
	}

	// --- v2.280 (Viorel 01.12, mockup 04): the Parcels page as a list, the map behind its button -------

	private ParcelList plist;
	private UiKit kit;

	UiKit kit() {
		if (kit == null) kit = new UiKit(this, dark);
		return kit;
	}

	/** The Parcels page: the list of parcels. */
	private void home() {
		showParcels();
	}

	/** The page shown again (after the bin): the list, or the map when it is open. */
	private void refreshPage() {
		if (screen.equals("list")) showList();
		else home();
	}

	private void showParcels() {
		f3 = -1;
		if (!"plist".equals(screen)) Log.i(this, "FERMIER", "lista parcelelor (" + Parcels.all(this).size() + ")");
		stopLoc();
		if (farmTools != null) {
			farmTools.stop();
			farmTools = null;
		}
		scr("plist");
		bandOn(false);
		overlay = null;
		newBox = null;
		if (plist == null) plist = new ParcelList(this, kit(), root, new ParcelList.Host() {
			public void back() {
				finish();
			}

			public void open(long id) {
				Log.i(FarmActivity.this, "FERMIER", "din listă: parcela " + id);
				if (Demo3.on(FarmActivity.this)) showFarm3(id, Farm3Page.TODAY);
				else showStats(id);
			}

			public void add() {
				newOpen = true;
				showList();
				centerMe = false;
				locate();
			}

			public void map() {
				Log.i(FarmActivity.this, "FERMIER", "lista parcelelor: harta");
				// v3.028 (Viorel 29.12): the map opens at once on the parcel opened last, as large as it fits, its card closed;
				// none opened (or deleted): at the highest zoom where the phone is (the compass's way), else its last known place, else the town
				entryPrepare();
				showList();
				centerMe = false;
				final List<Parcels.Parcel> firstOnes = Parcels.sorted(FarmActivity.this);
				if (!firstOnes.isEmpty() && listMap != null) {
					listOpen = -1;
					TerrainLayer.set(FarmActivity.this, true);
					terrainRefresh();
					if (entryParcel >= 0) listPick = entryParcel;
					cardStrip();
					if (entryParcel >= 0) focusParcel(entryParcel);
				}
				locate();
			}

			public void bin() {
				showBin();
			}

			public int binCount() {
				return Parcels.bin(FarmActivity.this).size();
			}

			public void porter() {
				FarmActivity.this.porter().backup(kit(), root);
			}

			public void edit(long id) {
				Parcels.Parcel p = Parcels.get(FarmActivity.this, id);
				if (p == null) return;
				editBack = 0;
				showEdit(p);
			}

			public void trash(List<Long> ids) {
				StringBuilder names = new StringBuilder();
				for (long id : ids) {
					Parcels.Parcel p = Parcels.get(FarmActivity.this, id);
					if (p == null) continue;
					names.append(names.length() > 0 ? ", " : "").append(p.name);
					Parcels.trash(FarmActivity.this, id);
				}
				Log.i(FarmActivity.this, "FERMIER", "parcele mutate în coș: " + names);
				toast(Tr.t("Moved to the bin: ", "Mutate în coș: ") + names);
				listLat = Double.NaN;
				home();
			}

			public void harvest(long id) {
				showStats(id);
				crops().harvestAsk(Parcels.get(FarmActivity.this, id), -1);
			}
		}, imp);
		plist.show();
		// v3.031: every time the farmer comes to the Parcels, the companion asks what he wants to do
		if (companion != null && Companion.on(this) && !askedPlist) {
			askedPlist = true;
			ui.post(new Runnable() {
				public void run() {
					if ("plist".equals(screen) && !isFinishing() && !keys) companion.ask(companion.entryHead());
				}
			});
		}
	}

	/** v3.031: the companion has asked on this visit to the Parcels page. */
	private boolean askedPlist;

	/** Parcel ID picked: its main screen (v2.60). */
	private void select(long id) {
		setResult(RESULT_OK, new android.content.Intent().putExtra("select", id));
		finish();
	}

	/** v2.260: the hours' bar of the Parcels map. */
	private MapTools farmTools;

	@Override
	protected void onDestroy() {
		MainActivity.subs = Math.max(0, MainActivity.subs - 1);
		stopLoc();
		if (farmTools != null) farmTools.stop();
		if (companion != null) companion.release();
		super.onDestroy();
	}

	// --- Building blocks ------------------------------------------------------------------

	private int px(float v) {
		return Math.round(v * dp);
	}

	private TextView text(String s, float sp, boolean bold, int color) {
		TextView t = new TextView(this);
		t.setText(s);
		t.setTextSize(sp * TextSize.get(this));
		t.setTypeface(Fonts.of(t.getContext(), bold));
		t.setTextColor(color);
		return t;
	}

	/** v5.00 (Viorel, "Opțiunea 3"): glass cards and pill buttons, a faint edge (no ink outline). */
	private GradientDrawable frame(int fill, float radius) {
		GradientDrawable g = new GradientDrawable();
		g.setColor(fill == btn ? ro.meteoalarm.android.core.Theme.veil(dark, dark ? 0.12f : 0.08f) : fill == card ? ro.meteoalarm.android.core.Theme.veil(dark, dark ? 0.07f : 0.05f) : fill);
		g.setStroke(Math.max(1, px(1)), Glass.edge(dark));
		g.setCornerRadius(px(radius * 1.8f));
		return g;
	}

	private TextView button(String label, View.OnClickListener l) {
		TextView t = text(label, 16, true, ink);
		t.setGravity(Gravity.CENTER);
		t.setPadding(px(12), px(10), px(12), px(10));
		t.setMinHeight(px(48));
		t.setBackground(frame(btn, 10));
		t.setOnClickListener(l);
		return t;
	}

	/** The buttons' labels on one line each, all in the same size, smaller when one does not fit. */
	private void oneLine(final TextView... bs) {
		for (TextView b : bs) b.setSingleLine(true);
		bs[0].post(new Runnable() {
			public void run() {
				float sp = bs[0].getTextSize() / getResources().getDisplayMetrics().scaledDensity;
				for (; sp > 9; sp -= 0.5f) {
					boolean ok = true;
					for (TextView b : bs) {
						Paint p = new Paint(b.getPaint());
						p.setTextSize(sp * getResources().getDisplayMetrics().scaledDensity);
						if (p.measureText(b.getText().toString()) > b.getWidth() - b.getPaddingLeft() - b.getPaddingRight()) ok = false;
					}
					if (ok) break;
				}
				for (TextView b : bs) b.setTextSize(sp);
			}
		});
	}

		private LinearLayout column() {
		LinearLayout l = new LinearLayout(this);
		l.setOrientation(LinearLayout.VERTICAL);
		return l;
	}

	private LinearLayout.LayoutParams wide(int top) {
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp.topMargin = px(top);
		return lp;
	}

	/** The page's title row: a back arrow and TITLE. */
	private LinearLayout header(String title) {
		return header(title, (List<Item>) null);
	}

	/** The page's title row with RIGHT (v3.31: the PDF button) at its right. */
	private LinearLayout header(String title, View right) {
		LinearLayout row = header(title, (List<Item>) null);
		// v3.50 (Viorel): on the parcel's page the back and PDF buttons 20 % smaller.
		View back = row.getChildAt(0);
		back.setLayoutParams(new LinearLayout.LayoutParams(px(42), px(42)));
		if (back instanceof TextView) ((TextView) back).setMinHeight(0);
		if (back instanceof TextView) ((TextView) back).setTextSize(19 * TextSize.get(this));
		if (right instanceof TextView) {
			TextView rt = (TextView) right;
			rt.setTextSize(13 * TextSize.get(this));
			rt.setMinHeight(px(38));
			rt.setPadding(px(10), px(4), px(10), px(4));
		}
		LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(42));
		ml.leftMargin = px(10);
		row.addView(right, ml);
		return row;
	}

	/** The page's title row: a back arrow, TITLE fitted to its room, and the ⋮ menu with ITEMS (v3.11). */
	private LinearLayout header(String title, List<Item> items) {
		LinearLayout row = new LinearLayout(this);
		row.setGravity(Gravity.CENTER_VERTICAL);
		TextView back = button("‹", new View.OnClickListener() {
			public void onClick(View v) {
				onBackPressed();
			}
		});
		back.setTextSize(24);
		back.setPadding(0, 0, 0, px(4));
		row.addView(back, new LinearLayout.LayoutParams(px(52), px(52)));
		TextView t = text(title, 22, true, ink);
		t.setPadding(px(14), 0, 0, 0);
		t.setSingleLine(true);
		t.setEllipsize(android.text.TextUtils.TruncateAt.END);
		row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		fitTitle(t, 22);
		if (items != null && !items.isEmpty()) {
			LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(px(52), px(52));
			ml.leftMargin = px(10);
			row.addView(menuButton(items, px(52)), ml);
		}
		return row;
	}

	/** Two views side by side, of equal width. */
	private LinearLayout pair(View a, View b) {
		LinearLayout row = new LinearLayout(this);
		LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
		la.rightMargin = px(6);
		row.addView(a, la);
		LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
		lb.leftMargin = px(6);
		if (b != null) row.addView(b, lb);
		else row.addView(new View(this), lb);
		return row;
	}

	// --- v3.11 (Viorel 2026-11-09): the ⋮ menu, square boxes with a bubble, tables with lines ---

	/** A command of the ⋮ menu. */
	private static final class Item {
		final String label;
		final Runnable run;

		Item(String label, Runnable run) {
			this.label = label;
			this.run = run;
		}
	}

	/** The overlay shown now (the ⋮ menu or a box's bubble), closed by back or a tap outside. */
	private View overlay;

	private boolean closeOverlay() {
		if (overlay == null) return false;
		root.removeView(overlay);
		overlay = null;
		return true;
	}

	/** The width of the page's content, in pixels. */
	private int contentW() {
		return getResources().getDisplayMetrics().widthPixels - px(32);
	}

	/** The ⋮ button (three dots in a frame, unlike the main screen's ⚙︎): opens ITEMS. */
	private View menuButton(final List<Item> items, int size) {
		View v = new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				pt.setColor(ink);
				float cx = getWidth() / 2f, cy = getHeight() / 2f, r = getWidth() * 0.065f, d = getWidth() * 0.22f;
				for (int k = -1; k <= 1; k++) c.drawCircle(cx, cy + k * d, r, pt);
			}
		};
		// v5.04 (Viorel): over the map it hardly showed: the same solid round button as the map's others.
		v.setBackground(Glass.pill(Glass.alpha(page, 0.86f), Glass.edge(dark), size / 2f, dp));
		v.setElevation(px(3));
		v.setContentDescription(Tr.t("Menu", "Meniu"));
		v.setMinimumWidth(size);
		v.setMinimumHeight(size);
		v.setOnClickListener(new View.OnClickListener() {
			public void onClick(View x) {
				openMenu(items);
			}
		});
		return v;
	}

	/**
	 * The ⋮ menu (v3.30, Viorel): like the main ⚙︎ menu, its commands in rows with thin lines between
	 * them, no buttons; at the top right, as wide as its longest row.
	 */
	private void openMenu(final List<Item> items) {
		openMenu(items, null);
	}

	/** The menu; ANCHOR (v3.31): under that button, at its left (else at the top right). */
	private void openMenu(final List<Item> items, View anchor) {
		closeOverlay();
		Log.i(this, "FERMIER", "meniul ⋮ deschis (" + screen + ")");
		FrameLayout ov = new FrameLayout(this);
		ov.setBackgroundColor(0x66000000);
		ov.setClickable(true);
		ov.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				closeOverlay();
			}
		});
		LinearLayout panel = column();
		panel.setBackground(frame(page, 14));
		panel.setPadding(0, px(6), 0, px(6));
		panel.setElevation(px(8));
		panel.setClickable(true);
		int sw = getResources().getDisplayMetrics().widthPixels;
		Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
		pt.setTextSize(16 * TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity);
		float longest = 0;
		for (Item it : items) longest = Math.max(longest, pt.measureText(it.label));
		int pw = Math.min(sw - px(24), Math.max(px(220), Math.round(longest) + px(40)));
		int line = ro.meteoalarm.android.core.Theme.grid(dark);
		for (int k = 0; k < items.size(); k++) {
			final Item it = items.get(k);
			if (k > 0) {
				View sep = new View(this);
				sep.setBackgroundColor(line);
				LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1)));
				lp.leftMargin = lp.rightMargin = px(10);
				panel.addView(sep, lp);
			}
			TextView t = text(it.label, 16, false, ink);
			t.setGravity(Gravity.CENTER_VERTICAL);
			t.setPadding(px(16), 0, px(16), 0);
			t.setMinHeight(px(46));
			t.setSingleLine(true);
			t.setEllipsize(android.text.TextUtils.TruncateAt.END);
			t.setBackgroundResource(android.R.drawable.list_selector_background);
			t.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					closeOverlay();
					it.run.run();
				}
			});
			panel.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		ScrollView sv = new ScrollView(this);
		sv.addView(panel);
		FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(pw, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
		pl.setMargins(0, px(70), px(12), px(12));
		if (anchor != null) {
			int[] at = new int[2], ra = new int[2];
			anchor.getLocationInWindow(at);
			root.getLocationInWindow(ra);
			int x = at[0] - ra[0], y = at[1] - ra[1] + anchor.getHeight() + px(4);
			int need = items.size() * px(47) + px(14), sh = root.getHeight();
			if (sh > 0 && y + need > sh - px(12)) y = Math.max(px(12), sh - px(12) - need);
			pl = new FrameLayout.LayoutParams(pw, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
			pl.setMargins(Math.max(px(8), Math.min(x, sw - pw - px(8))), y, 0, px(12));
		}
		ov.addView(sv, pl);
		overlay = ov;
		root.addView(ov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
	}

	/** T's text at the biggest size (MAX sp down to MIN) that fits LINES lines of WIDTH pixels. */
	private void fitLines(TextView t, int width, float max, float min, int lines) {
		Paint pt = new Paint(t.getPaint());
		float scale = TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity;
		String s = t.getText().toString();
		float sp = max;
		for (; sp > min; sp -= 0.5f) {
			pt.setTextSize(sp * scale);
			if (lineCount(pt, s, width) <= lines) break;
		}
		t.setTextSize(Math.max(min, sp) * TextSize.get(this));
		t.setMaxLines(lines);
		t.setEllipsize(android.text.TextUtils.TruncateAt.END);
	}

	/** How many lines S takes at PT within WIDTH pixels, broken at spaces. */
	private static int lineCount(Paint pt, String s, int width) {
		int n = 1;
		float cur = 0, space = pt.measureText(" ");
		for (String w : s.split(" ")) {
			float ww = pt.measureText(w);
			if (ww > width) return 99;
			if (cur > 0 && cur + space + ww > width) {
				n++;
				cur = ww;
			} else cur += (cur > 0 ? space : 0) + ww;
		}
		return n;
	}

	/** The gap between the boxes, in pixels. */
	private int gap() {
		return px(8);
	}

	/** A box of the parcel's page: its short title, the whole one for the bubble, value, line. */
	private static final class BoxSpec {
		final String title, full, value, sub;
		final boolean sum;

		BoxSpec(String title, String full, String value, String sub, boolean sum) {
			this.title = title;
			this.full = full;
			this.value = value;
			this.sub = sub;
			this.sum = sum;
		}
	}

	/**
	 * A square box drawn whole (v3.31, Viorel): the top third its short title in bold, on one or two
	 * lines; the lower two thirds its value, filling up to 90% of them. A tap shows the details.
	 */
	private final class BoxView extends View {
		final BoxSpec b;
		String[] lines = new String[0];
		float tSize, vSize;
		final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG), vp = new Paint(Paint.ANTI_ALIAS_FLAG), fp = new Paint(Paint.ANTI_ALIAS_FLAG);

		BoxView(final BoxSpec b) {
			super(FarmActivity.this);
			this.b = b;
			tp.setTypeface(Fonts.bold());
			vp.setTypeface(Fonts.bold());
			tp.setTextAlign(Paint.Align.CENTER);
			vp.setTextAlign(Paint.Align.CENTER);
			setContentDescription(b.full + " " + b.value);
			setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					bubble(b.full, b.value, b.sub);
				}
			});
		}

		@Override
		protected void onDraw(Canvas c) {
			float w = getWidth(), h = getHeight(), st = dp, r = dp * 20, band = h / 3f;
			android.graphics.RectF all = new android.graphics.RectF(st / 2, st / 2, w - st / 2, h - st / 2);
			// v5.00 (Viorel): a glass card, the title a grey label (the summary's tinted with the accent).
			fp.setStyle(Paint.Style.FILL);
			fp.setColor(b.sum ? Glass.alpha(accent, dark ? 0.18f : 0.12f) : ro.meteoalarm.android.core.Theme.veil(dark, dark ? 0.07f : 0.05f));
			c.drawRoundRect(all, r, r, fp);
			fp.setStyle(Paint.Style.STROKE);
			fp.setStrokeWidth(st);
			fp.setColor(b.sum ? Glass.alpha(accent, 0.6f) : Glass.edge(dark));
			c.drawRoundRect(all, r, r, fp);
			tp.setTextSize(tSize);
			tp.setColor(b.sum ? accent : dim);
			Paint.FontMetrics fm = tp.getFontMetrics();
			float lh = (fm.descent - fm.ascent) * 0.92f, top = (band - lh * lines.length) / 2f;
			for (int k = 0; k < lines.length; k++) c.drawText(lines[k], w / 2f, top + k * lh - fm.ascent * 0.96f, tp);
			vp.setTextSize(vSize);
			vp.setColor(ink);
			android.graphics.Rect bd = new android.graphics.Rect();
			String v = b.value;
			vp.getTextBounds(v, 0, v.length(), bd);
			c.drawText(v, w / 2f, band + (h - band) / 2f - bd.exactCenterY(), vp);
		}
	}

	/** The band colour of the boxes. */
	private int band() {
		return band;
	}

	/**
	 * The biggest bold size (pixels) at which TITLE fits the top third of a box of BW pixels, on one
	 * line or broken in two at the best space: { size, the space's word index (0: one line) }.
	 */
	private float[] titleFit(String title, int bw) {
		Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
		pt.setTypeface(Fonts.bold());
		pt.setTextSize(100);
		Paint.FontMetrics fm = pt.getFontMetrics();
		float lh = (fm.descent - fm.ascent) * 0.92f;
		float wl = bw - px(10), hl = bw / 3f - px(6);
		String[] w = title.split(" ");
		float best = 0, at = 0;
		for (int k = 0; k < w.length; k++) {
			String l1 = k == 0 ? title : join(w, 0, k), l2 = k == 0 ? "" : join(w, k, w.length);
			float mw = Math.max(pt.measureText(l1), pt.measureText(l2));
			int n = k == 0 ? 1 : 2;
			float size = Math.min(wl / mw, hl / (lh * n)) * 100;
			if (size > best) {
				best = size;
				at = k;
			}
		}
		return new float[] { best, at };
	}

	private static String join(String[] w, int a, int b) {
		StringBuilder s = new StringBuilder();
		for (int k = a; k < b; k++) s.append(k > a ? " " : "").append(w[k]);
		return s.toString();
	}

	/** The biggest bold size (pixels) at which VALUE fills at most 90% of a box's lower two thirds. */
	private float valueFit(String value, int bw) {
		Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
		pt.setTypeface(Fonts.bold());
		pt.setTextSize(100);
		android.graphics.Rect bd = new android.graphics.Rect();
		pt.getTextBounds(value, 0, value.length(), bd);
		float vw = Math.max(1, pt.measureText(value)), vh = Math.max(1, bd.height());
		return Math.min(0.9f * (bw - px(10)) / vw, 0.9f * (bw * 2 / 3f) / vh) * 100;
	}

	/**
	 * v3.31 (Viorel): the boxes in one row that slides sideways, all square and of one size, as the
	 * town's; the titles differ by 1 point at most, the values by 1.5; when the titles would be too
	 * small the boxes grow (up to 40%).
	 */
	private View boxRow(List<BoxSpec> specs) {
		float sp = TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity;
		int g = gap();
		int bw = !land() && !TextSize.tablet(this) ? Math.round((contentW() - 2 * g) / 3.3f) : Math.round(phoneBoxRow() * 1.2f);
		int base = bw;
		float[][] tf = new float[specs.size()][];
		float T = 0;
		for (int pass = 0; pass < 9; pass++) {
			T = Float.MAX_VALUE;
			for (int k = 0; k < specs.size(); k++) {
				tf[k] = titleFit(specs.get(k).title.toUpperCase(), bw);
				T = Math.min(T, tf[k][0]);
			}
			if (T >= 12 * sp || bw >= base * 1.4f) break;
			bw = Math.round(bw * 1.05f);
		}
		float V = Float.MAX_VALUE;
		float[] vf = new float[specs.size()];
		for (int k = 0; k < specs.size(); k++) {
			vf[k] = valueFit(specs.get(k).value, bw);
			V = Math.min(V, vf[k]);
		}
		LinearLayout row = new LinearLayout(this);
		row.setGravity(Gravity.CENTER_HORIZONTAL);
		for (int k = 0; k < specs.size(); k++) {
			BoxSpec b = specs.get(k);
			BoxView v = new BoxView(b);
			String t = b.title.toUpperCase();
			int at = Math.round(tf[k][1]);
			if (at == 0) v.lines = new String[] { t };
			else {
				String[] w = t.split(" ");
				v.lines = new String[] { join(w, 0, at), join(w, at, w.length) };
			}
			v.tSize = Math.min(tf[k][0], T + sp);
			v.vSize = Math.min(vf[k], V + 1.5f * sp);
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(bw, bw);
			if (k > 0) lp.leftMargin = g;
			row.addView(v, lp);
		}
		android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
		hs.setHorizontalScrollBarEnabled(false);
		hs.setFillViewport(true);
		hs.addView(row, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, bw));
		return hs;
	}

	/** A box's size on a phone held upright (3.3 in view, as the town's boxes). */
	private int phoneBoxRow() {
		int sdp = getResources().getConfiguration().smallestScreenWidthDp;
		if (TextSize.tablet(this) || sdp <= 0) sdp = 412;
		return Math.round((sdp - 32 - 2 * 8) * dp / 3.3f);
	}

	/** A number keeps its unit on the same line (v3.20): the space after a digit does not break. */
	static String nb(String s) {
		return s == null ? null : s.replaceAll("(\\d) (?=\\S)", "$1 ");
	}

	/**
	 * A box's bubble: its title, value and line, in the middle of the screen. v3.30 (Viorel): the
	 * title 19, the rest 18 (texts differ by one point at most).
	 */
	private void bubble(String title, String value, String sub) {
		String period = null;
		int cut = sub == null ? -1 : sub.indexOf('\u0001');
		if (cut >= 0) {
			period = sub.substring(cut + 1);
			sub = sub.substring(0, cut);
		}
		closeOverlay();
		Log.i(this, "FERMIER", "casetă: " + title);
		FrameLayout ov = new FrameLayout(this);
		ov.setBackgroundColor(Glass.scrim(dark) | 0x30000000);
		ov.setClickable(true);
		ov.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				closeOverlay();
			}
		});
		LinearLayout c = column();
		c.setBackground(Glass.panelBg(dark, px(26), dp));
		((GradientDrawable) c.getBackground()).setColor(Glass.alpha(ro.meteoalarm.android.core.Theme.page(dark), 0.96f));
		c.setPadding(px(2), px(2), px(2), px(period != null ? 6 : 16));
		c.setElevation(px(8));
		// v5.00: the title in the window (no band).
		TextView h = text(title, 20, true, ink);
		h.setGravity(Gravity.CENTER);
		h.setPadding(px(14), px(16), px(14), px(4));
		c.addView(h, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		int bw = Math.min(getResources().getDisplayMetrics().widthPixels - px(48), px(460));
		// v3.50 (Viorel): under the title, the place the bubble is about.
		Parcels.Parcel pl = curId != 0 ? Parcels.get(this, curId) : null;
		if (pl != null) {
			TextView where = text(pl.name, 16, false, dim);
			where.setGravity(Gravity.CENTER);
			where.setPadding(px(12), px(6), px(12), 0);
			fitLines(where, bw - px(28), 16, 11, 1);
			c.addView(where, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		TextView v = text(nb(value), 18, true, ink);
		v.setGravity(Gravity.CENTER);
		v.setPadding(px(14), px(12), px(14), 0);
		fitLines(v, bw - px(32), 18, 12, 1);
		c.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		if (sub != null && sub.length() > 0) {
			TextView s = text(nb(sub), 18, false, ink);
			s.setGravity(Gravity.CENTER);
			s.setPadding(px(16), px(6), px(16), 0);
			c.addView(s, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		if (period != null) {
			// At least 3 points smaller, one line (smaller still when it does not fit), near the bottom edge.
			TextView pe = text(nb(period), 15.5f, false, dim); // v3.52: 0.5 under the place (16)
			pe.setGravity(Gravity.CENTER);
			pe.setPadding(px(12), px(14), px(12), 0);
			fitLines(pe, bw - px(28), 15.5f, 9, 1);
			c.addView(pe, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(bw, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
		ov.addView(c, cl);
		overlay = ov;
		root.addView(ov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
	}

	/** The natural width (pixels) of the table's columns at SP, each with its padding. */
	private int[] colWidths(String[] head, List<String[]> rows, float sp) {
		Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
		float scale = TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity;
		int nc = head.length;
		int[] cw = new int[nc];
		for (int k = 0; k < nc; k++) {
			pt.setTypeface(Fonts.bold());
			pt.setTextSize(sp * scale);
			cw[k] = Math.round(pt.measureText(head[k]));
			pt.setTypeface(Fonts.reg());
			for (String[] r : rows) cw[k] = Math.max(cw[k], Math.round(pt.measureText(r[k])));
			cw[k] += 2 * px(sp * 0.6f) + px(2);
		}
		return cw;
	}

	private static int sum(int[] v) {
		int t = 0;
		for (int x : v) t += x;
		return t;
	}

	/** The table text's size (sp): 15 on a phone (v3.30 font rule), at most 20% more elsewhere. */
	private float tableSp() {
		return land() || TextSize.tablet(this) ? 18 : 15;
	}

	/**
	 * A table with lines between its rows and columns (v3.11, Viorel): HEAD on a band, then ROWS;
	 * RIGHT[k] aligns column k to the right; AVAIL pixels wide. v3.30: FIT shrinks the text until
	 * every column fits AVAIL (a tablet, a phone in landscape); else a wider table slides sideways.
	 * A narrower one is stretched to AVAIL.
	 */
	private View table(String[] head, List<String[]> rows, boolean[] right, int avail, boolean fit) {
		float sp = tableSp();
		avail -= 2 * Math.max(1, px(1));
		int[] cw = colWidths(head, rows, sp);
		while (fit && sum(cw) > avail && sp > 9) {
			sp -= 0.5f;
			cw = colWidths(head, rows, sp);
		}
		int nc = head.length, padX = px(sp * 0.6f);
		int total = sum(cw);
		if (total < avail) {
			int extra = (avail - total) / nc;
			for (int k = 0; k < nc; k++) cw[k] += extra;
		}
		int line = ro.meteoalarm.android.core.Theme.grid(dark), thin = Math.max(1, px(1));
		LinearLayout t = column();
		GradientDrawable outer = new GradientDrawable();
		outer.setStroke(thin, Glass.edge(dark));
		outer.setColor(ro.meteoalarm.android.core.Theme.veil(dark, dark ? 0.05f : 0.03f));
		t.setBackground(outer);
		t.setPadding(thin, thin, thin, thin);
		for (int r = -1; r < rows.size(); r++) {
			String[] v = r < 0 ? head : rows.get(r);
			LinearLayout row = new LinearLayout(this);
			if (r < 0) row.setBackgroundColor(ro.meteoalarm.android.core.Theme.veil(dark, dark ? 0.10f : 0.07f));
			for (int k = 0; k < nc; k++) {
				TextView c = text(v[k], sp, r < 0, ink);
				c.setSingleLine(true);
				c.setPadding(padX, px(sp * 0.42f), padX, px(sp * 0.42f));
				c.setGravity((right[k] ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL);
				row.addView(c, new LinearLayout.LayoutParams(cw[k] - (k < nc - 1 ? thin : 0), ViewGroup.LayoutParams.WRAP_CONTENT));
				if (k < nc - 1) {
					View vl = new View(this);
					vl.setBackgroundColor(line);
					row.addView(vl, new LinearLayout.LayoutParams(thin, ViewGroup.LayoutParams.MATCH_PARENT));
				}
			}
			t.addView(row);
			if (r < rows.size() - 1) {
				View hl = new View(this);
				hl.setBackgroundColor(line);
				t.addView(hl, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, thin));
			}
		}
		if (fit) return t;
		android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
		hs.setHorizontalScrollBarEnabled(true);
		hs.setFillViewport(false);
		hs.addView(t);
		return hs;
	}

	/** T's one line shrunk (down to 14 sp) until it fits the room it gets; then cut with "…". */
	private void fitTitle(final TextView t, final float max) {
		t.post(new Runnable() {
			public void run() {
				int w = t.getWidth() - t.getPaddingLeft() - t.getPaddingRight();
				if (w <= 0) return;
				float sp = max;
				Paint pt = new Paint(t.getPaint());
				float scale = TextSize.get(FarmActivity.this) * getResources().getDisplayMetrics().scaledDensity;
				String s = t.getText().toString();
				while (sp > 14) {
					pt.setTextSize(sp * scale);
					if (pt.measureText(s) <= w) break;
					sp -= 0.5f;
				}
				t.setTextSize(sp * TextSize.get(FarmActivity.this));
			}
		});
	}

	/** A scrolled page: SET filled by the caller. */
	private LinearLayout pageOf(String title) {
		return pageOf(title, null);
	}

	private LinearLayout pageOf(String title, List<Item> items) {
		root.removeAllViews();
		overlay = null;
		ScrollView sv = new ScrollView(this);
		sv.setFillViewport(true);
		LinearLayout col = column();
		col.setPadding(px(16), px(14), px(16), px(24));
		col.addView(header(title, items));
		sv.addView(col);
		root.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		return col;
	}

	void toast(String s) {
		Toast.makeText(this, s, Toast.LENGTH_LONG).show();
	}

	private AlertDialog.Builder dialog() {
		return new AlertDialog.Builder(this, dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
	}

	// --- Units ------------------------------------------------------------------------------

	private String deg(double c) {
		return Double.isNaN(c) ? "–" : Math.round(imp ? c * 9 / 5 + 32 : c) + "°";
	}

	private String kmh(double v) {
		return Double.isNaN(v) ? "–" : imp ? Math.round(v * 0.621371) + " mph" : Math.round(v) + " km/h";
	}

	private String mm(double v) {
		if (Double.isNaN(v)) return "–";
		return imp ? String.format(Locale.US, "%.2f in", v / 25.4).replace('.', Tr.dot()) : String.format(Locale.US, "%.1f mm", v).replace('.', Tr.dot());
	}

	private static String pct(double v) {
		return Double.isNaN(v) ? "–" : Math.round(v) + "%";
	}

	private static String dir8(double d) {
		return Double.isNaN(d) ? "–" : Tr.dirs8()[Farm.sector(d)];
	}

	private String soil(double m) {
		if (Double.isNaN(m)) return "–";
		return Math.round(m * 100) + "%";
	}

	private String soilWord(double m) {
		String[] words = { Tr.t("dry", "uscat"), Tr.t("moderate", "potrivit"), Tr.t("moist", "umed"), Tr.t("very wet", "foarte umed") };
		int lv = Farm.soilLevel(m);
		return lv < 0 ? "" : words[lv];
	}

	private String coords(double lat, double lon) {
		return String.format(Locale.US, "%.5f, %.5f", lat, lon);
	}

	/** "07.11.2026" (or "11/7/2026" in imperial) of a date "2026-11-07". */
	private String dateText(String iso) {
		if (iso == null || iso.length() < 10) return "";
		String y = iso.substring(0, 4), m = iso.substring(5, 7), d = iso.substring(8, 10);
		return imp ? Integer.parseInt(m) + "/" + Integer.parseInt(d) + "/" + y : d + "." + m + "." + y;
	}

	private String time(long ms) {
		Calendar c = Calendar.getInstance();
		c.setTimeInMillis(ms);
		return Texts.clock(String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)), clk12);
	}

	// --- The list -----------------------------------------------------------------------------

	private boolean land() {
		return getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
	}

	@Override
	public void onConfigurationChanged(android.content.res.Configuration c) {
		super.onConfigurationChanged(c);
		orient = Log.turned(this, orient, c.orientation, "fermier: " + screen);
		// v2.353: the help starts again at its step once the turned page is laid out
		int k = -1;
		if (tour != null && tour.active()) {
			k = tour.step();
			tour.drop();
			helpBack();
		} else if (stats != null) k = stats.dropTour();
		if (companion != null) companion.turning(); // v3.032: the page beside the robot's phone takes the new screen's half
		// The list and the edit list change their layout with the phone's position (v2.80).
		if (screen.equals("list")) {
			showList();
			// v3.028: the parcel on the map stays centred in the free room of the turned screen
			long rf = listOpen >= 0 ? listOpen : lastFocus;
			if (rf >= 0 && listMap != null && Parcels.get(this, rf) != null) focusParcel(rf);
		} else if (screen.equals("plist") && plist != null) plist.show(); // v2.290: the Parcels page changes its columns
		else if (screen.equals("edit")) showEditList();
		// v3.11: the square boxes and the tables take the new width.
		else if (screen.equals("parcel")) showParcel(curId);
		else if (screen.equals("stats")) showStats(curId);
		else if (screen.equals("farm3") && farm3 != null) farm3.refresh();
		else if (screen.equals("pedit") && editor != null) editor.show(root, editor.p);
		else if (screen.equals("plot") && plot != null) plot.show();
		else if (screen.equals("map") && map != null && mapNameIn != null)
			showMap(mapId, mapNameIn.getText().toString(), map.lat(), map.lon(), map.zoom(), mapBack);
		if (coords != null) coords.attach(root);
		if (split != null) split.attach(root);
		UiKit.turnAll(root); // v2.348: a window left open takes the turned screen's size
		if (k >= 0) {
			final int at = k;
			final String on = screen;
			ui.postDelayed(new Runnable() {
				public void run() {
					if (!isFinishing() && screen.equals(on)) help(at);
				}
			}, 120);
		}
	}

	/** The screen's position, for the log. */
	private int orient;

	/** The name box of the map page (kept when the phone turns, v2.91). */
	private EditText mapNameIn;

	/** Views in rows of two in landscape (v2.80, Viorel), one under the other in portrait. */
	private void addGrid(LinearLayout col, List<View> views, int top, int gap) {
		if (!land()) {
			for (int k = 0; k < views.size(); k++) col.addView(views.get(k), wide(k == 0 ? top : gap));
			return;
		}
		for (int k = 0; k < views.size(); k += 2) col.addView(pair(views.get(k), k + 1 < views.size() ? views.get(k + 1) : null), wide(k == 0 ? top : gap));
	}

	/** The inner width of a parcel's card, in pixels: half the page in landscape. */
	private int cardInner() {
		if (screen.equals("list") && cardW > 0) return cardW;
		int w = getResources().getDisplayMetrics().widthPixels - px(32);
		if (land()) w = (w - px(12)) / 2;
		return w - px(28);
	}

	/** The biggest text size (sp, 11 to 16; v3.30 font rule) at which every line of LINES fits WIDTH pixels. */
	private float fitSp(int width, String... lines) {
		Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
		pt.setTypeface(Fonts.reg());
		float scale = TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity;
		for (float sp = 16; sp > 11; sp -= 0.5f) {
			pt.setTextSize(sp * scale);
			boolean ok = true;
			for (String l : lines) if (pt.measureText(l) > width) ok = false;
			if (ok) return sp;
		}
		return 11;
	}

	/** A small framed pencil (v2.80): drawn, so it looks the same on every phone. */
	private View pencil(final Parcels.Parcel p) {
		View v = new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float s = Math.min(getWidth(), getHeight()), m = s * 0.24f;
				pt.setColor(ink);
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(dp * 1.5f);
				c.drawRoundRect(new android.graphics.RectF(dp, dp, s - dp, s - dp), dp * 8, dp * 8, pt);
				pt.setStyle(Paint.Style.FILL);
				android.graphics.Path path = new android.graphics.Path();
				float w = s * 0.09f, x0 = m, y0 = s - m, x1 = s - m, y1 = m;
				float tx = x0 + (x1 - x0) * 0.2f, ty = y0 + (y1 - y0) * 0.2f;
				float nx = w * 0.7071f, ny = w * 0.7071f;
				path.moveTo(x0, y0);
				path.lineTo(tx - nx, ty - ny);
				path.lineTo(x1 - nx, y1 - ny);
				path.lineTo(x1 + nx, y1 + ny);
				path.lineTo(tx + nx, ty + ny);
				path.close();
				c.drawPath(path, pt);
			}
		};
		v.setContentDescription(Tr.t("Edit", "Editare"));
		v.setOnClickListener(new View.OnClickListener() {
			public void onClick(View x) {
				edit(p);
			}
		});
		return v;
	}

	/** Parcel P's name and position, on the map page (v2.80: "Edit"); back goes to the list. */
	private void edit(Parcels.Parcel p) {
		Log.i(this, "FERMIER", "editare parcelă: " + p.name);
		editBack = screen.equals("stats") ? 1 : 0;
		editor = null;
		// v3.012 (Viorel 27.12, Fermier 3.0): the pencil opens the parcel straight on the map.
		if (Demo3.on(this) && p.corners != null && p.corners.length >= 6) showPlot(p, PlotPage.OUTLINE);
		else showEdit(p);
	}

	// --- v3.012: the outline and the split on one map (Fermier 3.0), the Terrain layer, the scale ----

	private PlotPage plot;
	/** The form opened from the plot page ("Name and crop"): back returns there. */
	private boolean plotBehind;

	private void showPlot(Parcels.Parcel p, int mode) {
		if (p == null) {
			home();
			return;
		}
		scr("plot");
		bandOn(false);
		curId = p.id;
		overlay = null;
		if (farmTools != null) {
			farmTools.stop();
			farmTools = null;
		}
		newReset();
		plotBehind = false;
		plot = new PlotPage(this, kit(), root, p, mode);
		Log.i(this, "FERMIER", "parcela pe hartă: " + p.name);
		Log3.i(this, "CONTUR", p.name + ": deschis");
		plot.show();
		TerrainLayer.sync(this, java.util.Collections.singletonList(p), terrainCame);
	}

	void plotMap(MapView m) {
		map = m;
		m.setImperial(imp);
		if (!Double.isNaN(meLa)) m.setMe(meLa, meLo);
	}

	void gpsOnMap() {
		centerMe = true;
		locate();
	}

	void plotFloats(FrameLayout box, MapView m, boolean tab, int below) {
		int keep = topIn;
		topIn = below;
		leftFloats(box, m, tab);
		topIn = keep;
	}

	/** "Name and crop": the form with the outline and the split as they stand; its Save keeps all. */
	void plotForm() {
		Parcels.Parcel q = plot.working();
		ro.meteoalarm.android.core.Crops.State st = plot.st.copy();
		editor = null;
		plotBehind = true;
		showEdit(q);
		if (editor != null) {
			editor.st = st;
			editor.show(root, q);
		}
	}

	void plotDone(long id) {
		plot = null;
		plotBehind = false;
		listLat = Double.NaN;
		TerrainLayer.sync(this, Parcels.all(this), terrainCame);
		if (editBack == 2) finish();
		else if (editBack == 3) showFarm3(id, Math.max(0, f3));
		else if (editBack == 1) showStats(id);
		else home();
	}

	void parcelMoved(Parcels.Parcel q) {
		Fetcher.prefs(this).edit().putLong("pf_" + q.id, 0).putLong("pmf_" + q.id, 0).apply();
		fetchNow(q);
	}

	/** A parcel's relief was downloaded: the map on the screen takes it. */
	private final Runnable terrainCame = new Runnable() {
		public void run() {
			if (!isFinishing()) terrainRefresh();
		}
	};

	private void terrainRefresh() {
		if ("plot".equals(screen) && plot != null) plot.terrain();
		else if ("list".equals(screen) && listMap != null) {
			listMap.setTerrain(TerrainLayer.on(this) ? TerrainLayer.items(this, Parcels.all(this)) : null);
			listScalePlace();
		}
	}

	/** The warning on the map was tapped: what the relief says about the lower place. */
	void terrainDetails(final TerrainLayer.Item it) {
		final UiKit k = kit();
		final UiKit.Sheet sh = k.new Sheet(root, "mountain", Tr.t("Lower place", "Loc jos"));
		sh.compact = true;
		LinearLayout c = k.col();
		c.addView(k.text(it.name, 15, k.dim, true));
		double area = it.zones.isEmpty() ? 0 : it.zones.get(0)[2];
		c.addView(k.text(Tr.t("about %s ha", "circa %s ha").replace("%s", String.format(java.util.Locale.ROOT, "%.1f", area).replace('.', ',')) + " · "
				+ Tr.t("slope %s", "pantă %s").replace("%s", it.t.slopeText().split(" · ")[0]) + " · " + Tr.t("falls towards: %s", "coboară spre: %s").replace("%s", it.t.aspectText()), 16, k.ink, true), k.lp(-1, -2, 8));
		c.addView(TextSize.fixed(k.text(Tr.t("Water may stand here. Estimated from the relief (about %s m a point), so small hollows do not show.", "Aici poate bălti apa. Estimat din relief (circa %s m pe punct), deci denivelările mici nu se văd.").replace("%s", "" + Math.round(it.t.cellM)), 14, k.dim, false), 13), k.lp(-1, -2, 8));
		if (Demo3.on(this)) {
			UiKit.Wrap w = new UiKit.Wrap(this, k.px(8));
			String[] say = { Tr.t("Water stands here", "Băltește aici"), Tr.t("No water stands", "Nu băltește") };
			final int[] value = { 2, 0 };
			for (int i = 0; i < 2; i++) {
				final int v = value[i];
				android.widget.TextView b = k.button(say[i], false);
				b.setMinHeight(k.px(44));
				b.setPadding(k.px(18), 0, k.px(18), 0);
				b.setOnClickListener(new View.OnClickListener() {
					public void onClick(View x) {
						ParcelData3.water(FarmActivity.this, it.id, v);
						sh.close();
						toast(Tr.t("Saved in the parcel's data", "Salvat în datele parcelei"));
					}
				});
				w.addView(b);
			}
			c.addView(Tour.mark(w, "lj_choice"), k.lp(-1, -2, 10));
		}
		sh.tour(WinTours.lowPlace());
		sh.show(c);
		Log3.i(this, "TEREN", it.name + ": atinsă avertizarea de pe hartă");
	}

	/** v3.013 (Viorel 27.12): the Parcels map's scale at the top right, the Terrain legend under it, "Coordinates" above the cards. */
	private ScaleBar listScale;
	private TerrainLegend listLegend;
	/** v3.028 (Viorel 29.12): the parcel opened last, kept for the map's entry; the one the map is centred on now. */
	private static final String LAST_PARCEL = "farm_last_parcel";
	private long lastFocus = -1;

	/** v3.028.01: the parcel the map opens on next time. */
	private void rememberParcel(long id) {
		Fetcher.prefs(this).edit().putLong(LAST_PARCEL, id).apply();
	}

	/** v3.028.01: true while the tutorial opens a card for its step (that card is not remembered). */
	private boolean tourOpening;

	/** The card the tutorial opens for its step; the parcel is not kept as the last opened. */
	private void tourOpen(long id) {
		tourOpening = true;
		try {
			openCard(id);
		} finally {
			tourOpening = false;
		}
	}

	/** v3.021: the parcel whose card is open on the map, and the last one chosen (-1: none). */
	private long listOpen = -1, listPick = -1;
	/** v3.021: the Terrain legend unfolded (it starts as the coloured line only). */
	private boolean legendOpen;
	/** v3.021: the cards' row or column, its box and its height when a card is open. */
	private int stripSide, stripUp;
	/** The parcel "On the map" in the Statistics asked for. */
	private long focusAfter = -1;

	/** The top of the scale: under the map's top buttons. */
	private int scaleTop() {
		return topIn + px(12) + px(TextSize.tablet(this) ? 46 : 42) + px(22);
	}

	private void listScalePlace() {
		if (listScale == null || listMap == null) return;
		int mg = px(12), side = land() && cardsView != null && !Parcels.all(this).isEmpty() ? listSide + px(4) : 0;
		FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) listScale.getLayoutParams();
		l.topMargin = scaleTop();
		l.rightMargin = side + mg;
		listScale.setLayoutParams(l);
		if (listLegend != null) {
			FrameLayout.LayoutParams g = (FrameLayout.LayoutParams) listLegend.getLayoutParams();
			g.gravity = Gravity.TOP | Gravity.RIGHT;
			g.topMargin = scaleTop() + listScale.barHeight() + px(6);
			g.rightMargin = side + mg;
			g.width = legendOpen ? Math.min(px(236), getResources().getDisplayMetrics().widthPixels - px(90)) : px(150);
			listLegend.setLayoutParams(g);
			listLegend.setOpen(legendOpen);
			listLegend.values(listMap.terrainShown());
			listLegend.setVisibility(listMap.terrainOn() && newBox == null ? View.VISIBLE : View.GONE);
		}
	}

	private void openLegend(boolean on) {
		if (legendOpen == on) return;
		legendOpen = on;
		listScalePlace();
	}

	/** The map on parcel ID, in the room the scale, the legend and the cards leave. */
	/** v3.028: how the map was entered: 1 on a parcel, 2 on the phone's place, 0 not from the Parcels page. */
	private int entryMode;
	private boolean entryOnce;
	private long entryParcel = -1;
	private double entryLa = Double.NaN, entryLo = Double.NaN;

	private void entryPrepare() {
		entryMode = 0;
		entryParcel = -1;
		entryLa = entryLo = Double.NaN;
		entryOnce = true;
		List<Parcels.Parcel> all = Parcels.sorted(this);
		if (all.isEmpty()) return;
		long last = Fetcher.prefs(this).getLong(LAST_PARCEL, -1);
		if (all.size() == 1) last = all.get(0).id; // the only parcel is always the one on the screen
		if (last >= 0 && Parcels.get(this, last) != null) {
			entryMode = 1;
			entryParcel = last;
			return;
		}
		entryMode = 2;
		lastFocus = -1;
		Location b = Locator.lastKnown(this);
		if (b != null) {
			entryLa = b.getLatitude();
			entryLo = b.getLongitude();
		} else {
			Cities.City c = Cities.City.fromKey(Fetcher.prefs(this).getString("city", ""));
			entryLa = c != null ? c.lat : 44.2058;
			entryLo = c != null ? c.lon : 27.3306;
		}
	}

	private void focusParcel(long id) {
		MapView m = listMap;
		if (m == null) return;
		boolean ground = m.terrainOn();
		float top = scaleTop() + (land() || listScale == null ? 0 : listScale.barHeight() + (ground ? px(34) : 0)) - px(40);
		// Never so little room that the map zooms far out: then the parcel may reach under the legend.
		m.extraRight = land() ? px(40) : 0;
		m.extraBottom = land() ? 0 : px(30); // v3.028: sideways the row of names is already in the map's bottom room
		m.bubbleRoom = land() ? 30 : 110;
		m.bubbleShift = land() ? -5 : 35; // as in v3.028 (the name under the top buttons: not confirmed, would shrink the parcel)
		if (land()) top += px(16); // the pin's name stays under the top buttons
		lastFocus = id;
		// v3.027 (Viorel 29.12): sideways, with a card open at one edge the parcel is centred in the free room at the other side
		float left = 0;
		if (land() && listOpen >= 0 && Parcels.all(this).size() > 1) {
			int room = stripSide + px(12) + px(8);
			if (cardLeft) left = room + px(46);
			else m.extraRight = room + px(HelpButton.ROOM);
		}
		if (!land() && m.getHeight() > 0) top = Math.min(top, m.getHeight() - listCards - m.extraBottom - px(110) - px(100));
		m.focusIn(id, left, top);
		if (listLegend != null) listLegend.values(m.terrainShown());
	}

	/** v3.021: parcel ID's card opened (the others stay names), the map on it. */
	/** v3.027 (Viorel 29.12): sideways the open card stands at the edge nearest to where it was touched (true: left). */
	private boolean cardLeft;

	/** The x of the view's middle in the screen, by its parents (the row's scroll counted). */
	private float centreX(View v) {
		float x = v.getWidth() / 2f;
		View c = v;
		while (c != null && c != root) {
			x += c.getLeft() - (c.getParent() instanceof View ? ((View) c.getParent()).getScrollX() : 0);
			c = c.getParent() instanceof View ? (View) c.getParent() : null;
		}
		return x;
	}

	/** v3.028: where the last finger came down (the screen's x), read before any view, so it is right on every phone. */
	private float lastTouchX = -1;

	@Override
	public boolean dispatchTouchEvent(android.view.MotionEvent e) {
		if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) lastTouchX = e.getRawX();
		return super.dispatchTouchEvent(e);
	}

	private void openCard(long id, float touchX) {
		int w = getResources().getDisplayMetrics().widthPixels;
		if (lastTouchX >= 0) touchX = lastTouchX;
		lastTouchX = -1;
		if (touchX >= 0 && land()) cardLeft = touchX < w / 2f;
		openCard(id);
	}

	private void openCard(long id) {
		listOpen = listPick = id;
		if (!tourOpening) rememberParcel(id); // v3.028: the map opens on it next time (not for a card the tutorial opens)
		lastFocus = id;
		legendOpen = false;
		cardStrip();
		listScalePlace();
		focusParcel(id);
	}

	/** v3.021: a touch beside the cards: the open card and the legend fold back. */
	private void closeCards() {
		openLegend(false);
		if (listOpen < 0) return;
		listOpen = -1;
		cardStrip();
		listScalePlace();
	}

	/** "Coordinates" in the open card: the corners of that parcel. */
	private void coordsAsked(Parcels.Parcel p) {
		Log.i(this, "FERMIER", "coordonatele parcelei " + p.name);
		openCoords(parcelCoords(p));
	}

	/** v3.021: the window of the coordinates, over the screen (null: none). */
	CoordsPage coords;

	void openCoords(CoordsPage.What w) {
		closeOverlay();
		closeCoords();
		coords = new CoordsPage(this, new UiKit(this, dark), root.getPaddingTop() > 0 ? 0 : topIn, w, new CoordsPage.Host() {
			public void closed() {
				closeCoords();
			}

			public void export(byte[] bytes, String name, String mime) {
				try {
					save(bytes, name, mime);
				} catch (Exception e) {
					Log.e(FarmActivity.this, "COORDONATE", "export", e);
					toast(Tr.t("It could not be saved.", "Nu s-a putut salva."));
				}
			}
		});
		coords.attach(root);
	}

	/** v3.021: the split window, over the outline page (null: none). */
	SplitWindow split;

	void openSplit(PlotPage from) {
		closeSplit();
		split = new SplitWindow(this, new UiKit(this, dark), root.getPaddingTop() > 0 ? 0 : topIn, from.name(), from.corners(), from.state(), from.splitHost());
		split.attach(root);
	}

	void closeSplit() {
		if (split == null) return;
		split.detach();
		split = null;
	}

	void closeCoords() {
		if (coords == null) return;
		coords.detach();
		coords = null;
	}

	/** v3.021: the points of parcel P from its card; Save writes them into the parcel. */
	private CoordsPage.What parcelCoords(final Parcels.Parcel p) {
		final CoordsPage.What w = new CoordsPage.What();
		final ro.meteoalarm.android.core.Crops.State st = CropStore.state(this, p);
		w.name = p.name;
		double[] c = p.corners != null && p.corners.length >= 6 ? p.corners : new double[] { p.lat, p.lon };
		w.points = c.clone();
		w.country = Nav.country(this, null, p.lat, p.lon);
		w.gps.putAll(st.gps);
		w.sub = coordsSub(p);
		if (c.length >= 6) w.save = new CoordsPage.Save() {
			public void save(double[] points, java.util.Map<String, Double> gps) {
				saveOutline(p.id, points, gps);
				Parcels.Parcel q = Parcels.get(FarmActivity.this, p.id);
				if (q != null && coords != null) coords.renamed(coordsSub(q));
			}
		};
		return w;
	}

	private String coordsSub(Parcels.Parcel p) {
		double ha = p.hectares();
		return p.name + (Double.isNaN(ha) ? "" : " \u00B7 " + CoordsPage.ha(ha));
	}

	/** v3.021: a parcel's corners changed by hand: the parcel, its lines and parts, the map. */
	private void saveOutline(long id, double[] points, java.util.Map<String, Double> gps) {
		Parcels.Parcel q = Parcels.get(this, id);
		if (q == null || q.corners == null) return;
		ro.meteoalarm.android.core.Crops.State st0 = CropStore.state(this, q), st = st0.copy();
		ro.meteoalarm.android.core.Crops.follow(st, q.corners, points);
		st.gps.clear();
		st.gps.putAll(gps);
		q.corners = points.clone();
		boolean moved = false;
		if (!PlotPage.inPoly(points, q.lat, q.lon)) {
			double[] mid = ro.meteoalarm.android.core.Crops.centre(points);
			moved = Math.abs(q.lat - mid[0]) > 0.003 || Math.abs(q.lon - mid[1]) > 0.003;
			q.lat = mid[0];
			q.lon = mid[1];
		}
		Parcels.put(this, q);
		EditPage e = new EditPage(this, null, null, dark);
		e.p = q;
		e.st = st;
		e.st0 = st0;
		e.saveCrops();
		Log.i(this, "FERMIER", "coordonate salvate: " + q.name + " · " + points.length / 2 + " colțuri");
		toast(Tr.t("Saved: ", "Salvată: ") + q.name);
		if (moved) parcelMoved(q);
		listLat = Double.NaN;
		TerrainLayer.sync(this, Parcels.all(this), terrainCame);
		if ("list".equals(screen)) {
			CoordsPage open = coords;
			coords = null;
			if (open != null) open.detach();
			showList();
			coords = open;
			if (open != null) open.attach(root);
		}
	}

	/** "On the map" in a parcel's Statistics: the Parcels map on it. */
	void showOnMap(long id) {
		closeOverlay();
		focusAfter = id;
		listLat = Double.NaN;
		showList();
	}

	private int listSide;

	/** The room the cards take at the bottom of the Parcels map (portrait). */
	private int listCards;

	/**
	 * The name and, in landscape, the coordinates on the same line when there is room (v2.80,
	 * Viorel); else the coordinates under the name.
	 */
	/** v3.50: returns the size (sp) of the coordinates. */
	private float nameLines(LinearLayout card, Parcels.Parcel p, String extra, View right) {
		LinearLayout top = new LinearLayout(this);
		top.setGravity(Gravity.TOP);
		LinearLayout left = column();
		TextView name = text(p.name, 16, true, ink);
		name.setMaxLines(2);
		name.setEllipsize(android.text.TextUtils.TruncateAt.END);
		String c = coords(p.lat, p.lon) + extra;
		TextView co = text(c, 15, false, dim);
		co.setSingleLine(true);
		int room = cardInner() - (right != null ? px(40) : 0);
		boolean same = land() && name.getPaint().measureText(p.name) + px(14) + co.getPaint().measureText(c) <= room;
		float z = 15;
		if (same) {
			LinearLayout row = new LinearLayout(this);
			row.setGravity(Gravity.BOTTOM);
			row.addView(name);
			co.setPadding(px(14), 0, 0, px(2));
			row.addView(co);
			left.addView(row);
		} else {
			left.addView(name);
			// v3.32: the coordinates on one line, smaller when the card is narrow.
			Paint cp = new Paint(co.getPaint());
			float scale = TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity;
			for (; z > 10; z -= 0.5f) {
				cp.setTextSize(z * scale);
				if (cp.measureText(c) <= room) break;
			}
			co.setTextSize(z * TextSize.get(this));
			left.addView(co);
		}
		top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		if (right != null) {
			LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(px(30), px(30));
			rl.leftMargin = px(10);
			top.addView(right, rl);
		}
		card.addView(top);
		return z;
	}

	/** Downloads parcel P's data now (off the main thread), then redraws the list if it is open. */
	private void fetchNow(final Parcels.Parcel p) {
		final Context ctx = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				try {
					Parcels.fetch(ctx, p);
					Log.i(ctx, "FERMIER", "parcela " + p.name + " descărcată după salvare");
				} catch (Exception e) {
					Log.e(ctx, "FERMIER", "datele parcelei " + p.name + " au eșuat după salvare: " + e.getMessage());
					return;
				}
				runOnUiThread(new Runnable() {
					public void run() {
						if (isFinishing()) return;
						if (screen.equals("list") && newBox == null) showList();
						else if (screen.equals("edit")) showEditList();
					}
				});
			}
		}).start();
	}

	/** The list map's view, kept when the list is drawn again (NaN: fit it to the parcels). */
	private double listLat = Double.NaN, listLon, listZoom;
	/** The phone's position found with the list map's GPS button (NaN: none). */
	private double meLa = Double.NaN, meLo;
	private MapView listMap;
	/** The bubble shown while the GPS button looks for the position. */
	private View gpsBubble;
	/** The inner width of a parcel's card on the list (pixels), 0 before the list is built. */
	private int cardW;

	/** A smaller button for the list's fixed 2×2 block (v2.90): smaller on a phone. */
	private TextView smallButton(String label, View.OnClickListener l) {
		boolean tab = TextSize.tablet(this);
		TextView t = button(label, l);
		t.setTextSize((tab ? 16 : 13) * TextSize.get(this));
		t.setMinHeight(px(tab ? 48 : 38));
		t.setPadding(px(6), px(tab ? 10 : 6), px(6), px(tab ? 10 : 6));
		t.setSingleLine(true);
		t.setEllipsize(android.text.TextUtils.TruncateAt.END);
		return t;
	}

	/** A small square button floating over the map. */
	/** v5.00 (Viorel): a round translucent button over the map. */
	private View floatBtn(View v, View.OnClickListener l) {
		v.setBackground(Glass.pill(Glass.alpha(page, 0.86f), Glass.edge(dark), px(30), dp));
		v.setOnClickListener(l);
		v.setElevation(px(3));
		return v;
	}

	/**
	 * v3.10 (Viorel 2026-11-08): the statistics (and their PDF) from a button floating at the
	 * bottom left of the map; with several parcels, a list to choose one.
	 */
	private void statsFloat(FrameLayout mapBox, final List<Parcels.Parcel> all, boolean tab) {
		int fb = px(tab ? 46 : 42), mg = px(12);
		TextView t = text("▤  " + Tr.t("Statistics · PDF", "Statistică · PDF"), tab ? 18 : 16, true, ro.meteoalarm.android.core.Theme.onPastel(dark));
		t.setGravity(Gravity.CENTER);
		t.setPadding(px(18), 0, px(20), 0);
		FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, fb, Gravity.BOTTOM | Gravity.LEFT);
		sl.setMargins(mg, 0, 0, mg + px(14));
		mapBox.addView(floatBtn(t, new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(FarmActivity.this, "FERMIER", "buton Statistică · PDF");
				if (all.size() == 1) {
					openStats(all.get(0).id);
					return;
				}
				String[] names = new String[all.size()];
				for (int k = 0; k < names.length; k++) names[k] = all.get(k).name;
				Dlg.show(dialog().setTitle(Tr.t("Statistics of which parcel?", "Statistica cărei parcele?")).setItems(names, new android.content.DialogInterface.OnClickListener() {
					public void onClick(android.content.DialogInterface d, int which) {
						openStats(all.get(which).id);
					}
				}).setNegativeButton(Tr.t("Cancel", "Renunță"), null));
			}
		}), sl);
		t.setBackground(Glass.pill(ro.meteoalarm.android.core.Theme.pastel(dark), 0, px(30), dp)); // v2.150 (Viorel): pastel in the theme's hue
	}

	/** The statistics of parcel ID for the last 7 days (the period can be changed there; PDF from there). */
	private void openStats(long id) {
		Calendar now = ro.meteoalarm.android.core.Crops.now();
		from = Farm.date(now, -6);
		to = Farm.date(now, 0);
		showStats(id);
	}

	/** The GPS button's crosshair (drawn, blue as the dot of the phone's position). */
	View crosshair() {
		return new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(getWidth(), getHeight()) * 0.26f;
				pt.setColor(0xFF2F6BEA);
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(dp * 2.2f);
				c.drawCircle(cx, cy, r, pt);
				c.drawLine(cx - r * 1.5f, cy, cx - r * 0.6f, cy, pt);
				c.drawLine(cx + r * 0.6f, cy, cx + r * 1.5f, cy, pt);
				c.drawLine(cx, cy - r * 1.5f, cx, cy - r * 0.6f, pt);
				c.drawLine(cx, cy + r * 0.6f, cx, cy + r * 1.5f, pt);
				pt.setStyle(Paint.Style.FILL);
				c.drawCircle(cx, cy, r * 0.4f, pt);
			}
		};
	}

	/** Hides the GPS bubble 1.5 s after it is shown (v2.91, Viorel). */
	private final Runnable hideGps = new Runnable() {
		public void run() {
			if (gpsBubble != null) gpsBubble.setVisibility(View.GONE);
		}
	};
	/** The GPS button was tapped: the map goes to the position found (else only the blue dot). */
	private boolean centerMe;

	/**
	 * What floats over a map (v2.90, v2.91 also on the new parcel / edit map): ＋ and − at the top
	 * left, the back button with TITLE at the top right and the GPS button under it, whose bubble
	 * says for 1.5 s that the position is being looked for.
	 */
	private void mapFloats(FrameLayout mapBox, final MapView m, String title, boolean tab) {
		mapFloats(mapBox, m, title, tab, null);
	}

	/** The map's floating buttons; ITEMS (v3.11): the ⋮ menu at the top right, the title left of it. */
	private void mapFloats(FrameLayout mapBox, final MapView m, String title, boolean tab, List<Item> items) {
		int fb = px(tab ? 46 : 42), mg = px(12);
		int mr = 0;
		if (items != null) {
			FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(fb + px(2), fb + px(2), Gravity.TOP | Gravity.RIGHT);
			ml.setMargins(0, mg, mg, 0);
			mapBox.addView(menuButton(items, fb + px(2)), ml);
			mr = fb + px(10);
		} else if (mapPlus != null) {
			// v5.40 (Viorel): ＋ instead of ⋮: a new parcel.
			TextView plus = text("＋", 24, true, ink);
			plus.setGravity(Gravity.CENTER);
			plus.setContentDescription(Tr.t("New parcel", "Parcelă nouă"));
			FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(fb + px(2), fb + px(2), Gravity.TOP | Gravity.RIGHT);
			ml.setMargins(0, mg, mg, 0);
			mapBox.addView(floatBtn(plus, mapPlus), ml);
			mr = fb + px(10);
		}
		TextView zin = text("＋", 22, true, ink), zout = text("−", 22, true, ink);
		zin.setGravity(Gravity.CENTER);
		zout.setGravity(Gravity.CENTER);
		FrameLayout.LayoutParams zl = new FrameLayout.LayoutParams(fb, fb, Gravity.TOP | Gravity.LEFT);
		zl.setMargins(mg, mg, 0, 0);
		mapBox.addView(floatBtn(zin, new View.OnClickListener() {
			public void onClick(View v) {
				m.zoomBy(1);
			}
		}), zl);
		FrameLayout.LayoutParams zl2 = new FrameLayout.LayoutParams(fb, fb, Gravity.TOP | Gravity.LEFT);
		zl2.setMargins(mg, mg + fb + px(8), 0, 0);
		mapBox.addView(floatBtn(zout, new View.OnClickListener() {
			public void onClick(View v) {
				m.zoomBy(-1);
			}
		}), zl2);
		LinearLayout badge = new LinearLayout(this);
		badge.setGravity(Gravity.CENTER_VERTICAL);
		badge.setBackground(Glass.pill(Glass.alpha(page, 0.86f), Glass.edge(dark), px(30), dp));
		badge.setElevation(px(3));
		TextView back = text("‹", 24, true, ink);
		back.setGravity(Gravity.CENTER);
		back.setPadding(0, 0, 0, px(4));
		back.setBackground(Glass.pill(Glass.disc(dark), 0, px(30), dp));
		back.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				onBackPressed();
			}
		});
		badge.addView(back, new LinearLayout.LayoutParams(fb + px(2), fb + px(2)));
		TextView tt = text(title, tab ? 22 : 20, true, ink);
		tt.setPadding(px(12), 0, px(14), 0);
		tt.setSingleLine(true);
		badge.addView(tt);
		// v5.40 (Viorel): the title goes back too, as the arrow.
		badge.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				onBackPressed();
			}
		});
		FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
		bl.setMargins(0, mg, mg + mr, 0);
		mapBox.addView(badge, bl);
		FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(fb + px(4), fb + px(4), Gravity.TOP | Gravity.RIGHT);
		gl.setMargins(0, mg + fb + px(14), mg + floatRight, 0);
		View gps = floatBtn(crosshair(), new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(FarmActivity.this, "FERMIER", "harta: localizare precisă (GPS)");
				if (gpsBubble != null) {
					gpsBubble.setVisibility(View.VISIBLE);
					ui.removeCallbacks(hideGps);
					ui.postDelayed(hideGps, 1500);
				}
				centerMe = true;
				locate();
			}
		});
		gps.setContentDescription(Tr.t("Precise location (GPS)", "Localizare precisă (GPS)"));
		mapBox.addView(gps, gl);
		LinearLayout bub = column();
		bub.setBackground(frame(card, 12));
		bub.setPadding(px(14), px(10), px(14), px(12));
		bub.setElevation(px(5));
		bub.addView(text(Tr.t("Precise location (GPS)", "Localizare precisă (GPS)"), 16, true, ink));
		bub.addView(text(Tr.t("Locating by GPS…", "Se efectuează localizarea GPS…"), 15, false, ink), wide(4));
		bub.setVisibility(View.GONE);
		ui.removeCallbacks(hideGps);
		gpsBubble = bub;
		FrameLayout.LayoutParams ql = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
		ql.setMargins(0, mg + 2 * fb + px(26) + (items != null ? fb + px(14) : 0), mg + floatRight, 0);
		mapBox.addView(bub, ql);
	}

	/** v5.40: the map's ＋ button (null: none) and how far from the right edge the GPS button sits. */
	private View.OnClickListener mapPlus;
	private int floatRight;

	/** Looks for the phone's position for the map's blue dot (asks for the permission first). */
	private void locate() {
		afterLoc = new Runnable() {
			public void run() {
				findMe(false);
			}
		};
		if (!Locator.allowed(this))
			requestPermissions(new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION }, ASK_LOC);
		else findMe(false);
	}

	/**
	 * v5.50 (Viorel 2026-11-16): the Parcels page in three layers. At the bottom the map, with ＋ / −
	 * and the box of the map's buttons (views, weather layers) at the top left; in the middle the parcels' frosted
	 * cards (portrait: one row at the bottom, scrolled sideways; landscape: one column at the right,
	 * passing under the top sheet) and the new parcel's box; on top the frosted sheet with ＋,
	 * Parcels (back), GPS and the bin (portrait: an L; landscape: one row). The cards move a little
	 * after 4 s when some are out of sight.
	 */
	/** v2.130: the floating band (the Parcels page) and the height it takes at the top. */
	private TopBand topBand;
	private int topIn;
	/** v2.140: the camera's (or the navigation bar's) room at the left and the right, and the Parcels page's map box. */
	private int sideL, sideR;
	private FrameLayout listBox;

	/** v2.140 (Viorel): the map of the Parcels page to the screen's edges (under the camera), the buttons and the cards beside it. */
	private void applySides() {
		if (listBox == null || listMap == null || !(listMap.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
		listBox.setClipToPadding(false);
		listBox.setPadding(sideL, 0, sideR, 0);
		FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) listMap.getLayoutParams();
		l.setMargins(-sideL, 0, -sideR, 0);
		listMap.requestLayout();
	}

	/**
	 * v2.289 (Viorel 12.12): the top zone (the day, the network, the clock) is the same on every page of
	 * this activity, portrait phone: TopBand over the page, the phone's status bar hidden, the page's
	 * content under the zone (zoneH). LIST: the Parcels map page, where the map goes under the zone
	 * and the buttons are placed by hand (topIn). Landscape and tablets: the band only over the
	 * Parcels map page, the other pages keep the phone's status bar.
	 */
	private int zoneH;

	private void bandOn(boolean list) {
		// Android 11+ (the window's insets by kind); before, the phone's status bar stays.
		if (topBand == null || Build.VERSION.SDK_INT < 30) return;
		boolean on = list || TopBand.phonePortrait(this);
		View dv = getWindow().getDecorView();
		getWindow().setDecorFitsSystemWindows(!on);
		android.view.WindowInsetsController wc = getWindow().getInsetsController();
		if (on) {
			zoneH = TopBand.height(this, dv);
			topIn = list ? zoneH : 0;
			topBand.getLayoutParams().height = zoneH;
			topBand.setVisibility(View.VISIBLE);
			topBand.requestLayout();
			if (wc != null) {
				wc.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
				wc.hide(android.view.WindowInsets.Type.statusBars());
			}
			dv.requestApplyInsets();
		} else {
			zoneH = 0;
			topIn = 0;
			topBand.setVisibility(View.GONE);
			root.setPadding(0, 0, 0, 0);
			if (wc != null) wc.show(android.view.WindowInsets.Type.statusBars());
			// v2.288 (Viorel, A54 12.12): back from a parcel the phone's status bar came back with light
			// icons on the light page (clock, network and date unseen until the phone was turned).
			bars();
			dv.requestApplyInsets();
		}
	}

	/** v2.288: the phone's status and navigation bars with dark icons on the light page, light ones on the dark page, set again at each return. */
	private void bars() {
		if (Build.VERSION.SDK_INT < 30) return;
		android.view.WindowInsetsController wc = getWindow().getInsetsController();
		if (wc == null) return;
		int m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
		wc.setSystemBarsAppearance(dark ? 0 : m, m);
	}

	@Override
	protected void onPause() {
		super.onPause();
		if (plot != null) plot.gpsStop();
		if (split != null) split.gpsStop();
	}

	@Override
	protected void onResume() {
		super.onResume();
		if ("plot".equals(screen) && plot != null) plot.gpsStart();
		if (split != null) split.gpsStart();
		// v2.360: the parcels' automatic copy, when due
		final android.content.Context app = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				ParcelCopy.run(app);
			}
		}).start();
		if (topBand != null && topBand.getVisibility() != View.VISIBLE) {
			bars();
			getWindow().getDecorView().requestApplyInsets();
		}
	}

	private void showList() {
		final boolean wasList = screen.equals("list"); // v3.028.01: turned on this page
		scr("list");
		bandOn(true);
		if (listMap != null && listMap.getWidth() > 0) {
			listLat = listMap.lat();
			listLon = listMap.lon();
			listZoom = listMap.zoom();
		}
		if (wasList) UiKit.clearPage(root); // v3.030.02: the Terrain window stays when the phone turns
		else root.removeAllViews();
		overlay = null;
		newBox = null;
		final boolean tab = TextSize.tablet(this), land = land();
		final List<Parcels.Parcel> all = Parcels.sorted(this);
		final FrameLayout mapBox = new FrameLayout(this);
		final MapView m = new MapView(this);
		map = listMap = m;
		m.setDark(dark);
		m.clean();
		m.setTopPad(topIn + px(tab ? 130 : 120));
		android.content.SharedPreferences pr = Fetcher.prefs(this);
		m.setStyle(pr.getInt("mapStyle", 0));
		m.setImperial(imp);
		m.setLayer(pr.getInt("mapLayer", 0));
		List<MapView.Pin> pins = new java.util.ArrayList<MapView.Pin>();
		for (Parcels.Parcel p : all) {
			MapView.Pin pin = new MapView.Pin(p.id, p.lat, p.lon, p.name);
			pin.poly = p.corners;
			// v2.280 (Viorel 01.12): the subparcels coloured by their crop, the dotted split lines.
			ro.meteoalarm.android.core.Crops.State cst = CropStore.state(this, p);
			if (cst.split()) {
				pin.cuts = cst.cuts;
				if (!cst.polys.isEmpty()) pin.parts = cst.polys;
				pin.cols = ro.meteoalarm.android.core.Crops.colors(cst);
			}
			pins.add(pin);
		}
		m.setPins(pins, new MapView.PinTap() {
			public void tapped(long id) {
				Parcels.Parcel p = Parcels.get(FarmActivity.this, id);
				if (p == null) return;
				// v6.10 (Viorel): the map zooms on the parcel with a bubble of its name; a second tap
				// v3.013 (Viorel 27.12): the corners open only from "Coordinates".
				Log.i(FarmActivity.this, "FERMIER", "parcelă arătată pe hartă: " + p.name);
				openCard(id, listMap != null ? listMap.lastDownX : -1);
			}
		});
		m.setOutsideTap(new Runnable() {
			public void run() {
				closeCards();
			}
		});
		final boolean entering = entryOnce;
		entryOnce = false;
		if (!entering && !wasList) entryMode = 0; // a turn before the position answers keeps the entry (else the map jumped to all the parcels)
		Parcels.Parcel ep = entering && entryMode == 1 ? Parcels.get(this, entryParcel) : null;
		if (ep != null) {
			m.setZoom(17);
			m.center(ep.lat, ep.lon);
		} else if (entering && entryMode == 2 && !Double.isNaN(entryLa)) {
			m.setZoom(18);
			m.center(entryLa, entryLo);
		} else if (!Double.isNaN(listLat)) {
			m.setZoom(listZoom);
			m.center(listLat, listLon);
		} else if (all.isEmpty()) {
			Cities.City c = Cities.City.fromKey(Fetcher.prefs(this).getString("city", ""));
			m.setZoom(13);
			m.center(c != null ? c.lat : 44.2058, c != null ? c.lon : 27.3306);
		} else m.fitPins();
		if (!Double.isNaN(meLa)) m.setMe(meLa, meLo);
		mapBox.addView(m, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		root.addView(mapBox, 0, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		listBox = mapBox;
		if (topBand.getVisibility() == View.VISIBLE) {
			root.setPadding(0, 0, 0, root.getPaddingBottom());
			applySides();
		}
		listScale = new ScaleBar(this, m, dark);
		mapBox.addView(Tour.mark(listScale, "scale"), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT));
		listLegend = new TerrainLegend(this, dark);
		listLegend.setVisibility(View.GONE);
		mapBox.addView(listLegend, new FrameLayout.LayoutParams(Math.min(px(236), getResources().getDisplayMetrics().widthPixels - px(90)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT));
		listLegend.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				openLegend(!legendOpen);
			}
		});
		leftFloats(mapBox, m, tab);
		m.setOnTerrainTap(new MapView.TerrainTap() {
			public void tapped(TerrainLayer.Item item) {
				terrainDetails(item);
			}
		});
		m.setTerrain(TerrainLayer.on(this) ? TerrainLayer.items(this, all) : null);
		TerrainLayer.sync(this, all, terrainCame);

		final int fb = px(tab ? 46 : 42), mg = px(12), gap = px(10);
		// The height the top sheet takes in landscape (its row), so the cards start under it.
		final int bandH = fb + 2 * px(6);
		int sw = getResources().getDisplayMetrics().widthPixels, sh = getResources().getDisplayMetrics().heightPixels;
		// v5.51 (Viorel): the card's width comes from the portrait width: 2 cards on a phone, 3 or 4
		// on a tablet; in landscape the same size.
		int pw = Math.min(sw, sh), per = tab ? (pw / dp >= 720 ? 4 : 3) : 2;
		int side = (pw - 2 * mg - (per - 1) * gap) / per;
		// v2.353 (Viorel): the cards a little higher at the bottom, the (?) button under them; the sources' line beside it
		final int up = px(10);
		m.attPad = px(46);
		if (Parcels.get(this, listOpen) == null) listOpen = -1;
		if (Parcels.get(this, listPick) == null) listPick = -1;
		stripSide = side;
		stripUp = up;
		// v3.021: from 2 parcels on the cards are a row of names (one card open at a time).
		final boolean names = all.size() > 1;
		if (all.isEmpty()) m.setPads(0, px(110) + up);
		else if (land && !names) m.setPads(side + px(4), 0);
		else m.setPads(0, (names ? px(48) : side) + mg + px(14) + up);
		listCards = all.isEmpty() ? px(110) + up : side + mg + px(14) + up;
		listSide = land && !names ? side : 0;
		cardsView = null;
		newBox = null;
		// v2.260 (Viorel 30.11): as the weather map: with a weather layer on, the hours' bar with ▶ over the map's bottom.
		farmTools = new MapTools(this, mapBox, m, dark, "farmMap", "FERMIER");
		if (all.isEmpty()) farmTools.hoursBar(px(110) + up, mg, mg);
		else if (land && !names) farmTools.hoursBar(mg, mg, side + 2 * mg);
		else farmTools.hoursBar((names ? px(48) : side) + 2 * mg + px(14) + up, mg, mg);
		status = text("", 15, false, ink);
		status.setVisibility(View.GONE);

		if (all.isEmpty()) {
			TextView note = text(Tr.t("No parcel saved yet. Tap ＋ to add one: the place is where you are (GPS), or tap the map.",
					"Nicio parcelă salvată încă. Atinge ＋ ca să adaugi una: locul e unde ești (GPS), sau atinge harta."), tab ? 17 : 15, false, ink);
			note.setPadding(px(18), px(14), px(18), px(14));
			note.setBackground(glass(px(18), 0.86f));
			note.setElevation(px(3));
			FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
			nl.setMargins(mg, 0, mg, mg + px(14) + up);
			mapBox.addView(note, nl);
			cardsView = note;
		} else cardStrip();
		topSheet(mapBox, tab, land);
		listScalePlace();
		if (newOpen) newParcel(mapBox, m, tab);
		if (focusAfter >= 0) {
			final long f = focusAfter;
			focusAfter = -1;
			m.postDelayed(new Runnable() {
				public void run() {
					if (m == listMap) openCard(f);
				}
			}, 200);
		}
	}

	/**
	 * The parcels' cards over the list map, drawn again when one opens or closes. One parcel: its
	 * card. More (v3.021, Viorel 28.12): a row of names that moves on by itself like the towns, the
	 * open card among them.
	 */
	private void cardStrip() {
		if (listBox == null || listMap == null || newBox != null || !screen.equals("list")) return;
		final List<Parcels.Parcel> all = Parcels.sorted(this);
		if (all.isEmpty()) return;
		int at = -1;
		if (cardsView != null) {
			at = listBox.indexOfChild(cardsView);
			listBox.removeView(cardsView);
		}
		final boolean tab = TextSize.tablet(this), land = land(), names = all.size() > 1;
		final int mg = px(12), gap = px(10), side = stripSide, up = stripUp;
		final int bandH = px(tab ? 46 : 42) + 2 * px(6);
		final float[] fonts = cardFonts(all, side, tab);
		final View strip;
		final LinearLayout inner;
		FrameLayout.LayoutParams sl;
		if (land && !names) {
			// One column at the right edge; it scrolls under the top sheet.
			ScrollView sv = new ScrollView(this);
			sv.setVerticalScrollBarEnabled(false);
			sv.setClipToPadding(false);
			sv.setPadding(0, topIn + mg + bandH + px(16), 0, mg);
			inner = column();
			inner.addView(squareCard(all.get(0), side, tab, fonts), new LinearLayout.LayoutParams(side, side));
			sv.addView(inner);
			sl = new FrameLayout.LayoutParams(side, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.RIGHT);
			sl.setMargins(0, 0, px(4), px(HelpButton.ROOM));
			strip = sv;
		} else if (land && names && listOpen >= 0 && Parcels.get(this, listOpen) != null) {
			// v3.027 (Viorel 29.12): sideways the open card stands at the nearest edge (left or right), the other parcels stay as names in the row beside it
			FrameLayout dock = new FrameLayout(this);
			Parcels.Parcel op = Parcels.get(this, listOpen);
			FrameLayout.LayoutParams ol = new FrameLayout.LayoutParams(side, side, Gravity.BOTTOM | (cardLeft ? Gravity.LEFT : Gravity.RIGHT));
			ol.setMargins(cardLeft ? mg + px(46) : mg, 0, mg, 0); // at the left the map's buttons keep their column
			dock.addView(squareCard(op, side, tab, fonts), ol);
			final android.widget.HorizontalScrollView hv = new android.widget.HorizontalScrollView(this);
			hv.setHorizontalScrollBarEnabled(false);
			hv.setClipToPadding(false);
			hv.setPadding(mg, 0, mg, 0);
			inner = new LinearLayout(this);
			inner.setGravity(Gravity.BOTTOM);
			int n = 0;
			for (int k = 0; k < all.size(); k++) {
				Parcels.Parcel p = all.get(k);
				if (p.id == listOpen) continue;
				LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				if (n++ > 0) cl.leftMargin = gap;
				inner.addView(nameChip(p, tab), cl);
			}
			hv.addView(inner);
			FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
			if (cardLeft) hl.leftMargin = side + 2 * mg + px(46);
			else hl.rightMargin = side + 2 * mg;
			dock.addView(hv, hl);
			AutoScroll.attach(hv, inner);
			sl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, side, Gravity.BOTTOM);
			sl.setMargins(0, 0, px(HelpButton.ROOM), mg + px(14) + up);
			strip = dock;
		} else {
			// One row at the bottom, the first parcel at the left.
			final android.widget.HorizontalScrollView hv = new android.widget.HorizontalScrollView(this);
			hv.setHorizontalScrollBarEnabled(false);
			hv.setClipToPadding(false);
			hv.setPadding(mg, 0, mg, 0);
			inner = new LinearLayout(this);
			inner.setGravity(Gravity.BOTTOM);
			View open = null;
			for (int k = 0; k < all.size(); k++) {
				Parcels.Parcel p = all.get(k);
				boolean card = !names || p.id == listOpen;
				View v = card ? squareCard(p, side, tab, fonts) : nameChip(p, tab);
				LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(card ? side : ViewGroup.LayoutParams.WRAP_CONTENT, card ? side : ViewGroup.LayoutParams.WRAP_CONTENT);
				if (k > 0) cl.leftMargin = gap;
				inner.addView(v, cl);
				if (card) open = v;
			}
			hv.addView(inner);
			sl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, names && listOpen < 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : side, Gravity.BOTTOM);
			sl.setMargins(0, 0, land ? px(HelpButton.ROOM) : 0, mg + px(14) + up);
			strip = hv;
			// The open card in the middle of the row; with names only, the row moves by itself.
			final View o = open;
			if (names) {
				if (o != null) hv.post(new Runnable() {
					public void run() {
						hv.scrollTo(Math.max(0, o.getLeft() + mg - (hv.getWidth() - o.getWidth()) / 2), 0);
					}
				});
				else AutoScroll.attach(hv, inner);
			}
		}
		cardsView = strip;
		listSide = land && !names ? side : land && names && listOpen >= 0 && !cardLeft && Parcels.get(this, listOpen) != null ? side + px(HelpButton.ROOM) : 0; // the scale and legend keep clear of a card at the right
		listBox.addView(strip, at, sl);
		View ringed = inner.getChildAt(0);
		for (int k = 0; names && k < all.size(); k++) if (all.get(k).id == listOpen && k < inner.getChildCount()) ringed = inner.getChildAt(k);
		Tour.mark(ringed, "cards");
	}

	/** v3.021: a parcel folded to its name (dark: the one last chosen). */
	private View nameChip(final Parcels.Parcel p, boolean tab) {
		boolean on = p.id == listPick;
		TextView t = text(p.name, tab ? 17 : 15, true, on ? page : ink);
		t.setSingleLine(true);
		// the whole name, however long: the row moves (Viorel: parcel names are never cut)
		t.setGravity(Gravity.CENTER_VERTICAL);
		GradientDrawable dot = new GradientDrawable();
		dot.setShape(GradientDrawable.OVAL);
		dot.setColor(0xFFE3B93C);
		dot.setBounds(0, 0, px(12), px(12));
		t.setCompoundDrawables(dot, null, null, null);
		t.setCompoundDrawablePadding(px(8));
		t.setPadding(px(16), px(13), px(18), px(13));
		GradientDrawable bg = on ? Glass.pill(ink, 0, px(30), dp) : glass(px(30), 0.94f);
		t.setBackground(bg);
		t.setElevation(px(3));
		t.setContentDescription(Tr.t("Open the card", "Deschide caseta") + ": " + p.name);
		t.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(FarmActivity.this, "FERMIER", "caseta parcelei deschisă: " + p.name);
				openCard(p.id, centreX(v));
			}
		});
		return t;
	}

	/** v5.52: the top sheet's ＋, Parcels and (portrait) row, hidden while the new parcel's box is open. */
	private View sheetPlus, sheetBadge, sheetRow, sheetView;

	/** The cards (or the note) over the list map and the new parcel's box. */
	private View cardsView, newBox;
	/** v5.50: the new parcel's box is open (kept when the phone turns), its place and its name. */
	private boolean newOpen, newTapped;
	private double newLa = Double.NaN, newLo = Double.NaN;
	private String newName = "";

	/** Frosted glass: the page's colour see-through, a faint edge, corners of radius R. */
	private GradientDrawable glass(float r, float a) {
		return Glass.pill(Glass.alpha(page, a), Glass.edge(dark), r, dp);
	}

	/**
	 * The top left of the map: ＋ and −, under them (v2.160) the box of the map's buttons.
	 */
	private void leftFloats(FrameLayout mapBox, final MapView m, boolean tab) {
		int fb = px(tab ? 46 : 42), mg = px(12);
		TextView zin = text("＋", 22, true, ink), zout = text("−", 22, true, ink);
		zin.setGravity(Gravity.CENTER);
		zout.setGravity(Gravity.CENTER);
		FrameLayout.LayoutParams zl = new FrameLayout.LayoutParams(fb, fb, Gravity.TOP | Gravity.LEFT);
		zl.setMargins(mg, topIn + mg, 0, 0);
		mapBox.addView(floatBtn(zin, new View.OnClickListener() {
			public void onClick(View v) {
				m.zoomBy(1);
			}
		}), zl);
		// v2.211 (Viorel): in landscape ＋ and − on one row, so the box of the map's buttons fits higher up.
		boolean row = land();
		FrameLayout.LayoutParams zl2 = new FrameLayout.LayoutParams(fb, fb, Gravity.TOP | Gravity.LEFT);
		if (row) zl2.setMargins(mg + fb + px(8), topIn + mg, 0, 0);
		else zl2.setMargins(mg, topIn + mg + fb + px(8), 0, 0);
		mapBox.addView(floatBtn(zout, new View.OnClickListener() {
			public void onClick(View v) {
				m.zoomBy(-1);
			}
		}), zl2);
		layerBox(mapBox, m, fb, mg, topIn + mg + (row ? 1 : 2) * (fb + px(8)));
	}

	// --- v2.160 (Viorel): the map's buttons in a glass box under ＋ and −, which folds up -------------

	/** Kinds of the box's rows: the views, the layers, and the arrows that open and close it. */
	private static final int K_SAT = 0, K_MAP = 1, K_CLOUD = 2, K_TEMP = 3, K_RAIN = 4, K_OPEN = 5, K_CLOSE = 6, K_TERRAIN = 7;
	private boolean boxOpen;
	private final Handler boxUi = new Handler(Looper.getMainLooper());
	private Runnable boxIdle;

	/**
	 * Folded, the box shows the view in use (satellite or map), under it the layer that is on (with
	 * a ring), if any, and ⌄. A tap opens it downwards (0.25 s, none with reduced motion) to show
	 * ⌃, Satellite, Map, Clouds, Temperatures and Rain. Choosing one folds it again; so do ⌃ and 5
	 * seconds without a touch. One layer at a time; tapping the one that is on turns it off. Rain
	 * is greyed and struck through when it does not rain on the map now nor in the next 2 hours.
	 */
	private void layerBox(final FrameLayout mapBox, final MapView m, final int fb, int mg, int top) {
		final LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setBackground(Glass.pill(Glass.alpha(page, 0.86f), Glass.edge(dark), px(30), dp));
		box.setElevation(px(3));
		box.setClipToOutline(true);
		final int arrowH = px(30);
		final FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(fb, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
		bl.setMargins(mg, top, 0, 0);
		mapBox.addView(Tour.mark(box, "layers"), bl);
		boxOpen = false;
		final Runnable[] fill = new Runnable[1];
		final Runnable[] fold = new Runnable[1];
		boxIdle = new Runnable() {
			public void run() {
				if (boxOpen) fold[0].run();
			}
		};
		fill[0] = new Runnable() {
			public void run() {
				box.removeAllViews();
				// The open box covers the scale's corner on a low screen: the scale waits.
				
				int[] kinds;
				int ly = m.layer();
				int view = m.style() == 1 ? K_SAT : K_MAP;
				// v3.012: Terrain goes on and off by itself, over either view and beside a weather layer.
				int weather = ly == MapView.L_CLOUD ? K_CLOUD : ly == MapView.L_TEMP ? K_TEMP : K_RAIN;
				boolean ground = TerrainLayer.on(FarmActivity.this);
				if (boxOpen) kinds = new int[] { K_CLOSE, K_SAT, K_MAP, K_TERRAIN, K_CLOUD, K_TEMP, K_RAIN };
				else if (ly == MapView.L_NONE) kinds = ground ? new int[] { view, K_TERRAIN, K_OPEN } : new int[] { view, K_OPEN };
				else kinds = ground ? new int[] { view, K_TERRAIN, weather, K_OPEN } : new int[] { view, weather, K_OPEN };
				// A low screen (landscape): the open box's rows get lower, so all of them fit.
				int row = fb;
				if (boxOpen && mapBox.getHeight() > 0) row = Math.max(px(32), Math.min(fb, (mapBox.getHeight() - bl.topMargin - arrowH - px(6)) / 6));
				for (final int k : kinds) {
					View v = boxRow(k, m);
					v.setOnClickListener(new View.OnClickListener() {
						public void onClick(View x) {
							boxTap(k, m, box, fill[0], fold[0]);
						}
					});
					box.addView(v, new LinearLayout.LayoutParams(fb, k == K_OPEN || k == K_CLOSE ? arrowH : row));
				}
			}
		};
		fold[0] = new Runnable() {
			public void run() {
				boxUi.removeCallbacks(boxIdle);
				boxOpen = false;
				int from = box.getHeight();
				int to = fb + arrowH + (m.layer() != MapView.L_NONE ? fb : 0) + (TerrainLayer.on(FarmActivity.this) ? fb : 0);
				animateBox(box, from, to, new Runnable() {
					public void run() {
						fill[0].run();
					}
				});
			}
		};
		m.setOnGrid(new Runnable() {
			public void run() {
				for (int i = 0; i < box.getChildCount(); i++) box.getChildAt(i).invalidate();
			}
		});
		fill[0].run();
		m.wantGrid();
	}

	/** A tap on a row of the box. */
	private void boxTap(int k, MapView m, LinearLayout box, Runnable fill, Runnable fold) {
		if (k == K_OPEN) {
			boxOpen = true;
			m.wantGrid();
			int from = box.getHeight();
			fill.run();
			int fb = box.getWidth();
			int tall = 0;
			for (int i = 0; i < box.getChildCount(); i++) tall += box.getChildAt(i).getLayoutParams().height;
			animateBox(box, from, tall, null);
			Log.i(this, "FERMIER", "harta: caseta butoanelor deschisă");
		} else if (k == K_CLOSE) {
			fold.run();
			return;
		} else if (k == K_SAT || k == K_MAP) {
			m.setStyle(k == K_SAT ? 1 : 0);
			Fetcher.prefs(this).edit().putInt("mapStyle", m.style()).apply();
			if (newBox != null && newFind != null) newFind.run();
			Log.i(this, "FERMIER", "harta: " + (k == K_SAT ? "satelit" : "hartă"));
			fold.run();
			return;
		} else if (k == K_TERRAIN) {
			boolean want = !TerrainLayer.on(this);
			TerrainLayer.set(this, want);
			terrainRefresh();
			if (want) {
				boolean missing = false;
				for (Parcels.Parcel q : Parcels.all(this)) missing |= q.corners != null && ParcelData3.Terrain.load(this, q.id) == null;
				if (missing) toast(Tr.t("The terrain downloads by itself. Without internet it waits and tries again.", "Terenul se descarcă singur. Fără internet așteaptă și reia."));
				TerrainLayer.sync(this, Parcels.all(this), terrainCame);
			}
			Log.i(this, "FERMIER", "harta: teren " + (want ? "pornit" : "oprit"));
			fold.run();
			return;
		} else {
			int want = k == K_CLOUD ? MapView.L_CLOUD : k == K_TEMP ? MapView.L_TEMP : MapView.L_RAIN;
			if (want == MapView.L_RAIN && m.layer() != MapView.L_RAIN && !m.rainNear()) {
				if (m.gridKnown()) toast(Tr.t("It is not raining on the map now nor in the next 2 hours. The Rain button turns on by itself when rain comes.", "Nu plouă în zona hărții acum și nici în următoarele 2 ore. Butonul Ploi se activează singur când vine ploaia."));
				else toast(Tr.t("Checking for rain on the map…", "Se verifică ploaia în zona hărții…"));
				m.wantGrid();
				boxUi.removeCallbacks(boxIdle);
				boxUi.postDelayed(boxIdle, 5000);
				return;
			}
			m.setLayer(m.layer() == want ? MapView.L_NONE : want);
			Fetcher.prefs(this).edit().putInt("mapLayer", m.layer()).apply();
			if (farmTools != null && m == listMap) farmTools.bars();
			if (m == listMap) listScalePlace();
			Log.i(this, "FERMIER", "harta: strat " + (m.layer() == MapView.L_NONE ? "oprit" : k == K_CLOUD ? "nori" : k == K_TEMP ? "temperaturi" : "ploi"));
			fold.run();
			return;
		}
		boxUi.removeCallbacks(boxIdle);
		boxUi.postDelayed(boxIdle, 5000);
	}

	/** The box's height from FROM to TO in 0.25 s (at once with reduced motion), then DONE. */
	private void animateBox(final LinearLayout box, int from, final int to, final Runnable done) {
		final ViewGroup.LayoutParams lp = box.getLayoutParams();
		if (Motion.off(this) || from <= 0) {
			lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
			box.setLayoutParams(lp);
			if (done != null) done.run();
			return;
		}
		lp.height = from;
		box.setLayoutParams(lp);
		android.animation.ValueAnimator a = android.animation.ValueAnimator.ofInt(from, to);
		a.setDuration(250);
		a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
			public void onAnimationUpdate(android.animation.ValueAnimator v) {
				lp.height = (Integer) v.getAnimatedValue();
				box.setLayoutParams(lp);
			}
		});
		a.addListener(new android.animation.AnimatorListenerAdapter() {
			@Override
			public void onAnimationEnd(android.animation.Animator x) {
				lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
				box.setLayoutParams(lp);
				if (done != null) done.run();
			}
		});
		a.start();
	}

	/** One row of the box: its drawn icon (a ring when in use), or the arrow ⌄ / ⌃. */
	private View boxRow(final int kind, final MapView m) {
		View v = new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float s = getWidth(), cx = s / 2f, cy = getHeight() / 2f, r = s * 0.24f;
				int ly = m.layer();
				boolean on = kind == K_SAT ? m.style() == 1 : kind == K_MAP ? m.style() == 0 : kind == K_CLOUD ? ly == MapView.L_CLOUD : kind == K_TEMP ? ly == MapView.L_TEMP : kind == K_TERRAIN ? TerrainLayer.on(FarmActivity.this) : kind == K_RAIN && ly == MapView.L_RAIN;
				boolean off = kind == K_RAIN && !on && !m.rainNear();
				int col = off ? dim : on ? accent : ink;
				if (on) {
					pt.setStyle(Paint.Style.STROKE);
					pt.setStrokeWidth(dp * 2.2f);
					pt.setColor(accent);
					c.drawCircle(cx, cy, s / 2f - dp * 3f, pt);
				}
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(dp * 1.6f);
				pt.setStrokeCap(Paint.Cap.ROUND);
				pt.setStrokeJoin(Paint.Join.ROUND);
				pt.setColor(col);
				android.graphics.Path p = new android.graphics.Path();
				if (kind == K_OPEN || kind == K_CLOSE) {
					float a = s * 0.13f, d = kind == K_OPEN ? 1 : -1;
					p.moveTo(cx - a, cy - a * 0.5f * d);
					p.lineTo(cx, cy + a * 0.5f * d);
					p.lineTo(cx + a, cy - a * 0.5f * d);
					c.drawPath(p, pt);
				} else if (kind == K_SAT) {
					// The globe seen from space: a circle, its meridian and two parallels.
					c.drawCircle(cx, cy, r, pt);
					c.drawOval(new android.graphics.RectF(cx - r * 0.45f, cy - r, cx + r * 0.45f, cy + r), pt);
					c.drawLine(cx - r, cy, cx + r, cy, pt);
					c.drawLine(cx - r * 0.85f, cy - r * 0.5f, cx + r * 0.85f, cy - r * 0.5f, pt);
					c.drawLine(cx - r * 0.85f, cy + r * 0.5f, cx + r * 0.85f, cy + r * 0.5f, pt);
				} else if (kind == K_MAP) {
					// A folded map in three panels.
					float w = r * 2.1f, h = r * 1.7f, x0 = cx - w / 2, y0 = cy - h / 2, t = w / 3;
					p.moveTo(x0, y0 + h * 0.12f);
					p.lineTo(x0 + t, y0);
					p.lineTo(x0 + 2 * t, y0 + h * 0.12f);
					p.lineTo(x0 + w, y0);
					p.lineTo(x0 + w, y0 + h * 0.88f);
					p.lineTo(x0 + 2 * t, y0 + h);
					p.lineTo(x0 + t, y0 + h * 0.88f);
					p.lineTo(x0, y0 + h);
					p.close();
					c.drawPath(p, pt);
					c.drawLine(x0 + t, y0, x0 + t, y0 + h * 0.88f, pt);
					c.drawLine(x0 + 2 * t, y0 + h * 0.12f, x0 + 2 * t, y0 + h, pt);
				} else if (kind == K_TERRAIN) {
					// Two hills.
					float b = cy + r * 0.7f;
					p.moveTo(cx - r * 1.2f, b);
					p.lineTo(cx - r * 0.35f, cy - r * 0.8f);
					p.lineTo(cx + r * 0.2f, cy + r * 0.05f);
					p.lineTo(cx + r * 0.55f, cy - r * 0.4f);
					p.lineTo(cx + r * 1.2f, b);
					p.close();
					c.drawPath(p, pt);
				} else if (kind == K_CLOUD) {
					// A cloud: two bumps over a flat base.
					float b = cy + r * 0.55f;
					p.moveTo(cx - r * 1.05f, b);
					p.arcTo(new android.graphics.RectF(cx - r * 1.25f, b - r * 0.9f, cx - r * 0.35f, b), 90, 180);
					p.arcTo(new android.graphics.RectF(cx - r * 0.7f, b - r * 1.6f, cx + r * 0.55f, b - r * 0.35f), 200, 150);
					p.arcTo(new android.graphics.RectF(cx + r * 0.15f, b - r * 1.05f, cx + r * 1.2f, b), 250, 200);
					p.close();
					c.drawPath(p, pt);
				} else if (kind == K_TEMP) {
					// A thermometer: the tube and its bulb.
					float tw = r * 0.32f;
					c.drawRoundRect(new android.graphics.RectF(cx - tw, cy - r * 1.05f, cx + tw, cy + r * 0.35f), tw, tw, pt);
					pt.setStyle(Paint.Style.FILL);
					c.drawCircle(cx, cy + r * 0.65f, r * 0.42f, pt);
					pt.setStyle(Paint.Style.STROKE);
					c.drawLine(cx, cy - r * 0.3f, cx, cy + r * 0.4f, pt);
				} else {
					// A drop.
					p.moveTo(cx, cy - r * 1.05f);
					p.cubicTo(cx + r * 0.25f, cy - r * 0.55f, cx + r * 0.8f, cy - r * 0.05f, cx + r * 0.8f, cy + r * 0.35f);
					p.arcTo(new android.graphics.RectF(cx - r * 0.8f, cy - r * 0.45f, cx + r * 0.8f, cy + r * 1.15f), 0, 180);
					p.cubicTo(cx - r * 0.8f, cy - r * 0.05f, cx - r * 0.25f, cy - r * 0.55f, cx, cy - r * 1.05f);
					c.drawPath(p, pt);
					if (off) c.drawLine(cx - r * 1.05f, cy + r * 1.05f, cx + r * 1.05f, cy - r * 1.05f, pt);
				}
			}
		};
		String[] names = { Tr.t("Satellite view", "Vedere din satelit"), Tr.t("Map view", "Vedere hartă"), Tr.t("Clouds", "Nori"), Tr.t("Temperatures", "Temperaturi"), Tr.t("Rain", "Ploi"), Tr.t("Show the map's buttons", "Arată butoanele hărții"), Tr.t("Hide the map's buttons", "Ascunde butoanele hărții"), Tr.t("Terrain", "Terenul") };
		v.setContentDescription(names[kind] + (kind == K_TERRAIN ? ", " + (TerrainLayer.on(this) ? Tr.t("on", "pornit") : Tr.t("off", "oprit")) : ""));
		v.setClickable(true);
		return v;
	}

	/**
	 * v5.50 (Viorel): the top sheet of frosted glass with rounded corners. v2.130 (Viorel): ＋ above
	 * GPS and the bin (portrait a column, landscape a row); ＋ first asks, then the new parcel's box;
	 * no "Parcels" title any more; ‹ (back) floats on its own, left of ＋, outside the sheet.
	 */
	private void topSheet(final FrameLayout mapBox, final boolean tab, final boolean land) {
		final int fb = px(tab ? 46 : 42), mg = px(12), pad = px(6), g = px(8);
		// v2.210 (Viorel): "＋ Parcel" in words, GPS and the bin on one row (portrait too).
		TextView plus = text("＋ " + Tr.t("Parcel", "Parcelă"), 16, true, ink);
		plus.setGravity(Gravity.CENTER);
		plus.setSingleLine(true);
		plus.setPadding(px(14), 0, px(16), 0);
		plus.setContentDescription(Tr.t("New parcel", "Parcelă nouă"));
		plus.setBackground(Glass.pill(Glass.disc(dark), 0, px(30), dp));
		plus.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(FarmActivity.this, "FERMIER", "buton ＋ parcelă nouă: întrebare");
				MainActivity.askNewParcel(FarmActivity.this, dark, topIn, new Runnable() {
					public void run() {
						Log.i(FarmActivity.this, "FERMIER", "parcelă nouă: adaugă");
						if (listMap != null) newParcel(mapBox, listMap, tab);
					}
				});
			}
		});
		TextView back = text("‹", 26, true, ink);
		back.setGravity(Gravity.CENTER);
		back.setPadding(0, 0, 0, px(4));
		back.setContentDescription(Tr.t("Back", "Înapoi"));
		back.setBackground(glass(fb / 2f + pad, 0.78f));
		back.setElevation(px(4));
		back.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				onBackPressed();
			}
		});
		View gps = crosshair();
		gps.setBackground(Glass.pill(Glass.disc(dark), 0, px(30), dp));
		gps.setContentDescription(Tr.t("Precise location (GPS)", "Localizare precisă (GPS)"));
		gps.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(FarmActivity.this, "FERMIER", "harta: localizare precisă (GPS)");
				if (gpsBubble != null) {
					gpsBubble.setVisibility(View.VISIBLE);
					ui.removeCallbacks(hideGps);
					ui.postDelayed(hideGps, 1500);
				}
				centerMe = true;
				locate();
			}
		});
		// v2.210 (Viorel): the bin of the deleted parcels has a restore arrow and their count.
		final int nBin = Parcels.bin(this).size();
		View bin = binIcon(ink, false, true, nBin);
		bin.setBackground(Glass.pill(Glass.disc(dark), 0, px(30), dp));
		bin.setContentDescription(Tr.t("Bin: the deleted parcels, to restore", "Coș: parcelele șterse, de restaurat") + (nBin > 0 ? " (" + nBin + ")" : ""));
		// v5.52 (Viorel): the bin works only when there are parcels or deleted ones in it.
		boolean binOn = !Parcels.sorted(this).isEmpty() || !Parcels.bin(this).isEmpty();
		bin.setEnabled(binOn);
		bin.setAlpha(binOn ? 1f : 0.35f);
		if (binOn) bin.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				showBin();
			}
		});
		final LinearLayout sheet = new LinearLayout(this);
		sheet.setPadding(pad, pad, pad, pad);
		sheet.setOrientation(LinearLayout.HORIZONTAL);
		sheet.setGravity(Gravity.CENTER);
		View[] three = { plus, gps, bin };
		for (int k = 0; k < 3; k++) {
			LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(k == 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : fb, fb);
			if (k > 0) l.leftMargin = g;
			sheet.addView(three[k], l);
		}
		sheet.setBackground(glass(fb / 2f + pad, 0.78f));
		sheet.setElevation(px(4));
		// The back button: as large as the sheet is high, left of it on the same row.
		int bs = fb + 2 * pad;
		LinearLayout topRow = new LinearLayout(this);
		topRow.setOrientation(LinearLayout.HORIZONTAL);
		topRow.setGravity(Gravity.CENTER_VERTICAL);
		topRow.setClipChildren(false);
		topRow.setClipToPadding(false);
		topRow.setPadding(px(6), px(6), px(6), px(6));
		LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(bs, bs);
		bl.rightMargin = g;
		topRow.addView(back, bl);
		topRow.addView(sheet, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, bs));
		FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
		rl.setMargins(0, topIn + mg - px(6), mg - px(6), 0);
		mapBox.addView(topRow, rl);
		// v2.211 (Viorel): in portrait "＋ Parcel" stays 2 s, then shrinks to a round ＋.
		if (!land) {
			final TextView pl = plus;
			ui.postDelayed(new Runnable() {
				public void run() {
					if (!pl.isAttachedToWindow()) return;
					// v2.212 (Viorel): a drawn ＋ in the round button (the text one did not show well).
					pl.setText("");
					pl.setPadding(0, 0, 0, 0);
					pl.setMinWidth(0);
					pl.setMinimumWidth(0);
					android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[] {
							Glass.pill(Glass.disc(dark), 0, px(30), dp), new LineIcon("plus", ink) });
					int in = Math.round(fb * 0.22f);
					ld.setLayerInset(1, in, in, in, in);
					pl.setBackground(ld);
					pl.getLayoutParams().width = fb;
					pl.requestLayout();
				}
			}, 2000);
		}
		sheetPlus = plus;
		sheetBadge = back;
		sheetRow = null;
		sheetView = Tour.mark(sheet, "sheet");

		// The bubble while GPS looks for the position, under the sheet.
		LinearLayout bub = column();
		bub.setBackground(glass(px(16), 0.94f));
		bub.setPadding(px(14), px(10), px(14), px(12));
		bub.setElevation(px(6));
		bub.addView(text(Tr.t("Precise location (GPS)", "Localizare precisă (GPS)"), 16, true, ink));
		bub.addView(text(Tr.t("Locating by GPS…", "Se efectuează localizarea GPS…"), 15, false, ink), wide(4));
		bub.setVisibility(View.GONE);
		ui.removeCallbacks(hideGps);
		gpsBubble = bub;
		FrameLayout.LayoutParams ql = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
		ql.setMargins(0, topIn + mg + fb + 2 * pad + px(8), mg, 0);
		mapBox.addView(bub, ql);
	}

	/**
	 * v2.212 (Viorel): a parcel's square card of frosted glass, the same in portrait and landscape:
	 * at the top right a round eye button that opens the parcel's main screen; the name (bold, 2-3
	 * lines, left of the eye); the short coordinates as large as the width allows, just above a row
	 * of 4 small buttons: the pencil, the statistics, the bell and the red bin; under the eye, the terrain. A tap elsewhere on
	 * the card shows its corners.
	 */
	private View squareCard(final Parcels.Parcel p, int side, boolean tab, float[] fonts) {
		FrameLayout card = new FrameLayout(this);
		final boolean chosen = p.id == listOpen;
		GradientDrawable box = glass(px(18), 0.92f);
		if (chosen) box.setStroke(px(3), ink);
		card.setBackground(box);
		card.setElevation(px(3));
		int pad = px(10);
		card.setPadding(pad, pad, pad, pad);
		int inside = side - 2 * pad;
		int ic = cardIcon(inside, tab), g = px(6);
		// The eye: the parcel's main screen.
		int onP = ro.meteoalarm.android.core.Theme.onPastel(dark);
		FrameLayout eye = new FrameLayout(this);
		eye.setBackground(Glass.pill(ro.meteoalarm.android.core.Theme.pastel(dark), 0, px(30), dp));
		eye.addView(eyeIcon(onP), new FrameLayout.LayoutParams(Math.round(ic * 0.62f), Math.round(ic * 0.62f), Gravity.CENTER));
		eye.setContentDescription(Tr.t("Show weather", "Arată vremea") + ": " + p.name);
		eye.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(FarmActivity.this, "FERMIER", "arată vremea parcelei " + p.name);
				select(p.id);
			}
		});
		card.addView(eye, new FrameLayout.LayoutParams(ic, ic, Gravity.TOP | Gravity.RIGHT));
		// v3.025 (Viorel 28.12, mockup B): the Terrain window, the button under the eye.
		card.addView(terrainButton(p), terrainPlace(ic, g));
		// The coordinates, as large as fit, just above the buttons; in the chosen card (v3.021) the
		// button that opens them stands there instead.
		double[] nw = p.nw();
		TextView ct = text(nw != null ? shortCoords(nw[0], nw[1]) : shortCoords(p.lat, p.lon), 12, false, dim);
		ct.setSingleLine(true);
		ct.setIncludeFontPadding(false);
		ct.setTextSize(fonts[1] * TextSize.get(this));
		int coH = Math.round(ct.getPaint().getFontSpacing()) + px(2);
		if (chosen) {
			ct = text(Tr.t("Coordinates", "Coordonate"), 14, true, ink);
			ct.setSingleLine(true);
			ct.setGravity(Gravity.CENTER_VERTICAL);
			android.graphics.drawable.Drawable pin = new LineIcon("coords", ink);
			pin.setBounds(0, 0, px(16), px(16));
			ct.setCompoundDrawables(pin, null, null, null);
			ct.setCompoundDrawablePadding(px(4));
			ct.setPadding(px(8), 0, px(10), 0);
			ct.setBackground(Glass.pill(Glass.alpha(page, 1f), ink, px(30), dp));
			shrink(ct, inside - px(40), 14);
			coH = Math.min(px(34), (inside - ic) / 2);
			ct.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					coordsAsked(p);
				}
			});
			Tour.mark(ct, "coords");
		}
		FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(chosen ? ViewGroup.LayoutParams.WRAP_CONTENT : inside, coH, Gravity.BOTTOM | Gravity.LEFT);
		cl.bottomMargin = ic + g;
		card.addView(ct, cl);
		// The name: left of the eye, 2-3 lines, one size on every card.
		TextView name = text(p.name, 16, true, ink);
		name.setTextSize(fonts[0] * TextSize.get(this));
		name.setIncludeFontPadding(false);
		name.setMaxLines(3);
		name.setEllipsize(android.text.TextUtils.TruncateAt.END);
		if (Build.VERSION.SDK_INT >= 23) {
			name.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
			name.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
		}
		card.addView(name, new FrameLayout.LayoutParams(inside - ic - g, inside - ic - g - coH - g, Gravity.TOP | Gravity.LEFT));
		View stats = statsIcon();
		stats.setContentDescription(Tr.t("Statistics · PDF", "Statistică · PDF"));
		stats.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(FarmActivity.this, "FERMIER", "statistica parcelei " + p.name);
				openStats(p.id);
			}
		});
		View bin = binIcon(0xFFC0392B, true);
		bin.setContentDescription(Tr.t("Delete", "Șterge"));
		bin.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				askDelete(p);
			}
		});
		LinearLayout row = new LinearLayout(this);
		row.setGravity(Gravity.CENTER_VERTICAL);
		View[] bs = { pencil(p), stats, bellToggle(p), bin };
		for (int k = 0; k < bs.length; k++) {
			if (k > 0) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
			row.addView(bs[k], new LinearLayout.LayoutParams(ic, ic));
		}
		card.addView(row, new FrameLayout.LayoutParams(inside, ic, Gravity.BOTTOM | Gravity.LEFT));
		// v3.013 (Viorel 27.12): a tap on the card (away from its buttons) shows the parcel; its corners only from "Coordinates".
		card.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(FarmActivity.this, "FERMIER", "parcelă aleasă din casetă: " + p.name);
				if (chosen) focusParcel(p.id);
				else openCard(p.id);
			}
		});
		return card;
	}

	private FrameLayout.LayoutParams terrainPlace(int ic, int g) {
		FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(ic, ic, Gravity.TOP | Gravity.RIGHT);
		l.topMargin = ic + g;
		return l;
	}

	/** v3.025: a card button like the pencil's, with the mountain; opens the parcel's Terrain window over the map. */
	private View terrainButton(final Parcels.Parcel p) {
		View v = new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float s = Math.min(getWidth(), getHeight());
				pt.setColor(ink);
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(dp * 1.5f);
				c.drawRoundRect(new android.graphics.RectF(dp, dp, s - dp, s - dp), dp * 8, dp * 8, pt);
				UiKit.icon(c, "mountain", s / 2f, s / 2f, s * 0.66f, ink);
			}
		};
		v.setContentDescription(Tr.t("Terrain", "Terenul") + ": " + p.name);
		v.setOnClickListener(new View.OnClickListener() {
			public void onClick(View x) {
				Log.i(FarmActivity.this, "FERMIER", "terenul parcelei " + p.name);
				crops().terrain(p, root); // v3.030.02: the whole screen, over the map and its buttons
			}
		});
		return v;
	}

	/** Smaller text until T fits in WIDTH (with its icon and padding). */
	private void shrink(TextView t, int width, float sp) {
		Paint pt = new Paint(t.getPaint());
		float scale = TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity;
		float z = sp;
		for (; z > 9; z -= 0.5f) {
			pt.setTextSize(z * scale);
			if (pt.measureText(t.getText().toString()) <= width) break;
		}
		t.setTextSize(z * TextSize.get(this));
	}

	/** v2.211: "44.20N 27.33E", short enough for a card's row. */
	private static String shortCoords(double lat, double lon) {
		return String.format(Locale.US, "%.2f%s %.2f%s", Math.abs(lat), lat < 0 ? "S" : "N", Math.abs(lon), lon < 0 ? "W" : "E");
	}

	/** v2.211: an eye drawn in COLOR (the card's "Show weather" button). */
	private View eyeIcon(final int color) {
		return new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float w = getWidth(), h = getHeight(), cy = h / 2f;
				pt.setColor(color);
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(dp * 1.6f);
				android.graphics.Path e = new android.graphics.Path();
				e.moveTo(w * 0.06f, cy);
				e.quadTo(w / 2f, cy - h * 0.62f, w * 0.94f, cy);
				e.quadTo(w / 2f, cy + h * 0.62f, w * 0.06f, cy);
				c.drawPath(e, pt);
				pt.setStyle(Paint.Style.FILL);
				c.drawCircle(w / 2f, cy, h * 0.17f, pt);
			}
		};
	}

	/** The size of a card's buttons for INSIDE pixels of card. */
	private int cardIcon(int inside, boolean tab) {
		return Math.min(px(tab ? 34 : 30), (inside - 3 * px(6)) / 4);
	}

	/**
	 * v2.212 (Viorel): one name size for all the cards (the largest at which every name fits 3 rows
	 * left of the eye, without broken words) and the coordinates as large as the card's width allows.
	 */
	private float[] cardFonts(List<Parcels.Parcel> all, int side, boolean tab) {
		int inside = side - 2 * px(10), ic = cardIcon(inside, tab), g = px(6), w = inside - px(2), wn = inside - ic - g - px(2);
		float scale = TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity;
		TextView probe = text("", 16, true, ink), probe2 = text("", 12, false, dim);
		Paint pn = new Paint(probe.getPaint()), pc = new Paint(probe2.getPaint());
		float sc = 24;
		for (; sc > 8; sc -= 0.5f) {
			pc.setTextSize(sc * scale);
			boolean ok = true;
			for (Parcels.Parcel p : all)
				if (pc.measureText(p.nw() != null ? shortCoords(p.nw()[0], p.nw()[1]) : shortCoords(p.lat, p.lon)) > w) ok = false;
			if (ok) break;
		}
		pc.setTextSize(sc * scale);
		float nameH = inside - ic - g - (pc.getFontSpacing() + px(2)) - g;
		float sn = 24;
		for (; sn > 8; sn -= 0.5f) {
			pn.setTextSize(sn * scale);
			int lines = 1;
			for (Parcels.Parcel p : all) lines = Math.max(lines, lineCount(pn, p.name, wn));
			if (lines <= 3 && lines * pn.getFontSpacing() <= nameH) break;
		}
		return new float[] { Math.max(8, sn), Math.max(8, sc) };
	}

	/** v6.10 (Viorel): the Save button's icon: a floppy disk in the accent colour. */
	private View saveIcon() {
		return new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float s = Math.min(getWidth(), getHeight()), a = s * 0.27f, b = s - a, cut = s * 0.1f;
				float ox = (getWidth() - s) / 2f, oy = (getHeight() - s) / 2f;
				c.translate(ox, oy);
				pt.setColor(accent);
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(dp * 2f);
				pt.setStrokeJoin(Paint.Join.ROUND);
				android.graphics.Path p = new android.graphics.Path();
				p.moveTo(a, a);
				p.lineTo(b - cut, a);
				p.lineTo(b, a + cut);
				p.lineTo(b, b);
				p.lineTo(a, b);
				p.close();
				c.drawPath(p, pt);
				// The shutter at the top and the label at the bottom.
				float w = b - a;
				c.drawRect(a + w * 0.22f, a, b - w * 0.3f, a + w * 0.3f, pt);
				pt.setStyle(Paint.Style.FILL);
				c.drawRoundRect(new android.graphics.RectF(a + w * 0.18f, a + w * 0.56f, b - w * 0.18f, b - w * 0.02f), dp, dp, pt);
			}
		};
	}

	/** v5.50: the statistics button: three bars in the framed square of the pencil. */
	private View statsIcon() {
		return new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float s = Math.min(getWidth(), getHeight());
				pt.setColor(ink);
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(dp * 1.5f);
				c.drawRoundRect(new android.graphics.RectF(dp, dp, s - dp, s - dp), dp * 8, dp * 8, pt);
				pt.setStyle(Paint.Style.FILL);
				float base = s * 0.72f, bw = s * 0.12f, x0 = s * 0.27f;
				float[] hs = { 0.22f, 0.4f, 0.3f };
				for (int i = 0; i < 3; i++) {
					float x = x0 + i * bw * 1.6f;
					c.drawRect(x, base - s * hs[i], x + bw, base, pt);
				}
				pt.setStyle(Paint.Style.STROKE);
				c.drawLine(s * 0.22f, base + dp, s * 0.78f, base + dp, pt);
			}
		};
	}

	/** T's text one line in WIDTH pixels: from MAX sp down to MIN sp. */
	private void fitWidth(TextView t, int width, float max, float min) {
		Paint pt = new Paint(t.getPaint());
		float scale = TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity, z = max;
		for (; z > min; z -= 0.5f) {
			pt.setTextSize(z * scale);
			if (pt.measureText(t.getText().toString()) <= width) break;
		}
		t.setTextSize(z * TextSize.get(this));
	}

	/** v5.40 (Viorel): the card's bell: this parcel's notifications on (filled, accent) or off (outline). */
	private View bellToggle(final Parcels.Parcel p) {
		final boolean[] on = { p.alerts };
		final View v = new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float s = Math.min(getWidth(), getHeight());
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(dp * 1.5f);
				pt.setColor(on[0] ? accent : ink);
				c.drawRoundRect(new android.graphics.RectF(dp, dp, s - dp, s - dp), dp * 8, dp * 8, pt);
				float cx = s / 2f, b = s * 0.3f, top = s / 2f - b * 0.55f;
				android.graphics.Path path = new android.graphics.Path();
				path.moveTo(cx - b * 0.5f, top + b * 0.85f);
				path.cubicTo(cx - b * 0.5f, top + b * 0.1f, cx - b * 0.3f, top, cx, top);
				path.cubicTo(cx + b * 0.3f, top, cx + b * 0.5f, top + b * 0.1f, cx + b * 0.5f, top + b * 0.85f);
				path.lineTo(cx + b * 0.62f, top + b * 0.98f);
				path.lineTo(cx - b * 0.62f, top + b * 0.98f);
				path.close();
				pt.setStyle(on[0] ? Paint.Style.FILL : Paint.Style.STROKE);
				c.drawPath(path, pt);
				pt.setStyle(Paint.Style.FILL);
				c.drawCircle(cx, top + b * 1.14f, b * 0.13f, pt);
				if (!on[0]) {
					pt.setStyle(Paint.Style.STROKE);
					c.drawLine(cx - b * 0.75f, top - b * 0.1f, cx + b * 0.75f, top + b * 1.25f, pt);
				}
			}
		};
		v.setContentDescription(Tr.t("Parcel notifications", "Notificări parcelă"));
		v.setOnClickListener(new View.OnClickListener() {
			public void onClick(View x) {
				Parcels.Parcel cur = Parcels.get(FarmActivity.this, p.id);
				if (cur == null) return;
				cur.alerts = !cur.alerts;
				on[0] = cur.alerts;
				Parcels.put(FarmActivity.this, cur);
				v.invalidate();
				Log.i(FarmActivity.this, "FERMIER", "notificări parcelă " + cur.name + (cur.alerts ? " ON" : " OFF"));
				if (cur.alerts) {
					if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
						requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, ASK_NOTIFY);
					toast(cur.name + ": " + Tr.t("notifications ON (rain, wind, snow, frost, freeze, fog, freezing rain, drought).",
							"notificări PORNITE (ploaie, vânt, ninsoare, brumă, îngheț, ceață, polei, secetă)."));
				} else toast(cur.name + ": " + Tr.t("notifications OFF", "notificări OPRITE"));
			}
		});
		return v;
	}

	/** v5.40: a drawn bin (the same on every phone); FRAMED: in a rounded square, as the pencil. */
	private View binIcon(final int color, final boolean framed) {
		return binIcon(color, framed, false, 0);
	}

	/** v2.210: RESTORE: a ↺ arrow in the can instead of the ribs, and COUNT in a red dot. */
	private View binIcon(final int color, final boolean framed, final boolean restore, final int count) {
		return new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float s = Math.min(getWidth(), getHeight());
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(dp * 1.5f);
				pt.setStrokeCap(Paint.Cap.ROUND);
				pt.setColor(color);
				if (framed) c.drawRoundRect(new android.graphics.RectF(dp, dp, s - dp, s - dp), dp * 8, dp * 8, pt);
				float cx = s / 2f, w = s * (framed ? 0.36f : 0.4f), h = s * (framed ? 0.4f : 0.44f), top = s / 2f - h / 2 + s * 0.04f;
				pt.setStrokeWidth(dp * (framed ? 1.5f : 2f));
				// The lid with its handle, the can narrower at the bottom, three ribs.
				c.drawLine(cx - w * 0.62f, top, cx + w * 0.62f, top, pt);
				c.drawLine(cx - w * 0.2f, top - h * 0.12f, cx + w * 0.2f, top - h * 0.12f, pt);
				android.graphics.Path p = new android.graphics.Path();
				p.moveTo(cx - w / 2, top + h * 0.06f);
				p.lineTo(cx - w * 0.4f, top + h);
				p.lineTo(cx + w * 0.4f, top + h);
				p.lineTo(cx + w / 2, top + h * 0.06f);
				c.drawPath(p, pt);
				if (!restore) {
					for (float r : new float[] { -0.18f, 0, 0.18f }) c.drawLine(cx + w * r, top + h * 0.25f, cx + w * r * 0.85f, top + h * 0.82f, pt);
					return;
				}
				float ar = w * 0.24f, ay = top + h * 0.55f;
				android.graphics.RectF o = new android.graphics.RectF(cx - ar, ay - ar, cx + ar, ay + ar);
				c.drawArc(o, -60, 290, false, pt);
				double a = Math.toRadians(-60);
				float ex = cx + ar * (float) Math.cos(a), ey = ay + ar * (float) Math.sin(a);
				c.drawLine(ex, ey, ex - ar * 0.75f, ey - ar * 0.05f, pt);
				c.drawLine(ex, ey, ex + ar * 0.05f, ey + ar * 0.75f, pt);
				if (count > 0) {
					float br = s * 0.17f, bx = s - br - dp, by = br + dp;
					pt.setStyle(Paint.Style.FILL);
					pt.setColor(0xFFC0392B);
					c.drawCircle(bx, by, br, pt);
					pt.setColor(0xFFFFFFFF);
					pt.setTextAlign(Paint.Align.CENTER);
					pt.setTextSize(br * 1.3f);
					pt.setFakeBoldText(true);
					c.drawText(count > 9 ? "9+" : String.valueOf(count), bx, by + br * 0.45f, pt);
				}
			}
		};
	}

	/**
	 * v5.40 (Viorel): ＋ hides the cards; a square box floats in their place with the coordinates
	 * (first where the phone is, by GPS; a tap on the map moves the pin) and the name, Save and X.
	 */
	private void newParcel(final FrameLayout mapBox, final MapView m, boolean tab) {
		if (newBox != null) return;
		final boolean land = land();
		newOpen = true;
		if (cardsView != null) cardsView.setVisibility(View.GONE);
		// v5.52 (Viorel): ＋ and Parcels leave the top sheet; the box's ✕ closes it.
		if (sheetPlus != null) sheetPlus.setVisibility(View.GONE);
		if (sheetBadge != null) sheetBadge.setVisibility(View.GONE);
		if (sheetRow != null) sheetRow.setVisibility(View.GONE);
		if (sheetView != null) sheetView.invalidate();
		// v5.50: kept when the phone turns: the place (tapped or found) and the name.
		final double[] at = { newLa, newLo };
		// v6.10 (Viorel): Save (an icon) and ✕ in a floating capsule over the box's top edge, at the
		// right, the same in portrait and landscape; the box's text scrolls inside it.
		LinearLayout wrap = column();
		wrap.setGravity(Gravity.RIGHT);
		LinearLayout caps = new LinearLayout(this);
		caps.setGravity(Gravity.CENTER_VERTICAL);
		caps.setBackground(glass(px(28), 0.9f));
		caps.setElevation(px(5));
		caps.setPadding(px(6), px(6), px(6), px(6));
		int bs = px(tab ? 48 : 44);
		View save = saveIcon();
		save.setBackground(Glass.pill(Glass.disc(dark), 0, bs / 2, dp));
		save.setContentDescription(Tr.t("Save", "Salvează"));
		caps.addView(save, new LinearLayout.LayoutParams(bs, bs));
		TextView x = text("✕", 19, true, ink);
		x.setGravity(Gravity.CENTER);
		x.setBackground(Glass.pill(Glass.disc(dark), 0, bs / 2, dp));
		LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(bs, bs);
		xl.leftMargin = px(8);
		caps.addView(x, xl);
		LinearLayout.LayoutParams capl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		capl.bottomMargin = px(8);
		wrap.addView(caps, capl);
		LinearLayout box = column();
		box.setBackground(glass(px(20), 0.88f));
		box.setElevation(px(5));
		box.setPadding(px(16), px(12), px(16), px(12));
		ScrollView sc = new ScrollView(this);
		sc.setVerticalScrollBarEnabled(true);
		sc.setScrollbarFadingEnabled(false);
		LinearLayout body = column();
		// v1.520 (Viorel): the name on top (no title), then + Point and Circle, then the texts.
		final EditText nameIn = new EditText(this);
		nameIn.setSingleLine(true);
		nameIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		nameIn.setHint(Tr.t("Name, e.g. parcel 96/5", "Nume, ex. parcela 96/5"));
		nameIn.setTextColor(ink);
		nameIn.setHintTextColor(dim);
		nameIn.setTextSize(tab ? 19 : 18);
		nameIn.setTypeface(Fonts.bold(nameIn.getContext()));
		nameIn.setText(newName);
		nameIn.addTextChangedListener(new android.text.TextWatcher() {
			public void beforeTextChanged(CharSequence c, int a, int b, int d) {
			}

			public void onTextChanged(CharSequence c, int a, int b, int d) {
			}

			public void afterTextChanged(android.text.Editable e) {
				newName = e.toString();
			}
		});
		body.addView(nameIn);
		// v6.10 (Viorel): up to 3 more points, or the points evenly on a circle.
		LinearLayout tools = new LinearLayout(this);
		tools.setGravity(Gravity.CENTER_VERTICAL);
		TextView addPt = text(Tr.t("+ Point", "+ Punct"), 14, true, ink);
		TextView circ = text(Tr.t("Circle", "Cerc"), 14, true, ink);
		for (TextView t : new TextView[] { addPt, circ }) {
			t.setGravity(Gravity.CENTER);
			t.setPadding(px(14), 0, px(14), 0);
			t.setBackground(Glass.pill(Glass.disc(dark), 0, px(17), dp));
			LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(34));
			tl.rightMargin = px(8);
			tools.addView(t, tl);
		}
		body.addView(tools, wide(6));
		final TextView where = text(Tr.t("Looking for the position (GPS)…", "Caut poziția (GPS)…"), 15, true, ink);
		body.addView(where, wide(10));
		body.addView(TextSize.fixed(text(Tr.t("Tap the map to move the pin.", "Atinge harta ca să muți acul."), 13, false, dim), 13), wide(2));
		final TextView cornInfo = TextSize.fixed(text("", 13, false, dim), 13);
		body.addView(cornInfo, wide(4));
		final TextView toolHint = TextSize.fixed(text(Tr.t("A long press on a point deletes it (4 to 7 points).", "Apăsarea lungă pe un punct îl șterge (între 4 și 7 puncte)."), 12, false, dim), 12);
		body.addView(toolHint, wide(4));
		newTools = new View[] { tools, toolHint };
		sc.addView(body);
		box.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		wrap.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		int side = Math.min(px(tab ? 360 : 300), getResources().getDisplayMetrics().widthPixels - px(24));
		FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(side, ViewGroup.LayoutParams.WRAP_CONTENT, land ? Gravity.TOP | Gravity.RIGHT : Gravity.BOTTOM | Gravity.RIGHT);
		int mg = px(12), fb = px(tab ? 46 : 42);
		// Landscape: under the top sheet; portrait: at the bottom, never under the top sheet.
		bl.setMargins(mg, land ? topIn + mg + fb + 2 * px(6) + px(8) : px(tab ? 130 : 120), mg, land ? px(HelpButton.ROOM) : mg + px(14) + px(10));
		mapBox.addView(wrap, bl);
		newBox = wrap;
		wrap.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
				if (b - t != ob - ot) v.post(new Runnable() {
					public void run() {
						listScalePlace();
					}
				});
			}
		});
		Tour.mark(box, "newbox");
		Tour.mark(caps, "newcaps");
		toolsShow();
		addPt.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				addPoint(m, cornInfo);
			}
		});
		circ.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (newCorners == null) return;
				newCircle = true;
				newCorners = circle(newCorners, Math.max(5, newCorners.length / 2));
				m.setCorners(newCorners, cornersCb(m, cornInfo));
				cornInfo.setText(Tr.t("The points stand evenly on a circle; move them with a finger if needed.", "Punctele stau la distanțe egale pe un cerc; mută-le cu degetul dacă e nevoie."));
				Log.i(FarmActivity.this, "FERMIER", "cerc cu " + newCorners.length / 2 + " puncte");
			}
		});
		final Runnable put = new Runnable() {
			public void run() {
				newLa = at[0];
				newLo = at[1];
				m.setMark(at[0], at[1]);
				where.setText(coords(at[0], at[1]));
				newCorners = null;
				findCorners(m, at, cornInfo);
			}
		};
		newFind = new Runnable() {
			public void run() {
				if (!Double.isNaN(at[0])) findCorners(m, at, cornInfo);
			}
		};
		m.setOnMapTap(new MapView.MapTap() {
			public void at(double la, double lo) {
				at[0] = la;
				at[1] = lo;
				newGps = null;
				newTapped = true;
				if (newEditId >= 0) {
					// v2.022: an existing parcel: only the pin (the weather's place) moves, the points stay.
					newLa = la;
					newLo = lo;
					m.setMark(la, lo);
					where.setText(coords(la, lo));
					return;
				}
				put.run();
			}
		});
		// The phone's position: at once the last one known, then GPS when it answers (unless the map was tapped).
		if (!Double.isNaN(at[0])) {
			// Turned screen: the corners found (or moved) stay.
			double[] kept = newCorners;
			newLa = at[0];
			newLo = at[1];
			m.setMark(at[0], at[1]);
			where.setText(coords(at[0], at[1]));
			if (kept != null) {
				newCorners = kept;
				m.setCorners(kept, cornersCb(m, cornInfo));
				cornInfo.setText(Tr.t("The parcel's corners: move them with a finger if needed.", "Colțurile parcelei: mută-le cu degetul dacă e nevoie."));
			} else findCorners(m, at, cornInfo);
		}
		else {
			// v1.520 (Viorel): the pin in the middle of the map in sight; GPS only on its button.
			at[0] = m.lat();
			at[1] = m.lon();
			put.run();
		}
		if (newEditId >= 0) {
			final View bx = wrap;
			bx.post(new Runnable() {
				public void run() {
					// v2.022: the whole parcel in the part of the map the box leaves free.
					if (land) m.fitCorners(newCorners, at[0], at[1], px(70), px(80), bx.getWidth() + px(36), px(24));
					else m.fitCorners(newCorners, at[0], at[1], px(70), px(tab ? 140 : 130), px(24), bx.getHeight() + px(30));
				}
			});
		}
		newGps = newEditId >= 0 ? null : new Runnable() {
			public void run() {
				if (Double.isNaN(meLa)) return;
				at[0] = meLa;
				at[1] = meLo;
				put.run();
				m.center(meLa, meLo);
			}
		};
		centerMe = false;
		x.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				closeNew();
			}
		});
		save.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				String n = nameIn.getText().toString().trim();
				if (Double.isNaN(at[0])) {
					toast(Tr.t("No place yet: wait for the GPS or tap the map.", "Încă nu e un loc: așteaptă GPS-ul sau atinge harta."));
					return;
				}
				if (n.length() == 0) {
					nameIn.setError(Tr.t("Give the parcel a name", "Dă un nume parcelei"));
					nameIn.requestFocus();
					return;
				}
				if (newEditId >= 0) {
					Parcels.Parcel q = Parcels.get(FarmActivity.this, newEditId);
					if (q != null) {
						boolean moved = Math.abs(q.lat - at[0]) > 0.003 || Math.abs(q.lon - at[1]) > 0.003;
						q.name = n;
						q.lat = at[0];
						q.lon = at[1];
						if (newCorners != null) q.corners = newCorners.clone();
						Parcels.put(FarmActivity.this, q);
						Log.i(FarmActivity.this, "FERMIER", "colțuri salvate: " + n + " " + coords(q.lat, q.lon));
						toast(Tr.t("Saved: ", "Salvată: ") + n);
						if (moved) {
							Fetcher.prefs(FarmActivity.this).edit().putLong("pf_" + q.id, 0).putLong("pmf_" + q.id, 0).apply();
							fetchNow(q);
						}
						listLat = Double.NaN;
					}
					editAgain();
					return;
				}
				Parcels.Parcel p = new Parcels.Parcel();
				p.id = System.currentTimeMillis();
				p.name = n;
				p.lat = at[0];
				p.lon = at[1];
				p.corners = newCorners;
				Parcels.put(FarmActivity.this, p);
				Log.i(FarmActivity.this, "FERMIER", "parcelă salvată: " + n + " " + coords(p.lat, p.lon));
				hideKeys(nameIn);
				toast(Tr.t("Saved: ", "Salvată: ") + n);
				fetchNow(p);
				listLat = Double.NaN;
				newGps = null;
				newReset();
				home();
			}
		});
	}

	/** v2.022: the parcel whose points the box changes (from its edit page); -1: a new parcel. */
	private long newEditId = -1;

	/** v2.022: back to the edit page of the parcel the box was changing. */
	private void editAgain() {
		long id = newEditId;
		newEditId = -1;
		newGps = null;
		newReset();
		hideKeys(root);
		editor = null;
		showEdit(Parcels.get(this, id));
	}

	/** While the new parcel's box is open: what to do when GPS finds the position (null: nothing). */
	private Runnable newGps;

	/** Closes the new parcel's box: the cards come back. */
	private boolean closeNew() {
		if (newBox == null) return false;
		if (newEditId >= 0) {
			editAgain();
			return true;
		}
		newGps = null;
		newReset();
		hideKeys(newBox);
		showList();
		return true;
	}

	/** v6.00: the new parcel's corners (kept when the screen turns) and the look for them again. */
	private double[] newCorners;
	/** v2.001: the map page moves an existing parcel's corners (in newCorners), of parcel mapCornersId. */
	private boolean mapCorners;
	private long mapCornersId = -1;
	private Runnable newFind;
	private int findRun;

	/** v6.10: the points made evenly on a circle (until one is moved by hand). */
	private boolean newCircle;
	/** v6.10: "+ Point", "Circle" and their hint, shown only with corners. */
	private View[] newTools;

	private void toolsShow() {
		if (newTools == null) return;
		for (View v : newTools) v.setVisibility(newCorners != null ? View.VISIBLE : View.GONE);
	}

	private MapView.CornersMoved cornersCb(final MapView m, final TextView info) {
		toolsShow();
		return new MapView.CornersMoved() {
			public void moved(double[] c) {
				newCorners = c;
				newCircle = false;
				Log.i(FarmActivity.this, "FERMIER", "colț mutat");
			}

			public void longPressed(int k) {
				if (newCorners == null) return;
				int n = newCorners.length / 2;
				if (n <= 4) {
					toast(Tr.t("A parcel keeps at least 4 points.", "O parcelă păstrează cel puțin 4 puncte."));
					return;
				}
				double[] c = new double[2 * (n - 1)];
				for (int i = 0, j = 0; i < n; i++) if (i != k) {
					c[2 * j] = newCorners[2 * i];
					c[2 * j + 1] = newCorners[2 * i + 1];
					j++;
				}
				newCorners = newCircle ? circle(c, n - 1) : c;
				m.setCorners(newCorners, this);
				Log.i(FarmActivity.this, "FERMIER", "punct șters (" + (n - 1) + " puncte)");
			}
		};
	}

	/**
	 * v6.10 (Viorel): one more point (at most 7): in the middle of the longest side, or, on a
	 * circle, all of them again evenly on it.
	 */
	private void addPoint(MapView m, TextView info) {
		double[] c = newCorners;
		if (c == null) return;
		int n = c.length / 2;
		if (n >= 7) {
			toast(Tr.t("At most 7 points.", "Cel mult 7 puncte."));
			return;
		}
		if (newCircle) newCorners = circle(c, n + 1);
		else {
			double cos = Math.cos(Math.toRadians(c[0]));
			int best = 0;
			double bl = -1;
			for (int k = 0; k < n; k++) {
				int q = (k + 1) % n;
				double d = Math.hypot(c[2 * q] - c[2 * k], (c[2 * q + 1] - c[2 * k + 1]) * cos);
				if (d > bl) {
					bl = d;
					best = k;
				}
			}
			int q = (best + 1) % n;
			double[] r = new double[2 * (n + 1)];
			for (int k = 0, j = 0; k < n; k++) {
				r[2 * j] = c[2 * k];
				r[2 * j + 1] = c[2 * k + 1];
				j++;
				if (k == best) {
					r[2 * j] = (c[2 * k] + c[2 * q]) / 2;
					r[2 * j + 1] = (c[2 * k + 1] + c[2 * q + 1]) / 2;
					j++;
				}
			}
			newCorners = r;
		}
		m.setCorners(newCorners, cornersCb(m, info));
		Log.i(FarmActivity.this, "FERMIER", "punct adăugat (" + newCorners.length / 2 + " puncte)");
	}

	/**
	 * v6.10: N points evenly on the circle round the middle of C (its radius the points' mean
	 * distance), the first where C's first point is, clockwise like the corners.
	 */
	static double[] circle(double[] c, int n) {
		int m = c.length / 2;
		double la = 0, lo = 0;
		for (int k = 0; k < m; k++) {
			la += c[2 * k];
			lo += c[2 * k + 1];
		}
		la /= m;
		lo /= m;
		double cos = Math.cos(Math.toRadians(la)), r = 0;
		for (int k = 0; k < m; k++) r += Math.hypot(c[2 * k] - la, (c[2 * k + 1] - lo) * cos);
		r /= m;
		double a0 = Math.atan2(c[0] - la, (c[1] - lo) * cos);
		double[] o = new double[2 * n];
		for (int k = 0; k < n; k++) {
			double a = a0 - 2 * Math.PI * k / n;
			o[2 * k] = la + r * Math.sin(a);
			o[2 * k + 1] = lo + r * Math.cos(a) / cos;
		}
		return o;
	}

	/**
	 * v6.00 (Viorel): in the satellite view, the corners of the field around the pin, guessed from
	 * the picture (FieldFind); when nothing stands out, a square around the pin; the farmer moves
	 * them with a finger. In the map view no corners.
	 */
	private void findCorners(final MapView m, final double[] at, final TextView info) {
		final int run = ++findRun;
		if (m.style() != 1) {
			newCorners = null;
			m.setCorners(null, null);
			toolsShow();
			info.setText(Tr.t("For the parcel's corners choose the satellite view (the globe button).", "Pentru colțurile parcelei alege vederea din satelit (butonul glob)."));
			return;
		}
		info.setText(Tr.t("Looking for the parcel's edges…", "Caut marginile parcelei…"));
		m.setCorners(null, null);
		newCorners = null;
		toolsShow();
		if (m.zoom() < 16) m.setZoom(16);
		m.center(at[0], at[1]);
		final int[] tries = { 0 };
		final boolean[] zoomedOut = { false };
		ui.postDelayed(new Runnable() {
			public void run() {
				if (run != findRun || newBox == null) return;
				final float sc = 0.5f;
				final android.graphics.Bitmap b = m.bareShot(sc);
				if (b == null && ++tries[0] < 20) {
					ui.postDelayed(this, 400);
					return;
				}
				final Runnable again = this;
				final float[] pin = m.pixelOf(at[0], at[1]);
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
						ui.post(new Runnable() {
							public void run() {
								if (run != findRun || newBox == null) return;
								if (q == null && !zoomedOut[0] && m.zoom() > 14) {
									// Maybe larger than the screen: once more, one step out.
									zoomedOut[0] = true;
									tries[0] = 0;
									m.setZoom(m.zoom() - 1);
									m.center(at[0], at[1]);
									ui.postDelayed(again, 600);
									return;
								}
								double[] c = new double[8];
								if (q != null) {
									for (int k = 0; k < 4; k++) {
										double[] ll = m.latLonAt(q[2 * k] / sc, q[2 * k + 1] / sc);
										c[2 * k] = ll[0];
										c[2 * k + 1] = ll[1];
									}
									info.setText(Tr.t("The parcel's corners: move them with a finger if needed.", "Colțurile parcelei: mută-le cu degetul dacă e nevoie."));
									Log.i(FarmActivity.this, "FERMIER", "colțuri găsite din satelit");
								} else {
									// At least 40 m around the pin; v6.10: and at least a sixth of the screen, so
									// the 4 handles stand apart (Viorel: they were one yellow knot).
									double dla = 40 / 111320.0, dlo = dla / Math.cos(Math.toRadians(at[0]));
									float[] p0 = m.pixelOf(at[0], at[1]), p1 = m.pixelOf(at[0] + dla, at[1]);
									float half = Math.max(Math.abs(p1[1] - p0[1]), Math.min(m.getWidth(), m.getHeight()) / 6f);
									c = new double[8];
									float[][] sq = { { -half, -half }, { half, -half }, { half, half }, { -half, half } };
									for (int k = 0; k < 4; k++) {
										double[] ll = m.latLonAt(p0[0] + sq[k][0], p0[1] + sq[k][1]);
										c[2 * k] = ll[0];
										c[2 * k + 1] = ll[1];
									}
									info.setText(Tr.t("The edges do not stand out: move the corners with a finger.", "Marginile nu se văd clar: mută colțurile cu degetul."));
									Log.i(FarmActivity.this, "FERMIER", "colțurile nu s-au găsit; pătrat în jurul acului");
								}
								newCorners = c;
								newCircle = false;
								m.setCorners(c, cornersCb(m, info));
							}
						});
					}
				}.start();
			}
		}, 500);
	}

	private void newReset() {
		newCorners = null;
		newCircle = false;
		newTools = null;
		newFind = null;
		findRun++;
		newOpen = false;
		newTapped = false;
		newLa = newLo = Double.NaN;
		newName = "";
	}

	private void hideKeys(View v) {
		android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
		if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
	}

	/**
	 * v5.40 (Viorel): the bin: a floating window with the deleted parcels, the newest on top,
	 * scrolling when many; the round button restores one (a parcel with the same name: a new name
	 * or replace it). Empty: a note says so.
	 */
	private void showBin() {
		final List<Parcels.Binned> bin = Parcels.bin(this);
		Log.i(this, "FERMIER", "coșul de parcele (" + bin.size() + ")");
		if (bin.isEmpty()) {
			toast(Tr.t("The bin is empty.", "Coșul este gol."));
			return;
		}
		final boolean tab = TextSize.tablet(this);
		final FrameLayout scrim = new FrameLayout(this);
		scrim.setBackgroundColor(0x33000000);
		scrim.setClickable(true);
		final LinearLayout win = column();
		win.setBackground(Glass.pill(Glass.alpha(page, 0.97f), Glass.edge(dark), px(22), dp));
		win.setElevation(px(8));
		win.setPadding(px(18), px(14), px(18), px(16));
		win.setClickable(true);
		LinearLayout head = new LinearLayout(this);
		head.setGravity(Gravity.CENTER_VERTICAL);
		LinearLayout ht = column();
		ht.addView(text(Tr.t("Bin", "Coș de gunoi"), tab ? 20 : 18, true, ink));
		ht.addView(TextSize.fixed(text(Tr.t("Deleted parcels are kept 15 days.", "Parcelele șterse se păstrează 15 zile."), 13, false, dim), 13));
		head.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		TextView x = text("✕", 18, true, ink);
		x.setGravity(Gravity.CENTER);
		x.setBackground(Glass.pill(Glass.disc(dark), 0, px(18), dp));
		head.addView(SheetHelp.tourButton(this, dark, Tr.t("Bin", "Coș de gunoi"), SheetHelp.bin(), WinTours.bin()), 1);
		head.addView(x, new LinearLayout.LayoutParams(px(36), px(36)));
		win.addView(head);
		LinearLayout list = column();
		Tour.mark(list, "bin_list");
		int line = ro.meteoalarm.android.core.Theme.grid(dark);
		java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US);
		for (int k = 0; k < bin.size(); k++) {
			final Parcels.Binned b = bin.get(k);
			if (k > 0) {
				View sep = new View(this);
				sep.setBackgroundColor(line);
				list.addView(sep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1))));
			}
			LinearLayout row = new LinearLayout(this);
			row.setGravity(Gravity.CENTER_VERTICAL);
			row.setPadding(0, px(8), 0, px(8));
			LinearLayout t = column();
			TextView nm = text(b.p.name, 16, true, ink);
			nm.setMaxLines(2);
			nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
			t.addView(nm);
			long left = Math.max(1, (Parcels.BIN_MS - (System.currentTimeMillis() - b.at) + 86399999L) / 86400000L);
			t.addView(text(Tr.t("deleted ", "ștearsă ") + df.format(new java.util.Date(b.at)) + " · " + left + Tr.t(" days left", " zile rămase"), 12, false, dim));
			row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
			View rb = restoreIcon();
			rb.setContentDescription(Tr.t("Restore", "Restaurează"));
			rb.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					restoreAsk(b.p, b.p.name, scrim);
				}
			});
			LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(px(40), px(40));
			rl.leftMargin = px(10);
			row.addView(rb, rl);
			list.addView(row);
		}
		ScrollView sv = new ScrollView(this);
		sv.addView(list);
		int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.6f);
		list.measure(View.MeasureSpec.makeMeasureSpec(px(300), View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
		win.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.min(maxH, list.getMeasuredHeight() + px(4))));
		int w = Math.min(px(tab ? 460 : 380), getResources().getDisplayMetrics().widthPixels - px(32));
		scrim.addView(win, new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
		// v3.030.06: sideways on a phone, while a tour runs the window keeps to the left column
		final int wide = w;
		scrim.setTag(new UiKit.Turn() {
			public void turned() {
				boolean b = Tour.besideW() > 0;
				FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(b ? Math.min(wide, Tour.besideW() - px(8)) : wide, ViewGroup.LayoutParams.WRAP_CONTENT, b ? Gravity.CENTER_VERTICAL | Gravity.LEFT : Gravity.CENTER);
				wl.leftMargin = Tour.insetLeft();
				win.setLayoutParams(wl);
			}
		});
		View.OnClickListener close = new View.OnClickListener() {
			public void onClick(View v) {
				root.removeView(scrim);
				if (overlay == scrim) overlay = null;
			}
		};
		x.setOnClickListener(close);
		scrim.setOnClickListener(close);
		root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		overlay = scrim;
	}

	/** A round restore button: an arrow turning back. */
	private View restoreIcon() {
		View v = new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float s = Math.min(getWidth(), getHeight()), cx = s / 2f, cy = s / 2f;
				pt.setStyle(Paint.Style.FILL);
				pt.setColor(accent);
				c.drawCircle(cx, cy, s / 2f - dp, pt);
				pt.setColor(dark ? page : 0xFFFFFFFF);
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(dp * 2f);
				pt.setStrokeCap(Paint.Cap.ROUND);
				float r = s * 0.22f;
				c.drawArc(new android.graphics.RectF(cx - r, cy - r, cx + r, cy + r), 200, 280, false, pt);
				// The arrow head at the arc's start (upper left).
				double a = Math.toRadians(200);
				float ax = cx + (float) (r * Math.cos(a)), ay = cy + (float) (r * Math.sin(a));
				pt.setStyle(Paint.Style.FILL);
				android.graphics.Path p = new android.graphics.Path();
				p.moveTo(ax - s * 0.1f, ay - s * 0.02f);
				p.lineTo(ax + s * 0.06f, ay - s * 0.1f);
				p.lineTo(ax + s * 0.03f, ay + s * 0.08f);
				p.close();
				c.drawPath(p, pt);
			}
		};
		return v;
	}

	/**
	 * Restores parcel P as NAME; when a parcel with that name exists, asks: a new name or replace
	 * it (the replaced one goes to the bin).
	 */
	private void restoreAsk(final Parcels.Parcel p, String name, final View scrim) {
		final Parcels.Parcel same = Parcels.named(this, name);
		if (same == null) {
			restoreNow(p, name, null, scrim);
			return;
		}
		final EditText in = new EditText(this);
		in.setSingleLine(true);
		in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		in.setText(name);
		in.setTextColor(ink);
		in.setSelectAllOnFocus(true);
		LinearLayout box = column();
		box.setPadding(px(22), px(4), px(22), 0);
		box.addView(text(Tr.t("A parcel with this name already exists. Give a new name, or replace the parcel saved now.",
				"Există deja o parcelă cu acest nume. Dă un nume nou sau înlocuiește parcela salvată acum."), 15, false, ink));
		box.addView(in, wide(8));
		AlertDialog.Builder d = dialog();
		d.setTitle(p.name);
		d.setView(box);
		d.setPositiveButton(Tr.t("New name", "Nume nou"), new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface di, int w) {
				String n = in.getText().toString().trim();
				if (n.length() == 0) n = p.name;
				restoreAsk(p, n, scrim);
			}
		});
		d.setNeutralButton(Tr.t("Replace", "Înlocuiește"), new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface di, int w) {
				restoreNow(p, same.name, same, scrim);
			}
		});
		d.setNegativeButton(Tr.t("Cancel", "Anulează"), null);
		Dlg.show(d);
	}

	private void restoreNow(Parcels.Parcel p, String name, Parcels.Parcel replaced, View scrim) {
		Parcels.Parcel back = Parcels.restore(this, p.id, name, replaced);
		if (back == null) return;
		Log.i(this, "FERMIER", "parcelă restaurată: " + name + (replaced != null ? " (a înlocuit-o pe cea salvată)" : ""));
		toast(Tr.t("Restored: ", "Restaurată: ") + name);
		root.removeView(scrim);
		overlay = null;
		listLat = Double.NaN;
		fetchNow(back);
		refreshPage();
	}

	/** Two views side by side with GAP between them (the tablet's 2 columns of cards). */
	private LinearLayout pairGap(View a, View b, int gap) {
		LinearLayout row = new LinearLayout(this);
		LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
		la.rightMargin = gap / 2;
		row.addView(a, la);
		LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
		lb.leftMargin = gap - gap / 2;
		row.addView(b != null ? b : new View(this), lb);
		return row;
	}

	/**
	 * A parcel's card on the list: the name (2 lines at most), the coordinates, the weather now in
	 * 2 lines ("temp · wind" / "rain · soil"), or one value per line when STACKED (tablet landscape),
	 * as big as the card allows; a tap shows the parcel on the main screen, the pencil edits it.
	 */
	private View listCard(final Parcels.Parcel p, boolean stacked) {
		LinearLayout card = column();
		card.setBackground(frame(this.card, 14));
		card.setPadding(px(14), px(10), px(14), px(12));
		float small = nameLines(card, p, "", pencil(p));
		long f = Parcels.fetched(this, p.id);
		Farm.Data d = Parcels.data(this, p.id);
		if (d != null) {
			int i = d.nowIndex(ro.meteoalarm.android.core.Crops.now());
			if (i >= 0) {
				String t = Tr.t("temp: ", "temp: ") + deg(d.temp[i]), w = Tr.t("wind ", "vânt ") + dir8(d.dir[i]) + " " + kmh(d.wind[i]);
				String r = Tr.t("rain ", "ploaie ") + pct(d.prob[i]), s = Tr.t("soil ", "sol ") + soil(d.soilM[i]);
				String[] lines = stacked ? new String[] { t, w, r, s } : new String[] { t + " · " + w, r + " · " + s };
				float sp = fitSp(cardInner(), lines) / TextSize.get(this);
				small = Math.min(small, sp);
				for (int k = 0; k < lines.length; k++) {
					TextView tv = text(lines[k], sp, false, ink);
					tv.setSingleLine(true);
					card.addView(tv, wide(k == 0 ? 4 : 0));
				}
			}
		}
		if (stacked) {
			View fill = new View(this);
			card.addView(fill, new LinearLayout.LayoutParams(1, 0, 1));
		}
		// v3.32 (Viorel): the notifications are switched from the bell button on the map; the card
		// keeps only when it was updated (it was too tall in landscape).
		// v3.50 (Viorel): "updated" the smallest text of the card, 1 point under the smallest other one.
		if (d != null && f > 0) {
			TextView up = text(Tr.t("updated ", "actualizat ") + time(f), Math.max(9, small - 1), false, dim);
			up.setSingleLine(true);
			card.addView(up, wide(2));
		}
		card.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Log.i(FarmActivity.this, "FERMIER", "parcelă aleasă pentru ecranul principal: " + p.name);
				select(p.id);
			}
		});
		return card;
	}

	/** A box drawn the same in every language (v3.32, Viorel): X when ON, empty when OFF. */
	private View tickBox(final boolean[] on) {
		View v = new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float w = dp * 2, s = Math.min(getWidth(), getHeight()), x0 = (getWidth() - s) / 2f, y0 = (getHeight() - s) / 2f;
				pt.setColor(ink);
				pt.setStyle(Paint.Style.STROKE);
				pt.setStrokeWidth(w);
				pt.setStrokeCap(Paint.Cap.ROUND);
				c.drawRoundRect(new android.graphics.RectF(x0 + w, y0 + w, x0 + s - w, y0 + s - w), dp * 3, dp * 3, pt);
				if (on[0]) {
					float in = s * 0.27f;
					c.drawLine(x0 + in, y0 + in, x0 + s - in, y0 + s - in, pt);
					c.drawLine(x0 + s - in, y0 + in, x0 + in, y0 + s - in, pt);
				}
			}
		};
		return v;
	}

	/** The bell button of the Parcels map (v3.32, drawn). */
	private View bell() {
		return new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				float w = getWidth(), h = getHeight(), cx = w / 2f, s = Math.min(w, h) * 0.5f, top = h / 2f - s * 0.55f;
				pt.setColor(ink);
				pt.setStyle(Paint.Style.FILL);
				android.graphics.Path p = new android.graphics.Path();
				p.moveTo(cx - s * 0.5f, top + s * 0.85f);
				p.cubicTo(cx - s * 0.5f, top + s * 0.1f, cx - s * 0.3f, top, cx, top);
				p.cubicTo(cx + s * 0.3f, top, cx + s * 0.5f, top + s * 0.1f, cx + s * 0.5f, top + s * 0.85f);
				p.lineTo(cx + s * 0.62f, top + s * 0.98f);
				p.lineTo(cx - s * 0.62f, top + s * 0.98f);
				p.close();
				c.drawPath(p, pt);
				c.drawCircle(cx, top + s * 1.12f, s * 0.13f, pt);
				c.drawCircle(cx, top - s * 0.06f, s * 0.08f, pt);
			}
		};
	}

	/**
	 * v3.32 (Viorel): "Parcel notifications": every parcel with its box (X: ON), scrolling; No
	 * leaves everything as it was, Yes keeps the ticks. ON = all the parcel's notifications (rain,
	 * wind, snow, frost, freeze, fog, freezing rain, drought), in farmer mode.
	 */
	private void parcelNotify() {
		final List<Parcels.Parcel> all = Parcels.sorted(this);
		Log.i(this, "FERMIER", "fereastra Notificări parcele");
		if (all.isEmpty()) {
			toast(Tr.t("No parcel saved yet.", "Nicio parcelă salvată încă."));
			return;
		}
		final boolean[][] on = new boolean[all.size()][];
		LinearLayout list = column();
		list.setPadding(px(20), px(6), px(20), px(6));
		int line = ro.meteoalarm.android.core.Theme.grid(dark);
		for (int k = 0; k < all.size(); k++) {
			final Parcels.Parcel p = all.get(k);
			on[k] = new boolean[] { p.alerts };
			final boolean[] mine = on[k];
			if (k > 0) {
				View sep = new View(this);
				sep.setBackgroundColor(line);
				list.addView(sep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1))));
			}
			LinearLayout row = new LinearLayout(this);
			row.setGravity(Gravity.CENTER_VERTICAL);
			row.setMinimumHeight(px(52));
			TextView name = text(p.name, 16, false, ink);
			name.setMaxLines(2);
			name.setEllipsize(android.text.TextUtils.TruncateAt.END);
			row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
			final View box = tickBox(mine);
			LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(px(26), px(26));
			bl.leftMargin = px(12);
			row.addView(box, bl);
			row.setBackgroundResource(android.R.drawable.list_selector_background);
			row.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					mine[0] = !mine[0];
					box.invalidate();
				}
			});
			list.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		ScrollView sv = new ScrollView(this);
		sv.addView(list);
		AlertDialog.Builder d = dialog();
		// v3.50 (Viorel): "Select notification", Cancel / OK (OK in every language).
		d.setTitle(Tr.t("Select notification", "Selectare notificare"));
		d.setView(sv);
		d.setNegativeButton(Tr.t("Cancel", "Anulare"), null);
		d.setPositiveButton("OK", new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface di, int w) {
				boolean any = false;
				StringBuilder log = new StringBuilder();
				for (int k = 0; k < all.size(); k++) {
					Parcels.Parcel cur = Parcels.get(FarmActivity.this, all.get(k).id);
					if (cur == null) continue;
					if (on[k][0]) any = true;
					log.append(cur.name).append(on[k][0] ? " ON; " : " OFF; ");
					if (cur.alerts == on[k][0]) continue;
					cur.alerts = on[k][0];
					Parcels.put(FarmActivity.this, cur);
				}
				Log.i(FarmActivity.this, "FERMIER", "notificări parcele: " + log);
				if (any) {
					if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
						requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, ASK_NOTIFY);
					toast(Tr.t("Parcel notifications ON for the parcels ticked: rain, wind, snow, frost, freeze, fog, freezing rain, drought.",
							"Notificări PORNITE pentru parcelele bifate: ploaie, vânt, ninsoare, brumă, îngheț, ceață, polei, secetă."));
				} else toast(Tr.t("Parcel notifications OFF", "Notificările parcelelor sunt OPRITE"));
			}
		});
		Dlg.show(d);
	}

	/** "Edit" (v2.80): the parcels; a tap opens one for editing its name and its place. */
	private void showEditList() {
		scr("edit");
		bandOn(false);
		LinearLayout col = pageOf(Tr.t("Edit", "Editare"));
		col.addView(text(Tr.t("Tap the parcel to edit: its name and the pin on the map.", "Atinge parcela de editat: numele și acul pe hartă."), 15, false, dim), wide(8));
		List<View> cards = new java.util.ArrayList<View>();
		for (final Parcels.Parcel p : Parcels.sorted(this)) {
			LinearLayout card = column();
			card.setBackground(frame(this.card, 14));
			card.setPadding(px(14), px(10), px(14), px(12));
			nameLines(card, p, "", null);
			card.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					edit(p);
				}
			});
			cards.add(card);
		}
		addGrid(col, cards, 12, 12);
	}

	// --- The phone's position -------------------------------------------------------------------

	/** "Save the place here": the phone's position, then the map with the pin there and a name. */
	private void saveHere() {
		Log.i(this, "FERMIER", "salvează locul aici");
		afterLoc = new Runnable() {
			public void run() {
				findMe(true);
			}
		};
		if (!Locator.allowed(this)) {
			requestPermissions(new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION }, ASK_LOC);
			return;
		}
		afterLoc.run();
	}

	@Override
	public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
		if (code == ASK_LOC) {
			if (Locator.allowed(this) && afterLoc != null) afterLoc.run();
			else {
				if (gpsBubble != null) gpsBubble.setVisibility(View.GONE);
				toast(Tr.t("Without location the place can only be chosen on the map.", "Fără localizare, locul se poate alege doar pe hartă."));
			}
		} else if (code == ASK_NOTIFY && !Notifier.allowed(this))
			toast(Tr.t("The phone does not allow notifications for the app: the alerts cannot be shown.", "Telefonul nu permite notificări aplicației: alertele nu pot fi afișate."));
	}

	/**
	 * Looks for the phone's position (GPS first, it is the most precise; 40 s at most). NEW: then the
	 * map for a new parcel; else the map's blue dot and its middle.
	 */
	@SuppressWarnings("MissingPermission")
	private void findMe(final boolean isNew) {
		stopLoc();
		lm = (LocationManager) getSystemService(LOCATION_SERVICE);
		if (lm == null) return;
		if (isNew && status != null) {
			status.setText(Tr.t("Looking for the position (GPS)… stay outside, on the parcel.", "Caut poziția (GPS)… stai afară, pe parcelă."));
			status.setVisibility(View.VISIBLE);
		}
		Location best = null;
		try {
			for (String p : lm.getAllProviders()) {
				Location l = lm.getLastKnownLocation(p);
				if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
			}
		} catch (SecurityException e) {
			// not allowed
		}
		final Location last = best;
		// v2.91: the blue dot at once where the phone was last, until GPS answers.
		if (!isNew && best != null && Double.isNaN(meLa) && map != null) {
			meLa = best.getLatitude();
			meLo = best.getLongitude();
			map.setMe(meLa, meLo);
			if (map == listMap && !map.touched() && !centerMe && entryMode == 0) map.fitPins();
		}
		List<String> on = lm.getProviders(true);
		String prov = on.contains(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER
				: on.contains("fused") ? "fused" : on.contains(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : null;
		timeout = new Runnable() {
			public void run() {
				stopLoc();
				found(last, isNew, true);
			}
		};
		if (prov == null) {
			found(last, isNew, true);
			return;
		}
		locListener = new LocationListener() {
			public void onLocationChanged(Location l) {
				stopLoc();
				found(l, isNew, false);
			}

			public void onStatusChanged(String p, int s, Bundle e) {}

			public void onProviderEnabled(String p) {}

			public void onProviderDisabled(String p) {}
		};
		try {
			lm.requestLocationUpdates(prov, 0, 0, locListener, Looper.getMainLooper());
			ui.postDelayed(timeout, 40000);
		} catch (Exception e) {
			found(last, isNew, true);
		}
	}

	private Runnable timeout;

	private void stopLoc() {
		if (timeout != null) ui.removeCallbacks(timeout);
		timeout = null;
		if (lm != null && locListener != null) {
			try {
				lm.removeUpdates(locListener);
			} catch (Exception e) {
				// gone
			}
		}
		locListener = null;
	}

	private MapView map;

	private void found(Location l, boolean isNew, boolean late) {
		if (l != null) Log.i(this, "FERMIER", "poziție " + l.getProvider() + " ±" + Math.round(l.getAccuracy()) + " m" + (late ? " (ultima cunoscută)" : ""));
		if (!isNew) {
			boolean go = centerMe;
			centerMe = false;
			if (l != null) {
				meLa = l.getLatitude();
				meLo = l.getLongitude();
			}
			// v1.520 (Viorel): the new parcel's pin follows GPS only after the GPS button.
			if (l != null && newGps != null && go) newGps.run();
			if (l != null && map != null) {
				map.setMe(l.getLatitude(), l.getLongitude());
				// v2.91: the GPS button takes the map there; when the Parcels page opens, the
				// map only makes room for the blue dot next to the parcels (if not moved yet).
				if (go) map.center(l.getLatitude(), l.getLongitude());
				else if (entryMode == 2 && map == listMap && !map.touched() && newBox == null) {
					// v3.028: the map entered on the phone's place goes to the new position at the highest zoom
					map.setZoom(18);
					map.center(l.getLatitude(), l.getLongitude());
					if (!late) entryMode = 0;
				} else if (entryMode == 0 && map == listMap && !map.touched() && newBox == null) map.fitPins();
			} else if (l == null && go) toast(Tr.t("The position was not found.", "Poziția nu a fost găsită."));
			return;
		}
		if (status != null) {
			status.setText("");
			if (screen.equals("list")) status.setVisibility(View.GONE);
		}
		Cities.City c = Cities.City.fromKey(Fetcher.prefs(this).getString("city", ""));
		if (l == null) {
			toast(Tr.t("The position was not found: move the map to the parcel.", "Poziția nu a fost găsită: mută harta la parcelă."));
			showMap(-1, "", c != null ? c.lat : 44.2058, c != null ? c.lon : 27.3306, 13, "list");
			return;
		}
		showMap(-1, "", l.getLatitude(), l.getLongitude(), 17, "list");
		map.setMe(l.getLatitude(), l.getLongitude());
		if (l.getAccuracy() > 50)
			toast(Tr.t("The position is approximate (±", "Poziția e aproximativă (±") + Math.round(l.getAccuracy()) + Tr.t(" m): check the pin on the map.", " m): verifică acul pe hartă."));
	}

	// --- The map --------------------------------------------------------------------------------

	/** The map with the pin at LAT, LON: a new parcel (ID -1, with NAME to give) or one to move. */
	private void showMap(final long id, String name, double lat, double lon, double zoom, String back) {
		scr("map");
		bandOn(false);
		mapId = id;
		mapBack = back;
		root.removeAllViews();
		overlay = null;
		// v2.91 (Viorel): like the Parcels page: the map large with its buttons floating over it
		// (landscape: the left 2/3; portrait: on top), the name and Save beside or under it.
		final boolean tab = TextSize.tablet(this), land = land();
		LinearLayout body = new LinearLayout(this);
		body.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
		FrameLayout mapBox = new FrameLayout(this);
		LinearLayout col = column();
		col.setPadding(px(14), px(12), px(14), px(HelpButton.ROOM)); // the (?) button under Save
		Tour.mark(col, "newbox");
		final EditText nameIn = new EditText(this);
		nameIn.setSingleLine(true);
		nameIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
		nameIn.setHint(Tr.t("Name, e.g. parcel 96/5", "Nume, ex. parcela 96/5"));
		nameIn.setText(name);
		nameIn.setTextColor(ink);
		nameIn.setHintTextColor(dim);
		nameIn.setTextSize(16);
		mapNameIn = nameIn;
		col.addView(nameIn);
		final TextView where = text("", 15, false, dim);
		col.addView(where, wide(4));
		col.addView(text(Tr.t("move the map to put the pin on the parcel", "mută harta ca acul să fie pe parcelă"), 15, false, dim), wide(2));
		map = new MapView(this);
		map.setDark(dark);
		map.clean();
		map.setTopPad(px(tab ? 130 : 120));
		map.setOnMoved(new MapView.Moved() {
			public void moved(double la, double lo) {
				where.setText(coords(la, lo));
			}
		});
		map.setZoom(zoom);
		map.center(lat, lon);
		if (!Double.isNaN(meLa)) map.setMe(meLa, meLo);
		mapBox.addView(map, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		// v3.51 (Viorel): no ⋮ on the edit page; "Delete" left of "Save".
		final Parcels.Parcel ed = id >= 0 ? Parcels.get(this, id) : null;
		// v2.001 (Viorel, mockup 6): an existing parcel's corners move with a finger here too; + Point adds one.
		mapCorners = ed != null && ed.corners != null;
		if (mapCorners) {
			if (newCorners == null || newCorners.length < 6 || mapCornersId != id) newCorners = ed.corners.clone();
			mapCornersId = id;
			newCircle = false;
			newTools = null;
			map.setCorners(newCorners, cornersCb(map, where));
			TextView pt = button(Tr.t("+ Point", "+ Punct"), new View.OnClickListener() {
				public void onClick(View v) {
					addPoint(map, where);
				}
			});
			col.addView(pt, wide(8));
			col.addView(TextSize.fixed(text(Tr.t("drag a corner to move it; a long press deletes it", "trage un colț ca să-l muți; apăsarea lungă îl șterge"), 14, false, dim), 13), wide(4));
		}
		mapFloats(mapBox, map, id < 0 ? Tr.t("New parcel", "Parcelă nouă") : Tr.t("Edit", "Editare"), tab, null);
		FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
		// Under the GPS button, which this page keeps below its title.
		sl.setMargins(0, scaleTop() + px(tab ? 56 : 52), px(12), 0);
		mapBox.addView(new ScaleBar(this, map, dark), sl);
		if (land) {
			// Save at the bottom of the right third.
			col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
		}
		final TextView saveBtn = button(Tr.t("Save", "Salvează"), new View.OnClickListener() {
			public void onClick(View v) {
				String n = nameIn.getText().toString().trim();
				if (n.length() == 0) {
					nameIn.setError(Tr.t("Give the parcel a name", "Dă un nume parcelei"));
					nameIn.requestFocus();
					return;
				}
				Parcels.Parcel p = id >= 0 ? Parcels.get(FarmActivity.this, id) : null;
				if (p == null) {
					p = new Parcels.Parcel();
					p.id = System.currentTimeMillis();
				}
				boolean moved = id < 0 || Math.abs(p.lat - map.lat()) > 1e-6 || Math.abs(p.lon - map.lon()) > 1e-6;
				// v2.001: the corners moved on this page.
				if (id >= 0 && mapCorners && newCorners != null) p.corners = newCorners.clone();
				p.name = n;
				p.lat = map.lat();
				p.lon = map.lon();
				Parcels.put(FarmActivity.this, p);
				Log.i(FarmActivity.this, "FERMIER", (id >= 0 ? (moved ? "parcelă editată și mutată: " : "parcelă editată: ") : "parcelă salvată: ") + n + " " + coords(p.lat, p.lon));
				stopLoc();
				// Moved: the old data were for another place (the main screen downloads them again too).
				if (id >= 0 && moved) Fetcher.prefs(FarmActivity.this).edit().putLong("pf_" + p.id, 0).putLong("pmf_" + p.id, 0).apply();
				// v2.81 (Viorel): a new or moved parcel gets its weather at once, and its card fills in
				// on the list without leaving the page.
				if (moved) fetchNow(p);
				// v2.90: the list map shows all the parcels again, the new or moved one among them.
				if (moved) listLat = Double.NaN;
				if (mapBack.equals("finish")) finish();
				else if (id >= 0 && mapBack.equals("parcel")) showStats(p.id);
				else if (id >= 0 && mapBack.equals("pedit")) {
					editor = null;
					showEdit(p);
				}
				else if (id >= 0) {
					toast(Tr.t("Saved: ", "Salvată: ") + n);
					home();
				}
				else {
					toast(Tr.t("Saved: ", "Salvată: ") + n);
					home();
				}
			}
		});
		Tour.mark(saveBtn, "newcaps");
		if (ed == null) col.addView(saveBtn, wide(land ? 0 : 10));
		else {
			LinearLayout two = new LinearLayout(this);
			TextView del = button(Tr.t("Delete", "Șterge"), new View.OnClickListener() {
				public void onClick(View v) {
					askDelete(ed);
				}
			});
			LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			dl.rightMargin = px(10);
			two.addView(del, dl);
			two.addView(saveBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
			col.addView(two, wide(land ? 0 : 10));
			// v3.52 (Viorel): both labels on one line, the same size (smaller when "Salvează" does not fit).
			oneLine(del, saveBtn);
		}
		if (land) {
			body.addView(mapBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2));
			View line = new View(this);
			line.setBackgroundColor(ink);
			body.addView(line, new LinearLayout.LayoutParams(px(2), ViewGroup.LayoutParams.MATCH_PARENT));
			ScrollView sv = new ScrollView(this);
			sv.setFillViewport(true);
			sv.addView(col);
			col.setPadding(px(14), px(12), px(14), px(4 + HelpButton.ROOM)); // v3.032: long texts end above the (?) button, the column runs to the edge
			LinearLayout.LayoutParams svl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
			body.addView(sv, svl);
		} else {
			body.addView(mapBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
			View line = new View(this);
			line.setBackgroundColor(ink);
			body.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(2)));
			body.addView(col, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		root.addView(body, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
	}

	// --- Deleting parcels (v2.60) ----------------------------------------------------------------

	/**
	 * The parcels with a tick box each; "Delete" asks once more (Viorel 2026-11-07: if the farmer
	 * says no, the ticks stay and can be changed).
	 */
	private void showDelete() {
		scr("delete");
		bandOn(false);
		LinearLayout col = pageOf(Tr.t("Delete parcels", "Șterge parcele"));
		col.addView(text(Tr.t("Tick the parcels to delete, then tap Delete.", "Bifează parcelele de șters, apoi atinge Șterge."), 15, false, dim), wide(8));
		final TextView go = button("", null);
		final List<Parcels.Parcel> all = Parcels.sorted(this);
		final Runnable label = new Runnable() {
			public void run() {
				go.setText(Tr.t("Delete", "Șterge") + (ticked.isEmpty() ? "" : " (" + ticked.size() + ")"));
				go.setAlpha(ticked.isEmpty() ? 0.4f : 1f);
			}
		};
		for (final Parcels.Parcel p : all) {
			final android.widget.CheckBox cb = new android.widget.CheckBox(this);
			cb.setText(p.name);
			cb.setTextColor(ink);
			cb.setTextSize(16 * TextSize.get(this));
			cb.setChecked(ticked.contains(p.id));
			if (Build.VERSION.SDK_INT >= 21) cb.setButtonTintList(android.content.res.ColorStateList.valueOf(ink));
			cb.setPadding(px(8), px(10), px(8), px(10));
			cb.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
				public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
					if (on) ticked.add(p.id);
					else ticked.remove(p.id);
					label.run();
				}
			});
			col.addView(cb, wide(4));
		}
		go.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				if (ticked.isEmpty()) return;
				StringBuilder names = new StringBuilder();
				for (Parcels.Parcel p : all) if (ticked.contains(p.id)) names.append(names.length() > 0 ? ", " : "").append(p.name);
				AlertDialog.Builder d = dialog();
				d.setTitle(Tr.t("Are you sure?", "Ești sigur?"));
				d.setMessage(Tr.t("These parcels and their statistics are deleted from the phone: ", "Aceste parcele și statistica lor se șterg din telefon: ") + names);
				d.setPositiveButton(Tr.t("Yes, delete", "Da, șterge"), new DialogInterface.OnClickListener() {
					public void onClick(DialogInterface di, int w) {
						for (Long id : ticked) {
							Parcels.delete(FarmActivity.this, id);
						}
						Log.i(FarmActivity.this, "FERMIER", "parcele șterse: " + names);
						toast(Tr.t("Deleted: ", "Șterse: ") + ticked.size());
						ticked.clear();
						home();
					}
				});
				// No: back to the ticks, as they were.
				d.setNegativeButton(Tr.t("No", "Nu"), null);
				Dlg.show(d);
			}
		});
		label.run();
		col.addView(go, wide(18));
	}

	// --- A parcel ---------------------------------------------------------------------------------

	/** What the PDF holds (v3.31, Viorel): the boxes and the two tables, as the page shows them. */
	private static final class PdfData {
		List<BoxSpec> boxes;
		String t12, tdd, period;
		String[] h12, hd;
		boolean[] r12, rd;
		List<String[]> hr, dr;
		int days;
	}

	/**
	 * v3.30 (Viorel 2026-11-09): the parcel's page and its statistics in one. v3.31: on top, fixed:
	 * the title with the PDF button, the coordinates, the boxes of now (7) and of the period (4, the
	 * band darker) in ONE row that slides sideways; a line; under it the tables of the next 12 hours
	 * and of the days (its ⚙︎ on the left picks the period), then the note on the soil and the
	 * source, all scrolling: one under the other (a phone held upright: a wider table slides
	 * sideways; a tablet: scaled to fit), on a tablet in landscape side by side, each scrolling by
	 * itself. A phone in landscape has no room for a fixed part: there the whole page scrolls.
	 */
	private void showParcel(final long id) {
		final Parcels.Parcel p = Parcels.get(this, id);
		if (p == null) {
			home();
			return;
		}
		// v3.50 (Viorel): the same page again (another period, new data): it stays where it was scrolled.
		boolean again = "parcel".equals(screen) && curId == id;
		scr("parcel");
		bandOn(false);
		curId = id;
		final Calendar now = ro.meteoalarm.android.core.Crops.now();
		final String oldest = Farm.date(now, -(Farm.KEEP_DAYS - 1)), today = Farm.date(now, 0);
		if (from == null) from = Farm.date(now, -6);
		if (to == null) to = today;
		if (from.compareTo(oldest) < 0) from = oldest;
		if (to.compareTo(today) > 0) to = today;
		if (from.compareTo(to) > 0) from = to;
		final List<Farm.Day> days = Farm.read(Parcels.stats(this, id), from, to);
		final double[] s = days.isEmpty() ? null : Farm.summary(days);
		final List<Item> periods = new java.util.ArrayList<Item>();
		int[] spans = { 7, 14, 28 };
		for (int k = 0; k < spans.length; k++) {
			final int n = spans[k];
			periods.add(new Item(Tr.t("Period: ", "Perioada: ") + n + Tr.t(" days", " zile"), new Runnable() {
				public void run() {
					from = Farm.date(now, -(n - 1));
					to = today;
					showParcel(id);
				}
			}));
		}
		periods.add(new Item(Tr.t("From ", "De la ") + dateText(from), new Runnable() {
			public void run() {
				pick(true, oldest, today, id);
			}
		}));
		periods.add(new Item(Tr.t("To ", "Până la ") + dateText(to), new Runnable() {
			public void run() {
				pick(false, oldest, today, id);
			}
		}));
		Farm.Data d = Parcels.data(this, id);
		long f = Parcels.fetched(this, id);
		final boolean tab = TextSize.tablet(this), land = land(), whole = land && !tab;
		// v3.30 font rule (Viorel): the texts differ by one point at most, the source 3 points smaller.
		float fz = land || tab ? 1.2f : 1f, tx = 15 * fz;
		final List<int[]> keep = new java.util.ArrayList<int[]>();
		if (again) scrolls(root, keep);
		root.removeAllViews();
		overlay = null;

		// --- The boxes' contents.
		final PdfData pd = new PdfData();
		List<BoxSpec> bx = new java.util.ArrayList<BoxSpec>();
		int i = d != null ? d.nowIndex(now) : -1;
		boolean h = i >= 0;
		int di = h ? d.dayIndex(d.dateOf(i)) : -1;
		double temp = d == null ? Double.NaN : !Double.isNaN(d.cTemp) ? d.cTemp : h ? d.temp[i] : Double.NaN;
		double wind = d == null ? Double.NaN : !Double.isNaN(d.cWind) ? d.cWind : h ? d.wind[i] : Double.NaN;
		double gust = d == null ? Double.NaN : !Double.isNaN(d.cGust) ? d.cGust : h ? d.gust[i] : Double.NaN;
		double dir = d == null ? Double.NaN : !Double.isNaN(d.cDir) ? d.cDir : h ? d.dir[i] : Double.NaN;
		double hum = d == null ? Double.NaN : !Double.isNaN(d.cHum) ? d.cHum : h ? d.hum[i] : Double.NaN;
		String hiLo = di >= 0 ? Tr.t("low ", "min ") + deg(d.dMin[di]) + " · " + Tr.t("high ", "max ") + deg(d.dMax[di]) : "";
		int sh = h ? Farm.windShift(d, i, 12) : -1;
		String shift = !h ? "" : sh >= 0 ? Tr.t("turns to ", "se întoarce spre ") + dir8(d.dir[sh]) + Tr.t(" around ", " în jurul orei ") + Texts.clock(d.hourOf(sh), clk12)
				: Tr.t("steady for 12 hours", "stabilă 12 ore");
		String rainSub = di >= 0 ? Tr.t("today up to ", "azi până la ") + pct(d.dPop[di]) + " · " + mm(d.dRain[di]) : "";
		bx.add(new BoxSpec(Tr.t("Air temp.", "Temp. aer"), Tr.t("Air temperature", "Temperatura aerului"), deg(temp), hiLo, false));
		bx.add(new BoxSpec(Tr.t("Wind", "Vânt"), Tr.t("Wind", "Vânt"), kmh(wind), Double.isNaN(gust) ? "" : Tr.t("gusts ", "rafale ") + kmh(gust), false));
		bx.add(new BoxSpec(Tr.t("Wind dir.", "Dir. vânt"), Tr.t("Wind direction", "Direcția vântului"), dir8(dir), shift, false));
		bx.add(new BoxSpec(Tr.t("Rain chance", "Prob. ploaie"), Tr.t("Chance of rain", "Șansa de ploaie"), h ? pct(d.prob[i]) : "–", rainSub, false));
		bx.add(new BoxSpec(Tr.t("Air hum.", "Umid. aer"), Tr.t("Air humidity", "Umiditatea aerului"), pct(hum), "", false));
		bx.add(new BoxSpec(Tr.t("Soil hum.", "Umid. sol"), Tr.t("Soil moisture", "Umiditatea solului"), h ? soil(d.soilM[i]) : "–",
				(h ? soilWord(d.soilM[i]) + " · " : "") + Tr.t("3–9 cm, estimated", "3–9 cm, estimat"), false));
		bx.add(new BoxSpec(Tr.t("Soil temp.", "Temp. sol"), Tr.t("Soil temperature", "Temperatura solului"), h ? deg(d.soilT[i]) : "–", Tr.t("surface, estimated", "suprafață, estimat"), false));
		// v3.50 (Viorel): the period on a line of its own at the bottom of the bubble.
		String per = "\u0001" + dateText(from) + " – " + dateText(to);
		bx.add(new BoxSpec(Tr.t("Min. / max.", "Min. / max."), Tr.t("Lowest / highest", "Minima / maxima"), s == null ? "–" : deg(s[0]) + " / " + deg(s[1]),
				s == null ? "" : days.size() + Tr.t(" days", " zile") + per, true));
		bx.add(new BoxSpec(Tr.t("Rain total", "Ploaie tot."), Tr.t("Rain total", "Ploaie totală"), s == null ? "–" : mm(s[2]),
				s == null ? "" : Math.round(s[5]) + Tr.t(" days with rain (1 mm+)", " zile cu ploaie (1 mm+)") + per, true));
		bx.add(new BoxSpec(Tr.t("Max wind", "Vânt max."), Tr.t("Highest wind", "Vânt maxim"), s == null ? "–" : kmh(s[3]),
				s == null ? "" : (Double.isNaN(s[6]) ? "" : Tr.t("gusts up to ", "rafale până la ") + kmh(s[6])) + per, true));
		bx.add(new BoxSpec(Tr.t("Mean soil hum.", "Umid. sol med."), Tr.t("Soil moisture", "Umiditatea solului"), s == null ? "–" : soil(s[4]),
				s == null ? "" : Tr.t("mean, estimated", "medie, estimată") + per, true));
		for (int k = 0; k < bx.size(); k++) {
			BoxSpec b = bx.get(k);
			bx.set(k, new BoxSpec(b.title, b.full, nb(b.value), b.sub, b.sum));
		}

		// --- The fixed part: the title with the PDF button, the coordinates, the boxes.
		LinearLayout top = column();
		top.setPadding(px(16), px(14), px(16), px(10));
		TextView pdfBtn = button("PDF", new View.OnClickListener() {
			public void onClick(View v) {
				askPdf(p, pd);
			}
		});
		pdfBtn.setContentDescription(Tr.t("Save as PDF in Downloads", "Salvează PDF în Descărcări"));
		top.addView(header(p.name, pdfBtn));
		String period = shortDate(from) + " – " + shortDate(to);
		top.addView(oneLine(Tr.t("Now", "Acum").toUpperCase() + "  ·  " + Tr.t("Summary", "Rezumat").toUpperCase() + " " + period, tx, contentW()), wide(8));
		top.addView(boxRow(bx), wide(6));

		// --- The tables.
		String[] h12 = { Tr.t("Hour", "Ora"), Tr.t("Temp.", "Temp."), Tr.t("Rain", "Ploaie"), "mm", Tr.t("Wind", "Vânt") };
		boolean[] r12 = { false, true, true, true, true };
		List<String[]> hr = new java.util.ArrayList<String[]>();
		if (h) for (int k = i + 1; k <= i + 12 && k < d.size(); k++)
			hr.add(new String[] { Texts.clock(d.hourOf(k), clk12), deg(d.temp[k]), pct(d.prob[k]), d.precip[k] >= 0.05 ? mm(d.precip[k]) : "–",
					dir8(d.dir[k]) + " " + kmh(d.wind[k]) });
		String[] hd = { Tr.t("Date", "Data"), Tr.t("Max", "Max"), Tr.t("Min", "Min"), Tr.t("Rain", "Ploaie"), Tr.t("Wind", "Vânt"), Tr.t("Soil", "Sol") };
		boolean[] rd = { false, true, true, true, true, true };
		List<String[]> dr = new java.util.ArrayList<String[]>();
		for (int k = days.size() - 1; k >= 0; k--) {
			Farm.Day x = days.get(k);
			dr.add(new String[] { shortDate(x.date), deg(x.tmax), deg(x.tmin), mm(x.rain), kmh(x.wind), soil(x.soil) });
		}
		String t12 = Tr.t("Next 12 hours", "Următoarele 12 ore").toUpperCase(), tdd = Tr.t("Day by day", "Zi cu zi").toUpperCase() + " · " + period;
		String none = Tr.t("No data for this period yet. Open the parcel once with internet: the app downloads the last 28 days from Open-Meteo.",
				"Încă nu sunt date pentru această perioadă. Deschide parcela o dată cu internet: aplicația descarcă ultimele 28 de zile de la Open-Meteo.");
		pd.boxes = bx;
		pd.t12 = t12;
		pd.tdd = tdd;
		pd.period = dateText(from) + " – " + dateText(to);
		pd.h12 = h12;
		pd.hd = hd;
		pd.r12 = r12;
		pd.rd = rd;
		pd.hr = hr;
		pd.dr = dr;
		pd.days = days.size();

		// --- The note on the soil and the source (3 points smaller), after the last table (v3.31).
		LinearLayout foot = column();
		foot.setPadding(0, px(14), 0, px(10));
		// v3.52 (Viorel): the notes at the bottom 0.5 smaller than the page's smallest text.
		float fs = Math.min(tx, tableSp()) - 0.5f;
		foot.addView(text(Screen.soilEst(), fs, false, dim));
		foot.addView(text(Screen.srcOM(), fs, false, dim), wide(4));

		int cw = contentW();
		if (whole) {
			// A phone in landscape: everything scrolls; the tables one under the other, scaled to fit.
			ScrollView sv = new ScrollView(this);
			sv.setFillViewport(true);
			LinearLayout col = column();
			col.addView(top);
			col.addView(rule(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(2)));
			LinearLayout tb = column();
			tb.setPadding(px(16), px(10), px(16), 0);
			addTable(tb, t12, h12, hr, r12, cw, true, null, tx, null);
			addTable(tb, tdd, hd, dr, rd, cw, true, none, tx, periods);
			tb.addView(foot);
			col.addView(tb);
			sv.addView(col);
			LinearLayout page = column();
			page.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
			addStatus(page, f, tx, p);
			root.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		} else {
			LinearLayout body = column();
			body.addView(top);
			body.addView(rule(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(2)));
			if (land) {
				// A tablet in landscape: two parts as wide as their tables need, each scrolling by itself.
				int gp = px(20), avail = cw - gp;
				float n1 = sum(colWidths(h12, hr, tableSp())), n2 = sum(colWidths(hd, dr, tableSp()));
				if (hr.isEmpty()) n1 = n2 * 0.8f;
				if (dr.isEmpty()) n2 = n1;
				int w1 = Math.round(avail * n1 / (n1 + n2)), w2 = avail - w1;
				LinearLayout two = new LinearLayout(this);
				two.setPadding(px(16), 0, px(16), 0);
				ScrollView a1 = new ScrollView(this), a2 = new ScrollView(this);
				LinearLayout c1 = column(), c2 = column();
				c1.setPadding(0, px(10), 0, px(10));
				c2.setPadding(0, px(10), 0, px(10));
				addTable(c1, t12, h12, hr, r12, w1, true, null, tx, null);
				addTable(c2, tdd, hd, dr, rd, w2, true, none, tx, periods);
				c2.addView(foot);
				a1.addView(c1);
				a2.addView(c2);
				two.addView(a1, new LinearLayout.LayoutParams(w1, ViewGroup.LayoutParams.MATCH_PARENT));
				View vl = new View(this);
				vl.setBackgroundColor(ro.meteoalarm.android.core.Theme.grid(dark));
				LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(Math.max(1, px(1)), ViewGroup.LayoutParams.MATCH_PARENT);
				vp.leftMargin = (gp - px(1)) / 2;
				vp.rightMargin = gp - px(1) - vp.leftMargin;
				two.addView(vl, vp);
				two.addView(a2, new LinearLayout.LayoutParams(w2, ViewGroup.LayoutParams.MATCH_PARENT));
				body.addView(two, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
			} else {
				// Upright: the tables one under the other, scrolling under the fixed boxes.
				ScrollView sv = new ScrollView(this);
				LinearLayout tb = column();
				tb.setPadding(px(16), px(10), px(16), px(10));
				addTable(tb, t12, h12, hr, r12, cw, tab, null, tx, null);
				addTable(tb, tdd, hd, dr, rd, cw, tab, none, tx, periods);
				tb.addView(foot);
				sv.addView(tb);
				body.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
			}
			addStatus(body, f, tx, p);
			root.addView(body, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		}
		// v3.030.05 (Viorel 30.12): the scrolls come back before the first frame (not after it, with post)
		if (!keep.isEmpty()) root.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
			public boolean onPreDraw() {
				root.getViewTreeObserver().removeOnPreDrawListener(this);
				List<View> views = new java.util.ArrayList<View>();
				scrollViews(root, views);
				for (int k = 0; k < views.size() && k < keep.size(); k++) views.get(k).scrollTo(keep.get(k)[0], keep.get(k)[1]);
				return true;
			}
		});
		if (d == null || System.currentTimeMillis() - f > FRESH_MS) download(p);
	}

	// --- v2.001: the Statistics and the parcel's edit page -----------------------------------------

	private StatsPage stats;
	private EditPage editor;
	/** Where the edit page goes back to: 0 the parcels, 1 the Statistics. */
	private int editBack;
	/** v3.020: the tab of the Fermier 3.0 page to return to from Statistics/edit (-1: not from there). */
	private int f3 = -1;
	private Farm3Page farm3;
	/** The season's archive is being downloaded for this parcel (-1 none). */
	private long seasonLoading = -1;
	/** The season downloads tried in this window (once a day per parcel and start, also when they fail). */
	private final java.util.Set<String> seasonTried = new java.util.HashSet<String>();

	private StatsPage statsPage() {
		if (stats == null) stats = new StatsPage(this, new StatsPage.Host() {
			public void back() {
				onBackPressed();
			}

			public void edit(Parcels.Parcel p) {
				FarmActivity.this.edit(p);
			}

			public void open(long id) {
				showStats(id);
			}

			public void export(Parcels.Parcel p, int kind) {
				exportStats(p, kind);
			}

			public View crops(Parcels.Parcel p, FrameLayout root) {
				return FarmActivity.this.crops().block(p, root);
			}

			public void redraw() {
				showStats(curId);
			}

			public void scrolled(int y) {
			}

			public void forward(android.view.MotionEvent e, View from) {
			}
		}, dark, imp, clk12);
		return stats;
	}

	/** v2.001 (Viorel, mockups 1–5): parcel ID's Statistics. */
	private void showStats(final long id) {
		final Parcels.Parcel p = Parcels.get(this, id);
		if (p != null) rememberParcel(id); // v3.028.01: a parcel opened from the list is the last one too
		if (p == null) {
			home();
			return;
		}
		crops().onSaved = null;
		if (!"stats".equals(screen) || curId != id) Log.i(this, "FERMIER", "statistici: " + p.name);
		scr("stats");
		bandOn(false);
		curId = id;
		overlay = null;
		TerrainLayer.sync(this, java.util.Collections.singletonList(p), null);
		Farm.Data d = Parcels.data(this, id);
		long f = Parcels.fetched(this, id);
		String season = Parcels.season(this, p, false);
		StatsPage sp = statsPage();
		sp.set(p, d, season);
		String st = f > 0 ? Tr.t("Updated ", "Actualizat ") + time(f) + "." : "";
		sp.show(root, f, st);
		if (d == null || System.currentTimeMillis() - f > FRESH_MS) download(p);
		// The season's first days, from the archive, once a day.
		final String start = Parcels.seasonStart(p, Farm.date(ro.meteoalarm.android.core.Crops.now(), 0));
		if (start.length() > 0 && seasonLoading != id && seasonStale(p) && !seasonTried.contains(p.id + start + Farm.date(ro.meteoalarm.android.core.Crops.now(), 0))) {
			seasonTried.add(p.id + start + Farm.date(ro.meteoalarm.android.core.Crops.now(), 0));
			seasonLoading = id;
			final android.content.Context app = getApplicationContext();
			new Thread(new Runnable() {
				public void run() {
					final String got = Parcels.season(app, p, true);
					ui.post(new Runnable() {
						public void run() {
							seasonLoading = -1;
							if (got != null && !isFinishing() && screen.equals("stats") && curId == p.id) showStats(p.id);
						}
					});
				}
			}).start();
		}
	}

	/** The season's archive is missing or from another day / sowing date. */
	private boolean seasonStale(Parcels.Parcel p) {
		String today = Farm.date(ro.meteoalarm.android.core.Crops.now(), 0), start = Parcels.seasonStart(p, today);
		String key = start + "|" + today + "|" + p.lat + "|" + p.lon;
		return !key.equals(Fetcher.prefs(this).getString("ps_" + p.id, ""));
	}

	/** v2.001 (Viorel, mockups 6–8): the parcel's edit page (crop, sowing date, area). */
	private void showEdit(Parcels.Parcel p) {
		if (p == null) {
			home();
			return;
		}
		scr("pedit");
		bandOn(false);
		curId = p.id;
		overlay = null;
		if (editor == null) editor = new EditPage(this, new EditPage.Host() {
			public void close() {
				onBackPressed();
			}

			public void save(Parcels.Parcel q) {
				Parcels.Parcel old = Parcels.get(FarmActivity.this, q.id);
				if (old != null) {
					// The rest as stored (the map page may have changed it).
					old.name = q.name;
					old.crop = q.crop;
					old.ctype = q.ctype;
					old.sow = q.sow;
					old.seasonSow = q.seasonSow;
					// v2.020: the corners typed on the edit page.
					old.corners = q.corners;
					q = old;
				}
				Parcels.put(FarmActivity.this, q);
				Log.i(FarmActivity.this, "FERMIER", "parcelă salvată: " + q.name + " · " + q.crop + " · " + q.sow);
				toast(Tr.t("Saved: ", "Salvată: ") + q.name);
				editor = null;
				plot = null;
				plotBehind = false;
				listLat = Double.NaN;
				TerrainLayer.sync(FarmActivity.this, Parcels.all(FarmActivity.this), terrainCame);
				if (editBack == 2) finish();
				else if (editBack == 3) {
					showFarm3(q.id, Math.max(0, f3));
					if (companion != null) companion.saved();
				} else if (editBack == 1) {
					showStats(q.id);
					if (companion != null) companion.saved();
				} else home(); // the Parcels page asks "What else?" itself while the companion waits
			}

			public void map(Parcels.Parcel q) {
				Parcels.Parcel old = Parcels.get(FarmActivity.this, q.id);
				if (old != null) {
					old.name = q.name;
					old.crop = q.crop;
					old.ctype = q.ctype;
					old.sow = q.sow;
					old.seasonSow = q.seasonSow;
					old.corners = q.corners;
					Parcels.put(FarmActivity.this, old);
					q = old;
				}
				editor = null;
				if (Demo3.on(FarmActivity.this) && q.corners != null) {
					showPlot(q, PlotPage.OUTLINE);
					return;
				}
				// v2.022 (Viorel): the same box as a new parcel, with this parcel: its points move,
				// the floppy saves them here and goes back to the edit page; back / ✕ go back without saving.
				Log.i(FarmActivity.this, "FERMIER", "colțuri pe hartă: " + q.name);
				newReset();
				newEditId = q.id;
				newName = q.name;
				newLa = q.lat;
				newLo = q.lon;
				newCorners = q.corners != null ? q.corners.clone() : null;
				newOpen = true;
				showList();
			}

			public void split(Parcels.Parcel q, ro.meteoalarm.android.core.Crops.State st) {
				if (Demo3.on(FarmActivity.this) && q.corners != null) {
					showPlot(q, PlotPage.SPLIT);
					plot.st = st;
					plot.show();
					return;
				}
				showSplit(q, st);
			}
		}, statsPage(), dark);
		editor.show(root, p);
	}

	private SplitPage splitPage;

	/** v2.280: the parcel split into subparcels; Done and back go back to the edit page (saved there). */
	private void showSplit(Parcels.Parcel q, ro.meteoalarm.android.core.Crops.State st) {
		scr("split");
		bandOn(false);
		overlay = null;
		curId = q.id;
		Log.i(this, "FERMIER", "împărțire: " + q.name);
		splitPage = new SplitPage(this, kit(), root, q, st, new SplitPage.Host() {
			public void done() {
				splitPage = null;
				showEdit(Parcels.get(FarmActivity.this, curId));
			}

			public void cancel() {
				splitPage = null;
				showEdit(Parcels.get(FarmActivity.this, curId));
			}
		});
		splitPage.show();
	}

	private CropUi crops;

	private UiKit.Sheet trialSheet;

	/**
	 * v3.030 (Fermier 3.0, faza 3.d): the trial date: one day on which the example parcels behave as if it were today.
	 * REDRAW puts the page again (at once, and when the weather has come).
	 */
	void trialDay(final Runnable redraw) {
		final UiKit k = kit();
		final UiKit.Sheet sh = k.new Sheet(root, "today", Tr.t("Trial date", "Data de probă"));
		trialSheet = sh;
		sh.compact = true;
		LinearLayout c = k.col();
		c.addView(k.text(Tr.t("Choose a day and the example parcels behave as if it were that day.", "Alegi o zi, iar parcelele de exemplu se poartă ca și cum ar fi acea zi."), 14, k.ink, false));
		final String today = ro.meteoalarm.android.core.Crops.realToday();
		final String min = ro.meteoalarm.android.core.Agro.plus(today, -365), max = ro.meteoalarm.android.core.Agro.plus(today, 340);
		final String[] day = { Demo3.day(this).length() == 10 ? Demo3.day(this) : today };
		final LinearLayout box = k.tapBox(Tr.t("Trial day", "Ziua de probă"), Farm3Page.longDay(day[0]), Tr.t("change", "schimbă"), null);
		box.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				DatePickerDialog d = new DatePickerDialog(FarmActivity.this, new DatePickerDialog.OnDateSetListener() {
					public void onDateSet(DatePicker dp, int y, int m, int dd) {
						day[0] = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, dd);
						UiKit.setValue(box, Farm3Page.longDay(day[0]));
					}
				}, Integer.parseInt(day[0].substring(0, 4)), Integer.parseInt(day[0].substring(5, 7)) - 1, Integer.parseInt(day[0].substring(8, 10)));
				d.getDatePicker().setMinDate(ro.meteoalarm.android.core.Agro.millis(min));
				d.getDatePicker().setMaxDate(ro.meteoalarm.android.core.Agro.millis(max));
				Dlg.show(d);
			}
		});
		c.addView(Tour.mark(box, "dp_day"), k.lp(-1, -2, 10));
		// the next such day of the year (the year before when the next one is too far to have weather)
		final String[] quick = { "-10-10", "-04-15", "-07-10" };
		String[] names = { Tr.t("Autumn sowing", "Semănat de toamnă"), Tr.t("Spring", "Primăvară"), Tr.t("Harvest", "Recoltare") };
		c.addView(Tour.mark(k.chipsWrap(names, null, false, new UiKit.Pick() {
			public void pick(int i) {
				if (i < 0) return;
				int y = Integer.parseInt(today.substring(0, 4));
				String iso = y + quick[i];
				if (iso.compareTo(today) < 0) iso = (y + 1) + quick[i];
				if (iso.compareTo(max) > 0) iso = y + quick[i];
				day[0] = iso;
				UiKit.setValue(box, Farm3Page.longDay(iso));
			}
		}), "dp_presets"), k.lp(-1, -2, 10));
		c.addView(TextSize.fixed(k.text(Tr.t("The weather is taken from the same day of the year before. What you note stays in the examples. Your own parcels are not touched.",
				"Vremea se ia din aceeași zi a anului trecut. Ce notezi rămâne în exemple. Parcelele tale nu se ating."), 12.5f, k.dim, false), 12.5f), k.lp(-1, -2, 8));
		Runnable go = new Runnable() {
			public void run() {
				sh.close();
				Demo3.setDay(FarmActivity.this, day[0].equals(today) ? "" : day[0]);
				redraw.run();
				refetchExamples(redraw);
			}
		};
		android.util.DisplayMetrics m = getResources().getDisplayMetrics();
		LinearLayout into = c;
		if (m.widthPixels < k.px(600) && (m.heightPixels < k.px(700) || TextSize.get(this) * getResources().getConfiguration().fontScale > 1))
			sh.footer = into = k.col();
		sh.buttons(into, Tr.t("Start", "Pornește"), go);
		sh.tour(WinTours.trialDay());
		sh.show(c);
	}

	/** Off the main thread: the examples' weather for the day they now live in; REDRAW when it has come. */
	void refetchExamples(final Runnable redraw) {
		seasonTried.clear();
		final android.content.Context app = getApplicationContext();
		final java.util.List<Parcels.Parcel> all = Parcels.all(this);
		new Thread(new Runnable() {
			public void run() {
				boolean failed = false;
				for (Parcels.Parcel p : all) {
					if (!Demo3.isExample(p.id)) continue;
					try {
						Parcels.fetch(app, p);
					} catch (Exception e) {
						failed = true;
						Log.e(app, "FERMIER", "data de probă, parcela " + p.name + ": " + Fetcher.reason(e, false));
					}
				}
				final boolean bad = failed;
				ui.post(new Runnable() {
					public void run() {
						if (isFinishing()) return;
						if (bad) toast(Tr.t("Could not get the weather", "Vremea nu a putut fi descărcată"));
						if (screen.equals("farm3") || screen.equals("list")) redraw.run();
					}
				});
			}
		}).start();
	}

	/** v3.010 (Fermier 3.0, faza 1.a): the trial log: its lines, "Save on the phone" and "Delete". */
	void jurnal3() {
		final UiKit k = kit();
		final UiKit.Sheet sh = k.new Sheet(root, "log", Tr.t("Trial log", "Jurnal de probă"));
		sh.compact = true;
		LinearLayout c = k.col();
		LinearLayout card = k.cardBox();
		String t = Log3.text(this);
		android.widget.TextView tv = k.text(t.length() > 12000 ? "…\n" + t.substring(t.length() - 12000) : t, 12.5f, k.ink, false);
		tv.setTypeface(android.graphics.Typeface.MONOSPACE);
		tv.setTextIsSelectable(true);
		card.addView(tv);
		c.addView(Tour.mark(card, "jp_text"), k.lp(-1, -2, 4));
		c.addView(TextSize.fixed(k.text(Tr.t("Only what Fermier 3.0 uses is written here. Save it on the phone and add it to the chat to be read.", "Aici se scrie doar ce folosește Fermier 3.0. Îl salvezi în telefon și îl atașezi în chat ca să fie citit."), 13, k.dim, false), 13), k.lp(-1, -2, 8));
		android.widget.TextView save = k.button(Tr.t("Save on the phone", "Salvează în telefon"), true);
		save.setMinHeight(k.px(44));
		save.setPadding(k.px(22), 0, k.px(22), 0);
		save.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				try {
					save(Log3.text(FarmActivity.this).getBytes("UTF-8"), Log3.name(), "text/plain");
					Log3.i(FarmActivity.this, "JURNAL", "salvat pe telefon");
				} catch (Exception e) {
					Log.e(FarmActivity.this, "F3", "salvare jurnal de probă", e);
					toast(Tr.t("Could not save", "Nu s-a putut salva"));
				}
			}
		});
		android.widget.TextView clear = k.button(Tr.t("Delete the log", "Șterge jurnalul"), false);
		clear.setMinHeight(k.px(44));
		clear.setPadding(k.px(22), 0, k.px(22), 0);
		clear.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				Log3.clear(FarmActivity.this);
				sh.close();
				toast(Tr.t("Trial log deleted", "Jurnalul de probă a fost șters"));
			}
		});
		android.view.ViewGroup row = new UiKit.Wrap(this, k.px(8));
		row.addView(Tour.mark(save, "jp_save"));
		row.addView(Tour.mark(clear, "jp_delete"));
		c.addView(row, k.lp(-1, -2, 12));
		sh.tour(WinTours.trialLog());
		sh.show(c);
		Log3.i(this, "JURNAL", "fereastra Jurnal de probă deschisă");
	}

	/** v3.020 (Fermier 3.0, faza 2): Today / Journal / Production / History, on frosted sheets. */
	private void showFarm3(long id, int tab) {
		Parcels.Parcel p = Parcels.get(this, id);
		if (p != null) rememberParcel(id);
		if (p == null) {
			home();
			return;
		}
		if (!"farm3".equals(screen)) Log.i(this, "FERMIER", "fermier 3.0: " + p.name);
		scr("farm3");
		bandOn(false);
		overlay = null;
		curId = id;
		f3 = tab;
		if (farm3 == null) farm3 = new Farm3Page(this, kit(), root, crops(), new Farm3Page.Host() {
			public void back() {
				f3 = -1;
				home();
			}

			public void stats(long sid) {
				f3 = farm3.tab();
				showStats(sid);
			}

			public void edit(Parcels.Parcel q) {
				f3 = farm3.tab();
				editBack = 3;
				curId = q.id;
				showEdit(q);
			}

			public void data(Parcels.Parcel q) {
				crops().parcelData(q, root);
			}

			public void placed() {
				fabSync();
			}

			public void export(Parcels.Parcel q, int kind) {
				if (kind < 2) statsPage().set(q, Parcels.data(FarmActivity.this, q.id), Parcels.season(FarmActivity.this, q, false));
				exportStats(q, kind);
			}
		});
		farm3.changed = new Runnable() {
			public void run() {
				if (companion != null) companion.saved();
			}
		};
		TerrainLayer.sync(this, Parcels.all(this), null);
		farm3.show(id, tab);
	}

	/** v3.031: the companion opens the window of a kind of record on a parcel (Fermier 3.0: the "Note" choices; 2.0: the "Înregistrează" row). */
	private void companionWork(int kind, Parcels.Parcel p) {
		if (Demo3.on(this)) {
			showFarm3(p.id, Farm3Page.TODAY);
			farm3.noteKind(kind, p);
			return;
		}
		if (kind == CompanionText.SOW) {
			editBack = 0;
			showEdit(p);
			return;
		}
		showStats(p.id);
		crops().attach(root);
		if (kind == CompanionText.HARVEST) crops().harvestAsk(p, -1);
		else if (kind == CompanionText.IRRIG) crops().irrigation(p, null);
		else if (kind == CompanionText.MEAS) crops().measurement(p, null);
		else if (kind == CompanionText.TREAT) crops().treatment(p, null);
		else crops().note(p, null);
	}

	/** v2.280: the crops of the parcel page (records, phases, harvest). */
	CropUi crops() {
		if (crops == null) crops = new CropUi(this, kit(), new Runnable() {
			public void run() {
				if (screen.equals("stats")) showStats(curId);
				else if (screen.equals("farm3") && farm3 != null) farm3.refresh();
				if (companion != null) companion.saved();
			}
		});
		crops.onMap = new CropUi.OnMap() {
			public void show(Parcels.Parcel p) {
				showOnMap(p.id);
			}
		};
		crops.resow = new CropUi.Resow() {
			public void resow(Parcels.Parcel p, char code) {
				editBack = screen.equals("stats") ? 1 : 0;
				editor = null; // the state read again: the crop has just been closed
				showEdit(p);
				if (editor != null) editor.resow(code);
			}
		};
		return crops;
	}

	/** v2.001: the Statistics as a PDF report or a CSV table, in Downloads. */
	private void exportStats(final Parcels.Parcel p, final int kind) {
		if (kind == 0) StatsExport.withTerrain(this, p, dark, new Runnable() {
			public void run() {
				exportNow(p, kind);
			}
		});
		else exportNow(p, kind);
	}

	private void exportNow(Parcels.Parcel p, int kind) {
		try {
			if (kind == 2) {
				// phase 11: the whole parcel, even when a subparcel's statistics are on show
				Parcels.Parcel whole = Parcels.get(this, p.id);
				if (whole == null) whole = p;
				byte[] zip = CropStore.fullExport(this, whole);
				if (zip == null) toast(Tr.t("Nothing to export", "Nimic de exportat"));
				else {
					save(zip, ro.meteoalarm.android.core.FullExport.fileName(whole.name, Farm.date(Calendar.getInstance(), 0)), "application/zip");
					Log.i(this, "FERMIER", "export complet: " + pdfName);
				}
				return;
			}
			boolean asPdf = kind == 0;
			StatsExport ex = new StatsExport(this, statsPage(), dark);
			String base = "MeteoAlarm-" + Tr.t("Statistics", "Statistici") + "-" + p.name.replaceAll("[^A-Za-z0-9ĂÂÎȘȚăâîșț_-]+", "-") + "-" + Farm.date(Calendar.getInstance(), 0);
			if (asPdf) save(ex.pdf(), base + ".pdf", "application/pdf");
			else save(ex.csv().getBytes("UTF-8"), base + ".csv", "text/csv");
			Log.i(this, "FERMIER", "statistici salvate: " + pdfName);
		} catch (Exception e) {
			Log.e(this, "FERMIER", "export statistici", e);
			toast(Tr.t("The file could not be saved: ", "Fișierul nu a putut fi salvat: ") + e.getClass().getSimpleName());
		}
	}

	/** The scroll positions of the scrolling views under V, in order. */
	private static void scrolls(View v, List<int[]> out) {
		List<View> views = new java.util.ArrayList<View>();
		scrollViews(v, views);
		for (View x : views) out.add(new int[] { x.getScrollX(), x.getScrollY() });
	}

	private static void scrollViews(View v, List<View> out) {
		if (v instanceof ScrollView || v instanceof android.widget.HorizontalScrollView) out.add(v);
		if (v instanceof ViewGroup) {
			ViewGroup g = (ViewGroup) v;
			for (int k = 0; k < g.getChildCount(); k++) scrollViews(g.getChildAt(k), out);
		}
	}

	/** v3.33 (Viorel): a fixed line at the bottom of the parcel page saying when the data were updated. */
	private void addStatus(LinearLayout page, long f, float tx, Parcels.Parcel p) {
		page.addView(rule(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1))));
		// v3.50 (Viorel): the coordinates at the left, "Updated" at the right, as big as the source
		// at most; "Updated" smaller when the two would touch.
		float sz = tx - 1; // the coordinates (v3.51)
		LinearLayout line = new LinearLayout(this);
		line.setGravity(Gravity.CENTER_VERTICAL);
		line.setPadding(px(16), px(6), px(16), px(8));
		String c = coords(p.lat, p.lon);
		TextView co = text(c, sz, false, dim);
		co.setSingleLine(true);
		line.addView(co, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		String u = Tr.t("updated ", "actualizat ");
		String up = f > 0 ? u.substring(0, 1).toUpperCase() + u.substring(1) + time(f) : "";
		float us = Math.min(tx, tableSp()) - 0.5f; // v3.52: "Updated" 0.5 smaller than the page's texts
		Paint pc = new Paint(co.getPaint()), pu = new Paint(co.getPaint());
		float scale = TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity;
		int room = getResources().getDisplayMetrics().widthPixels - px(32) - px(12);
		for (; us > 8; us -= 0.5f) {
			pu.setTextSize(us * scale);
			if (pc.measureText(c) + pu.measureText(up) <= room) break;
		}
		status = text(up, us, false, dim);
		status.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
		status.setMaxLines(2);
		LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		sl.leftMargin = px(12);
		line.addView(status, sl);
		page.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
	}

	/** "07.11" (or "11/7") of a date "2026-11-07". */
	private String shortDate(String iso) {
		String t = dateText(iso);
		return t.length() == 0 ? t : t.substring(0, imp ? t.lastIndexOf('/') : 5);
	}

	/** S in bold DIM on one line, at SP or smaller until it fits WIDTH pixels (v3.31: titles on one line). */
	private TextView oneLine(String s, float sp, int width) {
		TextView t = text(s, sp, true, dim);
		t.setSingleLine(true);
		Paint pt = new Paint(t.getPaint());
		float scale = TextSize.get(this) * getResources().getDisplayMetrics().scaledDensity;
		float z = sp;
		for (; z > 9; z -= 0.5f) {
			pt.setTextSize(z * scale);
			if (pt.measureText(s) <= width) break;
		}
		t.setTextSize(z * TextSize.get(this));
		return t;
	}

	/** The line between the fixed boxes and the tables. */
	private View rule() {
		View v = new View(this);
		v.setBackgroundColor(ink);
		return v;
	}

	/**
	 * TITLE on one line, then the table (or NONE when it has no rows), AVAIL pixels wide; MENU
	 * (v3.31, Viorel): a ⚙︎ button left of the title opens these commands (the period).
	 */
	private void addTable(LinearLayout col, String title, String[] head, List<String[]> rows, boolean[] right, int avail, boolean fit, String none, float tx,
			final List<Item> menu) {
		if (rows.isEmpty() && none == null) return;
		LinearLayout tr = new LinearLayout(this);
		tr.setGravity(Gravity.CENTER_VERTICAL);
		int room = avail;
		if (menu != null) {
			final View mb = burger();
			mb.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					openMenu(menu, v);
				}
			});
			int bs = px(42);
			LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(bs, bs);
			ml.rightMargin = px(10);
			tr.addView(mb, ml);
			room -= bs + px(10);
		}
		tr.addView(oneLine(title, tx, room));
		col.addView(tr, wide(col.getChildCount() == 0 ? 0 : 18));
		if (rows.isEmpty()) col.addView(text(none, tx, false, ink), wide(6));
		else col.addView(table(head, rows, right, avail, fit), wide(6));
	}

	/** A small framed ⚙︎ button (three lines, drawn). */
	private View burger() {
		View v = new View(this) {
			final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);

			@Override
			protected void onDraw(Canvas c) {
				pt.setColor(ink);
				pt.setStrokeWidth(dp * 2.2f);
				pt.setStrokeCap(Paint.Cap.ROUND);
				float w = getWidth(), h = getHeight(), x0 = w * 0.27f, x1 = w * 0.73f;
				for (int k = -1; k <= 1; k++) c.drawLine(x0, h / 2f + k * h * 0.17f, x1, h / 2f + k * h * 0.17f, pt);
			}
		};
		v.setBackground(frame(btn, 10));
		v.setContentDescription(Tr.t("Period", "Perioada"));
		return v;
	}

	/** v3.31 (Viorel): what the PDF button does, then Save? with No on the left and Yes on the right. */
	private void askPdf(final Parcels.Parcel p, final PdfData pd) {
		Log.i(this, "FERMIER", "buton PDF: " + p.name);
		AlertDialog.Builder d = dialog();
		d.setTitle(Tr.t("Save as PDF?", "Salvezi ca PDF?"));
		d.setMessage(Tr.t("The app makes a PDF with the boxes and the two tables of this parcel and saves it in Downloads.",
				"Aplicația face un PDF cu casetele și cele două tabele ale acestei parcele și îl salvează în Descărcări."));
		d.setNegativeButton(Tr.t("No", "Nu"), null);
		d.setPositiveButton(Tr.t("Yes", "Da"), new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface di, int w) {
				pdf(p, pd);
			}
		});
		Dlg.show(d);
	}

	/** Off the main thread: the parcel's data; the page again when they come. */
	private void download(final Parcels.Parcel p) {
		if (status != null) status.setText(Tr.t("Downloading from Open-Meteo…", "Descarc de la Open-Meteo…"));
		final android.content.Context app = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				Exception err = null;
				try {
					Parcels.fetch(app, p);
				} catch (Exception e) {
					err = e;
					Log.e(app, "FERMIER", "parcela " + p.name + ": " + Fetcher.reason(e, false));
				}
				final Exception fe = err;
				ui.post(new Runnable() {
					public void run() {
						if (isFinishing() || !(screen.equals("parcel") || screen.equals("stats")) || curId != p.id) return;
						if (fe == null) {
							if (screen.equals("stats")) showStats(p.id);
							else showParcel(p.id);
							return;
						}
						// Viorel: say that the data come later and are notified.
						Parcels.pending(FarmActivity.this, p.id);
						String msg = Tr.t("Open-Meteo is not answering now (", "Open-Meteo nu răspunde acum (") + Fetcher.reason(fe, !Tr.ro())
								+ Tr.t("). When access is back, the app downloads the parcel's data by itself.",
										"). Când accesul revine, aplicația descarcă singură datele parcelei.");
						// v3.50: the bottom line is short; the whole message also as a toast.
						if (status != null) status.setText(msg);
						toast(msg);
					}
				});
			}
		}).start();
	}

	/** Asks before deleting parcel P with its statistics (v3.30: from the parcel's edit page). */
	private void askDelete(final Parcels.Parcel p) {
		AlertDialog.Builder d = dialog();
		d.setTitle(Tr.t("Delete ", "Ștergi ") + p.name + "?");
		d.setMessage(Tr.t("The parcel goes to the bin, where it is kept 15 days.", "Parcela trece în coș, unde se păstrează 15 zile."));
		d.setPositiveButton(Tr.t("Delete", "Șterge"), new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface di, int w) {
				Parcels.trash(FarmActivity.this, p.id);
				Log.i(FarmActivity.this, "FERMIER", "parcelă mutată în coș: " + p.name);
				stopLoc();
				listLat = Double.NaN;
				if (entry != null) finish();
				else home();
			}
		});
		d.setNegativeButton(Tr.t("Cancel", "Anulează"), null);
		Dlg.show(d);
	}

	private void pick(final boolean start, String oldest, String today, final long id) {
		String cur = start ? from : to;
		DatePickerDialog d = new DatePickerDialog(this, new DatePickerDialog.OnDateSetListener() {
			public void onDateSet(DatePicker v, int y, int m, int day) {
				String s = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, day);
				if (start) from = s;
				else to = s;
				if (from.compareTo(to) > 0) {
					if (start) to = from;
					else from = to;
				}
				showParcel(id);
			}
		}, Integer.parseInt(cur.substring(0, 4)), Integer.parseInt(cur.substring(5, 7)) - 1, Integer.parseInt(cur.substring(8, 10)));
		d.getDatePicker().setMinDate(millis(oldest));
		d.getDatePicker().setMaxDate(millis(today) + 86400000L - 1);
		Dlg.show(d);
	}

	private static long millis(String iso) {
		Calendar c = Calendar.getInstance();
		c.clear();
		c.set(Integer.parseInt(iso.substring(0, 4)), Integer.parseInt(iso.substring(5, 7)) - 1, Integer.parseInt(iso.substring(8, 10)));
		return c.getTimeInMillis();
	}

	// --- PDF -------------------------------------------------------------------------------------

	/** The page as an A4 PDF (v3.31: the boxes and both tables), saved in Downloads (Android 10+), else where the user picks. */
	private void pdf(Parcels.Parcel p, PdfData pd) {
		try {
			save(makePdf(p, pd), "MeteoAlarm-" + p.name.replaceAll("[^A-Za-z0-9ĂÂÎȘȚăâîșț_-]+", "-") + "-" + from + "_" + to + ".pdf", "application/pdf");
		} catch (Exception e) {
			Log.e(this, "FERMIER", "PDF", e);
			toast(Tr.t("The PDF could not be saved: ", "PDF-ul nu a putut fi salvat: ") + e.getClass().getSimpleName());
		}
	}

	/** The type of the file being saved (v2.001: PDF or CSV). */
	private String pdfMime = "application/pdf";

	/** Saves BYTES as NAME in Downloads (Android 10+), else where the user picks. */
	void save(byte[] bytes, String name, String mime) throws Exception {
		pdfBytes = bytes;
		pdfName = name;
		pdfMime = mime;
		{
			Log.i(this, "FERMIER", "fișier " + pdfName + " " + pdfBytes.length / 1024 + " KB");
			if (Build.VERSION.SDK_INT >= 29) {
				ContentValues v = new ContentValues();
				v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, pdfName);
				v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
				v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS);
				Uri u = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
				if (u == null) throw new Exception("MediaStore");
				OutputStream out = getContentResolver().openOutputStream(u);
				out.write(pdfBytes);
				out.close();
				saved(u);
			} else {
				Intent i = SavePlace.at(this, "doc", new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime)
						.putExtra(Intent.EXTRA_TITLE, pdfName));
				startActivityForResult(i, SAVE_PDF);
			}
		}
	}

	@Override
	protected void onActivityResult(int code, int res, Intent data) {
		if (porter().result(code, res, data)) return;
		if (code != SAVE_PDF || res != RESULT_OK || data == null || data.getData() == null || pdfBytes == null) return;
		try {
			OutputStream out = getContentResolver().openOutputStream(data.getData());
			out.write(pdfBytes);
			out.close();
			SavePlace.keep(this, "doc", data.getData());
			saved(data.getData());
		} catch (Exception e) {
			Log.e(this, "FERMIER", "PDF", e);
			toast(Tr.t("The PDF could not be saved: ", "PDF-ul nu a putut fi salvat: ") + e.getClass().getSimpleName());
		}
	}

	private void saved(final Uri u) {
		AlertDialog.Builder d = dialog();
		final boolean csv = !"application/pdf".equals(pdfMime);
		final boolean zip = "application/zip".equals(pdfMime);
		d.setTitle(zip ? Tr.t("Export saved", "Export salvat") : csv ? Tr.t("CSV saved", "CSV salvat") : Tr.t("PDF saved", "PDF salvat"));
		d.setMessage(Tr.t("In Downloads: ", "În Descărcări: ") + pdfName);
		d.setPositiveButton(Tr.t("Open", "Deschide"), new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface di, int w) {
				try {
					startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u, pdfMime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
				} catch (Exception e) {
					toast(zip ? Tr.t("No app on the phone opens ZIP files.", "Nicio aplicație din telefon nu deschide fișiere ZIP.")
							: csv ? Tr.t("No app on the phone opens CSV files.", "Nicio aplicație din telefon nu deschide fișiere CSV.")
							: Tr.t("No app on the phone opens PDF files.", "Nicio aplicație din telefon nu deschide fișiere PDF."));
				}
			}
		});
		d.setNegativeButton("OK", null);
		Dlg.show(d);
	}

	/** The PDF's pages: the title, the boxes in rows of 6 squares, the table of 12 hours, the days. */
	private byte[] makePdf(Parcels.Parcel p, PdfData pd) throws Exception {
		final PdfDocument doc = new PdfDocument();
		final int W = 595, H = 842, M = 40;
		Paint t = new Paint(Paint.ANTI_ALIAS_FLAG), b = new Paint(Paint.ANTI_ALIAS_FLAG), l = new Paint(Paint.ANTI_ALIAS_FLAG), f = new Paint(Paint.ANTI_ALIAS_FLAG);
		t.setColor(0xFF000000);
		b.setColor(0xFF000000);
		b.setTypeface(Fonts.bold());
		l.setColor(0xFF000000);
		l.setStrokeWidth(0.8f);
		l.setStyle(Paint.Style.STROKE);
		Calendar now = Calendar.getInstance();
		int[] pageNo = { 1 };
		PdfDocument.Page[] pg = { doc.startPage(new PdfDocument.PageInfo.Builder(W, H, 1).create()) };
		Canvas c = pg[0].getCanvas();
		float y = M;
		b.setTextSize(18);
		c.drawText(Tr.t("Parcel · ", "Parcelă · ") + p.name, M, y + 14, b);
		y += 32;
		t.setTextSize(10);
		c.drawText(Tr.t("Coordinates: ", "Coordonate: ") + coords(p.lat, p.lon), M, y, t);
		y += 14;
		c.drawText(Tr.t("Period: ", "Perioada: ") + pd.period + " (" + pd.days + Tr.t(" days)", " zile)"), M, y, t);
		y += 14;
		c.drawText(Tr.t("Made on ", "Generat la ") + dateText(Farm.date(now, 0)) + " " + time(now.getTimeInMillis()) + " · Meteo Alarm Android", M, y, t);
		y += 20;
		// The boxes: 6 squares in a row, the title in the top third, the value in the rest.
		int per = 6;
		float gap = 8, bw = (W - 2 * M - (per - 1) * gap) / per;
		b.setTextAlign(Paint.Align.CENTER);
		for (int k = 0; k < pd.boxes.size(); k++) {
			BoxSpec bs = pd.boxes.get(k);
			float x = M + (k % per) * (bw + gap);
			if (k > 0 && k % per == 0) y += bw + gap;
			f.setStyle(Paint.Style.FILL);
			f.setColor(bs.sum ? 0xFFC8C8C8 : 0xFFE8E6DC);
			c.drawRect(x, y, x + bw, y + bw / 3, f);
			c.drawRect(x, y, x + bw, y + bw, l);
			c.drawLine(x, y + bw / 3, x + bw, y + bw / 3, l);
			String tt = bs.title.toUpperCase();
			b.setTextSize(7.5f);
			String[] w = tt.split(" ");
			String[] lines = { tt };
			if (b.measureText(tt) > bw - 6 && w.length > 1) {
				int best = 1;
				float bm = Float.MAX_VALUE;
				for (int s2 = 1; s2 < w.length; s2++) {
					float m = Math.max(b.measureText(join(w, 0, s2)), b.measureText(join(w, s2, w.length)));
					if (m < bm) {
						bm = m;
						best = s2;
					}
				}
				lines = new String[] { join(w, 0, best), join(w, best, w.length) };
			}
			float ty = y + bw / 6 - (lines.length - 1) * 4.5f + 2.5f;
			for (String ln : lines) {
				c.drawText(ln, x + bw / 2, ty, b);
				ty += 9;
			}
			float vs = 16;
			b.setTextSize(vs);
			while (b.measureText(bs.value) > bw - 8 && vs > 7) b.setTextSize(vs -= 0.5f);
			c.drawText(bs.value, x + bw / 2, y + bw / 3 + (bw * 2 / 3) / 2 + vs * 0.36f, b);
		}
		b.setTextAlign(Paint.Align.LEFT);
		y += bw + 26;
		Object[] st = { c, y };
		st = pdfTable(doc, pg, pageNo, st, W, H, M, pd.t12, pd.h12, pd.hr, pd.r12, t, b, l);
		st = pdfTable(doc, pg, pageNo, st, W, H, M, pd.tdd, pd.hd, pd.dr, pd.rd, t, b, l);
		c = (Canvas) st[0];
		t.setTextSize(9);
		t.setColor(0xFF555555);
		c.drawText(Tr.t("Soil moisture and soil temperature are estimates, not measurements.", "Umiditatea și temperatura solului sunt estimări, nu măsurători."), M, H - M - 6, t);
		c.drawText(Tr.t("Source: Open-Meteo (open-meteo.com), weather models.", "Sursa: Open-Meteo (open-meteo.com), modele meteo."), M, H - M + 6, t);
		doc.finishPage(pg[0]);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		doc.writeTo(out);
		doc.close();
		return out.toByteArray();
	}

	/** A table in the PDF at the place ST {canvas, y}: its title, the head on a band, the rows; new pages as needed. */
	private Object[] pdfTable(PdfDocument doc, PdfDocument.Page[] pg, int[] pageNo, Object[] st, int W, int H, int M, String title, String[] head, List<String[]> rows,
			boolean[] right, Paint t, Paint b, Paint l) {
		Canvas c = (Canvas) st[0];
		float y = (Float) st[1];
		if (rows.isEmpty()) return st;
		int nc = head.length;
		float[] cw = new float[nc];
		t.setTextSize(10);
		b.setTextSize(10);
		float tot = 0;
		for (int k = 0; k < nc; k++) {
			cw[k] = b.measureText(head[k]);
			for (String[] r : rows) cw[k] = Math.max(cw[k], t.measureText(r[k]));
			cw[k] += 14;
			tot += cw[k];
		}
		float extra = (W - 2 * M - tot) / nc;
		for (int k = 0; k < nc; k++) cw[k] += extra;
		float rh = 16;
		if (y + 20 + 2 * rh > H - M - 20) {
			doc.finishPage(pg[0]);
			pageNo[0]++;
			pg[0] = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo[0]).create());
			c = pg[0].getCanvas();
			y = M;
		}
		b.setTextSize(11);
		c.drawText(title, M, y, b);
		y += 8;
		Paint band = new Paint();
		band.setColor(0xFFE8E6DC);
		for (int r = -1; r < rows.size(); r++) {
			if (y + rh > H - M - 20) {
				doc.finishPage(pg[0]);
				pageNo[0]++;
				pg[0] = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo[0]).create());
				c = pg[0].getCanvas();
				y = M;
			}
			String[] v = r < 0 ? head : rows.get(r);
			if (r < 0) c.drawRect(M, y, W - M, y + rh, band);
			float x = M;
			Paint pt = r < 0 ? b : t;
			pt.setTextSize(10);
			for (int k = 0; k < nc; k++) {
				float tw = pt.measureText(v[k]);
				c.drawText(v[k], right[k] ? x + cw[k] - 7 - tw : x + 7, y + rh - 4.5f, pt);
				c.drawRect(x, y, x + cw[k], y + rh, l);
				x += cw[k];
			}
			y += rh;
		}
		return new Object[] { c, y + 26 };
	}
}
