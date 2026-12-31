package ro.meteoalarm.android;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ro.meteoalarm.android.core.Cities;
import ro.meteoalarm.android.core.Emergency;
import ro.meteoalarm.android.core.NavGuide;
import ro.meteoalarm.android.core.NavRoute;
import ro.meteoalarm.android.core.Theme;
import ro.meteoalarm.android.core.Trail;
import ro.meteoalarm.android.core.TrailReturn;
import ro.meteoalarm.android.core.Warnings;
import ro.meteoalarm.android.core.Tr;

/**
 * v2.320 (Viorel 24.12): NAVIGARE (the former "Avarie", mockups 25.11). A full window: the roads
 * kept on the phone drawn as a map, the way to one of the 3 nearest towns in blue (worked out on
 * the phone, no internet needed), the GPS coordinates, the next turn, the distance and the walking
 * time, a button to the country's emergency number, one to send the position, and one for the
 * guidance with the screen off (NavService). Without roads on the phone the compass and the
 * straight direction to each town take the map's place, and the roads are fetched when there is
 * internet (a hotspot too).
 */
final class NavPanel extends View {
	/** The red of the call and SOS buttons: white on it has a contrast of 5.6:1. */
	private static final int SOS_RED = 0xFFC0302F;
	private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
	private final Typeface reg, bold;
	private final float dp;
	private boolean open, dark, imperial, banner = true;
	private Runnable onClose;
	private Cities cities;
	private float heading = Float.NaN;
	private double lat = Double.NaN, lon = Double.NaN;
	private float acc = Float.NaN;
	private boolean townOnly = true;
	/** v2.331 (Viorel): the map of a town the user is not in: the phone's own position is kept in realLa/realLo. */
	private boolean viewing, wantView;
	private String viewName = "";
	private double realLa = Double.NaN, realLo = Double.NaN;
	private Nav.Near near = new Nav.Near();
	private String country = "ro";
	private int pick;
	/** The zoom the user chose (1 = the way and the phone fit the map). */
	private float zoom = 1;
	/** v2.327: 0 the way and the phone fit the map, 1 the map follows the phone close up, 2 the user moved it. */
	private int mode;
	private float fixedMpp = 0.9f, freeMpp = 3;
	private double freeLa, freeLo;
	private float downX, downY, lastX, lastY;
	private boolean dragging;
	private String street = "";
	private String note = "";
	private long noteUntil;
	private NavGuide curG;
	private CompassPanel.Town curTo;
	private NavRoute.Route curRoute;
	private final RectF sheet = new RectF(), bHome = new RectF();
	/** v2.330: the map of the streets (ORDINARY), opened from the map and showing the emergency navigation (FROMMAP), the place chosen and the way to it. */
	private boolean ordinary, fromMap, walk, destWorking, pinching;
	private String destName = "", toName = "";
	private double destLa = Double.NaN, destLo = Double.NaN;
	private NavRoute.Route destRoute;
	private NavGuide destGuide;
	private float speed;
	private float pinchD0, pinchMpp0;
	private double pinchLa0, pinchLo0;
	private final RectF bSearch = new RectF(), bSos = new RectF(), bHotel = new RectF(), bCar = new RectF(), bSave = new RectF(), bGo = new RectF(), bOff = new RectF(),
			bStop = new RectF(), bSend2 = new RectF(), box = new RectF();
	private final List<RectF> used = new ArrayList<RectF>();
	private NavGuide shown;
	private NavRoute.Route shownFor;
	private LocationManager lm;
	private double asked = Double.NaN, askedLo = Double.NaN;
	private final Runnable again = new Runnable() {
		public void run() {
			if (!open) return;
			if (!Double.isNaN(lat)) street = Nav.streetAt(lat, lon);
			if (NavService.running() && Nav.ret == null && Nav.guide == null && pick < 3 && Nav.routes[pick] != null) Nav.follow(pick);
			invalidate();
		}
	};
	// Where the parts are, for the taps.
	private final RectF bClose = new RectF(), bBanner = new RectF(), bCall = new RectF(), bSend = new RectF(), bGuide = new RectF(), bStopG = new RectF(), bGet = new RectF(),
			bIn = new RectF(), bOut = new RectF(), map = new RectF();
	private final RectF[] tab = { new RectF(), new RectF(), new RectF() };

	private final LocationListener fix = new LocationListener() {
		public void onLocationChanged(Location l) {
			take(l);
		}

		public void onStatusChanged(String s, int i, Bundle b) {
		}

		public void onProviderEnabled(String s) {
		}

		public void onProviderDisabled(String s) {
		}
	};

	NavPanel(Context c, Typeface reg, Typeface bold) {
		super(c);
		this.reg = reg;
		this.bold = bold;
		dp = c.getResources().getDisplayMetrics().density;
		setVisibility(GONE);
		setClickable(true);
		setAccessibilityDelegate(new View.AccessibilityDelegate() {
			@Override
			public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider(View host) {
				return provider;
			}
		});
	}

	// --- v2.331: the buttons drawn on the canvas, named for TalkBack ----------------------------------------------

	private void named(List<Object[]> l, RectF r, String label) {
		if (!r.isEmpty()) l.add(new Object[] { r, label });
	}

	private List<Object[]> a11yItems() {
		List<Object[]> l = new ArrayList<Object[]>();
		if (!open) return l;
		named(l, bClose, ordinary ? (walk || !Double.isNaN(destLa) ? Tr.t("Back", "Înapoi") : Tr.t("Close", "Închide")) : fromMap ? Tr.t("Back", "Înapoi") : Tr.t("Close", "Închide"));
		if (ordinary) {
			named(l, bSos, Tr.t("Emergency navigation", "Navigare de urgență"));
			named(l, bGrab, sheetMin ? Tr.t("Make the sheet larger", "Mărește fereastra") : Tr.t("Make the sheet smaller", "Micșorează fereastra"));
			named(l, bGoNav, NavService.running() ? Tr.t("Back to the navigation", "Înapoi la navigare") : Tr.t("Navigation to the nearest town", "Navigare spre cea mai apropiată localitate"));
			named(l, bTrailBtn, Tr.t("My trail", "Urma mea"));
			named(l, bZone, Tr.t("Save the zone (offline)", "Salvează zona (fără internet)"));
			named(l, bCont, Tr.t("Continue", "Continuă"));
			named(l, bNew, Tr.t("Start a new one", "Începe una nouă"));
			named(l, bTrailClose, Tr.t("Close", "Închide"));
			named(l, bTrailDel, Tr.t("Delete the trail", "Șterge urma"));
			named(l, bQuiet, Tr.t("Screen off", "Ecran stins"));
			named(l, bStop, Tr.t("Stop going back", "Oprește întoarcerea"));
		} else {
			named(l, bGrab, sheetMin ? Tr.t("Make the sheet larger", "Mărește fereastra") : Tr.t("Make the sheet smaller", "Micșorează fereastra"));
			boolean several = !OffMaps.eu(country) && Emergency.list(country) != null;
			named(l, bCall, several ? Tr.t("Emergency numbers", "Numere de urgență") : Tr.t("Call ", "Sună ") + Emergency.of(country)[0]);
			named(l, bSend, Tr.t("Send the position", "Trimite poziția"));
			for (int i = 0; i < 3 && i < near.towns.size(); i++) named(l, tab[i], near.towns.get(i).name);
			named(l, bGuide, NavService.running() ? Tr.t("My trail", "Urma mea") : Tr.t("Start the navigation", "Pornește navigarea"));
			named(l, bStopG, Tr.t("Stop the guidance", "Oprește ghidarea"));
		}
		named(l, bGet, Tr.t("Download the map of this area", "Descarcă harta zonei"));
		named(l, bIn, Tr.t("Zoom in", "Mărește"));
		named(l, bOut, Tr.t("Zoom out", "Micșorează"));
		named(l, bHome, Tr.t("Back to my position", "Înapoi la poziția mea"));
		return l;
	}

	private final android.view.accessibility.AccessibilityNodeProvider provider = new android.view.accessibility.AccessibilityNodeProvider() {
		@Override
		public android.view.accessibility.AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
			List<Object[]> l = a11yItems();
			if (id == android.view.accessibility.AccessibilityNodeProvider.HOST_VIEW_ID) {
				android.view.accessibility.AccessibilityNodeInfo info = android.view.accessibility.AccessibilityNodeInfo.obtain(NavPanel.this);
				onInitializeAccessibilityNodeInfo(info);
				for (int i = 0; i < l.size(); i++) info.addChild(NavPanel.this, i + 1);
				return info;
			}
			if (id < 1 || id > l.size()) return null;
			RectF rf = (RectF) l.get(id - 1)[0];
			android.view.accessibility.AccessibilityNodeInfo info = android.view.accessibility.AccessibilityNodeInfo.obtain(NavPanel.this, id);
			info.setPackageName(getContext().getPackageName());
			info.setClassName("android.widget.Button");
			info.setContentDescription((String) l.get(id - 1)[1]);
			info.setParent(NavPanel.this);
			android.graphics.Rect r = new android.graphics.Rect();
			rf.roundOut(r);
			info.setBoundsInParent(r);
			int[] loc = new int[2];
			getLocationOnScreen(loc);
			r.offset(loc[0], loc[1]);
			info.setBoundsInScreen(r);
			info.setClickable(true);
			info.setEnabled(true);
			info.setVisibleToUser(true);
			info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
			return info;
		}

