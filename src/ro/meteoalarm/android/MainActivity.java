package ro.meteoalarm.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

import android.Manifest;

import ro.meteoalarm.android.core.Tr;
import ro.meteoalarm.android.core.Area;
import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Visits;
import ro.meteoalarm.android.core.Countries;
import ro.meteoalarm.android.core.Screen;
import ro.meteoalarm.android.core.Texts;
import ro.meteoalarm.android.core.Warnings;
import ro.meteoalarm.android.core.Weather;

/**
 * Meteo Alarm Android: the Kindle weather clock on a phone. The weather is fetched every 15 minutes
 * while the screen is on (Refresher: also in the background) and kept on disk, so it opens at once offline.
 */
public final class MainActivity extends Activity implements WeatherView.Taps {
	static final String VERSION = "Meteo Alarm Android v" + BuildInfo.VER; // v2.260: from the manifest
	/** v5.25: the widget opened the app (its windows close, the town's main screen shows). */
	static final String FROM_WIDGET = "fromWidget";
	/** v2.240 (Nimbus idea 12.7): where a widget's tap leads ("compass"). */
	static final String WIDGET_GO = "widgetGo";
	/** v2.030: an earthquake notice opened the app: its bubble with the map shows. */
	static final String OPEN_QUAKE = "openQuake";
	/** v2.110: opened from the new-version notice: ⚙︎ › Check for updates. */
	static final String OPEN_UPDATE = "openUpdate", OPEN_COPY = "openCopy";
	private android.graphics.Typeface fReg, fBold;
	/** v2.030: the earthquake's bubble is waiting to be opened (a tap on its notice). */
	private boolean quakeWanted;
	private static final long WEATHER_MS = Refresher.SCREEN_ON_MS, LOW_BATTERY_MS = Refresher.LOW_BATTERY_MS;
	/** The app is on the screen (the refresh in the background then leaves the work to it). */
	static volatile boolean onScreen;

	private WeatherView view;
	private Screen s;
	private Cities cities;
	private SharedPreferences prefs;
	private final Handler handler = new Handler();
	private boolean fetching, asked;
	/**
	 * Farmer mode (v2.60): the town (the location's or the one picked, kept as "city") and the
	 * main screen shown: 0 the town's, else a parcel's id (kept as "farmPage").
	 */
	private Cities.City town;
	private long pageId;
	private boolean townFetching;
	private static final int REQ_PARCELS = 21, REQ_SAVE_DATA = 22, REQ_OPEN_DATA = 23, REQ_SAVE_LOG = 25; // v2.131: 24 was also REQ_SAVE_STATS (the saved log came out empty)
	private long lastTry, lastLocate, lastDone;
	static final long REPULL_MS = 10000;
	private Locator locator;
	private Updater updater;
	private BottomSheet sheet;
	private Bubble bubble;
	/** v2.020 (Viorel): the parcel's Statistics inside the main screen. */
	private android.widget.FrameLayout statsBox;
	/** The screen's position, for the log (v2.348). */
	private int orient;
	private StatsPage stats;
	/** v2.280: the crops of the parcel shown on the main screen. */
	private CropUi statsCrops;
	/** The season downloads tried in this run (once a day per parcel and sowing date). */
	private final java.util.Set<String> seasonTried = new java.util.HashSet<String>();
	private long seasonLoading = -1;
	private Countries countries;
	private HelpPanel help;
	/** v4.00: the big compass over the screen (a tap on the Compass box). */
	private CompassPanel compassPanel;
	/** v2.320: NAVIGARE's window. */
	private NavPanel navPanel;
	/** v5.00: the ⚙︎ Settings window. */
	private SettingsPanel settings;
	/** The text-size bar over the pages (SizeOverlay, v2.12). */
	private SizeOverlay sizer;
	/** v5.00: the blurred, darkened screen behind every open window (Glass). */
	private Glass.Backdrop backdrop;
	private static final long LOCATE_MS = 60 * 60000L;
	/** v2.143: why the last look started, for the log. */
	private String locWhy = "";

	private final Runnable tick = new Runnable() {
		public void run() {
			s.now = ro.meteoalarm.android.core.Zone.now();
			showNet();
			s.offline = s.fetched > 0 && System.currentTimeMillis() - s.fetched > 2 * interval() + 5 * 60000L;
			long iv = s.w == null ? 60000L : interval();
			if (System.currentTimeMillis() - Math.max(s.fetched, lastTry) >= iv) fetch();
			// A parcel shown (v2.60): the town's weather still comes, for the widgets and the notices.
			if (pageId != 0 && System.currentTimeMillis() - prefs.getLong("fetched", 0) >= interval()) fetchTownQuiet();
			// Farmer data without the last 24 hours (saved by v2.50, or not come): asked again, at most every 5 minutes (v2.61).
			// v3.11: also data saved before v3.10 (without the daily ET0, CAPE, the 16 days): the new boxes stayed empty until the next download.
			boolean oldFarm = s.farm != null && (s.farm.dEt0 == null || s.farm.dEt0.length == 0 || s.farm.cape == null);
			if (s.farmer && s.w != null && (Double.isNaN(s.rain24()) || oldFarm) && System.currentTimeMillis() - lastFarmTry >= 5 * 60000L) fetchFarm();
			usFarm();
			// The exact position at start and then every hour, while automatic location is on.
			if (autoLoc() && Locator.allowed(MainActivity.this) && System.currentTimeMillis() - lastLocate >= LOCATE_MS) {
				locWhy = lastLocate == 0 ? "la pornire" : "verificare automată";
				locate(false);
			}
			checkNight();
			view.invalidate();
			// Next tick at the start of the next minute, for the clock.
			handler.postDelayed(this, 60000 - System.currentTimeMillis() % 60000 + 50);
		}
	};

	private final BroadcastReceiver battery = new BroadcastReceiver() {
		public void onReceive(Context ctx, Intent i) {
			int lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
			int was = s.batt;
			boolean wasCh = s.charging;
			s.batt = lvl < 0 ? -1 : lvl * 100 / Math.max(1, sc);
			s.charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
			if (wasCh != s.charging || was / 5 != s.batt / 5)
				Log.i(MainActivity.this, "BATERIE", s.batt + "%" + (s.charging ? ", se încarcă" : ""));
			checkNight();
			view.invalidate();
		}
	};

	@Override
	protected void onCreate(Bundle b) {
		super.onCreate(b);
		orient = getResources().getConfiguration().orientation;
		Fonts.init(this);
		Intent st = getIntent();
		Log.i(this, "APP", "pornită " + VERSION + " · " + Log.device() + " · Android " + android.os.Build.VERSION.RELEASE
				+ (b != null ? " · recreată de sistem" : "") + " · de la: " + (st == null || st.getAction() == null ? "?" : st.getAction().replace("android.intent.action.", ""))
				+ " · task " + getTaskId());
		Log.exits(this);
		prefs = getSharedPreferences("settings", MODE_PRIVATE);
		// v3.11 (Viorel): the right-edge text-size bar is gone; a size set by it by mistake (it also grew the ⚙︎ menu) goes back to 100% once.
		if (!prefs.getBoolean("textReset311", false)) {
			Widget.prefs(this).edit().remove("textScale").apply();
			prefs.edit().putBoolean("textReset311", true).apply();
		}
		view = new WeatherView(this, this);
		s = view.screen;
		try {
			cities = new Cities(readAll(getAssets().open("cities.txt")));
		} catch (Exception e) {
			cities = new Cities("");
		}
		try {
			cities.addWorld(readAll(getAssets().open("world.txt")));
			// The United States (v2.30): towns of every state.
			cities.addUS(readAll(getAssets().open("us.txt")));
			countries = new Countries(readAll(getAssets().open("countries.txt")));
		} catch (Exception e) {
			countries = new Countries("");
		}
		// Towns found by the location, kept on the phone; v4.20 (Viorel): a place not in the app's
		// own list (a village) goes after 7 days without passing there, unless passed there often.
		for (List<Cities.City> l : cities.byCounty.values()) for (Cities.City c : l) builtIn.add(Visits.key(c));
		// v4.40: abroad and in the US too (the towns of world.txt and us.txt stay).
		for (List<Cities.City> l : cities.abroad.values()) for (Cities.City c : l) builtIn.add(Visits.key(c));
		for (List<Cities.City> l : cities.usStates.values()) for (Cities.City c : l) builtIn.add(Visits.key(c));
		Places.tidy(this);
		Kept.begin(this);
		OffMaps.resume(this);
		cleanNeighbourhoods();
		expirePlaces();
		for (String k : prefs.getString("myCities", "").split("\n")) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null) cities.put(c);
		}
		checkSensors();
		locator = new Locator(this);
		// The town from the phone's geocoder (the neighbourhood option is gone).
		locator.osm = false;
		sheet = new BottomSheet(this);
		updater = new Updater(this, sheet);
		pageId = prefs.getLong("farmPage", 0);
		applySettings();
		loadPage();
		final android.widget.FrameLayout root = new android.widget.FrameLayout(this);
		tourRoot = root;
		root.addView(view);
		// v3.031 (Viorel 30.12): the button with the robot's face beside the weather screen's own (?), which is drawn on the canvas
		robotMain = new RobotButton(this, s.dark);
		robotMain.centered = true;
		robotMain.setVisibility(View.GONE);
		root.addView(robotMain, new android.widget.FrameLayout.LayoutParams(1, 1));
		view.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
			public boolean onPreDraw() {
				robotMainPlace();
				return true;
			}
		});
		statsBox = new android.widget.FrameLayout(this);
		statsBox.setVisibility(View.GONE);
		root.addView(statsBox, new android.widget.FrameLayout.LayoutParams(0, 0));
		// v2.111 (Viorel): the floating buttons over the earthquake's information (it scrolls under them).
		View foot = new View(this) {
			boolean mine;

			@Override
			protected void onDraw(android.graphics.Canvas c) {
				if (s != null && s.quakeOn && statsBox.getVisibility() == View.VISIBLE) {
					view.drawFoot(c);
					// v2.113 (Viorel): the brightness bar over the information too (it was under it).
					view.drawBarAll(c, 0, 0);
				} else if (helpOver()) view.drawHelp(c); // v2.353: the (?) stays over the Statistics too
			}

			/** The parcel's Statistics are open, with no window of theirs over them. */
			private boolean helpOver() {
				return s != null && s.statsOn && !s.quakeOn && statsBox.getVisibility() == View.VISIBLE && statsBox.getChildCount() == 1;
			}

			@Override
			public boolean onTouchEvent(android.view.MotionEvent e) {
				// v2.113: with the bar shown, every touch goes to it (slide, moon, or a tap elsewhere hides it).
				if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN)
					mine = s != null && s.quakeOn && statsBox.getVisibility() == View.VISIBLE && (view.barOpen() || view.onFoot(e.getX(), e.getY()))
							|| helpOver() && !view.barOpen() && view.onHelp(e.getX(), e.getY());
				if (!mine) return false;
				view.dispatchTouchEvent(e);
				return true;
			}
		};
		view.foot = foot;
		root.addView(foot, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		root.addView(sheet);
		quakeWanted = getIntent() != null && getIntent().getBooleanExtra(OPEN_QUAKE, false);
		widgetGo(getIntent());
		if (getIntent() != null && getIntent().getBooleanExtra(OPEN_COPY, false)) {
			getIntent().removeExtra(OPEN_COPY);
			Log.i(this, "APP", "deschisă din notificarea de copie de rezervă");
			handler.postDelayed(new Runnable() {
				public void run() {
					if (!isFinishing()) openCopy();
				}
			}, 900);
		}
		if (getIntent() != null && getIntent().getBooleanExtra(OPEN_UPDATE, false)) {
			getIntent().removeExtra(OPEN_UPDATE);
			Log.i(this, "APP", "deschisă din notificarea de versiune nouă");
			handler.postDelayed(new Runnable() {
				public void run() {
					if (!isFinishing()) updater.check(true);
				}
			}, 900);
		}
		fReg = android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Regular.ttf");
		fBold = android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Bold.ttf");
		bubble = new Bubble(this, fReg, fBold);
		bubble.setDark(s.dark);
		bubble.setOnClose(new Runnable() {
			public void run() {
				hideBars();
				// v5.00: a window opened from the Settings (town, language, test state): back to the Settings, as they are now.
				if (settings != null && settings.isOpen()) view.post(new Runnable() {
					public void run() {
						if (settings.isOpen() && !bubble.isOpen()) onMenu();
					}
				});
			}
		});
		root.addView(bubble, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		help = new HelpPanel(this, android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Regular.ttf"),
				android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Bold.ttf"));
		help.setOnClose(new Runnable() {
			public void run() {
				hideBars();
			}
		});
		root.addView(help, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		compassPanel = new CompassPanel(this, android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Regular.ttf"),
				android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Bold.ttf"));
		compassPanel.setOnClose(new Runnable() {
			public void run() {
				panelHelpSync();
				hideBars();
			}
		});
		compassPanel.setOnNavigate(new Runnable() {
			public void run() {
				openNav();
			}
		});
		root.addView(compassPanel, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		navPanel = new NavPanel(this, android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Regular.ttf"),
				android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Bold.ttf"));
		navPanel.setOnClose(new Runnable() {
			public void run() {
				panelHelpSync();
				hideBars();
			}
		});
		root.addView(navPanel, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		panelHelp = HelpButton.add(this, root, s.dark, new View.OnClickListener() {
			public void onClick(View v) {
				helpPanel();
			}
		});
		panelHelp.setVisibility(View.GONE);
		settings = new SettingsPanel(this, android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Regular.ttf"),
				android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Bold.ttf"));
		settings.setOnClose(new Runnable() {
			public void run() {
				reopen = null;
				langMore = false;
				hideBars();
			}
		});
		root.addView(settings, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		// The text-size bar over the pages (v2.12): above every window, on the left like the brightness bar.
		sizer = new SizeOverlay(this, view.screen);
		root.addView(sizer, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		help.setSizer(sizer);
		help.setShow(new HelpPanel.Show() {
			public void show(String key) {
				openFromHelp(key);
			}
		});
		sheet.setSizer(sizer);
		backdrop = new Glass.Backdrop(this, view, sheet, bubble, help, compassPanel, settings);
		backdrop.setDark(s.dark);
		root.addView(backdrop, 2, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		backdrop.watch(root);
		cutout(root);
		setContentView(root);
		// v3.031 (Viorel 30.12): the farmer's robot is a guest here: in the tutorials, and for a few seconds when the farmer mode starts
		guest = Companion.guest(this, root, s.dark);
	}

	private Companion guest;

	/**
	 * v3.61 (Viorel): the page reaches up into the band of the camera (the hidden status bar was a
	 * black band there): the window uses the cutout's edges (Android 9+), the page's colour fills
	 * the band and the content starts right under the camera.
	 */
	private int lastBand = -1;
	private int cutLogged = -1;
	private int navLogged = -1;

	private void cutout(final android.widget.FrameLayout root) {
		if (Build.VERSION.SDK_INT < 28) return;
		try {
			WindowManager.LayoutParams lp = getWindow().getAttributes();
			// LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES = 1
			// v2.114 (Viorel): ALWAYS (3) on Android 11+, so the camera's side in landscape is the app's too.
			WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(lp, Build.VERSION.SDK_INT >= 30 ? 3 : 1);
			getWindow().setAttributes(lp);
			root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
				public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets in) {
					int l = 0, t = 0, r = 0;
					try {
						Object dc = in.getClass().getMethod("getDisplayCutout").invoke(in);
						if (dc != null) {
							l = (Integer) dc.getClass().getMethod("getSafeInsetLeft").invoke(dc);
							t = (Integer) dc.getClass().getMethod("getSafeInsetTop").invoke(dc);
							r = (Integer) dc.getClass().getMethod("getSafeInsetRight").invoke(dc);
						}
					} catch (Exception e) {
					}
					// v3.70 (Viorel): in portrait on a phone the band of the camera holds the clock,
					// the connection and the date (WeatherView draws them); the panels stay below it.
					android.content.res.Configuration cf = getResources().getConfiguration();
					int band = t > 0 && cf.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT && cf.smallestScreenWidthDp < 600 ? t : 0;
					// v3.91 (Viorel): the status bar is hidden, so its room goes to the page (only the camera stays free).
					@SuppressWarnings("deprecation")
					int stable = in.getStableInsetTop();
					int pt = band > 0 ? 0 : t;
					// v2.285 (Viorel, Motorola Edge 50 Fusion log 02.12): from Android 15 (targetSdk 36) the
					// window reaches under the phone's navigation too (the three buttons or the gesture
					// line), so the page keeps clear of it here: below it in portrait, at its side in
					// landscape. The decor's page colour fills the bar's room. Before, the window did it.
					// v2.286 (Viorel, A52s 02.12: a white box under the three buttons): before Android 15 the
					// window now also reaches under the bar (hideBars: transparent bar, no scrim), so the
					// same padding applies from Android 9 and the page's colour fills the bar's room.
					int nl = 0, nr = 0, nb = 0;
					if (Build.VERSION.SDK_INT >= 30 || Build.VERSION.SDK_INT == 29) {
						// Android 15+: the whole bar (the window always reaches under it); before: only the
						// part that can be tapped (the three buttons), so a gesture line takes no room.
						android.graphics.Insets nav = Build.VERSION.SDK_INT >= 35 ? in.getInsets(android.view.WindowInsets.Type.navigationBars())
								: Build.VERSION.SDK_INT >= 30 ? in.getInsets(android.view.WindowInsets.Type.tappableElement()) : in.getTappableElementInsets();
						nl = nav.left;
						nr = nav.right;
						nb = nav.bottom;
					} else {
						@SuppressWarnings("deprecation")
						int sl = in.getSystemWindowInsetLeft(), sr = in.getSystemWindowInsetRight(), sb = in.getSystemWindowInsetBottom();
						nl = sl;
						nr = sr;
						nb = sb;
					}
					l = Math.max(l, nl);
					r = Math.max(r, nr);
					int navKey = nl * 1000000 + nr * 1000 + nb;
					if (cutLogged != t * 10000 + stable || navLogged != navKey) {
						cutLogged = t * 10000 + stable;
						navLogged = navKey;
						Log.i(MainActivity.this, "APP", "margini ecran: decupaj sus " + t + " px, bara de stare " + stable + " px" + (band > 0 ? " -> banda camerei folosită" : "")
								+ ("; bara de navigare jos " + nb + " px" + (nl + nr > 0 ? ", stânga " + nl + ", dreapta " + nr + " px" : "")));
					}
					if (v.getPaddingTop() != pt || v.getPaddingLeft() != l || v.getPaddingRight() != r || v.getPaddingBottom() != nb || band != lastBand) {
						v.setPadding(l, pt, r, nb);
						lastBand = band;
						view.band(band);
						View[] panels = { sheet, help, sizer, settings };
						for (View p : panels) {
							if (p == null || !(p.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) continue;
							ViewGroup.MarginLayoutParams mp = (ViewGroup.MarginLayoutParams) p.getLayoutParams();
							if (mp.topMargin != band) {
								mp.topMargin = band;
								p.setLayoutParams(mp);
							}
						}
						Log.i(MainActivity.this, "APP", "decupaj cameră: stânga " + l + ", sus " + t + ", dreapta " + r + ", jos " + nb + " px" + (band > 0 ? "; ceas, rețea și dată în banda camerei" : ""));
						// v2.115: after the layout (before it, the sizes were the old side's).
						handler.postDelayed(new Runnable() {
							public void run() {
								android.util.DisplayMetrics real = new android.util.DisplayMetrics();
								getWindowManager().getDefaultDisplay().getRealMetrics(real);
								int[] at = new int[2];
								view.getLocationOnScreen(at);
								Log.i(MainActivity.this, "APP", "fereastra " + getWindow().getDecorView().getWidth() + "x" + getWindow().getDecorView().getHeight() + " px de la x " + at[0] + ", ecranul " + real.widthPixels + "x" + real.heightPixels + " px");
							}
						}, 600);
					}
					return in;
				}
			});
		} catch (Exception e) {
			Log.w(this, "APP", "decupaj cameră indisponibil: " + e);
		}
	}

	@Override
	public void onBackPressed() {
		if (demo != null && demo.touring()) demo.end();
		else if (tour != null && tour.active()) tour.end();
		else if (stats != null && stats.touring()) stats.endTour();
		else if (sizer != null && sizer.isOpen()) sizer.hide();
		else if (navPanel != null && navPanel.isOpen()) navPanel.hide();
		else if (compassPanel != null && compassPanel.isOpen()) compassPanel.hide();
		else if (bubble.isOpen()) bubble.hide();
		else if (settings != null && settings.isOpen()) settings.hide();
		else if (help.isOpen()) help.hide();
		else if (sheet.isOpen()) {
			if (sheet.isCancelable()) sheet.cancel();
		} else if (s.statsOn) {
			if (statsCrops != null && statsCrops.closeSheet()) return;
			if (stats == null || !stats.closeSheet()) closeStats();
		} else if (s.quakeOn) closeQuakeInfo();
		else super.onBackPressed();
	}

	/** About the app: shown once at the first start (before the location question) and from ⚙︎ › Despre. */
	private String aboutText() {
		boolean en = s.T.en;
		return Updater.howTo(en) + "\n\n"
				+ Tr.t("This is a test version of Meteo Alarm Android.", "Aceasta este o versiune de test a Meteo Alarm Android.") + "\n\n"
				+ Tr.t("No data collected: no account, no ads, no statistics. To get the weather, only the place's coordinates are sent to Open-Meteo (weather, pollen) and, when Open-Meteo is overloaded, to MET Norway (weather); the warnings come from MeteoAlarm, the earthquakes from EMSC (seismicportal.eu).",
						"Nu colectăm date: fără cont, fără reclame, fără statistici. Pentru vreme se trimit doar coordonatele localității către Open-Meteo (vremea, polenul) și, când Open-Meteo e supraîncărcat, către MET Norway (vremea); avertizările vin de la MeteoAlarm (ANM), cutremurele de la EMSC (seismicportal.eu).") + "\n\n"
				+ (Region.showUS(this) ? Tr.t("In the United States the warnings come from the National Weather Service (api.weather.gov) and the earthquakes from USGS (earthquake.usgs.gov); they get only the town's coordinates too.",
						"În Statele Unite avertizările vin de la National Weather Service (api.weather.gov), iar cutremurele de la USGS (earthquake.usgs.gov); și ele primesc doar coordonatele localității.") + "\n\n" : "")
				+ Tr.t("Location: used to show the weather where you are, at start and once an hour. To name the town, the coordinates go to OpenStreetMap (or the phone's geocoder), which also gives the town's boundary. Towns found, with where you were, are kept only on the phone. The app asks for it with an explanation at the first start; if you say no, you choose the town from the list and it asks again only after an update.",
						"Locația: o folosim ca să arătăm vremea acolo unde ești, la pornire și o dată pe oră. Pentru numele localității, coordonatele merg la OpenStreetMap (sau la geocoderul telefonului), de unde vin și granițele localității. Localitățile găsite, cu locul exact, rămân doar pe telefon. Aplicația o cere cu o explicație la prima pornire; dacă refuzi, alegi localitatea din listă și te mai întreabă doar după o actualizare.") + "\n\n"
				+ Tr.t("Notifications (only if you agree): rain or snow starting, new weather warnings for your town, earthquakes of magnitude 3 or more in your country. Each event once. Turn them on or off in ⚙︎ › Notifications.",
						"Notificări (doar cu acordul tău): ploaie sau ninsoare care începe, avertizări meteo noi pentru localitatea ta, cutremure cu magnitudinea 3 sau mai mare în țara ta. Fiecare eveniment o dată. Le pornești sau oprești din ⚙︎ › Notificări.") + "\n\n"
				+ Tr.t("Language: at the first start the phone's language (when the app has it, else English), then the one chosen in ⚙︎ › Language.",
						"Limba: la prima pornire limba telefonului (dacă aplicația o are, altfel engleza), apoi cea aleasă în ⚙︎ › Limba.") + "\n\n"
				// v2.349: the attributions live in their own page (SourcesText).
				+ Tr.t("Sources and licences: ⚙︎ › About.", "Surse și licențe: ⚙︎ › Despre.") + "\n\n"
				+ Tr.t("Sensors: the app reads the battery state (night clock while charging), the phone's light sensor with ⚙︎ › Theme › Automatic (phone sensor), and the compass, which turns the wind arrow with the phone. What the phone does not have is turned off. Nothing leaves the phone.",
						"Senzori: aplicația citește starea bateriei (ceasul de noapte la încărcare), senzorul de lumină al telefonului cu ⚙︎ › Temă › Automat (senzor telefon) și busola, care rotește săgeata vântului după telefon. Ce nu are telefonul se dezactivează. Nimic nu pleacă de pe telefon.") + "\n\n"
				+ Tr.t("Updates: ", "Actualizări: ") + Updater.howTo(en) + " "
				+ Tr.t("The app checks only when you tap Check for updates; Download opens the new version in the browser and you install it from the downloaded file.",
						"Aplicația verifică doar când apeși Verifică actualizări; Descarcă deschide versiunea nouă în browser, iar tu o instalezi din fișierul descărcat.") + "\n\n"
				+ Updater.protectNote(en) + "\n\n" + Updater.autoBlocker();
	}

	private void welcome() {
		sheet.show(VERSION, aboutText(), Tr.t("I understand", "Am înțeles"), new Runnable() {
			public void run() {
				prefs.edit().putBoolean("welcomed", true).putString("seenVersion", updater.installed()).apply();
				consents();
			}
		}, null);
	}

	/** With the app open the screen is on: every 15 minutes, every hour below 25% battery (not charging). */
	private long interval() {
		if (Refresher.storm(this)) return Refresher.STORM_MS;
		return s.batt >= 0 && s.batt < Refresher.LOW_BATTERY && !s.charging ? LOW_BATTERY_MS : WEATHER_MS;
	}

	/** v2.116: the theme the views of their own were built in. */
	private Boolean themeShown;

	private void applySettings() {
		s.T = new Texts(Lang.apply(this));
		Cities.City c = Cities.City.fromKey(prefs.getString("city", ""));
		if (c == null) c = cities.find("Călărași");
		if (c == null) c = new Cities.City("Călărași", "Călărași", 44.2058, 27.3306);
		// Keep the town shown even when it was never picked, so the widget finds it too.
		if (prefs.getString("city", "").length() == 0) prefs.edit().putString("city", c.key()).apply();
		town = c;
		pageState();
		applyUnits();
		// No neighbourhood after the town any more (Viorel 2026-11-02).
		s.district = "";
		// Theme: "light" (Kindle), "dark" (Claude colours), "auto" (follows the phone's dark mode) or
		// "sensor" (dark when the room is dark, from the light sensor).
		ro.meteoalarm.android.core.Theme.pal = prefs.getInt("palette", 0);
		ro.meteoalarm.android.core.WxIcon.set = Fetcher.iconTheme(prefs); // v5.20
		String theme = prefs.getString("theme", "auto");
		boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
		s.dark = theme.equals("dark") || (theme.equals("auto") && night) || (theme.equals("sensor") && roomDark);
		s.wxLayer = prefs.getInt("homeMapLayer", 2);
		s.wxStyle = prefs.getInt("homeMapStyle", 0);
		listenLight(theme.equals("sensor") && resumed);
		applyBrightness();
		s.autoLoc = autoLoc();
		s.sensorTheme = theme.equals("sensor");
		barColours();
		view.setBackgroundColor(ro.meteoalarm.android.core.Theme.page(s.dark));
		hideBars();
		getWindow().getDecorView().setBackgroundColor(ro.meteoalarm.android.core.Theme.page(s.dark));
		// v2.116 (Viorel): another theme: the earthquake's information (and the Statistics) built
		// again in the new colours (they are views of their own, not drawn by the screen).
		if (themeShown != null && themeShown != s.dark) {
			if (s.quakeOn) refreshQuakeInfo();
			if (s.statsOn) refreshStats();
		}
		themeShown = s.dark;
		if (prefs.getBoolean("keepOn", true)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		else if (!s.nightClock) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		if (sheet != null) sheet.setDark(s.dark);
		if (bubble != null) bubble.setDark(s.dark);
		if (backdrop != null) backdrop.setDark(s.dark);
		if (updater != null) updater.en = s.T.en;
	}

	// --- Main screens of farmer mode (v2.60) --------------------------------------------

	/** Parcel P as a place: its name, the nearest town's country and county (for the warnings). */
	private Cities.City placeOf(Parcels.Parcel p) {
		Cities.City n = cities.nearest(p.lat, p.lon);
		if (n == null) n = town;
		String name = p.name.replace('|', '/');
		return new Cities.City(n.country, n.county, name, p.lat, p.lon, n.match);
	}

	/** The parcels in the screens' order (none outside farmer mode). */
	private List<Parcels.Parcel> pageList() {
		return prefs.getBoolean("farmer", false) ? Parcels.sorted(this) : new ArrayList<Parcels.Parcel>();
	}

	/** v2.150 (Viorel): the other towns of the list, each with a main screen after the first town's. */
	List<Cities.City> places() {
		List<Cities.City> l = new ArrayList<Cities.City>();
		for (String k : prefs.getString("screens", "").split("\n")) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null && (town == null || !c.same(town))) l.add(c);
		}
		return l;
	}

	/** v2.150: the ids of all main screens in order: 0 the first town, the other towns (&lt; 0), the parcels (&gt; 0). */
	private long[] pageIds() {
		List<Cities.City> pl = places();
		List<Parcels.Parcel> l = pageList();
		long[] ids = new long[1 + pl.size() + l.size()];
		for (int k = 0; k < pl.size(); k++) ids[1 + k] = Fetcher.placeId(pl.get(k));
		for (int k = 0; k < l.size(); k++) ids[1 + pl.size() + k] = l.get(k).id;
		return ids;
	}

	/** The place, the name and the dots of the main screen PAGE_ID (the town's when it is gone). */
	private void pageState() {
		List<Cities.City> pl = places();
		List<Parcels.Parcel> l = pageList();
		Parcels.Parcel p = null;
		Cities.City pc = null;
		int idx = -1;
		if (pageId == 0) idx = 0;
		for (int k = 0; k < pl.size(); k++) if (Fetcher.placeId(pl.get(k)) == pageId) {
			pc = pl.get(k);
			idx = 1 + k;
		}
		for (int k = 0; k < l.size(); k++) if (l.get(k).id == pageId) {
			p = l.get(k);
			idx = 1 + pl.size() + k;
		}
		if (idx < 0) {
			pageId = 0;
			idx = 0;
			prefs.edit().putLong("farmPage", 0).apply();
		}
		s.pages = 1 + pl.size() + l.size();
		s.page = idx;
		s.townPages = 1 + pl.size();
		// v5.30: the tabs: the towns, then the parcels (a "+" follows them).
		String[] tn = new String[s.pages];
		tn[0] = town == null ? "" : town.name;
		for (int k = 0; k < pl.size(); k++) tn[1 + k] = pl.get(k).name;
		for (int k = 0; k < l.size(); k++) tn[1 + pl.size() + k] = l.get(k).name.replace('|', '/');
		s.tabNames = tn;
		s.parcel = p == null ? null : p.name;
		s.city = p != null ? placeOf(p) : pc != null ? pc : town;
		usFarm();
	}

	/** v3.10: in farmer mode, in the US, the NWS grid, the drought and the storm reports of the place shown. */
	private void usFarm() {
		if (!s.farmer || s.city == null || !s.city.us()) {
			s.us = null;
			return;
		}
		s.us = UsFetch.get(s.city.lat, s.city.lon);
		UsFetch.refresh(this, s.city.lat, s.city.lon, new Runnable() {
			public void run() {
				view.invalidate();
			}
		});
	}

	/** Shows main screen ID (0 the town's, else a parcel's) with what is saved, and downloads when old. */
	private void showPage(long id) {
		showPage(id, false);
	}

	/**
	 * Main screen ID. QUIET (v2.90, while a finger slides the screens): only its saved data are
	 * shown, it is not remembered, logged or downloaded until the finger lets it stay (pageDone).
	 */
	private void showPage(long id, boolean quiet) {
		boolean other = id != pageId;
		pageId = id;
		if (!quiet) prefs.edit().putLong("farmPage", id).apply();
		pageState();
		applyUnits();
		if (quiet) {
			clearPage();
			loadPage();
			view.invalidate();
			return;
		}
		if (other) Log.i(this, "FERMIER", "ecran principal: " + (s.parcel == null ? s.city.label() : "parcela " + s.parcel));
		clearPage();
		loadPage();
		view.invalidate();
		// v2.020 (Viorel): another parcel keeps the Statistics open, with its own data; the town closes them.
		if (s.statsOn) {
			if (pageId <= 0 || !s.farmer) closeStats();
			else refreshStats();
		}
		if (other) closeQuakeInfo();
		if (System.currentTimeMillis() - s.fetched >= interval()) {
			lastTry = 0;
			fetch();
		}
	}

	/** The main screen before the finger started sliding (v2.90). */
	private long pagePrev;

	/** v2.90: the finger slides toward the next (+1) or previous (-1) screen: shows it quietly. */
	public boolean pagePeek(int step) {
		long[] ids = pageIds();
		int to = s.page + step;
		if (ids.length < 2 || to < 0 || to >= ids.length) return false;
		bubble.hide();
		pagePrev = pageId;
		showPage(ids[to], true);
		return true;
	}

	/** v2.90: the finger went back: the screen it started from. */
	public void pageBack() {
		showPage(pagePrev, true);
	}

	/** v2.90: the finger let the new screen stay: remembered, and downloaded when old. */
	public void pageDone() {
		long id = pageId;
		pageId = pagePrev;
		showPage(id);
	}

	/** Forgets the data of the screen shown (before another's are loaded). */
	/** v2.010 (Viorel): "Rapiță · semănat 10 sept" for the status card ("" without a crop). */
	private String cropLine(Parcels.Parcel p) {
		ro.meteoalarm.android.core.Agro.Crop c = p.crop();
		if (c == null) return "";
		String t = c.name();
		if (p.sow.length() == 10) try {
			int m = Integer.parseInt(p.sow.substring(5, 7)) - 1, day = Integer.parseInt(p.sow.substring(8, 10));
			String l = Tr.lang();
			String mo = new java.text.DateFormatSymbols(new java.util.Locale(l.equals("us") ? "en" : l)).getShortMonths()[m].replace(".", "");
			t += " · " + Tr.t("sown ", "semănat ") + (l.equals("us") ? mo + " " + day : day + " " + mo);
		} catch (Exception e) {
			// a broken date: the crop alone
		}
		return t;
	}

	private void clearPage() {
		s.crop = null;
		s.cropLine = "";
		s.w = null;
		s.warns = null;
		s.quakes = null; s.quakesFelt = null;
		s.farm = null;
		s.pollenLvl = -1;
		s.pollenPlant = "";
		s.aqi = -1;
		s.fetched = 0;
		s.error = "";
		s.failReason = "";
		s.source = "";
		s.hours.scroll = 0;
		s.rain.scroll = 0;
		s.info.scroll = 0;
		s.grid.scroll = 0;
		s.alerts.scroll = 0;
		s.pageS.scroll = 0;
		s.days2.scroll = 0;
	}

	/** v5.30: a tap on a tab: that main screen; on "+": the parcels' page (to add one). */
	public void onTab(int k) {
		long[] ids = pageIds();
		if (k >= ids.length) {
			// v5.50 (Viorel): straight to the new parcel's box. v2.140 (Viorel): it asks first.
			Log.i(this, "FERMIER", "tab +: întrebare parcelă nouă");
			askNewParcel(this, s.dark, -1, new Runnable() {
				public void run() {
					Log.i(MainActivity.this, "FERMIER", "tab +: parcelă nouă");
					startActivityForResult(new Intent(MainActivity.this, FarmActivity.class).putExtra("dark", s.dark).putExtra("add", true), REQ_PARCELS);
				}
			});
			return;
		}
		if (k == s.page) {
			// The tab of the screen shown: back to its top.
			if (s.pageS.scroll > 0) {
				s.pageS.scroll = 0;
				view.invalidate();
			}
			return;
		}
		bubble.hide();
		Log.i(this, "GEST", "tab " + k);
		showPage(ids[k]);
	}

	/** v5.30: the small farmer button next to the buttons: farmer mode off. */
	public void onFarmButton() {
		Log.i(this, "GEST", "butonul fermier");
		toggleFarmer();
	}

	// --- v2.353 (Viorel 26.12): the (?) of Farmer mode on the main screen ------------------------------

	private android.widget.FrameLayout tourRoot;
	private Tour tour;
	/** v2.354: the Weather or the Navigation tutorial, over the main screen. */
	private DemoPage demo;

	/** v3.023: where Help was, while a tutorial opened from it runs; null: the tutorial was not opened from Help. */
	private int[] helpBack;

	/** A tutorial from a card of Help: KEY is "topic:mark". Help comes back at the same card when it ends. */
	private void openFromHelp(String key) {
		int c = key.indexOf(':');
		String topic = key.substring(0, c), mark = key.substring(c + 1);
		Log.i(this, "TUTORIAL", "din Ajutor: " + key);
		helpBack = help.place();
		help.hide();
		if (topic.equals("farmer"))
			startActivityForResult(new Intent(this, FarmActivity.class).putExtra("dark", s.dark).putExtra("tour", true).putExtra("tourAt", mark), REQ_PARCELS);
		else startDemo(topic, mark);
	}

	private void backToHelp() {
		if (helpBack == null) return;
		int[] p = helpBack;
		helpBack = null;
		help();
		help.restore(p);
	}

	private void startDemo(String topic) {
		startDemo(topic, "");
	}

	private void startDemo(String topic, String mark) {
		if (demo != null && demo.touring()) return;
		Log.i(this, "TUTORIAL", "tutorialul " + topic + " (simulare)");
		demo = new DemoPage(this, tourRoot, s.dark, topic, new Runnable() {
			public void run() {
				view.wxReset(); // the map's picture is the real one again
				view.invalidate();
				hideBars();
				backToHelp();
			}
		});
		demo.band = new DemoPage.Band() {
			public int px() {
				return view.bandUsed();
			}
		};
		demo.start(mark);
	}

	private static Tour.Step step(String title, String text, String mark) {
		return new Tour.Step(title, "", text, mark, 0);
	}

	/** What the screen shown can do: the Statistics when they are open, else the parts of the town's or the parcel's screen. */
	public void onHelp() {
		if (tour != null && tour.active() || stats != null && stats.touring()) return;
		Log.i(this, "TUTORIAL", "butonul (?) pe ecranul principal" + (s.statsOn ? " (statistici)" : ""));
		if (s.statsOn && stats != null) {
			stats.tourRoot = tourRoot;
			android.graphics.RectF foot = view.part(s.btnFarm, false, 0);
			stats.tourFloor = foot == null ? 0 : foot.top;
			stats.startTour();
			return;
		}
		List<Tour.Step> l = new ArrayList<Tour.Step>();
		if (s.tabs.area[2] > 0) l.add(step(Tr.t("Parcels", "Parcele"), Tr.t("The first name is your town, the next ones are your parcels. A tap shows that screen; ＋ adds a parcel.",
				"Primul nume e localitatea ta, următoarele sunt parcelele. Atingerea arată ecranul acela; ＋ adaugă o parcelă."), "tabs"));
		if (s.parcel != null) {
			if (s.statusArea[2] > 0) l.add(step(Tr.t("Operational status", "Status operațional"), Tr.t("On a parcel's screen, only when needed: the verdict for spraying (red, yellow, green), the main reason with its limit and the risks of the next 24 hours. On top, the crop and its sowing date; with a crop the verdict also takes drop drying (ΔT) and its disease into account. A tap shows the next good window.",
					"Pe ecranul parcelei, doar când e nevoie: verdictul pentru stropit (roșu, galben, verde), motivul principal cu pragul lui și riscurile următoarelor 24 de ore. Sus, cultura și data semănatului; cu o cultură, verdictul ține cont și de uscarea picăturilor (ΔT) și de boala ei. Atingerea arată următoarea fereastră bună."), "status"));
			l.add(step(Tr.t("Statistics", "Statistici"), Tr.t("They open in the main screen: in portrait under the status card, in landscape at the left. ‹ closes them; another parcel's tab keeps them, with its data. On top: 4 tabs and PDF · CSV.",
					"Se deschid în ecranul principal: în portret sub Status operațional, în peisaj în stânga. ‹ le închide; tab-ul altei parcele le păstrează, cu datele ei. Sus: 4 file și PDF · CSV."), "stats"));
			l.add(step(Tr.t("Hour boxes", "Casetele orare"), Tr.t("A tap shows the hour's details: temperature, wind and its direction, humidity, rain, soil.",
					"Atingerea arată detaliile orei: temperatura, vântul și direcția lui, umiditatea, ploaia, solul."), "hours"));
		}
		if (s.parcel == null) DemoScenes.main(l, "", "");
		for (int i = l.size() - 1; i >= 0; i--) {
			String m = l.get(i).mark;
			if (m.equals("alerts") && s.alertsFull[2] <= 0 || m.equals("map") && !s.wxOn) l.remove(i);
		}
		if (s.farmer) l.add(step(Tr.t("Farmer mode / Normal mode", "Mod Fermier / Mod Normal"), Tr.t("Farmer in ⚙︎ › System & support turns it on or off (full while on); the leaf button next to the buttons turns it off. Each hour is one wide box with its weather and its rain. Picking another town keeps farmer mode.",
				"Fermier din ⚙︎ › Sistem & Suport îl pornește sau îl oprește (plin cât e pornit); butonul cu frunză de lângă butoane îl oprește. Fiecare oră e o casetă lată, cu vremea și ploaia. Alegerea altei localități păstrează modul fermier."), "farm"));
		final float was = s.pageS.scroll;
		tour = new Tour(this, tourRoot, s.dark, l, new Tour.Driver() {
			public void prepare(Tour.Step t, Runnable ready) {
				ready.run();
			}

			public android.graphics.RectF rect(Tour.Step t, float bottom) {
				if (t.mark.equals("tabs")) return view.part(s.tabs.area, false, bottom);
				if (t.mark.equals("farm")) return view.part(s.btnFarm, false, bottom);
				if (s.parcel == null) return DemoScenes.part(view, t.mark, bottom);
				return view.part(t.mark.equals("status") ? s.statusArea : t.mark.equals("stats") ? s.btnStats : s.hoursFull, true, bottom);
			}

			public void ended() {
				view.partsDone(was);
				hideBars();
			}
		});
		tour.start(0);
	}

	/** A swipe over the weather now: the next or the previous main screen, the town first. */
	public void onPage(int step) {
		long[] ids = pageIds();
		if (ids.length < 2) return;
		int to = s.page + step;
		if (to < 0 || to >= ids.length) {
			note(to < 0 ? Tr.t("This is the first screen", "Acesta e primul ecran") : Tr.t("This is the last screen", "Acesta e ultimul ecran"), 1500);
			return;
		}
		bubble.hide();
		showPage(ids[to]);
	}

	/** What is saved for the main screen shown. */
	private void loadPage() {
		if (pageId == 0) {
			loadCache();
			return;
		}
		if (pageId < 0) {
			loadPlace();
			return;
		}
		Parcels.Parcel p = Parcels.get(this, pageId);
		if (p == null) return;
		try {
			String f = readCache(Fetcher.parcelFile(p.id, "forecast.json"));
			if (f != null) s.w = Weather.parse(f);
			String u = readCache(Fetcher.parcelFile(p.id, "uv.json"));
			if (s.w != null && u != null) Weather.addExtra(s.w, u);
			s.fetched = s.w == null ? 0 : prefs.getLong("pmf_" + p.id, 0);
			s.source = prefs.getString("pms_" + p.id, "");
			String a = readCache(Fetcher.parcelFile(p.id, "air.json"));
			if (a != null) s.aqi = Weather.parseAqi(a, s.city.us());
			s.warns = Fetcher.parcelWarnings(this, p.id, s.city);
			s.quakes = new ArrayList<ro.meteoalarm.android.core.Quakes.Quake>();
			s.quakesFelt = null;
			s.farm = Parcels.data(this, p.id);
			s.crop = p.crop();
			s.cropLine = cropLine(p);
		} catch (Exception e) {
			s.w = null;
			Log.e(this, "FERMIER", "datele salvate ale parcelei nu au putut fi citite", e);
		}
	}

	/** v2.150: what is saved for the screen of another town of the list. */
	private void loadPlace() {
		long id = pageId;
		try {
			String f = readCache(Fetcher.parcelFile(id, "forecast.json"));
			if (f != null) s.w = Weather.parse(f);
			String u = readCache(Fetcher.parcelFile(id, "uv.json"));
			if (s.w != null && u != null) Weather.addExtra(s.w, u);
			s.fetched = s.w == null ? 0 : prefs.getLong("pmf_" + id, 0);
			s.source = prefs.getString("pms_" + id, "");
			String a = readCache(Fetcher.parcelFile(id, "air.json"));
			if (a != null) {
				Object[] r = Weather.parsePollen(a);
				s.pollenLvl = (Integer) r[0];
				s.pollenPlant = (String) r[1];
				s.aqi = Weather.parseAqi(a, s.city.us());
			}
			s.warns = Fetcher.parcelWarnings(this, id, s.city);
			// v2.231 (Viorel, US audit): the town's own earthquakes (its screen's files).
			s.quakes = Fetcher.quakes(this, s.city);
			s.quakesFelt = Fetcher.quakesFelt(this, s.city);
			String fm = readCache(Fetcher.parcelFile(id, "farm.json"));
			if (fm != null) s.farm = ro.meteoalarm.android.core.Farm.parse(fm);
		} catch (Exception e) {
			s.w = null;
			Log.e(this, "LOC", "datele salvate ale ecranului " + s.city.label() + " nu au putut fi citite", e);
		}
	}

	/** v2.150: downloads the town of the list shown on its own screen (the first town's files stay). */
	private void fetchPlace() {
		final long id = pageId;
		final Cities.City c = s.city;
		fetching = true;
		lastTry = System.currentTimeMillis();
		Log.i(this, "LOC", "descarc vremea pentru ecranul " + c.label());
		s.busy = true;
		view.invalidate();
		final Context ctx = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				final Fetcher.Result r = Fetcher.downloadPlace(ctx, c);
				Fetcher.savePlace(ctx, id, r);
				handler.post(new Runnable() {
					public void run() {
						fetching = false;
						lastDone = System.currentTimeMillis();
						s.busy = false;
						view.updateEnded(); // v2.190: the text 4 s, then only ⟳
						if (pageId != id) {
							fetch();
							return;
						}
						clearPage();
						loadPage();
						if (r.forecast == null) {
							s.failReason = Fetcher.reason(r.error, s.T.en);
							if (s.w == null) s.error = Tr.t("The weather did not come: ", "Vremea nu a venit: ") + s.failReason;
							else if (resumed) note(Tr.t("The weather did not come: ", "Vremea nu a venit: ") + s.failReason, 3000);
						} else {
							s.offline = false;
							view.replayIcon();
						}
						view.invalidate();
					}
				});
			}
		}).start();
	}

	/** Downloads the parcel shown (its own files; nothing for the widgets or the notices). */
	private void fetchParcel() {
		final Parcels.Parcel p = Parcels.get(this, pageId);
		if (p == null) {
			showPage(0);
			return;
		}
		fetching = true;
		lastTry = System.currentTimeMillis();
		Log.i(this, "FERMIER", "descarc vremea pentru parcela " + p.name);
		s.busy = true;
		view.invalidate();
		final Cities.City c = s.city;
		final Context ctx = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				final Fetcher.Result r = Fetcher.downloadParcel(ctx, c, p);
				Fetcher.saveParcel(ctx, p, r);
				handler.post(new Runnable() {
					public void run() {
						doneParcel(p, c, r);
					}
				});
			}
		}).start();
	}

	private void doneParcel(Parcels.Parcel p, Cities.City c, Fetcher.Result r) {
		fetching = false;
		lastDone = System.currentTimeMillis();
		s.busy = false;
		view.updateEnded(); // v2.190: the text 4 s, then only ⟳
		if (pageId != p.id || c != s.city) {
			fetch();
			return;
		}
		if (r.forecast != null) {
			s.w = Weather.parse(r.forecast);
			if (r.uv != null) Weather.addExtra(s.w, r.uv);
			s.fetched = System.currentTimeMillis();
			s.offline = false;
			s.failReason = "";
			s.error = "";
			s.source = r.source;
			view.autoAgain();
		} else {
			s.failReason = Fetcher.reason(r.error, s.T.en);
			if (s.w == null) s.error = Tr.t("The weather did not come: ", "Vremea nu a venit: ") + s.failReason;
			else if (resumed) note(Tr.t("The weather did not come: ", "Vremea nu a venit: ") + s.failReason, 3000);
		}
		if (r.pollen != null) {
			try {
				s.aqi = Weather.parseAqi(r.pollen, c.us());
			} catch (Exception e) {
				// keep the last one
			}
		}
		if (r.warn != null) s.warns = Fetcher.parcelWarnings(this, p.id, c);
		warnsNote(r);
		if (r.farm != null) {
			try {
				s.farm = ro.meteoalarm.android.core.Farm.parse(r.farm);
			} catch (Exception e) {
				// keep the last one
			}
		} else if (r.error == null) {
			Parcels.pending(this, p.id);
			if (resumed) note(Tr.t("Farmer's data: Open-Meteo is not answering; they are downloaded when it answers again", "Date fermier: Open-Meteo nu răspunde; se descarcă atunci când răspunde din nou"), 3500);
		}
		view.invalidate();
		if (s.statsOn) refreshStats();
	}

	/** The town's weather while a parcel is shown: saved for the widgets and the notices only. */
	private void fetchTownQuiet() {
		if (townFetching) return;
		townFetching = true;
		final Cities.City c = town;
		final Context ctx = getApplicationContext();
		Log.i(this, "DATE", "descarc în fundal vremea pentru " + c.label() + " (pe ecran e o parcelă)");
		new Thread(new Runnable() {
			public void run() {
				Fetcher.Result r = Fetcher.download(ctx, c);
				Fetcher.save(ctx, c, r);
				Fetcher.finish(ctx, c, r);
				if (r.forecast != null) Widget.show(ctx);
				handler.post(new Runnable() {
					public void run() {
						townFetching = false;
					}
				});
			}
		}).start();
	}

	/** v3.10: "Statistics · PDF" on a parcel's main screen opens its statistics. */
	public void onStats() {
		Parcels.Parcel p = Parcels.get(this, pageId);
		if (p == null) return;
		Log.i(this, "GEST", "buton statistică: " + p.name);
		openStats();
	}

	// --- v2.020 (Viorel): the Statistics inside the main screen -------------------------------------

	/** Opens the Statistics of the parcel shown (portrait: under its status card; landscape: at the left). */
	private void openStats() {
		bubble.hide();
		closeQuakeInfo();
		s.statsOn = true;
		s.pageS.scroll = 0;
		view.invalidate();
	}

	/** Closes them: the boxes of the main screen come back. */
	private void closeStats() {
		if (!s.statsOn) return;
		Log.i(this, "FERMIER", "statistici închise");
		s.statsOn = false;
		s.pageS.scroll = 0;
		statsBox.removeAllViews();
		statsBox.setTag(null);
		statsBox.setVisibility(View.GONE);
		stats = null;
		view.invalidate();
	}

	// --- v2.170 (Viorel): the weather map at the end of the page --------------------------------------

	private WxMap wx;

	/** The page shows the map W x H pixels: its picture made for the screen's town. */
	public void wxMap(int w, int h, int r) {
		if (s == null || s.city == null) return;
		if (wx == null) wx = new WxMap(this, new Runnable() {
			public void run() {
				if (s == null) return;
				s.wxPicW = 1;
				android.graphics.Bitmap b = AndroidGfx.live.get(WxMap.PIC);
				if (b != null) {
					s.wxPicW = b.getWidth();
					s.wxPicH = b.getHeight();
				}
				s.wxRain = wx.rainNear();
				s.wxHours = wx.hours();
				s.wxNow = wx.hourNow();
				s.wxFrame = wx.frame();
				wxGot();
				view.invalidate();
			}
		});
		// v2.200 (Viorel): on a parcel's screen the map shows the parcel with its outline.
		Parcels.Parcel pp = s.parcel != null && pageId > 0 ? Parcels.get(this, pageId) : null;
		double[] poly = pp != null ? pp.corners : null;
		android.location.Location me = hereFresh();
		boolean onMe = me != null && pp == null && wxOnMe();
		wx.leg = s.wxLeg;
		wx.style = s.wxStyle;
		// v2.280 (Viorel 01.12): a split parcel with its subparcels' colours and the dotted lines.
		if (pp == null) {
			wx.cuts = null;
			wx.parts = null;
			wx.cols = null;
		} else if (wxSplitOf != pp.id) {
			wxSplitOf = pp.id;
			ro.meteoalarm.android.core.Crops.State cst = CropStore.state(this, pp);
			wx.cuts = cst.split() ? cst.cuts : null;
			wx.parts = cst.split() && !cst.polys.isEmpty() ? cst.polys : null;
			wx.cols = cst.split() ? ro.meteoalarm.android.core.Crops.colors(cst) : null;
		}
		wx.set(w, h, r, pp != null ? pp.lat : s.city.lat, pp != null ? pp.lon : s.city.lon, poly, s.dark, Region.imperial(this, s.city), s.wxLayer, me, onMe);
		wx.snow(s.wxSnow());
		// v2.240 (Viorel's log 30.11): written only when the dot moved ~50 m or the centring changed, not at every redraw.
		String how = onMe ? "me" : pp != null ? "p" + pp.id : s.city.name;
		if (me != null && (!how.equals(wxLogHow) || Math.abs(me.getLatitude() - wxLogLa) > 4.5e-4 || Math.abs(me.getLongitude() - wxLogLo) > 6e-4)) {
			wxLogHow = how;
			wxLogLa = me.getLatitude();
			wxLogLo = me.getLongitude();
			Log.i(this, "ECRAN", "harta meteo: punct GPS " + String.format(java.util.Locale.US, "%.5f, %.5f", me.getLatitude(), me.getLongitude())
				+ (onMe ? ", harta centrată pe el" : ", harta centrată pe " + (pp != null ? "parcelă" : s.city.name)));
		}
	}

	private String wxLogHow = "";
	/** v2.280: the parcel whose split the main map shows (-1: read again). */
	private long wxSplitOf = -1;
	private double wxLogLa, wxLogLo;

	/**
	 * v2.240 (Viorel 2026-11-30, inventar §4): the map is centred on the phone on the screen of the
	 * located town (automatic location on); elsewhere on the town. The round button switches it.
	 */
	private Boolean wxMeSet;
	private long wxMePage = -1;

	private boolean wxOnMe() {
		if (wxMePage != pageId) {
			wxMePage = pageId;
			wxMeSet = null;
		}
		return wxMeSet != null ? wxMeSet : pageId == 0 && autoLoc();
	}

	/** The phone's position for the map: the last fix, if not older than 3 hours; null when location is off. */
	private android.location.Location hereFresh() {
		android.location.Location l = herePos;
		if (l == null || !Locator.allowed(this) || System.currentTimeMillis() - l.getTime() > 3 * 3600000L) return null;
		return l;
	}

	/** v2.240: the map's "on me" button: centred on the phone, or on the town again. */
	public void onWxMe() {
		if (hereFresh() == null) {
			toast(Tr.t("Your position is not known yet.", "Poziția ta nu e cunoscută încă."));
			return;
		}
		Parcels.Parcel pp = s.parcel != null && pageId > 0 ? Parcels.get(this, pageId) : null;
		boolean on = !(wxOnMe() && pp == null);
		wxMeSet = on;
		wxMePage = pageId;
		Log.i(this, "ECRAN", "harta meteo: " + (on ? "centrată pe poziția mea" : "centrată pe localitate"));
		wxMeState();
	}

	/** v2.240: the screen knows the dot and the centring; a new key makes the map again. */
	private void wxMeState() {
		if (s == null) return;
		android.location.Location me = hereFresh();
		Parcels.Parcel pp = s.parcel != null && pageId > 0 ? Parcels.get(this, pageId) : null;
		s.wxMeKnown = me != null;
		s.wxOnMe = me != null && pp == null && wxOnMe();
		s.wxMeKey = me == null ? "" : String.format(java.util.Locale.US, "%.4f,%.4f,%d,%b", me.getLatitude(), me.getLongitude(), me.hasAccuracy() ? Math.round(me.getAccuracy() / 10) : 0, s.wxOnMe);
		if (view != null) view.invalidate();
	}

	/** A tap on the map's button K: that layer (one at a time; the one on turns off). Rain only when it rains near. */
	public void onWxLayer(int k) {
		if (k == 3 && s.wxLayer != 3 && (wx == null || !wx.rainNear())) {
			boolean sn = s.wxSnow(); // v2.240 (inventar §3)
			if (wx != null && wx.gridKnown()) toast(sn ? Tr.t("It is not snowing on the map now nor in the next 2 hours. The Snow button turns on by itself when snow comes.", "Nu ninge în zona hărții acum și nici în următoarele 2 ore. Butonul Zăpadă se activează singur când vine ninsoarea.")
					: Tr.t("It is not raining on the map now nor in the next 2 hours. The Rain button turns on by itself when rain comes.", "Nu plouă în zona hărții acum și nici în următoarele 2 ore. Butonul Ploi se activează singur când vine ploaia."));
			else toast(sn ? Tr.t("Checking for snow on the map…", "Se verifică ninsoarea în zona hărții…") : Tr.t("Checking for rain on the map…", "Se verifică ploaia în zona hărții…"));
			if (wx != null) wx.refresh();
			return;
		}
		s.wxLayer = s.wxLayer == k ? 0 : k;
		prefs.edit().putInt("homeMapLayer", s.wxLayer).apply();
		Log.i(this, "ECRAN", "harta meteo: " + (s.wxLayer == 0 ? "strat oprit" : k == 1 ? "nori" : k == 2 ? "temperaturi" : s.wxSnow() ? "zăpadă" : "ploi"));
		view.wxReset();
		view.invalidate();
	}

	/**
	 * v2.180 (Viorel): the play button under the map runs the hours (6 before now, now, 6 after) one
	 * after another, about one a second. v2.280 (Viorel 01.12): the legend and the hours open while
	 * they play; the hours are those round the moment of the tap (new values when the hour changed);
	 * one pass, then back to now, and 3 s later both boxes fold to their thin line again.
	 */
	private final android.os.Handler wxUi = new android.os.Handler(android.os.Looper.getMainLooper());
	private boolean wxWaitPlay;
	private final Runnable wxStep = new Runnable() {
		public void run() {
			if (s == null || wx == null || !s.wxPlaying) return;
			String[] hs = wx.hours();
			if (hs == null || hs.length < 2) {
				wxStop(true);
				return;
			}
			int k = wx.frame() + 1;
			if (k >= hs.length) {
				wxStop(true);
				Log.i(MainActivity.this, "ECRAN", "harta meteo: redarea orelor s-a terminat");
				return;
			}
			wx.frame(k);
			s.wxFrame = k;
			view.invalidate();
			wxUi.postDelayed(this, k == hs.length - 1 ? 2000 : 1000);
		}
	};
	private final Runnable wxFold = new Runnable() {
		public void run() {
			if (s == null || s.wxPlaying || wxWaitPlay) return;
			if (s.wxWide) {
				s.wxWide = false;
				view.invalidate();
			}
		}
	};

	private void wxWide(long foldIn) {
		if (s == null) return;
		wxUi.removeCallbacks(wxFold);
		if (!s.wxWide) {
			s.wxWide = true;
			view.invalidate();
		}
		if (foldIn > 0) wxUi.postDelayed(wxFold, foldIn);
	}

	public void onWxPlay() {
		if (s == null || wx == null) return;
		if (s.wxPlaying || wxWaitPlay) {
			wxWaitPlay = false;
			wxStop(true);
			Log.i(this, "ECRAN", "harta meteo: redarea orelor oprită");
			return;
		}
		wxWide(0);
		String[] hs = wx.hours();
		if (hs == null || hs.length < 2 || wx.hoursOld()) {
			// the hours round the tap: new values first, then it plays
			wxWaitPlay = true;
			wx.refreshNow();
			toast(Tr.t("Loading the hours…", "Se încarcă orele…"));
			wxUi.removeCallbacks(wxWaitGiveUp);
			wxUi.postDelayed(wxWaitGiveUp, 20000);
			return;
		}
		wxStart();
	}

	private final Runnable wxWaitGiveUp = new Runnable() {
		public void run() {
			if (!wxWaitPlay) return;
			wxWaitPlay = false;
			// no new values (no net): the hours known play as they are
			if (wx != null && wx.hours() != null && wx.hours().length > 1) {
				wxStart();
				return;
			}
			wxUi.removeCallbacks(wxFold);
			wxUi.postDelayed(wxFold, 3000);
		}
	};

	private void wxStart() {
		wxWaitPlay = false;
		wxUi.removeCallbacks(wxWaitGiveUp);
		s.wxPlaying = true;
		wx.frame(0);
		s.wxFrame = 0;
		view.invalidate();
		wxUi.removeCallbacks(wxStep);
		wxUi.postDelayed(wxStep, 1000);
		Log.i(this, "ECRAN", "harta meteo: redarea orelor");
	}

	/** v2.280: new values arrived; a play that waited for them starts now. */
	private void wxGot() {
		if (wxWaitPlay && wx != null && wx.hours() != null && wx.hours().length > 1 && !wx.hoursOld()) wxStart();
	}

	public void onWxHour(int k) {
		if (s == null || wx == null) return;
		wxStop(false);
		int f = k == wx.hourNow() ? -1 : k;
		wx.frame(f);
		s.wxFrame = f;
		wxWide(6000);
		view.invalidate();
	}

	/** v2.280: a tap on the folded legend opens both boxes for 6 s. */
	public void onWxLeg() {
		wxWide(6000);
	}

	/** v2.280 (Viorel 01.12): the map's layer column, as on the Parcels map. */
	private final Runnable wxBoxIdle = new Runnable() {
		public void run() {
			if (s != null && s.wxBoxOpen) {
				s.wxBoxOpen = false;
				view.invalidate();
			}
		}
	};

	public void onWxBox(int k) {
		if (s == null) return;
		wxUi.removeCallbacks(wxBoxIdle);
		if (k == ro.meteoalarm.android.core.Screen.WB_OPEN) {
			s.wxBoxOpen = true;
			if (wx != null) wx.refresh();
			wxUi.postDelayed(wxBoxIdle, 5000);
			Log.i(this, "ECRAN", "harta meteo: caseta butoanelor deschisă");
		} else if (k == ro.meteoalarm.android.core.Screen.WB_CLOSE) {
			s.wxBoxOpen = false;
		} else if (k == ro.meteoalarm.android.core.Screen.WB_SAT || k == ro.meteoalarm.android.core.Screen.WB_MAP) {
			s.wxStyle = k == ro.meteoalarm.android.core.Screen.WB_SAT ? 1 : 0;
			prefs.edit().putInt("homeMapStyle", s.wxStyle).apply();
			s.wxBoxOpen = false;
			Log.i(this, "ECRAN", "harta meteo: " + (s.wxStyle == 1 ? "satelit" : "hartă"));
		} else {
			int ly = k == ro.meteoalarm.android.core.Screen.WB_CLOUD ? 1 : k == ro.meteoalarm.android.core.Screen.WB_TEMP ? 2 : 3;
			int was = s.wxLayer;
			onWxLayer(ly);
			if (ly == 3 && was != 3 && s.wxLayer != 3) {
				// no rain near: the column stays open a little more
				wxUi.postDelayed(wxBoxIdle, 5000);
				view.invalidate();
				return;
			}
			s.wxBoxOpen = false;
		}
		view.wxReset();
		view.invalidate();
	}

	/** Stops the hours; NOW: back to the current values. Both boxes fold 3 s later. */
	private void wxStop(boolean now) {
		wxUi.removeCallbacks(wxStep);
		if (s == null) return;
		s.wxPlaying = false;
		if (now && wx != null) {
			wx.frame(-1);
			s.wxFrame = -1;
		}
		wxUi.removeCallbacks(wxFold);
		wxUi.postDelayed(wxFold, 3000);
		view.invalidate();
	}

	/** Where the Statistics go (from the main screen's drawing); null: nowhere (no parcel). */
	public void statsFrame(int[] r) {
		if (!s.statsOn && !s.quakeOn) return;
		if (r == null) {
			statsBox.setVisibility(View.GONE);
			return;
		}
		android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(r[2] - r[0], r[3] - r[1]);
		lp.leftMargin = r[0];
		lp.topMargin = r[1];
		statsBox.setLayoutParams(lp);
		statsBox.setVisibility(View.VISIBLE);
		if (s.quakeOn) {
			// v2.100: the earthquake's information in the same place.
			if (quakeSpacer != r[4] || quakeW != r[2] - r[0]) showQuakeInfo(r[4], r[2] - r[0]);
			return;
		}
		boolean again = stats == null || stats.spacer != r[4] || stats.embedW != r[2] - r[0];
		if (again) showStats(r[4], r[2] - r[0]);
	}

	/** The Statistics of the parcel shown, drawn again (new data, another parcel, turned). */
	private void showStats(int spacer, int width) {
		final Parcels.Parcel p = Parcels.get(this, pageId);
		if (p == null) {
			closeStats();
			return;
		}
		if (stats == null) {
			Log.i(this, "FERMIER", "statistici în ecranul principal: " + p.name);
			stats = new StatsPage(this, new StatsPage.Host() {
				public void back() {
					closeStats();
				}

				public void edit(Parcels.Parcel q) {
					startActivityForResult(new Intent(MainActivity.this, FarmActivity.class).putExtra("dark", s.dark).putExtra("open", "edit").putExtra("id", q.id), REQ_PARCELS);
				}

				public void open(long id) {
				}

				public void export(Parcels.Parcel q, int kind) {
					exportStats(q, kind);
				}

				public void redraw() {
					refreshStats();
				}

				public View crops(Parcels.Parcel q, android.widget.FrameLayout root) {
					if (statsCrops == null) {
						statsCrops = new CropUi(MainActivity.this, new UiKit(MainActivity.this, s.dark), new Runnable() {
							public void run() {
								refreshStats();
							}
						});
						statsCrops.onMap = new CropUi.OnMap() {
							public void show(Parcels.Parcel p) {
								startActivityForResult(new Intent(MainActivity.this, FarmActivity.class).putExtra("dark", s.dark).putExtra("open", "onmap").putExtra("id", p.id), REQ_PARCELS);
							}
						};
						statsCrops.resow = new CropUi.Resow() {
							public void resow(Parcels.Parcel p, char code) {
								startActivityForResult(new Intent(MainActivity.this, FarmActivity.class).putExtra("dark", s.dark).putExtra("open", "edit").putExtra("id", p.id)
										.putExtra("resow", String.valueOf(code)), REQ_PARCELS);
							}
						};
					}
					return statsCrops.block(q, root);
				}

				public void scrolled(int y) {
					view.statsScrolled(y);
				}

				public void forward(android.view.MotionEvent e, View from) {
					// v2.021: a tap (down and up) straight to the main screen, where the status and its bubble are.
					int[] b = new int[2];
					view.getLocationOnScreen(b);
					view.tapAt(e.getRawX() - b[0], e.getRawY() - b[1]);
				}
			}, s.dark, Region.imperial(this, s.city), s.clk12);
			stats.embed = true;
			stats.marks = new EndRoom.Marks() {
				public List<android.graphics.RectF> marks() {
					List<android.graphics.RectF> l = new java.util.ArrayList<android.graphics.RectF>();
					android.graphics.RectF r = s.helpArea[2] > 0 ? view.part(s.helpArea, false, 0) : null;
					if (r == null) return l;
					float sc = r.width() / 72f, h = 26 * sc; // as robotMainPlace()
					l.add(new android.graphics.RectF(r.centerX() - h, r.centerY() - h, r.centerX() + h, r.centerY() + h));
					if (Companion.on(MainActivity.this)) {
						float x = r.centerX() - (52 + 14.3f) * sc;
						l.add(new android.graphics.RectF(x - h, r.centerY() - h, x + h, r.centerY() + h));
					}
					return l;
				}
			};
		}
		stats.spacer = spacer;
		stats.embedW = width;
		refreshStats();
	}

	/** The Statistics with the parcel's saved data; the season's archive downloaded once a day. */
	private void refreshStats() {
		if (stats == null || !s.statsOn) return;
		final Parcels.Parcel p = Parcels.get(this, pageId);
		if (p == null) {
			closeStats();
			return;
		}
		long f = Parcels.fetched(this, p.id);
		stats.set(p, Parcels.data(this, p.id), Parcels.season(this, p, false));
		stats.show(statsBox, f, f > 0 ? Tr.t("Updated ", "Actualizat ") + android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date(f)) + "." : "");
		final String today = ro.meteoalarm.android.core.Farm.date(java.util.Calendar.getInstance(), 0);
		final String start = Parcels.seasonStart(p, today);
		String key = p.id + start + today;
		if (start.length() > 0 && seasonLoading != p.id && !seasonTried.contains(key)
				&& !(start + "|" + today + "|" + p.lat + "|" + p.lon).equals(Fetcher.prefs(this).getString("ps_" + p.id, ""))) {
			seasonTried.add(key);
			seasonLoading = p.id;
			final Context app = getApplicationContext();
			new Thread(new Runnable() {
				public void run() {
					final String got = Parcels.season(app, p, true);
					handler.post(new Runnable() {
						public void run() {
							seasonLoading = -1;
							if (got != null && !isFinishing() && s.statsOn && pageId == p.id) refreshStats();
						}
					});
				}
			}).start();
		}
	}

	/** The Statistics as a PDF report or a CSV table, in Downloads. */
	private byte[] saveBytes;
	private String saveName = "", saveMime = "";
	private static final int REQ_SAVE_STATS = 24, REQ_PLACES = 26;

	private void exportStats(final Parcels.Parcel p, final int kind) {
		if (kind == 0) StatsExport.withTerrain(this, p, s.dark, new Runnable() {
			public void run() {
				exportNow(p, kind);
			}
		});
		else exportNow(p, kind);
	}

	private void exportNow(Parcels.Parcel p, int kind) {
		try {
			boolean asPdf = kind == 0;
			StatsExport ex = new StatsExport(this, stats, s.dark);
			String base = "MeteoAlarm-" + Tr.t("Statistics", "Statistici") + "-" + p.name.replaceAll("[^A-Za-z0-9ĂÂÎȘȚăâîșț_-]+", "-") + "-"
					+ ro.meteoalarm.android.core.Farm.date(java.util.Calendar.getInstance(), 0);
			if (kind == 2) {
				// phase 11: the whole parcel, even when a subparcel's statistics are on show
				Parcels.Parcel whole = Parcels.get(this, p.id);
				if (whole == null) whole = p;
				byte[] zip = CropStore.fullExport(this, whole);
				if (zip == null) {
					note(Tr.t("Nothing to export", "Nimic de exportat"), 3000);
					return;
				}
				saveBytes = zip;
				saveName = ro.meteoalarm.android.core.FullExport.fileName(whole.name, ro.meteoalarm.android.core.Farm.date(java.util.Calendar.getInstance(), 0));
				saveMime = "application/zip";
			} else {
				saveBytes = asPdf ? ex.pdf() : ex.csv().getBytes("UTF-8");
				saveName = base + (asPdf ? ".pdf" : ".csv");
				saveMime = asPdf ? "application/pdf" : "text/csv";
			}
			Log.i(this, "FERMIER", "fișier " + saveName + " " + saveBytes.length / 1024 + " KB");
			if (android.os.Build.VERSION.SDK_INT >= 29) {
				android.content.ContentValues v = new android.content.ContentValues();
				v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, saveName);
				v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, saveMime);
				v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS);
				android.net.Uri u = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
				if (u == null) throw new Exception("MediaStore");
				java.io.OutputStream out = getContentResolver().openOutputStream(u);
				out.write(saveBytes);
				out.close();
				statsSaved(u);
			} else startActivityForResult(SavePlace.at(this, "doc", new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(saveMime).putExtra(Intent.EXTRA_TITLE, saveName)), REQ_SAVE_STATS);
		} catch (Exception e) {
			Log.e(this, "FERMIER", "export statistici", e);
			note(Tr.t("The file could not be saved: ", "Fișierul nu a putut fi salvat: ") + e.getClass().getSimpleName(), 3000);
		}
	}

	private void statsSaved(final android.net.Uri u) {
		final boolean csv = !"application/pdf".equals(saveMime);
		AlertDialog.Builder d = new AlertDialog.Builder(this, s.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
		d.setTitle("application/zip".equals(saveMime) ? Tr.t("Export saved", "Export salvat") : csv ? Tr.t("CSV saved", "CSV salvat") : Tr.t("PDF saved", "PDF salvat"));
		d.setMessage(Tr.t("In Downloads: ", "În Descărcări: ") + saveName);
		d.setPositiveButton(Tr.t("Open", "Deschide"), new android.content.DialogInterface.OnClickListener() {
			public void onClick(android.content.DialogInterface di, int w) {
				try {
					startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u, saveMime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
				} catch (Exception e) {
					note(Tr.t("No app to open it", "Nicio aplicație care să-l deschidă"), 2500);
				}
			}
		});
		d.setNegativeButton("OK", null);
		Dlg.show(d);
	}

	/**
	 * A tap on the parcel's name: its whole name and its coordinates only (v3.30, Viorel); the
	 * parcel's options are on its edit page (⚙︎ › Parcels, the pencil).
	 */
	private void parcelBubble() {
		final Parcels.Parcel p = Parcels.get(this, pageId);
		if (p == null) return;
		Log.i(this, "GEST", "atingere nume parcelă: " + p.name);
		reopen = new Runnable() {
			public void run() {
				parcelBubble();
			}
		};
		List<Bubble.Row> rows = Bubble.rows();
		rows.add(new Bubble.Row(Tr.t("Coordinates: ", "Coordonate: ") + String.format(java.util.Locale.US, "%.5f, %.5f", p.lat, p.lon), null, Bubble.Row.TEXT, false));
		bubble.show(view.px(s.cityArea), bubbleWidth(0.86f, 280), p.name, rows, s.T.en, new Bubble.Pick() {
			public void picked(int k) {
			}
		});
	}

	@Override
	protected void onActivityResult(int code, int res, Intent data) {
		super.onActivityResult(code, res, data);
		if (code == REQ_SAVE_STATS) {
			if (res == RESULT_OK && data != null && data.getData() != null && saveBytes != null) try {
				java.io.OutputStream out = getContentResolver().openOutputStream(data.getData());
				out.write(saveBytes);
				out.close();
				SavePlace.keep(this, "doc", data.getData());
				statsSaved(data.getData());
			} catch (Exception e) {
				Log.e(this, "FERMIER", "export statistici", e);
			}
			return;
		}
		if (code == REQ_SAVE_LOG) {
			if (res == RESULT_OK && data != null && data.getData() != null) try {
				java.io.OutputStream out = getContentResolver().openOutputStream(data.getData());
				Log.markSeen(this);
				out.write(Log.export(this).getBytes("UTF-8"));
				out.close();
				SavePlace.keep(this, "log", data.getData());
				Log.i(this, "JURNAL", "salvat pe telefon");
				note(Tr.t("Log saved", "Jurnal salvat"), 2000);
			} catch (Exception e) {
				Log.e(this, "JURNAL", "salvare", e);
				note(Tr.t("Could not save", "Nu s-a putut salva"));
			}
			return;
		}
		if (code == REQ_PLACES) {
			menuAfterTurn = false;
			reopen = null;
			if (settings != null && settings.isOpen()) settings.hide();
			placesBack(data);
			return;
		}
		if (code != REQ_PARCELS) return;
		// v5.52 (Viorel): back from the Parcels: the main screen, never the ⚙︎ window again.
		menuAfterTurn = false;
		reopen = null;
		if (settings != null && settings.isOpen()) settings.hide();
		wxSplitOf = -1;
		// v2.280: data imported on the Parcels page: the app again from the start, as after an import from ⚙︎.
		if (data != null && data.getBooleanExtra("imported", false)) {
			Widget.show(this);
			recreate();
			return;
		}
		long sel = data != null ? data.getLongExtra("select", -1) : -1;
		// A parcel picked in ⚙︎ › Parcele; or back: the parcel shown may be renamed, moved or deleted.
		showPage(sel >= 0 ? sel : pageId);
		backToHelp();
	}

	/** Units and clock of the town shown (US towns imperial with a 12-hour clock, v2.30). */
	private void applyUnits() {
		s.unitF = Region.imperial(this, s.city);
		s.clk12 = Region.clk12(this, s.city);
		// A US town: its own local time (v2.50); elsewhere the phone's.
		String was = ro.meteoalarm.android.core.Zone.get().getID();
		ro.meteoalarm.android.core.Zone.set(Fetcher.tz(s.city));
		s.now = ro.meteoalarm.android.core.Zone.now();
		if (!was.equals(ro.meteoalarm.android.core.Zone.get().getID()))
			Log.i(this, "US", "ora afișată: " + ro.meteoalarm.android.core.Zone.get().getID());
		s.farmer = Parcels.farmer(this);
	}

	@Override
	public void onConfigurationChanged(Configuration cfg) {
		super.onConfigurationChanged(cfg);
		orient = Log.turned(this, orient, cfg.orientation, "ecranul principal");
		applySettings();
		view.invalidate();
		if (firstAsks != null) firstAsks.turned(); // v2.345
		if (compassPanel != null && compassPanel.isOpen()) handler.postDelayed(new Runnable() {
			public void run() {
				panelHelpSync(); // after the main screen is drawn for its new size
			}
		}, 200);
		if (demo != null && demo.touring()) view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
			public void onLayoutChange(View v, int l, int t, int ri, int b, int ol, int ot, int or, int ob) {
				view.removeOnLayoutChangeListener(this);
				handler.post(new Runnable() {
					public void run() {
						if (demo.touring()) demo.turned();
					}
				});
			}
		});
		if (menuAfterTurn && cfg.orientation == Configuration.ORIENTATION_PORTRAIT) {
			menuAfterTurn = false;
			view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
				public void onLayoutChange(View v, int l, int t, int ri, int b, int ol, int ot, int or, int ob) {
					view.removeOnLayoutChangeListener(this);
					handler.postDelayed(new Runnable() {
						public void run() {
							onMenu();
						}
					}, 150);
				}
			});
		}
		// v5.53 (Viorel): on a tablet the ⚙︎ window is drawn again for the turned screen.
		// v2.210 (Viorel): on a phone too (portrait after landscape kept the landscape layout).
		if (settings != null && settings.isOpen()) {
			view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
				public void onLayoutChange(View v, int l, int t, int ri, int b, int ol, int ot, int or, int ob) {
					view.removeOnLayoutChangeListener(this);
					handler.postDelayed(new Runnable() {
						public void run() {
							if (settings.isOpen()) onMenu();
						}
					}, 150);
				}
			});
		}
		// A bubble open while the phone turns is opened again for the new screen.
		if (bubble.isOpen() && reopen != null) {
			final Runnable r = reopen;
			bubble.hide();
			view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
				public void onLayoutChange(View v, int l, int t, int ri, int b, int ol, int ot, int or, int ob) {
					view.removeOnLayoutChangeListener(this);
					handler.postDelayed(r, 150); // after the first drawing has placed the buttons
				}
			});
		}
	}

	// --- Compass ---------------------------------------------------------------------------

	private boolean compassOn;
	private float headSmooth = Float.NaN;
	private final float[] rot = new float[9];

	/**
	 * The phone's heading for the wind arrow: the way the top of the screen points when the phone
	 * lies flat, or the way its back faces when it stands (as a clock on a stand).
	 */
	private final SensorEventListener compass = new SensorEventListener() {
		public void onSensorChanged(SensorEvent e) {
			SensorManager.getRotationMatrixFromVector(rot, e.values);
			// Device vectors in the world (x east, y north, z up): R * v.
			int r = getWindowManager().getDefaultDisplay().getRotation();
			float ux = r == 1 ? 1 : r == 3 ? -1 : 0, uy = r == 0 ? 1 : r == 2 ? -1 : 0;
			float vx, vy;
			if (Math.abs(rot[8]) > 0.7f) {
				vx = rot[0] * ux + rot[1] * uy;
				vy = rot[3] * ux + rot[4] * uy;
			} else {
				vx = -rot[2];
				vy = -rot[5];
			}
			float hd = (float) Math.toDegrees(Math.atan2(vx, vy));
			if (Float.isNaN(headSmooth)) headSmooth = hd;
			else {
				float d = ((hd - headSmooth + 540) % 360) - 180;
				headSmooth = (headSmooth + d * 0.2f + 360) % 360;
			}
			float old = s.heading;
			if (Float.isNaN(old) || Math.abs(((headSmooth - old + 540) % 360) - 180) > 2) {
				s.heading = headSmooth;
				if (!s.nightClock) view.invalidate();
			}
			if (compassPanel != null) compassPanel.heading(headSmooth);
			if (navPanel != null) navPanel.heading(headSmooth);
		}

		public void onAccuracyChanged(Sensor sn, int acc) {
		}
	};

	private void listenCompass(boolean on) {
		if (sensors == null) sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
		Sensor sn = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
		if (sn == null || on == compassOn) return;
		compassOn = on;
		Log.i(this, "SENZOR", "busola " + (on ? "pornită" : "oprită"));
		if (on) sensors.registerListener(compass, sn, SensorManager.SENSOR_DELAY_UI);
		else sensors.unregisterListener(compass);
	}

	// --- Night clock -------------------------------------------------------------------------

	private long lastTouch, nightPausedUntil;

	/** A touch on the screen: leaves the night clock for a minute, and restarts the idle minute. */
	public void onTouched() {
		lastTouch = System.currentTimeMillis();
		if (s.nightClock) {
			nightPausedUntil = lastTouch + 60000;
			setNight(false);
		}
	}

	/** Night: between sunset and sunrise (from the forecast; 21:00–07:00 without it). */
	private boolean isNight() {
		Calendar c = Calendar.getInstance();
		int now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
		int rise = 7 * 60, set = 21 * 60;
		try {
			if (s.w != null && s.w.sunrise.length() >= 5 && s.w.sunset.length() >= 5) {
				rise = Integer.parseInt(s.w.sunrise.substring(0, 2)) * 60 + Integer.parseInt(s.w.sunrise.substring(3, 5));
				set = Integer.parseInt(s.w.sunset.substring(0, 2)) * 60 + Integer.parseInt(s.w.sunset.substring(3, 5));
			}
		} catch (Exception e) {
			// keep the defaults
		}
		return now >= set || now < rise;
	}

	/** The night clock comes when charging at night after a minute without touches. */
	private void checkNight() {
		long t = System.currentTimeMillis();
		boolean want = prefs.getBoolean("nightClock", true) && s.charging && isNight() && t >= nightPausedUntil
				&& t - lastTouch >= 60000 && !bubble.isOpen() && !sheet.isOpen() && !help.isOpen();
		if (want != s.nightClock) setNight(want);
		// While charging, look again in a minute even between clock ticks.
		handler.removeCallbacks(nightCheck);
		if (s.charging && !s.nightClock) handler.postDelayed(nightCheck, 61000 - Math.min(60000, t - lastTouch));
	}

	private final Runnable nightCheck = new Runnable() {
		public void run() {
			checkNight();
		}
	};

	/** Night clock on: the screen dim and kept on; off: the brightness and the screen setting as before. */
	private void setNight(boolean on) {
		s.nightClock = on;
		Log.i(this, "NOAPTE", "ceasul de noapte " + (on ? "pornit" : "oprit"));
		WindowManager.LayoutParams lp = getWindow().getAttributes();
		if (on) {
			lp.screenBrightness = Math.min(0.03f, prefs.getFloat("bright", 1));
			getWindow().setAttributes(lp);
			getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		} else applySettings();
		view.invalidate();
	}

	// --- Light sensor and brightness ------------------------------------------------------

	/** Below DARK_LUX the room counts as dark, above LIGHT_LUX as lit (in between: no change). */
	private static final float DARK_LUX = 10, LIGHT_LUX = 30;
	/** The room has to stay dark (or lit) this long before the theme follows. */
	private static final long LIGHT_HOLD_MS = 1500;
	private SensorManager sensors;
	private boolean resumed, roomDark, lightOn, lightFirst, lightWant;
	private float lastLux;

	/**
	 * Applies the room's state once it has held for LIGHT_HOLD_MS. A timer, not the next reading:
	 * the sensor reports only changes, so a room that goes dark and stays dark sends one reading.
	 */
	private final Runnable lightApply = new Runnable() {
		public void run() {
			if (lightWant == roomDark) return;
			roomDark = lightWant;
			Log.i(MainActivity.this, "SENZOR", "lumina: camera " + (roomDark ? "întunecată -> tema întunecată" : "luminată -> tema luminoasă") + " (" + Math.round(lastLux) + " lux)");
			applySettings();
			view.invalidate();
		}
	};

	private final SensorEventListener light = new SensorEventListener() {
		public void onSensorChanged(SensorEvent e) {
			float lux = e.values[0];
			lastLux = lux;
			// Light: the light theme; dark: the dark theme.
			boolean want = lux < DARK_LUX ? true : lux > LIGHT_LUX ? false : lightWant;
			// The first reading counts at once (the room is as it is when the app opens).
			if (lightFirst) {
				lightFirst = false;
				lightWant = want;
				lightApply.run();
				return;
			}
			if (want == lightWant) return;
			lightWant = want;
			handler.removeCallbacks(lightApply);
			if (want != roomDark) handler.postDelayed(lightApply, LIGHT_HOLD_MS);
		}

		public void onAccuracyChanged(Sensor sn, int acc) {
		}
	};

	/** Listens to the light sensor while ON (theme "sensor" and the app in front). */
	private void listenLight(boolean on) {
		if (sensors == null) sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
		Sensor sn = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
		if (sn == null || on == lightOn) return;
		lightOn = on;
		Log.i(this, "SENZOR", "senzorul de lumină " + (on ? "pornit" : "oprit"));
		lightFirst = true;
		lightWant = roomDark;
		handler.removeCallbacks(lightApply);
		if (on) sensors.registerListener(light, sn, SensorManager.SENSOR_DELAY_NORMAL);
		else sensors.unregisterListener(light);
	}

	/**
	 * Every sensor the app may use, present or missing, in the log at start (Viorel 2026-11-04);
	 * the compass box and the light-sensor button follow.
	 */
	private void checkSensors() {
		if (sensors == null) sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
		int[] types = { Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_MAGNETIC_FIELD, Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE,
				Sensor.TYPE_LIGHT, Sensor.TYPE_PROXIMITY, Sensor.TYPE_PRESSURE, Sensor.TYPE_AMBIENT_TEMPERATURE, Sensor.TYPE_RELATIVE_HUMIDITY };
		String[] names = { "busolă (vector de rotație)", "magnetometru", "accelerometru", "giroscop", "lumină", "proximitate", "presiune",
				"temperatură", "umiditate" };
		StringBuilder have = new StringBuilder(), miss = new StringBuilder();
		for (int k = 0; k < types.length; k++) {
			boolean ok = sensors != null && sensors.getDefaultSensor(types[k]) != null;
			StringBuilder b = ok ? have : miss;
			b.append(b.length() > 0 ? ", " : "").append(names[k]);
		}
		android.content.pm.PackageManager pm = getPackageManager();
		String[][] feats = { { "android.hardware.location.gps", "GPS" }, { "android.hardware.location.network", "localizare prin rețea (WiFi / mobil)" },
				{ "android.hardware.telephony", "telefonie (SIM)" }, { "android.hardware.wifi", "WiFi" } };
		for (String[] f : feats) {
			StringBuilder b = pm.hasSystemFeature(f[0]) ? have : miss;
			b.append(b.length() > 0 ? ", " : "").append(f[1]);
		}
		Log.i(this, "SENZOR", "prezenți: " + have);
		Log.i(this, "SENZOR", "lipsă: " + (miss.length() > 0 ? miss : "niciunul"));
		s.hasCompass = sensors != null && sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null;
		s.hasLight = hasLight();
		if (!s.hasCompass) Log.i(this, "SENZOR", "fără busolă: caseta Busolă e ascunsă, săgeata vântului arată nordul sus");
		if (!s.hasLight) Log.i(this, "SENZOR", "fără senzor de lumină: butonul Temă automată e dezactivat");
		// A theme set to the sensor on a phone without one: the phone's dark mode instead.
		if (!s.hasLight && "sensor".equals(prefs.getString("theme", "auto"))) prefs.edit().putString("theme", "auto").apply();
	}

	private boolean hasLight() {
		if (sensors == null) sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
		return sensors != null && sensors.getDefaultSensor(Sensor.TYPE_LIGHT) != null;
	}

	/**
	 * The brightness bar in the phone's colours: on Android 12+ the theme's palette (light accent
	 * for the level, neutral gray for the track, dark neutral for the sun), as the phone's own bar.
	 */
	private void barColours() {
		// v2.220 (Viorel): the theme's colours (as the chosen buttons), not the phone's.
		boolean d = s.dark;
		s.barFill = ro.meteoalarm.android.core.Theme.pastel(d);
		s.barTrack = ro.meteoalarm.android.core.Theme.dim(d);
		s.barIcon = ro.meteoalarm.android.core.Theme.onPastel(d);
	}


	private int sysColour(String name) {
		int id = getResources().getIdentifier(name, "color", "android");
		if (id == 0) return 0;
		try {
			return getResources().getColor(id, getTheme());
		} catch (Exception e) {
			return 0;
		}
	}

	/** The app's own brightness (0.004–1) set with the slider, or the phone's (-1). */
	private void applyBrightness() {
		// The night clock keeps its dim screen until it ends.
		if (s.nightClock) return;
		WindowManager.LayoutParams lp = getWindow().getAttributes();
		lp.screenBrightness = prefs.getFloat("bright", -1);
		getWindow().setAttributes(lp);
		s.brightAuto = lp.screenBrightness < 0;
	}

	/** The slider's current level: the app's own, or the phone's setting when there is none. */
	public float brightness() {
		float b = prefs.getFloat("bright", -1);
		if (b >= 0) return b;
		try {
			return Math.max(0.004f, Math.min(1, android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f));
		} catch (Exception e) {
			return 0.5f;
		}
	}

	public void autoBright() {
		Log.i(this, "GEST", "luminozitate automată (☀ pe bară)");
		setBrightness(-1, true);
		s.brightAuto = true;
		// v2.211 (Viorel): a notice at the bottom that the automatic brightness is on.
		note(Tr.t("Automatic brightness is on", "Luminozitatea automată este pornită"), 3000);
	}

	public void setBrightness(float b, boolean save) {
		if (b < 0) {
			prefs.edit().remove("bright").apply();
			applyBrightness();
			return;
		}
		b = Math.max(0.004f, Math.min(1, b));
		s.brightAuto = false;
		WindowManager.LayoutParams lp = getWindow().getAttributes();
		lp.screenBrightness = b;
		getWindow().setAttributes(lp);
		if (save) {
			prefs.edit().putFloat("bright", b).apply();
			Log.i(this, "GEST", "luminozitate " + Math.round(b * 100) + "%");
		}
	}

	/** The button next to the sun: the automatic theme (phone sensor), on or off. */
	public void toggleSensor() {
		if (!hasLight()) {
			Log.i(this, "SENZOR", "atingere pe tema automată, dar telefonul nu are senzor de lumină (buton dezactivat)");
			toast(Tr.t("This phone has no light sensor.", "Telefonul nu are senzor de lumină."));
			return;
		}
		boolean on = !"sensor".equals(prefs.getString("theme", "auto"));
		Log.i(this, "BUTON", "temă automată (senzor) " + (on ? "pornită" : "oprită"));
		// Off: the theme stays as it is now, chosen by hand.
		prefs.edit().putString("theme", on ? "sensor" : s.dark ? "dark" : "light").apply();
		applySettings();
		view.invalidate();
		note(on ? (Tr.t("Automatic theme (phone sensor): on", "Temă automată (senzor telefon): pornită"))
				: (Tr.t("Automatic theme (phone sensor): off", "Temă automată (senzor telefon): oprită")));
	}

	/** The moon button over the brightness bar: dark or light theme, chosen by hand. */
	public void toggleTheme() {
		Log.i(this, "BUTON", "temă " + (s.dark ? "luminoasă" : "întunecată"));
		prefs.edit().putString("theme", s.dark ? "light" : "dark").apply();
		applySettings();
		note(s.dark ? (Tr.t("Dark theme", "Tema întunecată")) : (Tr.t("Light theme", "Tema luminoasă")));
		view.invalidate();
	}

	/** v3.00 (Viorel): the connection icon next to the clock follows the phone's network. */
	private android.net.ConnectivityManager.NetworkCallback netCb;

	private void showNet() {
		int k = NetJob.kind(this);
		Object[] sg = NetJob.signal(this, k);
		int lv = (Integer) sg[0];
		String tag = (String) sg[1];
		if (k != s.net || lv != s.netLevel || !tag.equals(s.netTag)) {
			if (k != s.net || !tag.equals(s.netTag))
				Log.i(this, "REȚEA", (k == 0 ? "fără internet" : k == 1 ? "Wi-Fi" : k == 2 ? "date mobile" : "altă rețea") + (tag.length() > 0 ? " " + tag : "") + (lv >= 0 ? ", semnal " + lv + "/4" : ", semnal necunoscut"));
			s.net = k;
			s.netLevel = lv;
			s.netTag = tag;
			view.invalidate();
		}
	}

	private void listenNet(boolean on) {
		showNet();
		if (Build.VERSION.SDK_INT < 24) return;
		android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
		if (cm == null) return;
		try {
			if (on && netCb == null) {
				netCb = new android.net.ConnectivityManager.NetworkCallback() {
					private void again() {
						handler.post(new Runnable() {
							public void run() {
								showNet();
							}
						});
					}

					@Override
					public void onAvailable(android.net.Network n) {
						again();
						askRegions();
					}

					@Override
					public void onLost(android.net.Network n) {
						again();
					}

					@Override
					public void onCapabilitiesChanged(android.net.Network n, android.net.NetworkCapabilities nc) {
						again();
					}
				};
				cm.registerDefaultNetworkCallback(netCb);
			} else if (!on && netCb != null) {
				cm.unregisterNetworkCallback(netCb);
				netCb = null;
			}
		} catch (Exception e) {
			Log.e(this, "REȚEA", "urmărirea rețelei nu a pornit", e);
			netCb = null;
		}
	}

	@Override
	protected void onResume() {
		handler.removeCallbacks(loading);
		handler.post(loading);
		super.onResume();
		Log.i(this, "APP", "pe ecran");
		TerrainLayer.start(this);
		resumed = true;
		onScreen = true;
		listenLight("sensor".equals(prefs.getString("theme", "auto")));
		listenCompass(true);
		listenMove(true);
		lastTouch = System.currentTimeMillis();
		hideBars();
		// v2.288 (Viorel, A54 12.12): the margins and the camera band are made again at each return (from Parcels too), not only at the start and when the phone turns.
		getWindow().getDecorView().requestApplyInsets();
		registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
		if (navPanel != null && navPanel.isOpen()) navPanel.resume();
		watchScreen(true); // v5.24: stays on until the app closes, to catch the screen turning off
		listenNet(true);
		view.replayIcon();
		view.showLabels(3000); // v2.190 (Viorel): the capsule's names 3 s, then only the buttons
		view.showUpdated(4000);
		if (wx != null) wx.refresh();
		if (quakeWanted) handler.postDelayed(new Runnable() {
			public void run() {
				openQuakeIfWanted();
			}
		}, 700);
		handler.removeCallbacks(tick);
		handler.post(tick);
		if (!prefs.getBoolean("welcomed", false)) {
			if (!asked) {
				asked = true;
				welcome();
			}
			return;
		}
		// Back from the phone's settings, where the user went to allow location or notifications.
		backFromSettings();
		if (firstAsks != null) firstAsks.refresh(); // v2.240: back from the settings or the battery question
		quakesAfterUpdate();
		// Just updated: what is new in this version, once (instead of the update check this time).
		String cur = updater.installed();
		if (!cur.equals(prefs.getString("seenVersion", ""))) {
			news();
			return;
		}
		// Location and notifications: at the first start and, while refused, after each update.
		if (!asked && !updater.installed().equals(prefs.getString("consentVer", ""))) {
			asked = true;
			consents();
			return;
		}
		// v5.31 (Viorel 2026-11-14): no automatic update check; only ⚙︎ › Check for updates.
		// v2.232 (Viorel 2026-11-30, as KoLib 3.6): back from the browser and the new version is
		// still not installed: the window says so (on Samsung, Auto Blocker and Open Settings).
		updater.resumeDownload(); // v2.240: a download started before the app closed
		updater.afterDownload();
	}

	// --- Location ----------------------------------------------------------------------

	private boolean autoLoc() {
		return prefs.getBoolean("autoLoc", true);
	}

	/**
	 * v2.151 (Viorel: the compass followed him, the weather mostly by hand): while the app is on
	 * the screen and automatic location is on, the position is followed like the compass does
	 * (GPS, else the network); after FOLLOW_KM from the last look, the town is looked for again.
	 */
	private static final double FOLLOW_KM = 1.5;
	private android.location.Location followFrom;
	private final android.location.LocationListener follow = new android.location.LocationListener() {
		public void onLocationChanged(android.location.Location l) {
			herePos(l, "urmărire");
			if (!autoLoc() || s.locating) return;
			if (followFrom == null) {
				followFrom = l;
				return;
			}
			double km = distKm(followFrom.getLatitude(), followFrom.getLongitude(), l.getLatitude(), l.getLongitude());
			if (km < FOLLOW_KM || System.currentTimeMillis() - lastLocate < 60000L) return;
			followFrom = l;
			locWhy = "în mișcare, " + String.format(java.util.Locale.US, "%.1f", km) + " km (" + l.getProvider() + ")";
			locate(false);
		}

		public void onStatusChanged(String p, int status, android.os.Bundle extras) {}

		public void onProviderEnabled(String p) {}

		public void onProviderDisabled(String p) {}
	};

	/**
	 * v2.240 (Viorel 2026-11-30, inventar §4/§5): the phone's real position for the weather map's
	 * dot, from the same source as the compass. A fix older than 2 minutes is not taken, nor one
	 * much less exact than the one we have from the last 2 minutes.
	 */
	android.location.Location herePos;
	private static final long HERE_FRESH = 2 * 60000L;

	private void herePos(android.location.Location l, String how) {
		if (l == null) return;
		long now = System.currentTimeMillis(), age = now - l.getTime();
		if (age > HERE_FRESH) return;
		android.location.Location o = herePos;
		if (o != null && o.getTime() >= l.getTime()) return;
		if (o != null && now - o.getTime() < HERE_FRESH && l.hasAccuracy() && o.hasAccuracy() && l.getAccuracy() > 4 * Math.max(20, o.getAccuracy())) return;
		boolean log = o == null || distKm(o.getLatitude(), o.getLongitude(), l.getLatitude(), l.getLongitude()) > 0.1;
		herePos = l;
		wxMeState();
		// v2.327: the streets of the county / region we prepared, taken in advance for NAVIGARE (once, with internet)
		if (log && l.getAccuracy() < 500) NavFetch.warm(this, cities, l.getLatitude(), l.getLongitude(), false, null);
		if (log) Log.i(this, "LOC", "punct GPS pe hartă (" + how + ", " + l.getProvider() + (l.hasAccuracy() ? ", precizie " + Math.round(l.getAccuracy()) + " m" : "") + "): "
				+ String.format(java.util.Locale.US, "%.5f, %.5f", l.getLatitude(), l.getLongitude()));
	}

	private void listenMove(boolean on) {
		android.location.LocationManager lm = (android.location.LocationManager) getSystemService(LOCATION_SERVICE);
		if (lm == null) return;
		try {
			lm.removeUpdates(follow);
			if (!on || !autoLoc() || !Locator.allowed(this)) return;
			followFrom = null;
			// v2.240: every 25 m (was 200 m), so the map's dot follows the phone like the compass.
			if (lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)) lm.requestLocationUpdates(android.location.LocationManager.GPS_PROVIDER, 5000, 25, follow);
			else if (lm.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)) lm.requestLocationUpdates(android.location.LocationManager.NETWORK_PROVIDER, 10000, 25, follow);
			// the dot at once from the phone's last fix, if it is fresh (§5: never an old one)
			for (String pv : new String[] { android.location.LocationManager.GPS_PROVIDER, "fused", android.location.LocationManager.NETWORK_PROVIDER })
				try {
					android.location.Location l = lm.getLastKnownLocation(pv);
					if (l != null) herePos(l, "ultima cunoscută");
				} catch (Exception e) {
					// a provider without permission or missing
				}
		} catch (Exception e) {
			Log.w(this, "LOC", "urmărirea poziției nu a pornit: " + e.getClass().getSimpleName());
		}
	}

	/** Automatic location on or off; the locate button is gray while it is off. */
	private void setAutoLoc(boolean on) {
		if (on != autoLoc()) Follow.reset(this);
		prefs.edit().putBoolean("autoLoc", on).apply();
		if (resumed) listenMove(on);
		s.autoLoc = on;
		view.invalidate();
	}

	// --- Consents (Viorel 2026-11-04) --------------------------------------------------
	// Location and notifications are asked with a friendly explanation first: at the first start
	// and, while refused, again only after an app update (never at every start). After two refusals
	// Android no longer shows its question: then the button opens the phone's settings.

	private static final int REQ_LOC = 1, REQ_NOTIFY = 2, REQ_BGLOC = 3, REQ_FARM_NOTIFY = 4;
	/** The consents asked one after the other (location, then notifications). */
	private boolean chain;

	/**
	 * v2.240 (Viorel 2026-11-30, inventar §6): at the first start and after an update, while
	 * something is missing, the "Before you start" window with all the permissions on one page.
	 */
	private FirstAsks firstAsks;

	private FirstAsks firstAsks() {
		if (firstAsks == null) firstAsks = new FirstAsks(this, new FirstAsks.Host() {
			public boolean missing(int row) {
				if (row == FirstAsks.LOC) return !Locator.allowed(MainActivity.this);
				if (row == FirstAsks.NOTIFY) return !Notifier.on(MainActivity.this) && !prefs.getBoolean("notifyUserOff", false);
				if (row == FirstAsks.BGLOC) return !Locator.background(MainActivity.this);
				return !batteryFree();
			}

			public boolean blocked(int row) {
				if (row == FirstAsks.LOC) return prefs.getBoolean("locBlocked", false);
				if (row == FirstAsks.NOTIFY) return prefs.getBoolean("notifyBlocked", false) || hasNotifyPermission() && !Notifier.allowed(MainActivity.this);
				if (row == FirstAsks.BGLOC) return prefs.getBoolean("bgLocBlocked", false);
				return false;
			}

			public void allow(int row) {
				chain = false;
				if (row == FirstAsks.LOC) {
					if (prefs.getBoolean("locBlocked", false)) {
						prefs.edit().putBoolean("locWant", true).apply();
						openSettings(false);
					} else {
						Log.i(MainActivity.this, "ACORD", "localizare: cerere sistem");
						requestPermissions(new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION }, REQ_LOC);
					}
				} else if (row == FirstAsks.NOTIFY) askNotify();
				else if (row == FirstAsks.BGLOC) askBackgroundLocation();
				else askBattery();
			}

			public void closed(boolean all) {
				if (!Locator.allowed(MainActivity.this)) setAutoLoc(false);
			}
		});
		return firstAsks;
	}

	/**
	 * v2.300 (Viorel 21.12): "Allow all the time", for the widgets that follow the position. The
	 * location while using the app comes first; then Android's question (on Android 11+ its
	 * settings page); after a refusal, the app's settings (Permissions › Location).
	 */
	private void askBackgroundLocation() {
		if (!Locator.allowed(this)) {
			Log.i(this, "ACORD", "localizare tot timpul: întâi localizarea cât folosești aplicația");
			requestPermissions(new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION }, REQ_LOC);
			return;
		}
		if (prefs.getBoolean("bgLocBlocked", false)) {
			openSettings(false);
			return;
		}
		Log.i(this, "ACORD", "localizare tot timpul: cerere sistem");
		requestPermissions(new String[] { "android.permission.ACCESS_BACKGROUND_LOCATION" }, REQ_BGLOC);
	}

	/** v2.240: the phone does not hold the app back to save the battery (Android 6+). */
	private boolean batteryFree() {
		if (Build.VERSION.SDK_INT < 23) return true;
		android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
		return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
	}

	/** v2.240: the phone's question to let the app run in the background (else its battery settings). */
	private void askBattery() {
		Log.i(this, "ACORD", "rulare în fundal: cerere sistem");
		try {
			startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + getPackageName())));
		} catch (Exception e) {
			try {
				startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
			} catch (Exception e2) {
				Log.e(this, "ACORD", "setările bateriei nu s-au deschis", e2);
			}
		}
	}

	/** Asks what is still missing (v2.240: in the "Before you start" window). */
	private void consents() {
		prefs.edit().putString("consentVer", updater.installed()).apply();
		if (firstAsks().anyMissing()) {
			sheet.hide();
			firstAsks().show(s.dark);
			return;
		}
		chain = true;
		if (!Locator.allowed(this)) {
			explainLocation();
			return;
		}
		chainNotify();
	}

	private void chainNotify() {
		if (chain && !Notifier.on(this) && !prefs.getBoolean("notifyUserOff", false)) {
			explainNotify();
			return;
		}
		chain = false;
		sheet.hide();
	}

	private void explainLocation() {
		boolean blocked = prefs.getBoolean("locBlocked", false);
		Log.i(this, "ACORD", "explicație localizare" + (blocked ? " (blocată, spre setări)" : ""));
		String msg = Tr.t("Meteo Alarm can find your town by itself, so the forecast, the weather warnings and the earthquakes are for the exact place where you are, also when you travel. The position stays on the phone: it is used only to choose the town.",
				"Meteo Alarm poate găsi singură localitatea ta, ca prognoza, avertizările meteo și cutremurele să fie pentru locul exact în care ești, și când călătorești. Poziția rămâne pe telefon: e folosită doar ca să aleagă localitatea.")
				+ "\n\n" + (blocked ? Tr.t("The phone no longer shows its question, so allow Location for Meteo Alarm in the phone's settings (Permissions › Location).",
						"Telefonul nu mai arată întrebarea lui, așa că permite Locația pentru Meteo Alarm din setările telefonului (Permisiuni › Locație).")
						: Tr.t("If you say no, choose the town from the list; the app asks again only after an update.",
								"Dacă refuzi, alegi localitatea din listă; aplicația te mai întreabă doar după o actualizare."));
		sheet.show(Tr.t("Location", "Localizare"), msg, blocked ? Tr.t("Open settings", "Deschide setările") : Tr.t("Allow", "Permite"), new Runnable() {
			public void run() {
				if (prefs.getBoolean("locBlocked", false)) {
					prefs.edit().putBoolean("locWant", true).apply();
					openSettings(false);
					chainNotify();
				} else {
					Log.i(MainActivity.this, "ACORD", "localizare: cerere sistem");
					requestPermissions(new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION }, REQ_LOC);
				}
			}
		}, Tr.t("Not now", "Nu acum"), new Runnable() {
			public void run() {
				Log.i(MainActivity.this, "ACORD", "localizare: refuzată în explicație");
				setAutoLoc(false);
				chainNotify();
			}
		});
	}

	private void explainNotify() {
		boolean blocked = prefs.getBoolean("notifyBlocked", false) || (Build.VERSION.SDK_INT < 33 || hasNotifyPermission()) && !Notifier.allowed(this);
		Log.i(this, "ACORD", "explicație notificări" + (blocked ? " (blocate, spre setări)" : ""));
		String msg = Tr.t("Meteo Alarm can tell you, also while it is closed: when rain or snow starts or will start within the hour, when a weather warning is issued for your town, and when an earthquake of magnitude 3 or more happens in your country. Each event only once, nothing else. So you learn in time, without opening the app.",
				"Meteo Alarm îți poate spune, și când e închisă: când începe ploaia sau ninsoarea ori începe în următoarea oră, când se emite o avertizare meteo pentru localitatea ta și când are loc un cutremur cu magnitudinea 3 sau mai mare în țara ta. Fiecare eveniment o singură dată, nimic altceva. Așa afli la timp, fără să deschizi aplicația.")
				+ "\n\n" + (blocked ? Tr.t("The phone does not let the app notify, so turn on the notifications of Meteo Alarm in the phone's settings.",
						"Telefonul nu lasă aplicația să notifice, așa că pornește notificările pentru Meteo Alarm din setările telefonului.")
						: Tr.t("You can turn them off anytime in ⚙︎ › Notifications. If you say no, the app asks again only after an update.",
								"Le poți opri oricând din ⚙︎ › Notificări. Dacă refuzi, aplicația te mai întreabă doar după o actualizare."));
		sheet.show(Tr.t("Notifications", "Notificări"), msg, blocked ? Tr.t("Open settings", "Deschide setările") : Tr.t("Allow", "Permite"), new Runnable() {
			public void run() {
				askNotify();
			}
		}, Tr.t("Not now", "Nu acum"), new Runnable() {
			public void run() {
				Log.i(MainActivity.this, "ACORD", "notificări: refuzate în explicație");
				chain = false;
				sheet.hide();
			}
		});
	}

	private boolean hasNotifyPermission() {
		return Build.VERSION.SDK_INT < 33 || checkSelfPermission("android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED;
	}

	/** Turns the notifications on: the system question (13+), the settings when blocked, else on. */
	private void askNotify() {
		if (!hasNotifyPermission() && !prefs.getBoolean("notifyBlocked", false)) {
			Log.i(this, "ACORD", "notificări: cerere sistem");
			requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, REQ_NOTIFY);
			return;
		}
		if (!Notifier.allowed(this)) {
			prefs.edit().putBoolean("notifyWant", true).apply();
			chain = false;
			sheet.hide();
			openSettings(true);
			return;
		}
		notifyOn();
		chain = false;
		sheet.hide();
	}

	private void notifyOn() {
		prefs.edit().putBoolean("notify", true).putBoolean("notifyUserOff", false).putBoolean("notifyWant", false)
				.putLong("notifySince", System.currentTimeMillis()).apply();
		Log.i(this, "ACORD", "notificări: PORNITE");
		// v3.50 (Viorel): no notice on the phone that the notifications are on; only the message in the app.
		note(Tr.t("Notifications ON", "Notificări PORNITE"), 2000);
	}

	/** v2.358: one of the parcel alerts' switches; turned on, it checks at once. */
	private void farmAlertRow(SettingsPanel p, final String key, String icon, final String head, String sub) {
		final SettingsPanel.Handle[] h = new SettingsPanel.Handle[1];
		h[0] = p.toggle(icon, head, sub, FarmAlerts.on(this, key), new Runnable() {
			public void run() {
				boolean on = !FarmAlerts.on(MainActivity.this, key);
				prefs.edit().putBoolean(key, on).apply();
				Log.i(MainActivity.this, "MENIU", (key.equals(FarmAlerts.PHI) ? "alertă timp de pauză " : "alertă risc de boală ") + (on ? "PORNITĂ" : "OPRITĂ"));
				note((on ? Tr.t("{1}: ON", "{1}: PORNITĂ") : Tr.t("{1}: OFF", "{1}: OPRITĂ")).replace("{1}", head), 2200);
				if (on) {
					if (!hasNotifyPermission()) requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, REQ_FARM_NOTIFY);
					else if (!Notifier.allowed(MainActivity.this)) openSettings(true);
					else checkFarmAlerts();
				}
				h[0].set(on, null); // v3.030.05: in place
			}
		});
	}

	private void checkFarmAlerts() {
		final android.content.Context ctx = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				FarmAlerts.retell();
				FarmAlerts.run(ctx);
			}
		}).start();
	}

	/** ⚙︎ › Notifications: a switch. */
	/** v2.260: the hidden list of Update mode is open. */
	private boolean updMore, tutMore;

	private void toggleNotify() {
		if (Notifier.on(this)) {
			prefs.edit().putBoolean("notify", false).putBoolean("notifyUserOff", true).apply();
			Log.i(this, "ACORD", "notificări: OPRITE din meniu");
			note(Tr.t("Notifications OFF", "Notificări OPRITE"), 2000);
			return;
		}
		chain = false;
		explainNotify();
	}

	/** The app's page in the phone's settings (NOTIFY: its notifications page). */
	private void openSettings(boolean notify) {
		Log.i(this, "ACORD", "deschid setările telefonului (" + (notify ? "notificări" : "permisiuni") + ")");
		try {
			Intent i;
			if (notify && Build.VERSION.SDK_INT >= 26) {
				i = new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", getPackageName());
			} else {
				i = new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", android.net.Uri.parse("package:" + getPackageName()));
			}
			startActivity(i);
		} catch (Exception e) {
			Log.e(this, "ACORD", "setările nu s-au deschis", e);
		}
	}

	/** On return from the settings: what the user allowed there. */
	private void backFromSettings() {
		if (prefs.getBoolean("notifyWant", false) && Notifier.allowed(this)) {
			prefs.edit().putBoolean("notifyBlocked", false).apply();
			notifyOn();
		}
		if (prefs.getBoolean("locWant", false) && Locator.allowed(this)) {
			prefs.edit().putBoolean("locWant", false).putBoolean("locBlocked", false).apply();
			Log.i(this, "ACORD", "localizare: permisă din setări");
			setAutoLoc(true);
			locate(false);
		}
	}

	/** From the buttons (town name, locate): the explanation only when Android no longer asks. */
	private void askLocation() {
		asked = true;
		if (prefs.getBoolean("locBlocked", false)) {
			chain = false;
			explainLocation();
			return;
		}
		requestPermissions(new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION }, REQ_LOC);
	}

	@Override
	public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
		if (firstAsks != null && firstAsks.isOpen()) {
			// v2.240: the answer inside "Before you start": remember a final refusal, then the rows again.
			permResult(code);
			firstAsks.refresh();
			return;
		}
		permResult(code);
	}

	private void permResult(int code) {
		if (code == REQ_BGLOC) {
			boolean ok = Locator.background(this);
			// Not allowed: the next time straight to the app's settings (Android may not ask again).
			prefs.edit().putBoolean("bgLocBlocked", !ok).apply();
			Log.i(this, "ACORD", "localizare tot timpul: " + (ok ? "permisă" : "nepermisă"));
			return;
		}
		if (code == REQ_FARM_NOTIFY) {
			if (hasNotifyPermission()) checkFarmAlerts();
			else if (!shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS")) openSettings(true);
			return;
		}
		if (code == REQ_NOTIFY) {
			if (hasNotifyPermission()) {
				askNotify();
			} else {
				// No question shown any more (two refusals): the next time, the settings.
				boolean blocked = !shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS");
				prefs.edit().putBoolean("notifyBlocked", blocked).apply();
				Log.i(this, "ACORD", "notificări: refuzate în sistem" + (blocked ? " (Android nu mai întreabă)" : ""));
				chain = false;
				sheet.hide();
			}
			return;
		}
		if (Locator.allowed(this)) {
			Log.i(this, "ACORD", "localizare: permisă");
			prefs.edit().putBoolean("locBlocked", false).apply();
			setAutoLoc(true);
			locate(true);
		} else {
			boolean blocked = !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
					&& !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION);
			prefs.edit().putBoolean("locBlocked", blocked).apply();
			Log.i(this, "ACORD", "localizare: refuzată în sistem" + (blocked ? " (Android nu mai întreabă)" : ""));
			setAutoLoc(false);
			toast(Tr.t("Without location access, choose the town from the list.", "Fără acces la locație, alege localitatea din listă."));
		}
		if (chain) chainNotify();
		else sheet.hide();
	}

	private void toast(String msg) {
		Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
	}

	/** v2.313 (Viorel 24.12): the download box of the main screen, as the maps come. */
	private final Runnable loading = new Runnable() {
		public void run() {
			if (s != null && view != null) {
				ro.meteoalarm.android.core.Cities.City c = OffMaps.active(MainActivity.this);
				String text = c == null ? null : OffMaps.status(MainActivity.this, c);
				String town = c == null || text == null ? null : c.name;
				if (!same(text, s.loadText) || !same(town, s.loadTown)) {
					// A new box is the first one: the row goes back to its start.
					if (s.loadText == null && text != null) s.alerts.scroll = 0;
					s.loadText = text;
					s.loadTown = town;
					view.invalidate();
				}
			}
			handler.postDelayed(this, 1000);
		}
	};

	private static boolean same(String a, String b) {
		return a == null ? b == null : a.equals(b);
	}

	private final Runnable clearNote = new Runnable() {
		public void run() {
			warnMsgUp = false;
			s.note = "";
			s.noteLow = false;
			view.invalidate();
		}
	};

	/** A short notice over the status row after a button; it goes away after 1.5 seconds. */
	/** v2.288 (Viorel, A54 12.12: MeteoAlarm HTTP 500 all day): the warnings feed did not answer: said in the update line (and once in a notice), not an empty page of warnings. */
	private boolean warnsNoted;

	private void warnsNote(Fetcher.Result r) {
		if (r.forecast == null) return;
		if (r.warnSkipped) return; // not asked this time (v2.292): nothing changes on the screen
		boolean down = r.warn == null && Fetcher.feedFail.length() > 0;
		s.warnsDown = down;
		if (down && !warnsNoted && resumed) {
			// v2.290 (Viorel 12.12): the real wording, in the free space under the earthquake button; the last good warnings keep their time.
			String m = Tr.t("The servers are not answering, trying again in 3 minutes", "Serverele nu răspund, se va reîncerca în 3 minute");
			long ok = Fetcher.warnOkAt(this);
			if (ok > 0 && !s.warns.isEmpty()) m += "\n" + Tr.t("Warnings valid as of", "Avertizări valabile la") + " " + hm(ok);
			note(m, 5000);
			s.noteLow = true;
			warnMsgUp = true;
		}
		if (!down) dropWarnMsg();
		warnsNoted = down;
		if (down) warnRetrySoon();
		else if (warnTry != null) {
			handler.removeCallbacks(warnTry);
			warnTry = null;
		}
	}

	/** v2.291 (Viorel 12.12): the "servers are not answering" notice goes away by itself once the warnings are back. */
	private boolean warnMsgUp;

	private void dropWarnMsg() {
		if (!warnMsgUp) return;
		warnMsgUp = false;
		if (!s.noteLow) return;
		handler.removeCallbacks(clearNote);
		clearNote.run();
	}

	private static String hm(long ms) {
		Calendar c = Calendar.getInstance();
		c.setTimeInMillis(ms);
		return String.format(java.util.Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
	}

	/** v2.290: the warnings again in 3 minutes, while the app is open and the feed does not answer. */
	private Runnable warnTry;

	private void warnRetrySoon() {
		if (warnTry != null) return;
		final Context ctx = getApplicationContext();
		final Cities.City c = s.city;
		final long parcel = pageId > 0 && s.parcel != null ? pageId : 0;
		warnTry = new Runnable() {
			public void run() {
				warnTry = null;
				new Thread(new Runnable() {
					public void run() {
						final boolean ok = Fetcher.warnsOnly(ctx, c, parcel);
						handler.post(new Runnable() {
							public void run() {
								if (ok) {
									s.warns = parcel != 0 ? Fetcher.parcelWarnings(MainActivity.this, parcel, c) : Fetcher.warnings(MainActivity.this, c);
									s.warnsDown = false;
									warnsNoted = false;
									dropWarnMsg();
									view.invalidate();
								} else warnRetrySoon();
							}
						});
					}
				}).start();
			}
		};
		handler.postDelayed(warnTry, Fetcher.WARN_RETRY_MS);
	}

	private void note(String msg) {
		note(msg, 1500);
	}

	private void note(String msg, long ms) {
		s.note = msg;
		s.noteLow = false;
		s.noteTop = noteTop;
		view.invalidate();
		handler.removeCallbacks(clearNote);
		handler.postDelayed(clearNote, ms);
	}

	public void onBright() {
		Log.i(this, "BUTON", "luminozitate (soare)");
		note(s.brightAuto ? Tr.t("Automatic brightness is on", "Luminozitatea automată este pornită") : Tr.t("Brightness: slide on the bar", "Luminozitate: glisează pe bară"), s.brightAuto ? 3000 : 1500);
	}

	/** Notices of a look started from the town's name go under the line under the town. */
	private boolean noteTop;

	/** A tap on box K of the warnings row: its details in a bubble, in larger letters (the row waits 20 s). */
	public void onAlert(final int k, final float[] b) {
		Log.i(this, "GEST", "atingere casetă avertizare " + (k + 1) + " din " + s.alertCount());
		reopen = new Runnable() {
			public void run() {
				if (k < s.alertCount()) onAlert(k, s.alertRect(k));
			}
		};
		final int q = k - s.loadCount(); // v2.313: the download box comes first
		if (q >= 0 && q < s.quakeCount()) {
			// v2.100 (Viorel): the earthquake's information inside the main screen, not a bubble;
			// v2.112: each earthquake has its own box.
			reopen = null;
			boolean other = s.quakeOn && s.quakeSel != q;
			s.quakeSel = q;
			if (other && quakeSpacer >= 0) {
				Log.i(this, "CUTREMUR", "informații: alt cutremur, caseta " + (q + 1));
				int sp = quakeSpacer;
				quakeSpacer = -2; // built again from its top
				showQuakeInfo(sp, quakeW);
				view.invalidate();
			} else openQuakeInfo();
			return;
		}
		List<String[]> info = s.alertInfo(k);
		if (info.isEmpty()) return;
		String head = info.get(0)[1];
		List<Bubble.Row> rows = Bubble.info(info);
		bubble.place = s.place();
		bubble.show(view.px(b), bubbleWidth(0.86f, 280), head, rows, s.T.en, new Bubble.Pick() {
			public void picked(int i) {
			}
		});
	}

	/**
	 * v2.030 (Viorel, after the quake of 2026-11-18): the earthquake's bubble: its magnitude by the
	 * title, a map with the epicentre, the town and the felt circles (a tap opens it on the whole
	 * screen), distance and depth, how it was felt here, the source with its revision and why the
	 * Android alert may differ; then the other earthquakes of the day and the sources.
	 */
	/** v2.032: the INFP button's text after a check that brought no INFP value (null = as at first). */
	private String infpMiss;

	/** v2.100: the text size of the earthquake's screens. */
	private float quakeZk() {
		return (TextSize.tablet(this) ? 1.11f : 1f) * TextSize.get(this);
	}

	/** The other earthquakes of the day and the sources (rows as from Screen.alertInfo). */
	private List<String[]> quakeMore(ro.meteoalarm.android.core.Quakes.Official off) {
		List<String[]> info = s.alertInfo(0);
		boolean rest = false;
		List<String[]> more = new ArrayList<String[]>();
		for (int i = 1; i < info.size(); i++) {
			String[] r = info.get(i);
			if (r[0].equals("h") && r[1].equals(Tr.t("All in the last 24 h", "Toate în ultimele 24 h"))) rest = true;
			if (rest || r[0].equals("s")) more.add(r);
		}
		if (off != null && off.code.equals("ro")) more.add(new String[] { "s", Tr.t("Source: ", "Sursă: ") + "INFP (infp.ro), EMSC." });
		else if (off != null) more.add(new String[] { "s", Tr.t("Source: ", "Sursă: ") + off.name + " (" + off.site + "), EMSC." });
		return more;
	}

	/**
	 * v2.100 (Viorel, mockups m8, m9): a tap on the Earthquake box (or on its notice) opens the
	 * earthquake's information inside the main screen: portrait under the Feels like card (the
	 * boxes below hidden), landscape in the left part; ‹ or Back close it and the boxes come back.
	 */
	private void openQuakeInfo() {
		if (s.mainQuake() == null) return;
		bubble.hide();
		if (s.statsOn) closeStats();
		if (!s.quakeOn) {
			Log.i(this, "CUTREMUR", "informații cutremur deschise în ecranul principal");
			s.quakeOn = true;
			s.pageS.scroll = 0;
			quakeSpacer = -1;
			view.statsReset();
		}
		view.invalidate();
	}

	private void closeQuakeInfo() {
		if (!s.quakeOn) return;
		Log.i(this, "CUTREMUR", "informații cutremur închise");
		s.quakeOn = false;
		s.pageS.scroll = 0;
		statsBox.removeAllViews();
		statsBox.setVisibility(View.GONE);
		quakeSpacer = -1;
		view.statsReset();
		view.invalidate();
	}

	/** Where the earthquake's information was last built: the room above it and its width (pixels). */
	private int quakeSpacer = -1, quakeW = -1;

	/** New data: the information built again, at the same place in its scrolling. */
	private void refreshQuakeInfo() {
		if (!s.quakeOn) return;
		if (s.mainQuake() == null) {
			closeQuakeInfo();
			return;
		}
		if (quakeSpacer >= 0) showQuakeInfo(quakeSpacer, quakeW);
	}

	/** Builds the earthquake's information in the Statistics' place (SPACER: the room above it that scrolls away). */
	private void showQuakeInfo(int spacer, int width) {
		final ro.meteoalarm.android.core.Quakes.Quake q = s.mainQuake();
		if (q == null) {
			closeQuakeInfo();
			return;
		}
		android.widget.ScrollView old = statsBox.getChildCount() > 0 && statsBox.getChildAt(0) instanceof android.widget.ScrollView ? (android.widget.ScrollView) statsBox.getChildAt(0) : null;
		final int y0 = old != null && quakeSpacer == spacer ? old.getScrollY() : 0;
		quakeSpacer = spacer;
		quakeW = width;
		statsBox.removeAllViews();
		final float dp = getResources().getDisplayMetrics().density;
		final float zk = quakeZk();
		final Cities.City town = s.city;
		final String[] t = s.quakeTexts(q);
		final ro.meteoalarm.android.core.Quakes.Official off = Fetcher.officialOf(town);
		final String on = off == null ? "" : off.name;
		QuakeCard.Hooks k = new QuakeCard.Hooks();
		k.back = new Runnable() {
			public void run() {
				closeQuakeInfo();
			}
		};
		k.full = new Runnable() {
			public void run() {
				Log.i(MainActivity.this, "CUTREMUR", "ecran întreg din ecranul principal");
				openQuakeFull(q, town, true);
			}
		};
		String miss = infpMiss;
		infpMiss = null;
		if (off != null && !q.official) {
			k.refresh = new Runnable() {
				// v2.032 (Viorel): ask the institute now; the information is built again with what came.
				public void run() {
					Log.i(MainActivity.this, "CUTREMUR", "verificare " + on + " cerută din informații");
					new Thread(new Runnable() {
						public void run() {
							Fetcher.quakesOnly(MainActivity.this, town);
							runOnUiThread(new Runnable() {
								public void run() {
									if (isFinishing() || s == null || town != s.city) return;
									s.quakes = Fetcher.quakes(MainActivity.this, town); s.quakesFelt = Fetcher.quakesFelt(MainActivity.this, town);
									ro.meteoalarm.android.core.Quakes.Quake nq = s.mainQuake();
									infpMiss = nq != null && nq.official ? null
											: on + Tr.t(" has no value for it yet · try again", " nu are încă o valoare · încearcă din nou");
									refreshQuakeInfo();
									view.invalidate();
								}
							});
						}
					}).start();
				}
			};
			k.refreshText = miss != null ? miss : "↻ " + Tr.t("Refresh from ", "Reîmprospătează de la ") + on;
			k.refreshName = on;
		}
		k.more = quakeMore(off);
		k.titlePx = 23 * view.scale(); // v2.101: as the section titles (NEXT HOURS)
		android.widget.LinearLayout all = new android.widget.LinearLayout(this);
		all.setOrientation(android.widget.LinearLayout.VERTICAL);
		if (spacer > 0) {
			// As with the Statistics: a tap on the room (the page above shows through) goes to the main screen.
			View room = new View(this) {
				float x0, y0;
				boolean far;

				@Override
				public boolean onTouchEvent(android.view.MotionEvent e) {
					int act = e.getActionMasked();
					if (act == android.view.MotionEvent.ACTION_DOWN) {
						x0 = e.getRawX();
						y0 = e.getRawY();
						far = false;
					} else if (act == android.view.MotionEvent.ACTION_MOVE) {
						if (Math.abs(e.getRawX() - x0) > 10 * dp || Math.abs(e.getRawY() - y0) > 10 * dp) far = true;
					} else if (act == android.view.MotionEvent.ACTION_UP && !far) {
						int[] b = new int[2];
						view.getLocationOnScreen(b);
						view.tapAt(e.getRawX() - b[0], e.getRawY() - b[1]);
					}
					return true;
				}
			};
			all.addView(room, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, spacer));
		}
		all.addView(QuakeCard.info(this, q, town, s, t, s.dark, fReg, fBold, zk, width, k));
		// v2.111: room at the end, so the last box comes up above the floating buttons.
		all.setPadding(0, 0, 0, Math.round(96 * view.scale()));
		// v2.106 (Viorel): pulling down at the top still refreshes, as on the main screen.
		final android.widget.ScrollView sv = new PullScroll(this, view);
		sv.setVerticalScrollBarEnabled(false);
		sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
		sv.addView(all);
		sv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
			public void onScrollChange(View v, int x, int y, int ox, int oy) {
				view.statsScrolled(y);
			}
		});
		statsBox.addView(sv, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		view.statsScrolled(y0);
		if (y0 > 0) sv.post(new Runnable() {
			public void run() {
				sv.scrollTo(0, y0);
				view.statsScrolled(sv.getScrollY());
			}
		});
		Log.i(this, "CUTREMUR", "informații: M" + t[2] + " " + q.src + ", " + t[4]);
	}

	/**
	 * v2.100 (Viorel, mockups m10, m11): an earthquake on the whole screen (from ⚙︎ › Earthquakes, or
	 * the square / the map of the information); ‹ or Back return where it was opened from.
	 */
	private void openQuakeFull(ro.meteoalarm.android.core.Quakes.Quake q, Cities.City c, boolean withMore) {
		// v2.102 (Viorel): the value's history the same everywhere: the list's quake is the town's
		// quake (with its first value and revisions) when it is the same event.
		if (s.quakes != null) for (ro.meteoalarm.android.core.Quakes.Quake m : s.quakes)
			if (m != q && Math.abs(m.time - q.time) < 120000L && Math.abs(m.lat - q.lat) < 1 && Math.abs(m.lon - q.lon) < 1) {
				q = m;
				break;
			}
		QuakeCard.Hooks k = new QuakeCard.Hooks();
		if (withMore) k.more = quakeMore(Fetcher.officialOf(c));
		k.titlePx = 23 * view.scale();
		// v2.113: the moon (theme) opens the same whole screen again, in the new colours.
		final ro.meteoalarm.android.core.Quakes.Quake fq = q;
		final Cities.City fc = c;
		final boolean fm = withMore;
		final Runnable again = new Runnable() {
			public void run() {
				openQuakeFull(fq, fc, fm);
			}
		};
		k.foot = new QuakeCard.Foot() {
			public View make(final Runnable close, android.view.Window w) {
				return fullFoot(close, w, again);
			}
		};
		QuakeCard.full(this, q, c, s, s.dark, fReg, fBold, quakeZk(), k);
	}

	/** v2.107 (Viorel): just installed or updated: the institute's earthquakes at once (Fetcher.quakesAfterUpdate). */
	private void quakesAfterUpdate() {
		final Cities.City town = s == null ? null : s.city;
		if (town == null || Fetcher.officialOf(town) == null || VERSION.equals(prefs.getString("quakeVer", ""))) return;
		new Thread(new Runnable() {
			public void run() {
				if (!Fetcher.quakesAfterUpdate(MainActivity.this, town)) return;
				runOnUiThread(new Runnable() {
					public void run() {
						if (isFinishing() || s == null || town != s.city) return;
						s.quakes = Fetcher.quakes(MainActivity.this, town); s.quakesFelt = Fetcher.quakesFelt(MainActivity.this, town);
						refreshQuakeInfo();
						view.invalidate();
					}
				});
			}
		}).start();
	}

	/**
	 * v2.114/v2.115 (Viorel): the earthquake's whole screen has its own floating buttons: ☀ alone, a
	 * round button the size of ‹, at the bottom left (its own brightness bar at the left); the
	 * battery at the right, as on the main screen. Nothing reaches the main screen under it.
	 */
	private View fullFoot(final Runnable close, final android.view.Window w, final Runnable again) {
		final float dp = getResources().getDisplayMetrics().density;
		return new View(this) {
			float k = 1, fb, right, level, sx, sy, sr;
			boolean bar, onBar, onSun, out;
			float y0, pos0;
			final float[] barR = new float[4];
			final android.graphics.Paint fill = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), edge = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
			final Runnable hide = new Runnable() {
				public void run() {
					bar = false;
					invalidate();
				}
			};

			private void place() {
				int W = getWidth(), H = getHeight();
				k = Math.max(0.3f, view.scale());
				int nb = 0, cl = 0, cr = 0;
				android.view.WindowInsets in = getRootWindowInsets();
				if (in != null) {
					nb = in.getSystemWindowInsetBottom();
					if (Build.VERSION.SDK_INT >= 28 && in.getDisplayCutout() != null) {
						cl = in.getDisplayCutout().getSafeInsetLeft();
						cr = in.getDisplayCutout().getSafeInsetRight();
					}
					// v2.285: in landscape the three buttons stand at a side; the sun and the battery keep clear of them.
					cl = Math.max(cl, in.getSystemWindowInsetLeft());
					cr = Math.max(cr, in.getSystemWindowInsetRight());
				}
				// The sun: as big as ‹, its left at the same place.
				sr = QuakeCard.BACK * quakeZk() * dp / 2;
				sx = 16 * dp + cl + sr;
				sy = H - nb - 16 * dp - sr;
				right = (W - 16 * dp - cr) / k;
				// The battery's row centred on the sun.
				fb = sy / k - 32;
				float ch = H / k, bw = 84, bh = ch * (W > H ? 0.55f : 0.42f);
				barR[0] = (16 * dp + cl) / k + 8; barR[1] = (sy - sr - 16 * dp) / k - bh; barR[2] = bw; barR[3] = bh;
				if (barR[1] < 40) {
					barR[1] = 40;
					barR[3] = Math.max(120, (sy - sr - 16 * dp) / k - 40);
				}
			}

			@Override
			protected void onDraw(android.graphics.Canvas c) {
				place();
				boolean dk = s.dark;
				fill.setColor(bar ? view.accent() : QuakeCard.disc(dk));
				c.drawCircle(sx, sy, sr, fill);
				edge.setStyle(android.graphics.Paint.Style.STROKE);
				edge.setStrokeWidth(Math.max(1, dp));
				edge.setColor(ro.meteoalarm.android.core.Theme.ink(dk) & 0xFFFFFF | 0x38000000);
				c.drawCircle(sx, sy, sr, edge);
				view.drawSun(c, sx, sy, sr * 1.5f, bar ? (dk ? ro.meteoalarm.android.core.Theme.page(dk) : 0xFFFFFFFF) : ro.meteoalarm.android.core.Theme.ink(dk));
				view.drawBattBar(c, k, fb, right, bar ? barR : null, level);
				postInvalidateDelayed(30000);
			}

			private boolean in(float[] r, float x, float y) {
				return r[2] > 0 && x >= r[0] && x <= r[0] + r[2] && y >= r[1] && y <= r[1] + r[3];
			}

			private boolean onSunAt(float px, float py) {
				return (px - sx) * (px - sx) + (py - sy) * (py - sy) <= sr * sr * 1.2f;
			}

			private void setLevel(float lv, boolean save) {
				level = Math.max(0, Math.min(1, lv));
				setBrightness(WeatherView.toLevel(level), save);
				sync();
				invalidate();
			}

			private void sync() {
				if (w == null) return;
				WindowManager.LayoutParams a = w.getAttributes();
				a.screenBrightness = getWindow().getAttributes().screenBrightness;
				w.setAttributes(a);
			}

			@Override
			public boolean onTouchEvent(android.view.MotionEvent e) {
				int act = e.getActionMasked();
				float x = e.getX() / k, y = e.getY() / k;
				if (act == android.view.MotionEvent.ACTION_DOWN) {
					onSun = onSunAt(e.getX(), e.getY());
					onBar = bar && in(barR, x, y);
					out = bar && !onBar && !onSun;
					y0 = e.getY();
					pos0 = level;
					if (onBar || onSun || out) removeCallbacks(hide);
					return onSun || onBar || out;
				}
				if (onBar) {
					if (act == android.view.MotionEvent.ACTION_MOVE) setLevel(pos0 - (e.getY() - y0) / (barR[3] * k), false);
					else if (act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL) {
						setLevel(pos0 - (e.getY() - y0) / (barR[3] * k), true);
						postDelayed(hide, 4000);
					}
					return true;
				}
				if (act != android.view.MotionEvent.ACTION_UP) return true;
				if (out) hide.run();
				else if (onSun && onSunAt(e.getX(), e.getY())) {
					Log.i(MainActivity.this, "CUTREMUR", "ecran întreg: bara de luminozitate " + (bar ? "închisă" : "deschisă"));
					if (bar) hide.run();
					else {
						level = WeatherView.toPos(brightness());
						bar = true;
						postDelayed(hide, 3000);
						invalidate();
					}
				}
				return true;
			}

			@Override
			protected void onAttachedToWindow() {
				super.onAttachedToWindow();
				sync();
				view.footFull = this;
			}

			@Override
			protected void onDetachedFromWindow() {
				removeCallbacks(hide);
				if (view.footFull == this) view.footFull = null;
				super.onDetachedFromWindow();
			}
		};
	}

	/** v2.030: a tap on an earthquake notice: the town's screen and the earthquake's bubble, once the data are there. */
	private void openQuakeIfWanted() {
		if (!quakeWanted || view == null || s == null) return;
		if (s.mainQuake() == null || view.getWidth() == 0) return;
		quakeWanted = false;
		if (pageId != 0) showPage(0);
		handler.postDelayed(new Runnable() {
			public void run() {
				if (s.mainQuake() != null) onAlert(0, s.alertRect(0));
			}
		}, 500);
	}

	/**
	 * A tap on the town's name: one look with the GPS for a better forecast; automatic location
	 * stays as it is.
	 */
	public void onTownName() {
		if (pageId > 0) {
			parcelBubble();
			return;
		}
		if (pageId < 0) {
			// v2.150: another town of the list: its name opens the list (the way back without swiping).
			openPlaces();
			return;
		}
		Log.i(this, "GEST", "atingere nume localitate (o căutare GPS)");
		if (!Locator.allowed(this)) {
			askLocation();
			return;
		}
		noteTop = true;
		locate(true);
	}

	/**
	 * Locate button: always looks for the position. v3.032.06 (the Log from Italy: a tap turned automatic location off
	 * before the trip and the app stayed on the old town): it never turns it off; off -> on (the button filled).
	 */
	public void onLocate() {
		Log.i(this, "BUTON", "localizare");
		noteTop = false;
		if (!autoLoc()) {
			switchLocate();
			return;
		}
		if (!Locator.allowed(this)) askLocation();
		else locate(true);
	}

	/** ⚙︎ Auto location, On / Off: on -> a look now; the only place that turns it off. */
	private void switchLocate() {
		noteTop = false;
		if (autoLoc()) {
			setAutoLoc(false);
			note(Tr.t("Automatic location OFF", "Localizare automată OPRITĂ"), 2000);
			return;
		}
		setAutoLoc(true);
		note(Tr.t("Automatic location ON", "Localizare automată PORNITĂ"), 2000);
		if (!Locator.allowed(this)) askLocation();
		else locate(false);
	}

	/**
	 * Finds the phone's town. The weather is then for the exact position; the town is added to
	 * the list on the phone when cities.txt does not have it. SAY: report failures (a tap).
	 */
	private void locate(final boolean say) {
		// Already looking: the answer of that look comes (no second wait that would never end).
		if (s.locating) {
			Log.i(this, "LOC", "verificare sărită: o căutare e deja în curs");
			return;
		}
		final String reason = say ? "la cerere" : locWhy.length() > 0 ? locWhy : "automată";
		locWhy = "";
		final long started = System.currentTimeMillis();
		lastLocate = started;
		Log.i(this, "LOC", "caut poziția (" + reason + ")");
		s.locating = true;
		view.invalidate();
		if (say) note(Tr.t("Looking for the exact position…", "Caut poziția exactă…"));
		locator.locate(new Locator.Result() {
			public void found(double lat, double lon, String town, String rawCounty, String district, String country, String match) {
				s.locating = false;
				boolean home = country.equals("ro");
				String county = home ? cities.county(rawCounty) : rawCounty.trim();
				// United States (v2.30): the state, in English (OpenStreetMap's local names come first in MATCH).
				if (country.equals("us")) {
					String st = Cities.stateName(match.split("/")[0]);
					if (st.length() == 0) st = Cities.stateName(rawCounty);
					if (st.length() > 0) county = st;
				}
				usFound(country, country.equals("us") ? county : "");
				if (county.length() == 0) county = town;
				// The neighbourhood is only shown, never kept: the town keeps its name in the list.
				String name = town;
				// v2.310: a town of the list is taken as the list has it (Firenze is the saved Florența).
				Cities.City found = Kept.asListed(MainActivity.this, new Cities.City(country, county, name, 0, 0, match), lat, lon);
				name = found.name;
				county = found.county;
				match = found.match;
				Cities.City listed = cities.find(found);
				if (listed != null) name = listed.name;
				double la = Math.round(lat * 10000) / 10000.0, lo = Math.round(lon * 10000) / 10000.0;
				// The town shown changes only when the phone is out of its boundary by more than
				// EDGE_M metres (a more exact name, as a sector of the same town, is taken at once).
				Cities.City cur = MainActivity.this.town;
				// v3.032.06: the town shown was found without internet; its region came now, so its warnings are looked for again.
				boolean regionNow = Kept.noRegion(cur) && !Kept.noRegion(found) && cur.country.equals(country) && Warnings.fold(cur.name).equals(Warnings.fold(name));
				if (regionNow) cur = town(new Cities.City(country, county, cur.name, cur.lat, cur.lon, match));
				boolean same = found.same(cur);
				Area area = cur == null || same ? null : loadArea(cur);
				boolean keep = area != null && area.holds(lat, lon, EDGE_M);
				// v3.026.01: the municipality's boundary holds its villages too: it does not keep the town over one apart from it.
				if (keep && home) {
					Cities.City v = Places.villages(MainActivity.this).part(lat, lon, cur.name);
					keep = v == null || !Warnings.fold(v.name).equals(Warnings.fold(found.name));
				}
				Cities.City here = keep ? new Cities.City(cur.country, cur.county, cur.name, la, lo, cur.match)
						: new Cities.City(country, county, name, la, lo, match);
				boolean added = cities.find(here) == null;
				learn(here);
				if (added) Log.i(MainActivity.this, "LOC", here.name + ": adăugată în lista " + (here.country.equals("ro") ? "județului " : "regiunii ") + here.county);
				// v4.40: the first time in another country or US state, its small localities are downloaded.
				if (!locator.lastOffline) Places.located(MainActivity.this, here.country, here.county);
				if (added && say) toast((Tr.t("Added to the list: ", "Adăugată în listă: ")) + here.label());
				if (!keep) fetchArea(here, town, null, lat, lon);
				boolean moved = cur == null || regionNow || !here.same(cur) || distKm(cur.lat, cur.lon, la, lo) > 1;
				// v2.240 (Viorel 2026-11-30, inventar §5): an old fix (> 2 min) never moves the point
				// of the same town; a fresh one moves it from ~100 m on, without a new download.
				boolean stale = locator.lastAge > HERE_FRESH;
				if (stale && cur != null && here.same(cur) && moved) {
					moved = false;
					here = cur;
				}
				boolean nudge = !moved && !stale && cur != null && here.same(cur) && distKm(cur.lat, cur.lon, la, lo) > 0.1;
				if (!stale) herePos(locator.lastFix, "căutarea localității");
				// The first town found (first install): it becomes the town shown and a favourite,
				// even when it is the town shown by default (Viorel 2026-11-04, tablet log).
				boolean first = !prefs.getBoolean("firstFound", false) || prefs.getString(Region.favsKey(here), "").length() == 0;
				// v2.143 (Viorel, a drive through several towns): one line per look, old -> new town, source, accuracy, distance.
				String was = cur == null ? "(niciuna)" : cur.name + (cur.county.length() > 0 && !cur.county.equals(cur.name) ? ", " + cur.county : "");
				String now = here.name + (here.county.length() > 0 && !here.county.equals(here.name) ? ", " + here.county : "");
				String dist = cur == null || (cur.lat == 0 && cur.lon == 0) ? "" : ", la " + String.format(java.util.Locale.US, "%.1f", distKm(cur.lat, cur.lon, la, lo)) + " km de punctul anterior";
				String tail = " (" + reason + "; " + locator.lastHow + dist + "; " + (System.currentTimeMillis() - started) / 1000 + " s; " + la + ", " + lo + ")";
				if (moved && cur != null && !here.same(cur)) Log.i(MainActivity.this, "LOC", "LOCALITATE SCHIMBATĂ: " + was + " -> " + now + tail);
				else if (keep && !found.same(cur)) Log.i(MainActivity.this, "LOC", "rămâne " + was + ": încă în limitele ei (+" + Math.round(EDGE_M) + " m), deși harta spune " + town + tail);
				else if (moved || first) Log.i(MainActivity.this, "LOC", "localitate setată: " + now + tail);
				else if (nudge) Log.i(MainActivity.this, "LOC", "punct actualizat (aceeași localitate, fără descărcare): " + now + tail);
				else Log.i(MainActivity.this, "LOC", "fără schimbare" + (stale ? " (poziție veche, punctul rămâne)" : "") + ": " + now + tail);
				Kept.seen(MainActivity.this, here);
				if (!stale) Follow.fromApp(MainActivity.this, here); // v3.032.06: also when nothing changed here: the background may have been in another town
				if (cur != null && !here.same(cur)) {
					// v2.310 (Viorel 24.12): the towns saved and those of a long stay are not lost when the first one changes.
					Kept.moved(MainActivity.this, cur, here);
					pageState();
				}
				if (moved || first || nudge) {
					setCity(here, false);
					Follow.fromApp(MainActivity.this, here); // v2.300: the widgets that follow the position too
					if (first) {
						prefs.edit().putBoolean("firstFound", true).apply();
						Log.i(MainActivity.this, "LOC", "prima localitate găsită: " + here.label() + " setată + adăugată la favorite");
					}
				}
				view.invalidate();
				if (moved || say) {
					if (pageId != 0) fetchTownQuiet();
					else fetch();
				}
				noteTop = false;
			}

			public void failed(String why) {
				s.locating = false;
				String what = why.equals("off") ? "localizarea e oprită pe telefon" : why.equals("nofix") ? "niciun semnal GPS/rețea în 30 s și nicio poziție cunoscută"
						: why.equals("noplace") ? "poziția e găsită, dar numele localității nu (fără internet?)" : why;
				String tag = " (" + reason + "; " + (System.currentTimeMillis() - started) / 1000 + " s" + (locator.lastHow.length() > 0 && why.equals("noplace") ? "; " + locator.lastHow : "") + ")";
				if (why.equals("busy")) Log.i(MainActivity.this, "LOC", "căutare deja în curs");
				else Log.w(MainActivity.this, "LOC", "verificarea localității a eșuat: " + what + tag);
				noteTop = false;
				view.invalidate();
				if (!say || why.equals("busy")) return;
				if (why.equals("off")) toast(Tr.t("Location is off on the phone.", "Localizarea e oprită pe telefon."));
				else if (why.equals("nofix")) toast(Tr.t("The position could not be found.", "Poziția nu a putut fi găsită."));
				else toast(Tr.t("The town could not be found (internet?).", "Localitatea nu a putut fi găsită (internet?)."));
			}
		});
	}

	/** The town shown is C (the same place, with its region known now). */
	private Cities.City town(Cities.City c) {
		if (s.city == town) s.city = c;
		return town = c;
	}

	private volatile boolean regionsBusy;

	/** v3.032.06: with internet again, the region of the towns abroad found without it; then the weather and the warnings again. */
	private void askRegions() {
		if (regionsBusy) return;
		regionsBusy = true;
		final Context ctx = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				boolean came = false;
				try {
					came = Kept.regions(ctx);
				} catch (Exception e) {
					Log.e(ctx, "LOC", "regiunea localităților găsite fără internet", e);
				}
				regionsBusy = false;
				if (came) handler.post(new Runnable() {
					public void run() {
						if (!isFinishing()) regionsCame();
					}
				});
			}
		}).start();
	}

	private void regionsCame() {
		Cities.City shown = pageId < 0 ? s.city : null, c = Cities.City.fromKey(prefs.getString("city", ""));
		if (c != null && town != null && Kept.noRegion(town) && !Kept.noRegion(c) && c.country.equals(town.country) && Warnings.fold(c.name).equals(Warnings.fold(town.name))) {
			town(c);
			learn(c);
		}
		// The page of another town of the list: the same town, its id is another one now.
		if (shown != null) for (Cities.City o : places())
			if (o.country.equals(shown.country) && Warnings.fold(o.name).equals(Warnings.fold(shown.name)) && Fetcher.placeId(o) != pageId && Kept.noRegion(shown)) pageId = Fetcher.placeId(o);
		pageState();
		fetch();
		view.invalidate();
	}

	/** Shows D (null or empty: none) after the town, and keeps it for the next start. */
	private void setDistrict(String d) {
		s.district = "";
		prefs.edit().putString("district", s.district).putString("districtOf", s.city != null ? s.city.key() : "").apply();
	}

	/**
	 * Up to v1.40 a neighbourhood was kept as a town ("Călărași, Mircea Vodă"): such entries become
	 * their town again, in the learned towns, the favourites and the town shown.
	 */
	private void cleanNeighbourhoods() {
		SharedPreferences.Editor e = prefs.edit();
		for (String key : new String[] { "myCities", "favs" }) {
			StringBuilder b = new StringBuilder();
			List<Cities.City> kept = new ArrayList<Cities.City>();
			for (String k : prefs.getString(key, "").split("\n")) {
				Cities.City c = baseTown(Cities.City.fromKey(k));
				if (c == null) continue;
				boolean dup = false;
				for (Cities.City o : kept) dup |= o.same(c);
				if (dup) continue;
				kept.add(c);
				b.append(b.length() > 0 ? "\n" : "").append(c.key());
			}
			e.putString(key, b.toString());
		}
		Cities.City cur = Cities.City.fromKey(prefs.getString("city", ""));
		Cities.City base = baseTown(cur);
		if (cur != null && base != null && !base.name.equals(cur.name)) e.putString("city", base.key()).putString("district", "").putString("districtOf", "");
		e.apply();
	}

	private static Cities.City baseTown(Cities.City c) {
		if (c == null || c.abroad() || c.name.indexOf(", ") < 0) return c;
		return new Cities.City(c.country, c.county, c.name.substring(0, c.name.indexOf(", ")), c.lat, c.lon, c.match);
	}

	/** Margin (metres) past a town's boundary before the town shown changes. */
	private static final double EDGE_M = 150;

	/**
	 * Keeps a town found by the location, with where the phone was: it replaces the listed town's
	 * coordinates (choosing it from the list then gives the weather there) or joins the list.
	 */
	private void learn(Cities.City c) {
		if (passing(c)) {
			Visits v = new Visits(prefs.getString("visits", ""));
			if (v.visit(c, Visits.today(System.currentTimeMillis()))) Log.i(this, "LOC", c.label() + ": trecut des pe aici, rămâne în lista județului");
			prefs.edit().putString("visits", v.toString()).apply();
		}
		cities.put(c);
		StringBuilder b = new StringBuilder(c.key());
		for (String k : prefs.getString("myCities", "").split("\n")) {
			Cities.City m = Cities.City.fromKey(k);
			if (m == null || m.same(c)) continue;
			b.append('\n').append(k);
		}
		prefs.edit().putString("myCities", b.toString()).apply();
	}

	/** v4.20: the towns of cities.txt (v4.40: and of world.txt, us.txt), always listed; not counted as places passed through. */
	private final java.util.HashSet<String> builtIn = new java.util.HashSet<String>();

	/** A place not in the app's own list (v4.40: in any country): listed only while the phone passes there. */
	private boolean passing(Cities.City c) {
		return c != null && !builtIn.contains(Visits.key(c));
	}

	/** v4.20 (Viorel): drops from the learned towns the places not passed through lately (not a favourite, not the town shown). */
	private void expirePlaces() {
		Visits v = new Visits(prefs.getString("visits", ""));
		long day = Visits.today(System.currentTimeMillis());
		Cities.City cur = Cities.City.fromKey(prefs.getString("city", ""));
		List<Cities.City> fav = favList("favs");
		fav.addAll(favList("favsUS"));
		StringBuilder b = new StringBuilder();
		for (String k : prefs.getString("myCities", "").split("\n")) {
			Cities.City c = Cities.City.fromKey(k);
			if (c == null) continue;
			boolean keep = !passing(c) || c.same(cur) || v.stays(c, day);
			if (!keep) for (Cities.City f : fav) keep |= f.same(c);
			if (keep) b.append(b.length() > 0 ? "\n" : "").append(k);
			else {
				v.forget(c);
				Log.i(this, "LOC", c.label() + ": scoasă din listă (nicio trecere în ultimele " + Visits.GONE + " zile)");
			}
		}
		prefs.edit().putString("myCities", b.toString()).putString("visits", v.toString()).apply();
	}

	private java.io.File areaFile(Cities.City c) {
		java.io.File dir = new java.io.File(getFilesDir(), "areas");
		dir.mkdirs();
		return new java.io.File(dir, Warnings.fold(c.country + "_" + c.county + "_" + c.name).replaceAll("[^a-z0-9]+", "_") + ".txt");
	}

	/** The boundary kept for C, or null (none fetched yet, or OpenStreetMap has none). */
	private Area loadArea(Cities.City c) {
		java.io.File f = areaFile(c);
		if (!f.exists()) return null;
		try {
			java.io.FileInputStream in = new java.io.FileInputStream(f);
			String t = readAll(in);
			return Area.load(t);
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * Fetches C's boundary once (TOWN and DISTRICT as OpenStreetMap names them) and keeps it; a town
	 * without one is marked so it is asked again only after a week.
	 */
	private void fetchArea(final Cities.City c, String town, String district, final double lat, final double lon) {
		final java.io.File f = areaFile(c);
		if (f.exists() && (f.length() > 2 || System.currentTimeMillis() - f.lastModified() < 7 * 86400000L)) return;
		final String t = town != null ? town : c.name, d = town != null ? district : null, co = c.county;
		new Thread(new Runnable() {
			public void run() {
				try {
					Thread.sleep(1100); // OpenStreetMap asks for at most one request a second
				} catch (InterruptedException e) {
					return;
				}
				Area a = Locator.boundary(t, d, co, lat, lon);
				try {
					java.io.FileOutputStream out = new java.io.FileOutputStream(f);
					out.write((a != null ? a.save() : "-").getBytes("UTF-8"));
					out.close();
				} catch (Exception e) {
					// kept only as a convenience
				}
			}
		}).start();
	}

	private static double distKm(double la1, double lo1, double la2, double lo2) {
		double dy = (la2 - la1) * 111.2, dx = (lo2 - lo1) * 111.2 * Math.cos(Math.toRadians(la1));
		return Math.sqrt(dx * dx + dy * dy);
	}

	@Override
	protected void onDestroy() {
		Log.i(this, "APP", "închisă" + (isFinishing() ? "" : " de sistem (schimbare de configurație sau memorie)"));
		handler.removeCallbacks(offClose);
		handler.removeCallbacks(offQuit);
		watchScreen(false);
		if (guest != null) guest.release();
		super.onDestroy();
	}

	/**
	 * v5.24 (Viorel): when the phone's screen turns off, every window of the app closes after 3
	 * seconds and the app itself after 10, so the phone's home screen shows when it turns on again.
	 * The times are checked again when the screen comes on (a sleeping phone can hold the timers back).
	 */
	private long screenOffAt;
	private boolean screenWatch;
	private final Runnable offClose = new Runnable() {
		public void run() {
			closeWindows();
		}
	};
	private final Runnable offQuit = new Runnable() {
		public void run() {
			quitAfterScreenOff();
		}
	};
	private final android.content.BroadcastReceiver screen = new android.content.BroadcastReceiver() {
		@Override
		public void onReceive(Context c, Intent i) {
			if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
				screenOffAt = android.os.SystemClock.elapsedRealtime();
				handler.removeCallbacks(offClose);
				handler.removeCallbacks(offQuit);
				handler.postDelayed(offClose, 3000);
				handler.postDelayed(offQuit, 10000);
				Log.i(MainActivity.this, "APP", "ecran stins");
			} else if (Intent.ACTION_SCREEN_ON.equals(i.getAction()) && screenOffAt > 0) {
				long off = android.os.SystemClock.elapsedRealtime() - screenOffAt;
				screenOffAt = 0;
				handler.removeCallbacks(offClose);
				handler.removeCallbacks(offQuit);
				if (off >= 10000) quitAfterScreenOff();
				else if (off >= 3000) closeWindows();
			}
		}
	};

	private void watchScreen(boolean on) {
		if (on == screenWatch) return;
		screenWatch = on;
		try {
			if (on) {
				IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
				f.addAction(Intent.ACTION_SCREEN_ON);
				registerReceiver(screen, f);
			} else unregisterReceiver(screen);
		} catch (Exception e) {
			// already (un)registered
		}
	}

	/** Every open window closes (not a window that must be answered, such as the first start's). */
	private void closeWindows() {
		if (sizer != null && sizer.isOpen()) sizer.hide();
		if (navPanel != null && navPanel.isOpen() && !navActive()) navPanel.hide();
		if (compassPanel != null && compassPanel.isOpen()) compassPanel.hide();
		if (bubble != null && bubble.isOpen()) bubble.hide();
		if (settings != null && settings.isOpen()) settings.hide();
		if (help != null && help.isOpen()) help.hide();
		if (sheet != null && sheet.isOpen() && sheet.isCancelable()) sheet.hide();
		if (s != null && s.quakeOn) closeQuakeInfo();
	}

	/** v2.340: the emergency navigation is running (or paused with its trail kept): the screen and the app stay. */
	private boolean navActive() {
		return NavService.running();
	}

	/** Farm, Towns and Log screens open over the main one (Viorel 30.12: Back must not leave the app). */
	static int subs;

	private void quitAfterScreenOff() {
		screenOffAt = 0;
		closeWindows();
		if (subs > 0) return; // another screen of the app is open: it stays
		if (navActive()) return; // the navigation goes on: the app does not close, the window stays
		if (updater != null && updater.working()) return; // an update being downloaded goes on
		Log.i(this, "APP", "închisă: ecranul a fost stins 10 s");
		finish();
	}

	/**
	 * v5.25 (Viorel): a tap on a widget while the app waits in the background with a window open:
	 * every window closes and the main screen of the widget's place (the town) shows.
	 */
	@Override
	protected void onNewIntent(Intent i) {
		super.onNewIntent(i);
		setIntent(i);
		if (i != null && i.getBooleanExtra(OPEN_UPDATE, false)) {
			Log.i(this, "APP", "deschisă din notificarea de versiune nouă");
			i.removeExtra(OPEN_UPDATE);
			closeWindows();
			updater.check(true);
			return;
		}
		if (i != null && i.getBooleanExtra(OPEN_COPY, false)) {
			Log.i(this, "APP", "deschisă din notificarea de copie de rezervă");
			i.removeExtra(OPEN_COPY);
			closeWindows();
			openCopy();
			return;
		}
		if (i != null && i.getBooleanExtra("nav", false)) {
			Log.i(this, "APP", "deschisă din notificarea NAVIGARE");
			i.removeExtra("nav");
			closeWindows();
			openNav();
			return;
		}
		if (i != null && i.getBooleanExtra(OPEN_QUAKE, false)) {
			Log.i(this, "APP", "deschisă din notificarea de cutremur");
			closeWindows();
			quakeWanted = true;
			openQuakeIfWanted();
			return;
		}
		if (i == null || !i.getBooleanExtra(FROM_WIDGET, false)) return;
		Log.i(this, "APP", "deschisă din widget");
		closeWindows();
		if (sheet != null && sheet.isOpen() && sheet.isCancelable()) sheet.hide();
		if (s != null && pageId != 0) showPage(0);
		if (view != null) view.invalidate();
		widgetGo(i);
	}

	/** v2.240: the widget set to open the compass. */
	private void widgetGo(Intent i) {
		if (i == null || !"compass".equals(i.getStringExtra(WIDGET_GO))) return;
		i.removeExtra(WIDGET_GO);
		Log.i(this, "APP", "widget: deschid busola");
		handler.postDelayed(new Runnable() {
			public void run() {
				if (!isFinishing() && s != null) onCompass();
			}
		}, 600);
	}

	/** v5.23 (Viorel): a bubble open when the screen turns off (or the app leaves) closes; it came back empty. */
	@Override
	protected void onStop() {
		super.onStop();
		if (bubble != null) bubble.hide();
	}

	@Override
	protected void onPause() {
		handler.removeCallbacks(loading);
		if (warnTry != null) {
			handler.removeCallbacks(warnTry);
			warnTry = null;
		}
		super.onPause();
		if (s != null && s.wxPlaying) wxStop(true);
		Log.i(this, "APP", "în fundal" + (isFinishing() ? " (se închide)" : ""));
		onScreen = false;
		// The weather keeps coming in the background (every 15 / 30 / 60 minutes, paused at night with the screen off).
		Refresher.schedule(this);
		// Settings changed in the app (town, °C/°F, language) show on the home-screen widget too.
		Widget.show(this);
		resumed = false;
		listenLight(false);
		listenCompass(false);
		listenMove(false);
		if (compassPanel != null) compassPanel.hide();
		// v2.340 (Viorel): with the navigation on, the window stays as it is (only its GPS rests); it comes back the same
		if (navPanel != null) {
			navPanel.pause(); // open in any state (position, trail, way back, stopped): same screen on return
		}
		handler.removeCallbacks(tick);
		listenNet(false);
		try {
			unregisterReceiver(battery);
		} catch (Exception e) {
			// not registered
		}
	}

	@Override
	public void onWindowFocusChanged(boolean focus) {
		super.onWindowFocusChanged(focus);
		if (focus) hideBars();
	}

	/**
	 * The status bar hidden like on the Kindle; the phone's navigation (the three buttons or the
	 * gesture line) stays visible and the screen is fitted above it, in the page's colour.
	 */
	private void hideBars() {
		if (view == null) return;
		// 0x10 = SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR (Android 8+): dark buttons on the light page.
		// v3.71: on Android 9+ the page is laid out under the hidden status bar (LAYOUT_FULLSCREEN), so
		// the cutout's insets reach cutout(); before, LAYOUT_STABLE alone kept a bar's height free on top
		// and the camera band was never used (A54 log 2026-11-09: no "decupaj cameră" line).
		// v2.286 (Viorel 02.12): from Android 9 the window reaches under the phone's navigation (as it
		// always does from Android 15) and the bar is transparent, without the system's white scrim;
		// the page's colour fills its room and the screen's own padding keeps the content above it.
		int lay = Build.VERSION.SDK_INT >= 28 ? View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION : 0;
		view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | lay | (s.dark ? 0 : 0x10));
		if (Build.VERSION.SDK_INT >= 28) {
			getWindow().setNavigationBarColor(0);
			getWindow().setNavigationBarDividerColor(0);
			if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
		} else getWindow().setNavigationBarColor(ro.meteoalarm.android.core.Theme.page(s.dark));
	}

	// --- Data --------------------------------------------------------------------------

	private static String readAll(InputStream in) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[16384];
		int n;
		while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
		in.close();
		return new String(out.toByteArray(), "UTF-8");
	}

	private String readCache(String name) {
		try {
			return readAll(new FileInputStream(new File(getFilesDir(), name)));
		} catch (Exception e) {
			return null;
		}
	}

	private void writeCache(String name, String text) {
		try {
			FileOutputStream out = new FileOutputStream(new File(getFilesDir(), name));
			out.write(text.getBytes("UTF-8"));
			out.close();
		} catch (Exception e) {
			// the cache is only a convenience
		}
	}

	/** The last download, if it was for the chosen town. */
	private void loadCache() {
		if (!s.city.key().equals(prefs.getString("cacheCity", ""))) return;
		try {
			String f = readCache("forecast.json");
			if (f != null) s.w = Weather.parse(f);
			String u = readCache("uv.json");
			if (s.w != null && u != null) Weather.addExtra(s.w, u);
			s.fetched = prefs.getLong("fetched", 0);
			// Saved by an older version without the wind direction: fetch again right away.
			if (s.w != null && Double.isNaN(s.w.windDir)) s.fetched = 0;
			// Saved before the pressure / visibility boxes: fetch again right away.
			if (s.w != null && Double.isNaN(s.w.pressure)) s.fetched = 0;
			String p = readCache("pollen.json");
			if (p != null) {
				Object[] r = Weather.parsePollen(p);
				s.pollenLvl = (Integer) r[0];
				s.pollenPlant = (String) r[1];
				s.aqi = Weather.parseAqi(p, s.city.us());
			}
			s.warns = Fetcher.warnings(this, s.city);
			s.quakes = Fetcher.quakes(this, s.city); s.quakesFelt = Fetcher.quakesFelt(this, s.city);
			s.farm = Fetcher.farm(this, s.city);
			s.failReason = prefs.getString(Tr.t("failReasonEn", "failReason"), "");
			s.source = prefs.getString("source", "");
		} catch (Exception e) {
			s.w = null;
			Log.e(this, "DATE", "vremea salvată nu a putut fi citită", e);
		}
	}

	private void fetch() {
		if (fetching) return;
		if (pageId < 0) {
			fetchPlace();
			return;
		}
		if (pageId != 0) {
			fetchParcel();
			return;
		}
		fetching = true;
		lastTry = System.currentTimeMillis();
		Log.i(this, "DATE", "descarc vremea pentru " + s.city.label());
		s.busy = true;
		view.invalidate();
		final Cities.City c = s.city;
		final Context ctx = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				// v2.292: the forecast first (screen at once), then the warnings and the earthquakes on this same thread, so the screen never waits for MeteoAlarm.
				final boolean force = Fetcher.forceWarn;
				final Fetcher.Result r = Fetcher.fast(ctx, c);
				handler.post(new Runnable() {
					public void run() {
						r.screenAt = System.currentTimeMillis();
						done(c, r);
					}
				});
				Fetcher.slow(ctx, c, r, force);
				Fetcher.saveSlow(ctx, c, r);
				handler.post(new Runnable() {
					public void run() {
						doneSlow(c, r);
					}
				});
				Fetcher.finish(ctx, c, r);
				if (r.forecast != null) askRegions();
				// Farmer mode (v2.50): the parcels' alerts and the data promised, while the app is open.
				if (Parcels.anything(ctx)) Parcels.background(ctx);
				FarmAlerts.run(ctx);
			}
		}).start();
	}

	private void done(Cities.City c, Fetcher.Result r) {
		fetching = false;
		lastDone = System.currentTimeMillis();
		s.busy = false;
		view.updateEnded(); // v2.190: the text 4 s, then only ⟳
		if (c != s.city) { // the town (or the main screen) changed meanwhile
			if (c == town) {
				Fetcher.saveFast(this, c, r);
				if (r.forecast != null) Widget.show(this);
			}
			fetch();
			return;
		}
		long now = System.currentTimeMillis();
		Fetcher.saveFast(this, c, r);
		if (r.forecast != null) {
			s.w = Weather.parse(r.forecast);
			if (r.uv != null) Weather.addExtra(s.w, r.uv);
			s.fetched = now;
			// v3.90 (Viorel): the weather icons move again after every refresh.
			view.replayIcon();
			s.offline = false;
			s.failReason = "";
			s.source = r.source;
			Widget.show(this);
		} else {
			// Why it did not come: under the line ("no data since …") and in a notice now.
			s.failReason = Fetcher.reason(r.error, s.T.en);
			if (s.w == null) s.error = (Tr.t("The weather did not come: ", "Vremea nu a venit: ")) + s.failReason;
			else if (resumed) note((Tr.t("The weather did not come: ", "Vremea nu a venit: ")) + s.failReason, 3000);
		}
		if (r.pollen != null) {
			try {
				Object[] pr = Weather.parsePollen(r.pollen);
				s.pollenLvl = (Integer) pr[0];
				s.pollenPlant = (String) pr[1];
				s.aqi = Weather.parseAqi(r.pollen, c.us());
			} catch (Exception e) {
				// keep the last pollen
			}
		}
		if (r.farm != null) {
			try {
				s.farm = ro.meteoalarm.android.core.Farm.parse(r.farm);
			} catch (Exception e) {
				// keep the last one
			}
		} else if (s.farmer && r.error == null) {
			// Open-Meteo gave no farmer's data (MET Norway has none): said once, notified when they come.
			Parcels.pendingMain(this);
			if (resumed) note(Tr.t("Farmer's data: Open-Meteo is not answering; they are downloaded when it answers again", "Date fermier: Open-Meteo nu răspunde; se descarcă atunci când răspunde din nou"), 3500);
		}
		view.invalidate();
	}

	/** v2.292: the slow part came (warnings, earthquakes); the forecast is already on the screen. */
	private void doneSlow(Cities.City c, Fetcher.Result r) {
		if (c != s.city) return; // the town changed meanwhile; the files are saved
		if (r.warn != null) s.warns = Fetcher.warnings(this, c);
		warnsNote(r);
		if (r.quake != null || r.infp != null) {
			s.quakes = Fetcher.quakes(this, c);
			s.quakesFelt = Fetcher.quakesFelt(this, c);
		}
		if (r.quake != null || r.infp != null) openQuakeIfWanted();
		if (r.quake != null || r.infp != null) refreshQuakeInfo();
		if (r.warn != null || r.warnFailed) Widget.show(this);
		view.invalidate();
	}

	/** Farmer mode on or off (⚙︎, first item; v2.50). */
	private void toggleFarmer() {
		boolean on = !prefs.getBoolean("farmer", false);
		prefs.edit().putBoolean("farmer", on).apply();
		Log.i(this, "FERMIER", on ? "mod fermier pornit" : "mod normal");
		s.farmer = on;
		s.hours.scroll = 0;
		s.rain.scroll = 0;
		// Back to the town's screen when leaving farmer mode; the dots when coming in (v2.60).
		if (!on && pageId > 0) showPage(0);
		pageState();
		view.invalidate();
		note(on ? Tr.t("Farmer mode: tap an hour or a rain box for details", "Mod Fermier: atinge o oră sau o casetă de ploaie pentru detalii")
				: Tr.t("Normal mode", "Mod Normal"), 2500);
		if (on && s.farm == null) fetchFarm();
		if (on && guest != null) guest.welcome();
	}

	/** Downloads only the farmer's forecast for the town shown. */
	private long lastFarmTry;

	private void fetchFarm() {
		lastFarmTry = System.currentTimeMillis();
		if (pageId != 0) {
			fetch();
			return;
		}
		final Cities.City c = s.city;
		final Context ctx = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				String json = null;
				try {
					json = Weather.get(ro.meteoalarm.android.core.Farm.url(c.lat, c.lon, Fetcher.tz(c), ro.meteoalarm.android.core.Farm.KEEP_DAYS, ro.meteoalarm.android.core.Farm.AHEAD));
					ro.meteoalarm.android.core.Farm.parse(json);
					Fetcher.saveFarm(ctx, c, json);
					Log.i(ctx, "FERMIER", "prognoza pentru fermieri " + c.name + " OK");
				} catch (Exception e) {
					json = null;
					Log.e(ctx, "FERMIER", "prognoza pentru fermieri a eșuat: " + Fetcher.reason(e, false));
				}
				final String got = json;
				handler.post(new Runnable() {
					public void run() {
						if (c != s.city) return;
						if (got != null) s.farm = ro.meteoalarm.android.core.Farm.parse(got);
						else {
							Parcels.pendingMain(MainActivity.this);
							note(Tr.t("Farmer's data: Open-Meteo is not answering; they are downloaded when it answers again", "Date fermier: Open-Meteo nu răspunde; se descarcă atunci când răspunde din nou"), 3500);
						}
						view.invalidate();
					}
				});
			}
		}).start();
	}

	/** Farmer mode: a tap on an hour box (KIND 0) or a rain box (1), at B: its details in a bubble. */
	public void onFarmBox(final int kind, final int k, final float[] b) {
		Log.i(this, "GEST", "fermier: atingere casetă " + (kind == 0 ? "oră" : kind == 1 ? "ploaie" : s.r24At(k) ? "apa în sol" : "parcelă") + " " + k);
		reopen = new Runnable() {
			public void run() {
				onFarmBox(kind, k, s.farmBoxRect(kind, k));
			}
		};
		List<String[]> info = kind == 0 ? (s.mergedShown ? s.hourRainInfo(k) : s.hourInfo(k)) : kind == 1 ? s.rainInfo(k) : kind == 2 ? s.parcelInfo(k) : s.rain24Info();
		if (info.isEmpty()) return;
		boolean missing = kind <= 1 ? s.farm == null || s.farmIndex(k) < 0
				: s.r24At(k) ? Double.isNaN(s.rain24()) : s.farm == null || s.farm.nowIndex(s.now) < 0;
		if (missing) {
			// Told that the data come later: they are fetched and notified (Viorel 2026-11-07).
			if (pageId > 0) Parcels.pending(this, pageId);
			else if (pageId == 0) Parcels.pendingMain(this);
			fetchFarm();
		}
		List<Bubble.Row> rows = Bubble.info(info);
		bubble.panel = true;
		bubble.place = s.place();
		bubble.show(view.px(b), bubbleWidth(0.86f, 280), info.get(0)[1], rows, s.T.en, new Bubble.Pick() {
			public void picked(int i) {
			}
		});
	}

	/** v4.00 (Viorel): a tap on the Compass box: the big compass, the GPS coordinates and the nearest towns. */
	public void onCompass() {
		Log.i(this, "GEST", "atingere casetă busolă");
		double la = s.city != null ? s.city.lat : Double.NaN, lo = s.city != null ? s.city.lon : Double.NaN;
		compassPanel.place = s.place();
		compassPanel.show(cities, la, lo, s.heading, s.dark, s.unitF, s.w);
		panelHelpSync();
	}

	/** v2.320 (Viorel 24.12): the round compass button next to Towns, and Compass's NAVIGARE button: NAVIGARE's window. */
	public void onNav() {
		Log.i(this, "BUTON", "NAVIGARE");
		openNav();
	}

	private void openNav() {
		if (compassPanel != null && compassPanel.isOpen()) compassPanel.hide();
		bubble.hide();
		double la = s.city != null ? s.city.lat : Double.NaN, lo = s.city != null ? s.city.lon : Double.NaN;
		navPanel.showMap(cities, la, lo, s.heading, s.dark, s.unitF, s.city != null ? s.city.name : "");
		panelHelpSync();
	}

	/** v2.354 (Viorel 26.12): the (?) of the compass and of the map, over them; the main screen's hides meanwhile. */
	private HelpButton panelHelp;
	private RobotButton robotMain;

	/** Beside the canvas (?): 8 dp (14 canvas units) to its left, its size, only while the (?) shows and no tutorial runs. */
	private void robotMainPlace() {
		if (robotMain == null) return;
		// the guest robot takes the screen's theme (the bubble is dark on the dark screens)
		if (guest != null && guest.dark() != s.dark && tourRoot instanceof android.widget.FrameLayout) {
			guest.release();
			guest = Companion.guest(this, (android.widget.FrameLayout) tourRoot, s.dark);
		}
		android.graphics.RectF r = view.getVisibility() == View.VISIBLE && !s.helpHidden && s.helpArea[2] > 0 ? view.part(s.helpArea, false, 0) : null;
		if (r == null || !RobotButton.wanted(this) || tour != null && tour.active()) {
			if (robotMain.getVisibility() != View.GONE) robotMain.setVisibility(View.GONE);
			return;
		}
		if (robotMain.dark != s.dark) {
			ViewGroup.LayoutParams lp = robotMain.getLayoutParams();
			int at = tourRoot.indexOfChild(robotMain);
			tourRoot.removeViewAt(at);
			robotMain = new RobotButton(this, s.dark);
			robotMain.centered = true;
			tourRoot.addView(robotMain, at, lp);
		}
		float d = getResources().getDisplayMetrics().density, sc = r.width() / 72f, side = 52 * sc, step = (52 + 14.3f) * sc;
		int[] at = new int[2];
		tourRoot.getLocationInWindow(at);
		int sz = Math.round(Math.max(48 * d, side + 16 * d));
		ViewGroup.LayoutParams lp = robotMain.getLayoutParams();
		if (lp.width != sz || lp.height != sz) {
			lp.width = sz;
			lp.height = sz;
			robotMain.setLayoutParams(lp);
		}
		robotMain.side = side;
		robotMain.setX(r.centerX() - step - at[0] - sz / 2f);
		robotMain.setY(r.centerY() - at[1] - sz / 2f);
		if (robotMain.getVisibility() != View.VISIBLE) robotMain.setVisibility(View.VISIBLE);
		robotMain.invalidate();
	}

	private void panelHelpSync() {
		boolean on = navPanel != null && navPanel.isOpen() || compassPanel != null && compassPanel.isOpen();
		s.helpHidden = on;
		view.invalidate();
		if (panelHelp == null) return;
		if (on && panelHelp.dark != s.dark) { // the theme changed since
			ViewGroup.LayoutParams lp = panelHelp.getLayoutParams();
			int at = tourRoot.indexOfChild(panelHelp);
			tourRoot.removeViewAt(at);
			panelHelp = new HelpButton(this, s.dark);
			panelHelp.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					helpPanel();
				}
			});
			tourRoot.addView(panelHelp, at, lp);
		}
		panelHelpPlace();
		panelHelp.setVisibility(on && (tour == null || !tour.active()) ? View.VISIBLE : View.GONE);
	}

	/**
	 * Over the map: in the corner. Over the compass, whose window leaves the main screen's battery in sight: upright where the
	 * main screen has its own (?), sideways in the corner above the battery.
	 */
	private void panelHelpPlace() {
		float d = getResources().getDisplayMetrics().density, up = 0, left = 0;
		if (!navPanel.isOpen() && compassPanel.isOpen()) {
			android.graphics.RectF r = view.part(s.helpArea, false, 0);
			boolean tall = view.getHeight() > view.getWidth();
			if (r != null && tall) {
				int[] at = new int[2];
				view.getLocationInWindow(at);
				// the button's middle is 28 dp from the right and 20 dp from the bottom of the corner
				up = at[1] + view.getHeight() - r.centerY() - 20 * d;
				left = at[0] + view.getWidth() - r.centerX() - 28 * d;
				compassPanel.low0 = up + 42 * d;
			} else {
				up = 48 * d;
				compassPanel.low0 = 0;
			}
			compassPanel.invalidate();
		}
		panelHelp.setTranslationX(-left);
		panelHelp.setTranslationY(-up);
	}

	/** What the compass' window or the map shown can do, part by part. */
	private void helpPanel() {
		if (tour != null && tour.active()) return;
		final boolean map = navPanel.isOpen();
		Log.i(this, "TUTORIAL", "butonul (?) pe " + (map ? "hartă" : "busolă"));
		if (map) navPanel.helpOpen();
		// after a drawing, so that every part is where it will be ringed
		handler.postDelayed(new Runnable() {
			public void run() {
				final List<Tour.Step> l = map ? navPanel.helpSteps() : compassPanel.helpSteps();
				if (isFinishing() || l.isEmpty() || !(map ? navPanel.isOpen() : compassPanel.isOpen())) {
					if (map) navPanel.helpClosed();
					return;
				}
				tour = new Tour(MainActivity.this, tourRoot, s.dark, l, new Tour.Driver() {
					public void prepare(Tour.Step t, Runnable ready) {
						ready.run();
					}

					public android.graphics.RectF rect(Tour.Step t, float bottom) {
						android.graphics.RectF r = map ? navPanel.helpPart(t.mark) : compassPanel.helpPart(t.mark);
						if (r.isEmpty()) return null;
						int[] at = new int[2];
						(map ? navPanel : compassPanel).getLocationInWindow(at);
						r.offset(at[0], at[1]);
						float pad = -4 * getResources().getDisplayMetrics().density;
						r.inset(pad, pad);
						return r;
					}

					public void ended() {
						if (map) navPanel.helpClosed();
						panelHelpSync();
						hideBars();
					}
				});
				tour.start(0);
				panelHelpSync();
			}
		}, 80);
	}

	/** v4.00 (Viorel): a tap on a box of the bottom row: its value on top, the explanations under it. */
	public void onInfoBox(final int k, final float[] b) {
		Log.i(this, "GEST", "atingere casetă " + s.infoId(k));
		reopen = new Runnable() {
			public void run() {
				onInfoBox(k, s.infoRect(k));
			}
		};
		infoBubble(s.boxInfo(k), b);
	}

	/** v4.00: a tap on an hour box (KIND 0) or a day box (1) outside the farmer mode. */
	public void onBox(final int kind, final int k, final float[] b) {
		Log.i(this, "GEST", "atingere casetă " + (kind == 0 ? "oră" : "zi") + " " + k);
		reopen = new Runnable() {
			public void run() {
				onBox(kind, k, s.boxRect(kind, k));
			}
		};
		infoBubble(kind == 0 ? s.townHourInfo(k) : s.dayInfo(k), b);
	}

	private void infoBubble(List<String[]> info, float[] b) {
		if (info.isEmpty()) return;
		bubble.panel = true;
		bubble.place = s.place();
		bubble.show(view.px(b), bubbleWidth(0.86f, 280), info.get(0)[1], Bubble.info(info), s.T.en, new Bubble.Pick() {
			public void picked(int i) {
			}
		});
	}

	/** v3.90 (Viorel): a tap on the precipitation chart: what it shows, in a bubble. */
	public void onPrecip(final float[] b, final int part) {
		Log.i(this, "GEST", "atingere grafic precipitații" + (part >= 0 ? ", caseta " + (part + 1) : ""));
		reopen = new Runnable() {
			public void run() {
				onPrecip(b.clone(), part);
			}
		};
		List<String[]> info = new ArrayList<String[]>();
		// v3.91 (Viorel): a box of 4 hours is "Precipitation (from–to)"; first each hour's chance and amount, then the help.
		info.add(new String[] { "", part >= 0 ? s.T.precipUp + " (" + s.partRange(part) + ")" : s.T.precipUp + " · " + s.T.next12 });
		if (s.w != null) info.add(s.partTable(part));
		// v2.240 (Nimbus idea 12.2): the best two hours to be outside, for everyone.
		String best = s.w == null ? null : ro.meteoalarm.android.core.Outdoor.bestText(s.w, ro.meteoalarm.android.core.Outdoor.best(s.w), s.clk12, s.unitF);
		info.add(new String[] { "h", Tr.t("Best hours outside", "Cele mai bune ore afară") });
		info.add(new String[] { "t", best != null ? best + " · " + Tr.t("the least rain and wind, the mildest temperature in daylight (next 16 hours).", "cea mai puțină ploaie și vânt, temperatura cea mai plăcută, pe lumină (următoarele 16 ore).")
				: Tr.t("No good daylight window in the next 16 hours.", "Nicio fereastră bună pe lumină în următoarele 16 ore.") });
		info.add(new String[] { "h", Tr.t("What the chart shows", "Ce arată graficul") });
		info.add(new String[] { "t", Tr.t("One bar for each of the next 12 hours; its height is the chance of rain or snow in that hour (0–100%).",
				"O bară pentru fiecare din următoarele 12 ore; înălțimea ei e probabilitatea de ploaie sau ninsoare în acea oră (0–100%).") });
		info.add(new String[] { "t", Tr.t("Bars in the theme's colour: rain expected (a chance of 50% or more, or at least 0.1 mm); a lighter shade: snow. A low line: dry.",
				"Barele în culoarea temei: ploaie așteptată (probabilitate de 50% sau mai mult, ori cel puțin 0,1 mm); o nuanță mai deschisă: ninsoare. O linie joasă: fără precipitații.") });
		info.add(new String[] { "t", Tr.t("The dotted line marks 50%; “now” shows the current time. On top: when it rains (from–to) and the highest chance.",
				"Linia punctată arată 50%; „acum” arată ora curentă. Sus: când plouă (de la–până la) și probabilitatea cea mai mare.") });
		info.add(new String[] { "s", ro.meteoalarm.android.core.Screen.srcOM() });
		bubble.panel = true;
		bubble.place = s.place();
		bubble.show(view.px(b), bubbleWidth(0.86f, 280), info.get(0)[1], Bubble.info(info), s.T.en, new Bubble.Pick() {
			public void picked(int i) {
			}
		});
	}

	// --- Taps --------------------------------------------------------------------------

	private AlertDialog.Builder dialog() {
		return new AlertDialog.Builder(this, s.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert
				: android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
	}

	private void show(AlertDialog.Builder b) {
		AlertDialog d = b.create();
		d.setOnDismissListener(new DialogInterface.OnDismissListener() {
			public void onDismiss(DialogInterface di) {
				hideBars();
			}
		});
		Dlg.show(d);
	}

	public void onQuakeBtn() {
		Log.i(this, "CUTREMUR", "butonul Cutremur de pe ecranul principal");
		quakesPage(false);
	}

	public void onRefresh() {
		view.replayIcon();
		long since = System.currentTimeMillis() - lastDone;
		// Pulled again and again (A70 log, 4 times in 3 s): one download at a time, and none again
		// within 10 seconds of the last one; the notice says why.
		if (fetching) {
			Log.i(this, "GEST", "reîmprospătare cerută, dar descărcarea e deja în curs");
			note(Tr.t("Already updating…", "Se actualizează deja…"));
			return;
		}
		if (since < REPULL_MS) {
			Log.i(this, "GEST", "reîmprospătare cerută la " + since / 1000 + " s după ultima, nu descarc iar");
			note(s.failReason.length() == 0 ? (Tr.t("The weather has just been updated", "Vremea tocmai a fost actualizată"))
					: (Tr.t("Just tried; try again in a few seconds", "Tocmai am încercat; mai încearcă peste câteva secunde")));
			return;
		}
		Log.i(this, "GEST", "reîmprospătare cerută");
		note(Tr.t("Updating the weather…", "Actualizez vremea…"));
		Fetcher.forceWarn = true; // v2.292: a pull-down asks the warnings again at once
		fetch();
	}

	/**
	 * ⚙︎ › Trimite aplicația (Viorel 2026-11-04): the download link of the app in a WhatsApp
	 * message, so someone else can install it; without WhatsApp, the phone's share window.
	 * v2.344 (Viorel 25.12): a short text that asks for help with testing, and a picture of the app.
	 */
	private void shareApp() {
		String repo = "https://github.com/" + ro.meteoalarm.android.core.Release.REPO;
		String ver = updater.installed();
		String msg = Tr.t("Meteo Alarm: more than the weather.", "Meteo Alarm: mai mult decât vremea.")
				+ "\n" + Tr.t("Warnings, earthquakes, a crop diary and emergency navigation without internet. Free, no ads.",
						"Avertizări, cutremure, jurnal pentru culturi și navigare de avarie fără internet. Gratuit, fără reclame.")
				+ "\n" + Tr.t("Help us test it: install it and, now and then, send us the log or ideas for new features.",
						"Ajută-ne s-o testăm: instaleaz-o și trimite-ne din când în când jurnalul sau idei de funcții noi.")
				+ "\n\n" + Tr.t("Download the app (Android):", "Descarcă aplicația (Android):") + "\n" + repo + "/releases/download/v" + updater.installedCode() + "." + ver + "/MeteoAlarmAndroid-v" + ver + ".apk"
				+ "\n" + Tr.t("If your phone warns you, choose “Install anyway”.", "Dacă telefonul te avertizează, alege «Instalează oricum».");
		Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg);
		try {
			sharePicture(send);
		} catch (Exception e) {
			Log.e(this, "MENIU", "poza de partajare", e); // the text goes alone
		}
		for (String pkg : new String[] { "com.whatsapp", "com.whatsapp.w4b" }) {
			try {
				startActivity(new Intent(send).setPackage(pkg));
				Log.i(this, "MENIU", "link de descărcare trimis prin " + pkg);
				return;
			} catch (android.content.ActivityNotFoundException e) {
				// not installed: the next one
			}
		}
		Log.i(this, "MENIU", "WhatsApp lipsește: fereastra de partajare a telefonului");
		try {
			startActivity(Intent.createChooser(send, Tr.t("Send the app", "Trimite aplicația")));
		} catch (Exception e) {
			Log.e(this, "MENIU", "partajare", e);
		}
	}

	/** v2.344: adds the app's picture (assets/share_ro.jpg, share_en.jpg for the other languages) to SEND. */
	private void sharePicture(Intent send) throws java.io.IOException {
		java.io.File f = ApkProvider.pictureFile(this);
		f.getParentFile().mkdirs();
		java.io.InputStream in = getAssets().open(Tr.lang().equals("ro") ? "share_ro.jpg" : "share_en.jpg");
		try {
			java.io.OutputStream out = new java.io.FileOutputStream(f);
			try {
				byte[] buf = new byte[16384];
				for (int n; (n = in.read(buf)) > 0;) out.write(buf, 0, n);
			} finally {
				out.close();
			}
		} finally {
			in.close();
		}
		android.net.Uri u = ApkProvider.pictureUri();
		send.setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
		send.setClipData(android.content.ClipData.newRawUri(f.getName(), u));
	}

	/** A menu / help icon (Screen.menuIcon) as a bitmap. */
	/** v2.001: the small icons of the Parcels page's buttons, for Help (drawn like on the page). */
	private android.graphics.Bitmap glyph(String k) {
		float d = getResources().getDisplayMetrics().density;
		int px = Math.round(40 * d);
		android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
		android.graphics.Canvas c = new android.graphics.Canvas(b);
		c.scale(px / 64f, px / 64f);
		android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
		int ink = ro.meteoalarm.android.core.Theme.ink(s.dark);
		p.setColor(ink);
		p.setStyle(android.graphics.Paint.Style.STROKE);
		p.setStrokeWidth(4.5f);
		p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
		p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
		android.graphics.Path q = new android.graphics.Path();
		switch (k) {
		case "plus":
			c.drawLine(32, 14, 32, 50, p);
			c.drawLine(14, 32, 50, 32, p);
			break;
		case "pin":
			p.setStyle(android.graphics.Paint.Style.FILL);
			p.setColor(0xFFD97757);
			q.moveTo(32, 56);
			q.lineTo(21, 30);
			q.lineTo(43, 30);
			q.close();
			c.drawPath(q, p);
			c.drawCircle(32, 24, 14, p);
			p.setColor(0xFFFFFFFF);
			c.drawCircle(32, 24, 6, p);
			break;
		case "point":
		case "circle":
			p.setColor(0xFFE0A800);
			if (k.equals("circle")) c.drawCircle(32, 32, 20, p);
			else {
				q.moveTo(12, 20);
				q.lineTo(50, 14);
				q.lineTo(54, 48);
				q.lineTo(16, 52);
				q.close();
				c.drawPath(q, p);
			}
			float[][] pts = k.equals("circle") ? new float[][] { { 32, 12 }, { 51, 26 }, { 44, 48 }, { 20, 48 }, { 13, 26 } } : new float[][] { { 12, 20 }, { 50, 14 }, { 54, 48 }, { 16, 52 } };
			for (float[] t : pts) {
				p.setStyle(android.graphics.Paint.Style.FILL);
				p.setColor(0xFFFFFFFF);
				c.drawCircle(t[0], t[1], 6, p);
				p.setStyle(android.graphics.Paint.Style.STROKE);
				p.setStrokeWidth(3);
				p.setColor(0xFFE0A800);
				c.drawCircle(t[0], t[1], 6, p);
			}
			break;
		case "save":
			p.setColor(ro.meteoalarm.android.core.Theme.accent(s.dark));
			q.moveTo(14, 14);
			q.lineTo(42, 14);
			q.lineTo(50, 22);
			q.lineTo(50, 50);
			q.lineTo(14, 50);
			q.close();
			c.drawPath(q, p);
			c.drawRect(22, 14, 40, 25, p);
			p.setStyle(android.graphics.Paint.Style.FILL);
			c.drawRoundRect(new android.graphics.RectF(20, 34, 44, 49), 2, 2, p);
			break;
		case "pencil":
			p.setStyle(android.graphics.Paint.Style.FILL);
			q.moveTo(14, 50);
			q.lineTo(18, 38);
			q.lineTo(42, 14);
			q.lineTo(50, 22);
			q.lineTo(26, 46);
			q.close();
			c.drawPath(q, p);
			break;
		case "bars":
			p.setStyle(android.graphics.Paint.Style.FILL);
			c.drawRect(17, 34, 24, 46, p);
			c.drawRect(28.5f, 22, 35.5f, 46, p);
			c.drawRect(40, 28, 47, 46, p);
			p.setStyle(android.graphics.Paint.Style.STROKE);
			c.drawLine(13, 50, 51, 50, p);
			break;
		case "bin":
			c.drawLine(16, 20, 48, 20, p);
			c.drawLine(26, 20, 28, 13, p);
			c.drawLine(28, 13, 36, 13, p);
			c.drawLine(36, 13, 38, 20, p);
			q.moveTo(20, 24);
			q.lineTo(23, 52);
			q.lineTo(41, 52);
			q.lineTo(44, 24);
			c.drawPath(q, p);
			c.drawLine(28, 30, 29, 46, p);
			c.drawLine(36, 30, 35, 46, p);
			break;
		}
		return b;
	}

	/** v3.023.03: a Help icon that is the same line drawing as the function has in the app (LineIcon / UiKit). */
	private android.graphics.Bitmap line(String name) {
		float d = getResources().getDisplayMetrics().density;
		int px = Math.round(40 * d);
		android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
		UiKit.icon(new android.graphics.Canvas(b), name, px / 2f, px / 2f, px, ro.meteoalarm.android.core.Theme.ink(s.dark));
		return b;
	}

	/** v3.032.03 (Viorel 31.12): the robot's face, as on its button, for the guide's line in Help. */
	private android.graphics.Bitmap face() {
		android.graphics.Bitmap f = Companion.face(this);
		if (f == null) return line("book");
		int px = Math.round(40 * getResources().getDisplayMetrics().density);
		android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
		float k = Math.min(px / (float) f.getWidth(), px / (float) f.getHeight()), w = f.getWidth() * k, h = f.getHeight() * k;
		android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG | android.graphics.Paint.ANTI_ALIAS_FLAG);
		new android.graphics.Canvas(b).drawBitmap(f, null, new android.graphics.RectF((px - w) / 2, (px - h) / 2, (px + w) / 2, (px + h) / 2), p);
		return b;
	}

	private android.graphics.Bitmap mini(String which) {
		int px = Math.round(40 * getResources().getDisplayMetrics().density);
		android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
		android.graphics.Canvas c = new android.graphics.Canvas(b);
		c.scale(px / 64f, px / 64f);
		AndroidGfx g = new AndroidGfx(getAssets());
		g.c = c;
		s.menuIcon(g, which);
		return b;
	}

	private int bubbleWidth(float frac, int minDp) {
		float d = getResources().getDisplayMetrics().density;
		// From the screen's short side, so the bubble keeps its portrait shape in landscape.
		int shortSide = Math.min(view.getWidth(), view.getHeight());
		return (int) Math.max(minDp * d, shortSide * frac);
	}

	/** Opens the bubble that is open now again (after the phone turns). */
	private Runnable reopen;

	/**
	 * v5.02 (Viorel): on a phone the Settings open in portrait (in landscape they do not fit): ⚙︎ in
	 * landscape turns the screen first, then opens them. The screen stays in portrait while they or a
	 * window opened from them is open, and follows the phone again when all are closed.
	 * Returns false when the menu opens later (after the turn).
	 */
	private boolean menuLock, menuAfterTurn;

	private boolean lockPortrait() {
		if (TextSize.tablet(this)) return true;
		boolean land = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
		setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
		if (!menuLock) {
			menuLock = true;
			handler.postDelayed(unlockCheck, 800);
		}
		if (land) {
			menuAfterTurn = true;
			handler.postDelayed(new Runnable() {
				public void run() {
					// The screen did not turn (in time): open them anyway.
					if (menuAfterTurn) {
						menuAfterTurn = false;
						onMenu();
					}
				}
			}, 1500);
			return false;
		}
		return true;
	}

	/** Lets the screen turn again once the Settings and the windows over them are closed. */
	private final Runnable unlockCheck = new Runnable() {
		public void run() {
			if (!menuLock) return;
			if (menuAfterTurn || settings.isOpen() || bubble.isOpen() || help.isOpen() || sheet.isOpen()) {
				handler.postDelayed(this, 500);
				return;
			}
			menuLock = false;
			setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER);
		}
	};


	/**
	 * v5.00 (Viorel, mockups machete-meniu-setari): ⚙︎ opens the Settings window: the settings by
	 * section, in cards, and the fixed bar SISTEM & SUPORT under them. Refresh left the menu (pull
	 * the screen down, or tap the "updated" pill). Changes show at once in the open window.
	 */
	/** The grey line of the "Trial parcels" row. */
	private String guideSub(boolean on) {
		return on ? Tr.t("On · the robot asks what you want to do", "Pornit · robotul te întreabă ce vrei să faci")
				: Tr.t("Off · switch it on to have the guide back", "Oprit · pornește-l ca să revină ghidul");
	}

	private String probeSub(boolean on) {
		return on ? Tr.t("On · 3 parcels named PROBĂ, 3 seasons of history", "Pornit · 3 parcele PROBĂ, istoric pe 3 sezoane")
				: Tr.t("Off · adds 3 parcels with a history of several years", "Oprit · adaugă 3 parcele cu istoric pe mai mulți ani");
	}

	public void onMenu() {
		// v2.190 (Viorel): no more turning to portrait: in landscape the settings open on two columns.
		if (!settings.isOpen()) Log.i(this, "BUTON", "meniu ⚙︎ (setări)");
		reopen = new Runnable() {
			public void run() {
				onMenu();
			}
		};
		final SettingsPanel p = settings;
		float zk = (TextSize.tablet(this) ? 1.11f : 1f) * TextSize.get(this);
		p.columns(getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE, prefs.getBoolean("menuTwo", true));
		p.setOnColumns(new SettingsPanel.Columns() {
			public void set(boolean two) {
				prefs.edit().putBoolean("menuTwo", two).apply();
				Log.i(MainActivity.this, "MENIU", two ? "două coloane" : "o coloană");
				onMenu();
			}
		});
		p.begin(s.dark, Tr.t("App settings", "Setări aplicație").toUpperCase(), Tr.t("Make it yours", "Personalizează-ți experiența"), zk);
		// v2.360 (Viorel 26.12): first the backup copy (it matters most), under it a new version (no hurry).
		final long now = System.currentTimeMillis();
		if (ParcelCopy.remind(this, now)) {
			boolean late = ParcelCopy.late(this, now);
			p.box(late ? Tr.t("Backup late", "Copie întârziată") : Tr.t("Back up your parcels", "Fă copia de rezervă a parcelelor"),
					late ? Tr.t("Data not saved. Tap to export", "Datele nu sunt salvate. Atinge") : Tr.t("Tap to export", "Atinge pentru export"), late ? "alert" : "transfer", late ? SettingsPanel.LATE : SettingsPanel.DUE,
					late ? SettingsPanel.ON_LATE : SettingsPanel.ON_DUE, new Runnable() {
						public void run() {
							settings.hide();
							openCopy();
						}
					});
		}
		// v2.152 (Viorel): a new version found: a short box; a tap starts the download.
		final String upd = updater.pending();
		if (upd != null) p.box(Tr.t("Update available: ", "Actualizare disponibilă: ") + "v" + ro.meteoalarm.android.core.Release.display(upd), Tr.t("Tap to download", "Atinge pentru descărcare"),
				"download", SettingsPanel.INFO, SettingsPanel.ON_INFO, new Runnable() {
					public void run() {
						settings.hide();
						updater.downloadPending();
					}
				});
		// Location & favourites.
		final boolean eu = Region.showEU(this), us = Region.showUS(this);
		if (us) seedUSFavs();
		// v2.200 (Viorel): "Towns", with farmer mode "Towns & Parcels" (the parcels in the same card).
		final boolean farmer = prefs.getBoolean("farmer", false);
		// v2.281 (Viorel 01.12): the section is called "Locații".
		p.section(farmer ? Tr.t("Towns & Parcels", "Locații & Parcele") : Tr.t("Towns", "Locații"), false); p.markSection("st_towns");
		final Runnable towns = new Runnable() {
			public void run() {
				onCity(s.btnMenu);
			}
		};
		// v2.211 (Viorel): "Towns" is a menu row (as Earthquakes), above the starred towns.
		p.subLink("houses", Tr.t("Towns", "Localități"), Tr.t("Search, add and delete towns", "Caută, adaugă și șterge localități"), towns);
		// v2.333 (Viorel 25.12): the lists of localities of the countries, checked and kept on the phone
		p.subLink("townlist", Tr.t("Town lists", "Liste de localități"), Tr.t("Check, add and delete the lists of countries", "Verifică, adaugă și șterge listele țărilor"), new Runnable() {
			public void run() {
				settings.hide();
				new ListsPanel(MainActivity.this, s.dark, android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Regular.ttf"),
						android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Bold.ttf"), view.screen).show();
			}
		});
		if (eu) {
			favStars(p, "favs", towns);
		}
		if (us) {
			List<Cities.City> fu = favList("favsUS");
			if (eu) {
				p.line();
				p.favHead(Tr.t("Favourites USA", "Favorite SUA"), null, null);
				List<String> names = new ArrayList<String>();
				List<Runnable> taps = new ArrayList<Runnable>();
				for (final Cities.City c : fu) {
					names.add(c.label());
					taps.add(new Runnable() {
						public void run() {
							Log.i(MainActivity.this, "LOC", "aleasă din favorite SUA (setări): " + c.label());
							choose(c);
							onMenu();
						}
					});
				}
				p.chips(names, taps);
			} else {
				favStars(p, "favsUS", towns);
			}
		}
		// v2.200 (Viorel): "Choose the county" moved into the Towns screen (search within a county).
		if (farmer) p.subLink("parcel", Tr.t("Parcels", "Parcele"), Tr.t("Your land plots, map, statistics", "Parcelele tale, hartă, statistici"), new Runnable() {
			public void run() {
				settings.hide();
				openParcels();
			}
		});
		// v2.280 (Viorel 01.12): no Advanced functions card: Farmer is in System & support, the
		// Earthquakes page in Alerts & behaviour (first, only while the notifications are on).
		// Alerts & behaviour.
		p.section(Tr.t("Alerts & behaviour", "Alerte & Comportament"), false); p.markSection("st_alerts");
		// v2.200 (Viorel): the rows in a fixed order (see below).
		final List<Object[]> al = new ArrayList<Object[]>();
		al.add(new Object[] { Tr.t("Auto location", "Localizare auto"), new Runnable() {
			public void run() {
				final SettingsPanel.Handle[] h = new SettingsPanel.Handle[1];
				h[0] = p.toggle("locate", Tr.t("Auto location", "Localizare auto"), Tr.t("Follows your position by GPS", "Actualizează poziția prin GPS"), autoLoc(), new Runnable() {
					public void run() {
						Log.i(MainActivity.this, "BUTON", "localizare auto (setări)");
						switchLocate();
						h[0].set(autoLoc(), null); // v3.030.05: in place, the window is not built again
					}
				});
			}
		} });
		if (Notifier.on(this)) al.add(new Object[] { Tr.t("Earthquakes", "Cutremure"), new Runnable() {
			public void run() {
				p.subLink("quake", Tr.t("Earthquakes", "Cutremure"), Tr.t("Time, place, magnitude, distance", "Ora, locul, magnitudinea, distanța"), new Runnable() {
					public void run() {
						settings.hide();
						quakesPage();
					}
				});
			}
		} });
		al.add(new Object[] { Tr.t("Widgets", "Widget-uri"), new Runnable() {
			public void run() {
				p.subLink("widget", Tr.t("Widgets", "Widget-uri"), Tr.t("Town, background, colours", "Localitate, fundal, culori"), new Runnable() {
					public void run() {
						settings.hide();
						startActivity(new Intent(MainActivity.this, WidgetConfig.class));
					}
				});
			}
		} });
		if (us) al.add(new Object[] { Tr.t("Tornadoes", "Tornade"), new Runnable() {
			public void run() {
				final SettingsPanel.Handle[] h = new SettingsPanel.Handle[1];
				h[0] = p.toggle("tornado", Tr.t("Tornadoes", "Tornade"), Tr.t("Notifications for your place", "Notificări pentru locul tău"), Notifier.tornadoes(MainActivity.this), new Runnable() {
					public void run() {
						boolean on = !Notifier.tornadoes(MainActivity.this);
						prefs.edit().putBoolean("tornadoNotify", on).apply();
						Log.i(MainActivity.this, "MENIU", "notificări tornade: " + (on ? "PORNITE" : "OPRITE"));
						note(on ? Tr.t("Tornado warnings for your town", "Avertizări de tornadă pentru localitatea ta") : Tr.t("No tornado notices", "Fără notificări de tornadă"), 2200);
						h[0].set(on, null); // v3.030.05: in place
					}
				});
				p.subLink("alert", Tr.t("Alerts and reports nearby", "Alerte și raportări din jur"), Tr.t("What to do in a tornado", "Ce faci la tornadă"), new Runnable() {
					public void run() {
						settings.hide();
						tornadoPage();
					}
				});
			}
		} });
		al.add(new Object[] { Tr.t("Notifications", "Notificări"), new Runnable() {
			public void run() {
				p.toggle("bell", Tr.t("Notifications", "Notificări"), Tr.t("Rain, snow, warnings, earthquakes, updates", "Ploaie, ninsoare, avertizări, cutremure, actualizări"), Notifier.on(MainActivity.this), new Runnable() {
					public void run() {
						toggleNotify();
						onMenu();
					}
				});
			}
		} });
		// v2.358 (farmer plan, phase 7): the two parcel alerts, shown in farmer mode, off until turned on.
		if (farmer) al.add(new Object[] { "farmAlerts", new Runnable() {
			public void run() {
				farmAlertRow(p, FarmAlerts.DISEASE, "disease", Tr.t("Disease risk alert", "Alertă risc de boală"), Tr.t("Parcels, from 60% risk, once a day", "Parcele, de la 60% risc, o dată pe zi"));
				farmAlertRow(p, FarmAlerts.PHI, "hourglass", Tr.t("Pre-harvest interval alert", "Alertă timp de pauză"), Tr.t("Parcels, the day it ends and the day before", "Parcele, în ziua în care expiră și cu o zi înainte"));
			}
		} });
		// v2.250 (Viorel 30.11): an update option: the app installs the checked new version itself.
		al.add(new Object[] { Tr.t("Update mode", "Mod actualizare"), new Runnable() {
			public void run() {
				// v2.260 (Viorel 30.11): "Update mode" with a hidden list: From Downloads (the usual APK,
				// no warning) or From the app (the variant with the install permission; Play Protect warns).
				final boolean dir = Updater.direct(MainActivity.this);
				final String[] modes = { Tr.t("From the browser", "Din browser"), Tr.t("From the app", "Din aplicație") };
				// v3.030.05 (Viorel 30.12): the list opens and closes IN PLACE (shown and hidden), the window is not built again
				final SettingsPanel.Handle[] uh = new SettingsPanel.Handle[1];
				final android.widget.LinearLayout[] ug = new android.widget.LinearLayout[1];
				uh[0] = p.subLink("download", Tr.t("Update mode", "Mod actualizare"), modes[dir ? 1 : 0] + (updMore ? "  ▴" : "  ▾"), new Runnable() {
					public void run() {
						updMore = !updMore;
						ug[0].setVisibility(updMore ? View.VISIBLE : View.GONE);
						uh[0].set(false, modes[Updater.direct(MainActivity.this) ? 1 : 0] + (updMore ? "  ▴" : "  ▾"));
					}
				});
				ug[0] = p.choiceButtons(modes, dir ? 1 : 0, new SettingsPanel.Choice() {
					public void chose(int k) {
						updMore = false;
						ug[0].setVisibility(View.GONE);
						if ((k == 1) == Updater.direct(MainActivity.this)) {
							uh[0].set(false, modes[k] + "  ▾");
							return;
						}
						if (k == 0) {
							prefs.edit().putBoolean("updVariant", false).apply();
							Log.i(MainActivity.this, "MENIU", "mod actualizare: din browser");
							p.markChoice(ug[0], 0);
							uh[0].set(false, modes[0] + "  ▾");
							if (Updater.declared(MainActivity.this)) note(Tr.t("From the next update: the usual version, without the warning", "De la următoarea actualizare: versiunea obișnuită, fără avertizare"), 3500);
							return;
						}
						uh[0].set(false, modes[Updater.direct(MainActivity.this) ? 1 : 0] + "  ▾");
						sheet.show(Tr.t("Update from the app", "Actualizare din aplicație"),
								Tr.t("To install by itself, the app needs the permission to install apps. Google Play Protect reports any app with this permission, outside Google Play, as harmful: at the next update it shows \"Harmful app blocked\". It is the same app, signed by the same author: tap Install anyway. From then on, the updates install from the app. You can turn the option off at any time.",
										"Ca să instaleze singură, aplicația are nevoie de permisiunea de a instala aplicații. Google Play Protect raportează ca dăunătoare orice aplicație cu această permisiune, din afara Google Play: la următoarea actualizare arată „S-a blocat aplicația dăunătoare”. E aceeași aplicație, semnată de același autor: apasă Instalează oricum. De atunci, actualizările se instalează din aplicație. Poți opri opțiunea oricând."),
								Tr.t("Turn on", "Pornește"), new Runnable() {
									public void run() {
										prefs.edit().putBoolean("updVariant", true).apply();
										Log.i(MainActivity.this, "MENIU", "mod actualizare: din aplicație (după avertizarea Play Protect)");
										p.markChoice(ug[0], 1);
										uh[0].set(false, modes[1] + "  ▾");
									}
								}, Tr.t("Cancel", "Anulează"));
						sheet.about(MainActivity.this, s.dark, Tr.t("Update mode", "Mod actualizare"), SheetHelp.update(), WinTours.updateMode());
					}
				});
				ug[0].setVisibility(updMore ? View.VISIBLE : View.GONE);
			}
		} });
		al.add(new Object[] { Tr.t("Night clock", "Ceas noapte"), new Runnable() {
			public void run() {
				final SettingsPanel.Handle[] h = new SettingsPanel.Handle[1];
				h[0] = p.toggle("night", Tr.t("Night clock", "Ceas noapte"), Tr.t("Clock while charging", "Afișare ceas la încărcare"), prefs.getBoolean("nightClock", true), new Runnable() {
					public void run() {
						boolean on = !prefs.getBoolean("nightClock", true);
						prefs.edit().putBoolean("nightClock", on).apply();
						Log.i(MainActivity.this, "MENIU", "ceas noapte " + on);
						applySettings();
						h[0].set(on, null);
					}
				});
			}
		} });
		al.add(new Object[] { Tr.t("Screen on", "Ecran aprins"), new Runnable() {
			public void run() {
				final SettingsPanel.Handle[] h = new SettingsPanel.Handle[1];
				h[0] = p.toggle("screen", Tr.t("Screen on", "Ecran aprins"), Tr.t("The screen does not go off", "Ecranul nu se stinge"), prefs.getBoolean("keepOn", true), new Runnable() {
					public void run() {
						boolean on = !prefs.getBoolean("keepOn", true);
						prefs.edit().putBoolean("keepOn", on).apply();
						Log.i(MainActivity.this, "MENIU", "ecran aprins " + on);
						applySettings();
						h[0].set(on, null);
					}
				});
			}
		} });
		// v2.200 (Viorel): a fixed order: Earthquake (Tornadoes), Auto location, Notifications, Tour, Night clock, Screen on.
		al.add(new Object[] { "tour", new Runnable() {
			public void run() {
				// v2.354 (Viorel 26.12): three tutorials under the row; the Farmer one works with Farmer mode off too (it shows how to turn it on)
				final String[] names = { Tr.t("Weather", "Meteo"), Tr.t("Farmer mode", "Mod Fermier"), Tr.t("Navigation", "Navigare") };
				final SettingsPanel.Handle[] th = new SettingsPanel.Handle[1];
				final android.widget.LinearLayout[] tg = new android.widget.LinearLayout[1];
				final String tsub = names[0] + " · " + names[1] + " · " + names[2];
				th[0] = p.link("tour", Tr.t("Tutorial", "Tutorial"), tsub + (tutMore ? "  ▴" : "  ▾"), "", new Runnable() {
					public void run() {
						tutMore = !tutMore;
						tg[0].setVisibility(tutMore ? View.VISIBLE : View.GONE);
						th[0].set(false, tsub + (tutMore ? "  ▴" : "  ▾"));
					}
				});
				tg[0] = p.choiceButtons(names, -1, new SettingsPanel.Choice() {
					public void chose(int k) {
						tutMore = false;
						tg[0].setVisibility(View.GONE);
						th[0].set(false, tsub + "  ▾");
						Log.i(MainActivity.this, "MENIU", "tutorial: " + names[k]);
						if (k == 1) {
							startActivityForResult(new Intent(MainActivity.this, FarmActivity.class).putExtra("dark", s.dark).putExtra("tour", true), REQ_PARCELS);
							return;
						}
						settings.hide();
						startDemo(k == 0 ? "weather" : "navigation");
					}
				});
				tg[0].setVisibility(tutMore ? View.VISIBLE : View.GONE);
			}
		} });
		final List<String> order = java.util.Arrays.asList(Tr.t("Earthquakes", "Cutremure"), Tr.t("Tornadoes", "Tornade"), Tr.t("Auto location", "Localizare auto"), Tr.t("Notifications", "Notificări"), Tr.t("Widgets", "Widget-uri"), "farmAlerts", "tour",
				Tr.t("Night clock", "Ceas noapte"), Tr.t("Screen on", "Ecran aprins"), Tr.t("Update mode", "Mod actualizare"));
		java.util.Collections.sort(al, new java.util.Comparator<Object[]>() {
			public int compare(Object[] x, Object[] y) {
				return order.indexOf(x[0]) - order.indexOf(y[0]);
			}
		});
		for (Object[] r : al) ((Runnable) r[1]).run();
		// Preferences & display (v2.190, Viorel: after the alerts; in landscape the right column).
		p.nextColumn();
		p.section(Tr.t("Preferences & display", "Preferințe & Afișaj"), false); p.markSection("st_prefs");
		final SettingsPanel.Handle[] hu = new SettingsPanel.Handle[1];
		hu[0] = p.segmented("thermo", Tr.t("Temperature", "Temperatură"), new String[] { "°C", "°F" }, s.unitF ? 1 : 0, new SettingsPanel.Choice() {
			public void chose(int k) {
				if ((k == 1) != s.unitF) toggleUnits();
				hu[0].select(s.unitF ? 1 : 0); // v3.030.05: in place
			}
		});
		final SettingsPanel.Handle[] hc = new SettingsPanel.Handle[1];
		hc[0] = p.segmented("clock", Tr.t("Clock", "Ceas"), new String[] { "12 h", "24 h" }, s.clk12 ? 0 : 1, new SettingsPanel.Choice() {
			public void chose(int k) {
				if ((k == 0) != s.clk12) {
					Region.setClk12(MainActivity.this, s.city, k == 0);
					Log.i(MainActivity.this, "MENIU", "ceas " + (k == 0 ? "12" : "24") + " ore");
					applySettings();
					view.invalidate();
				}
				hc[0].select(s.clk12 ? 0 : 1);
			}
		});
		// v2.045 (Viorel): the language right after the clock.
		// v5.53 (Viorel): the languages as buttons in the menu, 2 on a row; the minorities' under
		// "Other languages", shown on a tap and hidden again once one is chosen.
		final List<String> lc = Lang.offered(this), lm = Lang.more(this);
		p.info("globe", Tr.t("Display language", "Limbă afișaj"), mini("lang-" + s.T.lang));
		p.langButtons(lc.toArray(new String[0]), langNames(lc), lc.indexOf(s.T.lang), new SettingsPanel.Choice() {
			public void chose(int k) {
				langMore = false;
				setLang(lc.get(k));
				onMenu();
			}
		});
		if (!lm.isEmpty()) {
			boolean mine = lm.contains(s.T.lang);
			final View[] lch = new View[1];
			final android.widget.LinearLayout[] lg = new android.widget.LinearLayout[1];
			lch[0] = p.wideButton(Tr.t("Other languages", "Alte limbi") + (mine ? " · " + Tr.name(s.T.lang) : ""), mine, langMore, new Runnable() {
				public void run() {
					langMore = !langMore;
					Log.i(MainActivity.this, "LIMBA", "alte limbi: " + (langMore ? "deschise " + lm : "închise"));
					lg[0].setVisibility(langMore ? View.VISIBLE : View.GONE);
					lch[0].setRotation(langMore ? -90 : 90);
				}
			});
			lg[0] = p.langButtons(lm.toArray(new String[0]), langNames(lm), lm.indexOf(s.T.lang), new SettingsPanel.Choice() {
				public void chose(int k) {
					langMore = false;
					setLang(lm.get(k));
					onMenu();
				}
			});
			lg[0].setVisibility(langMore ? View.VISIBLE : View.GONE);
		}
		final int nt = ro.meteoalarm.android.core.Theme.NAMES.length;
		String[] tn = new String[nt];
		int[] tc = new int[nt];
		for (int k = 0; k < nt; k++) {
			tn[k] = Tr.t(ro.meteoalarm.android.core.Theme.NAMES[k][0], ro.meteoalarm.android.core.Theme.NAMES[k][1]);
			tc[k] = ro.meteoalarm.android.core.Theme.swatch(k, s.dark);
		}
		final int pal = prefs.getInt("palette", 0);
		String cur = prefs.getString("theme", "auto");
		final String auto = hasLight() ? "sensor" : "auto";
		int mode = cur.equals("light") ? 0 : cur.equals("dark") ? 1 : 2;
		String[] modes = { Tr.t("Light", "Luminos"), Tr.t("Dark", "Întunecat"), Tr.t("Automatic", "Automat") };
		p.theme(Tr.t("Theme", "Temă"), tn[Math.max(0, Math.min(nt - 1, pal))] + " · " + modes[mode], tn, tc, pal, new SettingsPanel.Choice() {
			public void chose(int k) {
				prefs.edit().putInt("palette", k).apply();
				Log.i(MainActivity.this, "TEMA", "temă: " + ro.meteoalarm.android.core.Theme.NAMES[k][1]);
				applySettings();
				Widget.show(MainActivity.this); // v2.220: the widgets in the app's theme follow it
				view.invalidate();
				onMenu();
			}
		}, modes, mode, new SettingsPanel.Choice() {
			public void chose(int k) {
				String[] m = { "light", "dark", auto };
				prefs.edit().putString("theme", m[k]).apply();
				Log.i(MainActivity.this, "TEMA", "mod: " + m[k]);
				applySettings();
				view.invalidate();
				onMenu();
			}
		});
		// v5.20 (Viorel): the weather icon theme: 6 coloured dots, the chosen one's name under the title; widgets too.
		final int nIc = ro.meteoalarm.android.core.WxIcon.SETS.length;
		String[] icn = new String[nIc];
		for (int k = 0; k < nIc; k++) icn[k] = Tr.t(ro.meteoalarm.android.core.WxIcon.SET_NAMES[k][0], ro.meteoalarm.android.core.WxIcon.SET_NAMES[k][1]);
		final SettingsPanel.Handle[] hd = new SettingsPanel.Handle[1];
		hd[0] = p.dots("icontheme", Tr.t("Icon theme", "Temă icon"), icn[ro.meteoalarm.android.core.WxIcon.set], icn, ro.meteoalarm.android.core.WxIcon.SET_DOTS,
				ro.meteoalarm.android.core.WxIcon.set, new SettingsPanel.Choice() {
					public void chose(int k) {
						prefs.edit().putInt("iconTheme", k).apply();
						ro.meteoalarm.android.core.WxIcon.set = k;
						Log.i(MainActivity.this, "TEMA", "temă icon: " + ro.meteoalarm.android.core.WxIcon.SETS[k]);
						applySettings();
						view.replayIcon();
						view.invalidate();
						Widget.show(MainActivity.this);
						hd[0].set(false, icn[k]);
						hd[0].select(k);
					}
				});
		// v3.010 (Fermier 3.0, faza 1.a; Viorel 26.12): a switch, off at the start, under the themes, only with Farmer mode on.
		if (farmer) {
			p.section("Fermier 3.0", false); p.markSection("st_f3");
			final boolean f3 = Demo3.on(this);
			final SettingsPanel.Handle[] hf = new SettingsPanel.Handle[1], hp = new SettingsPanel.Handle[1];
			hf[0] = p.toggle("f3", Tr.t("Fermier 3.0 · in progress", "Fermier 3.0 · în lucru"), Demo3.sub(f3), f3, new Runnable() {
				public void run() {
					Demo3.set(MainActivity.this, !Demo3.on(MainActivity.this));
					Log.i(MainActivity.this, "MENIU", "Fermier 3.0 " + Demo3.on(MainActivity.this));
					if (pageId > 0) showPage(0);
					pageState();
					view.invalidate();
					// v3.030.05 (Viorel 30.12): in place; "Trial parcels" stays where it is, grey while Fermier 3.0 is on
					boolean now = Demo3.on(MainActivity.this);
					hf[0].set(now, Demo3.sub(now));
					hp[0].grey(now);
				}
			}).room(Demo3.sub(!f3));
			// v3.030.04 (Viorel 30.12): three trial parcels with a history of several years for Fermier 2.0, next to Fermier 3.0
			final boolean probe = ProbeParcels.has(this);
			hp[0] = p.toggle("f3", Tr.t("Trial parcels", "Parcele de probă"), probeSub(probe), probe, new Runnable() {
				public void run() {
					if (ProbeParcels.has(MainActivity.this)) ProbeParcels.remove(MainActivity.this);
					else ProbeParcels.add(MainActivity.this);
					Log.i(MainActivity.this, "MENIU", "parcele de probă " + ProbeParcels.has(MainActivity.this));
					pageState();
					hp[0].set(ProbeParcels.has(MainActivity.this), probeSub(ProbeParcels.has(MainActivity.this)));
				}
			});
			// v3.031 (Viorel 30.12): the farmer's guide, the robot; "Oprește ghidul" in it switches it off, here it comes back (in place, like the others)
			final SettingsPanel.Handle[] hg = new SettingsPanel.Handle[1];
			hg[0] = p.toggle("book", Tr.t("Guide for the farmer", "Ghid pentru fermier"), guideSub(Companion.on(this)), Companion.on(this), new Runnable() {
				public void run() {
					Companion.set(MainActivity.this, !Companion.on(MainActivity.this));
					Log.i(MainActivity.this, "MENIU", "ghid fermier " + Companion.on(MainActivity.this));
					hg[0].set(Companion.on(MainActivity.this), guideSub(Companion.on(MainActivity.this)));
				}
			});
			hp[0].grey(f3);
		}
		// The hidden US test mode (not in Help nor in the change log): only while it is on.
		if (Region.test(this)) {
			p.section(Tr.t("Hidden mode", "Mod ascuns"), true); p.markSection("st_hidden");
			p.toggle("flask", Tr.t("Test mode · USA", "Mod de test · SUA"), Tr.t("On · the app believes it is in the US", "Pornit · aplicația se crede în SUA"), true, new Runnable() {
				public void run() {
					prefs.edit().putBoolean("usTest", false).apply();
					Log.i(MainActivity.this, "US", "modul de test OPRIT (din setări)");
					note(Tr.t("Test mode off", "Mod de test oprit"), 2000);
					applySettings();
					view.invalidate();
					onMenu();
				}
			});
			String st = prefs.getString("usTestState", "OK");
			p.link("flask", Tr.t("Test state", "Stat de test"), null, Cities.stateName(st) + " (" + st + ")", new Runnable() {
				public void run() {
					testMode();
				}
			});
			// v2.240 (Viorel 2026-11-30): no word on how the hidden mode is turned on.
			p.note(Tr.t("Shown only while the test mode is on. Off: the app goes back to Europe and this card goes away.",
					"Apare doar cât timp modul de test e pornit. Oprit = aplicația revine la Europa, iar cardul dispare."));
		}
		// The fixed bar.
		p.footTitle(Tr.t("System & support", "Sistem & Suport"));
		// v2.280 (Viorel 01.12): Permissions here as an icon; Export / Import moved to the Parcels page.
		// v2.280 (Viorel 01.12): Farmer in the place of Widgets (moved to Alerts & behaviour): full while on, a tap turns it on or off.
		p.footOn(farmer ? "farm" : null);
		p.footRow(new String[] { "farm", "shield", "log" },
				new String[] { Tr.t("Farmer", "Fermier"), Tr.t("Permissions", "Permisiuni"), Tr.t("Log", "Jurnal") }, new Runnable[] { new Runnable() {
					public void run() {
						toggleFarmer();
						onMenu();
					}
				}, new Runnable() {
					public void run() {
						settings.hide();
						Log.i(MainActivity.this, "MENIU", "permisiuni: ecranul „Înainte să începi”");
						firstAsks().show(s.dark);
					}
				}, new Runnable() {
					public void run() {
						settings.hide();
						logPanel();
					}
				} });
		p.footRow(new String[] { "sync", "plane", "help", "info" },
				new String[] { Tr.t("Update", "Actualizare"), Tr.t("Share", "Partajare"), Tr.t("Help", "Ajutor"), Tr.t("About", "Despre") },
				new Runnable[] { new Runnable() {
					public void run() {
						settings.hide();
						updater.check(true);
					}
				}, new Runnable() {
					public void run() {
						settings.hide();
						shareApp();
					}
				}, new Runnable() {
					public void run() {
						settings.hide();
						help();
					}
				}, new Runnable() {
					public void run() {
						settings.hide();
						about();
					}
				} });
		p.show();
	}

	/**
	 * ⚙︎ › Temperature °C/°F (v2.30, Viorel 2026-11-04). From °F the question whether to switch to
	 * the metric system (°C, km/h, millimetres, hPa, kilometres, 24-hour clock); from °C straight to
	 * the imperial units (°F, mph, inches, inHg, miles). Kept for this kind of town (US or not).
	 */
	private void toggleUnits() {
		final Cities.City c = s.city;
		if (!s.unitF) {
			Region.setImperial(this, c, true);
			Log.i(this, "US", "unități imperiale pentru " + (c.us() ? "localitățile din SUA" : "celelalte localități"));
			applySettings();
			view.invalidate();
			note(Tr.t("°F · imperial units (mph, inches, inHg, miles)", "°F · unități imperiale (mph, inch, inHg, mile)"), 2500);
			return;
		}
		AlertDialog.Builder d = dialog();
		d.setTitle(Tr.t("Switch to the metric system?", "Treci la sistemul metric?"));
		d.setMessage(Tr.t("°C, km/h, millimetres, hPa, kilometres and the 24-hour clock instead of °F, mph, inches, inHg, miles and the 12-hour clock. You can switch back anytime from ⚙︎ › Temperature °C/°F.",
				"°C, km/h, milimetri, hPa, kilometri și ceasul de 24 de ore în loc de °F, mph, inch, inHg, mile și ceasul de 12 ore. Poți reveni oricând din ⚙︎ › Temperatura °C/°F."));
		d.setPositiveButton(Tr.t("Metric", "Metric"), new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface di, int w) {
				Region.setImperial(MainActivity.this, c, false);
				Region.setClk12(MainActivity.this, c, false);
				Log.i(MainActivity.this, "US", "sistemul metric ales pentru " + (c.us() ? "localitățile din SUA" : "celelalte localități"));
				applySettings();
				Widget.show(MainActivity.this);
				view.invalidate();
				note(Tr.t("°C · metric system", "°C · sistemul metric"), 2000);
			}
		});
		d.setNegativeButton(Tr.t("Keep °F", "Rămân la °F"), null);
		show(d);
	}

	// --- Export / Import (v4.30) ---------------------------------------------------------

	/** v2.140 (Viorel): "New parcel?" in the app's matte window (the main screen's + and the Parcels page's +). */
	static void askNewParcel(android.content.Context ctx, boolean dark, int top, final Runnable add) {
		Ask.show(ctx, dark, Tr.t("New parcel", "Parcelă nouă"), Tr.t("Add a new parcel? The pin starts in the middle of the map; GPS moves it to where you are.",
				"Adaugi o parcelă nouă? Acul pornește din mijlocul hărții, iar butonul GPS îl mută unde ești."), null, Tr.t("Add", "Adaugă"), Tr.t("Cancel", "Renunță"), false, top,
				new Ask.Pick() {
					public void pick(int b) {
						if (b == 1) add.run();
					}
				});
	}

	private BackupPanel backupPanel() {
		return new BackupPanel(this, s.dark, android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Regular.ttf"),
				android.graphics.Typeface.createFromAsset(getAssets(), "fonts/LiberationSans-Bold.ttf"), view.screen);
	}

	private static final String LOG_EMAIL = "viorel_rb@yahoo.com";

	/** v2.130 (Viorel): the Log in a matte glass window over the screen (was a page of its own). */
	private void logPanel() {
		Log.i(this, "JURNAL", "deschis");
		backupPanel().log(Log.export(this), new BackupPanel.Done() {
			public void run(Backup.Sel sel, int b) {
				if (b == 1) {
					java.io.File f = Log.exportFile(MainActivity.this);
					Log.i(MainActivity.this, "JURNAL", "trimis " + f.getName() + " " + f.length() / 1024 + " KB");
					android.net.Uri u = ApkProvider.logUri(f.getName());
					// v2.344 (Viorel 25.12): an e-mail app gets the author's address already filled in.
					Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, u)
							.putExtra(Intent.EXTRA_EMAIL, new String[] { LOG_EMAIL })
							.putExtra(Intent.EXTRA_SUBJECT, "Meteo Alarm — " + Tr.t("log ", "jurnal ") + Log.device()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
					send.setClipData(android.content.ClipData.newRawUri(f.getName(), u));
					try {
						startActivity(Intent.createChooser(send, Tr.t("Send the log", "Trimite jurnalul")));
					} catch (Exception e) {
						Log.e(MainActivity.this, "JURNAL", "trimitere", e);
					}
					return;
				}
				Intent i = SavePlace.at(MainActivity.this, "log", new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE, Log.exportName()));
				try {
					startActivityForResult(i, REQ_SAVE_LOG);
				} catch (Exception e) {
					Log.e(MainActivity.this, "JURNAL", "salvare", e);
				}
			}
		});
	}

	/** The parcels' page with the backup window open. */
	private void openCopy() {
		startActivityForResult(new Intent(this, FarmActivity.class).putExtra("dark", s.dark).putExtra("open", "backup"), REQ_PARCELS);
	}

	/** ⚙︎ › Parcels (farmer mode): the parcels' page, in the app's theme. */
	private void openParcels() {
		startActivityForResult(new Intent(this, FarmActivity.class).putExtra("dark", s.dark), REQ_PARCELS);
	}

	private Bubble.Row row(String text, String icon) {
		return new Bubble.Row(text, mini(icon), Bubble.Row.ITEM, false);
	}

	/**
	 * The languages (Viorel 2026-11-04): English, Romanian and the official languages of the
	 * country the phone is in (Lang.offered), each in its own language.
	 */
	private void pickLang() {
		reopen = new Runnable() {
			public void run() {
				pickLang();
			}
		};
		final List<String> codes = Lang.offered(this);
		final List<String> more = Lang.more(this);
		List<Bubble.Row> rows = Bubble.rows();
		for (String c : codes) rows.add(new Bubble.Row(Tr.name(c), mini("lang-" + c), Bubble.Row.ITEM, c.equals(s.T.lang)));
		// Romania: the minorities' languages in a submenu of their own (Viorel 2026-11-07).
		if (!more.isEmpty()) rows.add(new Bubble.Row(Tr.t("Other languages", "Alte limbi") + " ›", null, Bubble.Row.ITEM, more.contains(s.T.lang)));
		Log.i(this, "LIMBA", "lista de limbi: " + codes + (more.isEmpty() ? "" : " + " + more) + " (țara " + Lang.country(this) + ")");
		bubble.show(view.px(s.btnMenu), bubbleWidth(0.3f, 170), Tr.t("Display language", "Limbă afișaj"), rows, s.T.en, new Bubble.Pick() {
			public void picked(int k) {
				if (k >= codes.size()) {
					pickMinority(more);
					return;
				}
				setLang(codes.get(k));
			}
		});
	}

	/** ⚙︎ › Limba › Mai multe limbi: the languages of Romania's minorities (v2.60). */
	private void pickMinority(final List<String> codes) {
		reopen = new Runnable() {
			public void run() {
				pickMinority(codes);
			}
		};
		Log.i(this, "LIMBA", "mai multe limbi: " + codes);
		List<Bubble.Row> rows = Bubble.rows();
		for (String c : codes) rows.add(new Bubble.Row(Tr.name(c), mini("lang-" + c), Bubble.Row.ITEM, c.equals(s.T.lang)));
		bubble.show(view.px(s.btnMenu), bubbleWidth(0.3f, 170), Tr.t("Languages of the minorities", "Limbile minorităților"), rows, s.T.en, new Bubble.Pick() {
			public void picked(int k) {
				setLang(codes.get(k));
			}
		});
	}

	/** v5.53: the minorities' languages open under the language buttons in ⚙︎. */
	private boolean langMore;

	private static String[] langNames(List<String> codes) {
		String[] n = new String[codes.size()];
		for (int i = 0; i < n.length; i++) n[i] = Tr.name(codes.get(i));
		return n;
	}

	private void setLang(String c) {
		Log.i(this, "LIMBA", "aleasă: " + Tr.name(c) + " (" + c + ")");
		prefs.edit().putString("lang", c).apply();
		applySettings();
		Widget.show(this);
		view.invalidate();
		note(Tr.name(c));
	}

	/** Light, Dark, and Automatic (the phone's light sensor, when it has one). */
	/**
	 * v3.60 (Viorel): the 6 colour themes, a line, then Light and Dark with a box each (and
	 * Automatic); every theme has both sides.
	 */
	private void pickTheme() {
		reopen = new Runnable() {
			public void run() {
				pickTheme();
			}
		};
		final boolean en = s.T.en;
		final int nt = ro.meteoalarm.android.core.Theme.NAMES.length;
		int pal = prefs.getInt("palette", 0);
		String cur = prefs.getString("theme", "auto");
		List<Bubble.Row> rows = Bubble.rows();
		for (int k = 0; k < nt; k++) {
			String[] nm = ro.meteoalarm.android.core.Theme.NAMES[k];
			rows.add(new Bubble.Row(Tr.t(nm[0], nm[1]), null, Bubble.Row.ITEM, k == pal));
		}
		rows.add(new Bubble.Row("", null, Bubble.Row.LINE, false));
		final String auto = hasLight() ? "sensor" : "auto";
		rows.add(new Bubble.Row(Tr.t("Light", "Luminos"), mini("light"), Bubble.Row.ITEM, false).tick(cur.equals("light")));
		rows.add(new Bubble.Row(Tr.t("Dark", "Întunecat"), mini("dark"), Bubble.Row.ITEM, false).tick(cur.equals("dark")));
		rows.add(new Bubble.Row(Tr.t("Automatic", "Automat"), mini("sensor"), Bubble.Row.ITEM, false).tick(cur.equals("auto") || cur.equals("sensor")));
		bubble.show(view.px(s.btnMenu), bubbleWidth(0.3f, 160), Tr.t("Theme", "Temă"), rows, en, new Bubble.Pick() {
			public void picked(int k) {
				if (k < nt) {
					prefs.edit().putInt("palette", k).apply();
					Log.i(MainActivity.this, "TEMA", "temă: " + ro.meteoalarm.android.core.Theme.NAMES[k][1]);
					Widget.show(MainActivity.this); // v2.220
				} else if (k > nt) {
					String[] modes = { "light", "dark", auto };
					prefs.edit().putString("theme", modes[k - nt - 1]).apply();
					Widget.show(MainActivity.this); // v2.220
				}
				applySettings();
				view.invalidate();
			}
		});
	}

	/** The last lists of the earthquakes page: { country 7 days, Europe 48 h } (EMSC answers). */
	private String quakesCountry, quakesEurope, quakesKey;
	/** v2.035: INFP's JSON list for a town in Romania (null = not asked / not come). */
	private String quakesInfp;
	private long quakesAt;
	private boolean quakesBusy;
	/** v2.288: why the last download failed (for the page's text), null when it came. */
	private String quakesWhy;
	/** v2.109: the other institutes' lists for the EU list (country code -> answer). */
	private java.util.Map<String, String> quakesForeign = new java.util.HashMap<String, String>();

	/** v2.120: 2 = the lists just came (tick), 3 = the last try failed (!), else 0. */
	private int quakesEnd;

	/** v2.108 (Viorel): ↻ and when the lists were last updated, above the first title. */
	private void quakesRefreshRow() {
		String w, sub = null;
		int st = quakesEnd;
		quakesEnd = 0;
		if (quakesBusy) {
			w = Tr.t("Updating…", "Se actualizează…");
			if (quakesAt > 0) sub = Tr.t("Saved list: ", "Lista salvată: ") + quakesWhen(quakesAt);
			st = 1;
		} else if (st == 3) {
			w = Tr.t("Could not update", "Nu s-a putut actualiza");
			if (quakesAt > 0) sub = Tr.t("Saved list: ", "Lista salvată: ") + quakesWhen(quakesAt);
		} else w = quakesAt > 0 ? Tr.t("Updated: ", "Actualizat: ") + quakesWhen(quakesAt) : "";
		help.refreshRow(w, sub, st, new Runnable() {
			public void run() {
				if (quakesBusy) return;
				Log.i(MainActivity.this, "CUTREMUR", "actualizare cerută din pagina de cutremure");
				quakesPage(true);
			}
		});
	}

	/** "azi, 14:47", "ieri, 22:10" or "17.11, 08:05". */
	private String quakesWhen(long t) {
		java.util.Calendar a = java.util.Calendar.getInstance(), b = java.util.Calendar.getInstance();
		b.setTimeInMillis(t);
		String hm = s.qhm(t);
		int d = (a.get(java.util.Calendar.YEAR) - b.get(java.util.Calendar.YEAR)) * 400 + a.get(java.util.Calendar.DAY_OF_YEAR) - b.get(java.util.Calendar.DAY_OF_YEAR);
		if (d == 0) return Tr.t("today, ", "azi, ") + hm;
		if (d == 1) return Tr.t("yesterday, ", "ieri, ") + hm;
		return new java.text.SimpleDateFormat("dd.MM", java.util.Locale.US).format(new java.util.Date(t)) + ", " + hm;
	}

	/** v2.120 (Viorel): the page's lists are kept on the phone, so the page opens at once. */
	private java.io.File quakesFile() {
		return new java.io.File(getFilesDir(), "quakes-page.json");
	}

	private void quakesSave() {
		try {
			org.json.JSONObject o = new org.json.JSONObject();
			o.put("key", quakesKey);
			o.put("at", quakesAt);
			o.put("country", quakesCountry);
			o.put("europe", quakesEurope);
			if (quakesInfp != null) o.put("official", quakesInfp);
			org.json.JSONObject f = new org.json.JSONObject();
			for (java.util.Map.Entry<String, String> en : quakesForeign.entrySet()) f.put(en.getKey(), en.getValue());
			o.put("foreign", f);
			java.io.FileOutputStream out = new java.io.FileOutputStream(quakesFile());
			out.write(o.toString().getBytes("UTF-8"));
			out.close();
		} catch (Exception e) {
			Log.e(this, "CUTREMUR", "salvarea listelor", e);
		}
	}

	/** Reads the saved lists of town KEY (false when none or of another town). */
	private boolean quakesLoad(String key) {
		try {
			java.io.File f = quakesFile();
			if (!f.exists()) return false;
			byte[] buf = new byte[(int) f.length()];
			java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(f));
			in.readFully(buf);
			in.close();
			org.json.JSONObject o = new org.json.JSONObject(new String(buf, "UTF-8"));
			if (!key.equals(o.optString("key"))) return false;
			quakesCountry = o.optString("country", "");
			quakesEurope = o.optString("europe", "");
			quakesInfp = o.has("official") ? o.optString("official") : null;
			quakesAt = o.optLong("at", 0);
			quakesForeign = new java.util.HashMap<String, String>();
			org.json.JSONObject fo = o.optJSONObject("foreign");
			if (fo != null) for (java.util.Iterator<String> it = fo.keys(); it.hasNext();) {
				String k = it.next();
				quakesForeign.put(k, fo.optString(k));
			}
			Log.i(this, "CUTREMUR", "liste salvate citite din telefon (" + quakesWhen(quakesAt) + ")");
			return true;
		} catch (Exception e) {
			Log.e(this, "CUTREMUR", "citirea listelor salvate", e);
			return false;
		}
	}

	/**
	 * ⚙︎ › Cutremure (Viorel 2026-11-04): a whole page like Help. On top the earthquakes of the
	 * last 7 days in the country of the town shown, then those of the last 48 hours in the EU,
	 * Ukraine and Moldova; magnitude 3 and over, from EMSC.
	 */
	private void quakesPage() {
		Log.i(this, "CUTREMUR", "pagina de cutremure deschisă");
		quakesPage(false);
	}

	/** Runs R in a new thread, returned started. */
	private static Thread quakeJob(Runnable r) {
		Thread t = new Thread(r);
		t.start();
		return t;
	}

	private static void join(Thread t) {
		try {
			t.join();
		} catch (InterruptedException e) {
			// go on
		}
	}

	/**
	 * v2.231 (Viorel, US audit): the town of the screen shown (a town of the list, or a parcel's
	 * town); the first town only when none. Earthquakes, Tornadoes and Help follow it.
	 */
	private Cities.City shownTown() {
		return s.city != null ? s.city : town;
	}

	/** v2.108: FORCE = the ↻ button: downloaded again whatever the age of the lists. */
	private void quakesPage(boolean force) {
		// The lists are of the town they were downloaded for (EMSC or USGS, v2.30).
		if (!shownTown().key().equals(quakesKey)) {
			quakesCountry = null;
			quakesEurope = null;
			quakesInfp = null;
			quakesAt = 0;
			quakesForeign = new java.util.HashMap<String, String>();
			quakesKey = shownTown().key();
			quakesLoad(quakesKey);
		}
		boolean fresh = quakesCountry != null && System.currentTimeMillis() - quakesAt < 5 * 60000L;
		if (quakesBusy || !force && fresh) {
			showQuakes();
			return;
		}
		quakesBusy = true;
		showQuakes();
		final Cities.City c = shownTown();
		final Context ctx = getApplicationContext();
		final long t0 = System.currentTimeMillis();
		new Thread(new Runnable() {
			public void run() {
				final long now = System.currentTimeMillis();
				final String[] r = new String[3], why = new String[1];
				// v2.120 (Viorel): the lists are asked all at once (one after another took ~12 s).
				// v2.035 (Viorel): in Romania INFP's official values, next to EMSC's.
				Thread ti = quakeJob(new Runnable() {
					public void run() {
						if (Fetcher.infpFor(c)) try {
							r[0] = Fetcher.officialRaw(ctx, Fetcher.officialOf(c));
						} catch (Exception e) {
							Log.e(ctx, "CUTREMUR", "lista " + Fetcher.officialOf(c).name + " a eșuat: " + Fetcher.reason(e, false));
						}
					}
				});
				Thread ta = quakeJob(new Runnable() {
					public void run() {
						try {
							r[1] = Fetcher.quakeGet(ctx, c.us() ? ro.meteoalarm.android.core.Quakes.usgsUrl(c.lat, c.lon, now - 7 * 86400000L)
									: ro.meteoalarm.android.core.Quakes.url(c.lat, c.lon, now - 7 * 86400000L));
						} catch (Exception e) {
							why[0] = Fetcher.reason(e, false);
							Log.e(ctx, "CUTREMUR", "lista țării (7 zile) a eșuat: " + why[0]);
						}
					}
				});
				Thread tb = quakeJob(new Runnable() {
					public void run() {
						try {
							r[2] = Fetcher.quakeGet(ctx, c.us() ? ro.meteoalarm.android.core.Quakes.usUrl(now - 2 * 86400000L) : ro.meteoalarm.android.core.Quakes.europeUrl(now - 2 * 86400000L));
						} catch (Exception e) {
							why[0] = why[0] == null ? Fetcher.reason(e, false) : why[0];
							Log.e(ctx, "CUTREMUR", "lista Europei (48 h) a eșuat: " + Fetcher.reason(e, false));
						}
					}
				});
				join(tb);
				String b = r[2];
				// v2.109 (Viorel): the quakes of the EU list in a country with its own institute take
				// its value too, whatever the phone's country.
				final java.util.Map<String, String> fo = java.util.Collections.synchronizedMap(new java.util.HashMap<String, String>());
				java.util.List<Thread> more = new java.util.ArrayList<Thread>();
				if (b != null && !c.us()) {
					java.util.Set<String> codes = new java.util.LinkedHashSet<String>();
					try {
						for (ro.meteoalarm.android.core.Quakes.Quake q : ro.meteoalarm.android.core.Quakes.parse(b, ro.meteoalarm.android.core.Quakes.EUROPE, c.lat, c.lon, now, 2 * 86400000L))
							codes.add(ro.meteoalarm.android.core.Quakes.instituteOf(q.region));
					} catch (Exception e) {
						// no list
					}
					ro.meteoalarm.android.core.Quakes.Official own = Fetcher.officialOf(c);
					for (final String code : codes) {
						if (code.length() == 0 || own != null && own.code.equals(code)) continue;
						final ro.meteoalarm.android.core.Quakes.Official o = ro.meteoalarm.android.core.Quakes.official(code);
						if (o == null) continue;
						more.add(quakeJob(new Runnable() {
							public void run() {
								try {
									fo.put(code, Fetcher.officialRaw(ctx, o));
								} catch (Exception e) {
									Log.e(ctx, "CUTREMUR", "lista " + o.name + " a eșuat: " + Fetcher.reason(e, false));
								}
							}
						}));
					}
				}
				join(ti);
				join(ta);
				for (Thread t : more) join(t);
				final String fa = r[1], fb = b, fi = r[0];
				final java.util.Map<String, String> ff = new java.util.HashMap<String, String>(fo);
				handler.post(new Runnable() {
					public void run() {
						quakesBusy = false;
						if (!c.key().equals(quakesKey)) return;
						boolean ok = fa != null || fb != null;
						Log.i(MainActivity.this, "CUTREMUR", "liste " + (ok ? "descărcate" : "nedescărcate") + " în " + (System.currentTimeMillis() - t0) / 100 / 10.0 + " s");
						// v2.288 (Viorel): a list that did not come keeps the saved one (never replaced by an empty one).
						if (fa != null) quakesCountry = fa;
						else if (quakesCountry == null) quakesCountry = "";
						if (fb != null) quakesEurope = fb;
						else if (quakesEurope == null) quakesEurope = "";
						if (fi != null) quakesInfp = fi;
						if (!ff.isEmpty()) quakesForeign.putAll(ff);
						quakesWhy = ok ? null : why[0];
						if (ok) {
							quakesAt = System.currentTimeMillis();
							quakesSave();
						}
						quakesEnd = ok ? 2 : 3;
						if (help.isOpen() && quakesOpen) showQuakes();
						else quakesEnd = 0;
					}
				});
			}
		}).start();
	}

	private boolean quakesOpen;

	/** v2.288 (Viorel): the text of a list that could not be downloaded: the server's fault is told as such. */
	private String quakesFailText() {
		if (quakesWhy != null && quakesWhy.startsWith("eroare server"))
			return Tr.t("The EMSC server does not answer now. Not your phone: try again in a few minutes.", "Serverul EMSC nu răspunde acum. Nu e de la telefon: încearcă peste câteva minute.") + " (" + quakesWhy + ")";
		return Tr.t("The list could not be downloaded. Is the internet on?", "Lista nu a putut fi descărcată. Ai internet?");
	}

	private void showQuakes() {
		quakesOpen = true;
		tornOpen = false;
		help.begin(Tr.t("Earthquakes", "Cutremure"), Tr.t("Close", "Închide"), s.dark);
		help.about(Tr.t("Earthquakes", "Cutremure"), SheetHelp.quakes(), WinTours.quakes());
		help.setOnClose(new Runnable() {
			public void run() {
				quakesOpen = false;
				hideBars();
			}
		});
		Cities.City c = shownTown();
		quakesRefreshRow();
		if (c.us()) {
			showQuakesUS(c);
			return;
		}
		String country = countries.shown(c.country);
		long now = System.currentTimeMillis();
		help.section(Tr.t("Last 7 days · ", "Ultimele 7 zile · ") + country, true);
		if (quakesCountry == null) help.text(Tr.t("Downloading from EMSC…", "Se descarcă de la EMSC…"));
		else if (quakesCountry.length() == 0 && quakesInfp == null) help.text(quakesFailText());
		else {
			List<ro.meteoalarm.android.core.Quakes.Quake> l;
			try {
				l = ro.meteoalarm.android.core.Quakes.parse(quakesCountry, new String[] { Fetcher.countryEn(this, c) }, c.lat, c.lon, now, 7 * 86400000L);
			} catch (Exception e) {
				l = new ArrayList<ro.meteoalarm.android.core.Quakes.Quake>();
			}
			// v2.035 (Viorel): INFP's value next to EMSC's (and INFP's own quakes EMSC has not got).
			java.util.Map<String, double[]> emsc = new java.util.HashMap<String, double[]>();
			int matched = 0;
			if (quakesInfp != null && Fetcher.infpFor(c)) {
				for (ro.meteoalarm.android.core.Quakes.Quake q : l) emsc.put(q.id, new double[] { q.mag });
				try {
					String it = ro.meteoalarm.android.core.Quakes.officialText(Fetcher.officialOf(c), quakesInfp, l);
					if (it != null) ro.meteoalarm.android.core.Quakes.mergeOfficial(l, it, Fetcher.officialOf(c).name, c.lat, c.lon, now, 7 * 86400000L);
				} catch (Exception e) {
					Log.e(this, "CUTREMUR", "valorile INFP: " + e);
				}
			}
			if (l.isEmpty()) help.text(Tr.t("No earthquake of magnitude 3 or more.", "Niciun cutremur cu magnitudinea 3 sau mai mare."));
			for (ro.meteoalarm.android.core.Quakes.Quake q : l) {
				double[] em = emsc.get(q.id);
				if (em != null && q.official) matched++;
				quakeEntry(q, c, true, em == null ? Double.NaN : em[0]);
			}
			Log.i(this, "CUTREMUR", country + ", 7 zile: " + l.size() + (quakesInfp != null && Fetcher.infpFor(c) ? " (" + matched + " cu valoarea " + Fetcher.officialOf(c).name + ")" : ""));
		}
		help.section(Tr.t("Last 48 hours · Europe and Turkey", "Ultimele 48 de ore · Europa și Turcia"), true);
		if (quakesEurope == null) help.text(Tr.t("Downloading from EMSC…", "Se descarcă de la EMSC…"));
		else if (quakesEurope.length() == 0) help.text(quakesFailText());
		else {
			List<ro.meteoalarm.android.core.Quakes.Quake> l;
			try {
				l = ro.meteoalarm.android.core.Quakes.parse(quakesEurope, ro.meteoalarm.android.core.Quakes.EUROPE, c.lat, c.lon, now, 2 * 86400000L);
			} catch (Exception e) {
				l = new ArrayList<ro.meteoalarm.android.core.Quakes.Quake>();
			}
			// v2.036 (Viorel): INFP's value here too (Romania and the neighbours INFP locates).
			java.util.Map<String, double[]> emsc = new java.util.HashMap<String, double[]>();
			for (ro.meteoalarm.android.core.Quakes.Quake q : l) emsc.put(q.id, new double[] { q.mag });
			if (quakesInfp != null && Fetcher.infpFor(c)) {
				try {
					String it = ro.meteoalarm.android.core.Quakes.officialText(Fetcher.officialOf(c), quakesInfp, l);
					if (it != null) ro.meteoalarm.android.core.Quakes.mergeOfficial(l, it, Fetcher.officialOf(c).name, c.lat, c.lon, now, 2 * 86400000L);
				} catch (Exception e) {
					Log.e(this, "CUTREMUR", "valorile INFP (UE): " + e);
				}
			}
			// v2.109 (Viorel): the other countries' institutes, for their own quakes.
			StringBuilder offs = new StringBuilder();
			for (java.util.Map.Entry<String, String> en : quakesForeign.entrySet()) {
				ro.meteoalarm.android.core.Quakes.Official o = ro.meteoalarm.android.core.Quakes.official(en.getKey());
				if (o == null || en.getValue() == null) continue;
				try {
					String it = ro.meteoalarm.android.core.Quakes.officialText(o, en.getValue(), l);
					int before = 0, after = 0;
					for (ro.meteoalarm.android.core.Quakes.Quake q : l) if (q.official) before++;
					if (it != null) ro.meteoalarm.android.core.Quakes.mergeOfficial(l, it, o.name, c.lat, c.lon, now, 2 * 86400000L, false);
					for (ro.meteoalarm.android.core.Quakes.Quake q : l) if (q.official) after++;
					offs.append(offs.length() > 0 ? ", " : "").append(o.name).append(' ').append(after - before);
				} catch (Exception e) {
					Log.e(this, "CUTREMUR", "valorile " + o.name + " (UE): " + e);
				}
			}
			if (l.isEmpty()) help.text(Tr.t("No earthquake of magnitude 3 or more.", "Niciun cutremur cu magnitudinea 3 sau mai mare."));
			for (ro.meteoalarm.android.core.Quakes.Quake q : l) {
				double[] em = emsc.get(q.id);
				quakeEntry(q, c, false, em == null ? Double.NaN : em[0]);
			}
			Log.i(this, "CUTREMUR", "UE + UA + MD, 48 h: " + l.size() + (offs.length() > 0 ? " · valori oficiale: " + offs : ""));
		}
		ro.meteoalarm.android.core.Quakes.Official off = Fetcher.officialOf(c);
		if (off != null && off.code.equals("ro")) help.source(Tr.t("Source: ", "Sursă: ") + "INFP (infp.ro).");
		else if (off != null) help.source(Tr.t("Source: ", "Sursă: ") + off.name + " (" + off.site + ").");
		help.source(Tr.t("Source: ", "Sursă: ") + "EMSC, M ≥ 3. " + Tr.t("\"Felt\" is an estimate.", "„Resimțit” e o estimare."));
		help.show();
	}

	/** ⚙︎ › Earthquakes for a US town (v2.30): USGS, 7 days around the town, 48 hours in the US. */
	private void showQuakesUS(Cities.City c) {
		long now = System.currentTimeMillis();
		String radius = s.unitF ? Tr.t("within 300 miles", "pe o rază de 300 de mile") : Tr.t("within 480 km", "pe o rază de 480 km");
		help.section(Tr.t("Last 7 days · ", "Ultimele 7 zile · ") + radius, true);
		if (quakesCountry == null) help.text(Tr.t("Downloading from USGS…", "Se descarcă de la USGS…"));
		else if (quakesCountry.length() == 0) help.text(Tr.t("The list could not be downloaded. Is the internet on?", "Lista nu a putut fi descărcată. Ai internet?"));
		else {
			List<ro.meteoalarm.android.core.Quakes.Quake> l;
			try {
				l = ro.meteoalarm.android.core.Quakes.parseUsgs(quakesCountry, c.lat, c.lon, now, 7 * 86400000L, ro.meteoalarm.android.core.Quakes.US_MIN_MAG, false);
			} catch (Exception e) {
				l = new ArrayList<ro.meteoalarm.android.core.Quakes.Quake>();
			}
			if (l.isEmpty()) help.text(Tr.t("No earthquake of magnitude 2.5 or more.", "Niciun cutremur cu magnitudinea 2,5 sau mai mare."));
			for (ro.meteoalarm.android.core.Quakes.Quake q : l) quakeEntry(q, c, true, Double.NaN);
			Log.i(this, "CUTREMUR", "USGS în jurul " + c.name + ", 7 zile: " + l.size());
		}
		help.section(Tr.t("Last 48 hours · United States", "Ultimele 48 de ore · Statele Unite"), true);
		if (quakesEurope == null) help.text(Tr.t("Downloading from USGS…", "Se descarcă de la USGS…"));
		else if (quakesEurope.length() == 0) help.text(quakesFailText());
		else {
			List<ro.meteoalarm.android.core.Quakes.Quake> l;
			try {
				l = ro.meteoalarm.android.core.Quakes.parseUsgs(quakesEurope, c.lat, c.lon, now, 2 * 86400000L, ro.meteoalarm.android.core.Quakes.MIN_MAG, true);
			} catch (Exception e) {
				l = new ArrayList<ro.meteoalarm.android.core.Quakes.Quake>();
			}
			// v2.036 (Viorel): INFP's value here too (Romania and the neighbours INFP locates).
			java.util.Map<String, double[]> emsc = new java.util.HashMap<String, double[]>();
			if (quakesInfp != null && Fetcher.infpFor(c)) {
				for (ro.meteoalarm.android.core.Quakes.Quake q : l) emsc.put(q.id, new double[] { q.mag });
				try {
					String it = ro.meteoalarm.android.core.Quakes.officialText(Fetcher.officialOf(c), quakesInfp, l);
					if (it != null) ro.meteoalarm.android.core.Quakes.mergeOfficial(l, it, Fetcher.officialOf(c).name, c.lat, c.lon, now, 2 * 86400000L);
				} catch (Exception e) {
					Log.e(this, "CUTREMUR", "valorile INFP (UE): " + e);
				}
			}
			if (l.isEmpty()) help.text(Tr.t("No earthquake of magnitude 3 or more.", "Niciun cutremur cu magnitudinea 3 sau mai mare."));
			for (ro.meteoalarm.android.core.Quakes.Quake q : l) {
				double[] em = emsc.get(q.id);
				quakeEntry(q, c, false, em == null ? Double.NaN : em[0]);
			}
			Log.i(this, "CUTREMUR", "USGS SUA, 48 h: " + l.size());
		}
		help.source(Tr.t("Source: ", "Sursă: ") + "USGS, M ≥ 2.5. " + Tr.t("\"Felt\" is an estimate.", "„Resimțit” e o estimare."));
		help.show();
	}

	/** The last lists of the tornado page: { state alerts, US warnings, US watches, SPC today, SPC yesterday } ("" = failed). */
	private String[] torn;
	private String tornKey;
	private long tornAt;
	private boolean tornOpen;

	/** The postal code of the state of the town shown, else of the state the phone is in ("OK"). */
	private String tornState() {
		String st = shownTown().us() ? Cities.stateCode(shownTown().county) : "";
		if (st.length() == 0) st = Cities.stateCode(Region.state(this));
		return st;
	}

	/**
	 * ⚙︎ › Tornade (Viorel 2026-11-04, v2.40), built like ⚙︎ › Cutremure: the tornado watches and
	 * warnings of the town and of its state (NWS), the tornado reports of the last 2 days around
	 * the town (NOAA Storm Prediction Center), the count in the whole US and what to do.
	 */
	private void tornadoPage() {
		Log.i(this, "TORNADE", "pagina de tornade deschisă");
		final String st = tornState();
		final String key = shownTown().key() + "|" + st;
		if (!key.equals(tornKey)) {
			torn = null;
			tornKey = key;
		}
		showTornadoes();
		if (torn != null && System.currentTimeMillis() - tornAt < 5 * 60000L) return;
		final Context ctx = getApplicationContext();
		new Thread(new Runnable() {
			public void run() {
				String[] urls = { st.length() == 2 ? ro.meteoalarm.android.core.Nws.stateUrl(st) : null,
						ro.meteoalarm.android.core.Nws.eventUrl("Tornado Warning"), ro.meteoalarm.android.core.Nws.eventUrl("Tornado Watch"),
						ro.meteoalarm.android.core.Tornadoes.TODAY, ro.meteoalarm.android.core.Tornadoes.YESTERDAY };
				final String[] got = new String[urls.length];
				for (int i = 0; i < urls.length; i++) {
					got[i] = "";
					if (urls[i] == null) continue;
					try {
						got[i] = Weather.get(urls[i]);
					} catch (Exception e) {
						Log.e(ctx, "TORNADE", urls[i] + " a eșuat: " + Fetcher.reason(e, false));
					}
				}
				handler.post(new Runnable() {
					public void run() {
						if (!key.equals(tornKey)) return;
						torn = got;
						tornAt = System.currentTimeMillis();
						if (help.isOpen() && tornOpen) showTornadoes();
					}
				});
			}
		}).start();
	}

	private List<Warnings.Warn> tornAlerts(String json, long now) {
		List<Warnings.Warn> l = new ArrayList<Warnings.Warn>();
		try {
			for (Warnings.Warn w : ro.meteoalarm.android.core.Nws.parse(json, now, false)) if (ro.meteoalarm.android.core.Nws.tornado(w.type)) l.add(w);
		} catch (Exception e) {
			// a bad answer
		}
		return l;
	}

	private void tornEntry(Warnings.Warn w, boolean area) {
		long now = System.currentTimeMillis();
		String when = w.from <= now ? Tr.t("In force now, until ", "În vigoare acum, până ") + s.T.weekdayTime(w.until, s.clk12)
				: Tr.t("From ", "De ") + s.T.weekdayTime(w.from, s.clk12) + Tr.t(" until ", " până ") + s.T.weekdayTime(w.until, s.clk12);
		if (area && w.area.length() > 0) when += "\n" + w.area;
		help.entry(mini("tornado"), ro.meteoalarm.android.core.Nws.event(w.type), when);
	}

	private void showTornadoes() {
		tornOpen = true;
		quakesOpen = false;
		help.begin(Tr.t("Tornadoes", "Tornade"), Tr.t("Close", "Închide"), s.dark);
		help.setOnClose(new Runnable() {
			public void run() {
				tornOpen = false;
				hideBars();
			}
		});
		Cities.City c = shownTown();
		long now = System.currentTimeMillis();
		String st = tornState();
		String stName = Cities.stateName(st);
		String down = Tr.t("Downloading from the National Weather Service…", "Se descarcă de la National Weather Service…");
		String fail = Tr.t("The list could not be downloaded. Is the internet on?", "Lista nu a putut fi descărcată. Ai internet?");
		// 1. The town shown: its own alerts (already downloaded with the weather).
		if (c.us()) {
			help.section(Tr.t("Now · ", "Acum · ") + c.name);
			int n = 0;
			if (s.warns != null) for (Warnings.Warn w : s.warns) if (w.nws && ro.meteoalarm.android.core.Nws.tornado(w.type)) {
				tornEntry(w, false);
				n++;
			}
			if (n == 0) help.text(Tr.t("No tornado watch or warning for ", "Nicio atenționare sau avertizare de tornadă pentru ") + c.name + ".");
		}
		// 2. The state.
		if (stName.length() > 0) {
			help.section(stName + Tr.t(" · tornado watches and warnings now", " · atenționări și avertizări de tornadă acum"));
			if (torn == null) help.text(down);
			else if (torn[0].length() == 0) help.text(fail);
			else {
				List<Warnings.Warn> l = tornAlerts(torn[0], now);
				if (l.isEmpty()) help.text(Tr.t("None in the whole state.", "Niciuna în tot statul."));
				for (Warnings.Warn w : l) tornEntry(w, true);
				Log.i(this, "TORNADE", st + ": " + l.size() + " alerte de tornadă");
			}
		}
		// 3. Reports of the last 2 days around the town (SPC).
		boolean mi = s.unitF;
		help.section(Tr.t("Tornado reports · last 2 days · ", "Tornade raportate · ultimele 2 zile · ") + (mi ? Tr.t("within 300 miles", "pe o rază de 300 de mile") : Tr.t("within 480 km", "pe o rază de 480 km")));
		if (torn == null) help.text(Tr.t("Downloading from the Storm Prediction Center…", "Se descarcă de la Storm Prediction Center…"));
		else if (torn[3].length() == 0 && torn[4].length() == 0) help.text(fail);
		else {
			List<ro.meteoalarm.android.core.Tornadoes.Report> all = new ArrayList<ro.meteoalarm.android.core.Tornadoes.Report>();
			all.addAll(ro.meteoalarm.android.core.Tornadoes.parse(torn[3], ro.meteoalarm.android.core.Tornadoes.dayStart(now, 0), c.lat, c.lon));
			all.addAll(ro.meteoalarm.android.core.Tornadoes.parse(torn[4], ro.meteoalarm.android.core.Tornadoes.dayStart(now, 1), c.lat, c.lon));
			List<ro.meteoalarm.android.core.Tornadoes.Report> near = new ArrayList<ro.meteoalarm.android.core.Tornadoes.Report>();
			for (ro.meteoalarm.android.core.Tornadoes.Report r : all) if (r.dist <= ro.meteoalarm.android.core.Quakes.US_RADIUS_KM) near.add(r);
			ro.meteoalarm.android.core.Tornadoes.sort(near);
			if (near.isEmpty()) help.text(Tr.t("No tornado reported nearby.", "Nicio tornadă raportată în apropiere.")
					+ (all.size() > 0 ? " " + Tr.t("In the whole United States: ", "În toate Statele Unite: ") + all.size() + "." : ""));
			for (ro.meteoalarm.android.core.Tornadoes.Report r : near) {
				String name = r.place + (r.state.length() > 0 ? ", " + r.state : "");
				if (r.scale.length() > 0 && !r.scale.equalsIgnoreCase("UNK")) name += " · " + r.scale;
				String what = s.T.weekdayTime(r.time, s.clk12) + " " + new java.text.SimpleDateFormat(mi ? "M/d" : "dd.MM", java.util.Locale.US).format(new java.util.Date(r.time))
						+ " · " + (r.county.length() > 0 ? r.county + Tr.t(" County", " (comitat)") + " · " : "") + s.dist(r.dist) + " " + Tr.t("from ", "de ") + c.name;
				if (r.comment.length() > 0) what += "\n" + r.comment;
				help.entry(mini("tornado"), name, what);
			}
			Log.i(this, "TORNADE", "SPC 2 zile: " + all.size() + ", aproape: " + near.size());
		}
		// 4. The whole country.
		help.section(Tr.t("United States now", "Statele Unite acum"));
		if (torn == null) help.text(down);
		else if (torn[1].length() == 0 && torn[2].length() == 0) help.text(fail);
		else {
			List<Warnings.Warn> wa = tornAlerts(torn[1], now), wt = tornAlerts(torn[2], now);
			help.text(Tr.t("Tornado warnings: ", "Avertizări de tornadă: ") + wa.size() + " · " + Tr.t("tornado watches: ", "atenționări de tornadă: ") + wt.size()
					+ (wa.isEmpty() ? "" : "\n" + Tr.t("Warnings in: ", "Avertizări în: ") + places(wa)));
		}
		// 5. What to do.
		help.section(Tr.t("What to do", "Ce faci"));
		help.entry(mini("tornado"), Tr.t("Tornado Watch (orange)", "Tornado Watch · atenționare (portocaliu)"), Tr.t("The weather can make tornadoes in and near the area. Keep the phone with you, know where you would take shelter and watch the sky.", "Vremea poate produce tornade în zonă și în apropiere. Ține telefonul la tine, află unde te-ai adăposti și urmărește cerul."));
		help.entry(mini("tornado"), Tr.t("Tornado Warning (red)", "Tornado Warning · avertizare (roșu)"), Tr.t("A tornado has been seen or shown by radar. Take shelter now: the lowest floor, an inside room without windows, away from doors and outside walls; cover your head. Leave a car or a mobile home for a sturdy building.", "O tornadă a fost văzută sau arătată de radar. Adăpostește-te acum: cel mai de jos etaj, o cameră interioară fără ferestre, departe de uși și de pereții exteriori; acoperă-ți capul. Părăsește mașina sau casa mobilă pentru o clădire solidă."));
		help.source(Tr.t("Source: ", "Sursă: ") + "NWS, NOAA SPC. " + Tr.t("Reports are preliminary.", "Rapoartele sunt preliminare."));
		help.show();
	}

	/** The places of the alerts, short: the state codes at the end of the areas ("OK, KS, TX"). */
	private static String places(List<Warnings.Warn> l) {
		java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<String>();
		for (Warnings.Warn w : l) {
			java.util.regex.Matcher m = java.util.regex.Pattern.compile(",\\s*([A-Z]{2})(?=;|$)").matcher(w.area);
			while (m.find()) set.add(m.group(1));
		}
		StringBuilder b = new StringBuilder();
		for (String x : set) b.append(b.length() > 0 ? ", " : "").append(x);
		return b.toString();
	}

	private void quakeEntry(ro.meteoalarm.android.core.Quakes.Quake q, Cities.City c, boolean felt, double emscMag) {
		String name = "M " + String.format(java.util.Locale.US, "%.1f", q.mag).replace('.', Tr.dot()) + " · " + Screen.place(q.region, s.unitF);
		// v2.035: with INFP's value, both: "INFP ML 5,7 · EMSC 5,3".
		String vals = "";
		if (q.official) vals = q.src + " " + (q.magType.length() > 0 ? q.magType + " " : "") + String.format(java.util.Locale.US, "%.1f", q.mag).replace('.', Tr.dot())
				+ (Double.isNaN(emscMag) ? "" : " · EMSC " + String.format(java.util.Locale.US, "%.1f", emscMag).replace('.', Tr.dot())) + "\n";
		String what = vals + s.T.weekdayTime(q.time, s.clk12) + " " + new java.text.SimpleDateFormat(s.unitF ? "M/d" : "dd.MM", java.util.Locale.US).format(new java.util.Date(q.time))
				+ " · " + Tr.t("depth ", "adâncime ") + s.dist(q.depth) + " · " + s.dist(q.dist) + " " + Tr.t("from ", "de ") + c.name;
		if (felt || q.dist < 300) what += "\n" + (q.felt >= 2 ? Tr.t("Probably felt in ", "Probabil resimțit în ") + c.name + ": " + Screen.roman(q.felt) + ", " + s.feltWords(q.felt)
				: Tr.t("Probably not felt in ", "Probabil nu s-a simțit în ") + c.name);
		// v2.100 (Viorel, mockup m5): the coloured magnitude square instead of the icon; a tap on it
		// or on the title opens the earthquake on the whole screen.
		final ro.meteoalarm.android.core.Quakes.Quake fq = q;
		final Cities.City fc = c;
		float dp = getResources().getDisplayMetrics().density;
		String mg = String.format(java.util.Locale.US, "%.1f", q.mag).replace('.', Tr.dot());
		help.quakeEntry(QuakeCard.badge(mg, q.magType == null ? "" : q.magType, 48 * dp, fBold), name, what, new Runnable() {
			public void run() {
				Log.i(MainActivity.this, "CUTREMUR", "ecran întreg din listă: M" + fq.mag + " " + fq.region);
				openQuakeFull(fq, fc, false);
			}
		});
	}

	/** ⚙︎ › Ajutor: every button, gesture and menu option with its icon and what it does. */
	private void help() {
		boolean en = s.T.en;
		quakesOpen = false;
		tornOpen = false;
		help.setOnClose(new Runnable() {
			public void run() {
				hideBars();
			}
		});
		help.reopen = new Runnable() {
			public void run() {
				help();
			}
		};
		help.begin(Tr.t("Help", "Ajutor"), Tr.t("Close", "Închide"), s.dark);
		help.pages(Tr.t("Search in Help", "Caută în Ajutor")); // v2.250 (Viorel): one section at a time, with search
		help.clk12 = s.clk12;
		// v3.023 (Viorel 28.12): the first tab: the tutorials, then the questions asked most.
		// v3.023.03 (Viorel 28.12): six tabs on one row, each with its sections
		help.group(Tr.t("Start here", "Începe aici"));
		help.section(Tr.t("Start here", "Începe aici"));
		help.heading(Tr.t("Learn on screen", "Învață pe ecran"));
		help.brief(Tr.t("The screen, the settings, the widgets.", "Ecranul, setările, widgeturile."), "weather:").entry(mini("wxicon"), Tr.t("Weather", "Meteo"),
				null);
		help.brief(Tr.t("Parcels, spraying, statistics.", "Parcele, stropit, statistici."), "farmer:").entry(mini("farm"), Tr.t("Farmer mode", "Mod Fermier"),
				null);
		help.brief(Tr.t("For emergencies only.", "Doar pentru urgențe."), "navigation:").entry(mini("bigcompass"), Tr.t("Navigation", "Navigare"),
				null);
		help.note(Tr.t("A simulation with made-up data. Nothing is saved.", "Simulare cu date inventate. Nu se salvează nimic."));
		help.heading(Tr.t("What do you want to do?", "Ce vrei să faci?"));
		help.brief(Tr.t("Open the list of towns and search for it.", "Deschide lista localităților și caut-o."), "weather:towns").entry(mini("city"), Tr.t("How do I add a town?", "Cum adaug o localitate?"),
				Tr.t("The button with houses opens the list. The magnifier opens the map with the search: write the name and press Add.", "Butonul cu case deschide lista. Lupa deschide harta cu căutarea: scrii numele și apeși Adaugă."));
		help.brief(Tr.t("Turn Notifications on in the settings.", "Pornește Notificări din Setări."), "weather:bell").entry(mini("bell"), Tr.t("How do I get warnings?", "Cum primesc avertizări?"),
				Tr.t("⚙︎ › Alerts & behaviour › Notifications. So that they also come with the app closed, give the permissions too: ⚙︎ › Permissions.", "⚙︎ › Alerte & Comportament › Notificări. Ca să vină și cu aplicația închisă, dă și permisiunile: ⚙︎ › Permisiuni."));
		help.brief(Tr.t("Hold the phone's home screen and choose Widgets.", "Ține apăsat pe ecranul telefonului și alege Widgeturi."), "weather:home").entry(mini("widget"), Tr.t("How do I put the widget on the screen?", "Cum pun widgetul pe ecran?"),
				Tr.t("Hold the home screen › Widgets › Meteo Alarm. Drag it where you want; drag its edges to change the layout.", "Ține apăsat pe ecranul de pornire › Widgeturi › Meteo Alarm. Trage-l unde vrei; trage de margini ca să schimbi modelul."));
		help.brief(Tr.t("Turn on Farmer mode, then press ＋ on the Parcels page.", "Pornește Modul Fermier, apoi apasă ＋ pe pagina Parcele."), "farmer:plus").entry(mini("parcel"), Tr.t("How do I add a parcel?", "Cum adaug o parcelă?"),
				Tr.t("⚙︎ › Parcels, then the card with the map or ＋. Put the pin on the field and press Save. Then choose the crop and the sowing date.", "⚙︎ › Parcele, apoi cardul cu harta sau ＋. Pui acul pe teren și apeși Salvează. Apoi alegi cultura și data semănatului."));
		help.brief(Tr.t("The robot asks what you want to do.", "Robotul te întreabă ce vrei să faci."), "farmer:guide").entry(face(), Tr.t("The guide for the farmer", "Ghidul pentru fermier"),
				Tr.t("On the Farmer pages a robot asks what you want to do, takes you to the right window and, after you save, asks what else. Touch it to ask what a number means, where it comes from and when it was updated. Hold and drag to move it. “Stop the guide” in it, or ⚙︎ › Guide for the farmer, turns it off and on. It never writes anything itself: only you save.",
						"Pe paginile Fermierului un robot te întreabă ce vrei să faci, te duce la fereastra potrivită și, după ce salvezi, te întreabă ce mai dorești. Atinge-l ca să întrebi ce înseamnă o cifră, de unde vine și când s-a actualizat. Ține-l apăsat și trage ca să-l muți. „Oprește ghidul” din el, sau ⚙︎ › Ghid pentru fermier, îl oprește și îl pornește. Nu scrie niciodată nimic singur: salvezi doar tu.") + " " + Tr.t("It also greets you in the tutorials and when the farmer mode starts; touched in a tutorial it says goodbye. A few short hints show once for each screen.", "Te salută și în tutoriale și când pornește Modul Fermier; atins într-un tutorial, își ia rămas-bun. Câteva indicii scurte apar o singură dată pentru fiecare ecran.")
				+ " " + Tr.t("The button with the robot's face beside (?) calls the guide with a short tip.", "Butonul cu fața robotului de lângă (?) cheamă ghidul cu un sfat scurt.")
				+ " " + Tr.t("Its window looks like a small phone. When its place changes, the robot flies there and the phone opens again. Drag the robot to the other side to move the phone too.",
						"Fereastra lui arată ca un telefon mic. Când își schimbă locul, robotul zboară acolo și telefonul se deschide din nou. Trage robotul pe partea cealaltă ca să muți și telefonul.")
				+ " " + Tr.t("It takes the colour of your theme, shows the time and the battery, and is lower when it has little to say.", "Are culoarea temei tale, arată ora și bateria și e mai scundă când are puțin de spus.")
				+ " " + Tr.t("With your phone held sideways, “Edit parcel” has two columns; while the robot's phone is open, the page keeps to the other half of the screen.",
						"Cu telefonul tău ținut orizontal, „Editează parcela” are două coloane; cât e deschis telefonul robotului, pagina stă pe cealaltă jumătate a ecranului."));
		help.brief(Tr.t("Open the parcel and choose Treatment.", "Deschide parcela și alege Tratament."), "farmer:record").entry(line("spray"), Tr.t("How do I record a spraying?", "Cum notez un stropit?"),
				Tr.t("In the parcel's Statistics, under Record, press Treatment: the product, the type and the dose.", "În Statisticile parcelei, sub Înregistrează, apasă Tratament: produsul, tipul și doza."));
		help.brief(Tr.t("Check the internet, then pull the page down.", "Verifică internetul, apoi trage pagina în jos."), HelpPanel.READ).entry(mini("refresh"), Tr.t("What if it does not update?", "Ce fac dacă nu se actualizează?"),
				Tr.t("If it still does not update: ⚙︎ › Permissions › Run in the background › Allow. Then look for a new version: ⚙︎ › Update.", "Dacă tot nu se actualizează: ⚙︎ › Permisiuni › Rulare în fundal › Permite. Apoi caută o versiune nouă: ⚙︎ › Actualizare."));
		// Short texts (v2.80, Viorel 2026-11-07): one or two sentences per function.
		// v2.240 (Viorel 2026-11-30): the US and the EU texts only where the phone is (or in the hidden mode).
		boolean us = Region.showUS(this), eu = Region.showEU(this);
		help.group(Tr.t("Weather", "Vremea"));
		if (us) {
			help.section(Tr.t("United States", "Statele Unite"));
			help.brief(Tr.t("Miles and °F for towns in the US.", "Mile și °F pentru localitățile din SUA."), "weather:prefs").entry(mini("mph"), Tr.t("Imperial units", "Unități imperiale"), Tr.t("°F, mph, miles, inHg and the 12-hour clock for US towns.", "°F, mph, mile, inHg și ceasul de 12 ore pentru localitățile din SUA."));
			help.brief(Tr.t("Official US warnings, coloured by how serious they are.", "Avertizările oficiale din SUA, colorate după gravitate."), "weather:alerts").entry(mini("warn"), Tr.t("Weather alerts", "Avertizări meteo"), Tr.t("From the National Weather Service: Warning red, Watch orange, Advisory yellow.", "De la National Weather Service: Warning roșu, Watch portocaliu, Advisory galben."));
			help.brief(Tr.t("The clock shows the town's own time.", "Ceasul arată ora localității."), null).entry(mini("clock"), Tr.t("Local time", "Ora locală"), Tr.t("The clock and the hours show the town's local time.", "Ceasul și orele arată ora locală a localității."));
		}
		// v2.210 (Viorel): Help by function; each tab holds the function and its sub-functions.
		help.section(Tr.t("Main screen", "Ecran principal"));
		help.brief(Tr.t("The weather now is on top. Slide the page up to see more.", "Sus e vremea de acum. Trage pagina în sus ca să vezi mai mult."), "weather:now").entry(line("mainscreen"), Tr.t("The main screen", "Ecranul principal"), Tr.t("The page moves up and down under the glass at the top; the buttons and the battery float at the bottom. Sections: Next hours, Five-day forecast, Weather details.",
				"Pagina se mișcă sus-jos pe sub sticla de sus; butoanele și bateria plutesc jos. Secțiuni: Următoarele ore, Prognoza pe cinci zile, Detalii meteo.") + " " + Tr.t("In portrait the warning boxes stand on the page, above the temperature, and go up with it.", "În portret casetele de avertizare stau pe pagină, deasupra temperaturii, și urcă odată cu ea."));
		help.brief(Tr.t("Towns, location, brightness and theme.", "Localități, localizare, luminozitate și temă."), "weather:foot").entry(line("footbar"), Tr.t("Bottom buttons", "Butoanele de jos"), Tr.t("Their names show under them for 3 seconds when the screen opens, then only the buttons; pull the capsule up to see them again. The button that is on looks pressed, with a ring.",
				"Numele lor apar dedesubt 3 secunde la deschiderea ecranului, apoi rămân doar butoanele; tragi capsula în sus ca să le vezi din nou. Butonul pornit pare apăsat, cu un inel."));
		help.brief(Tr.t("A tap on it downloads the weather again.", "Atinge-l ca să descarci din nou vremea."), "weather:updated").entry(mini("refresh"), Tr.t("“Updated” button", "Butonul „actualizat”"), Tr.t("Floats over the page, at the right: in portrait under the towns' row, beside the warnings; in landscape under the clock.", "Plutește peste pagină, la dreapta: în portret sub rândul localităților, lângă avertizări; în peisaj sub ceas.") + " " + Tr.t("While updating its arrow turns, also as a small circle; then the time shows for 4 seconds and it folds into ⟳. A tap updates.", "În timpul actualizării săgeata se rotește, și când e doar un cerc; apoi ora apare 4 secunde și se strânge în ⟳. Atingerea actualizează."));
		help.brief(Tr.t("The next days, with their weather.", "Zilele următoare, cu vremea lor."), "weather:days").entry(line("5days"), Tr.t("Five-day forecast", "Prognoza pe cinci zile"), Tr.t("Tomorrow and the day after on top; under them days 3–5 move on by themselves every 3 seconds until you touch them. The Weather details row moves a little after 6 seconds. A tap on Tomorrow or the day after shows its bubble.",
				"Mâine și poimâine sus; dedesubt zilele 3–5 trec singure la 3 secunde până le atingi. Rândul Detalii meteo se mișcă puțin după 6 secunde. Atingerea casetei Mâine sau Poimâine îi arată bula."));
		help.brief(Tr.t("Sun, UV, wind and more. A tap explains a box.", "Soare, UV, vânt și altele. Atinge o casetă pentru explicații."), "weather:info").entry(mini("row"), Tr.t("The row of boxes at the bottom", "Rândul de casete de jos"), Tr.t("Sun / Moon, UV, Pollen, Humidity, Air quality, Pressure, Wind, Visibility, Compass. A tap on any box (also the hours and the days) shows its value on top and the explanations under it.",
				"Soare / Lună, UV, Polen, Umiditate, Calitatea aerului, Presiune, Vânt, Vizibilitate, Busolă. Atingerea oricărei casete (și a orelor și zilelor) arată valoarea sus și explicațiile dedesubt."));
		help.brief(Tr.t("The two best daylight hours to go out.", "Cele mai bune două ore de stat afară."), "weather:hours").entry(line("besthours"), Tr.t("Best hours outside", "Cele mai bune ore afară"), Tr.t("In the precipitation chart's bubble: the two daylight hours with the least rain and wind and the mildest temperature.", "În bula graficului de precipitații: cele două ore pe lumină cu cea mai puțină ploaie și vânt și temperatura cea mai plăcută."));
		help.brief(Tr.t("A tap shows the rain hour by hour.", "Atinge-l ca să vezi ploaia oră cu oră."), "weather:hours").entry(mini("chart"), Tr.t("Precipitation chart", "Graficul de precipitații"), Tr.t("A tap on the precipitation chart or on a 4-hour box shows each hour's chance and amount (mm), then explains the chart.",
				"Atingerea graficului de precipitații sau a unei casete de 4 ore arată probabilitatea și cantitatea (mm) pentru fiecare oră, apoi explică graficul."));
		help.brief(Tr.t("Slide a row with your finger to see the rest.", "Trage rândul cu degetul ca să vezi restul."), "weather:hours").entry(mini("swipe"), Tr.t("Left / right on the boxes", "Stânga / dreapta pe casete"), Tr.t("The rows of boxes follow the finger.", "Rândurile de casete urmează degetul."));
		help.brief(Tr.t("Pull the page down to refresh the weather.", "Trage pagina în jos ca să actualizezi vremea."), "weather:updated").entry(mini("pull"), Tr.t("Pull down", "Trage în jos"), Tr.t("Refreshes the weather; a tap on “updated” does the same.", "Reîmprospătează vremea; la fel și atingerea capsulei „actualizat”."));
		help.brief(Tr.t("A round button shows its name when tapped.", "Un buton rotund își arată numele la atingere."), "weather:foot").entry(line("names"), Tr.t("Button names", "Numele butoanelor"), Tr.t("A round button that stays on the screen when tapped shows its name in a small bubble for about 1.5 seconds.",
				"Un buton rotund care rămâne pe ecran după atingere își arată numele într-o bulă mică, cam 1,5 secunde."));
		help.brief(Tr.t("The icons move for a few seconds, then stay still.", "Iconurile se mișcă puțin, apoi stau pe loc."), "weather:prefs").entry(mini("wxicon"), Tr.t("Weather icons", "Iconurile vremii"), Tr.t("In the theme's colours; all of them move for 3 seconds when the screen opens, after every refresh or when the weather changes, on the widgets too.",
				"În culorile temei; toate se mișcă 3 secunde când se deschide ecranul, după fiecare reîmprospătare sau când se schimbă vremea, și pe widget-uri."));
		help.brief(Tr.t("It points where the wind is blowing.", "Arată încotro bate vântul."), "weather:now").entry(mini("compass"), Tr.t("Wind arrow", "Săgeata vântului"), Tr.t("Shows where the wind blows, turned with the phone.", "Arată încotro bate vântul, rotită după telefon."));
		help.brief(Tr.t("Shows if you have Wi-Fi or mobile data.", "Arată dacă ai Wi-Fi sau date mobile."), "weather:updated").entry(mini("wifi"), Tr.t("Connection", "Conexiune"), Tr.t("Next to the clock: Wi-Fi (arcs) or mobile data (bars); the full arcs or bars show the signal, the small text the kind (6 = Wi-Fi 6, 5G…). Another network: a globe; struck through without internet.",
				"Lângă ceas: Wi-Fi (arce) sau date mobile (bare); arcele sau barele pline arată semnalul, textul mic tipul (6 = Wi-Fi 6, 5G…). Altă rețea: glob; tăiat când nu ai internet."));
		help.brief(Tr.t("The clock and the date sit next to the camera.", "Ceasul și data stau lângă cameră."), null).entry(mini("camera"), Tr.t("Camera band", "Banda camerei"), Tr.t("In portrait, on phones with the camera in the screen (Android 9+), the clock, the connection and the date sit next to the camera; the town gets the whole row.",
				"În portret, pe telefoanele cu camera în ecran (Android 9+), ceasul, conexiunea și data stau lângă cameră; localitatea are tot rândul.")
				+ " " + Tr.t("The same band shows over Parcels and the earthquake screen; the Export, Import and Log windows leave the main screen's band in sight.",
						"Aceeași bandă apare și peste Parcele și ecranul cutremurului; ferestrele Export, Import și Jurnal lasă banda ecranului principal la vedere.")
				+ " " + Tr.t("On a phone held upright, every page has this same top line (day, connection, clock): Parcels, Statistics, Towns and Log too.",
						"Pe un telefon ținut vertical, fiecare pagină are aceeași linie de sus (ziua, conexiunea, ceasul): și Parcele, Statistici, Localități și Jurnal."));
		help.brief(Tr.t("The Aa button makes the text larger or smaller.", "Butonul Aa mărește sau micșorează textul."), null).entry(mini("textsize"), Tr.t("Text size", "Mărimea textului"), Tr.t("The Aa button on the pages shows the text-size bar.", "Butonul Aa de pe pagini arată bara de mărime a textului."));
		help.brief(Tr.t("With the screen off, the app closes by itself.", "Cu ecranul stins, aplicația se închide singură."), null).entry(mini("sleep"), Tr.t("Screen off", "Ecran stins"), Tr.t("With the phone's screen off, the app's windows close after 3 seconds and the app after 10.", "Cu ecranul telefonului stins, ferestrele aplicației se închid după 3 secunde, iar aplicația după 10."));
		help.section(Tr.t("Towns", "Localități"));
		help.brief(Tr.t("The button with houses opens your towns.", "Butonul cu case deschide localitățile tale."), "weather:towns").entry(mini("city"), Tr.t("Towns button", "Butonul Localități"), Tr.t("The round button with the houses icon: in portrait at the right of the town's name, in landscape on the top band, before its corner. It opens the list of towns.",
				"Butonul rotund cu iconul cu case: în portret în dreapta numelui localității, în peisaj pe banda de sus, înainte de colț. Deschide lista localităților."));
		help.brief(Tr.t("Add, order, rename or delete your towns.", "Adaugă, ordonează, redenumește sau șterge localități."), "weather:towns").entry(mini("city"), Tr.t("Towns", "Localități"), Tr.t("Opens the list of towns; each has its own main screen, in the list's order (the first one: widgets and notices). Magnifier: the map with the search (your country first), Add; a tap on the town's name shows the forecast. A long press on a town or the move sign at the top opens the editing: tick towns, drag the move sign of a card up or down, Label (Home, Farm or your own name) and Delete (never the last town).",
				"Deschide lista localităților; fiecare are ecranul ei principal, în ordinea din listă (prima: widget-uri și notificări). Lupa: harta cu căutarea (întâi țara ta), Adaugă; atingerea numelui localității arată prognoza. Apăsarea lungă pe o localitate sau semnul de mutare de sus deschide editarea: bifezi localități, tragi în sus sau în jos de semnul de mutare al unui card, Etichetă (Acasă, Fermă sau un nume al tău) și Șterge (niciodată ultima localitate).") + " " + Tr.t("Keep your finger down while you drag: the card passes over as many places as you want; it is saved when you lift your finger, and Back puts it where it was.", "Cât ții degetul jos, caseta trece peste oricâte locuri vrei; se salvează când ridici degetul, iar „Înapoi” o pune la loc.") + " " + Tr.t("Hold a card and drag it to move it at once; hold it and lift your finger without dragging to select it. Done ends the selection.", "Ții apăsat pe o casetă și o tragi ca s-o muți direct; dacă ridici degetul fără să tragi, o selectezi. „Gata” încheie selecția."));
		help.brief(Tr.t("Choose the country, then write the town's name.", "Alege țara, apoi scrie numele localității."), "weather:towns").entry(line("countries"), Tr.t("Other countries", "Alte țări"), Tr.t("On the search map, EU / US changes the continent; under it you choose the country (IT) or the state (TX). The map goes to the capital. Write the name in the app's language or in the local one; for 5 seconds you see how it is written there.",
				"Pe harta de căutare, EU / US schimbă continentul; sub el alegi țara (IT) sau statul (TX). Harta merge la capitală. Scrie numele în limba aplicației sau în cea locală; 5 secunde vezi cum se scrie acolo."
				+ " " + Tr.t("The towns and villages of Europe and the US are in the app (Overture Maps, OpenStreetMap); when you choose a country, only its smaller localities are downloaded. A wrong name gets suggestions.", "Orașele și satele din Europa și SUA sunt în aplicație (Overture Maps, OpenStreetMap); la alegerea țării se descarcă doar localitățile mici. La un nume greșit primești sugestii.") + " " + Tr.t("A download shows its percentage, goes on outside the app with a notification and starts again by itself when the internet is back.", "Descărcarea arată procentul, continuă și în afara aplicației, cu o notificare, și se reia singură când revine internetul.")));
		help.brief(Tr.t("Keep a town's map on the phone, for when there is no internet.", "Păstrează harta unei localități în telefon, pentru când nu ai internet."), "navigation:zone").entry(line("offmap"), Tr.t("Map without internet", "Harta fără internet"), Tr.t("When you add a town of another country, the app asks if it may download its streets, the region's map and the country's localities. Without internet you see your position on the drawn map and the direction to the nearest locality, in a straight line. They are deleted with the town.",
				"Când adaugi o localitate din altă țară, aplicația întreabă dacă descarcă străzile ei, harta regiunii și localitățile țării. Fără internet îți vezi poziția pe harta desenată și direcția spre cea mai apropiată localitate, în linie dreaptă. Se șterg odată cu localitatea."));
		help.brief(Tr.t("Your own towns stay until you delete them.", "Localitățile tale rămân până le ștergi tu."), "weather:towns").entry(mini("city"), Tr.t("Towns that stay", "Localități care rămân"), Tr.t("The first town is always the one you are in. The towns you added and those where you spent 24 hours in all stay in the list; only you delete them.",
				"Prima localitate e mereu cea în care te afli. Localitățile adăugate de tine și cele în care ai stat în total 24 de ore rămân în listă; doar tu le ștergi."));
		help.brief(Tr.t("Download a country's towns before a trip.", "Descarcă localitățile unei țări înainte de drum."), "weather:menu").entry(line("townlist"), Tr.t("Town lists", "Liste de localități"), Tr.t("⚙︎ › Locations › Town lists: the countries whose lists are on the phone. Check now reads GitHub at once and says what changed. Add a country downloads a list before a trip; the bin deletes it (your saved towns stay). A list that came by itself on arrival is deleted after 60 days without use; the switch turns that download off.",
				"⚙︎ › Locații › Liste de localități: țările ale căror liste sunt în telefon. Verifică acum citește GitHub pe loc și spune ce s-a schimbat. Adaugă o țară descarcă o listă înainte de drum; coșul o șterge (localitățile tale salvate rămân). O listă venită singură la sosire se șterge după 60 de zile fără folosire; comutatorul oprește acea descărcare."));
		help.brief(Tr.t("The same towns, also at the top of the settings.", "Aceleași localități, și sus în Setări."), "weather:menu").entry(mini("city"), Tr.t("Towns in ⚙︎", "Localități în ⚙︎"), Tr.t("The first card of ⚙︎ (with farmer mode: Towns & Parcels, the Parcels in it too). One row with the town shown; ▾ opens the other towns with a main screen. Unticking a star deletes the town and its screen (while 2 or more are left; the last one is grey and stays). The Towns row above it opens the list; on its map, County ▾ searches in one county.",
				"Prima casetă din ⚙︎ (cu modul fermier: Localități & Parcele, cu Parcele în ea). Un rând cu localitatea afișată; ▾ deschide celelalte localități cu ecran principal. Debifarea unei stele șterge localitatea și ecranul ei (cât rămân 2 sau mai multe; ultima e gri și rămâne). Rândul Localități de deasupra deschide lista; pe harta ei, Județ ▾ caută într-un singur județ."));
		help.brief(Tr.t("Slide sideways to go to the next town.", "Glisează în lateral pentru localitatea următoare."), "weather:now").entry(mini("swipe"), Tr.t("Left / right on the weather now", "Stânga / dreapta pe vremea de acum"), Tr.t("The next or the previous town of the list (then the parcels); the dots show where you are. With 2 or more towns their tabs show under the name (in farmer mode also the parcels). On another town, a tap on its name opens the list.",
				"Localitatea următoare sau anterioară din listă (apoi parcelele); punctele arată unde ești. Cu 2 sau mai multe localități, filele lor apar sub nume (în modul fermier și parcelele). Pe altă localitate, atingerea numelui deschide lista."));
		help.brief(Tr.t("It looks for your position once.", "Caută o dată poziția ta."), "weather:towns").entry(mini("tap"), Tr.t("Tap on the town's name", "Atingerea numelui localității"), Tr.t("Looks once with the GPS.", "Caută o dată poziția cu GPS-ul."));
		help.brief(Tr.t("When on, the weather follows you.", "Pornită, vremea te urmează."), "weather:foot").entry(mini("locate"), Tr.t("Location", "Localizare"), Tr.t("Each tap looks for where you are and keeps automatic location on (it is turned off only in Settings); it shows the weather where you are; while the app is open it follows you like the compass and changes the town when you get to another one. A village you pass through joins its county's list; it goes after 7 days without passing there and stays if you pass there often (3 days in 2 weeks). The compass shows the villages too. In another country or US state, the small localities are downloaded once, the first time you are there with internet.",
				"Fiecare atingere caută unde ești și lasă localizarea automată pornită (se oprește doar din Setări); arată vremea unde ești; cât aplicația e deschisă te urmărește ca busola și schimbă localitatea când ajungi în alta. Satul prin care treci intră în lista județului; dispare după 7 zile fără să mai treci pe acolo și rămâne dacă treci des (3 zile în 2 săptămâni). Busola arată și satele. În altă țară sau alt stat din SUA, localitățile mici se descarcă o singură dată, prima dată când ești acolo cu internet."));
		help.brief(Tr.t("Turned off only from here.", "Se oprește doar de aici."), "weather:foot").entry(mini("autoloc"), Tr.t("Auto location", "Localizare auto"), Tr.t("Turns automatic location on or off. The location button only looks for where you are.", "Pornește sau oprește localizarea automată. Butonul de localizare doar caută unde ești."));
		help.brief(Tr.t("One tab for your town and one for each parcel.", "O filă pentru localitate și câte una pentru fiecare parcelă."), "weather:now").entry(mini("pages"), Tr.t("Main screens", "Ecrane principale"), Tr.t("Tabs under the name (in landscape at the bottom): the town and one per parcel; a tap or a sideways slide changes the screen, + opens a new parcel's box.",
				"Tab-urile de sub nume (în peisaj, jos): localitatea și câte unul pentru fiecare parcelă; atingerea sau glisarea în lateral schimbă ecranul, + deschide caseta unei parcele noi.")
				+ " " + Tr.t("When they do not all fit, the row moves on by one every 3 seconds; a finger on it stops it for a while.", "Când nu încap toate, rândul trece singur la următorul la 3 secunde; un deget pe el îl oprește puțin."));
		help.section(Tr.t("Weather map", "Hartă meteo"));
		help.brief(Tr.t("A map with clouds, temperatures or rain.", "O hartă cu nori, temperaturi sau ploi."), "weather:map").steps(mini("map"), Tr.t("Weather map", "Hartă meteo"), Tr.t("At the end of the main screen (in landscape on the sheet with the boxes): OpenStreetMap at street level round the exact place of the screen's town (GPS for the first one) or, on a parcel's screen, the parcel with its outline; the layer see-through. The map stays still; data: Open-Meteo.",
				"La sfârșitul ecranului principal (în peisaj pe foaia cu casetele): OpenStreetMap la nivel de stradă, pe locul exact al localității ecranului (GPS pentru prima) sau, pe ecranul unei parcele, parcela cu conturul ei; stratul transparent. Harta stă pe loc; date: Open-Meteo."),
				new android.graphics.Bitmap[] { mini("layers"), mini("locate"), mini("chart"), mini("play") },
				new String[] { Tr.t("Layers", "Straturi"), Tr.t("Your position", "Poziția ta"), Tr.t("Legend", "Legenda"), Tr.t("Hours", "Orele") },
				new String[] { Tr.t("A column at the left, as on the Parcels map: folded it shows the view (Map or Satellite), the layer that is on (with a ring) and ⌄; a tap opens it. Clouds, Temperatures and Rain (Snow when it snows), one at a time; a tap on the one that is on turns it off. Rain is grey when it does not rain near now nor in the next 2 hours.", "O coloană în stânga, ca pe harta Parcele: strânsă arată vederea (Hartă sau Satelit), stratul pornit (cu inel) și ⌄; atinsă se deschide. Nori, Temperaturi și Ploi (Zăpadă când ninge), câte unul; atingerea celui pornit îl oprește. Ploi e gri când nu plouă în zonă acum și nici în următoarele 2 ore.")
								+ " " + Tr.t("A choice, ⌃ or 5 seconds without a touch fold it.", "Alegerea, ⌃ sau 5 secunde fără atingere o strâng."),
						Tr.t("The blue dot is the phone, with the circle of its accuracy (and its age, if older than 10 minutes). On the located town the map is centred on it; the round button centres it on you or back on the town.", "Punctul albastru e telefonul, cu cercul preciziei (și vechimea, dacă e mai veche de 10 minute). Pe localitatea găsită, harta e centrată pe el; butonul rotund o centrează pe tine sau înapoi pe localitate."),
						Tr.t("The layer's time and the range on the map, framed on the colour bar.", "Ora stratului și intervalul de pe hartă, încadrat pe bara de culori.") + " "
								+ Tr.t("The legend and the hours stand in one row at the bottom of the map, with the same rounded corners as the other boxes. They stay folded to a thin line; a tap on it opens them for a few seconds.", "Legenda și orele stau pe un rând jos pe hartă, cu aceleași colțuri rotunjite ca celelalte casete. Stau strânse într-o linie subțire; atingerea ei le deschide câteva secunde."),
						Tr.t("▶, in the theme's colour, opens both boxes and plays the hours one by one: 6 before and 6 after the moment you press it (older hours are downloaded again first). After one pass they fold back. The same on every map.", "▶, în culoarea temei, deschide ambele casete și redă orele una după alta: 6 dinainte și 6 de după momentul în care îl apeși (orele vechi se descarcă întâi din nou). După o trecere se strâng la loc. La fel pe toate hărțile.") });
		help.brief(Tr.t("Move it with one finger, zoom with two.", "O muți cu un deget, o mărești cu două."), "weather:map").entry(mini("map"), Tr.t("The map", "Harta"), Tr.t("Towns and earthquakes: a plain light map (Esri) with the names written big; parcels and the weather map: OpenStreetMap. The big names: Romania and the countries whose localities are on the phone. Move it with one finger, zoom with two.",
				"Localități și cutremure: o hartă simplă și luminoasă (Esri), cu numele scrise mare; parcele și harta meteo: OpenStreetMap. Numele mari: România și țările ale căror localități sunt în telefon. O muți cu un deget, o mărești cu două."));
		help.brief(Tr.t("The other maps work the same way.", "Celelalte hărți merg la fel."), "weather:map").entry(mini("map"), Tr.t("Other maps", "Celelalte hărți"), Tr.t("The Parcels, search and earthquake maps show your blue dot too; ⌖ centres the map on you, ≡ chooses Map or Satellite and a weather layer. With a layer on, the legend and ▶ work as on the weather map.",
				"Hărțile Parcele, căutare și cutremur arată și ele punctul tău albastru; ⌖ centrează harta pe tine, ≡ alege Hartă sau Satelit și un strat meteo. Cu un strat pornit, legenda și ▶ merg ca pe harta meteo.")
				+ " " + Tr.t("The legend and the hours stand in one row at the bottom of the map, as wide in landscape as in portrait.", "Legenda și orele stau pe un rând jos pe hartă, la fel de late în peisaj ca în portret."));
		help.group(Tr.t("Warnings", "Avertizări"));
		help.section(Tr.t("Warnings & Earthquakes", "Avertizări & Cutremure"));
		help.brief(Tr.t("The warnings are under the town. A tap shows details.", "Avertizările sunt sub localitate. Atinge-le pentru detalii."), "weather:alerts").entry(mini("roll"), Tr.t("Warnings and earthquake", "Avertizări și cutremur"), Tr.t("One row under the town: the earthquake, then the warnings by colour. A tap shows the values (gusts, amounts, temperatures) on top, then the details.",
				"Un rând sub localitate: cutremurul, apoi avertizările pe culori. Atingerea arată sus valorile (rafale, cantități, temperaturi), apoi detaliile.")
				+ " " + Tr.t("In landscape each warning box takes half the row.", "În peisaj, fiecare casetă de avertizare ocupă jumătate din rând.")
				+ " " + Tr.t("If MeteoAlarm does not answer, the last good warnings stay and are asked again in 3 minutes.", "Dacă MeteoAlarm nu răspunde, rămân ultimele avertizări bune și se cer din nou la 3 minute."));
		if (eu) help.brief(Tr.t("Blue boxes about frost, fog or wind. They are not official.", "Casete albastre despre brumă, ceață sau vânt. Nu sunt oficiale."), "weather:alerts").entry(mini("info"), Tr.t("Information boxes", "Casete de informare"), Tr.t("Blue INFORMATION boxes after the warnings: frost, freeze (spring and autumn), fog, freezing rain, strong wind in the next 24 hours. Worked out by the app from the forecast; not official. They also come as a notification of their own.",
				"Casetele albastre INFORMARE, după avertizări: brumă, îngheț (primăvara și toamna), ceață, polei, vânt tare în următoarele 24 de ore. Calculate de aplicație din prognoză; nu sunt oficiale. Vin și ca notificare separată."));
		help.brief(Tr.t("It appears when there was an earthquake in the last day.", "Apare când a fost un cutremur în ultima zi."), "weather:alerts").entry(mini("quakebox"), Tr.t("Earthquake box", "Caseta Cutremur"), (us && !eu ? Tr.t("One box for each earthquake of the last 24 hours within 300 miles (USGS), the newest first.", "Câte o casetă pentru fiecare cutremur din ultimele 24 de ore, pe o rază de 300 de mile (USGS), cel mai nou primul.")
				: Tr.t("One box for each earthquake of the last 24 hours in your country, the newest first, and how it was likely felt (EMSC and the country's institute).", "Câte o casetă pentru fiecare cutremur din ultimele 24 de ore din țara ta, cel mai nou primul, și cum s-a simțit probabil (EMSC și institutul țării).")) + " " + Tr.t("The stripe at the left has the colour of the map zone your town is in; brown outside the zones.", "Banda din stânga are culoarea zonei de pe hartă în care e localitatea ta; maro în afara zonelor."));
		help.brief(Tr.t("On a day with an earthquake, it opens the list.", "În ziua cu un cutremur, deschide lista."), "weather:alerts").entry(mini("quake"), Tr.t("“Earthquake” button", "Butonul „Cutremur”"), Tr.t("Floats at the left, on the row of the “updated” button: only on a day with an earthquake in your country, or one from another country probably felt in your town; it goes at the end of the day. It shows its name and shakes as long as “updated” shows its time, then stays round. A tap opens ⚙︎ › Earthquakes.",
				"Plutește în stânga, pe rândul butonului „actualizat”: doar în ziua cu un cutremur în țara ta sau unul din altă țară resimțit probabil în localitatea ta; dispare la sfârșitul zilei. Își arată numele și tremură cât timp „actualizat” arată ora, apoi rămâne rotund. Atingerea deschide ⚙︎ › Cutremure."));
		help.brief(Tr.t("The list stays saved, even without internet.", "Lista rămâne salvată, și fără internet."), "weather:alerts").entry(mini("quake"), Tr.t("Earthquakes", "Cutremure"), Tr.t("The page shows the saved lists at once; if the server does not answer, the last good list stays.", "Pagina arată imediat listele salvate; dacă serverul nu răspunde, rămâne ultima listă bună."));
		help.brief(Tr.t("A tap on an earthquake shows the map and details.", "Atinge un cutremur ca să vezi harta și detaliile."), "weather:alerts").entry(mini("quake"), Tr.t("Earthquake information", "Informații cutremur"), Tr.t("A tap on the Earthquake box opens its information in the main screen (portrait under Feels like, landscape at the left): the map, under it the felt zones and the value's history, then the details; ‹ closes it.",
				"Atingerea casetei Cutremur deschide informațiile în ecranul principal (în portret sub Resimțit, în peisaj în stânga): harta, sub ea zonele resimțite și istoricul valorii, apoi detaliile; ‹ le închide.")
				+ " " + Tr.t("The coloured square or the map opens it on the whole screen.", "Pătratul colorat sau harta le deschid pe tot ecranul.")
				+ " " + Tr.t("⚙︎ › Earthquakes: a tap on a quake's square or title opens it on the whole screen; in landscape the map at the left, the information at the right.", "⚙︎ › Cutremure: atingerea pătratului sau a titlului unui cutremur îl deschide pe tot ecranul; în peisaj harta în stânga, informațiile în dreapta.")
				+ " " + Tr.t("On the whole screen: ☀ shows the brightness bar.", "Pe tot ecranul: ☀ arată bara de luminozitate.")
				+ " " + Tr.t("The square's colour shows the magnitude: green under 3, yellow, amber, orange to red from 5.", "Culoarea pătratului arată magnitudinea: verde sub 3, galben, chihlimbar, portocaliu spre roșu de la 5.")
				+ (eu ? " " + Tr.t("In Romania, ↻ INFP asks for the official value again.", "În România, ↻ INFP cere din nou valoarea oficială.") : "")
				+ " " + Tr.t("The Earthquakes page opens at once with the last saved lists; ↻ turns while they update.", "Pagina Cutremure se deschide imediat cu ultimele liste salvate; ↻ se rotește cât timp se actualizează.")
				+ (eu ? " " + Tr.t("Romania, France, Italy, the Netherlands, Switzerland, Greece: the country's institute first, EMSC second.", "România, Franța, Italia, Olanda, Elveția, Grecia: întâi institutul țării, apoi EMSC.") + " " + Tr.t("In Romania, the quakes around the country also get INFP's value (from infp.ro).", "În România, și cutremurele din jurul țării primesc valoarea INFP (de pe infp.ro).") : ""));
		help.brief(Tr.t("Recent earthquakes around you, with notifications.", "Cutremurele recente din jur, cu notificări."), "weather:alerts").entry(mini("quake"), Tr.t("Earthquakes", "Cutremure"), Tr.t("⚙︎ › Alerts & behaviour, the first row, shown while Notifications is on: the page of the recent earthquakes around. Notifications also brings the earthquakes within 300 km of your place, checked every 10 minutes, also at night with the screen off; a revised magnitude updates the notice.",
				"⚙︎ › Alerte & Comportament, primul rând, afișat cât timp Notificări e pornit: pagina cutremurelor recente din jur. Notificări aduce și cutremurele pe o rază de 300 km de locul tău, verificate la 10 minute, și noaptea cu ecranul stins; o magnitudine revizuită actualizează notificarea.") + " " + Tr.t("The page is of the town of the screen shown.", "Pagina e a localității ecranului afișat."));
		if (us) help.brief(Tr.t("Notifications about tornado warnings for your town.", "Notificări pentru avertizările de tornadă."), "weather:alerts").entry(mini("tornado"), Tr.t("Tornadoes", "Tornade"), Tr.t("The switch: notifications of the tornado warnings for your town (NWS). Under it, the alerts and reports around and what to do.",
				"Comutatorul: notificări pentru avertizările de tornadă ale localității tale (NWS). Sub el, alertele și raportările din jur și ce faci.") + " " + Tr.t("The page is of the town of the screen shown.", "Pagina e a localității ecranului afișat."));
		// v2.250 (Viorel 30.11): Help by screens: notifications and permissions together; the compass on its own.
		help.section(Tr.t("Notifications", "Notificări"));
		help.brief(Tr.t("Rain, snow, warnings and earthquakes, on your phone.", "Ploaie, ninsoare, avertizări și cutremure, direct pe telefon."), "weather:bell").entry(mini("bell"), Tr.t("Notifications", "Notificări"), Tr.t("Rain or snow within the hour, after 8 pm rain or snow tomorrow, new warnings and earthquakes, each only once.", "Ploaie sau ninsoare în următoarea oră, după ora 20 ploaie sau ninsoare mâine, avertizări noi și cutremure, fiecare o singură dată.")
				+ " " + Tr.t("With Auto location on, they are for the place where you are, also with the app closed (Permissions › Allow all the time).", "Cu Localizare auto pornită, sunt pentru locul unde ești, și cu aplicația închisă (Permisiuni › Permite tot timpul).")
				+ " " + Tr.t("Also a new version of the app, if there is one (checked every day for 2 weeks after an update, then once in 7 days).", "Și o versiune nouă a aplicației, dacă există (verificată zilnic 2 săptămâni după o actualizare, apoi o dată la 7 zile).")
				+ " " + Tr.t("Each kind has its own channel in the phone's settings (Weather warnings, Rain, snow and information, Earthquakes, Farmer mode: parcels, App updates), so you can turn one off and keep the others.",
						"Fiecare fel are canalul lui în setările telefonului (Avertizări meteo, Ploaie, ninsoare și informări, Cutremure, Mod Fermier: parcele, Actualizări aplicație), așa că poți opri unul și le păstrezi pe celelalte."));
		help.brief(Tr.t("A quiet notice in the morning, with the day's weather.", "O notificare discretă dimineața, cu vremea zilei."), "weather:bell").entry(mini("normal"), Tr.t("Morning summary", "Rezumat de dimineață"), Tr.t("Part of the notifications: once a morning (6–10) a quiet notice with today's high and low, rain, the best hours outside and, when the pressure or the temperature changes fast, a biometeo note (for guidance only). It can be muted in the phone's notification settings.",
				"Face parte din notificări: o dată dimineața (6–10) o notificare discretă cu maxima și minima de azi, ploaia, cele mai bune ore afară și, când presiunea sau temperatura se schimbă brusc, o notă biometeo (orientativă). Se poate opri din setările de notificări ale telefonului."));
		help.brief(Tr.t("The permissions the app needs, on one page.", "Permisiunile de care are nevoie aplicația, pe o pagină."), null).entry(line("shield"), Tr.t("Before you start", "Înainte să începi"), Tr.t("At the first start and after an update, while something is missing: Location, Notifications and Run in the background on one page, each with Allow; Allow all asks them one after another.",
				"La prima pornire și după o actualizare, cât timp lipsește ceva: Localizare, Notificări și Rulare în fundal pe o pagină, fiecare cu Permite; Permite tot le cere pe rând.")
				+ " " + Tr.t("⚙︎ › Notifications › Permissions opens this page at any time.", "⚙︎ › Notificări › Permisiuni deschide oricând această pagină."));
		help.group(Tr.t("Farmer", "Fermier"));
		help.section(Tr.t("Farmer mode", "Mod Fermier"));
		help.brief(Tr.t("It adds parcels and farm data. Turn it on in the settings.", "Adaugă parcele și date pentru fermă. Îl pornești din Setări."), "farmer:farmer").entry(mini("farm"), Tr.t("Farmer mode / Normal mode", "Mod Fermier / Mod Normal"), Tr.t("Farmer in ⚙︎ › System & support turns it on or off (full while on); the leaf button next to the buttons turns it off. Each hour is one wide box with its weather and its rain. Picking another town keeps farmer mode.",
				"Fermier din ⚙︎ › Sistem & Suport îl pornește sau îl oprește (plin cât e pornit); butonul cu frunză de lângă butoane îl oprește. Fiecare oră e o casetă lată, cu vremea și ploaia. Alegerea altei localități păstrează modul fermier.") + " " + Tr.t("The wide boxes only on a parcel's screen; the town's screen stays as in normal mode.", "Casetele late și rândul de ploaie doar pe ecranul parcelei; ecranul localității rămâne ca în modul normal."));
		help.brief(Tr.t("It says if this is a good time to spray.", "Îți spune dacă e momentul bun de stropit."), "farmer:see").entry(line("signal"), Tr.t("Operational status", "Status operațional"), Tr.t("On a parcel's screen, only when needed: the verdict for spraying (red, yellow, green), the main reason with its limit and the risks of the next 24 hours. On top, the crop and its sowing date; with a crop the verdict also takes drop drying (ΔT) and its disease into account. A tap shows the next good window.",
				"Pe ecranul parcelei, doar când e nevoie: verdictul pentru stropit (roșu, galben, verde), motivul principal cu pragul lui și riscurile următoarelor 24 de ore. Sus, cultura și data semănatului; cu o cultură, verdictul ține cont și de uscarea picăturilor (ΔT) și de boala ei. Atingerea arată următoarea fereastră bună."));
		help.brief(Tr.t("The weather, soil and risks of one parcel.", "Vremea, solul și riscurile unei parcele."), "farmer:see").entry(line("parcelscreen"), Tr.t("A parcel's screen", "Ecranul parcelei"), Tr.t("Statistics · PDF under the status, 1 Hourly weather, the five days, 2 Soil and crops, 3 Risks and reports, 4 Weather details.",
				"Statistică · PDF sub status, 1 Vremea pe ore, cele cinci zile, 2 Starea solului și culturi, 3 Riscuri și rapoarte, 4 Detalii meteo."));
		help.brief(Tr.t("A tap shows the hour's details.", "Atinge o oră ca să vezi detaliile."), "weather:hours").entry(mini("hours"), Tr.t("Hour boxes", "Casetele orare"), Tr.t("A tap shows the hour's details: temperature, wind and its direction, humidity, rain, soil.",
				"Atingerea arată detaliile orei: temperatura, vântul și direcția lui, umiditatea, ploaia, solul."));
		help.brief(Tr.t("An estimate of the water held in the soil.", "O estimare a apei din sol."), "farmer:reserve").entry(mini("soil"), Tr.t("Water in the soil", "Apa în sol"), Tr.t("The water held now in the soil's 3–9 cm layer and its change in 24 hours; a tap shows the hours with precipitation. An Open-Meteo estimate.",
				"Apa reținută acum în stratul de sol de 3–9 cm și schimbarea ei în 24 de ore; atingerea arată orele cu precipitații. Estimare Open-Meteo."));
		help.brief(Tr.t("Spraying, water, storms and degree days.", "Stropit, apă, furtuni și grade-zile."), "farmer:see").entry(mini("grid4"), Tr.t("Farmer boxes", "Casetele fermierului"), Tr.t("After Water in the soil: SPRAYING (wind, rain, heat), WATER BALANCE (rain minus evaporation, 7 days), STORMS, GROWING DEGREES, 16 DAYS. A tap explains each one.",
				"După Apa în sol: STROPIT (vânt, ploaie, căldură), BILANȚ APĂ (ploaie minus evaporare, 7 zile), FURTUNI, GRADE-ZILE, 16 ZILE. Atingerea explică fiecare casetă."));
		if (us) help.brief(Tr.t("Extra official data for US towns.", "Date oficiale în plus pentru SUA."), "farmer:see").entry(mini("us"), Tr.t("Farmer boxes in the US", "Casetele fermierului în SUA"), Tr.t("For a US town also: NWS (official forecast), DROUGHT (US Drought Monitor), FIRE and HAIL (reports within 50 km).",
				"Pentru o localitate din SUA în plus: NWS (prognoza oficială), SECETĂ (US Drought Monitor), INCENDIU și GRINDINĂ (rapoarte pe 50 km)."));
		// v2.280 (Viorel 01.12): the Parcels page, the parcel's crops, the split and the records.
		help.brief(Tr.t("All your parcels. ＋ adds a new one.", "Toate parcelele tale. Cu ＋ adaugi una nouă."), "farmer:plus").steps(mini("parcel"), Tr.t("Parcels page", "Pagina Parcele"), Tr.t("⚙︎ › Parcels opens the list of parcels, like Towns. Each card: name, area, subparcels, the crops, the temperature, the parcel's shape behind and, at the top right, a small bar like a traffic light: green spray, yellow take care, red do not spray.",
				"⚙︎ › Parcele deschide lista parcelelor, ca la Localități. Fiecare casetă: nume, suprafață, subparcele, culturile, temperatura, forma parcelei în fundal și, sus în dreapta, o bară mică ca un semafor: verde stropești, galben cu grijă, roșu nu stropi.") + " " + Tr.t("In landscape the parcels are in two columns.", "În peisaj, parcelele sunt pe două coloane."),
				new android.graphics.Bitmap[] { glyph("plus"), mini("map"), glyph("bin"), mini("pages"), mini("transfer"), mini("tap") },
				new String[] {
						Tr.t("＋ adds a parcel on the map.", "＋ adaugă o parcelă pe hartă."),
						Tr.t("The map shows all the parcels (see Parcels below).", "Harta arată toate parcelele (vezi Parcele mai jos)."),
						Tr.t("The bin keeps deleted parcels 15 days; its red dot counts them.", "Coșul păstrează parcelele șterse 15 zile; bulina roșie le numără."),
						Tr.t("The move sign, or a long press on a card, opens the editing: tick parcels, drag a card up or down, Edit and Delete at the bottom.", "Semnul de mutare, sau apăsarea lungă pe o casetă, deschide editarea: bifezi parcele, tragi o casetă în sus sau în jos, Editează și Șterge jos.") + " " + Tr.t("Keep your finger down while you drag: the card passes over as many places as you want; it is saved when you lift your finger, and Back puts it where it was.", "Cât ții degetul jos, caseta trece peste oricâte locuri vrei; se salvează când ridici degetul, iar „Înapoi” o pune la loc.") + " " + Tr.t("Hold a card and drag it to move it at once; hold it and lift your finger without dragging to select it. Done ends the selection.", "Ții apăsat pe o casetă și o tragi ca s-o muți direct; dacă ridici degetul fără să tragi, o selectezi. „Gata” încheie selecția."),
						Tr.t("Backup copy: of the parcels and their history, by hand or by itself (every 14 days, monthly, every 2 months), and importing them back. From the same window, Export / Import moves towns and settings too.", "Copie de rezervă: a parcelelor și a istoricului, cu mâna sau singură (la 14 zile, lunar, la 2 luni), și importul lor. Din aceeași fereastră, Export / Import mută și localitățile și setările."),
						Tr.t("A tap on a card opens the parcel's page; “Did you harvest? ›” asks about the harvest.", "Atingerea casetei deschide pagina parcelei; „Ai recoltat? ›” întreabă de recoltă.") });
		help.brief(Tr.t("The crop, its stage and what you did on the field.", "Cultura, stadiul ei și lucrările făcute."), "farmer:record").steps(line("crops"), Tr.t("Parcel page: crops", "Pagina parcelei: culturi"), Tr.t("CURRENT CROP: a card for each subparcel with its phase, the bar of the season and the estimated harvest.",
				"CULTURA ACTUALĂ: câte o casetă pentru fiecare subparcelă, cu faza, bara sezonului și recolta estimată.") + " " + Tr.t("Pencil › Maturity: early, mid-season or late. The harvest estimate also uses the parcel's own temperatures, for a month with at least 20 days kept.",
				"Creion › Maturitate: timpurie, semitimpurie sau tardivă. Estimarea recoltei folosește și temperaturile parcelei, pentru o lună cu cel puțin 20 de zile păstrate.") + " " + Tr.t("TODAY, on each parcel: one line with spraying, disease risk, water (7 days) and the pre-harvest interval; green, yellow or red by the worst of them.",
				"AZI, pe fiecare parcelă: un rând cu stropitul, riscul de boală, apa (7 zile) și timpul de pauză; verde, galben sau roșu după cel mai rău.") + " " + Tr.t("CROP LOST, on the crop's card: the date, the cause and how much was lost, whole or a part. After a whole loss, sow again or leave the field free; after a part, the crop goes on. It shows in Seasons, in the PDF and in Export all.",
				"CULTURĂ PIERDUTĂ, în caseta culturii: data, motivul și cât s-a pierdut, tot sau o parte. Dacă s-a pierdut tot, reînsămânțezi sau lași terenul liber; dacă doar o parte, cultura continuă. Apare la Sezoane, în PDF și în Export tot.") + " " + Tr.t("DISEASE RISK: potato, vine, wheat, barley and triticale have a rule of their own (an estimate, to check with an agronomist); other crops use the hours of wet leaves.",
				"RISC DE BOALĂ: cartoful, via, grâul, orzul și triticale au o regulă proprie (estimare, de verificat cu un agronom); celelalte culturi folosesc orele cu frunza udă."),
				new android.graphics.Bitmap[] { line("eye"), line("drop"), line("gauge"), line("spray"), line("note"), line("history") },
				new String[] {
						Tr.t("A tap on a crop card shows its phases; a seen phase replaces the estimate (blue dot).", "Atingerea casetei culturii arată fazele; o fază văzută înlocuiește estimarea (bulina albastră)."),
						Tr.t("Irrigation: mm or m³, where, and “same as last time”; it enters the water balance.", "Irigare: mm sau m³, unde, și „la fel ca data trecută”; intră în bilanțul apei."),
						Tr.t("Measurement: rain, soil moisture or temperature measured by you; it replaces the estimates for that day.", "Măsurătoare: ploaia, umiditatea sau temperatura solului măsurate de tine; înlocuiesc estimările pentru ziua aceea."),
						Tr.t("Treatment: the product (from your list), its type and dose; the spray check says if the weather allows it.", "Tratament: produsul (din lista ta), tipul și doza; verificarea stropitului spune dacă vremea îl permite.") + " " + Tr.t("Active substance (optional) goes into the treatment register of the PDF.", "Substanța activă (opțional) intră în registrul de tratamente din PDF.") + " " + Tr.t("Pre-harvest interval: the days from the product's label; the app keeps the weather of that hour and shows on the parcel until when not to harvest.", "Timp de pauză: zilele de pe eticheta produsului; aplicația păstrează vremea de la ora aceea și arată la parcelă până când să nu recoltezi."),
						Tr.t("Note: any text, with its date.", "Notă: orice text, cu data lui."),
						Tr.t("Last records under them; All history shows them by year, edits them and restores deleted ones.", "Ultimele înregistrări sub ele; Tot istoricul le arată pe ani, le editează și le restaurează pe cele șterse.") + " " + Tr.t("In the history, Seasons shows each harvest with its rain, degree-days, irrigation and treatments, and compares two of them.", "În istoric, Sezoane arată fiecare recoltă cu ploaia, gradele-zile, irigarea și tratamentele ei și compară două dintre ele.") });
		help.brief(Tr.t("One parcel with up to four crops.", "O parcelă cu până la patru culturi."), null).steps(line("split"), Tr.t("Split into subparcels", "Împărțire în subparcele"), Tr.t("Pencil › SPLIT: up to 4 subparcels (e.g. 4A–4D), each with its crop, variety, sowing date and estimated harvest.",
				"Creion › ÎMPĂRȚIRE: până la 4 subparcele (de ex. 4A–4D), fiecare cu cultura, soiul, data semănatului și recolta estimată."),
				new android.graphics.Bitmap[] { glyph("point"), mini("palette"), glyph("pencil"), glyph("save") },
				new String[] {
						Tr.t("On the satellite view, drag the 2 points of a line along the edge; Along / Across turns it, ± Second line adds a third and fourth piece; ✎ types the points.", "Pe vederea din satelit tragi cele 2 puncte ale liniei pe margine; Pe lungime / Pe lățime o rotește, ± A doua linie adaugă a treia și a patra bucată; ✎ scrie punctele."),
						Tr.t("Each piece takes the colour of its crop type (cereals gold, row crops green, vegetables orange, orchards and vines violet, fodder teal).", "Fiecare bucată ia culoarea tipului culturii (păioase auriu, prășitoare verde, legume portocaliu, pomi și vie violet, furaje turcoaz)."),
						Tr.t("The shares can be corrected by hand; the declared area is shared out by them.", "Procentele se pot corecta de mână; suprafața declarată se împarte după ele."),
						Tr.t("Done, then Save on the edit page; Join again makes one parcel back. Statistics can be seen per subparcel.", "Gata, apoi Salvează pe pagina de editare; Unește la loc face din nou o parcelă. Statisticile se pot vedea pe subparcelă.") });
		help.brief(Tr.t("When the crop is ripe, the app asks you.", "Când cultura e coaptă, aplicația te întreabă."), null).entry(line("wheat"), Tr.t("Did you harvest?", "Ai recoltat?"), Tr.t("When the crop should be ripe (growing degrees from sowing, or the date you set), the parcel's page and a notification ask once; Not yet asks again in 7 days. Yes records the harvest and the subparcel is ready for a new crop.",
				"Când cultura ar trebui să fie coaptă (gradele-zile de la semănat sau data pusă de tine), pagina parcelei și o notificare întreabă o dată; Încă nu întreabă din nou peste 7 zile. Da notează recolta, iar subparcela e gata pentru o nouă cultură."));
		// v2.001 (Viorel): Parcels in short paragraphs, each button with its icon.
		help.brief(Tr.t("Your parcels on the map: add, edit, delete.", "Parcelele tale pe hartă: adaugi, editezi, ștergi."), "farmer:map").steps(mini("parcel"), Tr.t("Parcels", "Parcele"), Tr.t("The map button on the Parcels page: the map with the parcels' cards (portrait a row at the bottom, landscape a column at the right). Kept only on this phone.",
				"Butonul hartă de pe pagina Parcele: harta cu casetele parcelelor (în portret un rând jos, în peisaj o coloană la dreapta). Rămân doar în acest telefon."),
				new android.graphics.Bitmap[] { glyph("plus"), mini("gps"), mini("tap"), glyph("pin"), glyph("point"), glyph("circle"), glyph("save"), glyph("pencil"), glyph("bars"), mini("bell"), glyph("bin") },
				new String[] {
						Tr.t("＋ Parcel, on the top row next to GPS (in portrait it shrinks to ＋ after 2 seconds), asks first and then adds a parcel: the pin starts in the middle of the map, a tap on the map moves it; the name goes on top. ‹ goes back.", "＋ Parcelă, pe rândul de sus lângă GPS (în portret se restrânge în ＋ după 2 secunde), întreabă întâi, apoi adaugă o parcelă: acul pornește din mijlocul hărții, o atingere pe hartă îl mută; numele se scrie sus. ‹ revine înapoi.") + " "
								+ Tr.t("The ＋ tab of the main screen asks first too.", "Și tab-ul ＋ din ecranul principal întreabă întâi."),
						Tr.t("The GPS button takes the map, and the new parcel's pin, where you are.", "Butonul GPS duce harta, și acul parcelei noi, unde ești."),
						Tr.t("The eye, at the top right of each card, opens the parcel's main screen. A tap elsewhere on a card zooms the map on the parcel; Coordinates, above the cards, then shows its points.", "Ochiul, în colțul din dreapta sus al fiecărei casete, deschide ecranul principal al parcelei. Atingerea casetei în altă parte mărește harta pe parcelă; apoi Coordonate, deasupra casetelor, îi arată punctele.") + " " + Tr.t("The mountain under the eye opens the parcel's terrain.", "Muntele de sub ochi deschide terenul parcelei."),
						Tr.t("A tap on a pin zooms on the parcel and shows its name. In a parcel's Statistics, On the map opens this map on it.", "Atingerea unui ac mărește harta pe parcelă și îi arată numele. În Statisticile unei parcele, Pe hartă deschide această hartă pe ea."),
						Tr.t("In the satellite view the 4 corners are found from the picture and move with a finger; + Point adds one (up to 7), a long press deletes one.", "În vederea din satelit cele 4 colțuri se găsesc din imagine și se mută cu degetul; + Punct adaugă unul (până la 7), apăsarea lungă șterge unul."),
						Tr.t("Circle puts the points evenly on a circle.", "Cerc așază punctele la distanțe egale pe un cerc."),
						Tr.t("Save and ✕, above the new parcel's box, keep it or close the box.", "Salvează și ✕, deasupra casetei parcelei noi, o păstrează sau închid caseta."),
						Tr.t("The pencil edits the parcel: name, sowing date, area, crop; the GPS of each point is typed in; a tap on the satellite view opens the parcel on the map, where its points move and the floppy saves them.", "Creionul editează parcela: numele, data semănatului, suprafața, cultura; coordonatele GPS ale fiecărui punct se scriu; atingerea vederii din satelit deschide parcela pe hartă, unde punctele se mută, iar discheta le salvează."),
						Tr.t("The bars open its Statistics.", "Barele deschid Statisticile ei."),
						Tr.t("The bell turns its notifications on or off.", "Clopoțelul pornește sau oprește notificările ei."),
						Tr.t("The bin deletes it; it stays 15 days in the bin with ↺ next to the GPS button.", "Coșul o șterge; stă 15 zile în coșul cu ↺ de lângă butonul GPS.") });
		// v2.190 (Viorel): the long text split into its sub-functions, each with its icon.
		help.brief(Tr.t("Choose satellite or map and one weather layer.", "Alege satelit sau hartă și un strat meteo."), null).steps(mini("map"), Tr.t("Map views", "Vederile hărții"), Tr.t("On the Parcels map, under ＋ and − (in landscape the two are on one row). One layer at a time; data: Open-Meteo.", "Pe harta Parcele, sub ＋ și − (în peisaj cei doi stau pe un rând). Un singur strat odată; date: Open-Meteo."),
				new android.graphics.Bitmap[] { mini("viewbox"), mini("sat"), mini("cloud"), mini("unit"), mini("rain") },
				new String[] { Tr.t("View box", "Caseta vederii"), Tr.t("Satellite and Map", "Satelit și Hartă"), Tr.t("Clouds", "Nori"), Tr.t("Temperatures", "Temperaturi"), Tr.t("Rain", "Ploi") },
				new String[] { Tr.t("Shows the view in use, the layer that is on (with a ring) and ⌄. A tap opens it; your choice, ⌃ or 5 seconds without a touch fold it.", "Arată vederea folosită, stratul pornit (cu inel) și ⌄. Atinsă, se deschide; alegerea, ⌃ sau 5 secunde fără atingere o strâng."),
						Tr.t("Satellite (Esri) or the detailed map (OpenStreetMap).", "Satelit (Esri) sau harta detaliată (OpenStreetMap)."),
						Tr.t("Grey where there are clouds; a tap on the layer that is on turns it off.", "Gri unde sunt nori; atingerea stratului pornit îl oprește."),
						Tr.t("Colours: violet cold, green mild, red hot; the bar at the bottom frames the range seen on the map.", "Culori: violet rece, verde blând, roșu cald; bara de jos încadrează intervalul văzut pe hartă."),
						Tr.t("In mm per hour, now and in the next 2 hours; grey when it does not rain on the map.", "În mm pe oră, acum și în următoarele 2 ore; gri când nu plouă în zona hărții.") });
		help.brief(Tr.t("A deleted parcel can be brought back for 15 days.", "O parcelă ștearsă poate fi adusă înapoi 15 zile."), null).entry(line("trash"), Tr.t("Bin", "Coș de gunoi"), Tr.t("A deleted parcel goes to the bin with ↺ next to the GPS button (the red dot counts them) and is kept 15 days; the round button restores it (if a saved parcel has its name: a new name or replace it).",
				"O parcelă ștearsă trece în coșul cu ↺ de lângă butonul GPS (bulina roșie le numără) și se păstrează 15 zile; butonul rotund o restaurează (dacă o parcelă salvată are același nume: nume nou sau înlocuire)."));
		help.brief(Tr.t("Small windows with explanations. X closes them.", "Ferestre mici cu explicații. Se închid cu X."), "weather:info").entry(mini("bubble"), Tr.t("Info bubbles", "Bulele de informații"), Tr.t("A frosted-glass window in the middle of the screen (the screen stays sharp); it closes with X or a tap outside it. Under the title, the place; ▲ and ▼ scroll; the source is at the bottom.",
				"O fereastră de sticlă mată în mijlocul ecranului (ecranul rămâne clar); se închide cu X sau cu o atingere în afara ei. Sub titlu, locul; ▲ și ▼ derulează; sursa e jos."));
		help.brief(Tr.t("A picture of the slopes around the parcel.", "O imagine cu pantele din jurul parcelei."), "farmer:layers").entry(line("mountain"), Tr.t("Terrain", "Terenul"), PlotPage.helpGround());
		help.brief(Tr.t("Where the parcel slopes and where water may stay.", "Încotro coboară parcela și unde poate rămâne apa."), "farmer:twin").entry(line("mountain"), Tr.t("Terrain: slope and water", "Terenul: panta și apa"), PlotPage.helpTerrainWindow());
		help.brief(Tr.t("The PDF report of a parcel has its drawing on the first page.", "Raportul PDF al parcelei are desenul ei pe prima pagină."), "farmer:pdf").picture(new PdfSample(this)).entry(line("pdf"), Tr.t("The terrain in the PDF", "Terenul în raportul PDF"), PlotPage.helpPdfTerrain());
		help.brief(Tr.t("Shows how long a distance on the map is.", "Arată cât înseamnă o distanță de pe hartă."), "farmer:scale").entry(line("scale"), Tr.t("Map scale", "Scara hărții"), PlotPage.helpScale());
		help.brief(Tr.t("Draw the parcel's outline and split it.", "Desenezi conturul parcelei și o împarți."), "farmer:plot").entry(line("outline"), Tr.t("Outline and Split", "Contur și Împarte"), PlotPage.helpPlot() + " " + PlotPage.helpHere() + " " + PlotPage.helpCoords() + " " + PlotPage.helpEditPoints() + " " + PlotPage.helpSplitAreas() + " " + PlotPage.helpSplitPoints() + " " + PlotPage.helpSplitCrops());
		help.brief(Tr.t("The blue dot shows where you are.", "Punctul albastru arată unde ești."), "farmer:here").entry(mini("gps"), Tr.t("Precise location (GPS)", "Localizare precisă (GPS)"), Tr.t("On the parcel maps the blue dot shows where you are: the GPS starts with the page; the GPS button takes the map there.",
				"Pe hărțile parcelelor punctul albastru arată unde ești: GPS-ul pornește odată cu pagina; butonul GPS duce harta acolo."));
		// v2.001 (Viorel): the farmer's Statistics, a paragraph per part with its icon.
		help.brief(Tr.t("Charts for each parcel, on four tabs.", "Grafice pentru fiecare parcelă, pe patru file."), "farmer:tabs").steps(mini("table"), Tr.t("Statistics", "Statistici"), Tr.t("They open in the main screen: in portrait under the status card, in landscape at the left. ‹ closes them; another parcel's tab keeps them, with its data. On top: 4 tabs and PDF · CSV.",
				"Se deschid în ecranul principal: în portret sub Status operațional, în peisaj în stânga. ‹ le închide; tab-ul altei parcele le păstrează, cu datele ei. Sus: 4 file și PDF · CSV."),
				new android.graphics.Bitmap[] { line("today"), mini("hours"), mini("soil"), mini("chart"), mini("warn"), glyph("pencil"), glyph("save") },
				new String[] {
						Tr.t("Action of the day: the best spray window of the next 24 hours (today or tomorrow), why not now, the spray score (0–100) and the biggest risk of the next 48 hours.", "Acțiunea zilei: cea mai bună fereastră de stropit din următoarele 24 de ore (azi sau mâine), de ce nu acum, scorul de stropit (0–100) și cel mai mare risc din următoarele 48 de ore."),
						Tr.t("Operational: the spray window hour by hour (green, yellow, red; the number is ΔT), it moves by itself; a tap on an hour opens its bubble. Drop drying (ΔT, 2–8 °C optimal), wind and gusts, wet leaf.", "Operațional: fereastra de stropit oră cu oră (verde, galben, roșu; cifra e ΔT), se mișcă singură; atingerea unei ore deschide bula ei. Uscare picături (ΔT, optim 2–8 °C), vânt și rafale, frunză umedă."),
						Tr.t("Water & Soil: 7 days of rain and evaporation (ET₀) and the balance; the chart of the past and the next 7 days: drag the indicator to a day, its values show under the chart, after 10 s it goes back to today; soil at 6 and 18 cm, surface moisture, machinery on the field.", "Apă & Sol: ploaia și evaporarea (ET₀) pe 7 zile și bilanțul; graficul trecut și următoarele 7 zile: trage indicatorul pe o zi, valorile ei apar sub grafic, după 10 s revine la azi; solul la 6 și 18 cm, umiditatea la suprafață, intrarea cu utilaje.") + " " + StatsPage.reserveText(),
						Tr.t("Season: degree days (GDD) from the sowing date against last year, the estimated stage, heat stress and hard frost days. It needs the crop and the sowing date. A tap on the chart shows that day.", "Sezon: gradele-zile (GDD) de la semănat față de anul trecut, stadiul estimat, stresul termic și zilele de ger. Are nevoie de cultură și de data semănatului. Atingerea graficului arată ziua aceea."),
						Tr.t("Risks 72 h: fungal diseases, ground frost, heat stress, wind and hail; a tap on a card explains it and says what to do. Under them: what comes next.", "Riscuri 72 h: boli fungice, îngheț la sol, stres termic, vânt și grindină; atingerea unui card îl explică și spune ce poți face. Dedesubt: ce urmează."),
						Tr.t("The crop is picked from a list ordered by the sowing date's season; Another crop… takes a name and a type; out of season the app asks again.", "Cultura se alege dintr-o listă ordonată după sezonul datei de semănat; Altă cultură… primește un nume și un tip; în afara sezonului aplicația întreabă din nou."),
						Tr.t("PDF · CSV saves the summary, the next 72 hours and the days in Downloads; the PDF also has the treatment register.", "PDF · CSV salvează rezumatul, următoarele 72 de ore și zilele în Descărcări; PDF-ul are și registrul de tratamente.") + " " + Tr.t("Export all (CSV, ZIP) saves all of the parcel's data in one archive: the log, the treatments, the irrigation, the weather days, the harvests and the seasons, as tables for Excel.", "Export tot (CSV, ZIP) salvează toate datele parcelei într-o arhivă: jurnalul, tratamentele, irigările, vremea pe zile, recoltele și sezoanele, ca tabele pentru Excel.") });
		help.brief(Tr.t("The bell on a parcel turns its notices on.", "Clopoțelul parcelei îi pornește notificările."), null).entry(mini("bellp"), Tr.t("Parcel notifications", "Notificări parcele"), Tr.t("Farmer mode: the bell on a parcel's card turns its notifications on (filled) or off; then the parcel gets all of them: rain or snow within the hour, after 8 pm rain or snow tomorrow, wind, snow, frost, freeze, fog, freezing rain, drought (dry soil, no rain for 7 days).",
				"Mod fermier: clopoțelul de pe caseta parcelei îi pornește (plin) sau oprește notificările; atunci parcela le primește pe toate: ploaie sau ninsoare în următoarea oră, după ora 20 ploaie sau ninsoare mâine, vânt, ninsoare, brumă, îngheț, ceață, polei, secetă (sol uscat, fără ploaie 7 zile)."));
		help.brief(Tr.t("Notices about disease risk and the wait before harvest.", "Alerte de risc de boală și de timp de pauză."), "weather:bell").entry(line("disease"), Tr.t("Disease and pre-harvest interval alerts", "Alerte de boală și timp de pauză"), Tr.t("⚙︎ › Alerts & behaviour, in farmer mode, two switches, off at first; they work for every parcel with a crop, also without its bell. Disease: a risk of 60 % or more, once a day for a parcel. Pre-harvest interval: the day it ends or the day before, once. Nothing between 22:00 and 06:00.",
				"⚙︎ › Alerte & Comportament, în mod fermier, două comutatoare, oprite la început; merg pentru fiecare parcelă cu cultură, și fără clopoțel. Boală: risc de 60% sau mai mare, o dată pe zi pe parcelă. Timp de pauză: în ziua în care expiră sau cu o zi înainte, o singură dată. Nimic între 22:00 și 06:00."));
		help.brief(Tr.t("The soil data are estimates, not measurements.", "Datele despre sol sunt estimări, nu măsurători."), "farmer:reserve").entry(line("mountain"), Tr.t("Soil data and source", "Datele solului și sursa"), Tr.t("Soil data are Open-Meteo model estimates, not measurements; nearby parcels can show the same values.",
				"Datele solului sunt estimări ale modelului Open-Meteo, nu măsurători; parcelele apropiate pot avea aceleași valori."));
		help.group(Tr.t("Navigation", "Navigare"));
		help.section(s.hasCompass ? Tr.t("Compass", "Busolă") : Tr.t("Navigation", "Navigare"));
		help.brief(Tr.t("A help for emergencies: your position and the way back.", "Ajutor de urgență: poziția ta și drumul înapoi."), "navigation:nav").entry(mini("bigcompass"), Tr.t("Emergency navigation and the trail", "Navigarea de avarie și urma"), Tr.t("The round compass button next to Towns opens the map at your real position, with SOS. “Navigation to the nearest town” starts the emergency navigation: coordinates, the 3 nearest towns and the call to the emergency number. While it runs, the app saves a point every 10 minutes if you moved over 100 m (the trail). “My trail” shows the points; touch one to be guided back to it, with a warning if you go the wrong way. The trail stays on the phone until you delete it. For addresses and streets use Google Maps.",
				"Butonul rotund cu busolă de lângă Localități deschide harta la poziția ta reală, cu SOS. „Navigare spre cea mai apropiată localitate” pornește navigarea de avarie: coordonate, cele mai apropiate 3 localități și apelul la numărul de urgență. Cât timp rulează, aplicația salvează un punct la 10 minute, dacă te-ai mișcat peste 100 m (urma). „Urma mea” arată punctele; atingi unul ca să fii ghidat înapoi spre el, cu avertizare dacă o iei în sens greșit. Urma rămâne în telefon până o ștergi. Pentru adrese și străzi folosește Google Maps.") + " " + Tr.t("The line at the top of the lower box makes it small: drag it down or tap it, and the map grows; drag it up to see everything.", "Linia de sus a casetei de jos o face mică: trage-o în jos sau atinge-o și harta crește; trage-o în sus ca să vezi tot."));
		if (s.hasCompass) help.brief(Tr.t("A large compass with the nearest towns.", "O busolă mare, cu localitățile apropiate."), null).entry(mini("bigcompass"), Tr.t("Big compass", "Busola mare"), Tr.t("A tap on the Compass box: a big compass, the GPS coordinates, the town you are in (grey) and the 3 nearest towns, each in its colour. A tap on a town in the list or on its mark shows its name and distance on the dial; towns in the same direction are drawn side by side. Share sends a picture of the window with the place, direction, towns, battery, temperatures and wind; Towns shows or hides the marks.",
				"Atingerea casetei Busolă: o busolă mare, coordonatele GPS, localitatea în care ești (gri) și cele mai apropiate 3 localități, fiecare în culoarea ei. Atingerea unei localități din listă sau a semnului ei arată pe busolă numele și distanța; localitățile din aceeași direcție stau una lângă alta. Partajare trimite o imagine a ferestrei cu locul, direcția, localitățile, bateria, temperaturile și vântul; Localități arată sau ascunde semnele."));
		help.group(Tr.t("Settings", "Setări"));
		help.section(Tr.t("Display", "Afișaj"));
		help.brief(Tr.t("Choose the colours of the app.", "Alege culorile aplicației."), "weather:prefs").entry(mini("palette"), Tr.t("Theme", "Temă"), Tr.t("6 themes, each with its own background, cards and colour (Graphite, Peony, Honey, Forest, Ocean, Lavender): a tap on a dot, which has the theme's colour; under them Light, Dark or Automatic (phone sensor).", "6 teme, fiecare cu fundalul, casetele și culoarea ei (Grafit, Bujor, Miere, Pădure, Ocean, Lavandă): atingi o bulină, care are culoarea temei; sub ele Luminos, Întunecat sau Automat (senzor telefon)."));
		help.brief(Tr.t("Choose how the weather icons look.", "Alege cum arată iconurile vremii."), "weather:prefs").entry(line("icontheme"), Tr.t("Icon theme", "Temă icon"), Tr.t("6 weather icon themes: a tap on a dot. Classic and Outline take the theme's colours; they move for 3 seconds. The widgets take the same icons.", "6 teme de iconuri: atingi o bulină. Clasic și Contur iau culorile temei; se mișcă 3 secunde. Widgeturile iau aceleași iconuri."));
		// v3.010 (Fermier 3.0, faza 1)
		help.brief(Tr.t("New farm functions, still being worked on.", "Funcții noi pentru fermă, încă în lucru."), "farmer:f3switch").entry(line("f3"), Tr.t("Fermier 3.0 · in progress", "Fermier 3.0 · în lucru"), Tr.t("A switch in Settings, only in Farmer mode and off at the start. On, the Parcels page shows 5 example parcels near Călărași, with Parcel data and Terrain; your own parcels are hidden and safe, and come back when you turn it off. The Trial log is on the Parcels page.", "Un comutator în Setări, doar în Modul Fermier și oprit la început. Pornit, pagina Parcele arată 5 parcele de exemplu lângă Călărași, cu Datele parcelei și Terenul; parcelele tale sunt ascunse și în siguranță, și revin când îl oprești. Jurnalul de probă e pe pagina Parcele.") + " " + Tr.t("Below it, “Trial parcels” adds 3 parcels named PROBĂ with several years of history, to try Compare seasons; it removes only them.", "Dedesubt, „Parcele de probă” adaugă 3 parcele numite PROBĂ cu istoric pe mai mulți ani, ca să încerci Compară sezoanele; le șterge doar pe ele."));
		// v3.030 (Fermier 3.0, faza 3)
		help.brief(Tr.t("Density, observations, moisture, losses and a trial date.", "Densitate, observații, umiditate, pierderi și o dată de probă."), "farmer:f3switch").entry(line("f3"), Tr.t("Fermier 3.0 · the full journal", "Fermier 3.0 · jurnalul complet"), Tr.t("Only with Fermier 3.0 on. At sowing, the two “+” buttons add the density, the space between rows and the fertiliser. “Note” has Observation: weeds, diseases, pests or plants per m². At harvest you can write the grain moisture and the losses. Oats have no estimated stages or harvest date. “Trial date” lets the examples live on a chosen day, with the weather of the year before; your own parcels are not touched.", "Doar cu Fermier 3.0 pornit. La semănat, cele două butoane „+” adaugă densitatea, distanța dintre rânduri și îngrășământul. „Notează” are Observație: buruieni, boli, dăunători sau plante pe m². La recoltare poți scrie umiditatea boabelor și pierderile. Ovăzul nu are stadii și dată de recoltare estimate. „Data de probă” le face pe exemple să trăiască într-o zi aleasă, cu vremea din anul trecut; parcelele tale nu se ating."));
		// v3.040 (Fermier 3.0, faza 4)
		help.brief(Tr.t("Estimate the yield before the harvest, from samples counted in the field.", "Estimezi producția înainte de recoltare, din probe numărate în câmp."), "farmer:f3switch").entry(line("f3"), Tr.t("Fermier 3.0 · count in the field", "Fermier 3.0 · numără în câmp"), Tr.t("Only with Fermier 3.0 on: Production › Count in the field. What is counted: ears at wheat, barley and triticale, panicles at oats, cobs at maize, flower heads at sunflower, pods at rapeseed and soybean. At potato, beet, vegetables, vines, orchard and alfalfa the button does not show. The mass of 1000 grains is a guide value until you write yours. Take the samples from different places, not only from the edge.", "Doar cu Fermier 3.0 pornit: Producție › Numără în câmp. Ce se numără: spice la grâu, orz și triticale, panicule la ovăz, știuleți la porumb, capitule la floarea-soarelui, păstăi la rapiță și soia. La cartof, sfeclă, legume, viță, livadă și lucernă butonul nu apare. Masa a 1000 de boabe este orientativă până o scrii pe a ta. Ia probele din locuri diferite, nu doar de la margine.") + " " + Tr.t("After the harvest, Production and History show the estimate next to the real yield; they are compared only when the moisture was written.", "După recoltare, Producție și Istoric arată estimarea lângă producția reală; se compară doar dacă umiditatea a fost scrisă."));
		help.brief(Tr.t("Switches between light and dark.", "Schimbă între luminos și întunecat."), "weather:foot").entry(mini("moon"), Tr.t("Light / dark theme", "Temă luminoasă / întunecată"), Tr.t("Over the brightness bar: switches the theme.", "Deasupra barei de luminozitate: schimbă tema."));
		help.brief(Tr.t("The theme follows the light around you.", "Tema urmează lumina din jur."), "weather:foot").entry(mini("sensor"), Tr.t("Automatic theme (phone sensor)", "Temă automată (senzor telefon)"), Tr.t("Light theme in the light, dark in the dark (needs a light sensor).", "Tema luminoasă la lumină, cea întunecată pe întuneric (are nevoie de senzor de lumină)."));
		help.brief(Tr.t("A bar that makes the screen brighter or dimmer.", "O bară care face ecranul mai luminos sau mai slab."), "weather:foot").entry(mini("bright"), Tr.t("Brightness", "Luminozitate"), Tr.t("Shows the brightness bar on the left; a tap on ☀ at its end gives the screen back to the automatic brightness (☀ turns yellow, a notice confirms it).", "Arată bara de luminozitate din stânga; atingerea ☀ de la capătul ei redă luminozitatea automată (☀ devine galben, un mesaj o confirmă)."));
		help.brief(Tr.t("Slide up or down on the left edge for brightness.", "Glisează pe marginea stângă pentru luminozitate."), "weather:foot").entry(mini("edge"), Tr.t("Left edge", "Marginea din stânga"), Tr.t("Slide up or down: brightness.", "Glisează sus-jos: luminozitatea."));
		help.brief(Tr.t("Choose the language of the app.", "Alege limba aplicației."), "weather:prefs").entry(mini("lang-" + s.T.lang), Tr.t("Display language", "Limbă afișaj"), (eu ? Tr.t("Buttons in ⚙︎, 2 on a row: English and the country's language; Other languages: the country's other languages, the big EU languages, Romanian and the phone's.",
				"Butoane în ⚙︎, câte 2 pe rând: engleza și limba țării; Alte limbi: celelalte limbi ale țării, marile limbi din UE, româna și limba telefonului.") + (us ? " " : "") : "")
				+ (us ? Tr.t("In the US only English and Spanish.", "În SUA doar engleza și spaniola.") : ""));
		help.brief(Tr.t("°C or °F, 12-hour or 24-hour clock.", "°C sau °F, ceas de 12 sau 24 de ore."), "weather:prefs").entry(mini("degf"), Tr.t("Temperature and clock", "Temperatură și ceas"), Tr.t("°C or °F, 12 h or 24 h: a tap on the choice.", "°C sau °F, 12 h sau 24 h: atingi alegerea."));
		help.brief(Tr.t("A dim clock while the phone charges at night.", "Un ceas estompat cât telefonul se încarcă noaptea."), "weather:menu").entry(line("night"), Tr.t("Night clock", "Ceasul de noapte"), Tr.t("A big dim clock while the phone charges at night.", "Un ceas mare și estompat când telefonul se încarcă noaptea."));
		help.brief(Tr.t("Turns the night clock on or off.", "Pornește sau oprește ceasul de noapte."), "weather:menu").entry(line("night"), Tr.t("Night clock", "Ceas noapte"), Tr.t("Turns the night clock on or off.", "Pornește sau oprește ceasul de noapte."));
		help.brief(Tr.t("The screen does not turn off while the app is open.", "Ecranul nu se stinge cât aplicația e deschisă."), "weather:menu").entry(mini("keepOn"), Tr.t("Screen on", "Ecran aprins"), Tr.t("Keeps the screen on while the app is open.", "Ține ecranul aprins cât aplicația e deschisă."));
		help.section(Tr.t("Widget", "Widget"));
		help.brief(Tr.t("The weather on your phone's home screen.", "Vremea pe ecranul de pornire al telefonului."), "weather:home").entry(mini("widget"), Tr.t("Meteo Alarm widgets", "Widget-urile Meteo Alarm"), Tr.t("Hold the home screen › Widgets › Meteo Alarm. Drag the edges to change the layout (2x2, 4x1, 4x2, 4x3).",
				"Ține apăsat pe ecranul de pornire › Widgeturi › Meteo Alarm. Trage de margini ca să schimbi modelul (2x2, 4x1, 4x2, 4x3)."));
		help.brief(Tr.t("The temperature and the next days or hours.", "Temperatura și zilele sau orele următoare."), "weather:list").entry(mini("widget"), Tr.t("Widget 4x2 · list", "Widget-ul 4x2 · listă"), Tr.t("A big temperature and, on the right, the next 4 days (one icon each) or hours, as chosen in its settings: Show the weather. On one row it becomes the 4x1.",
				"Temperatura mare și, în dreapta, următoarele 4 zile (câte un icon) sau ore, după alegerea din setări: Afișare starea vremii. Pe un singur rând devine widgetul 4x1."));
		help.brief(Tr.t("Coloured lines show the warnings.", "Linii colorate arată avertizările."), "weather:codes").entry(mini("warn"), Tr.t("Codes on widgets", "Coduri pe widget-uri"), Tr.t("Three coloured lines for the warning codes, on every widget. Without codes: one blue line with the first information still in force (e.g. Frost).",
				"Trei linii colorate pentru codurile de avertizare, pe toate widget-urile. Fără coduri: o linie albastră cu prima informare încă valabilă (ex. Brumă)."));
		help.brief(Tr.t("Choose the town, the background and the colours.", "Alegi localitatea, fundalul și culorile."), "weather:preview").entry(mini("gear"), Tr.t("Widget settings", "Setările widget-ului"), Tr.t("Hold the widget › Settings, or ⚙︎ › Alerts & behaviour › Widgets: town, background, colours, text colour, decoration and tap.",
				"Ține apăsat pe widget › Setări sau ⚙︎ › Alerte & Comportament › Widget-uri: localitatea, fundalul, culorile, culoarea fontului, decorul și atingerea."));
		help.brief(Tr.t("The widget follows you or stays on one town.", "Widgetul te urmează sau rămâne pe o localitate."), "weather:town").entry(mini("locate"), Tr.t("Widget town", "Localitatea widgetului"), Tr.t("In the widget's settings: Follow my position (the default) or Stay on the town chosen. Following, the widget takes at each refresh the town of the phone's last position, as the compass names it; with the app closed it needs Permissions › Allow all the time.",
				"În setările widget-ului: Urmează poziția mea (implicit) sau Rămâne pe localitatea aleasă. Urmând poziția, la fiecare reîmprospătare widgetul ia localitatea ultimei poziții a telefonului, ca la busolă; cu aplicația închisă are nevoie de Permisiuni › Permite tot timpul.")
				+ " " + Tr.t("Abroad, with internet, the widget finds the name of the town online.", "În altă țară, cu internet, widgetul află online numele localității."));
		help.brief(Tr.t("Each setting opens in its place.", "Fiecare setare se deschide pe loc."), "weather:preview").entry(mini("gear"), Tr.t("Settings in one window", "Setări într-o singură fereastră"), Tr.t("Each setting opens in place and the rest moves down; ▲ closes it, or it closes by itself 7 seconds after a choice. The preview stays in sight.",
				"Fiecare setare se deschide pe loc, iar restul coboară; ▲ o restrânge, sau se restrânge singură la 7 secunde după alegere. Previzualizarea rămâne la vedere."));
		help.brief(Tr.t("One colour for all your widgets.", "O singură culoare pentru toate widgeturile."), "weather:colours").entry(mini("palette"), Tr.t("Widget theme", "Temă widget"), Tr.t("One colour and Light or Dark for all the widgets set to Widget theme, changed from any of them; the app's theme does not change them.",
				"O singură culoare și Luminos sau Întunecat pentru toate widget-urile pe „Temă widget”, schimbate din oricare; tema aplicației nu le schimbă."));
		help.brief(Tr.t("Snow, rain or sun drawn on the widget.", "Zăpadă, ploaie sau soare desenate pe widget."), "weather:decor").entry(mini("widget"), Tr.t("Weather decoration", "Decor după vreme"), Tr.t("On the widget's background, by the weather now: snow on the edge, icicles, fog, frost, rain, storm, wind, heat or sun. Still, drawn at each refresh; a switch in the widget's settings.",
				"Pe fundalul widget-ului, după vremea de acum: zăpadă pe margine, țurțuri, ceață, brumă, ploaie, furtună, vânt, caniculă sau soare. Fix, desenat la fiecare reîmprospătare; un comutator în setările widget-ului."));
		help.brief(Tr.t("Choose what a tap on the widget does.", "Alegi ce face atingerea widgetului."), "weather:tap").entry(mini("tap"), Tr.t("Tap on the widget", "Atingerea widget-ului"), Tr.t("In the widget's settings: opens the app, updates the weather or opens the compass.", "În setările widget-ului: deschide aplicația, actualizează vremea sau deschide busola."));
		help.brief(Tr.t("The weather updates by itself, more rarely at night.", "Vremea se actualizează singură, mai rar noaptea."), "weather:updated").entry(mini("auto"), Tr.t("Refreshing by itself", "Reîmprospătare automată"), Tr.t("Every 15 minutes with the screen on, 30 with it off, once an hour at night; also when the phone is unlocked and the weather is older than 15 minutes. The forecast shows first, then the warnings (at most every 15 minutes) and the earthquakes. MET Norway when Open-Meteo is busy.",
				"La 15 minute cu ecranul aprins, la 30 cu el stins, o dată pe oră noaptea; și la deblocarea telefonului, dacă vremea e mai veche de 15 minute. Întâi apare prognoza, apoi avertizările (cel mult din 15 în 15 minute) și cutremurele. MET Norway când Open-Meteo e ocupat."));
		help.section(Tr.t("Settings & System", "Setări & Sistem"));
		help.brief(Tr.t("⚙︎ opens the settings.", "⚙︎ deschide setările."), "weather:menu").entry(mini("gear"), Tr.t("The Settings window", "Fereastra Setări"), Tr.t("⚙︎ opens the settings in sections; a switch turns a function on or off at once. It closes with X or a tap outside it. In landscape it opens at the left on 2 columns, its title on one row: drag the bar on its right edge to the left for one column, to the right for two; the button next to X brings back 2 columns. Display is last. System & Support shows its names for 3 seconds, then only the buttons; on a phone in landscape it is a floating box at the bottom that folds into ⋯ (its grip widens it), on a tablet one row.",
				"⚙︎ deschide setările pe secțiuni; un comutator pornește sau oprește o funcție pe loc. Se închide cu X sau cu o atingere în afara ei. În peisaj se deschide la stânga, pe 2 coloane, cu titlul pe un rând: tragi bara de pe marginea dreaptă spre stânga pentru o coloană, spre dreapta pentru două; butonul de lângă X readuce 2 coloanele. Afișaj e la sfârșit. Sistem & Suport arată numele 3 secunde, apoi doar butoanele; pe telefon în peisaj e o casetă plutitoare jos care se strânge în ⋯ (mânerul ei o lărgește), pe tabletă un singur rând."));
		help.brief(Tr.t("A short tour with made-up data.", "Un tur scurt, cu date inventate."), "weather:").entry(line("tour"), Tr.t("Tutorial", "Tutorial"), Tr.t("In the Alerts card. A tap opens three choices: Weather (the main screen, the settings, the widgets and how to set them up), Farmer mode (also while it is off) and Navigation (only for emergencies). It is a simulation with made-up data: the part explained is ringed, Back and Next walk through it, X leaves it. Nothing is saved.",
				"În caseta Alerte. La atingere se deschid trei opțiuni: Meteo (ecranul principal, setările, widgeturile și cum se configurează), Mod Fermier (și când e oprit) și Navigare (doar pentru urgențe). E o simulare cu date inventate: zona explicată e încercuită, Înapoi și Înainte te duc prin ea, X o închide. Nu se salvează nimic."));
		help.brief(Tr.t("It explains the screen you are on.", "Explică ecranul pe care ești."), "weather:help").entry(mini("help"), Tr.t("The (?) button", "Butonul (?)"), Tr.t("The small (?) at the bottom right explains only the screen you are on: the main screen, Towns and the search map, the compass, the emergency map, the widget settings and, in Farmer mode, Parcels, their map, Edit parcel, Split and Statistics. Back, Next and X are always on the screen.",
				"Butonul mic (?) din dreapta jos explică doar ecranul pe care ești: ecranul principal, Localități și harta de căutare, busola, harta de avarie, setările widgetului și, în modul Fermier, Parcele, harta lor, Editează parcela, Împărțire și Statistici. Înapoi, Înainte și X sunt mereu pe ecran.") + " " + Tr.t("The page moves by itself to the part explained.", "Pagina se mută singură la partea explicată."));
		help.brief(Tr.t("The bar at the bottom of the settings.", "Bara de jos din Setări."), "weather:menu").entry(mini("widgetplus"), Tr.t("System & support", "Sistem & Suport"), Tr.t("The bar at the bottom of the window: Farmer, Permissions, Log, Update, Share, Help, About. Pulled up, it shows the names under the icons.",
				"Bara de jos a ferestrei: Fermier, Permisiuni, Jurnal, Actualizare, Partajare, Ajutor, Despre. Trasă în sus, arată numele de sub iconuri."));
		help.brief(Tr.t("Location, notifications and running in the background.", "Localizare, notificări și rulare în fundal."), "weather:menu").entry(mini("shield"), Tr.t("Permissions", "Permisiuni"), Tr.t("Location, Notifications and Run in the background on one page, each with Allow.",
				"Locație, Notificări și Rulare în fundal pe o pagină, fiecare cu Permite."));
		help.brief(Tr.t("Save your data or move it to another phone.", "Salvezi datele sau le muți pe alt telefon."), "farmer:transfer").entry(mini("transfer"), Tr.t("Backup copy, Export / Import", "Copie de rezervă, Export / Import"), Tr.t("On the Parcels page, 📲 at the top. Backup copy: Save, Export to Google Drive or Send; automatic every 14 days, monthly or every 2 months, kept by the app (the last 4; lost if the app is removed). “Import from a copy” shows them. If the data changed and was not exported, a notification and a box at the top of ⚙︎ remind you (orange, later red). Export / Import also moves towns and settings.",
				"Pe pagina Parcele, 📲 de sus. Copie de rezervă: Salvează, Exportă în Google Drive sau Trimite; automată la 14 zile, lunar sau la 2 luni, păstrată de aplicație (ultimele 4; se pierd dacă o ștergi). „Importă dintr-o copie” le arată. Dacă datele s-au schimbat și nu le-ai exportat, o notificare și o casetă sus în ⚙︎ îți amintesc (portocalie, apoi roșie). Export / Import mută și localitățile și setările.") + " " + Tr.t("Export to Google Drive opens the Drive app straight away. At your first “Save a copy”, the app asks once for the folder; after that “Import from a copy” lists every copy in it, newest first.",
				"Exportă în Google Drive deschide direct aplicația Drive. La prima „Salvează o copie”, aplicația îți cere o dată folderul; de atunci „Importă dintr-o copie” arată toate copiile din el, cele mai noi primele.") + " " + Tr.t("The trial parcels (PROBĂ) are not in the automatic copies; a copy you make yourself keeps them.", "Parcelele de probă (PROBĂ) nu intră în copiile automate; o copie făcută de tine le păstrează.")
				+ " " + Tr.t("Export and Import: switches choose what goes in; ▾ opens the towns and the parcels to tick them one by one. Crops and growing data have their own switch. Aa sets the text size.",
						"Export și Import: comutatoarele aleg ce intră; ▾ deschide localitățile și parcelele, ca să le bifezi pe rând. Culturile și datele de cultivare au comutatorul lor. Aa schimbă mărimea textului.")
				+ " " + Tr.t("A parcels copy ends in .mpj; older .json copies still import.", "O copie a parcelelor se termină în .mpj; copiile vechi .json se importă în continuare."));
		help.brief(Tr.t("A record of what the app did, for reporting problems.", "Ce a făcut aplicația, pentru raportarea problemelor."), "weather:menu").entry(mini("log"), Tr.t("Log", "Jurnal"), Tr.t("What the app did, with the time: its size, lines and errors. See the log opens the lines (All, Errors, Today, Yesterday; a long touch copies a line); Share and Save are at the bottom.",
				"Ce a făcut aplicația, cu ora: mărimea, liniile și erorile. Vezi jurnalul deschide liniile (Toate, Erori, Azi, Ieri; atingerea lungă copiază o linie); Trimite și Salvează sunt jos.") + " "
				+ Tr.t("By email, the author's address is already filled in.", "Pe email, adresa autorului este deja pusă.") + " "
				+ Tr.t("Delete analysed errors removes for good the errors already looked into.", "Șterge erorile analizate elimină definitiv erorile deja analizate.") + " "
				+ Tr.t("Errors counts only the real errors not yet fixed; the fixed ones go to their own section at the end of the log, and the network's problems are warnings.",
						"Erori numără doar erorile reale încă nerezolvate; cele rezolvate trec într-o zonă separată, la sfârșitul jurnalului, iar problemele rețelei sunt avertizări.") + " "
				+ Tr.t("After an update, the errors and warnings already looked into (older than the update, or than the last Share or Save) go to a section of their own and are not counted.",
						"După o actualizare, erorile și avertizările deja analizate (mai vechi decât actualizarea sau decât ultima Trimitere ori Salvare) trec într-o zonă separată și nu se numără.") + " "
				+ Tr.t("It keeps the last 30 days; errors stay longer.", "Păstrează ultimele 30 de zile; erorile rămân mai mult.") + " " + Tr.t("The trip diary (country, internet, maps) stays 60 days.", "Jurnalul călătoriei (țara, internetul, hărțile) rămâne 60 de zile.") + " "
				+ Tr.t("The window shows the latest part; Share and Save give the whole log.", "Fereastra arată ultima parte; Trimite și Salvează dau tot jurnalul.") + " "
				+ Tr.t("TEST lines compare the new MeteoAlarm warnings service with the one in use; the screen does not use it yet.", "Rândurile TEST compară noul serviciu MeteoAlarm cu cel folosit; ecranul nu-l folosește încă.") + " "
				+ Tr.t("ZONE lines show, for each of your towns, whether its area had a warning or the names may not match.", "Rândurile ZONE arată, pentru fiecare localitate a ta, dacă zona ei avea avertizare sau numele par nepotrivite.") + " "
				+ Tr.t("Aa sets the text size.", "Aa schimbă mărimea textului."));
		help.brief(Tr.t("The page you are reading, with search.", "Pagina pe care o citești, cu căutare."), "weather:helppage").entry(mini("help"), Tr.t("Help", "Ajutor"), Tr.t("Help fills the screen; the back arrow closes it. The first tab, Start here, has the tutorials and the questions asked most. \"Show me\" opens the tutorial at the right step and brings you back here. Search: write 2 letters or more.",
				"Ajutorul ocupă tot ecranul; săgeata înapoi îl închide. Prima filă, Începe aici, are tutorialele și întrebările cele mai dese. „Arată-mi” deschide tutorialul la pasul potrivit și apoi te aduce înapoi. Căutare: scrii 2 litere sau mai multe."));
		help.brief(Tr.t("Send the download link to someone.", "Trimite cuiva linkul de descărcare."), "weather:menu").entry(mini("share"), Tr.t("Send the app", "Trimite aplicația"), Tr.t("Sends the download link, e.g. on WhatsApp.", "Trimite linkul de descărcare, de exemplu pe WhatsApp.") + " " + Tr.t("A picture of the app goes with it.", "Merge și o poză a aplicației."));
		help.brief(Tr.t("About the app and what is new.", "Despre aplicație și ce e nou."), "weather:menu").entry(mini("about"), Tr.t("About", "Despre"), Tr.t("About the app, its sources and licences, and what's new.", "Despre aplicație, sursele și licențele ei și ce e nou.") + " " + Tr.t("Under About › What's new you see the short list first; Details adds the full one.", "La Despre › Ce e nou vezi întâi lista scurtă; „Detalii” o arată pe cea completă."));
		help.section(Tr.t("Updates", "Actualizări"));
		help.brief(Tr.t("See if there is a new version.", "Vezi dacă există o versiune nouă."), "weather:menu").entry(mini("updnew"), Tr.t("Check for updates", "Verifică actualizări"), Tr.t("Looks for a new version on GitHub, with your consent. The app also checks by itself every day for 2 weeks after an update, then once in 7 days; a new version shows as a box at the top of ⚙︎, and a tap on it starts the download.",
				"Caută o versiune nouă pe GitHub, cu acordul tău. Aplicația verifică și singură zilnic 2 săptămâni după o actualizare, apoi o dată la 7 zile; o versiune nouă apare într-o casetă sus în ⚙︎, iar atingerea ei pornește descărcarea."));
		help.brief(Tr.t("The steps to install a new version.", "Pașii pentru instalarea unei versiuni noi."), "weather:menu").entry(mini("update"), Tr.t("How to update", "Cum actualizezi"), Updater.howTo(en) + " " + Tr.t("Check for updates, or the box at the top of ⚙︎ when a new version was found; Download opens the new version in the browser and you install it from the downloaded file.", "Verifică actualizări sau caseta de sus din ⚙︎ când s-a găsit o versiune nouă; Descarcă deschide versiunea nouă în browser, iar tu o instalezi din fișierul descărcat."));
		help.brief(Tr.t("Choose how new versions are downloaded.", "Alegi cum se descarcă versiunile noi."), "weather:menu").entry(mini("update"), Tr.t("Update mode", "Mod actualizare"), Tr.t("⚙︎ › Alerts & behaviour › Update mode ▾: From the browser (at first) or From the app. From the app: the next update is the version that may install apps; Play Protect reports it as harmful, tap Install anyway. Then Install starts the install itself; you only confirm it. After a new download, the old APK goes to the bin.",
				"⚙︎ › Alerte & Comportament › Mod actualizare ▾: Din browser (la început) sau Din aplicație. Din aplicație: următoarea actualizare e versiunea care poate instala aplicații; Play Protect o raportează ca dăunătoare, apasă Instalează oricum. Apoi Instalează pornește singur instalarea; tu doar o confirmi. După o descărcare nouă, APK-ul vechi trece în coșul de gunoi."));
		help.brief(Tr.t("On Samsung, this can stop the installing.", "Pe Samsung, poate opri instalarea."), null).entry(line("blocker"), Tr.t("Samsung: Auto Blocker", "Samsung: Auto Blocker"), Updater.autoBlocker());
		// v2.240 (inventar §13): the app installs nothing itself since v5.31; the text said otherwise.
		help.brief(Tr.t("The app checks the file before installing it.", "Aplicația verifică fișierul înainte de instalare."), null).entry(mini("check"), Tr.t("Before an update", "Înainte de actualizare"), Tr.t("The app checks the downloaded file: this app, a newer version, the same signature; otherwise it deletes it. On Samsung it reminds you to turn off Auto Blocker; Security opens its page.",
				"Aplicația verifică fișierul descărcat: aceeași aplicație, versiune mai nouă, aceeași semnătură; altfel îl șterge. Pe Samsung amintește să oprești Auto Blocker; Securitate îi deschide pagina."));
		help.brief(Tr.t("Try again or use the browser.", "Încearcă din nou sau folosește browserul."), null).entry(mini("retry"), Tr.t("When the download fails", "Când descărcarea nu merge"), Tr.t("The app checks the internet first, then looks on GitHub, on a second GitHub server and on Google Drive. If the download fails: Try again, or Browser.",
				"Aplicația verifică întâi internetul, apoi caută pe GitHub, pe un server secundar GitHub și pe Google Drive. Dacă descărcarea eșuează: Încearcă din nou sau Browser."));
		help.show();
	}

	/** After an update: what is new in the installed version. */
	private void news() {
		String log = changeLog();
		if (log.length() == 0) return;
		// v2.80 (Viorel): the change log is a summary; after an update only the installed version's part shows.
		// v3.00 (Viorel): the current version is the first block.
		log = log.split("\n\n")[0].trim();
		// Marked as seen only once it is really on the screen (on the A54 the app went to the
		// background right after the update and the window was never seen).
		if (!resumed) return;
		// v3.029: the short text gathers what came after the version the phone had.
		String had = prefs.getString("seenVersion", "");
		if (!had.equals(updater.installed())) prefs.edit().putString("newsFrom", had).apply();
		prefs.edit().putString("seenVersion", updater.installed()).apply();
		Log.i(this, "APP", "fereastra Ce e nou afișată (de la v." + had + ")");
		asked = true;
		sheet.show((Tr.t("What's new", "Ce e nou")) + " · v." + updater.installed(), Updater.howTo(s.T.en) + "\n\n" + log, null, null, Tr.t("Close", "Închide"),
				new Runnable() {
					public void run() {
						consents();
					}
				});
		sheet.sizeBar(true);
		// v2.288 (Viorel, A54 11.12): the sheet takes the theme before its content is built (the colours were the light theme's).
		sheet.setDark(s.dark);
		// v2.242 (Viorel's mockup 1): the short summary on top, the areas with lines between them.
		sheet.newsSince(prefs.getString("newsFrom", ""));
		sheet.news(Updater.howTo(s.T.en), log, newsIcons());
	}

	private BottomSheet.Icons newsIcons() {
		return new BottomSheet.Icons() {
			public android.graphics.Bitmap get(String key) {
				// v3.025.01: each row shows its function's own icon, the line drawing of the app's buttons
				// (the gear and Navigation's compass have no line drawing).
				return key.equals("gear") || key.equals("bigcompass") ? mini(key) : line(key);
			}
		};
	}

	/** The change log from assets, newest first. */
	private String changeLog() {
		// v3.00 (Viorel 2026-11-08): one summary per language: the current version, version 2,
		// version 1; English when a language has none.
		String own = Tr.ro() || Tr.english() ? null : asset("jurnal-" + s.T.lang + ".txt");
		if (own != null) return own;
		String log = asset(Tr.t("jurnal-en.txt", "jurnal-ro.txt"));
		return log == null ? "" : log;
	}

	/** A text file from the assets (null when missing). */
	private String asset(String name) {
		try {
			java.io.InputStream in = getAssets().open(name);
			java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
			byte[] buf = new byte[8192];
			int n;
			while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
			in.close();
			return new String(out.toByteArray(), "UTF-8").trim();
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * The hidden test mode (v2.30, not in the Help nor in the change log): the phone behaves as if
	 * it were in a US state, and both the European and the US favourites and towns are listed.
	 */
	private void testMode() {
		sheet.hide();
		reopen = null;
		final List<String> codes = new ArrayList<String>();
		List<Bubble.Row> rows = Bubble.rows();
		boolean on = Region.test(this);
		String cur = prefs.getString("usTestState", "OK");
		codes.add("");
		rows.add(new Bubble.Row(Tr.t("Test mode off", "Mod de test oprit"), null, Bubble.Row.ITEM, !on));
		for (int k = 0; k < Cities.STATES.length; k += 2) {
			codes.add(Cities.STATES[k + 1]);
			rows.add(new Bubble.Row(Cities.STATES[k] + " (" + Cities.STATES[k + 1] + ")", null, Bubble.Row.ITEM, on && cur.equals(Cities.STATES[k + 1])));
		}
		Log.i(this, "US", "modul de test: lista statelor");
		bubble.show(view.px(s.btnMenu), bubbleWidth(0.6f, 240), Tr.t("Test mode · USA", "Mod de test · SUA"), rows, s.T.en, new Bubble.Pick() {
			public void picked(int k) {
				String c = codes.get(k);
				if (c.length() == 0) {
					prefs.edit().putBoolean("usTest", false).apply();
					Log.i(MainActivity.this, "US", "modul de test OPRIT");
					note(Tr.t("Test mode off", "Mod de test oprit"), 2000);
				} else {
					boolean change = !c.equals(prefs.getString("usTestState", "OK"));
					prefs.edit().putBoolean("usTest", true).putString("usTestState", c).apply();
					Log.i(MainActivity.this, "US", "modul de test PORNIT: telefonul e ca în " + Cities.stateName(c));
					seedUSFavs();
					note(Tr.t("Test mode: ", "Mod de test: ") + Cities.stateName(c), 2500);
					if (change) Log.i(MainActivity.this, "US", "statul de test schimbat; favoritele SUA rămân");
				}
				applySettings();
				view.invalidate();
			}
		});
	}

	/** v4.40 (Viorel 2026-11-10): the description of the app (the same as on GitHub), at the top of About. */
	private String description() {
		return Tr.t("Meteo Alarm Android shows the weather where you are, the official warnings and, when you need it, an emergency navigation that works without internet.",
				"Meteo Alarm Android arată vremea acolo unde ești, avertizările oficiale și, la nevoie, o navigare de avarie care merge fără internet.")
				+ "\n\n" + Tr.t("The main screen shows the weather where you are: the clock, temperature, feels-like, wind, rain and snow for the next hours, the next days, sun, UV and pollen, together with the official weather warnings (MeteoAlarm in the EU, the National Weather Service in the US) and nearby earthquakes. Notifications tell you when rain, snow or a warning is coming. Home-screen widgets in several sizes, six colour themes (light and dark) and 28 languages are included.",
				"Ecranul principal arată vremea acolo unde ești: ceasul, temperatura, temperatura resimțită, vântul, ploaia și ninsoarea în orele următoare, zilele următoare, soarele, UV și polenul, împreună cu avertizările meteo oficiale (MeteoAlarm în UE, National Weather Service în SUA) și cutremurele din apropiere. Notificările îți spun când vine ploaia, ninsoarea sau o avertizare. Aplicația are widgeturi de mai multe mărimi, șase teme de culoare (luminoase și întunecate) și 28 de limbi.")
				+ "\n\n" + Tr.t("If you get lost, the compass works offline and shows nearby towns and villages. You can also send your coordinates, together with a picture of the compass, so others can locate you. The villages you pass through are added to your county's list of towns and shown on the widgets too.",
				"Dacă te rătăcești, busola funcționează fără internet și arată localitățile și satele din apropiere. Poți trimite coordonatele tale, împreună cu o imagine a busolei, ca alții să te găsească. Satele prin care treci intră în lista localităților din județul tău și apar și pe widgeturi.") + " " + Tr.t("In an emergency, the navigation guides you to the nearest town and saves a point of your trail every 10 minutes, so you can find your way back; the zone you saved, with its relief, works without internet.",
				"În avarie, navigarea te duce spre cea mai apropiată localitate și salvează un punct din urma ta la 10 minute, ca să te poți întoarce; zona salvată, cu relief, merge fără internet.")
				+ "\n\n" + Tr.t("In Farmer Mode, the list of monitored indicators and alerts expands significantly. Whether you want to know when wind conditions are right for spraying your crops, soil-level temperature, humidity, or precipitation levels, all of these can be tracked in Farmer Mode for each land plot set up in the app, with statistics that can be saved as PDF.",
				"În Modul Fermier, lista indicatorilor și a alertelor urmărite crește mult. Fie că vrei să știi când vântul e potrivit pentru stropit, temperatura la nivelul solului, umiditatea sau cantitatea de precipitații, toate se pot urmări în Modul Fermier pentru fiecare parcelă adăugată în aplicație, cu statistici care se pot salva ca PDF.")
				+ "\n\n" + Tr.t("All this information stays strictly on your device. No one else has access to it. Each farmer only tracks the locations they are interested in.",
				"Toate aceste informații rămân strict pe dispozitivul tău. Nimeni altcineva nu are acces la ele. Fiecare fermier urmărește doar locurile care îl interesează.")
				+ "\n\n" + Tr.t("You can export your app settings (towns, favourites, land plots and preferences, everything you have configured on one device) and easily import them onto a secondary Android device or when you switch to a new phone: ⚙︎ › Parcels › 📲 › Export / Import.",
				"Poți exporta setările aplicației (localitățile, favoritele, parcelele și preferințele, tot ce ai configurat pe un dispozitiv) și le poți importa ușor pe un al doilea dispozitiv Android sau când treci pe un telefon nou: ⚙︎ › Parcele › 📲 › Export / Import.")
				+ "\n\n" + Tr.t("The app is currently available only in the EU and the US, and only works on Android devices. It updates itself from GitHub: ⚙︎ › Check for updates.",
				"Aplicația este disponibilă deocamdată doar în UE și în SUA și funcționează doar pe dispozitive Android. Se actualizează singură de pe GitHub: ⚙︎ › Verifică actualizări.")
;
	}

	private void about() {
		String msg = description() + "\n\n" + aboutText() + "\n\n" + (Tr.t("The dark theme uses the Claude app colours. Font: Liberation Sans.", "Tema întunecată folosește culorile aplicației Claude. Font: Liberation Sans."));
		// v5.04 (Viorel): the author's full name, just above the installed version.
		msg += "\n\n" + Tr.t("Developed by Viorel-R Boancă", "Dezvoltată de Viorel-R Boancă");
		msg += "\n" + (Tr.t("Installed version: v", "Versiunea instalată: v")) + updater.installed()
				+ "\n" + (Tr.t("Updates: ", "Actualizări: ")) + "github.com/" + ro.meteoalarm.android.core.Release.REPO + "/releases";
		final String aboutMsg = msg;
		sheet.show(VERSION, msg, null, null, Tr.t("Close", "Închide"));
		sheet.sizeBar(true);
		sourcesCard();
		// The hidden test mode for the US (v2.30): 7 taps on the title.
		sheet.titleTaps(new Runnable() {
			public void run() {
				testMode();
			}
		});
		// "Ce e nou" on the left: the change log in the same window, and back to About.
		final String newsL = Tr.t("What's new", "Ce e nou"), aboutL = Tr.t("About", "Despre");
		sheet.setLeft(newsL, new Runnable() {
			boolean onNews;

			public void run() {
				onNews = !onNews;
				if (onNews) {
					sheet.setDark(s.dark);
					sheet.newsSince(prefs.getString("newsFrom", ""));
					sheet.replaceNews(newsL, changeLog(), newsIcons());
				}
				else sheet.replace(VERSION, aboutMsg);
				if (onNews) sheet.noNote();
				else sourcesCard();
				sheet.setLeft(onNews ? aboutL : newsL, this);
			}
		});
	}

	/** v2.349: the box of About that opens "Sources and licences". */
	private void sourcesCard() {
		sheet.note(null, Tr.t("Sources and licences", "Surse și licențe"), Tr.t("The data, maps, icons, font and methods the app uses.",
				"Datele, hărțile, iconurile, fontul și metodele folosite de aplicație."), Tr.t("Open", "Deschide"), new Runnable() {
			public void run() {
				sources();
			}
		});
	}

	private void sources() {
		Log.i(this, "BUTON", "surse și licențe");
		sheet.setDark(s.dark);
		sheet.show(Tr.t("Sources and licences", "Surse și licențe"), "", null, null, Tr.t("Close", "Închide"));
		sheet.sizeBar(true);
		int dp = getResources().getConfiguration().screenWidthDp;
		sheet.about(this, s.dark, Tr.t("Sources and licences", "Surse și licențe"), SheetHelp.sources(), WinTours.sources());
		sheet.columns(SourcesText.columns(s.dark, dp >= 1100 ? 3 : dp >= 600 ? 2 : 1));
		sheet.setLeft(Tr.t("About", "Despre"), new Runnable() {
			public void run() {
				about();
			}
		});
	}

	/**
	 * The town picker as a bubble next to the button at B: "Favourites" with the last three towns,
	 * a line, then "Choose the county" and the counties; a county opens its towns. At most half the
	 * screen high; the rows scroll.
	 */
	/** v2.150 (Viorel): the location button opens the list of the towns that have a main screen. */
	public void onCity(final float[] b) {
		Log.i(this, "BUTON", "localitate: lista localităților");
		openPlaces();
	}

	private void openPlaces() {
		bubble.hide();
		startActivityForResult(new Intent(this, PlacesActivity.class).putExtra("dark", s.dark), REQ_PLACES);
	}

	/** v2.150: back from the list: the first town may be another, towns added, deleted or moved; the screen picked. */
	private void placesBack(Intent data) {
		Cities.City first = Cities.City.fromKey(prefs.getString("city", ""));
		boolean firstChanged = first != null && (town == null || !first.same(town));
		if (firstChanged) {
			s.autoLoc = autoLoc();
			setCity(first, true);
			setDistrict("");
		}
		String show = data == null ? null : data.getStringExtra("show");
		long id = pageId;
		if (show != null) {
			Cities.City c = Cities.City.fromKey(show);
			id = c == null || (town != null && c.same(town)) ? 0 : Fetcher.placeId(c);
		}
		pageState();
		showPage(id); // loads the saved data; downloads only when they are old
	}

	private void countyPicker(final float[] b) {
		Log.i(this, "BUTON", "localitate");
		reopen = new Runnable() {
			public void run() {
				countyPicker(b);
			}
		};
		// Europe, the United States, or both in the test mode (v2.30): never mixed.
		final boolean eu = Region.showEU(this), us = Region.showUS(this);
		if (us) seedUSFavs();
		final List<Cities.City> favs = eu ? favList("favs") : new ArrayList<Cities.City>();
		final List<Cities.City> favsUS = us ? favList("favsUS") : new ArrayList<Cities.City>();
		final boolean en = s.T.en;
		final List<Runnable> acts = new ArrayList<Runnable>();
		final List<Bubble.Row> rows = Bubble.rows();
		if (!favs.isEmpty()) {
			rows.add(new Bubble.Row(us ? Tr.t("Favourites EU", "Favorite UE") : Tr.t("Favourites", "Favorite"), null, Bubble.Row.HEADER, false));
			acts.add(null);
			for (final Cities.City c : favs) {
				rows.add(Bubble.Row.item(c.label()));
				acts.add(new Runnable() {
					public void run() {
						Log.i(MainActivity.this, "LOC", "aleasă din favorite: " + c.label());
						choose(c);
					}
				});
			}
		}
		if (!favsUS.isEmpty()) {
			rows.add(new Bubble.Row(eu ? Tr.t("Favourites USA", "Favorite SUA") : Tr.t("Favourites", "Favorite"), null, Bubble.Row.HEADER, false));
			acts.add(null);
			for (final Cities.City c : favsUS) {
				rows.add(Bubble.Row.item(c.label()));
				acts.add(new Runnable() {
					public void run() {
						Log.i(MainActivity.this, "LOC", "aleasă din favorite SUA: " + c.label());
						choose(c);
					}
				});
			}
		}
		if (!favs.isEmpty() || !favsUS.isEmpty()) {
			rows.add(new Bubble.Row("", null, Bubble.Row.LINE, false));
			acts.add(null);
		}
		if (eu) {
			rows.add(new Bubble.Row(Tr.t("Choose the county", "Alegeți județul"), null, Bubble.Row.HEADER, false));
			acts.add(null);
			for (final String co : cities.byCounty.keySet()) {
				rows.add(Bubble.Row.item(co));
				acts.add(new Runnable() {
					public void run() {
						Log.i(MainActivity.this, "LOC", "listă: județul " + co);
						pickTown(b, co);
					}
				});
			}
			// Other countries, by name: the starting towns and the ones found by the location.
			final List<String> ccs = new ArrayList<String>(cities.abroad.keySet());
			java.util.Collections.sort(ccs, new java.util.Comparator<String>() {
				public int compare(String a, String c) {
					return Warnings.fold(countries.shown(a)).compareTo(Warnings.fold(countries.shown(c)));
				}
			});
			rows.add(new Bubble.Row("", null, Bubble.Row.LINE, false));
			acts.add(null);
			rows.add(new Bubble.Row(Tr.t("Other countries", "Alte țări"), null, Bubble.Row.HEADER, false));
			acts.add(null);
			for (final String cc : ccs) {
				rows.add(Bubble.Row.item(countries.shown(cc)));
				acts.add(new Runnable() {
					public void run() {
						Log.i(MainActivity.this, "LOC", "listă: țara " + cc);
						pickAbroad(b, cc);
					}
				});
			}
		}
		if (us) {
			if (eu) {
				rows.add(new Bubble.Row("", null, Bubble.Row.LINE, false));
				acts.add(null);
			}
			// The state the phone is in: all its towns; the other states: 3 towns each.
			final String st = Region.state(this);
			List<Cities.City> mine = st.length() > 0 ? cities.usStates.get(st) : null;
			if (mine != null) {
				rows.add(new Bubble.Row(st, null, Bubble.Row.HEADER, false));
				acts.add(null);
				for (final Cities.City c : mine) {
					rows.add(Bubble.Row.item(c.name));
					acts.add(new Runnable() {
						public void run() {
							Log.i(MainActivity.this, "LOC", "aleasă din statul " + st + ": " + c.label());
							choose(c);
						}
					});
				}
			} else {
				rows.add(new Bubble.Row(Tr.t("Your state", "Statul tău"), null, Bubble.Row.HEADER, false));
				acts.add(null);
				rows.add(Bubble.Row.item(Tr.t("Allow location to see your state's towns", "Permite localizarea ca să vezi localitățile statului tău")));
				acts.add(new Runnable() {
					public void run() {
						Log.i(MainActivity.this, "US", "statul nu e cunoscut: caut poziția");
						if (!Locator.allowed(MainActivity.this)) askLocation();
						else {
							setAutoLoc(true);
							locate(true);
						}
					}
				});
			}
			rows.add(new Bubble.Row("", null, Bubble.Row.LINE, false));
			acts.add(null);
			rows.add(new Bubble.Row(Tr.t("Other states", "Alte state"), null, Bubble.Row.HEADER, false));
			acts.add(null);
			for (final String o : cities.usStates.keySet()) {
				if (o.equals(st)) continue;
				rows.add(Bubble.Row.item(o));
				acts.add(new Runnable() {
					public void run() {
						Log.i(MainActivity.this, "LOC", "listă: statul " + o);
						pickState(b, o);
					}
				});
			}
		}
		bubble.show(view.px(b), bubbleWidth(0.9f, 300), null, rows, en, new Bubble.Pick() {
			public void picked(int k) {
				if (k >= 0 && k < acts.size() && acts.get(k) != null) acts.get(k).run();
			}
		});
	}

	/** The favourites kept under KEY ("favs" or "favsUS"). */
	/**
	 * v2.152 (Viorel): ⚙︎ › Favourites: 3 rows, first the towns with a main screen (filled star, in
	 * the screens' order; the first one always), then the other favourites (empty star). A star
	 * gives a town its main screen as screen 2, or takes it away (the town stays a favourite, right
	 * after the starred ones).
	 */
	private void favStars(final SettingsPanel p, final String key, final Runnable towns) {
		// v2.210 (Viorel): no "Favourites" title; one row with the town shown and ▾ for the hidden list
		// of the other towns with a main screen; unticking a star deletes the town and its screen.
		final List<Cities.City> scr = new ArrayList<Cities.City>();
		if (town != null) scr.add(town);
		scr.addAll(places());
		if (scr.isEmpty()) return;
		int top = 0;
		for (int k = 1; k < scr.size(); k++) if (pageId == Fetcher.placeId(scr.get(k))) top = k;
		final boolean locked = scr.size() == 1;
		final Cities.City tc = scr.get(top);
		final long tid = top == 0 ? 0 : Fetcher.placeId(tc);
		p.favTop(tc.label(), locked, scr.size() - 1, favOpen, new Runnable() {
			public void run() {
				showPage(tid);
				settings.hide();
			}
		}, new Runnable() {
			public void run() {
				starDelete(tc, key);
				onMenu();
			}
		}, new Runnable() {
			public void run() {
				favOpen = !favOpen;
				onMenu();
			}
		}, null, null);
		if (!favOpen) return;
		for (int k = 0; k < scr.size(); k++) {
			if (k == top) continue;
			final Cities.City c = scr.get(k);
			final int at = k;
			final long id = k == 0 ? 0 : Fetcher.placeId(c);
			p.favStar(c.label(), true, false, false, new Runnable() {
				public void run() {
					Log.i(MainActivity.this, "LOC", "localități (⚙︎): ecranul " + (at + 1) + " " + c.label());
					showPage(id);
					settings.hide();
				}
			}, new Runnable() {
				public void run() {
					starDelete(c, key);
					onMenu();
				}
			});
		}
	}

	/** v2.210: the hidden list of the starred towns in ⚙︎ is open. */
	private boolean favOpen;

	/** v2.210 (Viorel): a star unticked in ⚙︎: the town is deleted with its main screen. */
	private void starDelete(Cities.City c, String key) {
		List<Cities.City> pl = places();
		if (town != null && c.same(town) && pl.isEmpty()) return;
		gone(c);
		StringBuilder f = new StringBuilder();
		for (Cities.City o : favList(key)) if (!o.same(c)) f.append(f.length() > 0 ? "\n" : "").append(o.key());
		if (town != null && c.same(town)) {
			if (pl.isEmpty()) return;
			Cities.City nf = pl.get(0);
			StringBuilder b = new StringBuilder();
			for (int k = 1; k < pl.size(); k++) b.append(b.length() > 0 ? "\n" : "").append(pl.get(k).key());
			Fetcher.swapFirst(this, town, nf);
			Fetcher.dropPlace(this, Fetcher.placeId(c));
			prefs.edit().putString("screens", b.toString()).putString(key, f.toString()).putString("city", nf.key())
					.putBoolean("autoLoc", false).apply();
			Log.i(this, "LOC", "localități (⚙︎): " + c.label() + " ștearsă; prima localitate devine " + nf.label());
			s.autoLoc = autoLoc();
			setCity(nf, true);
			setDistrict("");
			pageState();
			showPage(0);
			return;
		}
		StringBuilder b = new StringBuilder();
		for (Cities.City o : pl) if (!o.same(c)) b.append(b.length() > 0 ? "\n" : "").append(o.key());
		prefs.edit().putString("screens", b.toString()).putString(key, f.toString()).apply();
		Fetcher.dropPlace(this, Fetcher.placeId(c));
		Log.i(this, "LOC", "localități (⚙︎): " + c.label() + " ștearsă cu ecranul ei");
		if (pageId == Fetcher.placeId(c)) showPage(0);
		else {
			pageState();
			view.invalidate();
		}
	}

	/** v2.310: the user took C out of the list: the app no longer keeps it, nor its maps and its country's localities. */
	private void gone(Cities.City c) {
		Kept.forget(this, c);
		List<Cities.City> left = new java.util.ArrayList<Cities.City>();
		if (town != null && !town.same(c)) left.add(town);
		for (Cities.City o : places()) if (!o.same(c)) left.add(o);
		Places.deleted(this, c, left);
		OffMaps.erase(this, c);
	}

	/** v2.152: town C gets a main screen, as screen 2, and it is shown. */
	private void starOn(Cities.City c) {
		Kept.add(this, c);
		List<Cities.City> pl = places();
		StringBuilder b = new StringBuilder(c.key());
		for (Cities.City o : pl) if (!o.same(c)) b.append('\n').append(o.key());
		prefs.edit().putString("screens", b.toString()).apply();
		Log.i(this, "LOC", "favorite (⚙︎): " + c.label() + " primește ecran principal (ecranul 2)");
		pageState();
		showPage(Fetcher.placeId(c));
	}

	/** v2.152: town C loses its main screen; it stays a favourite, right after the starred ones. */
	private void starOff(Cities.City c, String key) {
		List<Cities.City> pl = places();
		if (town != null && c.same(town)) {
			// v2.190 (Viorel): the first town unticked: the next starred one becomes the first (main) screen.
			if (pl.isEmpty()) return;
			gone(c);
			Cities.City nf = pl.get(0);
			StringBuilder b = new StringBuilder();
			for (int k = 1; k < pl.size(); k++) b.append(b.length() > 0 ? "\n" : "").append(pl.get(k).key());
			StringBuilder f = new StringBuilder(c.key());
			for (Cities.City o : favList(key)) if (!o.same(c) && !o.same(nf)) f.append('\n').append(o.key());
			Fetcher.swapFirst(this, town, nf);
			prefs.edit().putString("screens", b.toString()).putString(key, f.toString()).putString("city", nf.key())
					.putBoolean("autoLoc", false).apply();
			Log.i(this, "LOC", "favorite (⚙︎): " + c.label() + " debifată; prima localitate devine " + nf.label());
			s.autoLoc = autoLoc();
			setCity(nf, true);
			setDistrict("");
			pageState();
			showPage(0);
			return;
		}
		gone(c);
		StringBuilder b = new StringBuilder();
		for (Cities.City o : pl) if (!o.same(c)) b.append(b.length() > 0 ? "\n" : "").append(o.key());
		StringBuilder f = new StringBuilder(c.key());
		for (Cities.City o : favList(key)) if (!o.same(c)) f.append('\n').append(o.key());
		prefs.edit().putString("screens", b.toString()).putString(key, f.toString()).apply();
		Log.i(this, "LOC", "favorite (⚙︎): " + c.label() + " fără ecran principal (rămâne la favorite)");
		if (pageId == Fetcher.placeId(c)) showPage(0);
		else {
			pageState();
			view.invalidate();
		}
	}

	private List<Cities.City> favList(String key) {
		List<Cities.City> l = new ArrayList<Cities.City>();
		for (String k : prefs.getString(key, "").split("\n")) {
			Cities.City c = Cities.City.fromKey(k);
			if (c != null) l.add(c);
		}
		return l;
	}

	/** Another state (v2.30): its first 3 towns (all of them for the state the phone is in). */
	private void pickState(final float[] b, final String st) {
		reopen = new Runnable() {
			public void run() {
				pickState(b, st);
			}
		};
		List<Cities.City> all = cities.usStates.get(st);
		if (all == null) return;
		final List<Cities.City> l = new ArrayList<Cities.City>(st.equals(Region.state(this)) ? all : all.subList(0, Math.min(3, all.size())));
		List<Bubble.Row> rows = Bubble.rows();
		rows.add(Bubble.Row.item(Tr.t("‹  Back", "‹  Înapoi")));
		for (Cities.City c : l) rows.add(Bubble.Row.item(c.name));
		bubble.show(view.px(b), bubbleWidth(0.9f, 300), st, rows, s.T.en, new Bubble.Pick() {
			public void picked(int k) {
				if (k == 0) countyPicker(b);
				else if (k - 1 < l.size()) {
					Log.i(MainActivity.this, "LOC", "aleasă din listă (" + st + "): " + l.get(k - 1).label());
					choose(l.get(k - 1));
				}
			}
		});
	}

	/** The 3 US favourites, when there are none yet: the first 3 towns of the state (Oklahoma: Claremore, Pryor, Catoosa). */
	private void seedUSFavs() {
		if (prefs.getString("favsUS", "").trim().length() > 0) return;
		String st = Region.state(this);
		List<Cities.City> l = st.length() > 0 ? cities.usStates.get(st) : null;
		if (l == null || l.isEmpty()) return;
		StringBuilder b = new StringBuilder(), names = new StringBuilder();
		for (int k = 0; k < Math.min(3, l.size()); k++) {
			b.append(b.length() > 0 ? "\n" : "").append(l.get(k).key());
			names.append(names.length() > 0 ? ", " : "").append(l.get(k).name);
		}
		prefs.edit().putString("favsUS", b.toString()).apply();
		Log.i(this, "US", "favorite SUA de pornire (" + st + "): " + names);
	}

	/**
	 * The location found a town in COUNTRY (STATE in the US, v2.30): the phone's country and state
	 * are kept; a new state changes the towns listed, the US favourites stay.
	 */
	private void usFound(String country, String state) {
		String was = prefs.getString("locCountry", ""), wasSt = prefs.getString("usState", "");
		prefs.edit().putString("locCountry", country).putString("usState", state).apply();
		if (!country.equals(was) || !state.equals(wasSt))
			Log.i(this, "US", "telefonul e în " + country.toUpperCase() + (state.length() > 0 ? ", statul " + state : "") + (was.length() > 0 ? " (înainte " + was.toUpperCase() + (wasSt.length() > 0 ? ", " + wasSt : "") + ")" : ""));
		if (country.equals("us")) seedUSFavs();
		applyUnits();
		// v2.321 (Viorel 24.12): arrived in another country: the maps that did not come from home download now.
		if (!country.equals(was)) OffMaps.resume(this);
	}

	/** The towns of another country (CC): the starting ones and the ones found by the location. */
	private void pickAbroad(final float[] b, final String cc) {
		reopen = new Runnable() {
			public void run() {
				pickAbroad(b, cc);
			}
		};
		final List<Cities.City> l = new ArrayList<Cities.City>(cities.abroad.get(cc));
		java.util.Collections.sort(l, new java.util.Comparator<Cities.City>() {
			public int compare(Cities.City a, Cities.City c) {
				return Warnings.fold(a.name).compareTo(Warnings.fold(c.name));
			}
		});
		final boolean en = s.T.en;
		List<Bubble.Row> rows = Bubble.rows();
		rows.add(Bubble.Row.item(Tr.t("‹  Back", "‹  Înapoi")));
		for (Cities.City c : l) rows.add(Bubble.Row.item(c.name));
		bubble.show(view.px(b), bubbleWidth(0.9f, 300), countries.shown(cc), rows, en, new Bubble.Pick() {
			public void picked(int k) {
				if (k == 0) countyPicker(b);
				else {
					Log.i(MainActivity.this, "LOC", "aleasă din listă (" + cc + "): " + l.get(k - 1).label());
					choose(l.get(k - 1));
				}
			}
		});
	}

	private void pickTown(final float[] b, final String county) {
		reopen = new Runnable() {
			public void run() {
				pickTown(b, county);
			}
		};
		final List<Cities.City> l = cities.byCounty.get(county);
		final boolean en = s.T.en;
		List<Bubble.Row> rows = Bubble.rows();
		rows.add(Bubble.Row.item(Tr.t("‹  Back to the counties", "‹  Înapoi la județe")));
		for (Cities.City c : l) rows.add(Bubble.Row.item(c.name));
		bubble.show(view.px(b), bubbleWidth(0.9f, 300), county, rows, en, new Bubble.Pick() {
			public void picked(int k) {
				if (k == 0) countyPicker(b);
				else {
					Log.i(MainActivity.this, "LOC", "aleasă din listă (" + county + "): " + l.get(k - 1).label());
					choose(l.get(k - 1));
				}
			}
		});
	}

	/** A town picked from the list: automatic location goes off until the locate button. */
	private void choose(Cities.City c) {
		// v5.30 (Viorel): another town keeps farmer mode and the parcels' screens; only the town's tab changes.
		setAutoLoc(false);
		setCity(c, true);
		setDistrict("");
		fetch();
	}

	/** The shown town, kept in the settings and first among the favourites (the last three). */
	private void setCity(Cities.City c, boolean clear) {
		Log.i(this, "LOC", "localitatea: " + c.label() + " (" + c.lat + ", " + c.lon + ")");
		// US towns and the others have their own 3 favourites, never mixed (v2.30).
		String key = Region.favsKey(c);
		if (c.us()) seedUSFavs();
		StringBuilder favs = new StringBuilder(c.key());
		int n = 1;
		for (String k : prefs.getString(key, "").split("\n")) {
			Cities.City f = Cities.City.fromKey(k);
			if (n >= 3 || f == null || f.same(c)) continue;
			favs.append('\n').append(k);
			n++;
		}
		prefs.edit().putString("city", c.key()).putString(key, favs.toString()).apply();
		boolean same = c.same(town);
		boolean kind = town == null || town.us() != c.us();
		// v3.90 (Viorel): the notices of the town left behind go away.
		if (!same && town != null) Notifier.clearTown(this, town);
		town = c;
		// A parcel shown (v2.60): the location changed the town in the background, the parcel stays.
		if (pageId != 0 && !clear) {
			pageState();
			return;
		}
		// A town picked by hand: its own screen.
		if (pageId != 0) {
			pageId = 0;
			prefs.edit().putLong("farmPage", 0).apply();
			clear = true;
		}
		pageState();
		applyUnits();
		if (kind) Log.i(this, "US", "localitate " + (c.us() ? "din SUA: unități " : "din afara SUA: unități ") + (s.unitF ? "imperiale" : "metrice") + ", ceas " + (s.clk12 ? "12 h" : "24 h"));
		if (clear || !same) {
			s.farm = null;
			s.w = null;
			s.warns = null;
			s.quakes = null; s.quakesFelt = null;
			s.pollenLvl = -1;
			s.aqi = -1;
			s.fetched = 0;
		}
		s.error = "";
		view.invalidate();
	}
}
