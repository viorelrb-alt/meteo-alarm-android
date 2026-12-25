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
			named(l, bSearch, Tr.t("Search a street or a place", "Caută stradă sau localitate"));
			named(l, bSos, Tr.t("Emergency navigation", "Navigare de urgență"));
			named(l, bHotel, Tr.t("Hotel", "Hotel"));
			named(l, bCar, Tr.t("Car", "Mașina"));
			named(l, bSave, Tr.t("Save", "Salvează"));
			named(l, bGo, Tr.t("Start the guidance", "Pornește ghidarea"));
			named(l, bOff, Tr.t("Screen off", "Ecran stins"));
			named(l, bStop, Tr.t("Stop the guidance", "Oprește ghidarea"));
			named(l, bSend2, Tr.t("Send the position", "Trimite poziția"));
		} else {
			boolean several = !OffMaps.eu(country) && Emergency.list(country) != null;
			named(l, bCall, several ? Tr.t("Emergency numbers", "Numere de urgență") : Tr.t("Call ", "Sună ") + Emergency.of(country)[0]);
			named(l, bSend, Tr.t("Send the position", "Trimite poziția"));
			for (int i = 0; i < 3 && i < near.towns.size(); i++) named(l, tab[i], near.towns.get(i).name);
			named(l, bGuide, NavService.running() ? Tr.t("Screen off: on", "Ecran stins: pornit") : Tr.t("Screen off", "Ecran stins"));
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
		NavFetch.listener = null;
		try {
			if (lm != null) lm.removeUpdates(fix);
		} catch (RuntimeException e) {
			// nothing to remove
		}
		setVisibility(GONE);
		if (onClose != null) onClose.run();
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
		if (Nav.guide != null && Nav.picked == pick && Nav.guide.route == r) return Nav.guide;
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
		float m = 28 * u, top = 52 * u, bot = H - 40 * u;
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
			map.set(m, top, m + mw, bot);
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
		float gpsH = 112 * u, tabsH = 96 * u, insH = 0, statH = 50 * u, btnH = 98 * u, gap = 16 * u;
		boolean routeOk = route != null && g != null;
		boolean guideBtn = routeOk;
		boolean getBtn = !routeOk && !NavFetch.busy() && NetJob.online(getContext());
		float lowH = gpsH + gap + tabsH + gap + statH + (guideBtn || getBtn ? gap + btnH : 0);
		float y = top;
		if (land) {
			float need = lowH + (banner ? bannerH + gap : 0);
			f = Math.min(1, (bot - top) / need);
			gpsH *= f; tabsH *= f; insH *= f; statH *= f; btnH *= f; gap *= f; bannerH *= f;
		} else {
			if (banner) {
				drawBanner(c, colX, y, colW, bannerH, bl, fs, red, ink, dim, u);
				y += bannerH + gap;
			}
			float lowTop = bot - lowH;
			if (lowTop < y + 360 * u) {
				f = Math.max(0.6f, (bot - y - 360 * u) / lowH);
				gpsH *= f; tabsH *= f; insH *= f; statH *= f; btnH *= f; gap *= f;
				lowH = gpsH + gap + tabsH + gap + statH + (guideBtn || getBtn ? gap + btnH : 0);
				lowTop = bot - lowH;
			}
			map.set(m, y, W - m, lowTop - gap);
		}
		// The map (or the compass when there are no roads).
		c.save();
		c.clipRect(map);
		fill(dark ? 0xFF0A1020 : 0xFFEEF1F5);
		c.drawRect(map, p);
		if (has) drawMap(c, route, to, u, ink, dim, accent, red);
		else drawDial(c, map, u, ink, dim, accent, red);
		c.restore();
		stroke(Glass.edge(dark), 2 * u);
		c.drawRoundRect(map, 30 * u, 30 * u, p);
		overlays(c, u, ink, dim, red, has);
		// The column / the lower part.
		float x = colX, w = colW;
		float yy = land ? top : lowTopOf(bot, gpsH, tabsH, insH, statH, btnH, gap, guideBtn || getBtn);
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
		text(c, pr, x + w - 28 * u, yy + gpsH * 0.27f, 26 * u * f, dim, false, Paint.Align.RIGHT);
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
			float tx = tab[i].left + 66 * u, mw = tab[i].right - tx - 10 * u;
			text(c, t.name, tx, tab[i].top + tabsH * 0.34f, fit(t.name, 30 * u * f, true, mw), ink, true, Paint.Align.LEFT);
			NavRoute.Route r = i < 3 ? Nav.routes[i] : null;
			String d = r != null ? dist(r.meters) : "≈ " + dist(t.km * 1000);
			text(c, d, tx, tab[i].top + tabsH * 0.7f, fit(d, 27 * u * f, false, mw), dim, false, Paint.Align.LEFT);
		}
		yy += tabsH + gap;
		// (the next turn is in the glass sheet over the map)
		// The numbers
		fill(Glass.edge(dark));
		c.drawRect(x, yy - gap / 2, x + w, yy - gap / 2 + Math.max(1, dp), p);
		String s1 = routeOk ? dist(g.remaining) + " " + Tr.t("on the way", "pe drum") : to != null ? "≈ " + dist(to.km * 1000) : "–";
		String s2 = routeOk ? NavGuide.walk(g.remaining) + " " + Tr.t("on foot", "pe jos") : "";
		String s3 = to == null ? "" : CompassPanel.dir8(to.bearing) + " " + Math.round(to.bearing) + "° " + Tr.t("direction", "direcția");
		float sw = fit(s1 + s2 + s3, 28 * u * f, false, w) ;
		text(c, s1, x, yy + statH / 2, sw, ink, true, Paint.Align.LEFT);
		text(c, s2, x + w / 2, yy + statH / 2, sw, dim, false, Paint.Align.CENTER);
		text(c, s3, x + w, yy + statH / 2, sw, dim, false, Paint.Align.RIGHT);
		yy += statH + gap;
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
			pillButton(c, bGuide, on ? Tr.t("Screen off: on", "Ecran stins: pornit") : Tr.t("Screen off", "Ecran stins"), u, on ? accent : ink, Glass.card(dark), on ? accent : Glass.edge(dark), 0);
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

	private double[] wayBox;
	private List<NavRoute.Way> boxFor;

	private void boxes() {
		List<NavRoute.Way> w = Nav.ways;
		if (w == boxFor && wayBox != null) return;
		wayBox = new double[w.size() * 4];
		for (int i = 0; i < w.size(); i++) {
			NavRoute.Way y = w.get(i);
			double a = 90, b = 180, c = -90, d = -180;
			for (int j = 0; j < y.lat.length; j++) {
				a = Math.min(a, y.lat[j]);
				c = Math.max(c, y.lat[j]);
				b = Math.min(b, y.lon[j]);
				d = Math.max(d, y.lon[j]);
			}
			wayBox[4 * i] = a;
			wayBox[4 * i + 1] = b;
			wayBox[4 * i + 2] = c;
			wayBox[4 * i + 3] = d;
		}
		boxFor = w;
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

	private void drawMap(Canvas c, NavRoute.Route r, CompassPanel.Town to, float u, int ink, int dim, int accent, int red) {
		if (Double.isNaN(lat)) return;
		fitMap(r, to);
		boxes();
		double s = mLa - map.height() / 2 * mpp / 110540, n = mLa + map.height() / 2 * mpp / 110540;
		double w = mLo - map.width() / 2 * mpp / (111320 * mCos), e = mLo + map.width() / 2 * mpp / (111320 * mCos);
		List<NavRoute.Way> ws = Nav.ways;
		int[] colors = dark ? new int[] { 0xFF39465C, 0xFF46546C, 0xFF4B5A74, 0xFF5B6B86, 0xFF6A7B97, 0xFF7C8DAA, 0xFF8EA0BD }
				: new int[] { 0xFFB9C2D0, 0xFFA9B4C6, 0xFFB4BFD0, 0xFF9AA7BC, 0xFF8895AE, 0xFF7886A1, 0xFF687892 };
		float[] widths = { 3, 4, 4, 6, 8, 10, 12 };
		// v2.331: the buildings under the roads (when the file of the place is on the phone)
		if (mpp < 6) {
			int bf = dark ? 0xFF2B3649 : 0xFFD3DBE8, be = dark ? 0xFF3A4760 : 0xFFB4BFD1;
			for (Bld b : Bld.get(getContext(), mLa, mLo)) b.draw(c, p, map, mLa, mLo, mpp, bf, be, mpp < 1.8 ? Math.max(1f, dp * 0.6f) : 0);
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
		// The towns (the chosen one first, a name that would cover another is left out).
		if (ordinary) markPlaces(c, u, ink, red);
		else for (int pass = 0; pass < 2; pass++) for (int i = 0; i < near.towns.size(); i++) {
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
				CompassPanel.houseMark(c, p, cx, cy, 20 * u, CompassPanel.TOWN_COL[i], dark ? 0xFF0A1020 : 0xFFFFFFFF);
				continue;
			}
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
		fill(SOS_RED);
		c.drawCircle(bCall.centerX(), bCall.centerY(), cr, p);
		phone(c, bCall.centerX() + 6 * u, bCall.centerY(), 38 * u, 0xFFFFFFFF);
		fill(bg);
		c.drawCircle(bSend.centerX(), bSend.centerY(), cr, p);
		stroke(Glass.edge(dark), 2 * u);
		c.drawCircle(bSend.centerX(), bSend.centerY(), cr, p);
		shareMark(c, bSend.centerX(), bSend.centerY(), 22 * u, ink);
		float left = bCall.right + 14 * u;
		bHome.setEmpty();
		if (has) {
			float R = 52 * u, cx = map.right - 14 * u - 40 * u, zr0 = 40 * u;
			float cy = map.bottom - 14 * u - 4 * zr0 - 28 * u - 14 * u - R;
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
		String sn = street.length() > 0 ? street : ok ? g.onWay() : "";
		String toward = curTo != null ? curTo.name : ordinary ? toName : "";
		l3 = (sn.length() > 0 ? Tr.t("on ", "pe ") + sn + " · " : "") + (toward.length() == 0 ? "" : Tr.t("toward ", "spre ") + toward);
		if (l1.length() > 0) text(c, l1, tx, sheet.top + sh * 0.30f, fit(l1, 66 * u, true, mw), ink, true, Paint.Align.LEFT);
		text(c, l2, tx, sheet.top + sh * (l1.length() > 0 ? 0.60f : 0.42f), fit(l2, 36 * u, true, mw), bad ? red : ink, true, Paint.Align.LEFT);
		text(c, l3, tx, sheet.top + sh * (l1.length() > 0 ? 0.85f : 0.74f), fit(l3, 27 * u, false, mw), dim, false, Paint.Align.LEFT);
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
		if (ordinary && tapOrdinary(x, y)) return true;
		if (bClose.contains(x, y)) {
			if (fromMap) {
				ordinary = true;
				invalidate();
			} else hide();
		} else if (banner && bBanner.contains(x, y)) {
			banner = false;
			invalidate();
		} else if (bCall.contains(x, y)) callEmergency();
		else if (bSend.contains(x, y)) send();
		else if (bStopG.contains(x, y)) {
			if (NavService.running()) {
				NavService.end(ctx);
				Nav.guide = null;
				Nav.guiding = "";
				Log.i(ctx, "NAVIGARE", "ghidare oprită");
				postDelayed(again, 600);
				invalidate();
			}
		} else if (bGuide.contains(x, y)) {
			if (NavService.running()) {
				NavService.end(ctx);
				Nav.guide = null;
				Nav.guiding = "";
				Log.i(ctx, "NAVIGARE", "ghidare oprită");
			} else if (pick < 3 && Nav.routes[pick] != null) {
				Nav.follow(pick);
				NavService.begin(ctx.getApplicationContext());
				// the guidance starts: the map comes close on the phone, to see the street
				mode = 1;
				fixedMpp = 0.9f;
				if (!Locator.background(ctx)) android.widget.Toast.makeText(ctx, Tr.t("For the guidance with the screen off, allow the location all the time (Settings › Permissions).",
						"Pentru ghidarea cu ecranul stins permite locația tot timpul (Setări › Permisiuni)."), android.widget.Toast.LENGTH_LONG).show();
			}
			postDelayed(again, 600);
			invalidate();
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

	/** Opens the map (the main screen's compass button): the streets on the phone, the phone's place, search, a way on foot, SOS. */
	void showMap(Cities cities, double la, double lo, float head, boolean dark, boolean imperial, String town) {
		wantView = true;
		viewName = town == null ? "" : town;
		show(cities, la, lo, head, dark, imperial);
		ordinary = true;
		fromMap = true;
		banner = false;
		mode = viewing ? 2 : 1;
		fixedMpp = 2.0f;
		walk = false;
		toName = "";
		destLa = Double.NaN;
		destLo = Double.NaN;
		destRoute = null;
		destGuide = null;
		if (NavService.running() && Nav.picked == 3 && Nav.guide != null) {
			// the guidance with the screen off to a place of the map is still going: it is shown again
			destRoute = Nav.guide.route;
			destGuide = Nav.guide;
			destName = Nav.guiding;
			toName = destName;
			int n = destRoute.lat.length;
			destLa = destRoute.lat[n - 1];
			destLo = destRoute.lon[n - 1];
			walk = true;
			fixedMpp = 0.9f;
		}
		Log.i(getContext(), "HARTA", "harta deschisă");
		invalidate();
	}

	private NavGuide activeGuide() {
		if (destRoute == null) return null;
		if (Nav.guide != null && Nav.picked == 3 && Nav.guide.route == destRoute) return Nav.guide;
		if (destGuide == null || destGuide.route != destRoute) {
			destGuide = new NavGuide(destRoute);
			if (!Double.isNaN(lat)) destGuide.update(lat, lon, -1, 0, 0);
		}
		return destGuide;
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
	}

	/** A place is chosen (a search result, a saved place, a tap on the map): the way on foot to it is worked out on the phone. */
	private void chooseDest(final String name, final double la, final double lo) {
		if (viewing) {
			android.widget.Toast.makeText(getContext(), Tr.t("The walking way appears when you are on this map. Press the blue button to go back to your position.", "Traseul pe jos apare când ești pe harta aceasta. Apasă butonul albastru ca să revii la poziția ta."), android.widget.Toast.LENGTH_LONG).show();
			return;
		}
		if (Double.isNaN(lat)) {
			android.widget.Toast.makeText(getContext(), Tr.t("Waiting for the GPS position…", "Aștept poziția GPS…"), android.widget.Toast.LENGTH_SHORT).show();
			return;
		}
		destName = name;
		toName = name;
		destLa = la;
		destLo = lo;
		destRoute = null;
		destGuide = null;
		walk = false;
		destWorking = true;
		mode = 0;
		zoom = 1;
		final double fromLa = lat, fromLo = lon;
		final List<NavRoute.Way> ws = Nav.ways;
		Log.i(getContext(), "HARTA", "loc ales: " + name);
		new Thread(new Runnable() {
			public void run() {
				NavRoute.Route r = null;
				try {
					if (!ws.isEmpty()) r = new NavRoute(ws).find(fromLa, fromLo, la, lo);
				} catch (Throwable e) {
					Log.w(getContext(), "HARTA", "traseul nu s-a putut calcula: " + e);
				}
				final NavRoute.Route fr = r;
				post(new Runnable() {
					public void run() {
						if (destLa != la || destLo != lo) return;
						destWorking = false;
						destRoute = fr;
						destGuide = null;
						Log.i(getContext(), "HARTA", fr == null ? "fără traseu pe drumurile din telefon" : String.format(Locale.US, "traseu pe jos %.0f m", fr.meters));
						invalidate();
					}
				});
			}
		}, "map-route").start();
		invalidate();
	}

	private void clearDest() {
		destLa = Double.NaN;
		destLo = Double.NaN;
		destRoute = null;
		destGuide = null;
		destWorking = false;
		walk = false;
		toName = "";
		if (NavService.running() && Nav.picked == 3) {
			NavService.end(getContext());
			Nav.guide = null;
			Nav.guiding = "";
		}
		mode = 1;
		fixedMpp = 2.0f;
	}

	private String townHere() {
		if (near.here != null) return near.here.name;
		return near.towns.isEmpty() ? "" : near.towns.get(0).name;
	}

	/** The way's street names for the line under the distance: "On A, then B". */
	private String viaLine() {
		if (destRoute == null) return "";
		String a = "", b = "";
		for (NavRoute.Step st : destRoute.steps) {
			if (st.name == null || st.name.length() == 0) continue;
			if (a.length() == 0) a = st.name;
			else if (!st.name.equals(a)) {
				b = st.name;
				break;
			}
		}
		if (a.length() == 0) return "";
		return b.length() == 0 ? Tr.t("Along ", "Pe ") + a : Tr.t("Along ", "Pe ") + a + Tr.t(", then ", ", apoi ") + b;
	}

	private void drawOrdinary(Canvas c) {
		int W = getWidth(), H = getHeight();
		int[] k = Theme.colors(dark);
		int page = k[0], ink = k[1], dim = k[2], accent = k[10];
		int red = dark ? 0xFFF87171 : 0xFFD64545;
		boolean land = W > H;
		float u = Math.min(W, H) / 1080f * uk();
		if (Math.min(W, H) / dp >= 600) u *= 0.85f;
		clearEmergencyRects();
		clearOrdinaryRects();
		fill(page);
		c.drawRect(0, 0, W, H, p);
		boolean has = !Nav.ways.isEmpty();
		NavGuide g = activeGuide();
		boolean haveDest = !Double.isNaN(destLa);
		boolean walking = walk && destRoute != null && g != null;
		float m = 28 * u, top = 52 * u, bot = H - 24 * u;
		float r = 44 * u;
		// the lower sheet's size by what it shows
		float sh;
		if (walking) sh = 300 * u;
		else if (haveDest) sh = destRoute != null ? 590 * u : destWorking ? 330 * u : 470 * u;
		else sh = has ? 360 * u : 430 * u;
		float sw = land ? Math.min(W * 0.46f, 700 * u) : W - 2 * m;
		float sx = land ? W - m - sw : m;
		if (land) sh = Math.min(sh, bot - top);
		float sTop = bot - sh;
		box.set(sx, sTop, sx + sw, bot);
		float mapRight = land ? sx - m : W;
		map.set(0, 0, mapRight, land ? H : sTop + 30 * u);
		curG = g;
		curRoute = destRoute;
		curTo = null;
		// the map
		c.save();
		c.clipRect(map);
		fill(dark ? 0xFF0A1020 : 0xFFEEF1F5);
		c.drawRect(map, p);
		if (has) drawMap(c, destRoute, null, u, ink, dim, accent, red);
		else {
			text(c, Tr.t("The map of this area is not on the phone yet", "Harta acestei zone nu e încă în telefon"), map.centerX(), map.centerY() - 40 * u, fit(Tr.t("The map of this area is not on the phone yet", "Harta acestei zone nu e încă în telefon"), 36 * u, true, map.width() - 80 * u), dim, true, Paint.Align.CENTER);
		}
		c.restore();
		// the top: the glass sheet with the next turn while walking, else the close button and the search bar
		float topRight = mapRight - m;
		sheet.setEmpty();
		bClose.set(m, top, m + 2 * r, top + 2 * r);
		float rowBottom = top + 2 * r;
		if (walking) {
			float tr0 = topRight - 2 * r - 14 * u;
			glassSheet(c, u, ink, dim, red, m, top, tr0, 200 * u);
			bClose.set(topRight - 2 * r, top, topRight, top + 2 * r);
			Glass.drawClose(c, p, bClose.centerX(), bClose.centerY(), r, dark);
			rowBottom = sheet.bottom;
		} else {
			Glass.drawClose(c, p, bClose.centerX(), bClose.centerY(), r, dark);
			bSearch.set(bClose.right + 14 * u, top, topRight, top + 2 * r);
			fill(Glass.alpha(dark ? 0xFF0F1830 : 0xFFFFFFFF, 0.92f));
			c.drawRoundRect(bSearch, r, r, p);
			stroke(Glass.edge(dark), 2 * u);
			c.drawRoundRect(bSearch, r, r, p);
			float ix = bSearch.left + 44 * u;
			stroke(dim, 4 * u);
			c.drawCircle(ix, bSearch.centerY() - 3 * u, 12 * u, p);
			c.drawLine(ix + 9 * u, bSearch.centerY() + 6 * u, ix + 18 * u, bSearch.centerY() + 15 * u, p);
			String hint = haveDest ? destName : Tr.t("Search a street or a place", "Caută stradă sau localitate");
			float hs = fit(hint, 33 * u, haveDest, bSearch.right - ix - 60 * u);
			text(c, hint, ix + 38 * u, bSearch.centerY(), hs, haveDest ? ink : dim, haveDest, Paint.Align.LEFT);
		}
		// what the phone is doing (no internet, roads being fetched)
		String st = null;
		if (NavFetch.busy()) {
			int pc = NavFetch.percent();
			st = Tr.t("Downloading the map ", "Descărcare hartă ") + (pc > 0 ? pc + "%" : "…");
		} else if (Nav.working) st = Tr.t("Working out the way…", "Se calculează traseul…");
		else if (note.length() > 0 && System.currentTimeMillis() < noteUntil) st = note;
		else if (!NetJob.online(getContext())) st = has ? Tr.t("No internet · the map is on the phone", "Fără internet · harta e din telefon") : Tr.t("No internet · no map saved", "Fără internet · fără hartă salvată");
		if (st != null) {
			float ts = 27 * u;
			float tw = Math.min(topRight - m, width(st, ts, true) + 44 * u);
			RectF pill = new RectF(m, rowBottom + 14 * u, m + tw, rowBottom + 14 * u + 50 * u);
			fill(Glass.alpha(dark ? 0xFF0A1020 : 0xFFFFFFFF, 0.9f));
			c.drawRoundRect(pill, 25 * u, 25 * u, p);
			stroke(Glass.edge(dark), 2 * u);
			c.drawRoundRect(pill, 25 * u, 25 * u, p);
			text(c, st, pill.centerX(), pill.centerY(), fit(st, ts, true, tw - 30 * u), ink, true, Paint.Align.CENTER);
		}
		// v2.331 (Viorel): the user must know that a street can be searched or a place chosen on the map
		if (!walking && !haveDest) {
			String hn = Tr.t("Search a street or touch the map to choose the place", "Caută o stradă sau atinge harta ca să alegi locul");
			float hs = 40 * u, hw = topRight - m - 90 * u;
			String l1 = hn, l2 = "";
			if (width(hn, hs, true) > hw) {
				int cut = hn.lastIndexOf(' ', hn.length() / 2 + 6);
				if (cut < 0) cut = hn.indexOf(' ');
				l1 = hn.substring(0, cut);
				l2 = hn.substring(cut + 1);
			}
			float hy = rowBottom + 14 * u + (st != null ? 64 * u : 0);
			float hh = (l2.length() > 0 ? 2.2f : 1.4f) * hs + 28 * u;
			RectF hb = new RectF(m, hy, topRight, hy + hh);
			fill(Glass.alpha(dark ? 0xFF0A1020 : 0xFFFFFFFF, 0.94f));
			c.drawRoundRect(hb, 34 * u, 34 * u, p);
			stroke(accent, 3 * u);
			c.drawRoundRect(hb, 34 * u, 34 * u, p);
			float tx0 = hb.left + 36 * u;
			text(c, l1, tx0, hb.top + hh / 2 - (l2.length() > 0 ? 0.55f * hs : 0), fit(l1, hs, true, hb.width() - 72 * u), ink, true, Paint.Align.LEFT);
			if (l2.length() > 0) text(c, l2, tx0, hb.top + hh / 2 + 0.55f * hs, fit(l2, hs, true, hb.width() - 72 * u), ink, true, Paint.Align.LEFT);
		}
		// the round buttons: zoom, back to the phone, SOS
		float zr = 40 * u, sx0 = mapRight - m;
		float yb = (land ? bot : sTop) - 14 * u;
		bOut.set(sx0 - 2 * zr, yb - 2 * zr, sx0, yb);
		bIn.set(sx0 - 2 * zr, bOut.top - 14 * u - 2 * zr, sx0, bOut.top - 14 * u);
		bHome.set(sx0 - 2 * zr, bIn.top - 14 * u - 2 * zr, sx0, bIn.top - 14 * u);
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
		float sr = (walking ? 36 : 48) * u;
		if (viewing) bSos.setEmpty();
		else {
		bSos.set(m, (land ? bot : sTop) - 14 * u - 2 * sr, m + 2 * sr, (land ? bot : sTop) - 14 * u);
		fill(SOS_RED);
		c.drawCircle(bSos.centerX(), bSos.centerY(), sr, p);
		text(c, "SOS", bSos.centerX(), bSos.centerY(), sr * 0.62f, 0xFFFFFFFF, true, Paint.Align.CENTER);
		if (!walking) {
			String sl = Tr.t("Emergency navigation", "Navigare de urgență");
			float ts = 27 * u, tw = width(sl, ts, true) + 36 * u;
			RectF pill = new RectF(bSos.right + 12 * u, bSos.centerY() - 26 * u, bSos.right + 12 * u + tw, bSos.centerY() + 26 * u);
			fill(bg);
			c.drawRoundRect(pill, 26 * u, 26 * u, p);
			stroke(Glass.edge(dark), 2 * u);
			c.drawRoundRect(pill, 26 * u, 26 * u, p);
			text(c, sl, pill.centerX(), pill.centerY(), ts, ink, true, Paint.Align.CENTER);
		}
		}
		// the lower sheet
		fill(Glass.alpha(dark ? 0xFF0F1830 : 0xFFF4F8FC, 0.97f));
		c.drawRoundRect(box, 40 * u, 40 * u, p);
		stroke(Glass.edge(dark), 2 * u);
		c.drawRoundRect(box, 40 * u, 40 * u, p);
		float x = box.left + 28 * u, w = box.width() - 56 * u, y = box.top + 26 * u;
		if (walking) {
			String d1 = g.arrived ? Tr.t("You have arrived", "Ai ajuns") : dist(g.remaining);
			float ds = fit(d1, 70 * u, true, w * 0.5f);
			text(c, d1, x, y + 46 * u, ds, ink, true, Paint.Align.LEFT);
			if (!g.arrived) text(c, NavGuide.walk(g.remaining), x + width(d1, ds, true) + 18 * u, y + 56 * u, 36 * u, dim, true, Paint.Align.LEFT);
			String to = destName;
			float tw = w - width(d1, ds, true) - 160 * u;
			if (tw > 120 * u) text(c, to, x + w, y + 46 * u, fit(to, 29 * u, false, tw), dim, false, Paint.Align.RIGHT);
			y += 112 * u;
			float bh = 100 * u, bw2 = (w - 18 * u) / 2;
			bOff.set(x, y, x + bw2, y + bh);
			bStop.set(x + bw2 + 18 * u, y, x + w, y + bh);
			pillButton(c, bOff, NavService.running() ? Tr.t("Screen off: on", "Ecran stins: pornit") : Tr.t("Screen off", "Ecran stins"), u, ink, Glass.card(dark), Glass.edge(dark), ink);
			pillButton(c, bStop, Tr.t("Stop the guidance", "Oprește ghidarea"), u, red, 0, red, red);
		} else if (haveDest) {
			text(c, Tr.t("WALKING WAY", "TRASEU PE JOS"), x, y + 12 * u, 26 * u, dim, true, Paint.Align.LEFT);
			y += 34 * u;
			if (destWorking) {
				text(c, Tr.t("Working out the way…", "Se calculează traseul…"), x, y + 60 * u, 44 * u, ink, true, Paint.Align.LEFT);
				y += 130 * u;
			} else if (destRoute != null) {
				String d1 = dist(destRoute.meters);
				float ds = fit(d1, 84 * u, true, w * 0.55f);
				text(c, d1, x, y + 48 * u, ds, ink, true, Paint.Align.LEFT);
				text(c, NavGuide.walk(destRoute.meters), x + width(d1, ds, true) + 18 * u, y + 58 * u, 38 * u, dim, true, Paint.Align.LEFT);
				String via = viaLine() + (NetJob.online(getContext()) ? "" : " · " + Tr.t("no internet", "fără internet"));
				text(c, via, x, y + 118 * u, fit(via, 28 * u, false, w), dim, false, Paint.Align.LEFT);
				y += 158 * u;
				bGo.set(x, y, x + w, y + 104 * u);
				pillButton(c, bGo, Tr.t("Start the guidance", "Pornește ghidarea"), u, dark ? 0xFF14181F : 0xFFFFFFFF, accent, accent, 0);
				y += 104 * u + 16 * u;
			} else {
				double km = CompassPanel.km(lat, lon, destLa, destLo);
				String l1 = Tr.t("No way found on the roads on the phone", "Niciun traseu pe drumurile din telefon");
				text(c, l1, x, y + 40 * u, fit(l1, 36 * u, true, w), ink, true, Paint.Align.LEFT);
				String l2 = Tr.t("Straight line: ", "Linie dreaptă: ") + "≈ " + dist(km * 1000) + " · " + CompassPanel.dir8(CompassPanel.bearing(lat, lon, destLa, destLo));
				text(c, l2, x, y + 96 * u, fit(l2, 30 * u, false, w), dim, false, Paint.Align.LEFT);
				y += 150 * u;
			}
			float bh = 92 * u, bw2 = (w - 18 * u) / 2;
			bSave.set(x, y, x + bw2, y + bh);
			bSend2.set(x + bw2 + 18 * u, y, x + w, y + bh);
			pillButton(c, bSave, savedDest() != null ? Tr.t("Delete the place", "Șterge locul") : Tr.t("Save the place", "Salvează locul"), u, ink, Glass.card(dark), Glass.edge(dark), ink);
			pillButton(c, bSend2, Tr.t("Send the position", "Trimite poziția"), u, ink, Glass.card(dark), Glass.edge(dark), ink);
		} else {
			text(c, viewing ? Tr.t("THE MAP OF", "HARTA LOCALITĂȚII") : Tr.t("YOU ARE ON", "EȘTI PE"), x, y + 12 * u, 26 * u, dim, true, Paint.Align.LEFT);
			String sn = viewing ? viewName : street.length() > 0 ? street : townHere().length() > 0 ? townHere() : Double.isNaN(lat) ? Tr.t("Waiting for the GPS…", "Aștept GPS…") : Tr.t("Position found", "Poziție găsită");
			text(c, sn, x, y + 78 * u, fit(sn, 64 * u, true, w), ink, true, Paint.Align.LEFT);
			StringBuilder sub = new StringBuilder();
			if (street.length() > 0 && townHere().length() > 0) sub.append(townHere());
			if (!townOnly && !Float.isNaN(acc)) sub.append(sub.length() > 0 ? " · " : "").append("±").append(Math.round(imperial ? acc * 3.28084 : acc)).append(imperial ? " ft" : " m");
			if (!townOnly && speed >= 1) sub.append(sub.length() > 0 ? " · " : "").append(Math.round(imperial ? speed * 0.621371f : speed)).append(imperial ? " mph" : " km/h");
			if (viewing) sub.append(Tr.t("you are not here · the blue button takes you to your position", "nu ești aici · butonul albastru te duce la poziția ta"));
			else if (mode == 1) sub.append(sub.length() > 0 ? " · " : "").append(Tr.t("the map follows you", "harta te urmează"));
			text(c, sub.toString(), x, y + 132 * u, fit(sub.toString(), 28 * u, false, w), dim, false, Paint.Align.LEFT);
			y = box.bottom - 26 * u - 88 * u;
			if (has && viewing) {
				bHotel.setEmpty();
				bCar.setEmpty();
				bSave.setEmpty();
			} else if (has) {
				float cw = (w - 3 * 14 * u) / 3.6f;
				bHotel.set(x, y, x + cw, y + 88 * u);
				bCar.set(bHotel.right + 14 * u, y, bHotel.right + 14 * u + cw, y + 88 * u);
				bSave.set(x + w - cw * 1.2f, y, x + w, y + 88 * u);
				pillButton(c, bHotel, Tr.t("Hotel", "Hotel"), u, ink, Glass.card(dark), Glass.edge(dark), ink);
				pillButton(c, bCar, Tr.t("Car", "Mașina"), u, ink, Glass.card(dark), Glass.edge(dark), ink);
				pillButton(c, bSave, Tr.t("Save", "Salvează"), u, ink, Glass.card(dark), Glass.edge(dark), ink);
			} else {
				boolean can = !NavFetch.busy() && NetJob.online(getContext());
				bGet.set(x, y, x + w, y + 88 * u);
				if (can) pillButton(c, bGet, Tr.t("Download the map of this area", "Descarcă harta zonei"), u, accent, Glass.card(dark), accent, accent);
				else {
					bGet.setEmpty();
					String tx = Tr.t("The map comes by itself when there is internet.", "Harta vine singură când apare internet.");
					text(c, tx, x, y + 44 * u, fit(tx, 28 * u, false, w), dim, false, Paint.Align.LEFT);
				}
			}
		}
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
		text(c, label, r.centerX(), r.centerY(), fit(label, 34 * u, true, r.width() - 36 * u), text, true, Paint.Align.CENTER);
	}

	/** Taps of the map's own parts; true when the tap was used (the round buttons and the download go on in onTouchEvent). */
	private boolean tapOrdinary(float x, float y) {
		Context ctx = getContext();
		if (bClose.contains(x, y)) {
			if (walk || !Double.isNaN(destLa)) {
				clearDest();
				Log.i(ctx, "HARTA", "traseul închis");
				invalidate();
			} else hide();
			return true;
		}
		if (bHome.contains(x, y) || bIn.contains(x, y) || bOut.contains(x, y) || bGet.contains(x, y)) return false;
		if (bSearch.contains(x, y)) {
			openSearch();
			return true;
		}
		if (bSos.contains(x, y)) {
			ordinary = false;
			Log.i(ctx, "HARTA", "SOS: navigarea de urgență");
			invalidate();
			return true;
		}
		if (bHotel.contains(x, y)) {
			quickPlace(Tr.t("Hotel", "Hotel"));
			return true;
		}
		if (bCar.contains(x, y)) {
			quickPlace(Tr.t("Car", "Mașina"));
			return true;
		}
		if (bSave.contains(x, y)) {
			MapPlaces.Place sd = !Double.isNaN(destLa) ? savedDest() : null;
			if (sd != null) confirmDelete(sd.name, new Runnable() {
				public void run() {
					invalidate();
				}
			});
			else askName();
			return true;
		}
		if (bGo.contains(x, y)) {
			if (destRoute != null) {
				walk = true;
				mode = 1;
				fixedMpp = 0.9f;
				Log.i(ctx, "HARTA", "ghidare pe jos pornită spre " + destName);
			}
			invalidate();
			return true;
		}
		if (bOff.contains(x, y)) {
			if (NavService.running()) {
				NavService.end(ctx);
				Nav.guide = null;
				Nav.guiding = "";
			} else if (destRoute != null) {
				Nav.followRoute(destRoute, destName);
				NavService.begin(ctx.getApplicationContext());
				if (!Locator.background(ctx)) android.widget.Toast.makeText(ctx, Tr.t("For the guidance with the screen off, allow the location all the time (Settings › Permissions).",
						"Pentru ghidarea cu ecranul stins permite locația tot timpul (Setări › Permisiuni)."), android.widget.Toast.LENGTH_LONG).show();
			}
			postDelayed(again, 600);
			invalidate();
			return true;
		}
		if (bStop.contains(x, y)) {
			clearDest();
			Log.i(ctx, "HARTA", "ghidare oprită");
			invalidate();
			return true;
		}
		if (bSend2.contains(x, y)) {
			send();
			return true;
		}
		if (box.contains(x, y)) return true;
		if (!walk && !Nav.ways.isEmpty() && map.contains(x, y) && !Double.isNaN(mLa)) {
			double la = mLa - (y - map.centerY()) * mpp / 110540, lo = mLo + (x - map.centerX()) * mpp / (111320 * mCos);
			String n = Nav.streetAt(la, lo);
			chooseDest(n.length() > 0 ? n : Tr.t("Chosen place", "Loc ales"), la, lo);
			return true;
		}
		return false;
	}

	private void toast(String s) {
		android.widget.Toast.makeText(getContext(), s, android.widget.Toast.LENGTH_SHORT).show();
	}

	/** Hotel / Car: saved here when not saved yet, else the way to it. */
	private void quickPlace(String name) {
		Context ctx = getContext();
		MapPlaces.Place pl = MapPlaces.find(ctx, name);
		if (pl != null) {
			chooseDest(pl.name, pl.lat, pl.lon);
			return;
		}
		if (Double.isNaN(lat) || townOnly) {
			toast(Tr.t("Waiting for the GPS position…", "Aștept poziția GPS…"));
			return;
		}
		MapPlaces.save(ctx, name, lat, lon);
		Log.i(ctx, "HARTA", "loc salvat: " + name);
		toast(name + " " + Tr.t("saved here", "salvat aici"));
		invalidate();
	}

	/** v2.332: the saved place that is the chosen one (same name and the same spot), else null. */
	private MapPlaces.Place savedDest() {
		if (Double.isNaN(destLa)) return null;
		MapPlaces.Place pl = MapPlaces.find(getContext(), destName);
		return pl != null && Math.abs(pl.lat - destLa) < 0.0003 && Math.abs(pl.lon - destLo) < 0.0003 ? pl : null;
	}

	/** v2.332 (Viorel 25.12): a saved place is deleted only after a question, also the Hotel and the Car. */
	private void confirmDelete(final String name, final Runnable after) {
		final Context ctx = getContext();
		dialog().setTitle(Tr.t("Delete the place?", "Ștergi locul?")).setMessage(name)
				.setPositiveButton(Tr.t("Delete", "Șterge"), new android.content.DialogInterface.OnClickListener() {
					public void onClick(android.content.DialogInterface d, int w) {
						MapPlaces.delete(ctx, name);
						Log.i(ctx, "HARTA", "loc salvat șters: " + name);
						toast(name + " " + Tr.t("deleted", "șters"));
						if (!Double.isNaN(destLa) && Warnings.fold(destName).equals(Warnings.fold(name))) clearDest();
						after.run();
					}
				}).setNegativeButton(Tr.t("Cancel", "Renunță"), null).show();
	}

	/** A small bin drawn on a view, for the saved places in the search list. */
	private final class Bin extends View {
		private final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);

		Bin(Context c) {
			super(c);
			setContentDescription(Tr.t("Delete the place", "Șterge locul"));
		}

		@Override
		protected void onDraw(Canvas c) {
			float w = getWidth(), h = getHeight(), s = Math.min(w, h) / 48f;
			bp.setStyle(Paint.Style.STROKE);
			bp.setStrokeWidth(2.4f * s);
			bp.setStrokeCap(Paint.Cap.ROUND);
			bp.setStrokeJoin(Paint.Join.ROUND);
			bp.setColor(0xFFD04040);
			float cx = w / 2, cy = h / 2;
			c.drawLine(cx - 11 * s, cy - 9 * s, cx + 11 * s, cy - 9 * s, bp);
			c.drawLine(cx - 4 * s, cy - 9 * s, cx - 4 * s, cy - 13 * s, bp);
			c.drawLine(cx + 4 * s, cy - 9 * s, cx + 4 * s, cy - 13 * s, bp);
			c.drawLine(cx - 4 * s, cy - 13 * s, cx + 4 * s, cy - 13 * s, bp);
			android.graphics.Path q = new android.graphics.Path();
			q.moveTo(cx - 8 * s, cy - 9 * s);
			q.lineTo(cx - 7 * s, cy + 13 * s);
			q.lineTo(cx + 7 * s, cy + 13 * s);
			q.lineTo(cx + 8 * s, cy - 9 * s);
			c.drawPath(q, bp);
			c.drawLine(cx - 3 * s, cy - 4 * s, cx - 3 * s, cy + 8 * s, bp);
			c.drawLine(cx + 3 * s, cy - 4 * s, cx + 3 * s, cy + 8 * s, bp);
		}
	}

	private android.app.AlertDialog.Builder dialog() {
		return new android.app.AlertDialog.Builder(getContext(), dark ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert);
	}

	/** Save (the place chosen, else the phone's place) under a name the user types. */
	private void askName() {
		final double la = !Double.isNaN(destLa) ? destLa : lat, lo = !Double.isNaN(destLa) ? destLo : lon;
		if (Double.isNaN(la)) {
			toast(Tr.t("Waiting for the GPS position…", "Aștept poziția GPS…"));
			return;
		}
		final android.widget.EditText ed = new android.widget.EditText(getContext());
		ed.setSingleLine(true);
		ed.setFilters(new android.text.InputFilter[] { new android.text.InputFilter.LengthFilter(25) });
		ed.setHint(Tr.t("Name (25 letters at most)", "Nume (cel mult 25 de litere)"));
		ed.setText(!Double.isNaN(destLa) ? destName : "");
		ed.setSelectAllOnFocus(true);
		android.widget.FrameLayout f = new android.widget.FrameLayout(getContext());
		int pad = (int) (22 * dp);
		f.setPadding(pad, pad / 2, pad, 0);
		f.addView(ed);
		dialog().setTitle(Tr.t("Save the place", "Salvează locul")).setView(f)
				.setPositiveButton(Tr.t("Save", "Salvează"), new android.content.DialogInterface.OnClickListener() {
					public void onClick(android.content.DialogInterface d, int w) {
						String n = ed.getText().toString().trim();
						if (n.length() == 0) return;
						MapPlaces.save(getContext(), n, la, lo);
						Log.i(getContext(), "HARTA", "loc salvat: " + n);
						toast(n + " " + Tr.t("saved", "salvat"));
						invalidate();
					}
				}).setNegativeButton(Tr.t("Cancel", "Renunță"), null).show();
	}

	private static final class Hit {
		String name, sub, fold;
		double la, lo, d;
		int kind;
	}

	private List<Hit> streetIdx;
	private List<NavRoute.Way> streetIdxFor;

	/** One entry per street name of the roads on the phone, with the point of it nearest to the phone (built once per set of roads). */
	private List<Hit> streets() {
		List<NavRoute.Way> ws = Nav.ways;
		if (streetIdx != null && streetIdxFor == ws) return streetIdx;
		java.util.Map<String, Hit> best = new java.util.HashMap<String, Hit>();
		double cos = Math.cos(Math.toRadians(lat));
		for (int i = 0; i < ws.size(); i++) {
			NavRoute.Way y = ws.get(i);
			if (y.name == null || y.name.length() < 2) continue;
			for (int j = 0; j < y.lat.length; j += 2) {
				double d = Math.hypot((y.lat[j] - lat) * 110540, (y.lon[j] - lon) * 111320 * cos);
				String key = y.name;
				Hit h = best.get(key);
				if (h == null) {
					h = new Hit();
					h.name = y.name;
					h.fold = Warnings.fold(y.name);
					h.d = Double.MAX_VALUE;
					h.kind = 1;
					best.put(key, h);
				}
				if (d < h.d) {
					h.d = d;
					h.la = y.lat[j];
					h.lo = y.lon[j];
				}
			}
		}
		List<Hit> l = new ArrayList<Hit>(best.values());
		String here = townHere();
		for (Hit h : l) h.sub = here;
		streetIdx = l;
		streetIdxFor = ws;
		return l;
	}

	private List<Hit> find(String q) {
		Context ctx = getContext();
		String f = Warnings.fold(q.trim());
		List<Hit> out = new ArrayList<Hit>();
		for (MapPlaces.Place pl : MapPlaces.all(ctx)) {
			if (f.length() > 0 && !Warnings.fold(pl.name).contains(f)) continue;
			Hit h = new Hit();
			h.name = pl.name;
			h.la = pl.lat;
			h.lo = pl.lon;
			h.kind = 0;
			h.d = Double.isNaN(lat) ? 0 : CompassPanel.km(lat, lon, pl.lat, pl.lon) * 1000;
			h.sub = Tr.t("Saved place", "Loc salvat");
			out.add(h);
		}
		if (f.length() < 2 || Double.isNaN(lat)) return out;
		List<Hit> st = new ArrayList<Hit>();
		for (Hit h : streets()) if (h.fold.contains(f)) st.add(h);
		java.util.Collections.sort(st, new java.util.Comparator<Hit>() {
			public int compare(Hit a, Hit b) {
				return Double.compare(a.d, b.d);
			}
		});
		for (int i = 0; i < st.size() && i < 7; i++) {
			Hit h = st.get(i);
			Hit n = new Hit();
			n.name = h.name;
			n.la = h.la;
			n.lo = h.lo;
			n.d = h.d;
			n.kind = 1;
			n.sub = Tr.t("Street", "Stradă") + (h.sub.length() > 0 ? " · " + h.sub : "");
			out.add(n);
		}
		List<Hit> tw = new ArrayList<Hit>();
		List<Cities.City> all = new ArrayList<Cities.City>();
		if (cities != null) all.addAll(cities.nearest(lat, lon, 600));
		all.addAll(Places.nearest(ctx, lat, lon, 600));
		for (Cities.City cy : all) {
			if (!Warnings.fold(cy.name).contains(f)) continue;
			boolean dup = false;
			for (Hit o : tw) dup |= o.fold.equals(Warnings.fold(cy.name)) && Math.abs(o.la - cy.lat) < 0.05;
			if (dup) continue;
			Hit h = new Hit();
			h.name = cy.name;
			h.fold = Warnings.fold(cy.name);
			h.la = cy.lat;
			h.lo = cy.lon;
			h.d = CompassPanel.km(lat, lon, cy.lat, cy.lon) * 1000;
			h.kind = 2;
			h.sub = Tr.t("Place", "Localitate") + " · " + cy.country.toUpperCase(Locale.US);
			tw.add(h);
		}
		java.util.Collections.sort(tw, new java.util.Comparator<Hit>() {
			public int compare(Hit a, Hit b) {
				return Double.compare(a.d, b.d);
			}
		});
		for (int i = 0; i < tw.size() && i < 5; i++) out.add(tw.get(i));
		return out;
	}

	/** The search box: saved places, streets of the roads on the phone, places; none of it needs internet. */
	private void openSearch() {
		final Context ctx = getContext();
		if (Double.isNaN(lat)) {
			toast(Tr.t("Waiting for the GPS position…", "Aștept poziția GPS…"));
			return;
		}
		Log.i(ctx, "HARTA", "căutare deschisă");
		final android.widget.LinearLayout col = new android.widget.LinearLayout(ctx);
		col.setOrientation(android.widget.LinearLayout.VERTICAL);
		int pad = (int) (20 * dp);
		col.setPadding(pad, pad / 2, pad, 0);
		final android.widget.EditText ed = new android.widget.EditText(ctx);
		ed.setSingleLine(true);
		ed.setHint(Tr.t("Search a street or a place", "Caută stradă sau localitate"));
		ed.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI | android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
		col.addView(ed);
		final android.widget.ListView lv = new android.widget.ListView(ctx);
		final List<Hit> shown = new ArrayList<Hit>();
		final Runnable[] again2 = new Runnable[1];
		final android.widget.ArrayAdapter<String> ad = new android.widget.ArrayAdapter<String>(ctx, android.R.layout.simple_list_item_2, android.R.id.text1, new ArrayList<String>()) {
			@Override
			public View getView(int i, View v, android.view.ViewGroup parent) {
				final Hit h = shown.get(i);
				android.widget.LinearLayout row = new android.widget.LinearLayout(ctx);
				row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
				row.setGravity(android.view.Gravity.CENTER_VERTICAL);
				View r = super.getView(i, null, parent);
				((android.widget.TextView) r.findViewById(android.R.id.text1)).setText(h.name);
				((android.widget.TextView) r.findViewById(android.R.id.text2)).setText(h.sub + " · " + dist(h.d));
				row.addView(r, new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1));
				if (h.kind == 0) {
					Bin b = new Bin(ctx);
					b.setOnClickListener(new View.OnClickListener() {
						public void onClick(View x) {
							confirmDelete(h.name, again2[0]);
						}
					});
					row.addView(b, new android.widget.LinearLayout.LayoutParams((int) (52 * dp), (int) (52 * dp)));
				}
				return row;
			}
		};
		lv.setAdapter(ad);
		col.addView(lv, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, (int) (330 * dp)));
		android.widget.TextView note = new android.widget.TextView(ctx);
		note.setText(Tr.t("It finds streets, not house numbers.", "Găsește străzi, nu și numere de casă."));
		note.setTextSize(13);
		note.setAlpha(0.7f);
		note.setPadding(0, (int) (6 * dp), 0, (int) (6 * dp));
		col.addView(note);
		final android.app.AlertDialog dlg = dialog().setView(col).create();
		final Runnable refill = new Runnable() {
			public void run() {
				shown.clear();
				shown.addAll(find(ed.getText().toString()));
				ad.clear();
				for (Hit h : shown) ad.add(h.name);
				ad.notifyDataSetChanged();
			}
		};
		again2[0] = refill;
		ed.addTextChangedListener(new android.text.TextWatcher() {
			public void beforeTextChanged(CharSequence s, int a, int b, int c) {
			}

			public void onTextChanged(CharSequence s, int a, int b, int c) {
				refill.run();
			}

			public void afterTextChanged(android.text.Editable s) {
			}
		});
		lv.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
			public void onItemClick(android.widget.AdapterView<?> a, View v, int i, long id) {
				if (i >= shown.size()) return;
				Hit h = shown.get(i);
				dlg.dismiss();
				chooseDest(h.name, h.la, h.lo);
			}
		});
		lv.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() {
			public boolean onItemLongClick(android.widget.AdapterView<?> a, View v, int i, long id) {
				if (i >= shown.size() || shown.get(i).kind != 0) return false;
				confirmDelete(shown.get(i).name, refill);
				return true;
			}
		});
		dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
		dlg.show();
		refill.run();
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

	/** The saved places and the chosen place on the map. */
	private void markPlaces(Canvas c, float u, int ink, int red) {
		int edge = dark ? 0xFF0A1020 : 0xFFFFFFFF;
		for (MapPlaces.Place pl : MapPlaces.all(getContext())) {
			float x = px(pl.lon), y = py(pl.lat);
			if (x < map.left || x > map.right || y < map.top || y > map.bottom) continue;
			fill(0xFFE0A020);
			c.drawCircle(x, y, 17 * u, p);
			stroke(edge, 4 * u);
			c.drawCircle(x, y, 17 * u, p);
			float ts = 27 * u, tw = width(pl.name, ts, true);
			RectF lb = new RectF(x - tw / 2, y - 34 * u - ts * 0.6f, x + tw / 2, y - 34 * u + ts * 0.6f);
			boolean hit = false;
			for (RectF o : used) hit |= RectF.intersects(o, lb);
			if (hit) continue;
			used.add(lb);
			halo(c, pl.name, x, y - 34 * u, ts, ink, edge, 6 * u);
		}
		if (!Double.isNaN(destLa)) {
			float x = px(destLo), y = py(destLa);
			Path pin = new Path();
			pin.moveTo(x, y);
			pin.cubicTo(x - 30 * u, y - 38 * u, x - 30 * u, y - 80 * u, x, y - 80 * u);
			pin.cubicTo(x + 30 * u, y - 80 * u, x + 30 * u, y - 38 * u, x, y);
			fill(red);
			c.drawPath(pin, p);
			stroke(edge, 3 * u);
			c.drawPath(pin, p);
			fill(0xFFFFFFFF);
			c.drawCircle(x, y - 56 * u, 10 * u, p);
		}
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