		@Override
		public boolean performAction(int id, int action, Bundle args) {
			List<Object[]> l = a11yItems();
			if (id == android.view.accessibility.AccessibilityNodeProvider.HOST_VIEW_ID) return performAccessibilityAction(action, args);
			if (id < 1 || id > l.size()) return false;
			if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) {
				RectF rf = (RectF) l.get(id - 1)[0];
				long t = android.os.SystemClock.uptimeMillis();
				MotionEvent d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, rf.centerX(), rf.centerY(), 0);
				MotionEvent u = MotionEvent.obtain(t, t + 40, MotionEvent.ACTION_UP, rf.centerX(), rf.centerY(), 0);
				onTouchEvent(d);
				onTouchEvent(u);
				d.recycle();
				u.recycle();
				return true;
			}
			if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS || action == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS) {
				android.view.accessibility.AccessibilityEvent e = android.view.accessibility.AccessibilityEvent.obtain(
						action == android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS ? android.view.accessibility.AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED : android.view.accessibility.AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
				e.setSource(NavPanel.this, id);
				e.setPackageName(getContext().getPackageName());
				if (getParent() != null) getParent().requestSendAccessibilityEvent(NavPanel.this, e);
				return true;
			}
			return false;
		}
	};

	boolean isOpen() {
		return open;
	}

	void setOnClose(Runnable r) {
		onClose = r;
	}

	void heading(float h) {
		if (!open) return;
		if (Float.isNaN(heading) || Float.isNaN(h) || Math.abs(((h - heading + 540) % 360) - 180) > 1.5f) {
			heading = h;
			invalidate();
		}
	}

	/** Opens the window at the town (LA, LO until the phone gives its own place). */
	void show(Cities cities, double la, double lo, float head, boolean dark, boolean imperial) {
		this.cities = cities;
		this.dark = dark;
		this.imperial = imperial;
		heading = head;
		lat = la;
		lon = lo;
		acc = Float.NaN;
		townOnly = true;
		banner = true;
		ordinary = false;
		fromMap = false;
		zoom = 1;
		mode = NavService.running() ? 1 : 0;
		street = "";
		NavFetch.listener = new Runnable() {
			public void run() {
				post(new Runnable() {
					public void run() {
						if (!open) return;
						if (Nav.working) {
							postDelayed(this, 600);
							return;
						}
						asked = Double.NaN;
						askedLo = Double.NaN;
						refresh(false);
						invalidate();
					}
				});
			}
		};
		pick = Nav.guiding.length() > 0 ? Nav.picked : 0;
		open = true;
		Log.screen = new Log.Screen() {
			public String now() {
				return "NAVIGARE ecran " + (ordinary ? new String[] { "poziția", "urma", "întoarcere", "oprită" }[Math.max(0, Math.min(3, scr))] : "navigare spre localitate") + ", mod " + mode + ", " + String.format(java.util.Locale.US, "%.1f", mpp)
						+ " m/px, drumuri " + Nav.ways.size() + ", urmă " + (Nav.trail == null ? "-" : String.valueOf(Nav.trail.size())) + ", navigarea " + (NavService.running() ? "rulează" : Nav.isOn(getContext()) ? "oprită" : "nu e pornită")
						+ ", caseta " + (sheetMin ? "mică" : "mare") + ", relief " + (Relief.working ? "se salvează" : "gata");
			}
		};
		Context ctx = getContext();
		lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
		viewing = false;
		realLa = Double.NaN;
		realLo = Double.NaN;
		if (wantView && !Double.isNaN(la)) {
			Location b0 = Locator.allowed(ctx) ? Locator.lastKnown(ctx) : null;
			boolean fresh = b0 != null && System.currentTimeMillis() - b0.getTime() < 30 * 60000L;
			if (b0 != null) {
				realLa = b0.getLatitude();
				realLo = b0.getLongitude();
			}
			viewing = !fresh || CompassPanel.km(realLa, realLo, la, lo) > 3;
			if (viewing) {
				lat = la;
				lon = lo;
				mode = 2;
				freeLa = la;
				freeLo = lo;
				freeMpp = 2.0f;
			}
		}
		wantView = false;
		if (Locator.allowed(ctx) && lm != null) {
			try {
				Location best = Locator.lastKnown(ctx);
				if (best != null && System.currentTimeMillis() - best.getTime() < 30 * 60000L) take(best);
				if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000, 0, fix);
				else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000, 0, fix);
			} catch (SecurityException e) {
				Log.w(ctx, "NAVIGARE", "fără permisiunea locației: " + e);
			}
		}
		refresh(true);
		Log.i(ctx, "NAVIGARE", "fereastra NAVIGARE deschisă" + (townOnly ? ", coordonatele localității" : ", coordonate GPS"));
		setVisibility(VISIBLE);
		invalidate();
	}

	void hide() {
		if (!open) return;
		open = false;
		Log.screen = null;
		NavFetch.listener = null;
		try {
			if (lm != null) lm.removeUpdates(fix);
		} catch (RuntimeException e) {
			// nothing to remove
		}
		setVisibility(GONE);
		if (onClose != null) onClose.run();
	}

	/** v2.340: the app goes to the background by mistake: the window and its screen stay as they are, only the GPS of the window rests. */
	void pause() {
		if (!open) return;
		try {
			if (lm != null) lm.removeUpdates(fix);
		} catch (RuntimeException e) {
			// nothing to remove
		}
		removeCallbacks(again);
	}

	/** v2.340: back in the app: same screen, same data; the GPS of the window listens again. */
	void resume() {
		if (!open) return;
		Context ctx = getContext();
		try {
			if (lm == null) lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
			if (Locator.allowed(ctx) && lm != null) {
				lm.removeUpdates(fix);
				if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000, 0, fix);
				else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000, 0, fix);
			}
		} catch (RuntimeException e) {
			Log.w(ctx, "NAVIGARE", "GPS-ul ferestrei nu a repornit: " + e);
		}
		postDelayed(again, 300);
		invalidate();
	}

	private void take(Location l) {
		if (viewing) {
			realLa = l.getLatitude();
			realLo = l.getLongitude();
			if (CompassPanel.km(realLa, realLo, lat, lon) > 1.5) {
				invalidate();
				return;
			}
			// the phone has come to the town: the map follows it
			viewing = false;
			mode = 1;
		}
		lat = l.getLatitude();
		lon = l.getLongitude();
		acc = l.hasAccuracy() ? l.getAccuracy() : Float.NaN;
		townOnly = false;
		speed = l.hasSpeed() ? l.getSpeed() * 3.6f : 0;
		refresh(false);
		street = Nav.streetAt(lat, lon);
		NavGuide g = guide();
		if (g != null && !NavService.running()) g.update(lat, lon, l.hasBearing() && l.hasSpeed() && l.getSpeed() > 0.7f ? l.getBearing() : -1, l.hasSpeed() ? l.getSpeed() : 0, System.currentTimeMillis());
		invalidate();
	}

	/** The towns near, the roads and the ways when the phone has moved (or at the start), the roads fetched when missing. */
	private void refresh(boolean first) {
		if (Double.isNaN(lat)) return;
		Bld.ensure(getContext(), lat, lon, new Runnable() {
			public void run() {
				post(again);
			}
		});
		near = Nav.near(getContext(), cities, lat, lon);
		country = Nav.country(getContext(), cities, lat, lon);
		if (pick >= near.towns.size()) pick = 0;
		boolean moved = Double.isNaN(asked) || CompassPanel.km(lat, lon, asked, askedLo) > 0.15;
		if (moved && !Nav.working) {
			asked = lat;
			askedLo = lon;
			Nav.prepare(getContext(), lat, lon, near.towns, new Runnable() {
				public void run() {
					post(again);
				}
			});
			if (!townOnly || viewing) autoGet(false);
		}
	}

	/**
	 * The map of our own (county / region, from GitHub or Drive) first; the roads of OpenStreetMap only where we
	 * have none. FORCE: the user pressed the button, so everything is asked again.
	 */
	private void autoGet(final boolean force) {
		final Context ctx = getContext();
		if (Double.isNaN(lat) || NavFetch.hasPrepared(ctx, lat, lon)) return;
		NavFetch.warm(ctx, cities, lat, lon, force, new Runnable() {
			public void run() {
				post(new Runnable() {
					public void run() {
						if (!open || Double.isNaN(lat) || NavFetch.busy()) return;
						if (!force && NavFetch.has(getContext(), lat, lon, 4)) return;
						List<double[]> t = new ArrayList<double[]>();
						for (CompassPanel.Town x : near.towns) if (!Double.isNaN(x.lat)) t.add(new double[] { x.lat, x.lon });
						NavFetch.ensure(getContext(), lat, lon, t);
					}
				});
			}
		});
	}

	/** The follower of the way shown: the one the screen-off guidance uses, else one made here. */
	private NavGuide guide() {
		if (ordinary) return activeGuide();
		NavRoute.Route r = pick < 3 ? Nav.routes[pick] : null;
		if (r == null) return null;
		NavGuide gd = Nav.guide; // v2.343: one read (another thread can clear it)
		if (gd != null && Nav.picked == pick && gd.route == r) return gd;
		if (shown == null || shownFor != r) {
			shown = new NavGuide(r);
			shownFor = r;
			if (!Double.isNaN(lat)) shown.update(lat, lon, -1, 0, 0);
		}
		return shown;
	}

	/** v2.331 (Viorel): the map follows the size of the text of the app (and of Android); 1.5 at 100 % makes the texts 15-18 sp and the buttons 48 dp. */
	private float uk() {
		float k = 1.5f * TextSize.get(getContext()) * getResources().getConfiguration().fontScale;
		return Math.max(1.4f, Math.min(2.3f, k));
	}

	// --- Drawing helpers ----------------------------------------------------------------------------------

	private void text(Canvas c, String s, float x, float y, float size, int color, boolean b, Paint.Align a) {
		p.setStyle(Paint.Style.FILL);
		p.setTypeface(b ? bold : reg);
		p.setTextSize(size);
		p.setTextAlign(a);
		p.setColor(color);
		Paint.FontMetrics fm = p.getFontMetrics();
		c.drawText(s, x, y - (fm.ascent + fm.descent) / 2, p);
	}

	/** Bold text with an edge of color EDGE (W wide) around it. */
	private void halo(Canvas c, String s, float x, float y, float size, int color, int edge, float w) {
		p.setTypeface(bold);
		p.setTextSize(size);
		p.setTextAlign(Paint.Align.CENTER);
		Paint.FontMetrics fm = p.getFontMetrics();
		float by = y - (fm.ascent + fm.descent) / 2;
		p.setStyle(Paint.Style.STROKE);
		p.setStrokeWidth(w);
		p.setStrokeJoin(Paint.Join.ROUND);
		p.setColor(edge);
		c.drawText(s, x, by, p);
		p.setStyle(Paint.Style.FILL);
		p.setColor(color);
		c.drawText(s, x, by, p);
	}

	private float width(String s, float size, boolean b) {
		p.setTypeface(b ? bold : reg);
		p.setTextSize(size);
		return p.measureText(s);
	}

	/** S shrunk to fit MAXW. */
	private float fit(String s, float size, boolean b, float maxW) {
		while (size > 9 && width(s, size, b) > maxW) size *= 0.94f;
		return size;
	}

	private List<String> wrap(String s, float size, boolean b, float maxW) {
		List<String> out = new ArrayList<String>();
		String line = "";
		for (String w : s.split(" ")) {
			String t = line.length() == 0 ? w : line + " " + w;
			if (width(t, size, b) > maxW && line.length() > 0) {
				out.add(line);
				line = w;
			} else line = t;
		}
		if (line.length() > 0) out.add(line);
		return out;
	}

	private void fill(int color) {
		p.setStyle(Paint.Style.FILL);
		p.setColor(color);
	}

	private void stroke(int color, float w) {
		p.setStyle(Paint.Style.STROKE);
		p.setColor(color);
		p.setStrokeWidth(w);
	}

	private static int alpha(int c, float a) {
		return ((int) (a * 255) << 24) | (c & 0xFFFFFF);
	}

	private String dist(double m) {
		return NavGuide.distance(m, imperial);
	}

	// --- The window -----------------------------------------------------------------------------------------

	@Override
	protected void onDraw(Canvas c) {
		if (!open) return;
		if (ordinary) {
			drawOrdinary(c);
			return;
		}
		clearOrdinaryRects();
		int W = getWidth(), H = getHeight();
		int[] k = Theme.colors(dark);
		int page = k[0], ink = k[1], dim = k[2], line = k[3], boxC = k[5], accent = k[10];
		int red = dark ? 0xFFF87171 : 0xFFD64545;
		boolean land = W > H;
		float u = Math.min(W, H) / 1080f * uk();
		if (Math.min(W, H) / dp >= 600) u *= 0.85f;
		fill(page);
		c.drawRect(0, 0, W, H, p);
		// v2.354: under the lower part (landscape: under the right column) stands the (?) button
		float m = 28 * u, top = 52 * u, bot = H - Math.max(40 * u, HelpButton.ROOM * dp);
		boolean has = !Nav.ways.isEmpty();
		CompassPanel.Town to = pick < near.towns.size() ? near.towns.get(pick) : null;
		NavRoute.Route route = pick < 3 ? Nav.routes[pick] : null;
		NavGuide g = guide();
		curG = g;
		curTo = to;
		curRoute = route;
		String[] em = Emergency.of(country);
		// What the lower part needs.
		String warn = !has ? Tr.t("The roads of this area are not on the phone yet. Now only the compass can guide you. When there is internet, the app downloads them by itself and shows you a way.",
				"Drumurile acestei zone nu sunt încă în telefon. Acum te poate ghida doar busola. Când apare internet, aplicația le descarcă singură și îți arată un traseu.")
				: Tr.t("NAVIGATION: go along roads to the nearest settlement and ask for help. Off the roads there can be wild animals, deep rivers, cliffs.",
						"NAVIGARE: mergi pe drumuri spre cea mai apropiată așezare și cere ajutor. În afara drumurilor pot fi animale sălbatice, râuri adânci, stânci.");
		float colX, colW, f = 1;
		bBanner.setEmpty();
		float bannerH = 0;
		List<String> bl = null;
		float fs = 31 * u;
		if (land) {
			float mw = (W - 3 * m) * 0.5f;
			map.set(m, top, m + mw, H - 40 * u);
			colX = map.right + m;
			colW = W - m - colX;
		} else {
			colX = m;
			colW = W - 2 * m;
		}
		if (banner) {
			bl = wrap(warn, fs, false, colW - 190 * u);
			bannerH = (36 + bl.size() * 42) * u + 20 * u;
		}
		float gpsH = 112 * u, tabsH = 108 * u, insH = 0, statH = 50 * u, btnH = 98 * u, gap = 16 * u;
		boolean routeOk = route != null && g != null;
		boolean navOn = NavService.running();
		boolean guideBtn = routeOk || navOn;
		Trail trl = Nav.trail;
		float trH = navOn ? 78 * u : 0;
		boolean getBtn = !routeOk && !NavFetch.busy() && NetJob.online(getContext());
		boolean smallE = sheetMin && !land; // v2.341: the lower part made small: one card with where you go
		float smallH = 170 * u;
		float lowH = smallE ? smallH : gpsH + gap + tabsH + gap + statH + (navOn ? gap + trH : 0) + (guideBtn || getBtn ? gap + btnH : 0);
		float y = top;
		if (land) {
			float need = lowH + (banner ? bannerH + gap : 0);
			f = Math.min(1, (bot - top) / need);
			gpsH *= f; tabsH *= f; insH *= f; statH *= f; btnH *= f; gap *= f; bannerH *= f; trH *= f;
		} else {
			if (banner) {
				drawBanner(c, colX, y, colW, bannerH, bl, fs, red, ink, dim, u);
				y += bannerH + gap;
			}
			float lowTop = bot - lowH;
			if (!smallE && lowTop < y + 360 * u) {
				f = Math.max(0.6f, (bot - y - 360 * u) / lowH);
				gpsH *= f; tabsH *= f; insH *= f; statH *= f; btnH *= f; gap *= f; trH *= f;
				lowH = gpsH + gap + tabsH + gap + statH + (navOn ? gap + trH : 0) + (guideBtn || getBtn ? gap + btnH : 0);
				lowTop = bot - lowH;
			}
			map.set(m, y, W - m, lowTop - gap);
		}
		// The map (or the compass when there are no roads).
		c.save();
		c.clipRect(map);
		fill(dark ? 0xFF0A1020 : 0xFFEEF1F5);
		c.drawRect(map, p);
		if (has || (!Double.isNaN(lat) && Relief.covers(getContext(), lat, lon))) drawMap(c, route, to, u, ink, dim, accent, red); // v2.340: the relief is a map too
		else drawDial(c, map, u, ink, dim, accent, red);
		c.restore();
		stroke(Glass.edge(dark), 2 * u);
		c.drawRoundRect(map, 30 * u, 30 * u, p);
		overlays(c, u, ink, dim, red, has);
		if (!land) {
			// the line to pull: small / large lower part
			float hy = map.bottom + (smallE ? 8 : gap / 2) * u - (smallE ? 0 : 4 * u);
			bGrab.set(map.left, map.bottom - 30 * u, map.right, map.bottom + (smallE ? 40 : gap + 24) * u);
			fill(Glass.alpha(dim, 0.75f));
			c.drawRoundRect(new RectF(W / 2f - 42 * u, map.bottom + (smallE ? 10 : 4) * u, W / 2f + 42 * u, map.bottom + (smallE ? 18 : 12) * u), 4 * u, 4 * u, p);
		}
		if (smallE) {
			RectF cd = new RectF(m, map.bottom + 28 * u, W - m, bot);
			fill(Glass.card(dark));
			c.drawRoundRect(cd, 34 * u, 34 * u, p);
			stroke(Glass.edge(dark), 2 * u);
			c.drawRoundRect(cd, 34 * u, 34 * u, p);
			float ar = Math.min(60 * u, cd.height() * 0.36f), acx = cd.right - 28 * u - ar, acy = cd.centerY();
			float tw0 = cd.width() - 56 * u - 2 * ar - 24 * u;
			String nm = to == null ? Tr.t("Waiting for the position…", "Aștept poziția…") : to.name;
			text(c, nm, cd.left + 28 * u, cd.top + cd.height() * 0.36f, fit(nm, 50 * u, true, tw0), ink, true, Paint.Align.LEFT);
			String st = to == null ? "" : routeOk ? dist(g.remaining) + " " + Tr.t("on the way", "pe drum") + " · " + CompassPanel.dir8(to.bearing) + " " + Math.round(to.bearing) + "°" : "≈ " + dist(to.km * 1000) + " · " + CompassPanel.dir8(to.bearing) + " " + Math.round(to.bearing) + "°";
			text(c, st, cd.left + 28 * u, cd.top + cd.height() * 0.72f, fit(st, 32 * u, false, tw0), dim, false, Paint.Align.LEFT);
			if (to != null) {
				// the arrow: toward the town, relative to where the phone points
				float ang = (float) (to.bearing - (Float.isNaN(heading) ? 0 : heading));
				fill(alpha(accent, 0.14f));
				c.drawCircle(acx, acy, ar, p);
				stroke(accent, 3 * u);
				c.drawCircle(acx, acy, ar, p);
				c.save();
				c.rotate(ang, acx, acy);
				Path ap = new Path();
				ap.moveTo(acx, acy - ar * 0.72f);
				ap.lineTo(acx + ar * 0.42f, acy + ar * 0.5f);
				ap.lineTo(acx, acy + ar * 0.22f);
				ap.lineTo(acx - ar * 0.42f, acy + ar * 0.5f);
				ap.close();
				fill(accent);
				c.drawPath(ap, p);
				c.restore();
			}
			bGuide.setEmpty();
			bGet.setEmpty();
			bStopG.setEmpty();
			return;
		}
		// The column / the lower part.
		float x = colX, w = colW;
		float yy = land ? top : lowTopOf(bot, gpsH, tabsH, insH, statH + (navOn ? gap + trH : 0), btnH, gap, guideBtn || getBtn);
		if (land && banner) {
			drawBanner(c, x, yy, w, bannerH, wrapFor(warn, fs * f, w - 190 * u * f), fs * f, red, ink, dim, u * f);
			yy += bannerH + gap;
		}
		// GPS box
		RectF gb = new RectF(x, yy, x + w, yy + gpsH);
		stroke(ink, 2 * u);
		c.drawRoundRect(gb, 28 * u, 28 * u, p);
		text(c, Tr.t("GPS COORDINATES", "COORDONATE GPS"), x + 28 * u, yy + gpsH * 0.27f, 26 * u * f, dim, true, Paint.Align.LEFT);
		String co = Double.isNaN(lat) ? "–" : String.format(Locale.US, "%.5f° %s  %.5f° %s", Math.abs(lat), lat >= 0 ? "N" : "S", Math.abs(lon), lon >= 0 ? "E" : (Tr.ro() ? "V" : "W")).replace('.', Tr.dot());
		float cs = fit(co, 48 * u * f, true, w - 56 * u);
		text(c, co, x + 28 * u, yy + gpsH * 0.66f, cs, ink, true, Paint.Align.LEFT);
		String pr = townOnly ? Tr.t("the town (no GPS yet)", "localitatea (fără GPS)") : Float.isNaN(acc) ? "" : Tr.t("accuracy ", "precizie ") + "±" + Math.round(imperial ? acc * 3.28084 : acc) + (imperial ? " ft" : " m");
		String gl = Tr.t("GPS COORDINATES", "COORDONATE GPS");
		float gls = 26 * u * f, free = w - 56 * u - width(gl, gls, true) - 20 * u;
		if (free < 80 * u) { // big text: the second label would run into the first one
			text(c, pr, x + 28 * u, yy + gpsH * 0.27f + 0f, 0.1f, dim, false, Paint.Align.LEFT);
		} else text(c, pr, x + w - 28 * u, yy + gpsH * 0.27f, fit(pr, gls, false, free), dim, false, Paint.Align.RIGHT);
		yy += gpsH + gap;
		// The three towns
		float tw = (w - 2 * 14 * u) / 3;
		for (int i = 0; i < 3; i++) {
			tab[i].set(x + i * (tw + 14 * u), yy, x + i * (tw + 14 * u) + tw, yy + tabsH);
			if (i >= near.towns.size()) {
				tab[i].setEmpty();
				continue;
			}
			CompassPanel.Town t = near.towns.get(i);
			boolean sel = i == pick;
			fill(sel ? alpha(CompassPanel.TOWN_COL[i], dark ? 0.22f : 0.16f) : Glass.card(dark));
			c.drawRoundRect(tab[i], 24 * u, 24 * u, p);
			stroke(sel ? accent : Glass.edge(dark), (sel ? 3 : 2) * u);
			c.drawRoundRect(tab[i], 24 * u, 24 * u, p);
			CompassPanel.houseMark(c, p, tab[i].left + 38 * u, tab[i].centerY(), 17 * u, CompassPanel.TOWN_COL[i], boxC);
			float tx = tab[i].left + 58 * u, mw = tab[i].right - tx - 8 * u;
			float ns = 30 * u * f;
			List<String> nl = null;
			if (width(t.name, ns, true) > mw) { // a long name: two lines at the biggest size that fits, not tiny letters
				for (float kk = 0.85f; kk >= 0.5f && nl == null; kk -= 0.05f) {
					List<String> tr = wrap(t.name, 30 * u * f * kk, true, mw);
					boolean ok = tr.size() <= 2;
					for (String q : tr) if (width(q, 30 * u * f * kk, true) > mw) ok = false;
					if (ok) { nl = tr; ns = 30 * u * f * kk; }
				}
				if (nl == null) ns = fit(t.name, 30 * u * f, true, mw);
			}
			if (nl == null) text(c, t.name, tx, tab[i].top + tabsH * 0.34f, ns, ink, true, Paint.Align.LEFT);
			else for (int q = 0; q < nl.size(); q++) text(c, nl.get(q), tx, tab[i].top + tabsH * (0.25f + 0.25f * q), ns, ink, true, Paint.Align.LEFT);
			NavRoute.Route r = i < 3 ? Nav.routes[i] : null;
			String d = r != null ? dist(r.meters) : "≈ " + dist(t.km * 1000);
			text(c, d, tx, tab[i].top + tabsH * 0.82f, fit(d, 25 * u * f, false, mw), dim, false, Paint.Align.LEFT);
		}
		yy += tabsH + gap;
		// (the next turn is in the glass sheet over the map)
		// The numbers
		fill(Glass.edge(dark));
		c.drawRect(x, yy - gap / 2, x + w, yy - gap / 2 + Math.max(1, dp), p);
		String s1 = routeOk ? dist(g.remaining) + " " + Tr.t("on the way", "pe drum") : to != null ? "≈ " + dist(to.km * 1000) : "–";
		String s2 = routeOk ? NavGuide.walk(g.remaining) + " " + Tr.t("on foot", "pe jos") : "";
		String s3 = to == null ? "" : CompassPanel.dir8(to.bearing) + " " + Math.round(to.bearing) + "° " + Tr.t("direction", "direcția");
		// v2.347: measured as drawn (the first one bold), with room between; the middle one sits between its neighbours
		float sw = 28 * u * f, gp = 24 * u;
		float used = width(s1, sw, true) + width(s2, sw, false) + width(s3, sw, false);
		if (used > w - 2 * gp) sw *= (w - 2 * gp) / used;
		float w1 = width(s1, sw, true), w3 = width(s3, sw, false);
		text(c, s1, x, yy + statH / 2, sw, ink, true, Paint.Align.LEFT);
		text(c, s2, x + w1 + (w - w1 - w3) / 2, yy + statH / 2, sw, dim, false, Paint.Align.CENTER);
		text(c, s3, x + w, yy + statH / 2, sw, dim, false, Paint.Align.RIGHT);
		yy += statH + gap;
		if (navOn) {
			// v2.340: the trail line: how many points, when the last was saved, what the GPS does
			RectF tb = new RectF(x, yy, x + w, yy + trH);
			int tc = dark ? 0xFF4FD1C5 : 0xFF0E8C8C;
			fill(alpha(tc, dark ? 0.14f : 0.08f));
			c.drawRoundRect(tb, 22 * u, 22 * u, p);
			stroke(tc, 2 * u);
			c.drawRoundRect(tb, 22 * u, 22 * u, p);
			int np = trl == null ? 0 : trl.size();
			String l1 = np == 0 ? Tr.t("Trail: the first point is being saved", "Urma: se salvează primul punct")
					: np == 1 ? fmt("Trail: 1 point · last %s", "Urma: 1 punct · ultimul %s", ago(trl.pts.get(0).time))
					: fmt("Trail: %s points · last %s", "Urma: %s puncte · ultimul %s", many(np), ago(trl.pts.get(np - 1).time));
			text(c, l1, tb.left + 22 * u, tb.top + trH * 0.36f, fit(l1, 29 * u * f, true, tb.width() - 44 * u), ink, true, Paint.Align.LEFT);
			String l2 = Tr.t("New point every 10 min if you moved over 100 m", "Punct nou la 10 min, dacă te miști peste 100 m");
			text(c, l2, tb.left + 22 * u, tb.top + trH * 0.76f, fit(l2, 24 * u * f, false, tb.width() - 44 * u), dim, false, Paint.Align.LEFT);
			yy += trH + gap;
		}
		// (the call and the send-position buttons are the round buttons on the map, v2.330)
		float bw = (w - 18 * u) * 0.5f;
		bGuide.setEmpty();
		bGet.setEmpty();
		bStopG.setEmpty();
		if (guideBtn) {
			// v2.331 (macheta 06): two buttons side by side, "Screen off" and "Stop the guidance"
			bGuide.set(x, yy, x + bw, yy + btnH);
			bStopG.set(x + bw + 18 * u, yy, x + w, yy + btnH);
			boolean on = NavService.running();
			hug(bGuide, on ? Tr.t("My trail", "Urma mea") : Tr.t("Start the navigation", "Pornește navigarea"), bStopG, Tr.t("Stop the guidance", "Oprește ghidarea"), u);
			pillButton(c, bGuide, on ? Tr.t("My trail", "Urma mea") : Tr.t("Start the navigation", "Pornește navigarea"), u, on ? ink : accent, Glass.card(dark), on ? (dark ? 0xFF4FD1C5 : 0xFF0E8C8C) : accent, 0);
			pillButton(c, bStopG, Tr.t("Stop the guidance", "Oprește ghidarea"), u, on ? red : dim, 0, on ? red : Glass.edge(dark), 0);
		} else if (getBtn) {
			bGet.set(x, yy, x + w, yy + btnH);
			fill(Glass.card(dark));
			c.drawRoundRect(bGet, btnH / 2, btnH / 2, p);
			stroke(accent, 2 * u);
			c.drawRoundRect(bGet, btnH / 2, btnH / 2, p);
			String gt = Tr.t("Download the roads of this area", "Descarcă drumurile zonei");
			text(c, gt, bGet.centerX(), bGet.centerY(), fit(gt, 36 * u * f, true, w - 60 * u), accent, true, Paint.Align.CENTER);
		}
		if (em[1].length() > 0 && !land) {
			text(c, em[1], x + w / 2, bot + 20 * u, 22 * u, dim, false, Paint.Align.CENTER);
		}
		if (!routeOk && has && to != null) {
			// roads kept but none joins the town
			// (the line above already says so)
		}
	}

	private float lowTopOf(float bot, float gpsH, float tabsH, float insH, float statH, float btnH, float gap, boolean second) {
		return bot - (gpsH + gap + tabsH + gap + statH + (second ? gap + btnH : 0));
	}

	private List<String> wrapFor(String s, float size, float maxW) {
		return wrap(s, size, false, maxW);
	}

	private void drawBanner(Canvas c, float x, float y, float w, float h, List<String> lines, float fs, int red, int ink, int dim, float u) {
		RectF r = new RectF(x, y, x + w, y + h);
		fill(alpha(red, dark ? 0.16f : 0.1f));
		c.drawRoundRect(r, 30 * u, 30 * u, p);
		stroke(red, 2 * u);
		c.drawRoundRect(r, 30 * u, 30 * u, p);
		// a warning triangle
		float tx = x + 62 * u, ty = y + h / 2;
		Path t = new Path();
		t.moveTo(tx, ty - 30 * u);
		t.lineTo(tx + 30 * u, ty + 24 * u);
		t.lineTo(tx - 30 * u, ty + 24 * u);
		t.close();
		fill(red);
		c.drawPath(t, p);
		fill(dark ? 0xFF2B0F10 : 0xFFFFFFFF);
		c.drawRect(tx - 2.5f * u, ty - 12 * u, tx + 2.5f * u, ty + 8 * u, p);
		c.drawCircle(tx, ty + 16 * u, 3 * u, p);
		float ly = y + 20 * u + 21 * u;
		for (int i = 0; i < lines.size(); i++) {
			text(c, lines.get(i), x + 120 * u, ly + i * 42 * u, fs, i == 0 ? ink : ink, i == 0 && false, Paint.Align.LEFT);
		}
		float xr = 36 * u;
		bBanner.set(x + w - 2 * xr - 14 * u, y + h / 2 - xr, x + w - 14 * u, y + h / 2 + xr);
		Glass.drawClose(c, p, bBanner.centerX(), bBanner.centerY(), xr, dark);
	}

	// --- The map ----------------------------------------------------------------------------------------------

	/** only for the probes (v2.343) */
	static Runnable midDraw;
	private double[] wayBox;
	private List<NavRoute.Way> boxFor;

	/** v2.343: gives back the list the boxes were made for; the drawing uses THIS list, never Nav.ways again (another thread swaps it while the relief is drawn) */
	private List<NavRoute.Way> boxes() {
		List<NavRoute.Way> w = Nav.ways;
		if (w == boxFor && wayBox != null) return w;
		double[] bx = new double[w.size() * 4];
		for (int i = 0; i < w.size(); i++) {
			NavRoute.Way y = w.get(i);
			double a = 90, b = 180, c = -90, d = -180;
			for (int j = 0; j < y.lat.length; j++) {
				a = Math.min(a, y.lat[j]);
				c = Math.max(c, y.lat[j]);
				b = Math.min(b, y.lon[j]);
				d = Math.max(d, y.lon[j]);
			}
			bx[4 * i] = a;
			bx[4 * i + 1] = b;
			bx[4 * i + 2] = c;
			bx[4 * i + 3] = d;
		}
		wayBox = bx;
		boxFor = w;
		return w;
	}

	private double mLa, mLo, mpp, mCos;

	private float px(double lo) {
		return (float) (map.centerX() + (lo - mLo) * mCos * 111320 / mpp);
	}

	private float py(double la) {
		return (float) (map.centerY() - (la - mLa) * 110540 / mpp);
	}

	/** Centres the map: the phone, the town and the way fit, times the user's zoom. */
	private void fitMap(NavRoute.Route r, CompassPanel.Town to) {
		if (mode == 1 && !Double.isNaN(lat)) {
			mLa = lat;
			mLo = lon;
			mCos = Math.cos(Math.toRadians(mLa));
			mpp = fixedMpp;
			return;
		}
		if (mode == 2) {
			mLa = freeLa;
			mLo = freeLo;
			mCos = Math.cos(Math.toRadians(mLa));
			mpp = freeMpp;
			return;
		}
		double a = lat, b = lon, c = lat, d = lon;
		if (r != null) for (int i = 0; i < r.lat.length; i++) {
			a = Math.min(a, r.lat[i]);
			c = Math.max(c, r.lat[i]);
			b = Math.min(b, r.lon[i]);
			d = Math.max(d, r.lon[i]);
		}
		Trail tq = Nav.trail; // v2.343: one read
		if (ordinary && (scr == S_TRAIL || scr == S_STOP) && tq != null) for (Trail.Pt q : tq.pts) {
			a = Math.min(a, q.la);
			c = Math.max(c, q.la);
			b = Math.min(b, q.lo);
			d = Math.max(d, q.lo);
		}
		if (ordinary && r == null && !Double.isNaN(destLa)) {
			a = Math.min(a, destLa);
			c = Math.max(c, destLa);
			b = Math.min(b, destLo);
			d = Math.max(d, destLo);
		}
		if (to != null && !Double.isNaN(to.lat)) {
			a = Math.min(a, to.lat);
			c = Math.max(c, to.lat);
			b = Math.min(b, to.lon);
			d = Math.max(d, to.lon);
		}
		mLa = (a + c) / 2;
		mLo = (b + d) / 2;
		mCos = Math.cos(Math.toRadians(mLa));
		double hm = (c - a) * 110540, wm = (d - b) * 111320 * mCos;
		mpp = Math.max(wm / (map.width() * 0.78), hm / (map.height() * 0.78));
		mpp = Math.max(1.5, mpp) / zoom;
		if (zoom != 1) {
			// zoomed: stay on the phone
			mLa = lat;
			mLo = lon;
		}
	}

	private long failAt;

	/** A part of the map could not be drawn: the reason goes in the log (once a minute), the rest of the map is drawn. */
	private void drawFail(String what, Throwable x) {
		long now = System.currentTimeMillis();
		if (now - failAt < 60000) return;
		failAt = now;
		StackTraceElement[] st = x.getStackTrace();
		Log.e(getContext(), "NAVIGARE", "desenarea (" + what + ") a eșuat: " + x.getClass().getName() + (x.getMessage() != null ? " " + x.getMessage() : "") + (st.length > 0 ? " la " + st[0].getClassName().replace("ro.meteoalarm.android.", "") + "." + st[0].getMethodName() + ":" + st[0].getLineNumber() : ""));
	}

	private void drawMap(Canvas c, NavRoute.Route r, CompassPanel.Town to, float u, int ink, int dim, int accent, int red) {
		if (Double.isNaN(lat)) return;
		fitMap(r, to);
		List<NavRoute.Way> ws = boxes();
		double s = mLa - map.height() / 2 * mpp / 110540, n = mLa + map.height() / 2 * mpp / 110540;
		double w = mLo - map.width() / 2 * mpp / (111320 * mCos), e = mLo + map.width() / 2 * mpp / (111320 * mCos);
		try {
			Relief.draw(getContext(), c, p, map, mLa, mLo, mpp, dark, dp);
		} catch (Throwable x) {
			drawFail("relieful", x); // v2.342: a failure of the relief must not stop the app: the map is drawn without it
		}
		if (midDraw != null) midDraw.run(); // only for the probes: lets another thread swap Nav.ways here
		int[] colors = dark ? new int[] { 0xFF39465C, 0xFF46546C, 0xFF4B5A74, 0xFF5B6B86, 0xFF6A7B97, 0xFF7C8DAA, 0xFF8EA0BD }
				: new int[] { 0xFFB9C2D0, 0xFFA9B4C6, 0xFFB4BFD0, 0xFF9AA7BC, 0xFF8895AE, 0xFF7886A1, 0xFF687892 };
		float[] widths = { 3, 4, 4, 6, 8, 10, 12 };
		// v2.331: the buildings under the roads (when the file of the place is on the phone)
		if (mpp < 6) {
			int bf = dark ? 0xFF2B3649 : 0xFFD3DBE8, be = dark ? 0xFF3A4760 : 0xFFB4BFD1;
			try {
				for (Bld b : Bld.get(getContext(), mLa, mLo)) b.draw(c, p, map, mLa, mLo, mpp, bf, be, mpp < 1.8 ? Math.max(1f, dp * 0.6f) : 0);
			} catch (Throwable x) {
				drawFail("clădirile", x);
			}
		}
		p.setStrokeCap(Paint.Cap.ROUND);
		boolean small = mpp > 14;
		for (int cls = 0; cls < 7; cls++) {
			if (small && cls < 2) continue;
			float[] buf = new float[4096];
			int n4 = 0;
			p.setStyle(Paint.Style.STROKE);
			p.setColor(colors[cls]);
			p.setStrokeWidth(Math.max(1.5f * dp, widths[cls] * u * Math.min(1.6f, (float) (6 / Math.max(1, mpp / 3)) + 0.4f)));
			for (int i = 0; i < ws.size(); i++) {
				NavRoute.Way y = ws.get(i);
				if (y.cls != cls) continue;
				if (wayBox[4 * i + 2] < s || wayBox[4 * i] > n || wayBox[4 * i + 3] < w || wayBox[4 * i + 1] > e) continue;
				for (int j = 0; j + 1 < y.lat.length; j++) {
					if (n4 + 4 > buf.length) {
						c.drawLines(buf, 0, n4, p);
						n4 = 0;
					}
					buf[n4++] = px(y.lon[j]);
					buf[n4++] = py(y.lat[j]);
					buf[n4++] = px(y.lon[j + 1]);
					buf[n4++] = py(y.lat[j + 1]);
				}
			}
			if (n4 > 0) c.drawLines(buf, 0, n4, p);
		}
		used.clear();
		{
			float rx = 46 * u;
			used.add(new RectF(px(lon) - rx, py(lat) - rx, px(lon) + rx, py(lat) + rx));
		}
		if (mpp < 3.6) streetNames(c, ws, s, n, w, e, u, ink);
		// The way: blue with a light edge; a dashed line from the phone to where it starts.
		if (r != null) {
			Path path = new Path();
			for (int i = 0; i < r.lat.length; i++) {
				if (i == 0) path.moveTo(px(r.lon[i]), py(r.lat[i]));
				else path.lineTo(px(r.lon[i]), py(r.lat[i]));
			}
			stroke(dark ? 0xFF0A1020 : 0xFFFFFFFF, 24 * u);
			c.drawPath(path, p);
			stroke(dark ? 0xFF7DBEF2 : 0xFF1E63B5, 16 * u);
			c.drawPath(path, p);
			p.setPathEffect(new android.graphics.DashPathEffect(new float[] { 18 * u, 14 * u }, 0));
			stroke(0xFF4F9BE0, 8 * u);
			c.drawLine(px(lon), py(lat), px(r.lon[0]), py(r.lat[0]), p);
			if (ordinary && !Double.isNaN(destLa)) c.drawLine(px(r.lon[r.lon.length - 1]), py(r.lat[r.lat.length - 1]), px(destLo), py(destLa), p);
			p.setPathEffect(null);
		} else if (ordinary && !Double.isNaN(destLa)) {
			p.setPathEffect(new android.graphics.DashPathEffect(new float[] { 22 * u, 16 * u }, 0));
			stroke(dim, 5 * u);
			c.drawLine(px(lon), py(lat), px(destLo), py(destLa), p);
			p.setPathEffect(null);
		} else if (to != null && !Double.isNaN(to.lat)) {
			p.setPathEffect(new android.graphics.DashPathEffect(new float[] { 22 * u, 16 * u }, 0));
			stroke(dim, 5 * u);
			c.drawLine(px(lon), py(lat), px(to.lon), py(to.lat), p);
			p.setPathEffect(null);
		}
		drawTrail(c, u, ink);
		// The towns (the chosen one first, a name that would cover another is left out).
		if (!ordinary) for (int pass = 0; pass < 2; pass++) for (int i = 0; i < near.towns.size(); i++) {
			boolean sel = i == pick;
			if (sel != (pass == 0)) continue;
			CompassPanel.Town t = near.towns.get(i);
			if (Double.isNaN(t.lat)) continue;
			float x = px(t.lon), y = py(t.lat);
			if (x < map.left - 40 * u || x > map.right + 40 * u || y < map.top - 40 * u || y > map.bottom + 40 * u) {
				// off the map: a mark on the edge, toward the town (not under the buttons or the sheet)
				float cx = Math.max(map.left + 36 * u, Math.min(map.right - 36 * u, x)), cy = Math.max(map.top + 36 * u, Math.min(map.bottom - 36 * u, y));
				if (!bIn.isEmpty() && cx > bIn.left - 40 * u && cy > bIn.top - 50 * u) cx = bIn.left - 50 * u;
				if (!sheet.isEmpty() && cy < sheet.bottom + 40 * u) cy = sheet.bottom + 40 * u;
				if (cx > map.right - 140 * u && cy < map.top + 140 * u) cy = map.top + 150 * u; // not under the close button
				CompassPanel.houseMark(c, p, cx, cy, 20 * u, CompassPanel.TOWN_COL[i], dark ? 0xFF0A1020 : 0xFFFFFFFF);
				continue;
			}
			if (!bClose.isEmpty() && Math.abs(x - bClose.centerX()) < bClose.width() * 0.9f && Math.abs(y - bClose.centerY()) < bClose.height() * 0.9f) y = bClose.bottom + 34 * u; // not under the close button
			CompassPanel.houseMark(c, p, x, y, (sel ? 26 : 20) * u, CompassPanel.TOWN_COL[i], dark ? 0xFF0A1020 : 0xFFFFFFFF);
			float ts = 32 * u;
			float tw = width(t.name, ts, true);
			RectF lb = new RectF(x - tw / 2, y - 36 * u - ts * 0.6f, x + tw / 2, y - 36 * u + ts * 0.6f);
			boolean hit = false;
			for (RectF o : used) hit |= RectF.intersects(o, lb);
			if (hit && !sel) continue;
			used.add(lb);
			halo(c, t.name, x, y - 36 * u, ts, ink, dark ? 0xFF0A1020 : 0xFFFFFFFF, 7 * u);
		}
		// The phone: a blue dot, with the direction it is held.
		if (viewing) return;
		float ux = px(lon), uy = py(lat);
		if (!Float.isNaN(heading)) {
			Path cone = new Path();
			double a1 = Math.toRadians(heading - 28), a2 = Math.toRadians(heading + 28);
			float rr = 90 * u;
			cone.moveTo(ux, uy);
			cone.lineTo(ux + rr * (float) Math.sin(a1), uy - rr * (float) Math.cos(a1));
			cone.lineTo(ux + rr * (float) Math.sin(a2), uy - rr * (float) Math.cos(a2));
			cone.close();
			fill(alpha(0xFF3B82F6, 0.28f));
			c.drawPath(cone, p);
		}
		fill(0xFFFFFFFF);
		c.drawCircle(ux, uy, 22 * u, p);
		fill(0xFF3B82F6);
		c.drawCircle(ux, uy, 15 * u, p);
	}

	/**
	 * v2.340: the trail on the map: a line from point to point (a dotted amber one where the navigation was off), the
	 * points (numbered on the trail screens, small dots on the navigation), the target of the way back ringed, the
	 * ones passed on the way back green with a tick.
	 */
	private void drawTrail(Canvas c, float u, int ink) {
		Trail t = Nav.trail;
		if (t == null || t.size() == 0 || Double.isNaN(lat)) return;
		boolean numbered = ordinary && scr != S_POS;
		if (!numbered && !NavService.running()) return;
		int teal = dark ? 0xFF4FD1C5 : 0xFF0E8C8C, okc = dark ? 0xFF5CCB8A : 0xFF1F8A4C, warn = dark ? 0xFFF0B35A : 0xFFB7690F;
		int edge = dark ? 0xFF0A1020 : 0xFFFFFFFF;
		int n = t.size();
		p.setStrokeCap(Paint.Cap.ROUND);
		p.setStrokeJoin(Paint.Join.ROUND);
		Path solid = new Path(), gap = new Path();
		for (int i = 1; i < n; i++) {
			Trail.Pt a = t.pts.get(i - 1), b = t.pts.get(i);
			Path q = b.gap ? gap : solid;
			q.moveTo(px(a.lo), py(a.la));
			q.lineTo(px(b.lo), py(b.la));
		}
		boolean live = NavService.running() && !numbered || scr == S_RET;
		if (live || (ordinary && scr == S_STOP)) {
			Trail.Pt a = t.pts.get(n - 1);
			Path q = scr == S_STOP || !live ? gap : solid;
			q.moveTo(px(a.lo), py(a.la));
			q.lineTo(px(lon), py(lat));
		}
		stroke(edge, 12 * u);
		c.drawPath(solid, p);
		stroke(teal, 7 * u);
		c.drawPath(solid, p);
		p.setPathEffect(new android.graphics.DashPathEffect(new float[] { 2 * u, 22 * u }, 0));
		stroke(warn, 11 * u);
		c.drawPath(gap, p);
		p.setPathEffect(null);
		TrailReturn rt = scr == S_RET ? Nav.ret : null;
		for (int i = 0; i < n; i++) {
			Trail.Pt q = t.pts.get(i);
			float x = px(q.lo), y = py(q.la);
			if (x < map.left - 40 * u || x > map.right + 40 * u || y < map.top - 40 * u || y > map.bottom + 40 * u) continue;
			boolean target = rt != null && i == rt.target;
			boolean done = rt != null && rt.passed >= 0 && i >= rt.passed && i > rt.target && i <= rt.from;
			float rr = numbered ? (target ? 32 : 26) * u : 13 * u;
			if (target) {
				stroke(ink, 5 * u);
				c.drawCircle(x, y, rr + 12 * u, p);
			}
			fill(done ? okc : teal);
			c.drawCircle(x, y, rr, p);
			stroke(edge, 4 * u);
			c.drawCircle(x, y, rr, p);
			if (numbered) {
				int tc = dark ? 0xFF0E1C2A : 0xFFFFFFFF;
				if (done) {
					stroke(tc, 5 * u);
					c.drawLine(x - 10 * u, y + 1 * u, x - 3 * u, y + 9 * u, p);
					c.drawLine(x - 3 * u, y + 9 * u, x + 12 * u, y - 8 * u, p);
				} else text(c, "" + i, x, y, 28 * u, tc, true, Paint.Align.CENTER);
				if (scr == S_TRAIL) {
					float hr = Math.max(rr + 14 * u, 40 * u);
					ptHit.add(new Object[] { new RectF(x - hr, y - hr, x + hr, y + hr), Integer.valueOf(i) });
				}
			}
		}
	}

	/** The names of the streets along them, the big ones first; a name that would cover another is left out. */
	private void streetNames(Canvas c, List<NavRoute.Way> ws, double s, double n, double w, double e, float u, int ink) {
		float ts = 29 * u, th = ts * 1.2f;
		int edge = dark ? 0xFF0A1020 : 0xFFEEF1F5;
		int drawn = 0;
		for (int cls = 6; cls >= 0 && drawn < 80; cls--) for (int i = 0; i < ws.size() && drawn < 80; i++) {
			NavRoute.Way y = ws.get(i);
			if (y.cls != cls || y.name == null || y.name.length() == 0) continue;
			if (wayBox[4 * i + 2] < s || wayBox[4 * i] > n || wayBox[4 * i + 3] < w || wayBox[4 * i + 1] > e) continue;
			float tw = width(y.name, ts, false);
			int bj = -1;
			float bl = 0;
			for (int j = 0; j + 1 < y.lat.length; j++) {
				float ax = px(y.lon[j]), ay = py(y.lat[j]), bx = px(y.lon[j + 1]), by = py(y.lat[j + 1]);
				if (Math.max(ax, bx) < map.left || Math.min(ax, bx) > map.right || Math.max(ay, by) < map.top || Math.min(ay, by) > map.bottom) continue;
				float L = (float) Math.hypot(bx - ax, by - ay);
				if (L > bl) {
					bl = L;
					bj = j;
				}
			}
			if (bj < 0 || bl < tw * 0.9f) continue;
			float ax = px(y.lon[bj]), ay = py(y.lat[bj]), bx = px(y.lon[bj + 1]), by = py(y.lat[bj + 1]);
			float mx = (ax + bx) / 2, my = (ay + by) / 2;
			if (mx < map.left + tw / 2 || mx > map.right - tw / 2 || my < map.top + th || my > map.bottom - th) continue;
			float ang = (float) Math.toDegrees(Math.atan2(by - ay, bx - ax));
			if (ang > 90) ang -= 180;
			if (ang < -90) ang += 180;
			double ca = Math.abs(Math.cos(Math.toRadians(ang))), sa = Math.abs(Math.sin(Math.toRadians(ang)));
			float hw = (float) (tw / 2 * ca + th / 2 * sa), hh = (float) (tw / 2 * sa + th / 2 * ca);
			RectF lb = new RectF(mx - hw, my - hh, mx + hw, my + hh);
			boolean hit = false;
			for (RectF o : used) hit |= RectF.intersects(o, lb);
			if (hit) continue;
			used.add(lb);
			drawn++;
			c.save();
			c.rotate(ang, mx, my);
			halo(c, y.name, mx, my, ts, ink, edge, 8 * u);
			c.restore();
		}
	}

	/** Without roads: the compass with a mark toward each town, in the map's place. */
	private void drawDial(Canvas c, RectF r, float u, int ink, int dim, int accent, int red) {
		float cx = r.centerX(), cy = r.centerY(), R = Math.min(r.width(), r.height()) * 0.36f;
		float hd = Float.isNaN(heading) ? 0 : heading;
		fill(Glass.card(dark));
		c.drawCircle(cx, cy, R, p);
		stroke(Glass.edge(dark), 2 * u);
		c.drawCircle(cx, cy, R, p);
		p.setStrokeCap(Paint.Cap.ROUND);
		for (int b = 0; b < 360; b += 5) {
			double a = Math.toRadians(b - hd);
			boolean lg = b % 30 == 0;
			float r1 = R - 3 * u, r2 = R - R * (lg ? 0.085f : 0.045f);
			stroke(lg ? ink : dim, (lg ? 3 : 1.6f) * u);
			c.drawLine(cx + r1 * (float) Math.sin(a), cy - r1 * (float) Math.cos(a), cx + r2 * (float) Math.sin(a), cy - r2 * (float) Math.cos(a), p);
		}
		String[] d8 = Tr.dirs8();
		for (int i = 0; i < 8; i += 2) {
			double a = Math.toRadians(i * 45 - hd);
			text(c, d8[i], cx + R * 0.72f * (float) Math.sin(a), cy - R * 0.72f * (float) Math.cos(a), R * 0.12f, i == 0 ? accent : ink, true, Paint.Align.CENTER);
		}
		for (int i = 0; i < near.towns.size(); i++) {
			CompassPanel.Town t = near.towns.get(i);
			double a = Math.toRadians(t.bearing - hd);
			float rr = R + 34 * u;
			CompassPanel.houseMark(c, p, cx + rr * (float) Math.sin(a), cy - rr * (float) Math.cos(a), (i == pick ? 24 : 19) * u, CompassPanel.TOWN_COL[i], dark ? 0xFF0A1020 : 0xFFFFFFFF);
		}
		Path tip = new Path();
		tip.moveTo(cx - R * 0.06f, cy - R - 24 * u - R * 0.1f);
		tip.lineTo(cx + R * 0.06f, cy - R - 24 * u - R * 0.1f);
		tip.lineTo(cx, cy - R - 24 * u);
		tip.close();
		fill(red);
		c.drawPath(tip, p);
		String s = Float.isNaN(heading) ? Tr.t("no compass", "fără busolă") : CompassPanel.dir8(heading) + " " + Math.round((heading % 360 + 360) % 360) % 360 + "°";
		text(c, s, cx, cy, R * 0.2f, ink, true, Paint.Align.CENTER);
	}

	/** The glass sheet with the next turn, the status pill, the mini compass, the close, zoom and "back to me" buttons over the map. */
	private void overlays(Canvas c, float u, int ink, int dim, int red, boolean has) {
		float r = 44 * u;
		int bg = Glass.alpha(dark ? 0xFF0A1020 : 0xFFFFFFFF, 0.92f);
		// close
		bClose.set(map.right - 2 * r - 14 * u, map.top + 14 * u, map.right - 14 * u, map.top + 14 * u + 2 * r);
		Glass.drawClose(c, p, bClose.centerX(), bClose.centerY(), r, dark);
		sheet.setEmpty();
		if (has) glassSheet(c, u, ink, dim, red, map.left + 14 * u, map.top + 14 * u, bClose.left - 14 * u, map.height() * 0.3f);
		// v2.330 (Viorel): the call (red, with the handset) and the share-position circles, bottom left of the map; the compass
		// and "back to me" go to the right, above the plus button
		float cr = 62 * u;
		bCall.set(map.left + 14 * u, map.bottom - 14 * u - 2 * cr, map.left + 14 * u + 2 * cr, map.bottom - 14 * u);
		bSend.set(bCall.left, bCall.top - 14 * u - 2 * cr, bCall.right, bCall.top - 14 * u);
		// v2.347: a low map has no room for both one over the other under the turn sheet: side by side
		float under = Math.max(sheet.isEmpty() ? map.top : sheet.bottom, map.top) + 14 * u;
		boolean low = bSend.top < under;
		if (low) { // side by side and a little smaller, to leave room for the compass at their right
			cr = 48 * u;
			bCall.set(map.left + 14 * u, map.bottom - 14 * u - 2 * cr, map.left + 14 * u + 2 * cr, map.bottom - 14 * u);
			bSend.set(bCall.right + 14 * u, bCall.top, bCall.right + 14 * u + 2 * cr, bCall.bottom);
		}
		fill(SOS_RED);
		c.drawCircle(bCall.centerX(), bCall.centerY(), cr, p);
		phone(c, bCall.centerX() + 6 * u, bCall.centerY(), 38 * u, 0xFFFFFFFF);
		fill(bg);
		c.drawCircle(bSend.centerX(), bSend.centerY(), cr, p);
		stroke(Glass.edge(dark), 2 * u);
		c.drawCircle(bSend.centerX(), bSend.centerY(), cr, p);
		shareMark(c, bSend.centerX(), bSend.centerY(), 22 * u, ink);
		float left = (low ? bSend.right : bCall.right) + 14 * u;
		bHome.setEmpty();
		if (has) {
			float R = 52 * u, cx = map.right - 14 * u - 40 * u, zr0 = 40 * u;
			float cy = map.bottom - 14 * u - 4 * zr0 - 28 * u - 14 * u - R;
			// v2.347: it would cover the close button: beside the plus button instead
			boolean beside = cy - R < Math.max(bClose.bottom, under - 14 * u) + 8 * u;
			if (beside) {
				R = 40 * u;
				cx = map.right - 14 * u - 2 * zr0 - 14 * u - R;
				cy = map.bottom - 14 * u - 2 * zr0 - 14 * u - zr0;
			}
			fill(Glass.alpha(dark ? 0xFF0A1020 : 0xFFFFFFFF, 0.88f));
			c.drawCircle(cx, cy, R, p);
			stroke(Glass.edge(dark), 2 * u);
			c.drawCircle(cx, cy, R, p);
			text(c, Tr.dirs8()[0], cx, cy - R * 0.62f, 20 * u, red, true, Paint.Align.CENTER);
			if (!Float.isNaN(heading)) {
				double a = Math.toRadians(heading);
				Path ar = new Path();
				float sx = (float) Math.sin(a), sy = -(float) Math.cos(a), nx = -sy, ny = sx;
				ar.moveTo(cx + sx * R * 0.7f, cy + sy * R * 0.7f);
				ar.lineTo(cx - sx * R * 0.35f + nx * R * 0.28f, cy - sy * R * 0.35f + ny * R * 0.28f);
				ar.lineTo(cx - sx * R * 0.35f - nx * R * 0.28f, cy - sy * R * 0.35f - ny * R * 0.28f);
				ar.close();
				fill(0xFF4F9BE0);
				c.drawPath(ar, p);
			}
			// "back to me": the map was moved or zoomed by the user
			if (mode == 2) {
				float hr = 40 * u, hx = cx, hy = cy - R - 14 * u - hr;
				if (beside) {
					hx = cx - R - 14 * u - hr;
					hy = cy;
				}
				bHome.set(hx - hr, hy - hr, hx + hr, hy + hr);
				fill(bg);
				c.drawCircle(hx, hy, hr, p);
				stroke(0xFF4F9BE0, 2 * u);
				c.drawCircle(hx, hy, hr, p);
				stroke(0xFF4F9BE0, 4 * u);
				c.drawCircle(hx, hy, 12 * u, p);
				c.drawLine(hx - 26 * u, hy, hx - 17 * u, hy, p);
				c.drawLine(hx + 17 * u, hy, hx + 26 * u, hy, p);
				c.drawLine(hx, hy - 26 * u, hx, hy - 17 * u, p);
				c.drawLine(hx, hy + 17 * u, hx, hy + 26 * u, p);
			}
		}
		// the status, at the bottom, beside the compass
		String st = null;
		if (NavFetch.busy()) {
			int pc = NavFetch.percent();
			st = Tr.t("Downloading roads ", "Descărcare drumuri ") + (pc > 0 ? pc + "%" : "…");
		} else if (Nav.working) st = Tr.t("Working out the way…", "Se calculează traseul…");
		else if (note.length() > 0 && System.currentTimeMillis() < noteUntil) st = note;
		else if (!NetJob.online(getContext())) st = has ? Tr.t("no internet · map saved", "fără internet · hartă salvată") : Tr.t("no internet · no roads saved", "fără internet · fără drumuri salvate");
		else if (!has && NavFetch.error().length() > 0) st = Tr.t("the roads did not come", "drumurile nu au venit");
		if (st != null) {
			float ts = 27 * u, zr0 = 40 * u;
			float maxW = map.right - 14 * u - 2 * zr0 - 14 * u - left;
			float tw = Math.min(maxW, width(st, ts, true) + 40 * u);
			float cyp = map.bottom - 14 * u - 25 * u;
			RectF pill = new RectF(left, cyp - 25 * u, left + tw, cyp + 25 * u);
			fill(bg);
			c.drawRoundRect(pill, 25 * u, 25 * u, p);
			stroke(Glass.edge(dark), 2 * u);
			c.drawRoundRect(pill, 25 * u, 25 * u, p);
			text(c, st, pill.centerX(), pill.centerY(), fit(st, ts, true, tw - 30 * u), ink, true, Paint.Align.CENTER);
		}
		if (has) {
			// zoom
			float zr = 40 * u;
			bIn.set(map.right - 2 * zr - 14 * u, map.bottom - 4 * zr - 28 * u, map.right - 14 * u, map.bottom - 2 * zr - 28 * u);
			bOut.set(map.right - 2 * zr - 14 * u, map.bottom - 2 * zr - 14 * u, map.right - 14 * u, map.bottom - 14 * u);
			for (RectF z : new RectF[] { bIn, bOut }) {
				fill(bg);
				c.drawCircle(z.centerX(), z.centerY(), zr, p);
				stroke(Glass.edge(dark), 2 * u);
				c.drawCircle(z.centerX(), z.centerY(), zr, p);
				stroke(ink, 4 * u);
				c.drawLine(z.centerX() - 15 * u, z.centerY(), z.centerX() + 15 * u, z.centerY(), p);
				if (z == bIn) c.drawLine(z.centerX(), z.centerY() - 15 * u, z.centerX(), z.centerY() + 15 * u, p);
			}
		} else {
			bIn.setEmpty();
			bOut.setEmpty();
		}
	}

	/** The glass sheet with the next turn, in the rectangle L, T, R (at most MAXH high). */
	private void glassSheet(Canvas c, float u, int ink, int dim, int red, float l, float t, float r, float maxH) {
		float sh = Math.min(200 * u, maxH);
		sheet.set(l, t, r, t + sh);
		float rad = 30 * u;
		fill(Glass.alpha(dark ? 0xFF0F1830 : 0xFFFFFFFF, dark ? 0.80f : 0.84f));
		c.drawRoundRect(sheet, rad, rad, p);
		stroke(Glass.edge(dark), 2 * u);
		c.drawRoundRect(sheet, rad, rad, p);
		stroke(alpha(0xFFFFFFFF, dark ? 0.16f : 0.7f), 2 * u);
		c.drawLine(sheet.left + rad, sheet.top + 3 * u, sheet.right - rad, sheet.top + 3 * u, p);
		NavGuide g = curG;
		boolean ok = curRoute != null && g != null;
		float tile = sh - 28 * u;
		RectF tr = new RectF(sheet.left + 14 * u, sheet.top + 14 * u, sheet.left + 14 * u + tile, sheet.top + 14 * u + tile);
		fill(Glass.card(dark));
		c.drawRoundRect(tr, 22 * u, 22 * u, p);
		int turn = g != null && g.next != null ? g.next.turn : NavRoute.Step.START;
		arrow(c, tr.centerX(), tr.centerY(), tile * 0.36f, ok ? (g.arrived || (g.next != null && g.next.turn == NavRoute.Step.ARRIVE) ? NavRoute.Step.ARRIVE : turn) : 99, ink, red);
		float tx = tr.right + 22 * u, mw = sheet.right - 20 * u - tx;
		String l1, l2, l3;
		boolean bad = false;
		if (ok) {
			l1 = g.arrived ? "" : dist(g.next != null && g.next.turn != NavRoute.Step.ARRIVE ? g.toNext : g.next != null ? g.toNext : g.remaining);
			bad = g.offRoute || g.reversed;
			l2 = g.arrived ? Tr.t("You have arrived", "Ai ajuns") : g.offRoute ? Tr.t("You are off the way", "Ești în afara traseului") : g.reversed ? Tr.t("You are going the wrong way", "Mergi în direcția greșită")
					: g.next == null ? Tr.t("Go on", "Mergi înainte") : g.next.turn == NavRoute.Step.ARRIVE ? Tr.t("you arrive", "ajungi") : NavGuide.turnWord(g.next.turn);
		} else if (curTo != null) {
			l1 = "≈ " + dist(curTo.km * 1000);
			l2 = Tr.t("Straight line", "Linie dreaptă") + " · " + CompassPanel.dir8(curTo.bearing) + " " + Math.round(curTo.bearing) + "°";
		} else {
			l1 = "";
			l2 = Tr.t("No town near", "Nicio localitate aproape");
		}
		// v2.347: the bare name; onWay() already says "on …", which gave "on on …"
		String sn = street.length() > 0 ? street : ok && g.next != null ? g.next.name : "";
		String toward = curTo != null ? curTo.name : ordinary ? toName : "";
		l3 = (sn.length() > 0 ? Tr.t("on ", "pe ") + sn + " · " : "") + (toward.length() == 0 ? "" : Tr.t("toward ", "spre ") + toward);
		// v2.347: on a low map the sheet is lower than 200 units, and its lines shrink with it (they ran into each other)
		float k = Math.min(1f, sh / (200 * u));
		if (l1.length() > 0) text(c, l1, tx, sheet.top + sh * 0.30f, fit(l1, 66 * u * k, true, mw), ink, true, Paint.Align.LEFT);
		text(c, l2, tx, sheet.top + sh * (l1.length() > 0 ? 0.60f : 0.42f), fit(l2, 36 * u * k, true, mw), bad ? red : ink, true, Paint.Align.LEFT);
		text(c, l3, tx, sheet.top + sh * (l1.length() > 0 ? 0.85f : 0.74f), fit(l3, 27 * u * k, false, mw), dim, false, Paint.Align.LEFT);
	}

	/** The arrow of a turn in a disc at CX, CY (R: its size); 99: no way (a dash), ARRIVE: a flag. */
	private void arrow(Canvas c, float cx, float cy, float r, int turn, int ink, int red) {
		if (turn == 99) {
			stroke(ink, r * 0.2f);
			c.drawLine(cx - r * 0.6f, cy, cx + r * 0.6f, cy, p);
			return;
		}
		if (turn == NavRoute.Step.ARRIVE) {
			fill(red);
			c.drawCircle(cx, cy - r * 0.15f, r * 0.55f, p);
			fill(dark ? 0xFF14181F : 0xFFFFFFFF);
			c.drawCircle(cx, cy - r * 0.15f, r * 0.2f, p);
			return;
		}
		float ang = turn == NavRoute.Step.RIGHT ? 90 : turn == NavRoute.Step.LEFT ? -90 : turn == NavRoute.Step.SLIGHT_RIGHT ? 45 : turn == NavRoute.Step.SLIGHT_LEFT ? -45
				: turn == NavRoute.Step.SHARP_RIGHT ? 135 : turn == NavRoute.Step.SHARP_LEFT ? -135 : turn == NavRoute.Step.UTURN ? 180 : 0;
		c.save();
		c.rotate(ang, cx, cy);
		Path a = new Path();
		float w = r * 0.22f;
		a.moveTo(cx - w, cy + r);
		a.lineTo(cx - w, cy - r * 0.15f);
		a.lineTo(cx - r * 0.5f, cy - r * 0.15f);
		a.lineTo(cx, cy - r);
		a.lineTo(cx + r * 0.5f, cy - r * 0.15f);
		a.lineTo(cx + w, cy - r * 0.15f);
		a.lineTo(cx + w, cy + r);
		a.close();
		fill(ink);
		c.drawPath(a, p);
		c.restore();
	}

	/** The sign of sharing: three dots joined by two lines. */
	private void shareMark(Canvas c, float cx, float cy, float r, int color) {
		float ax = cx + r * 0.75f, ay = cy - r * 0.75f, bx = cx - r * 0.8f, by = cy, dx = cx + r * 0.75f, dy = cy + r * 0.75f;
		stroke(color, r * 0.16f);
		p.setStrokeCap(Paint.Cap.ROUND);
		c.drawLine(ax, ay, bx, by, p);
		c.drawLine(bx, by, dx, dy, p);
		fill(color);
		float dr = r * 0.34f;
		c.drawCircle(ax, ay, dr, p);
		c.drawCircle(bx, by, dr, p);
		c.drawCircle(dx, dy, dr, p);
	}

	/** A mobile phone with its screen, and two waves of a call beside it (v2.331, Viorel: not the old handset). */
	private void phone(Canvas c, float cx, float cy, float r, int color) {
		float w = r * 0.95f, h = r * 1.7f;
		RectF b = new RectF(cx - 0.9f * r, cy - h / 2, cx - 0.9f * r + w, cy + h / 2);
		p.setStrokeCap(Paint.Cap.ROUND);
		stroke(color, r * 0.17f);
		c.drawRoundRect(b, r * 0.24f, r * 0.24f, p);
		fill(alpha(color, 0.38f));
		c.drawRoundRect(new RectF(b.left + r * 0.19f, b.top + r * 0.3f, b.right - r * 0.19f, b.bottom - r * 0.36f), r * 0.05f, r * 0.05f, p);
		fill(color);
		c.drawCircle(b.centerX(), b.bottom - r * 0.19f, r * 0.075f, p);
		stroke(color, r * 0.15f);
		for (int i = 1; i <= 2; i++) {
			float rr = r * (0.28f + 0.3f * i);
			c.drawArc(new RectF(b.right - rr, b.top + r * 0.55f - rr, b.right + rr, b.top + r * 0.55f + rr), -42, 84, false, p);
		}
	}

	// --- Taps ---------------------------------------------------------------------------------------------------

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		if (!open) return false;
		int act = e.getActionMasked();
		if (!Nav.ways.isEmpty() && (e.getPointerCount() >= 2 || pinching)) return pinch(e, act);
		float x = e.getX(), y = e.getY();
		if (act == MotionEvent.ACTION_DOWN) {
			downX = lastX = x;
			downY = lastY = y;
			dragging = false;
			return true;
		}
		if (act == MotionEvent.ACTION_MOVE) {
			boolean onBtn = bClose.contains(downX, downY) || bIn.contains(downX, downY) || bOut.contains(downX, downY) || bHome.contains(downX, downY);
			if (!dragging && map.contains(downX, downY) && !onBtn && !box.contains(downX, downY) && !Nav.ways.isEmpty() && Math.hypot(x - downX, y - downY) > 14 * dp) {
				dragging = true;
				if (mode != 2) {
					freeLa = mLa;
					freeLo = mLo;
					freeMpp = (float) mpp;
					mode = 2;
				}
			}
			if (dragging) {
				freeLo -= (x - lastX) * freeMpp / (111320 * Math.max(0.05, Math.cos(Math.toRadians(freeLa))));
				freeLa += (y - lastY) * freeMpp / 110540;
				lastX = x;
				lastY = y;
				invalidate();
			}
			return true;
		}
		if (act != MotionEvent.ACTION_UP) return true;
		if (dragging) {
			dragging = false;
			return true;
		}
		Context ctx = getContext();
		if (bGrab.contains(downX, downY) && !bClose.contains(downX, downY) && !bIn.contains(downX, downY) && !bOut.contains(downX, downY) && !bHome.contains(downX, downY) && !bSos.contains(downX, downY)) { // the line of the sheet: a pull down makes it small, a pull up large, a tap changes it
			float dy = y - downY;
			sheetMin = dy > 24 * dp ? true : dy < -24 * dp ? false : !sheetMin;
			invalidate();
			return true;
		}
		if (ordinary && tapOrdinary(x, y)) return true;
		if (bClose.contains(x, y)) {
			if (fromMap) {
				ordinary = true;
				scr = S_POS;
				invalidate();
			} else hide();
		} else if (banner && bBanner.contains(x, y)) {
			banner = false;
			invalidate();
		} else if (bCall.contains(x, y)) callEmergency();
		else if (bSend.contains(x, y)) send();
		else if (bStopG.contains(x, y)) {
			if (NavService.running()) stopNav();
		} else if (bGuide.contains(x, y)) {
			if (NavService.running()) openTrail(true);
			else startNav();
		} else if (bGet.contains(x, y)) {
			List<double[]> t = new ArrayList<double[]>();
			for (CompassPanel.Town q : near.towns) if (!Double.isNaN(q.lat)) t.add(new double[] { q.lat, q.lon });
			Log.i(ctx, "NAVIGARE", "descărcare drumuri cerută de utilizator");
			// v2.327: the ways are worked out again at once, then our map and the roads are asked again
			note = Tr.t("Looking for the roads…", "Caut drumurile…");
			noteUntil = System.currentTimeMillis() + 4000;
			if (!Double.isNaN(lat)) {
				asked = Double.NaN;
				askedLo = Double.NaN;
				refresh(false);
				autoGet(true);
				if (NavFetch.hasPrepared(ctx, lat, lon) == false && !NavFetch.busy()) NavFetch.ensure(ctx, lat, lon, t);
			}
			postDelayed(again, 800);
			invalidate();
		} else if (bHome.contains(x, y)) {
			if (viewing) {
				if (Double.isNaN(realLa)) {
					android.widget.Toast.makeText(ctx, Tr.t("Waiting for the GPS position…", "Aștept poziția GPS…"), android.widget.Toast.LENGTH_SHORT).show();
					return true;
				}
				viewing = false;
				lat = realLa;
				lon = realLo;
				asked = Double.NaN;
				askedLo = Double.NaN;
				refresh(false);
				Log.i(ctx, "HARTA", "harta revine la poziția reală");
			}
			mode = 1;
			Log.i(ctx, "NAVIGARE", "harta revine la poziția telefonului");
			invalidate();
		} else if (bIn.contains(x, y)) {
			if (mode == 0) zoom = Math.min(16, zoom * 1.6f);
			else {
				if (mode == 1) {
					freeLa = mLa;
					freeLo = mLo;
					freeMpp = fixedMpp;
					mode = 2;
				}
				freeMpp = Math.max(0.15f, freeMpp / 1.6f);
			}
			invalidate();
		} else if (bOut.contains(x, y)) {
			if (mode == 0) {
				zoom = Math.max(0.5f, zoom / 1.6f);
				if (zoom < 1.1f) zoom = 1;
			} else {
				if (mode == 1) {
					freeLa = mLa;
					freeLo = mLo;
					freeMpp = fixedMpp;
					mode = 2;
				}
				freeMpp = Math.min(60, freeMpp * 1.6f);
			}
			invalidate();
		} else for (int i = 0; i < 3; i++) if (tab[i].contains(x, y) && i < near.towns.size() && i != pick) {
			pick = i;
			zoom = 1;
			if (mode == 2) mode = 0;
			if (NavService.running() && Nav.routes[i] != null) Nav.follow(i);
			Log.i(ctx, "NAVIGARE", "localitate aleasă: " + near.towns.get(i).name);
			invalidate();
		}
		return true;
	}


	// --- v2.330 (Viorel 24.12): the map of the streets --------------------------------------------------------------

	// --- v2.340 (Viorel 25.12): the map of your position, the trail and the way back ---------------------------------

	private static final int S_POS = 0, S_TRAIL = 1, S_RET = 2, S_STOP = 3;
	/** Which screen of the map is shown (when ORDINARY): the position, the trail, the way back, the navigation stopped. */
	private int scr = S_POS;
	private int chosen = -1, passedSeen = -2;
	private long okUntil;
	/** v2.341 (Viorel): the lower sheet can be made small, to leave the map room: the line on its top edge. */
	static boolean sheetMin;
	private final RectF bGrab = new RectF();
	private final RectF bGoNav = new RectF(), bTrailBtn = new RectF(), bTrailClose = new RectF(), bTrailDel = new RectF(), bCont = new RectF(), bNew = new RectF(), bQuiet = new RectF(), bZone = new RectF();
	private final List<Object[]> ptHit = new ArrayList<Object[]>();

	/**
	 * Opens the map (the main screen's compass button): always the phone's own place (no search, no other town, no
	 * Hotel / Car), with SOS; when the emergency navigation is on, the screen it was left on: the navigation, the way
	 * back along the trail, or, after the app was closed, the stopped navigation with "Continuă".
	 */
	void showMap(Cities cities, double la, double lo, float head, boolean dark, boolean imperial, String town) {
		wantView = false;
		viewName = "";
		show(cities, la, lo, head, dark, imperial);
		Context ctx = getContext();
		Nav.trail(ctx);
		Nav.restoreReturn(ctx);
		banner = false;
		fromMap = true;
		ordinary = true;
		scr = S_POS;
		chosen = -1;
		mode = 1;
		fixedMpp = 1.5f;
		if (NavService.running()) {
			if (Nav.ret != null) scr = S_RET;
			else ordinary = false;
			banner = true;
		} else if (Nav.isOn(ctx) && Nav.hasTrail(ctx)) scr = S_STOP;
		Log.i(ctx, "HARTA", "harta deschisă (" + (ordinary ? new String[] { "poziția", "urma", "întoarcere", "oprită" }[scr] : "navigarea") + ")");
		invalidate();
	}

	// --- v2.354 (Viorel 26.12): the help of the (?) button -------------------------------------------

	private final RectF bPos = new RectF();
	private boolean helpMin;

	/** The whole lower part is shown while the help goes through it. */
	void helpOpen() {
		helpMin = sheetMin;
		sheetMin = false;
		invalidate();
	}

	void helpClosed() {
		sheetMin = helpMin;
		invalidate();
	}

	/** What the screen shown can do: the texts of the Navigation tutorial. */
	List<Tour.Step> helpSteps() {
		String[] marks = !ordinary ? new String[] { "near", "call", "trail", "stop" } : scr == S_TRAIL ? new String[] { "trail", "delete" } : scr == S_RET ? new String[] { "back" }
				: scr == S_STOP ? new String[] { "cont", "trail" } : new String[] { "position", "grab", "go", "trail", "zone" };
		List<Tour.Step> all = DemoScenes.navigation(), l = new ArrayList<Tour.Step>();
		all.add(new Tour.Step(Tr.t("Continue", "Continuă"), "", Tr.t("Continue goes on with the navigation and the same trail.", "Continuă merge mai departe cu navigarea și aceeași urmă.") + " "
				+ Tr.t("\"Start a new one\" keeps the old trail. Only you can delete it.", "„Începe una nouă” păstrează urma veche. Doar tu o poți șterge."), "cont", 0));
		for (String m : marks) for (Tour.Step s : all) if (s.mark.equals(m) && !helpPart(m).isEmpty()) l.add(new Tour.Step(s.title, "", s.text, m, 0));
		return l;
	}

	/** The part M in this view (empty when it is not drawn). */
	RectF helpPart(String m) {
		RectF r = new RectF();
		if (m.equals("near")) for (RectF t : tab) r.union(t);
		else if (m.equals("call")) {
			r.set(bCall);
			r.union(bSend);
		} else if (m.equals("stop")) r.set(bStopG);
		else if (m.equals("trail")) {
			r.set(!ordinary ? bGuide : scr == S_TRAIL ? map : bTrailBtn);
			if (ordinary && scr == S_TRAIL) r.bottom = Math.min(r.bottom, getWidth() > getHeight() ? map.bottom : box.top);
		} else if (m.equals("delete")) r.set(bTrailDel);
		else if (m.equals("back")) r.set(box);
		else if (m.equals("cont")) {
			r.set(bCont);
			r.union(bNew);
		} else if (m.equals("position")) r.set(bPos);
		else if (m.equals("grab")) r.set(box.centerX() - 60 * dp, box.top - 4 * dp, box.centerX() + 60 * dp, box.top + 20 * dp);
		else if (m.equals("go")) r.set(bGoNav);
		else if (m.equals("zone")) r.set(bZone);
		return r;
	}

	private NavGuide activeGuide() {
		if (Nav.ret != null && Nav.guide != null && Nav.picked == 3) return Nav.guide;
		return null;
	}

	/** "Navigare spre cea mai apropiată localitate" (and SOS): the navigation and the trail start. */
	/** Saves the zone round the place (relief for the emergency map, kept on the phone): 25 km, 40 km in the mountains. */
	private void saveZone() {
		Context ctx = getContext();
		if (Double.isNaN(lat) || Relief.working) return;
		if (!NetJob.online(ctx)) {
			android.widget.Toast.makeText(ctx, Tr.t("No internet now: the zone is saved when there is internet.", "Fără internet acum: zona se salvează când ai internet."), android.widget.Toast.LENGTH_LONG).show();
			return;
		}
		Log.i(ctx, "RELIEF", "salvare zonă cerută de utilizator");
		Relief.saveZone(ctx.getApplicationContext(), lat, lon, new Runnable() {
			public void run() {
				postInvalidate();
			}
		});
		invalidate();
	}

	private void startNav() {
		Context ctx = getContext();
		if (NavService.running()) {
			ordinary = Nav.ret != null;
			scr = S_RET;
			banner = true;
			mode = 0;
			invalidate();
			return;
		}
		if (Nav.hasTrail(ctx)) {
			// a trail exists: the user chooses to go on with it or to start a new one
			scr = S_STOP;
			ordinary = true;
			invalidate();
			return;
		}
		begin(true);
	}

	private void begin(boolean fresh) {
		Context ctx = getContext();
		Trail t = fresh ? null : Nav.trail(ctx);
		if (t == null) t = Nav.newTrail(ctx);
		else t.resume();
		Nav.setOn(ctx, true);
		if (Nav.ret == null && pick < 3 && Nav.routes[pick] != null) Nav.follow(pick);
		NavService.begin(ctx.getApplicationContext());
		if (!Double.isNaN(lat) && !Relief.covers(ctx, lat, lon) && !Relief.working && NetJob.online(ctx)) saveZone(); // the relief of the place, taken now if it is not on the phone
		if (!Locator.background(ctx)) android.widget.Toast.makeText(ctx, Tr.t("For the trail and the guidance with the screen off, allow the location all the time (Settings › Permissions).",
				"Pentru urmă și ghidare cu ecranul stins permite locația tot timpul (Setări › Permisiuni)."), android.widget.Toast.LENGTH_LONG).show();
		Log.i(ctx, "URMA", fresh ? "urmă nouă: navigarea a pornit" : "navigarea continuă pe urma veche (" + t.size() + " puncte)");
		banner = true;
		mode = 0;
		zoom = 1;
		if (Nav.ret != null) {
			ordinary = true;
			scr = S_RET;
		} else {
			ordinary = false;
			scr = S_POS;
		}
		postDelayed(again, 600);
		invalidate();
	}

	private void stopNav() {
		Context ctx = getContext();
		NavService.end(ctx);
		Nav.guide = null;
		Nav.guiding = "";
		Log.i(ctx, "NAVIGARE", "navigarea oprită de utilizator; urma rămâne");
		ordinary = true;
		scr = S_STOP;
		postDelayed(again, 600);
		invalidate();
	}

	private void chooseReturn(int k) {
		Context ctx = getContext();
		if (!NavService.running()) begin(false);
		chosen = k;
		Nav.returnTo(ctx, k, lat, lon);
		passedSeen = -2;
		ordinary = true;
		scr = S_RET;
		mode = 1;
		fixedMpp = 1.2f;
		postDelayed(again, 800);
		invalidate();
	}

	private void endReturn() {
		Context ctx = getContext();
		Nav.endReturn(ctx);
		if (pick < 3 && Nav.routes[pick] != null) Nav.follow(pick);
		Log.i(ctx, "URMA", "întoarcerea oprită; navigarea spre localitate continuă");
		ordinary = false;
		scr = S_POS;
		mode = 0;
		zoom = 1;
		invalidate();
	}

	private void clearEmergencyRects() {
		for (RectF t : tab) t.setEmpty();
		bCall.setEmpty();
		bSend.setEmpty();
		bGuide.setEmpty();
		bStopG.setEmpty();
		bBanner.setEmpty();
	}

	private void clearOrdinaryRects() {
		bSearch.setEmpty();
		bSos.setEmpty();
		bHotel.setEmpty();
		bCar.setEmpty();
		bSave.setEmpty();
		bGo.setEmpty();
		bOff.setEmpty();
		bStop.setEmpty();
		bSend2.setEmpty();
		bGet.setEmpty();
		bGuide.setEmpty();
		bStopG.setEmpty();
		bCall.setEmpty();
		bSend.setEmpty();
		bBanner.setEmpty();
		box.setEmpty();
		bGrab.setEmpty();
	}

	private String townHere() {
		if (near.here != null) return near.here.name;
		return near.towns.isEmpty() ? "" : near.towns.get(0).name;
	}

	private static String mb(long b) {
		if (b < 1000000) return Math.max(1, Math.round(b / 1000f)) + " KB";
		return String.format(Locale.US, "%.1f MB", b / 1e6).replace('.', Tr.dot());
	}

	/** v2.348: the number as it stands before "points": Romanian puts "de" from 20 on (20 de puncte, 105 puncte). */
	static String many(int n) {
		return Tr.lang().equals("ro") && n >= 20 && (n % 100 >= 20 || n % 100 == 0) ? n + " de" : String.valueOf(n);
	}

	private static String fmt(String en, String ro, Object... a) {
		return String.format(Locale.US, Tr.t(en, ro), a);
	}

	private static String hhmm(long t) {
		return new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date(t));
	}

	private static String ago(long t) {
		long min = Math.max(0, (System.currentTimeMillis() - t) / 60000);
		return min < 1 ? Tr.t("just now", "chiar acum") : min < 60 ? fmt("%s min ago", "acum %s min", min) : fmt("%s h ago", "acum %s h", min / 60);
	}

	/** A banner under the top row: a title in COLOR and a line or two under it; returns its bottom. */
	private float bannerBox(Canvas c, float x, float y, float w, int color, String title, String sub, float u, boolean closeBtn) {
		float ts = 31 * u, ss = 28 * u;
		float inner = w - 56 * u - (closeBtn ? 90 * u : 0);
		List<String> sl = sub == null || sub.length() == 0 ? new ArrayList<String>() : wrap(sub, ss, false, inner);
		if (sl.size() > 3) sl = sl.subList(0, 3);
		float h = (28 + 38 + sl.size() * 36) * u + 12 * u;
		RectF r = new RectF(x, y, x + w, y + h);
		fill(dark ? 0xFF141B2B : 0xFFF4F7FB); // solid under the tint: the map and the position dot do not show through the text
		c.drawRoundRect(r, 30 * u, 30 * u, p);
		fill(alpha(color, dark ? 0.16f : 0.1f));
		c.drawRoundRect(r, 30 * u, 30 * u, p);
		stroke(color, 3 * u);
		c.drawRoundRect(r, 30 * u, 30 * u, p);
		text(c, title, x + 28 * u, y + 44 * u, fit(title, ts, true, inner), color, true, Paint.Align.LEFT);
		for (int i = 0; i < sl.size(); i++) text(c, sl.get(i), x + 28 * u, y + 44 * u + (i + 1) * 36 * u, ss, dark ? 0xFFEAF0F8 : 0xFF16263A, false, Paint.Align.LEFT);
		return r.bottom;
	}

	/** The way back, the trail, the position or the stopped navigation, on the map of the streets and the relief. */
	private void drawOrdinary(Canvas c) {
		int W = getWidth(), H = getHeight();
		int[] k = Theme.colors(dark);
		int page = k[0], ink = k[1], dim = k[2], accent = k[10];
		int red = dark ? 0xFFF87171 : 0xFFD64545;
		int teal = dark ? 0xFF4FD1C5 : 0xFF0E8C8C, okc = dark ? 0xFF5CCB8A : 0xFF1F8A4C, warn = dark ? 0xFFF0B35A : 0xFFB7690F;
		boolean land = W > H;
		float u = Math.min(W, H) / 1080f * uk();
		if (Math.min(W, H) / dp >= 600) u *= 0.85f;
		clearEmergencyRects();
		clearOrdinaryRects();
		bGoNav.setEmpty();
		bTrailBtn.setEmpty();
		bZone.setEmpty();
		bTrailClose.setEmpty();
		bTrailDel.setEmpty();
		bCont.setEmpty();
		bNew.setEmpty();
		bQuiet.setEmpty();
		ptHit.clear();
		fill(page);
		c.drawRect(0, 0, W, H, p);
		Context ctx = getContext();
		boolean has = !Nav.ways.isEmpty();
		Trail tl = Nav.trail;
		TrailReturn rt = Nav.ret;
		if (scr == S_RET && rt == null) scr = S_POS;
		boolean ret = scr == S_RET && rt != null;
		NavGuide g = ret ? activeGuide() : null;
		int npts = tl == null ? 0 : tl.size();
		// the point reached on the way back: a green banner for a while
		if (ret && rt.passed != passedSeen) {
			if (passedSeen != -2 && rt.passed >= 0) okUntil = System.currentTimeMillis() + 25000;
			passedSeen = rt.passed;
		}
		float ug = Math.min(u, Math.min(W, H) / 1080f * 1.7f); // the geometry (buttons, rows) stops growing with the text; the text goes on, and is fitted
		float m = 28 * ug, top = 52 * ug, bot = H - Math.max(24 * ug, HelpButton.ROOM * dp); // v2.354: the (?) button stands under the sheet
		float r = 44 * ug;
		float sw = land ? Math.min(W * 0.46f, 700 * u) : W - 2 * m;
		// v3.032.04 (Viorel 31.12): the note under the buttons is a small note (one size, 3 rows at most) and has its own room: it is not cut any more
		String mapNote = Tr.t("For addresses and streets use Google Maps. This is only an emergency help.", "Pentru adrese și străzi folosește Google Maps. Aici e doar ajutor de avarie.");
		float ns = TextSize.NOTE * dp;
		float noteH = scr == S_POS && !sheetMin ? Math.min(TextSize.NOTE_ROWS, wrap(mapNote, ns, false, sw - 56 * u).size()) * ns * 1.28f + 16 * dp : 0;
		// (20 more than what the lines need: the first line stands under the line to pull, not on it)
		float shWanted = (scr == S_POS ? 634 : scr == S_TRAIL ? 470 : scr == S_RET ? 520 : 660) * u + noteH;
		boolean small = sheetMin; // small sheet: only the main line of the screen
		if (small) shWanted = (scr == S_POS ? 234 : scr == S_RET ? 290 : scr == S_STOP ? 290 : 180) * u;
		float sh = shWanted;
		float sx = land ? W - m - sw : m;
		if (land) sh = Math.min(sh, bot - top);
		else sh = Math.min(sh, (scr == S_RET ? 0.47f : 0.52f) * H);
		float su = u * Math.min(1f, (sh - noteH) / (shWanted - noteH));
		float sTop = bot - sh;
		box.set(sx, sTop, sx + sw, bot);
		bGrab.set(box.left, box.top, box.right, box.top + 64 * ug);
		float mapRight = land ? sx - m : W;
		map.set(0, 0, mapRight, land ? H : sTop + 30 * ug);
		curG = g;
		curRoute = g != null ? g.route : null;
		curTo = null;
		toName = ret ? Nav.guiding : "";
		// the map
		c.save();
		c.clipRect(map);
		fill(dark ? 0xFF0A1020 : 0xFFEEF1F5);
		c.drawRect(map, p);
		if (!Double.isNaN(lat) && (has || npts > 0 || Relief.has(ctx))) drawMap(c, curRoute, null, u, ink, dim, accent, red);
		else {
			String nm = Tr.t("The map of this area is not on the phone yet", "Harta acestei zone nu e încă în telefon");
			text(c, nm, map.centerX(), map.centerY() - 40 * u, fit(nm, 36 * u, true, map.width() - 80 * u), dim, true, Paint.Align.CENTER);
		}
		c.restore();
		if (!land) {
			// under the sheet the map colour goes on (the rounded corners of the sheet show no bare page)
			fill(dark ? 0xFF0A1020 : 0xFFEEF1F5);
			c.drawRect(0, map.bottom, W, H, p);
		}
		float topRight = mapRight - m;
		sheet.setEmpty();
		bClose.set(m, top, m + 2 * r, top + 2 * r);
		float rowBottom = top + 2 * r;
		if (ret) {
			float tr0 = topRight - 2 * r - 14 * u;
			glassSheet(c, ug, ink, dim, red, m, top, tr0, 200 * ug);
			bClose.set(topRight - 2 * r, top, topRight, top + 2 * r);
			Glass.drawClose(c, p, bClose.centerX(), bClose.centerY(), r, dark);
			rowBottom = sheet.bottom;
		} else {
			Glass.drawClose(c, p, bClose.centerX(), bClose.centerY(), r, dark);
			RectF chip = new RectF(bClose.right + 14 * u, top, topRight, top + 2 * r);
			fill(Glass.alpha(dark ? 0xFF0F1830 : 0xFFFFFFFF, 0.92f));
			c.drawRoundRect(chip, r, r, p);
			stroke(scr == S_TRAIL ? teal : scr == S_STOP ? teal : Glass.edge(dark), (scr == S_POS ? 2 : 3) * u);
			c.drawRoundRect(chip, r, r, p);
			String t0 = scr == S_TRAIL ? Tr.t("MY TRAIL", "URMA MEA") : scr == S_STOP ? Tr.t("NAVIGATION STOPPED", "NAVIGAREA E OPRITĂ") : Tr.t("Your position", "Poziția ta");
			text(c, t0, chip.left + 34 * u, chip.centerY(), fit(t0, 36 * u, true, chip.width() - 68 * u), scr == S_POS ? ink : teal, true, Paint.Align.LEFT);
			rowBottom = chip.bottom;
		}
		float below = rowBottom + 14 * u;
		// banners
		if (ret) {
			String ttl, sub;
			int col;
			double rem = Double.isNaN(lat) ? 0 : rt.remaining(lat, lon);
			boolean okNow = System.currentTimeMillis() < okUntil && rt.state == TrailReturn.OK;
			if (rt.state == TrailReturn.ARRIVED) {
				col = okc;
				ttl = Tr.t("YOU ARE BACK AT ", "AI AJUNS LA ") + Nav.pointName(rt.target).toUpperCase(Locale.getDefault());
				sub = Tr.t("The trail is kept on the phone.", "Urma rămâne în telefon.");
			} else if (rt.state == TrailReturn.DEVIATED) {
				col = warn;
				if (Double.isNaN(rt.distNext) && !Double.isNaN(lat)) {
					Trail.Pt np0 = rt.trail.pts.get(rt.next);
					rt.distNext = ro.meteoalarm.android.core.NavRoute.dist(lat, lon, np0.la, np0.lo);
				}
				ttl = Tr.t("YOU WENT OFF THE TRAIL", "AI DEVIAT DE LA URMĂ");
				sub = fmt("Position checked (%s readings) · you are %s from %s. Turn around.", "Poziție verificată (%s citiri) · ești la %s de %s. Întoarce-te.", TrailReturn.CONFIRM, dist(rt.distNext), Nav.pointName(rt.next));
			} else if (rt.state == TrailReturn.VERIFY) {
				col = warn;
				ttl = Tr.t("CHECKING YOUR POSITION", "VERIFIC POZIȚIA");
				sub = fmt("It seems you left the trail · reading the GPS again (%s of %s)", "Pare că ai ieșit de pe urmă · citesc GPS-ul din nou (%s din %s)", rt.away, TrailReturn.CONFIRM);
			} else if (okNow && rt.passed >= 0) {
				col = okc;
				ttl = Tr.t("YOU ARE ON THE RIGHT WAY", "EȘTI PE CALEA CORECTĂ");
				sub = fmt("You reached %s · %s to %s", "Ai ajuns la %s · mai ai %s până la %s", Nav.pointName(rt.passed), dist(rem), Nav.pointName(rt.target));
			} else {
				col = teal;
				ttl = Tr.t("BACK TO ", "ÎNTOARCERE LA ") + Nav.pointName(rt.target).toUpperCase(Locale.getDefault());
				sub = "";
			}
			// v2.344 (Viorel 25.12): in landscape the box stops before the round buttons at the right (they covered its words).
			below = bannerBox(c, m, below, topRight - m - (land ? 94 * ug : 0), col, ttl, sub, Math.min(u, ug * 1.25f), false) + 14 * ug;
		} else if (scr == S_TRAIL) {
			String hn = Tr.t("Touch a point to go back to it", "Atinge un punct ca să te întorci la el");
			float hs = 38 * u, hw = topRight - m - 90 * u;
			List<String> hl = wrap(hn, hs, true, hw);
			float hh = hl.size() * 1.25f * hs + 36 * u;
			RectF hb = new RectF(m, below, topRight, below + hh);
			fill(Glass.alpha(dark ? 0xFF0A1020 : 0xFFFFFFFF, 0.94f));
			c.drawRoundRect(hb, 34 * u, 34 * u, p);
			stroke(accent, 3 * u);
			c.drawRoundRect(hb, 34 * u, 34 * u, p);
			for (int i = 0; i < hl.size(); i++) text(c, hl.get(i), hb.left + 36 * u, hb.top + 18 * u + (i + 0.62f) * 1.25f * hs, hs, ink, true, Paint.Align.LEFT);
			below = hb.bottom + 14 * u;
		}
		// what the phone is doing (no internet, roads being fetched)
		String st = null;
		if (NavFetch.busy()) {
			int pc = NavFetch.percent();
			st = Tr.t("Downloading the map ", "Descărcare hartă ") + (pc > 0 ? pc + "%" : "…");
		} else if (Nav.working) st = Tr.t("Working out the way…", "Se calculează traseul…");
		else if (note.length() > 0 && System.currentTimeMillis() < noteUntil) st = note;
		else if (!NetJob.online(ctx) && !has && scr != S_TRAIL) st = Tr.t("No internet · no map saved", "Fără internet · fără hartă salvată");
		if (st != null && !ret) {
			float ts = 27 * u;
			float tw = Math.min(topRight - m, width(st, ts, true) + 44 * u);
			RectF pill = new RectF(m, below, m + tw, below + 50 * u);
			fill(Glass.alpha(dark ? 0xFF0A1020 : 0xFFFFFFFF, 0.9f));
			c.drawRoundRect(pill, 25 * u, 25 * u, p);
			stroke(Glass.edge(dark), 2 * u);
			c.drawRoundRect(pill, 25 * u, 25 * u, p);
			text(c, st, pill.centerX(), pill.centerY(), fit(st, ts, true, tw - 30 * u), ink, true, Paint.Align.CENTER);
		}
		// the round buttons: zoom, back to the phone, SOS
		float zr = 40 * ug, sx0 = mapRight - m;
		float yb = (land ? bot : sTop) - 14 * ug;
		bOut.set(sx0 - 2 * zr, yb - 2 * zr, sx0, yb);
		bIn.set(sx0 - 2 * zr, bOut.top - 14 * ug - 2 * zr, sx0, bOut.top - 14 * ug);
		bHome.set(sx0 - 2 * zr, bIn.top - 14 * ug - 2 * zr, sx0, bIn.top - 14 * ug);
		if (!land && bHome.top < below) { // little room above the sheet (big text, small phone): the three buttons go in a row
			bOut.set(sx0 - 2 * zr, yb - 2 * zr, sx0, yb);
			bIn.set(bOut.left - 14 * ug - 2 * zr, yb - 2 * zr, bOut.left - 14 * ug, yb);
			bHome.set(bIn.left - 14 * ug - 2 * zr, yb - 2 * zr, bIn.left - 14 * ug, yb);
		}
		int bg = Glass.alpha(dark ? 0xFF0A1020 : 0xFFFFFFFF, 0.92f);
		for (RectF z : new RectF[] { bIn, bOut, bHome }) {
			fill(bg);
			c.drawCircle(z.centerX(), z.centerY(), zr, p);
			stroke(z == bHome ? 0xFF4F9BE0 : Glass.edge(dark), 2 * u);
			c.drawCircle(z.centerX(), z.centerY(), zr, p);
			if (z == bHome) {
				float hx = z.centerX(), hy = z.centerY();
				stroke(0xFF4F9BE0, 4 * u);
				c.drawCircle(hx, hy, 12 * u, p);
				c.drawLine(hx - 26 * u, hy, hx - 17 * u, hy, p);
				c.drawLine(hx + 17 * u, hy, hx + 26 * u, hy, p);
				c.drawLine(hx, hy - 26 * u, hx, hy - 17 * u, p);
				c.drawLine(hx, hy + 17 * u, hx, hy + 26 * u, p);
			} else {
				stroke(ink, 4 * u);
				c.drawLine(z.centerX() - 15 * u, z.centerY(), z.centerX() + 15 * u, z.centerY(), p);
				if (z == bIn) c.drawLine(z.centerX(), z.centerY() - 15 * u, z.centerX(), z.centerY() + 15 * u, p);
			}
		}
		if (scr == S_TRAIL) bSos.setEmpty();
		else {
			float sr = (ret ? 36 : 48) * ug;
			bSos.set(m, (land ? bot : sTop) - 14 * ug - 2 * sr, m + 2 * sr, (land ? bot : sTop) - 14 * ug);
			fill(SOS_RED);
			c.drawCircle(bSos.centerX(), bSos.centerY(), sr, p);
			text(c, "SOS", bSos.centerX(), bSos.centerY(), sr * 0.62f, 0xFFFFFFFF, true, Paint.Align.CENTER);
		}
		// the lower sheet
		fill(Glass.alpha(dark ? 0xFF0F1830 : 0xFFF4F8FC, 0.97f));
		c.drawRoundRect(box, 40 * u, 40 * u, p);
		stroke(Glass.edge(dark), 2 * u);
		c.drawRoundRect(box, 40 * u, 40 * u, p);
		float gw = 84 * ug, gy = box.top + 14 * ug; // the line to pull: small sheet / large sheet
		fill(Glass.alpha(dim, 0.75f));
		c.drawRoundRect(new RectF(box.centerX() - gw / 2, gy, box.centerX() + gw / 2, gy + 8 * ug), 4 * ug, 4 * ug, p);
		float x = box.left + 28 * u, w = box.width() - 56 * u, y = box.top + 46 * su;
		float bh = 92 * su, gapB = 16 * su;
		bPos.set(box.left + 14 * u, box.top + 24 * ug, box.right - 14 * u, box.bottom);
		if (scr == S_POS) {
			text(c, Tr.t("YOU ARE ON", "EȘTI PE"), x, y + 12 * su, 26 * su, dim, true, Paint.Align.LEFT);
			String sn = street.length() > 0 ? street : townHere().length() > 0 ? townHere() : Double.isNaN(lat) ? Tr.t("Waiting for the GPS…", "Aștept GPS…") : Tr.t("Position found", "Poziție găsită");
			text(c, sn, x, y + 78 * su, fit(sn, 64 * su, true, w), ink, true, Paint.Align.LEFT);
			StringBuilder sub = new StringBuilder();
			if (street.length() > 0 && townHere().length() > 0) sub.append(townHere());
			if (!townOnly && !Float.isNaN(acc)) sub.append(sub.length() > 0 ? " · " : "").append("±").append(Math.round(imperial ? acc * 3.28084 : acc)).append(imperial ? " ft" : " m");
			if (!townOnly && speed >= 1) sub.append(sub.length() > 0 ? " · " : "").append(Math.round(imperial ? speed * 0.621371f : speed)).append(imperial ? " mph" : " km/h");
			if (Relief.has(ctx) && !Double.isNaN(lat)) {
				double hgt = Relief.height(ctx, lat, lon);
				if (!Double.isNaN(hgt)) sub.append(sub.length() > 0 ? " · " : "").append(Tr.t("altitude ", "altitudine ")).append(Math.round(imperial ? hgt * 3.28084 : hgt)).append(imperial ? " ft" : " m");
			}
			if (mode == 1) sub.append(sub.length() > 0 ? " · " : "").append(Tr.t("the map follows you", "harta te urmează"));
			text(c, sub.toString(), x, y + 128 * su, fit(sub.toString(), 28 * su, false, w), dim, false, Paint.Align.LEFT);
			if (!small) {
			String co = Double.isNaN(lat) ? "–" : String.format(Locale.US, "%.5f° %s  %.5f° %s", Math.abs(lat), lat >= 0 ? "N" : "S", Math.abs(lon), lon >= 0 ? "E" : (Tr.ro() ? "V" : "W")).replace('.', Tr.dot());
			RectF gb = new RectF(x, y + 152 * su, x + w, y + 152 * su + 100 * su);
			stroke(Glass.edge(dark), 2 * u);
			c.drawRoundRect(gb, 24 * su, 24 * su, p);
			text(c, Tr.t("GPS COORDINATES", "COORDONATE GPS"), gb.left + 24 * su, gb.top + 28 * su, 22 * su, dim, true, Paint.Align.LEFT);
			text(c, co, gb.left + 24 * su, gb.top + 70 * su, fit(co, 42 * su, true, gb.width() - 48 * su), ink, true, Paint.Align.LEFT);
			bPos.bottom = gb.bottom + 6 * su;
			y = gb.bottom + gapB;
			bGoNav.set(x, y, x + w, y + 104 * su);
			String gn = NavService.running() ? Tr.t("Back to the navigation", "Înapoi la navigare") : Tr.t("Navigation to the nearest town", "Navigare spre cea mai apropiată localitate");
			hug(bGoNav, gn, su);
			pillButton(c, bGoNav, gn, su, dark ? 0xFF14181F : 0xFFFFFFFF, accent, accent, 0);
			y += 104 * su + gapB;
			bTrailBtn.set(x, y, x + w, y + bh);
			boolean have = npts > 0;
			String tn = npts == 1 ? Tr.t("My trail · 1 point", "Urma mea · 1 punct") : have ? fmt("My trail · %s points", "Urma mea · %s puncte", many(npts)) : Tr.t("My trail · none yet", "Urma mea · nicio urmă încă");
			hug(bTrailBtn, tn, su);
			pillButton(c, bTrailBtn, tn, su, have ? ink : dim, Glass.card(dark), Glass.edge(dark), 0);
			y += bh + gapB;
			bZone.set(x, y, x + w, y + bh);
			boolean cov = !Double.isNaN(lat) && Relief.covers(ctx, lat, lon);
			String zt;
			int zc = dim;
			if (Relief.working) zt = fmt("Saving the zone… %s of %s · %s", "Salvez zona… %s din %s · %s", Relief.done, Relief.total, mb(Relief.bytes));
			else if (Relief.failed) {
				zt = Tr.t("The zone could not be saved · try again", "Zona nu s-a putut salva · încearcă din nou");
				zc = warn;
			} else if (cov) zt = fmt("Zone saved · %s km · %s", "Zonă salvată · %s km · %s", Math.round("mountain".equals(Relief.result) ? Relief.MOUNTAIN_KM : Relief.PLAIN_KM), mb(Relief.zoneSize(ctx, lat, lon, "mountain".equals(Relief.result) ? Relief.MOUNTAIN_KM : Relief.PLAIN_KM)));
			else {
				zt = Double.isNaN(lat) ? Tr.t("Save the zone (offline)", "Salvează zona (fără internet)") : fmt("Save the zone · about %s", "Salvează zona · circa %s", mb(Relief.tiles(lat, lon, Relief.PLAIN_KM).size() * 122000L));
				zc = ink;
			}
			hug(bZone, zt, su);
			pillButton(c, bZone, zt, su, zc, Glass.card(dark), cov ? okc : Glass.edge(dark), 0);
			paragraph(c, mapNote, x, y + bh + 6 * dp + ns * 0.64f, ns, w, TextSize.NOTE_ROWS, dim);
			}
		} else if (scr == S_TRAIL || scr == S_STOP) {
			String cap = scr == S_TRAIL ? Tr.t("YOUR TRAIL · SAVED ON THE PHONE", "URMA TA · SALVATĂ ÎN TELEFON") : Tr.t("YOUR TRAIL", "URMA TA");
			text(c, cap, x, y + 12 * su, fit(cap, 26 * su, true, w), dim, true, Paint.Align.LEFT);
			String km = dist(tl == null ? 0 : tl.meters());
			String big = npts == 1 ? fmt("1 point · %s", "1 punct · %s", km) : fmt("%s points · %s", "%s puncte · %s", many(npts), km);
			text(c, big, x, y + 74 * su, fit(big, 60 * su, true, w), ink, true, Paint.Align.LEFT);
			y += 132 * su;
			if (small) {
				// small sheet: the line above, and "Continue" when the navigation is stopped
				if (scr == S_STOP) {
					float cb = 96 * su;
					bCont.set(x, box.bottom - 24 * su - cb, x + w, box.bottom - 24 * su);
					hug(bCont, Tr.t("Continue", "Continuă"), su);
					pillButton(c, bCont, Tr.t("Continue", "Continuă"), su, dark ? 0xFF14181F : 0xFFFFFFFF, accent, accent, 0);
				}
			} else if (scr == S_TRAIL) {
				String s2 = npts == 0 ? "" : fmt("from %s · last point %s", "din %s · ultimul punct %s", hhmm(tl.pts.get(0).time), ago(tl.pts.get(npts - 1).time));
				text(c, s2, x, y, fit(s2, 29 * su, false, w), dim, false, Paint.Align.LEFT);
				y += 50 * su;
				// the legend: a point, a gap
				float lx = x;
				fill(teal);
				c.drawCircle(lx + 14 * su, y - 8 * su, 14 * su, p);
				String l1 = Tr.t("saved point", "punct salvat");
				text(c, l1, lx + 40 * su, y, 25 * su, dim, false, Paint.Align.LEFT);
				lx += 40 * su + width(l1, 25 * su, false) + 36 * su;
				p.setPathEffect(new android.graphics.DashPathEffect(new float[] { 4 * su, 12 * su }, 0));
				stroke(warn, 6 * su);
				p.setStrokeCap(Paint.Cap.ROUND);
				c.drawLine(lx, y - 8 * su, lx + 56 * su, y - 8 * su, p);
				p.setPathEffect(null);
				text(c, Tr.t("gap (navigation off)", "gol (navigare oprită)"), lx + 70 * su, y, fit(Tr.t("gap (navigation off)", "gol (navigare oprită)"), 25 * su, false, x + w - lx - 70 * su), dim, false, Paint.Align.LEFT);
				y = box.bottom - 26 * su - bh;
				float bw2 = (w - 18 * su) / 2;
				bTrailClose.set(x, y, x + bw2, y + bh);
				bTrailDel.set(x + bw2 + 18 * su, y, x + w, y + bh);
				hug(bTrailClose, Tr.t("Close", "Închide"), bTrailDel, Tr.t("Delete the trail", "Șterge urma"), su);
				pillButton(c, bTrailClose, Tr.t("Close", "Închide"), su, ink, Glass.card(dark), Glass.edge(dark), 0);
				pillButton(c, bTrailDel, Tr.t("Delete the trail", "Șterge urma"), su, red, 0, red, 0);
			} else {
				String s2 = npts == 0 ? Tr.t("No point saved.", "Niciun punct salvat.") : fmt("Last point %s. No points were saved while the navigation was off (dotted line).", "Ultimul punct %s. Cât timp navigarea a fost oprită nu s-au salvat puncte (linie punctată).", ago(tl.pts.get(npts - 1).time));
				List<String> l2 = wrap(s2, 28 * su, false, w);
				for (int i = 0; i < l2.size() && i < 3; i++) text(c, l2.get(i), x, y + i * 36 * su, 28 * su, dim, false, Paint.Align.LEFT);
				y = box.bottom - 26 * su - 3 * bh - 2 * gapB - 44 * su;
				bCont.set(x, y, x + w, y + 104 * su);
				hug(bCont, Tr.t("Continue", "Continuă"), su);
				pillButton(c, bCont, Tr.t("Continue", "Continuă"), su, dark ? 0xFF14181F : 0xFFFFFFFF, accent, accent, 0);
				y += 104 * su + gapB;
				float bw2 = (w - 18 * su) / 2;
				bNew.set(x, y, x + bw2, y + bh);
				bTrailBtn.set(x + bw2 + 18 * su, y, x + w, y + bh);
				hug(bNew, Tr.t("Start a new one", "Începe una nouă"), bTrailBtn, Tr.t("My trail", "Urma mea"), su);
				pillButton(c, bNew, Tr.t("Start a new one", "Începe una nouă"), su, ink, Glass.card(dark), Glass.edge(dark), 0);
				pillButton(c, bTrailBtn, Tr.t("My trail", "Urma mea"), su, ink, Glass.card(dark), Glass.edge(dark), 0);
				String nt = Tr.t("\"Start a new one\" keeps the old trail. Only you can delete it.", "„Începe una nouă” păstrează urma veche. Doar tu o poți șterge.");
				paragraph(c, nt, x, y + bh + 6 * dp + ns * 0.64f, ns, w, TextSize.NOTE_ROWS, dim);
			}
		} else {
			// the way back
			text(c, Tr.t("TARGET · YOUR TRAIL", "ȚINTĂ · URMA TA"), x, y + 12 * su, 26 * su, dim, true, Paint.Align.LEFT);
			Trail.Pt tp = rt.trail.pts.get(rt.target);
			String t1 = Nav.pointName(rt.target).substring(0, 1).toUpperCase(Locale.getDefault()) + Nav.pointName(rt.target).substring(1) + " · " + hhmm(tp.time);
			text(c, t1, x, y + 70 * su, fit(t1, 54 * su, true, w), ink, true, Paint.Align.LEFT);
			double rem = Double.isNaN(lat) ? 0 : rt.remaining(lat, lon);
			String d1 = rt.state == TrailReturn.ARRIVED ? "" : dist(rem);
			float ds = fit(d1, 66 * su, true, w * 0.5f);
			if (d1.length() > 0) {
				text(c, d1, x, y + 150 * su, ds, ink, true, Paint.Align.LEFT);
				text(c, NavGuide.walk(rem), x + width(d1, ds, true) + 18 * su, y + 150 * su, 36 * su, dim, true, Paint.Align.LEFT);
				text(c, Nav.roadLeg ? Tr.t("on roads", "pe drum") : Tr.t("straight line", "linie dreaptă"), x, y + 198 * su, 26 * su, dim, false, Paint.Align.LEFT);
			}
			if (!small) {
			// the points on the way: 4 → 3 → 2
			float cx = x;
			float cy = y + 262 * su;
			text(c, Tr.t("On the way:", "Pe drum:"), cx, cy, 26 * su, dim, false, Paint.Align.LEFT);
			cx += width(Tr.t("On the way:", "Pe drum:"), 26 * su, false) + 16 * su;
			int from = rt.from, to = rt.target, count = from - to + 1;
			int[] show = new int[Math.min(count, 5)];
			for (int i = 0; i < show.length; i++) show[i] = from - i;
			if (count > 5) show[show.length - 1] = to;
			for (int i = 0; i < show.length; i++) {
				int idx = show[i];
				boolean done = rt.passed >= 0 && idx >= rt.passed && idx != to || rt.state == TrailReturn.ARRIVED;
				String lab = (done ? "✓ " : "") + idx;
				float cw = width(lab, 30 * su, true) + 36 * su;
				if (cx + cw > x + w) break;
				RectF chip = new RectF(cx, cy - 34 * su, cx + cw, cy + 14 * su);
				fill(done ? alpha(okc, 0.16f) : Glass.card(dark));
				c.drawRoundRect(chip, 24 * su, 24 * su, p);
				stroke(idx == to ? ink : done ? okc : Glass.edge(dark), (idx == to ? 3 : 2) * u);
				c.drawRoundRect(chip, 24 * su, 24 * su, p);
				text(c, lab, chip.centerX(), chip.centerY(), 30 * su, done ? okc : ink, true, Paint.Align.CENTER);
				cx += cw + 6 * su;
				if (i < show.length - 1) {
					text(c, "→", cx + 10 * su, cy - 6 * su, 26 * su, dim, false, Paint.Align.CENTER);
					cx += 26 * su;
				}
			}
			y = box.bottom - 26 * su - bh;
			float bw2 = (w - 18 * su) / 2;
			bQuiet.set(x, y, x + bw2, y + bh);
			bStop.set(x + bw2 + 18 * su, y, x + w, y + bh);
			hug(bQuiet, Tr.t("Screen off", "Ecran stins"), bStop, Tr.t("Stop going back", "Oprește întoarcerea"), su);
			pillButton(c, bQuiet, Tr.t("Screen off", "Ecran stins"), su, ink, Glass.card(dark), Glass.edge(dark), 0);
			pillButton(c, bStop, Tr.t("Stop going back", "Oprește întoarcerea"), su, red, 0, red, 0);
			}
		}
	}

	/** v3.032.04 (Viorel 31.12): a button only as wide as its words: R keeps its row and its middle; a long label keeps the whole row. */
	private void hug(RectF r, String label, float u) {
		float half = Math.min(r.width(), width(label, 34 * u, true) + 88 * u) / 2, m = r.centerX();
		r.left = m - half;
		r.right = m + half;
	}

	/** Two buttons of one row, each as wide as its words, side by side in the middle. */
	private void hug(RectF a, String la, RectF b, String lb, float u) {
		float x0 = a.left, x1 = b.right, gap = 18 * u, wa = width(la, 34 * u, true) + 88 * u, wb = width(lb, 34 * u, true) + 88 * u;
		if (wa + wb + gap > x1 - x0) return; // the words need the whole row
		float s = (x0 + x1 - wa - wb - gap) / 2;
		a.left = s;
		a.right = s + wa;
		b.left = a.right + gap;
		b.right = b.left + wb;
	}

	/** A rounded button: FILL (0: none) with an edge of EDGE and the label in LABEL; ink for the text of the strokes is TEXT. */
	private void pillButton(Canvas c, RectF r, String label, float u, int text, int fill, int edge, int unused) {
		float rad = r.height() / 2;
		if (fill != 0) {
			fill(fill);
			c.drawRoundRect(r, rad, rad, p);
		}
		stroke(edge, 2 * u);
		c.drawRoundRect(r, rad, rad, p);
		float mw = r.width() - 36 * u;
		if (width(label, 34 * u, true) <= mw) {
			text(c, label, r.centerX(), r.centerY(), 34 * u, text, true, Paint.Align.CENTER);
			return;
		}
		float sz = 29 * u; // too long for one line: two lines, a little smaller, instead of tiny letters
		List<String> ls = wrap(label, sz, true, mw);
		if (ls.size() > 2) { sz = fit(label, 34 * u, true, mw); ls = new ArrayList<String>(); ls.add(label); }
		float lh = sz * 1.15f, y0 = r.centerY() - (ls.size() - 1) * lh / 2;
		for (int i = 0; i < ls.size(); i++) text(c, ls.get(i), r.centerX(), y0 + i * lh, sz, text, true, Paint.Align.CENTER);
	}

	/** Text that wraps to at most MAXLINES lines at the given size (the last line is cut if it still does not fit). */
	private void paragraph(Canvas c, String s, float x, float y, float size, float w, int maxLines, int color) {
		List<String> ls = wrap(s, size, false, w);
		for (int i = 0; i < ls.size() && i < maxLines; i++) text(c, ls.get(i), x, y + i * size * 1.28f, size, color, false, Paint.Align.LEFT);
	}

	private boolean trailFromNav;
	private int prevScr;

	private void openTrail(boolean fromNav) {
		Context ctx = getContext();
		if (!Nav.hasTrail(ctx)) {
			toast(Tr.t("No trail yet: it starts when you press the navigation.", "Nicio urmă încă: pornește odată cu navigarea."));
			return;
		}
		trailFromNav = fromNav;
		prevScr = scr;
		ordinary = true;
		scr = S_TRAIL;
		mode = 0;
		zoom = 1;
		Log.i(ctx, "URMA", "urma deschisă pe hartă: " + Nav.trail.size() + " puncte");
		invalidate();
	}

	/** Taps of the map's own parts; true when the tap was used (the round buttons go on in onTouchEvent). */
	private boolean tapOrdinary(float x, float y) {
		Context ctx = getContext();
		if (bClose.contains(x, y)) {
			if (scr == S_TRAIL) {
				if (trailFromNav) ordinary = false;
				else scr = prevScr == S_TRAIL ? S_POS : prevScr;
				invalidate();
			} else if (scr == S_STOP) {
				scr = S_POS;
				invalidate();
			} else hide();
			return true;
		}
		if (bHome.contains(x, y) || bIn.contains(x, y) || bOut.contains(x, y)) return false;
		if (bSos.contains(x, y) || bGoNav.contains(x, y)) {
			Log.i(ctx, "HARTA", bSos.contains(x, y) ? "SOS: navigarea de urgență" : "navigare spre cea mai apropiată localitate");
			startNav();
			return true;
		}
		if (bTrailBtn.contains(x, y)) {
			openTrail(false);
			return true;
		}
		if (bZone.contains(x, y)) {
			saveZone();
			return true;
		}
		if (bTrailClose.contains(x, y)) {
			if (trailFromNav) ordinary = false;
			else scr = prevScr == S_TRAIL ? S_POS : prevScr;
			invalidate();
			return true;
		}
		if (bTrailDel.contains(x, y)) {
			dialog().setTitle(Tr.t("Delete the trail?", "Ștergi urma?")).setMessage(Tr.t("All the points saved on this trail are lost.", "Toate punctele salvate ale acestei urme se pierd."))
					.setPositiveButton(Tr.t("Delete", "Șterge"), new android.content.DialogInterface.OnClickListener() {
						public void onClick(android.content.DialogInterface d, int w) {
							Nav.deleteTrail(getContext());
							Log.i(getContext(), "URMA", "urma ștearsă de utilizator");
							scr = S_POS;
							ordinary = !NavService.running();
							if (NavService.running()) ordinary = false;
							invalidate();
						}
					}).setNegativeButton(Tr.t("Cancel", "Renunță"), null).show();
			return true;
		}
		if (bCont.contains(x, y)) {
			begin(false);
			return true;
		}
		if (bNew.contains(x, y)) {
			begin(true);
			return true;
		}
		if (bQuiet.contains(x, y)) {
			toast(Tr.t("You can switch the screen off: the navigation goes on and the GPS sleeps between checks.", "Poți stinge ecranul: navigarea merge în fundal, iar GPS-ul doarme între verificări."));
			return true;
		}
		if (bStop.contains(x, y)) {
			endReturn();
			return true;
		}
		if (scr == S_TRAIL) for (Object[] h : ptHit) if (((RectF) h[0]).contains(x, y)) {
			chooseReturn((Integer) h[1]);
			return true;
		}
		return box.contains(x, y);
	}

	private android.app.AlertDialog.Builder dialog() {
		return new android.app.AlertDialog.Builder(getContext(), dark ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert);
	}

	private void toast(String s) {
		android.widget.Toast.makeText(getContext(), s, android.widget.Toast.LENGTH_SHORT).show();
	}

	/** The Call button: one number is dialled at once; outside the EU with several numbers a box lists them. */
	private void callEmergency() {
		final Context ctx = getContext();
		String[][] l = OffMaps.eu(country) ? null : Emergency.list(country);
		if (l == null) {
			dial(Emergency.of(country)[0]);
			return;
		}
		Log.i(ctx, "NAVIGARE", "casetă cu numerele de urgență (" + country + ")");
		final String[][] ll = l;
		String[] items = new String[l.length];
		for (int i = 0; i < l.length; i++) items[i] = l[i][0] + " · " + l[i][1] + (l[i][2].length() > 0 ? "\n" + l[i][2] : "");
		final android.graphics.drawable.Drawable icon = mobileIcon((int) (38 * dp));
		android.widget.ArrayAdapter<String> ad = new android.widget.ArrayAdapter<String>(ctx, android.R.layout.simple_list_item_1, items) {
			@Override
			public View getView(int i, View v, android.view.ViewGroup parent) {
				android.widget.TextView t = (android.widget.TextView) super.getView(i, v, parent);
				t.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null);
				t.setCompoundDrawablePadding((int) (14 * dp));
				t.setMinHeight((int) (56 * dp));
				return t;
			}
		};
		dialog().setTitle(Tr.t("Emergency numbers", "Numere de urgență")).setAdapter(ad, new android.content.DialogInterface.OnClickListener() {
			public void onClick(android.content.DialogInterface d, int i) {
				dial(ll[i][1]);
			}
		}).setNegativeButton(Tr.t("Cancel", "Renunță"), null).show();
	}

	private android.graphics.drawable.Drawable mobileIcon(int px) {
		android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
		phone(new Canvas(bm), px * 0.46f, px / 2f, px * 0.26f, SOS_RED);
		return new android.graphics.drawable.BitmapDrawable(getResources(), bm);
	}

	private void dial(String n) {
		Context ctx = getContext();
		Log.i(ctx, "NAVIGARE", "apel de urgență " + n + " (" + country + ")");
		try {
			ctx.startActivity(new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + n.replace(" ", ""))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
		} catch (Exception ex) {
			Log.w(ctx, "NAVIGARE", "formarea numărului nu a pornit: " + ex);
		}
	}

	/** Two fingers on the map: the zoom, centred between them (the map no longer follows the phone until the button is pressed). */
	private boolean pinch(MotionEvent e, int act) {
		if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
			pinching = false;
			return true;
		}
		if (e.getPointerCount() < 2) return true;
		float x0 = e.getX(0), y0 = e.getY(0), x1 = e.getX(1), y1 = e.getY(1);
		float mx = (x0 + x1) / 2, my = (y0 + y1) / 2, d = (float) Math.hypot(x1 - x0, y1 - y0);
		if (!pinching || act == MotionEvent.ACTION_POINTER_DOWN) {
			if (!map.contains(mx, my)) return true;
			pinching = true;
			dragging = true;
			pinchD0 = Math.max(1, d);
			pinchMpp0 = (float) mpp;
			pinchLa0 = mLa - (my - map.centerY()) * mpp / 110540;
			pinchLo0 = mLo + (mx - map.centerX()) * mpp / (111320 * mCos);
			return true;
		}
		if (act != MotionEvent.ACTION_MOVE) return true;
		mode = 2;
		freeMpp = Math.max(0.15f, Math.min(60f, pinchMpp0 * pinchD0 / Math.max(1, d)));
		double cos = Math.max(0.05, Math.cos(Math.toRadians(pinchLa0)));
		freeLa = pinchLa0 + (my - map.centerY()) * freeMpp / 110540;
		freeLo = pinchLo0 - (mx - map.centerX()) * freeMpp / (111320 * cos);
		lastX = mx;
		lastY = my;
		invalidate();
		return true;
	}

	private void send() {
		if (Double.isNaN(lat)) return;
		Context ctx = getContext();
		StringBuilder b = new StringBuilder(Tr.t("NAVIGATION", "NAVIGARE")).append(" · Meteo Alarm\n");
		b.append(Tr.t("GPS position", "Poziție GPS")).append(": ").append(Nav.coords(lat, lon));
		if (!townOnly && !Float.isNaN(acc)) b.append(" (±").append(Math.round(acc)).append(" m)");
		b.append("\nhttps://maps.google.com/?q=").append(String.format(Locale.US, "%.5f,%.5f", lat, lon));
		if (near.here != null) b.append("\n").append(Tr.t("You are in", "Ești în")).append(": ").append(near.here.name);
		for (int i = 0; i < near.towns.size(); i++) {
			CompassPanel.Town t = near.towns.get(i);
			NavRoute.Route r = i < 3 ? Nav.routes[i] : null;
			b.append("\n- ").append(t.name).append(": ").append(r != null ? dist(r.meters) + " " + Tr.t("on the way", "pe drum") : "≈ " + dist(t.km * 1000)).append(" · ").append(CompassPanel.dir8(t.bearing)).append(" ").append(Math.round(t.bearing)).append("°");
		}
		Log.i(ctx, "NAVIGARE", "trimite poziția");
		try {
			ctx.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, b.toString()), Tr.t("Send the position", "Trimite poziția")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
		} catch (Exception ex) {
			Log.w(ctx, "NAVIGARE", "trimiterea nu a pornit: " + ex);
		}
	}
}
