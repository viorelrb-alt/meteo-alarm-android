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
	private final RectF bClose = new RectF(), bBanner = new RectF(), bCall = new RectF(), bSend = new RectF(), bGuide = new RectF(), bGet = new RectF(),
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
	}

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
		lat = l.getLatitude();
		lon = l.getLongitude();
		acc = l.hasAccuracy() ? l.getAccuracy() : Float.NaN;
		townOnly = false;
		refresh(false);
		street = Nav.streetAt(lat, lon);
		NavGuide g = guide();
		if (g != null && !NavService.running()) g.update(lat, lon, l.hasBearing() && l.hasSpeed() && l.getSpeed() > 0.7f ? l.getBearing() : -1, l.hasSpeed() ? l.getSpeed() : 0, System.currentTimeMillis());
		invalidate();
	}

	/** The towns near, the roads and the ways when the phone has moved (or at the start), the roads fetched when missing. */
	private void refresh(boolean first) {
		if (Double.isNaN(lat)) return;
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
			if (!townOnly) autoGet(false);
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
		int W = getWidth(), H = getHeight();
		int[] k = Theme.colors(dark);
		int page = k[0], ink = k[1], dim = k[2], line = k[3], box = k[5], accent = k[10];
		int red = dark ? 0xFFF87171 : 0xFFD64545;
		boolean land = W > H;
		float u = Math.min(W, H) / 1080f;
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
		float lowH = gpsH + gap + tabsH + gap + statH + gap + btnH + (guideBtn || getBtn ? gap + btnH : 0);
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
				lowH = gpsH + gap + tabsH + gap + statH + gap + btnH + (guideBtn || getBtn ? gap + btnH : 0);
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
			CompassPanel.houseMark(c, p, tab[i].left + 38 * u, tab[i].centerY(), 17 * u, CompassPanel.TOWN_COL[i], box);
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
		// The buttons
		float bw = (w - 18 * u) * 0.5f;
		bCall.set(x, yy, x + bw, yy + btnH);
		bSend.set(x + bw + 18 * u, yy, x + w, yy + btnH);
		fill(red);
		c.drawRoundRect(bCall, btnH / 2, btnH / 2, p);
		String call = Tr.t("Call ", "Sună ") + em[0];
		text(c, call, bCall.centerX() + 20 * u, bCall.centerY(), fit(call, 38 * u * f, true, bw - 130 * u), 0xFF1A0A0A, true, Paint.Align.CENTER);
		phone(c, bCall.centerX() - width(call, fit(call, 38 * u * f, true, bw - 130 * u), true) / 2 - 18 * u, bCall.centerY(), 17 * u, 0xFF1A0A0A);
		fill(Glass.card(dark));
		c.drawRoundRect(bSend, btnH / 2, btnH / 2, p);
		stroke(Glass.edge(dark), 2 * u);
		c.drawRoundRect(bSend, btnH / 2, btnH / 2, p);
		String send = Tr.t("Send position", "Trimite poziția");
		text(c, send, bSend.centerX(), bSend.centerY(), fit(send, 36 * u * f, true, bw - 40 * u), ink, true, Paint.Align.CENTER);
		yy += btnH + gap;
		bGuide.setEmpty();
		bGet.setEmpty();
		if (guideBtn) {
			bGuide.set(x, yy, x + w, yy + btnH);
			boolean on = NavService.running();
			fill(on ? red : dark ? 0xFFF5F5F5 : 0xFF14181F);
			c.drawRoundRect(bGuide, btnH / 2, btnH / 2, p);
			String gt = on ? Tr.t("Stop the guidance", "Oprește ghidarea") : Tr.t("Guidance with the screen off", "Ghidare cu ecranul stins");
			text(c, gt, bGuide.centerX(), bGuide.centerY(), fit(gt, 38 * u * f, true, w - 60 * u), on ? 0xFF1A0A0A : dark ? 0xFF14181F : 0xFFF5F5F5, true, Paint.Align.CENTER);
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
		return bot - (gpsH + gap + tabsH + gap + statH + gap + btnH + (second ? gap + btnH : 0));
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
		if (mpp < 2.6) streetNames(c, ws, s, n, w, e, u, ink);
		// The way: blue with a light edge; a dashed line from the phone to where it starts.
		if (r != null) {
			Path path = new Path();
			for (int i = 0; i < r.lat.length; i++) {
				if (i == 0) path.moveTo(px(r.lon[i]), py(r.lat[i]));
				else path.lineTo(px(r.lon[i]), py(r.lat[i]));
			}
			stroke(dark ? 0xFF0A1020 : 0xFFFFFFFF, 16 * u);
			c.drawPath(path, p);
			stroke(0xFF4F9BE0, 10 * u);
			c.drawPath(path, p);
			p.setPathEffect(new android.graphics.DashPathEffect(new float[] { 18 * u, 14 * u }, 0));
			stroke(0xFF4F9BE0, 6 * u);
			c.drawLine(px(lon), py(lat), px(r.lon[0]), py(r.lat[0]), p);
			p.setPathEffect(null);
		} else if (to != null && !Double.isNaN(to.lat)) {
			p.setPathEffect(new android.graphics.DashPathEffect(new float[] { 22 * u, 16 * u }, 0));
			stroke(dim, 5 * u);
			c.drawLine(px(lon), py(lat), px(to.lon), py(to.lat), p);
			p.setPathEffect(null);
		}
		// The towns (the chosen one first, a name that would cover another is left out).
		for (int pass = 0; pass < 2; pass++) for (int i = 0; i < near.towns.size(); i++) {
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
		float ts = 25 * u, th = ts * 1.2f;
		int edge = dark ? 0xFF0A1020 : 0xFFEEF1F5;
		int drawn = 0;
		for (int cls = 6; cls >= 0 && drawn < 45; cls--) for (int i = 0; i < ws.size() && drawn < 45; i++) {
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
			halo(c, y.name, mx, my, ts, ink, edge, 6 * u);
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
		// the glass sheet: the next turn, big (Viorel 24.12)
		sheet.setEmpty();
		if (has) {
			float sh = Math.min(200 * u, map.height() * 0.3f);
			sheet.set(map.left + 14 * u, map.top + 14 * u, bClose.left - 14 * u, map.top + 14 * u + sh);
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
			l3 = (sn.length() > 0 ? Tr.t("on ", "pe ") + sn + " · " : "") + (curTo == null ? "" : Tr.t("toward ", "spre ") + curTo.name);
			if (l1.length() > 0) text(c, l1, tx, sheet.top + sh * 0.30f, fit(l1, 66 * u, true, mw), ink, true, Paint.Align.LEFT);
			text(c, l2, tx, sheet.top + sh * (l1.length() > 0 ? 0.60f : 0.42f), fit(l2, 36 * u, true, mw), bad ? red : ink, true, Paint.Align.LEFT);
			text(c, l3, tx, sheet.top + sh * (l1.length() > 0 ? 0.85f : 0.74f), fit(l3, 27 * u, false, mw), dim, false, Paint.Align.LEFT);
		}
		// the mini compass: the phone's direction (bottom left)
		float left = map.left + 14 * u;
		if (has) {
			float R = 52 * u, cx = left + R, cy = map.bottom - 14 * u - R;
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
			left = cx + R + 14 * u;
			// "back to me": the map was moved or zoomed out by the user
			bHome.setEmpty();
			if (mode == 2) {
				float hr = 40 * u, hx = left + hr, hy = cy;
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
				left = hx + hr + 14 * u;
			}
		} else bHome.setEmpty();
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

	private void phone(Canvas c, float cx, float cy, float r, int color) {
		stroke(color, r * 0.28f);
		p.setStrokeCap(Paint.Cap.ROUND);
		Path h = new Path();
		h.moveTo(cx - r * 0.8f, cy - r * 0.6f);
		h.quadTo(cx - r * 0.2f, cy + r * 0.9f, cx + r * 0.8f, cy + r * 0.6f);
		c.drawPath(h, p);
	}

	// --- Taps ---------------------------------------------------------------------------------------------------

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		if (!open) return false;
		int act = e.getAction();
		float x = e.getX(), y = e.getY();
		if (act == MotionEvent.ACTION_DOWN) {
			downX = lastX = x;
			downY = lastY = y;
			dragging = false;
			return true;
		}
		if (act == MotionEvent.ACTION_MOVE) {
			boolean onBtn = bClose.contains(downX, downY) || bIn.contains(downX, downY) || bOut.contains(downX, downY) || bHome.contains(downX, downY);
			if (!dragging && map.contains(downX, downY) && !onBtn && !Nav.ways.isEmpty() && Math.hypot(x - downX, y - downY) > 14 * dp) {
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
		if (bClose.contains(x, y)) hide();
		else if (banner && bBanner.contains(x, y)) {
			banner = false;
			invalidate();
		} else if (bCall.contains(x, y)) {
			String n = Emergency.of(country)[0];
			Log.i(ctx, "NAVIGARE", "apel de urgență " + n + " (" + country + ")");
			try {
				ctx.startActivity(new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + n.replace(" ", ""))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
			} catch (Exception ex) {
				Log.w(ctx, "NAVIGARE", "formarea numărului nu a pornit: " + ex);
			}
		} else if (bSend.contains(x, y)) send();
		else if (bGuide.contains(x, y)) {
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
